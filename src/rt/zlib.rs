//! Compression, checksums and the directories of ZIP files: `azz.Zlib` in the Java library. An Inflater or a Deflater carries
//! its state with it. It takes and gives as much as zlib does, and flushes as zlib does: WebSockets count on that.
use super::*;
use miniz_oxide::deflate::core::{self as deflate, CompressorOxide, TDEFLFlush};
use miniz_oxide::inflate::TINFLStatus;
use miniz_oxide::inflate::core::{self as inflate, DecompressorOxide, inflate_flags::*};
use std::os::fd::AsRawFd;
use std::os::unix::fs::FileExt;

fn r(v: u64) -> Ref { v as Ref }

// ---- checksums ---------------------------------------------------------------------------

/// Eight tables, so that eight bytes are done at once.
const fn tables(poly: u32) -> [[u32; 256]; 8] {
    let mut t = [[0; 256]; 8];
    let mut i = 0;
    while i < 2048 {
        let (k, n) = (i / 256, i % 256);
        t[k][n] = if k == 0 { let (mut c, mut b) = (n as u32, 0); while b < 8 { c = c >> 1 ^ if c & 1 != 0 { poly } else { 0 }; b += 1 } c } else { let c = t[k - 1][n]; c >> 8 ^ t[0][(c & 255) as usize] };
        i += 1;
    }
    t
}
static CRC32: [[u32; 256]; 8] = tables(0xEDB8_8320);
static CRC32C: [[u32; 256]; 8] = tables(0x82F6_3B78);
fn crc(t: &[[u32; 256]; 8], sum: u32, b: &[u8]) -> u32 {
    let (eights, rest) = b.as_chunks::<8>();
    let c = eights.iter().fold(!sum, |c, b| { let x = u64::from_le_bytes(*b) ^ c as u64; (0..8).fold(0, |s, k| s ^ t[7 - k][(x >> (8 * k) & 255) as usize]) });
    !rest.iter().fold(c, |c, b| c >> 8 ^ t[0][(c as u8 ^ b) as usize])
}
fn adler(sum: u32, b: &[u8]) -> u32 {
    let (mut x, mut y) = (sum & 0xFFFF, sum >> 16);
    // So many bytes cannot make the sums too large for their type.
    for p in b.chunks(5552) { for b in p { x += *b as u32; y += x } x %= 65521; y %= 65521 }
    y << 16 | x
}

// ---- data on its way through -------------------------------------------------------------

/// What an Inflater or a Deflater knows. Its input is an array in Java, of which the part from `at` to `end` is left.
struct Flow { raw: bool, at: usize, end: usize, taken: u64, given: u64, sum: u32, over: bool, /** None after end(). */ work: Option<Work> }
enum Work { In(Box<Unpack>), Out(Box<Pack>) }
impl Flow {
    fn new(raw: bool, work: Option<Work>) -> Flow { Flow { raw, at: 0, end: 0, taken: 0, given: 0, sum: !(raw && matches!(work, Some(Work::In(_)))) as u32, over: false, work } }
    fn reset(&mut self) { let work = self.work.as_ref().map(|w| match w { Work::In(_) => Unpack::work(self.raw), Work::Out(p) => Pack::work(p.want) }); *self = Flow::new(self.raw, work) }
    fn rest<'a>(&self, b: &'a [u8]) -> &'a [u8] { b.get(self.at..self.end).unwrap_or_default() }
}

/// How far back compressed data may refer.
const REACH: usize = 32768;
fn tail(b: &[u8]) -> &[u8] { &b[b.len().saturating_sub(REACH)..] }

/// What comes next in the data.
#[derive(Clone, Copy, PartialEq)]
enum Part { Head, Name, Wanted, Given, Data, Sum, End, Bad(&'static str) }
struct Unpack { core: DecompressorOxide, /** What came out: at least the last 32 KB of it, up to `pos`. */ window: Vec<u8>, pos: usize, part: Part, /** Bytes of a number, as far as they are here. */ held: u32, count: u32 }
impl Unpack {
    fn work(raw: bool) -> Work { Work::In(Box::new(Unpack { core: DecompressorOxide::new(), window: vec![0; 2 * REACH], pos: 0, part: if raw { Part::Data } else { Part::Head }, held: 0, count: 0 })) }
    fn slide(&mut self) { self.window.copy_within(self.pos - REACH..self.pos, 0); self.pos = REACH }
}
/// Decompress into `to`. How much came out.
fn unpack(f: &mut Flow, b: &[u8], to: &mut [u8]) -> Result<usize, &'static str> {
    let b = f.rest(b);
    let Flow { raw, at, taken, given, sum, over, work: Some(Work::In(u)), .. } = f else { return Ok(0) };
    let (mut k, mut n) = (0, 0);
    // A number of so many bytes, once they are all here.
    let number = |u: &mut Unpack, k: &mut usize, size: u32| {
        while u.count < size { u.held = u.held << 8 | *b.get(*k)? as u32; u.count += 1; *k += 1 }
        u.count = 0;
        Some(std::mem::take(&mut u.held))
    };
    loop {
        u.part = match u.part {
            Part::Head => match number(u, &mut k, 2) {
                None => break,
                Some(h) if h % 31 != 0 => Part::Bad("incorrect header check"),
                Some(h) if h >> 8 & 15 != 8 => Part::Bad("unknown compression method"),
                Some(h) if h >> 12 > 7 => Part::Bad("invalid window size"),
                Some(h) => if h & 32 != 0 { Part::Name } else { Part::Data },
            },
            Part::Name => match number(u, &mut k, 4) { None => break, Some(x) => { *sum = x; Part::Wanted } },
            Part::Given => { *sum = 1; Part::Data }
            Part::Data => {
                if u.pos == u.window.len() { u.slide() }
                let room = (to.len() - n).min(u.window.len() - u.pos);
                // It is told that more may come, so it never takes the end of the input for that of the data.
                let (s, i, o) = inflate::decompress(&mut u.core, &b[k..], &mut u.window[..u.pos + room], u.pos, TINFL_FLAG_HAS_MORE_INPUT | TINFL_FLAG_USING_NON_WRAPPING_OUTPUT_BUF | TINFL_FLAG_IGNORE_ADLER32);
                let new = &u.window[u.pos..u.pos + o];
                to[n..n + o].copy_from_slice(new);
                if !*raw { *sum = adler(*sum, new) }
                (u.pos, k, n) = (u.pos + o, k + i, n + o);
                match s {
                    TINFLStatus::Done => if *raw { Part::End } else { Part::Sum },
                    TINFLStatus::HasMoreOutput if n < to.len() && i + o > 0 => Part::Data,
                    TINFLStatus::HasMoreOutput | TINFLStatus::NeedsMoreInput => break,
                    _ => Part::Bad("invalid compressed data"),
                }
            }
            Part::Sum => match number(u, &mut k, 4) { None => break, Some(x) => if x == *sum { Part::End } else { Part::Bad("incorrect data check") } },
            Part::Wanted | Part::End | Part::Bad(_) => break,
        }
    }
    (*at, *taken, *given, *over) = (*at + k, *taken + k as u64, *given + n as u64, u.part == Part::End);
    if let Part::Bad(why) = u.part { Err(why) } else { Ok(n) }
}

/// When to give out everything: zlib's numbers. A higher one can follow a lower one without new input.
const NEVER: i32 = -2;
const FULL_UP: i32 = -1;
const NONE: i32 = 0;
const FULL: i32 = 3;
const FINISH: i32 = 4;
struct Pack {
    core: CompressorOxide, /** Level and strategy, as they shall be and as they are. */ want: (i32, i32), has: (i32, i32),
    /** Compressed and not yet given, from `sent` on. */ out: Vec<u8>, sent: usize, /** The sum of the dictionary. */ name: Option<u32>,
    begun: bool, /** Something came after the last flush. */ holds: bool, finish: bool, ended: bool, summed: bool, last: i32,
}
impl Pack {
    fn core((level, strategy): (i32, i32)) -> CompressorOxide { CompressorOxide::new(deflate::create_comp_flags_from_zip_params(level, 0, strategy)) }
    fn work(want: (i32, i32)) -> Work { Work::Out(Box::new(Pack { core: Pack::core(want), want, has: want, out: vec![], sent: 0, name: None, begun: false, holds: false, finish: false, ended: false, summed: false, last: NEVER })) }
    /// Give bytes to the compressor. How many it took.
    fn press(&mut self, b: &[u8], flush: TDEFLFlush) -> usize { let out = &mut self.out; deflate::compress_to_output(&mut self.core, b, flush, |b| { out.extend_from_slice(b); true }).1 }
    /// Hand out what fits.
    fn give(&mut self, to: &mut [u8], n: &mut usize) {
        let k = (self.out.len() - self.sent).min(to.len() - *n);
        to[*n..*n + k].copy_from_slice(&self.out[self.sent..self.sent + k]);
        (self.sent, *n) = (self.sent + k, *n + k);
        if self.sent == self.out.len() { self.out.clear(); self.sent = 0 }
    }
}
/// Compress into `to`. How much came out.
fn pack(f: &mut Flow, b: &[u8], to: &mut [u8], how: i32) -> usize {
    if to.is_empty() { return 0 }
    let (mut b, mut n) = (f.rest(b), 0);
    let Flow { raw, at, taken, given, sum, over, work: Some(Work::Out(p)), .. } = f else { return 0 };
    let how = if p.finish { FINISH } else { how };
    let before = std::mem::replace(&mut p.last, how);
    let waiting = !p.out.is_empty();
    p.give(to, &mut n);
    'done: {
        if n == to.len() { p.last = FULL_UP; break 'done }
        // There is nothing to do; and nothing can come after the end.
        if !waiting && b.is_empty() && how <= before && how != FINISH || p.ended && !b.is_empty() { break 'done }
        if !std::mem::replace(&mut p.begun, true) && !*raw {
            let (level, strategy) = p.want;
            let h = 0x7800 | if level == 0 || level == 1 || strategy > 1 { 0 } else if level < 0 || level == 6 { 0x80 } else if level < 6 { 0x40 } else { 0xC0 } | if p.name.is_some() { 32 } else { 0 };
            p.out.extend(((h + 31 - h % 31) as u16).to_be_bytes());
            if let Some(x) = p.name { p.out.extend(x.to_be_bytes()) }
            *sum = 1;
            p.give(to, &mut n);
            if !p.out.is_empty() { p.last = FULL_UP; break 'done }
        }
        if p.want != p.has { if std::mem::take(&mut p.holds) { p.press(&[], TDEFLFlush::Sync); } p.has = p.want; p.core = Pack::core(p.want) }
        while !b.is_empty() {
            let k = p.press(&b[..b.len().min(1 << 16)], TDEFLFlush::None);
            if k == 0 { break 'done }
            if !*raw { *sum = adler(*sum, &b[..k]) }
            (b, *at, *taken, p.holds) = (&b[k..], *at + k, *taken + k as u64, true);
            p.give(to, &mut n);
            if n == to.len() { p.last = FULL_UP; break 'done }
        }
        if how == NONE { break 'done }
        if !p.ended {
            // An empty block, which ends with 00 00 FF FF, shows where a flush was.
            let held = std::mem::take(&mut p.holds);
            if how == FINISH { p.press(&[], TDEFLFlush::Finish); p.ended = true } else if held { p.press(&[], TDEFLFlush::Sync); } else { p.out.extend([0, 0, 0, 255, 255]) }
            if how == FULL { p.core.reset() }
            p.give(to, &mut n);
            if n == to.len() { p.last = FULL_UP; break 'done }
        }
        if how == FINISH {
            if !std::mem::replace(&mut p.summed, true) && !*raw { p.out.extend(sum.to_be_bytes()); p.give(to, &mut n) }
            *over = p.out.is_empty();
        }
    }
    *given += n as u64;
    n
}
/// What the data may refer to before there is any. False if it comes at the wrong time, or is the wrong one.
fn dictionary(f: &mut Flow, b: &[u8]) -> bool {
    match &mut f.work {
        Some(Work::In(u)) => {
            if !f.raw { if u.part != Part::Wanted || adler(1, b) != f.sum { return false } u.part = Part::Given }
            let b = tail(b);
            if u.pos + b.len() > u.window.len() { u.slide() }
            u.window[u.pos..u.pos + b.len()].copy_from_slice(b);
            u.pos += b.len();
        }
        Some(Work::Out(p)) => {
            if p.holds || p.begun && !f.raw { return false }
            if !f.raw { f.sum = adler(f.sum, b); p.name = Some(f.sum) }
            // The compressor sees it as something that it has already compressed.
            let k = p.out.len();
            p.press(tail(b), TDEFLFlush::Sync);
            p.out.truncate(k);
        }
        None => {}
    }
    true
}

// ---- directories of ZIP files ------------------------------------------------------------

/// What a ZIP file says about itself at its end. Nothing in it is trusted: an offset or a size is only good for a try.
struct Index { b: Vec<u8>, entries: Vec<usize>, names: HashMap<Vec<u8>, usize>, comment: Vec<u8>, /** Where the archive begins, if something comes before it. */ start: u64 }
/// No directory is as large as this: it would have more than half a million entries.
const LIMIT: u64 = 64 << 20;
fn num(b: &[u8], at: usize, size: usize) -> Option<u64> { Some(b.get(at..at + size)?.iter().rev().fold(0, |n, b| n << 8 | *b as u64)) }
/// The parts of an entry behind its 46 fixed bytes: name, extra data, comment.
fn parts(b: &[u8], at: usize) -> Option<[std::ops::Range<usize>; 3]> {
    if !b.get(at..)?.starts_with(b"PK\x01\x02") { return None }
    let mut from = at + 46;
    let mut v = [0..0, 0..0, 0..0];
    for (k, v) in v.iter_mut().enumerate() { let n = num(b, at + 28 + 2 * k, 2)? as usize; *v = from..from + n; from += n }
    (from <= b.len()).then_some(v)
}
impl Index {
    fn read(file: &std::fs::File) -> std::io::Result<Result<Index, &'static str>> {
        let len = file.metadata()?.len();
        let part = |at: u64, n: u64| -> std::io::Result<Vec<u8>> { let mut b = vec![0; n as usize]; file.read_exact_at(&mut b, at)?; Ok(b) };
        let from = len.saturating_sub(22 + 65535);
        let b = part(from, len - from)?;
        let (mut why, mut tries) = ("zip END header not found", 4);
        // The comment behind it may look like one, too. But not everything that does can be read to its end: that would never be over.
        for at in (0..(b.len() + 1).saturating_sub(22)).rev().filter(|at| b[*at..].starts_with(b"PK\x05\x06")) {
            let get = |k, size| num(&b, at + k, size).unwrap_or(0);
            let (mut end, mut size, mut place) = (from + at as u64, get(12, 4), get(16, 4));
            if (get(10, 2) == 0xFFFF || size == 0xFFFF_FFFF || place == 0xFFFF_FFFF) && end >= 20 {
                let l = part(end - 20, 20)?;
                let at = num(&l, 8, 8).unwrap_or(0);
                if l.starts_with(b"PK\x06\x07") && at < end && end - at >= 56 {
                    let e = part(at, 56)?;
                    if e.starts_with(b"PK\x06\x06") { (end, size, place) = (at, num(&e, 40, 8).unwrap_or(0), num(&e, 48, 8).unwrap_or(0)) }
                }
            }
            let Some(d) = end.checked_sub(size).filter(|_| size <= LIMIT) else { why = "invalid END header (bad central directory size)"; continue };
            let Some(start) = d.checked_sub(place) else { why = "invalid END header (bad central directory offset)"; continue };
            if size > 0 && !part(d, size.min(4))?.starts_with(b"PK\x01\x02") { why = "invalid CEN header (bad signature)"; continue }
            if tries == 0 { break }
            tries -= 1;
            let n = at + 22;
            match Index::of(part(d, size)?, b[n..b.len().min(n + get(20, 2) as usize)].to_vec(), start) { Ok(x) => return Ok(Ok(x)), Err(e) => why = e }
        }
        Ok(Err(why))
    }
    fn of(b: Vec<u8>, comment: Vec<u8>, start: u64) -> Result<Index, &'static str> {
        let (mut entries, mut names, mut at) = (vec![], HashMap::new(), 0);
        while at < b.len() {
            let Some([name, _, last]) = parts(&b, at) else { return Err(if b[at..].starts_with(b"PK\x01\x02") { "invalid CEN header (bad header size)" } else { "invalid CEN header (bad signature)" }) };
            if num(&b, at + 8, 2).unwrap_or(1) & 1 != 0 { return Err("invalid CEN header (encrypted entry)") }
            names.insert(b[name].to_vec(), entries.len());
            entries.push(at);
            at = last.end;
        }
        Ok(Index { b, entries, names, comment, start })
    }
    /// Flags, method, time, sum, size as it is there, size as it was, place in the file.
    fn facts(&self, n: usize) -> Option<[i64; 7]> {
        let at = *self.entries.get(n)?;
        let get = |k, size| num(&self.b, at + k, size).unwrap_or(0);
        let mut big = [get(24, 4), get(20, 4), get(42, 4)];
        // Numbers that are too large for their place are in the extra data, one after another.
        let x = &self.b[parts(&self.b, at)?[1].clone()];
        let mut at = 0;
        while let (Some(id), Some(size)) = (num(x, at, 2), num(x, at + 2, 2)) {
            let mut k = at + 4;
            at = k + size as usize;
            if id != 1 { continue }
            for v in &mut big { if *v == 0xFFFF_FFFF && k + 8 <= at { if let Some(y) = num(x, k, 8) { *v = y; k += 8 } } }
        }
        Some([get(8, 2), get(10, 2), get(12, 4), get(16, 4), big[1], big[0], big[2].wrapping_add(self.start)].map(|v| v as i64))
    }
}

// ---- for the library ---------------------------------------------------------------------

/// Time as in ZIP files: local, with two seconds as its unit. -1 for a year that it cannot say.
fn to_dos(ms: i64) -> i64 {
    let t = ms.saturating_add(time::offset(ms)).div_euclid(1000);
    let ((y, m, d), s) = (time::civil(t.div_euclid(86400)), t.rem_euclid(86400));
    if (1980..2108).contains(&y) { (y - 1980) << 25 | m << 21 | d << 16 | s / 3600 << 11 | s / 60 % 60 << 5 | s % 60 >> 1 } else { -1 }
}
fn from_dos(t: i64) -> i64 {
    let of = |at: u32, bits: u32| t >> at & ((1 << bits) - 1);
    let m = of(21, 4) - 1;
    let ms = ((time::days(1980 + of(25, 7) + m.div_euclid(12), m.rem_euclid(12) + 1, of(16, 5)) * 24 + of(11, 5)) * 60 + of(5, 6)) * 60_000 + of(0, 5) * 2000;
    // The zone's offset is asked for by the time in UTC, which it leads to.
    ms - time::offset(ms - time::offset(ms))
}

fn closed(vm: &mut Vm, z: u64) -> Stop { let s = if vm.is(r(z), "java/util/zip/Inflater") { "Inflater" } else { "Deflater" }; vm.npe(&format!("{s} has been closed")) }
fn flow(vm: &mut Vm, z: u64) -> Option<&mut Flow> { match vm.dm(r(z)) { Data::Any(a) => a.downcast_mut(), _ => None } }
fn start(vm: &mut Vm, z: u64, f: Flow) -> R { vm.heap.since += match f.work { Some(Work::Out(_)) => 320 << 10, _ => 80 << 10 }; *vm.dm(r(z)) = Data::Any(Box::new(f)); NOTHING }
fn signed(b: &[i8]) -> &[u8] { /* SAFETY: i8 and u8 look the same. */ unsafe { std::slice::from_raw_parts(b.as_ptr().cast(), b.len()) } }
/// Bytes of an array, all or a part, which is checked.
fn all(vm: &Vm, b: u64) -> &[u8] { match vm.d(r(b)) { Data::Bytes(b) => signed(b), _ => &[] } }
fn some<'a>(vm: &'a mut Vm, a: &[u64], b: usize) -> Result<&'a [u8], Stop> { let (at, n) = files::part(vm, a[b], a[b + 1], a[b + 2])?; Ok(&all(vm, a[b])[at..at + n]) }
/// Run data from one array to another: what an Inflater and a Deflater are for.
fn through<X>(vm: &mut Vm, a: &[u64], go: impl FnOnce(&mut Flow, &[u8], &mut [u8]) -> X) -> Result<X, Stop> {
    let (at, n) = files::part(vm, a[2], a[3], a[4])?;
    // All three at once: two are taken out of their places meanwhile. An array may well be both.
    let (mut z, mut to) = (std::mem::replace(vm.dm(r(a[0])), Data::None), std::mem::replace(vm.dm(r(a[2])), Data::None));
    let same = if let (true, Data::Bytes(b)) = (a[1] == a[2], &to) { signed(b).to_vec() } else { vec![] };
    let x = match (&mut z, &mut to) {
        (Data::Any(f), Data::Bytes(to)) => f.downcast_mut::<Flow>().filter(|f| f.work.is_some()).map(|f| go(f, if a[1] == a[2] { &same } else { all(vm, a[1]) }, &mut files::unsigned(to)[at..at + n])),
        _ => None,
    };
    (*vm.dm(r(a[0])), *vm.dm(r(a[2]))) = (z, to);
    x.ok_or_else(|| closed(vm, a[0]))
}
fn index(vm: &Vm, z: u64) -> Option<&Index> { match vm.d(r(z)) { Data::Any(a) => a.downcast_ref(), _ => None } }

pub fn register(g: &mut Registry) {
    g.def("azz/Zlib", "java/lang/Object", "", "", &[
        ("crc32", |vm, a, _| i(crc(&CRC32, a[0] as u32, some(vm, a, 1)?) as i32)),
        ("crc32c", |vm, a, _| i(crc(&CRC32C, a[0] as u32, some(vm, a, 1)?) as i32)),
        ("adler32", |vm, a, _| i(adler(a[0] as u32, some(vm, a, 1)?) as i32)),
        ("inflater", |vm, a, _| start(vm, a[0], Flow::new(a[1] != 0, Some(Unpack::work(a[1] != 0))))),
        ("deflater", |vm, a, _| start(vm, a[0], Flow::new(a[2] != 0, Some(Pack::work((a[1] as i32, 0)))))),
        ("level", |vm, a, _| { if let Some(Flow { work: Some(Work::Out(p)), .. }) = flow(vm, a[0]) { p.want = (a[1] as i32, a[2] as i32) } NOTHING }),
        ("input", |vm, a, _| { if let Some(f) = flow(vm, a[0]) { (f.at, f.end) = (a[1] as i32 as usize, a[2] as i32 as usize) } NOTHING }),
        ("inflate", |vm, a, _| match through(vm, a, unpack)? { Ok(n) => i(n as i32), Err(why) => Err(vm.throw("java/util/zip/DataFormatException", why)) }),
        ("deflate", |vm, a, _| i(through(vm, a, |f, b, to| pack(f, b, to, a[5] as i32))? as i32)),
        ("finish", |vm, a, _| { if let Some(Flow { work: Some(Work::Out(p)), .. }) = flow(vm, a[0]) { p.finish = true } NOTHING }),
        ("dictionary", |vm, a, _| {
            let b = some(vm, a, 1)?.to_vec();
            match flow(vm, a[0]) { Some(f) if f.work.is_some() => if dictionary(f, &b) { NOTHING } else { Err(vm.throw("java/lang/IllegalArgumentException", "")) }, _ => Err(closed(vm, a[0])) }
        }),
        // What is left of the input, is it at its end, is a dictionary missing, the sum, all that came in, all that went out.
        ("tell", |vm, a, _| {
            let v = flow(vm, a[0]).and_then(|f| {
                let open = f.work.is_some();
                Some(match a[1] as i32 { 0 => f.end.saturating_sub(f.at) as i64, 1 => f.over as i64, 2 => matches!(&f.work, Some(Work::In(u)) if u.part == Part::Wanted) as i64, 3 if open => f.sum as i64, 4 if open => f.taken as i64, 5 if open => f.given as i64, _ => return None })
            });
            v.map_or_else(|| Err(closed(vm, a[0])), l)
        }),
        ("reset", |vm, a, _| match flow(vm, a[0]) { Some(f) if f.work.is_some() => { f.reset(); NOTHING } _ => Err(closed(vm, a[0])) }),
        ("end", |vm, a, _| { if let Some(f) = flow(vm, a[0]) { f.work = None } NOTHING }),

        // The directory of a ZIP file, which is kept with the object. How many entries it has.
        ("index", |vm, a, _| {
            let Some(f) = vm.fd(r(a[1])).map(|f| f.file.as_raw_fd()) else { return Err(vm.throw("java/io/IOException", "read failed: EBADF (Bad file descriptor)")) };
            // SAFETY: the file is only read, and not closed.
            let file = std::mem::ManuallyDrop::new(unsafe { <std::fs::File as std::os::fd::FromRawFd>::from_raw_fd(f) });
            match Index::read(&file) {
                Ok(Ok(x)) => { let n = x.entries.len(); vm.heap.since += x.b.len() * 2 + n * 64; *vm.dm(r(a[0])) = Data::Any(Box::new(x)); i(n as i32) }
                Ok(Err(why)) => Err(vm.throw("java/util/zip/ZipException", why)),
                Err(e) => Err(vm.throw("java/io/IOException", &e.to_string())),
            }
        }),
        ("find", |vm, a, _| i(index(vm, a[0]).and_then(|x| x.names.get(all(vm, a[1])).map(|n| *n as i32)).unwrap_or(-1))),
        ("facts", |vm, a, _| {
            let v = index(vm, a[0]).and_then(|x| x.facts(a[1] as i32 as usize));
            if let (Some(v), Data::Longs(to)) = (v, vm.dm(r(a[2]))) { for (t, v) in to.iter_mut().zip(v) { *t = v } }
            NOTHING
        }),
        // Name, extra data or comment of an entry; the comment of the whole for entry -1. Null if there is none.
        ("part", |vm, a, _| {
            let b = index(vm, a[0]).and_then(|x| Some(match a[1] as i32 { -1 => x.comment.clone(), n => x.b[parts(&x.b, *x.entries.get(n as usize)?)?.get(a[2] as usize)?.clone()].to_vec() })).filter(|b| !b.is_empty());
            match b { Some(b) => o(vm.new_bytes(&b)), None => NOTHING }
        }),
        ("toDos", |_, a, _| l(to_dos(a[0] as i64))),
        ("fromDos", |_, a, _| l(from_dos(a[0] as i64))),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;

    struct Dice(u64);
    impl Dice { fn next(&mut self, n: usize) -> usize { let x = &mut self.0; *x ^= *x << 13; *x ^= *x >> 7; *x ^= *x << 17; (*x >> 5) as usize % n.max(1) } }
    fn some(d: &mut Dice, n: usize) -> Vec<u8> { match d.next(3) { 0 => vec![7; n], 1 => (0..n).map(|_| d.next(256) as u8).collect(), _ => (0..n).map(|k| if d.next(9) > 0 { b"the crown has nine points"[k % 25] } else { d.next(256) as u8 }).collect() } }
    fn inflater(raw: bool) -> Flow { Flow::new(raw, Some(Unpack::work(raw))) }
    fn deflater(level: i32, raw: bool) -> Flow { Flow::new(raw, Some(Pack::work((level, 0)))) }

    #[test] fn sums() {
        assert_eq!((crc(&CRC32, 0, b"123456789"), crc(&CRC32C, 0, b"123456789"), adler(1, b"123456789")), (0xCBF4_3926, 0xE306_9283, 0x091E_01DE));
        let b = some(&mut Dice(9), 20000);
        for (from, to) in [(0, 0), (0, 7), (1, 9), (3, 20), (5, 5558), (0, 20000)] {
            let one = |t| !b[from..to].iter().fold(!0u32, |c: u32, b| (0..8).fold(c ^ *b as u32, |c, _| c >> 1 ^ if c & 1 != 0 { t } else { 0 }));
            let mid = from + (to - from) / 3;
            assert_eq!(crc(&CRC32, crc(&CRC32, 0, &b[from..mid]), &b[mid..to]), one(0xEDB8_8320));
            assert_eq!(crc(&CRC32C, crc(&CRC32C, 0, &b[from..mid]), &b[mid..to]), one(0x82F6_3B78));
            let (x, y) = b[from..to].iter().fold((1u64, 0u64), |(x, y), b| { let x = (x + *b as u64) % 65521; (x, (y + x) % 65521) });
            assert_eq!(adler(adler(1, &b[from..mid]), &b[mid..to]) as u64, y << 16 | x);
        }
    }

    /// Any data in any pieces, with flushes, other levels and dictionaries on the way.
    #[test] fn there_and_back() {
        let mut d = Dice(77);
        for turn in 0..300 {
            let (raw, size) = (d.next(2) == 0, [0, 1, 50, 3000, 100_000][d.next(5)]);
            let (b, name) = (some(&mut d, size), some(&mut d, [0, 0, 40, 40000][turn % 4]));
            let (mut p, mut u) = (deflater(d.next(11) as i32 - 1, raw), inflater(raw));
            if !name.is_empty() { assert!(dictionary(&mut p, &name)); if raw { assert!(dictionary(&mut u, &name)) } }
            let (mut packed, mut out): (Vec<u8>, Vec<u8>) = (vec![], vec![]);
            let (step, room) = (1 + d.next(size + 1), 1 + d.next(size / 4 + 9));
            let mut t = vec![0; room];
            for _ in 0..1_000_000 {
                if p.over { break }
                if p.at == p.end { p.end = b.len().min(p.at + step); if p.at == p.end { if let Some(Work::Out(p)) = &mut p.work { p.finish = true } } }
                if d.next(50) == 0 { if let Some(Work::Out(p)) = &mut p.work { p.want = (d.next(11) as i32 - 1, d.next(3) as i32) } }
                let n = pack(&mut p, &b, &mut t, [NONE, NONE, 2, FULL][d.next(4)]);
                packed.extend(&t[..n]);
            }
            assert!(p.over && p.taken == b.len() as u64 && p.given == packed.len() as u64);
            let end = packed.len();
            packed.extend([1, 2, 3]);
            for _ in 0..1_000_000 {
                if u.over { break }
                if u.at == u.end { u.end = packed.len().min(u.at + step) }
                let n = unpack(&mut u, &packed, &mut t).unwrap();
                out.extend(&t[..n]);
                if matches!(&u.work, Some(Work::In(u)) if u.part == Part::Wanted) { assert!(!dictionary(&mut u, b"another one") && dictionary(&mut u, &name)) }
            }
            assert!(u.over && u.at == end && out == b, "{turn}");
        }
    }
    /// Data that is wrong comes to an end, too.
    #[test] fn wrong_data() {
        let mut d = Dice(3);
        let good: Vec<Vec<u8>> = (0..6).map(|k| { let b = some(&mut d, 2000); let mut p = deflater([9, 6, 1, 0, 3, 9][k], false); p.end = b.len(); if let Some(Work::Out(p)) = &mut p.work { p.finish = true } let mut t = vec![0; 9000]; let n = pack(&mut p, &b, &mut t, NONE); t.truncate(n); t }).collect();
        let (mut bad, mut t) = (0, vec![0; 700]);
        for turn in 0..60_000 {
            let mut b = good[d.next(6)].clone();
            let raw = turn % 3 == 0;
            if turn % 5 == 0 { b = (0..300).map(|_| d.next(256) as u8).collect() } else { for _ in 0..1 + d.next(4) { let k = d.next(b.len()); b[k] ^= 1 << d.next(8) } }
            let mut u = inflater(raw);
            u.at = if raw { 2 } else { 0 };
            u.end = b.len().min(u.at + 1 + d.next(b.len()));
            for k in 0.. {
                assert!(k < 20_000);
                let room = 1 + d.next(t.len());
                match unpack(&mut u, &b, &mut t[..room]) { Err(_) => { bad += 1; assert!(unpack(&mut u, &b, &mut t).is_err()); break } Ok(n) => { assert!(n <= room); if u.over || n == 0 { break } } }
            }
        }
        assert!(bad > 30_000, "{bad}");
    }

    fn entry(name: &[u8], extra: &[u8], size: u32) -> Vec<u8> { let mut b = b"PK\x01\x02".to_vec(); b.extend([0; 6]); b.extend([8, 0, 0, 0, 0, 0, 9, 9, 9, 9]); b.extend(5u32.to_le_bytes()); b.extend(size.to_le_bytes()); b.extend((name.len() as u16).to_le_bytes()); b.extend((extra.len() as u16).to_le_bytes()); b.extend([1, 0]); b.extend([0; 12]); b.extend(name); b.extend(extra); b.push(b'c'); b }
    fn archive(entries: &[Vec<u8>], comment: &[u8]) -> Vec<u8> { let d = entries.concat(); let mut b = vec![1; 50]; b.extend(&d); b.extend(b"PK\x05\x06\0\0\0\0"); for _ in 0..2 { b.extend((entries.len() as u16).to_le_bytes()) } b.extend((d.len() as u32).to_le_bytes()); b.extend(40u32.to_le_bytes()); b.extend((comment.len() as u16).to_le_bytes()); b.extend(comment); b }
    #[test] fn directories() {
        let p = std::env::temp_dir().join(format!("azzroid-directory-{}.zip", std::process::id()));
        let read = |b: &[u8]| { std::fs::write(&p, b).unwrap(); Index::read(&std::fs::File::open(&p).unwrap()) };
        let big = [1u8, 0, 16, 0, 1, 2, 0, 0, 0, 0, 0, 0, 7, 0, 0, 0, 0, 0, 0, 0];
        let comment = b"PK\x05\x06 looks like an end, and is none";
        let b = archive(&[entry(b"one", b"", 5), entry(b"big", &big, u32::MAX), entry(b"", b"\x01", 0)], comment);
        let x = read(&b).unwrap().unwrap();
        // It begins ten bytes later than it says.
        assert_eq!((x.entries.len(), x.names.get(&b"big"[..]), x.start, &x.comment[..]), (3, Some(&1), 10, &comment[..]));
        assert_eq!((x.facts(0).unwrap(), x.facts(1).unwrap()[5], x.facts(3)), ([0, 8, 0, 0x0909_0909, 5, 5, 10], 513, None));
        let mut d = Dice(8);
        let (mut good, mut bad) = (0, 0);
        for turn in 0..4000 {
            let mut c = b.clone();
            if turn < b.len() { c.truncate(turn) } else { for _ in 0..1 + d.next(3) { let k = d.next(c.len()); c[k] = [0, 255, c[k] ^ 1, d.next(256) as u8][d.next(4)] } }
            match read(&c) { Ok(Ok(x)) => { good += 1; for n in 0..x.entries.len() { x.facts(n).unwrap(); parts(&x.b, x.entries[n]).unwrap(); } } _ => bad += 1 }
        }
        assert!(good > 1000 && bad > 300, "{good} {bad}");
        // A size that is only claimed takes no memory, and many ends take no time.
        let f = std::fs::File::create(&p).unwrap();
        f.set_len(1 << 40).unwrap();
        let mut c = b"PK\x05\x06\0\0\0\0\x01\0\x01\0\xfe\xff\xff\xff\0\0\0\0\0\0".to_vec();
        f.write_all_at(&c, (1 << 40) - 22).unwrap();
        assert_eq!(Index::read(&std::fs::File::open(&p).unwrap()).unwrap().err(), Some("invalid END header (bad central directory size)"));
        c[12..16].copy_from_slice(&(60u32 << 20).to_le_bytes());
        f.set_len(61 << 20).unwrap();
        for k in 0..2900 { let end = (61 << 20) - 64000 + k * 22; f.write_all_at(&c, end).unwrap(); f.write_all_at(b"PK\x01\x02", end - (60 << 20)).unwrap() }
        assert!(Index::read(&std::fs::File::open(&p).unwrap()).unwrap().is_err());
        std::fs::remove_file(p).unwrap();
    }
    #[test] fn time_in_zip_files() {
        for t in [315_619_200_000, 1_700_000_000_000, 1_711_843_200_000, 1_729_987_200_000, 4_354_000_000_000] { assert_eq!(from_dos(to_dos(t)), t) }
        assert_eq!((to_dos(0), to_dos(i64::MAX), to_dos(i64::MIN)), (-1, -1, -1));
        for t in [0, -1, i64::MAX, i64::MIN, u32::MAX as i64] { from_dos(t); }
    }
}
