//! Time zones: the tables of the IANA database, which `tools/zones.py` has packed into assets/zones.z.
use super::*;
use std::cell::RefCell;
use std::rc::Rc;
use std::sync::atomic::{AtomicI32, Ordering};

static PACKED: &[u8] = include_bytes!("../../assets/zones.z");

/// Seconds that standard time is ahead of UTC, and what summer time adds to it.
type Kind = (i64, i64);
/// The day of a change that comes back every year: month, week (5 is the last one) and day of the week; or, without
/// a month, the day of the year, counted from 1 without the 29th of February or from 0 with it.
#[derive(Clone, Copy, Debug, PartialEq)]
enum Day { Week(i64, i64, i64), NoLeap(i64), Zero(i64) }
#[derive(Clone, Copy, Debug, PartialEq)]
struct Yearly { summer: i64, start: (Day, i64), end: (Day, i64) }
#[derive(Debug)]
pub struct Zone { at: Vec<i64>, kinds: Vec<Kind>, first: Kind, /** Standard time as it is now. */ pub raw: i64, yearly: Option<Yearly> }

fn be(b: &[u8], at: usize, n: usize) -> Option<i64> { let v = b.get(at..at + n)?.iter().fold(0u64, |v, x| v << 8 | *x as u64); Some(if n == 4 { v as u32 as i32 as i64 } else { v as i64 }) }

impl Day {
    /// The day it is in a year, counted from 1970.
    fn of(self, y: i64) -> i64 {
        match self {
            Day::Zero(n) => time::days(y, 1, 1) + n,
            Day::NoLeap(n) => time::days(y, 1, 1) + n - 1 + (n >= 60 && time::days(y + 1, 1, 1) - time::days(y, 1, 1) == 366) as i64,
            Day::Week(m, w, d) => {
                let first = time::days(y, m, 1);
                let next = if m == 12 { time::days(y + 1, 1, 1) } else { time::days(y, m + 1, 1) };
                let mut x = first + (d - (first + 4)).rem_euclid(7) + (w - 1) * 7;
                while x >= next { x -= 7 }
                x
            }
        }
    }
}

/// The rule for all years to come, as POSIX writes it: `CET-1CEST,M3.5.0,M10.5.0/3`.
fn rule(s: &str) -> Option<(i64, Option<Yearly>)> {
    fn name(s: &str) -> Option<&str> { if let Some(r) = s.strip_prefix('<') { return r.split_once('>').map(|x| x.1) } let n = s.bytes().take_while(|b| b.is_ascii_alphabetic()).count(); if n < 3 { None } else { Some(&s[n..]) } }
    fn number(s: &str) -> Option<(i64, &str)> { let n = s.bytes().take_while(|b| b.is_ascii_digit()).count(); if n > 4 { return None } Some((s[..n].parse().ok()?, &s[n..])) }
    fn clock(s: &str) -> Option<(i64, &str)> {
        let (sign, s) = match s.as_bytes().first()? { b'-' => (-1, &s[1..]), b'+' => (1, &s[1..]), _ => (1, s) };
        let (h, mut s) = number(s)?;
        let mut t = h * 3600;
        for unit in [60, 1] { if let Some(r) = s.strip_prefix(':') { let (v, r) = number(r)?; t += v * unit; s = r } }
        Some((sign * t, s))
    }
    fn change(s: &str) -> Option<((Day, i64), &str)> {
        let s = s.strip_prefix(',')?;
        let (day, s) = if let Some(s) = s.strip_prefix('M') {
            let (m, s) = number(s)?; let (w, s) = number(s.strip_prefix('.')?)?; let (d, s) = number(s.strip_prefix('.')?)?;
            if !(1..=12).contains(&m) || !(1..=5).contains(&w) || d > 6 { return None }
            (Day::Week(m, w, d), s)
        } else if let Some(s) = s.strip_prefix('J') { let (n, s) = number(s)?; (Day::NoLeap(n), s) } else { let (n, s) = number(s)?; (Day::Zero(n), s) };
        let (t, s) = match s.strip_prefix('/') { Some(s) => clock(s)?, None => (7200, s) };
        Some(((day, t), s))
    }
    let (off, s) = clock(name(s)?)?;
    let raw = -off;
    if s.is_empty() { return Some((raw, None)) }
    let s = name(s)?;
    let (summer, s) = if s.starts_with(',') { (raw + 3600, s) } else { let (o, s) = clock(s)?; (-o, s) };
    let (start, s) = change(s)?;
    let (end, _) = change(s)?;
    Some((raw, Some(Yearly { summer, start, end })))
}

impl Zone {
    /// Read the 64-bit part of a TZif file.
    fn read(b: &[u8]) -> Option<Zone> {
        if b.get(..4)? != b"TZif" { return None }
        let c: Vec<usize> = (0..6).map(|i| be(b, 20 + i * 4, 4).map(|v| v as usize)).collect::<Option<_>>()?;
        let (utc, std, leap, times, kinds, chars) = (c[0], c[1], c[2], c[3], c[4], c[5]);
        if times > 10_000 || kinds == 0 || kinds > 256 || chars > 10_000 || leap > 1000 || utc > 256 || std > 256 { return None }
        let (at, of) = (44, 44 + times * 8);
        let kind = of + times;
        let all: Vec<(i64, bool)> = (0..kinds).map(|i| Some((be(b, kind + i * 6, 4)?, *b.get(kind + i * 6 + 4)? != 0))).collect::<Option<_>>()?;
        // Before the first change Android has the first standard time, not the local time of the sun.
        let mut standard = (0..times).filter_map(|i| all.get(*b.get(of + i)? as usize)).find(|k| !k.1).unwrap_or(&all[0]).0;
        let mut z = Zone { at: vec![], kinds: vec![], first: (standard, 0), raw: 0, yearly: None };
        for i in 0..times {
            let (t, (off, summer)) = (be(b, at + i * 8, 8)?, *all.get(*b.get(of + i)? as usize)?);
            if !summer { standard = off }
            else if !(1..=10_800).contains(&(off - standard)) {
                // The zone itself has changed, and in summer: what comes next says to which one, as in Kyiv in 1941 and in Samoa in 2011.
                let next = (i + 1..times).filter_map(|i| all.get(*b.get(of + i)? as usize)).find(|k| !k.1).map(|k| k.0);
                standard = next.filter(|n| *n < off).unwrap_or(off - 3600);
            }
            let k = (standard, off - standard);
            // Where only the name of the time changes, nothing changes here.
            if *z.kinds.last().unwrap_or(&z.first) != k { z.at.push(t); z.kinds.push(k) }
        }
        z.raw = z.kinds.iter().rev().chain([&z.first]).find(|k| k.1 == 0).unwrap_or(&z.first).0;
        let tail = std::str::from_utf8(b.get(kind + kinds * 6 + chars + leap * 12 + std + utc..)?).ok()?;
        if let Some((raw, y)) = rule(tail.trim_matches('\n')) { (z.raw, z.yearly) = (raw, y) }
        Some(z)
    }
    /// The changes of a year by the rule, in their order.
    fn changes(&self, y: i64) -> Option<[(i64, Kind); 2]> {
        let r = self.yearly?;
        let a = (r.start.0.of(y) * 86400 + r.start.1 - self.raw, (self.raw, r.summer - self.raw));
        let b = (r.end.0.of(y) * 86400 + r.end.1 - r.summer, (self.raw, 0));
        Some(if a.0 <= b.0 { [a, b] } else { [b, a] })
    }
    fn year(&self, t: i64) -> i64 { time::civil((t + self.raw).div_euclid(86400)).0 }
    fn known(&self) -> i64 { self.at.last().copied().unwrap_or(i64::MIN) }
    /// What clocks show at a moment.
    pub fn kind(&self, t: i64) -> Kind {
        if t >= self.known() && self.yearly.is_some() {
            let y = self.year(t);
            return [y + 1, y, y - 1].iter().flat_map(|y| self.changes(*y).into_iter().flat_map(|c| [c[1], c[0]])).find(|c| c.0 <= t).map_or((self.raw, 0), |c| c.1);
        }
        match self.at.partition_point(|x| *x <= t) { 0 => self.first, i => self.kinds[i - 1] }
    }
    /// The next change after a moment.
    pub fn next(&self, t: i64) -> Option<i64> {
        if t < self.known() { return self.at.get(self.at.partition_point(|x| *x <= t)).copied() }
        let y = self.year(t);
        (y - 1..=y + 1).flat_map(|y| self.changes(y).into_iter().flatten()).map(|c| c.0).find(|x| *x > t)
    }
    /// The last change up to a moment.
    pub fn last(&self, t: i64) -> Option<i64> {
        if t >= self.known() && self.yearly.is_some() {
            let y = self.year(t);
            if let Some(x) = [y + 1, y, y - 1].iter().flat_map(|y| self.changes(*y).into_iter().flat_map(|c| [c[1].0, c[0].0])).find(|x| *x <= t) { if x > self.known() { return Some(x) } }
        }
        self.at.partition_point(|x| *x <= t).checked_sub(1).map(|i| self.at[i])
    }
    /// How much summer time adds in the years to come.
    fn savings(&self) -> i64 { self.yearly.map_or(0, |y| y.summer - self.raw) }
}

/// All zones, each read when it is asked for.
struct All { data: Vec<u8>, names: Vec<(String, usize)>, tables: Vec<(usize, usize)>, read: Vec<Option<Rc<Zone>>> }
impl All {
    fn open(packed: &[u8]) -> All {
        let data = miniz_oxide::inflate::decompress_to_vec_zlib_with_limit(packed, 4 << 20).unwrap_or_default();
        let (mut names, mut tables, mut i) = (vec![], vec![], 0);
        while let Some(n) = data.get(i..i + 2) {
            let n = u16::from_le_bytes([n[0], n[1]]) as usize;
            let (Some(s), Some(l)) = (data.get(i + 2..i + 2 + n), data.get(i + 2 + n..i + 6 + n)) else { break };
            let l = u32::from_le_bytes(l.try_into().unwrap()) as usize;
            for s in String::from_utf8_lossy(s).split(' ') { names.push((s.to_string(), tables.len())) }
            tables.push((i + 6 + n, l));
            i += 6 + n + l;
        }
        names.sort();
        let read = vec![None; tables.len()];
        All { data, names, tables, read }
    }
    fn find(&self, name: &str) -> Option<usize> { self.names.binary_search_by(|n| n.0.as_str().cmp(name)).ok().map(|i| self.names[i].1) }
    fn zone(&mut self, i: usize) -> Option<Rc<Zone>> {
        let (a, n) = *self.tables.get(i)?;
        if self.read[i].is_none() { self.read[i] = Some(Rc::new(Zone::read(self.data.get(a..a + n)?)?)) }
        self.read[i].clone()
    }
}
thread_local! { static ALL: RefCell<Option<All>> = const { RefCell::new(None) } }
fn all<T>(f: impl FnOnce(&mut All) -> T) -> T { ALL.with_borrow_mut(|a| f(a.get_or_insert_with(|| All::open(PACKED)))) }

const UNKNOWN: i32 = i32::MIN;
/// The hours that local time is ahead of UTC, if the desktop has said so.
static HOURS: AtomicI32 = AtomicI32::new(UNKNOWN);
pub fn set_hours(h: i32) { if (-12..=14).contains(&h) { HOURS.store(h, Ordering::Relaxed) } }
/// Zones without summer time, from 12 hours behind UTC to 14 ahead: the desktop's clock does not know summer time.
const PLAIN: [&str; 27] = ["Etc/GMT+12", "Pacific/Pago_Pago", "Pacific/Honolulu", "Etc/GMT+9", "Etc/GMT+8", "America/Phoenix", "America/Costa_Rica", "America/Lima", "America/Manaus", "America/Sao_Paulo", "Etc/GMT+2", "Atlantic/Cape_Verde", "UTC", "Africa/Lagos", "Africa/Johannesburg", "Asia/Riyadh", "Asia/Dubai", "Asia/Karachi", "Asia/Dhaka", "Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura", "Australia/Brisbane", "Pacific/Guadalcanal", "Pacific/Fiji", "Pacific/Tongatapu", "Pacific/Kiritimati"];
/// The name of the zone that this computer is in.
pub fn own() -> String {
    let h = HOURS.load(Ordering::Relaxed);
    if h != UNKNOWN { return PLAIN[(h + 12) as usize].into() }
    let known = |s: &str| { let s = s.trim().trim_start_matches(':'); let s = s.split_once("zoneinfo/").map_or(s, |x| x.1); all(|a| a.find(s)).map(|_| s.to_string()) };
    if let Ok(t) = std::env::var("TZ") { if let Some(n) = known(&t) { return n } }
    else {
        if let Some(n) = std::fs::read_link("/etc/localtime").ok().and_then(|p| known(&p.to_string_lossy())) { return n }
        if let Some(n) = std::fs::read_to_string("/etc/timezone").ok().and_then(|s| known(&s)) { return n }
    }
    let m = system(lang::millis()) / 60_000;
    if m == 0 { "UTC".into() } else { format!("GMT{}{:02}:{:02}", if m < 0 { '-' } else { '+' }, m.abs() / 60, m.abs() % 60) }
}
/// Milliseconds that the clocks of the system are ahead of UTC.
fn system(ms: i64) -> i64 { let t = ms.div_euclid(1000) as _; unsafe { let mut tm: libc::tm = std::mem::zeroed(); if libc::localtime_r(&t, &mut tm).is_null() { 0 } else { tm.tm_gmtoff as i64 * 1000 } } }
/// The same for the clocks that the person sees.
pub fn offset(ms: i64) -> i64 { match HOURS.load(Ordering::Relaxed) { UNKNOWN => system(ms), h => h as i64 * 3_600_000 } }

pub fn register(g: &mut Registry) {
    fn zone(a: &[u64]) -> Option<Rc<Zone>> { all(|x| x.zone(a[0] as i32 as usize)) }
    fn secs(a: u64) -> i64 { (a as i64).div_euclid(1000) }
    fn ms(t: Option<i64>, none: i64) -> R { l(t.and_then(|t| t.checked_mul(1000)).unwrap_or(none)) }
    g.def("azz/Zones", "java/lang/Object", "", "", &[
        ("names", |vm, _, _| { let n: Vec<String> = all(|a| a.names.iter().map(|n| n.0.clone()).collect()); let v = n.iter().map(|n| vm.str(n)).collect(); o(vm.array("[Ljava/lang/String;", v)) }),
        ("own", |vm, _, _| { let n = own(); o(vm.str(&n)) }),
        ("find", |vm, a, _| { let n = vm.s(a[0] as Ref); i(all(|x| x.find(&n)).map_or(-1, |x| x as i32)) }),
        ("at", |_, a, _| { let k = zone(a).map_or((0, 0), |z| z.kind(secs(a[1]))); l((k.0 * 1000) << 32 | (k.1 * 1000) & 0xffff_ffff) }),
        ("next", |_, a, _| ms(zone(a).and_then(|z| z.next(secs(a[1]))), i64::MAX)), ("last", |_, a, _| ms(zone(a).and_then(|z| z.last(secs(a[1]))), i64::MIN)),
        ("raw", |_, a, _| i(zone(a).map_or(0, |z| z.raw * 1000) as i32)), ("savings", |_, a, _| i(zone(a).map_or(0, |z| z.savings() * 1000) as i32)),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    fn get(n: &str) -> Rc<Zone> { all(|a| { let i = a.find(n).unwrap(); a.zone(i).unwrap() }) }
    #[test] fn every_table_can_be_read() {
        let n = all(|a| a.tables.len());
        assert!(n > 300, "{n}");
        for i in 0..n {
            let z = all(|a| a.zone(i)).expect("a zone");
            // Java has no summer time that takes hours away: the tables must come from the "rearguard" form. Three hours is the most there has been, in Ust-Nera.
            assert!(z.savings() >= 0 && z.kinds.iter().all(|k| k.0.abs() < 16 * 3600 && (0..=10_800).contains(&k.1)), "{z:?}");
            assert!(z.at.is_sorted());
        }
        for p in PLAIN { let z = get(p); assert!(z.yearly.is_none(), "{p}"); let i = PLAIN.iter().position(|x| *x == p).unwrap() as i64; assert_eq!(z.raw, (i - 12) * 3600, "{p}"); }
    }
    #[test] fn changes() {
        assert_eq!(get("Asia/Jakarta").kind(1_700_000_000), (25200, 0));
        assert_eq!(get("Asia/Jakarta").kind(-300_000_000), (27000, 0));
        let ny = get("America/New_York");
        assert_eq!((ny.kind(1_700_000_000), ny.kind(1_690_000_000), ny.raw, ny.savings()), ((-18000, 0), (-18000, 3600), -18000, 3600));
        // The second Sunday of March and the first of November, also long after the table ends.
        for (y, a, b) in [(2024, 10, 3), (2090, 12, 5)] {
            let (s, e) = (time::days(y, 3, a) * 86400 + 7 * 3600, time::days(y, 11, b) * 86400 + 6 * 3600);
            assert_eq!((ny.next(s - 1), ny.next(s), ny.last(s), ny.last(e - 1)), (Some(s), Some(e), Some(s), Some(s)));
            assert_eq!((ny.kind(s - 1).1, ny.kind(s).1, ny.kind(e - 1).1, ny.kind(e).1), (0, 3600, 3600, 0));
        }
        let syd = get("Australia/Sydney");
        assert_eq!((syd.kind(time::days(2060, 1, 15) * 86400).1, syd.kind(time::days(2060, 7, 15) * 86400).1), (3600, 0));
        assert_eq!((get("UTC").next(0), get("UTC").last(0), get("Asia/Tokyo").next(1_700_000_000)), (None, None, None));
    }
    #[test] fn rules() {
        assert_eq!(rule("WIB-7"), Some((25200, None)));
        assert_eq!(rule("<-02>2<-01>,M3.5.0/-1,M10.5.0/0").unwrap().1.unwrap(), Yearly { summer: -3600, start: (Day::Week(3, 5, 0), -3600), end: (Day::Week(10, 5, 0), 0) });
        for bad in ["", "WI", "WIB", "WIB-", "EST5EDT,M13.1.0,M11.1.0", "EST5EDT,M3.2.0", "<+07", "EST5EDT,M3.2.0/99999,M1.1.1"] { assert!(rule(bad).is_none(), "{bad}") }
        assert_eq!((Day::NoLeap(60).of(2023), Day::NoLeap(60).of(2024), Day::Zero(59).of(2024)), (time::days(2023, 3, 1), time::days(2024, 3, 1), time::days(2024, 2, 29)));
        for cut in 0..200 { let t = all(|a| { let i = a.find("Asia/Jakarta").unwrap(); let (at, _) = a.tables[i]; a.data[at..at + cut].to_vec() }); let _ = Zone::read(&t); }
    }
}
