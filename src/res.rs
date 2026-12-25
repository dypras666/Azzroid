//! Android's binary resources: string pools, compiled XML, and the resource table (resources.arsc).
use std::collections::HashMap;
use std::rc::Rc;

pub fn u8_at(d: &[u8], o: usize) -> Option<u8> { d.get(o).copied() }
pub fn u16_at(d: &[u8], o: usize) -> Option<u16> { Some(u16::from_le_bytes(d.get(o..o.checked_add(2)?)?.try_into().ok()?)) }
pub fn u32_at(d: &[u8], o: usize) -> Option<u32> { Some(u32::from_le_bytes(d.get(o..o.checked_add(4)?)?.try_into().ok()?)) }

/// A typed value as it is stored: its type byte, and 32 bits.
#[derive(Clone, Copy, Debug, PartialEq, Default)]
pub struct Raw { pub ty: u8, pub data: u32 }
pub const REF: u8 = 1; pub const ATTR: u8 = 2; pub const STR: u8 = 3; pub const FLOAT: u8 = 4; pub const DIMEN: u8 = 5; pub const FRACTION: u8 = 6;
pub const DEC: u8 = 0x10; pub const BOOL: u8 = 0x12; pub const COLOR: u8 = 0x1c;

impl Raw {
    pub fn is_color(&self) -> bool { (0x1c..=0x1f).contains(&self.ty) }
    pub fn is_int(&self) -> bool { (0x10..=0x1f).contains(&self.ty) }
    /// The number in a dimension or fraction, without its unit.
    pub fn complex(&self) -> f32 {
        const M: [f32; 4] = [1.0 / 256.0, 1.0 / 32768.0, 1.0 / 8388608.0, 1.0 / 2147483648.0];
        (self.data & 0xffff_ff00) as i32 as f32 * M[(self.data >> 4 & 3) as usize]
    }
    pub fn pixels(&self, density: f32) -> f32 {
        let v = self.complex();
        match self.data & 15 { 0 => v, 1 | 2 => v * density, 3 => v * 160.0 * density / 72.0, 4 => v * 160.0 * density, 5 => v * 160.0 * density / 25.4, _ => v }
    }
}

struct Pool { d: Vec<u8>, off: Vec<u32>, base: usize, utf8: bool }
impl Pool {
    fn new(d: &[u8]) -> Option<Pool> {
        let (n, flags, base, head) = (u32_at(d, 8)? as usize, u32_at(d, 16)?, u32_at(d, 20)? as usize, u16_at(d, 2)? as usize);
        if n > d.len() / 4 { return None }
        Some(Pool { off: (0..n).map(|i| u32_at(d, head + 4 * i)).collect::<Option<_>>()?, d: d.to_vec(), base, utf8: flags & 0x100 != 0 })
    }
    fn get(&self, i: u32) -> Option<String> {
        let mut o = self.base + *self.off.get(i as usize)? as usize;
        if self.utf8 {
            o += if u8_at(&self.d, o)? & 0x80 != 0 { 2 } else { 1 };
            let a = u8_at(&self.d, o)? as usize;
            let n = if a & 0x80 != 0 { o += 2; (a & 0x7f) << 8 | u8_at(&self.d, o - 1)? as usize } else { o += 1; a };
            Some(String::from_utf8_lossy(self.d.get(o..o + n)?).into_owned())
        } else {
            let a = u16_at(&self.d, o)? as usize;
            let n = if a & 0x8000 != 0 { o += 4; (a & 0x7fff) << 16 | u16_at(&self.d, o - 2)? as usize } else { o += 2; a };
            let u: Vec<u16> = self.d.get(o..o + n * 2)?.chunks(2).map(|c| u16::from_le_bytes([c[0], c[1]])).collect();
            Some(String::from_utf16_lossy(&u))
        }
    }
    fn all(&self) -> Vec<Rc<str>> { (0..self.off.len() as u32).map(|i| self.get(i).unwrap_or_default().into()).collect() }
}

#[derive(Clone, Debug)]
pub struct Attr { pub name: Rc<str>, pub id: u32, pub text: Option<Rc<str>>, pub val: Raw }

#[derive(Clone, Debug, Default)]
pub struct Node { pub name: Rc<str>, pub attrs: Rc<Vec<Attr>>, pub kids: Vec<Node>, pub text: String }

impl Node {
    pub fn attr(&self, name: &str) -> Option<&Attr> { self.attrs.iter().find(|a| &*a.name == name) }
    pub fn find<'a>(&'a self, tag: &'a str) -> impl Iterator<Item = &'a Node> { self.kids.iter().filter(move |k| &*k.name == tag) }
}

/// Walk the chunks between two offsets: (type, header size, start, end).
fn chunks(d: &[u8], mut at: usize, end: usize) -> impl Iterator<Item = (u16, usize, usize, usize)> + '_ {
    std::iter::from_fn(move || {
        if at + 8 > end { return None }
        let (t, h, n) = (u16_at(d, at)?, u16_at(d, at + 2)? as usize, u32_at(d, at + 4)? as usize);
        if n < 8 || h < 8 || at + n > end { return None }
        at += n;
        Some((t, h, at - n, at))
    })
}

pub fn parse_xml(d: &[u8]) -> Option<Node> {
    if u16_at(d, 0)? != 3 { return None }
    let (mut strings, mut ids) = (vec![], vec![]);
    let mut stack = vec![Node::default()];
    let names = attr_names();
    for (t, h, a, e) in chunks(d, u16_at(d, 2)? as usize, d.len()) {
        match t {
            1 => strings = Pool::new(&d[a..e])?.all(),
            0x180 => ids = (a + h..e).step_by(4).filter_map(|o| u32_at(d, o)).collect(),
            0x102 => {
                let x = a + h;
                let s = |i: u32| strings.get(i as usize).cloned();
                let (first, size, n) = (u16_at(d, x + 8)? as usize, u16_at(d, x + 10)? as usize, u16_at(d, x + 12)? as usize);
                let mut attrs = vec![];
                for i in 0..n {
                    let o = x + first + i * size;
                    let ni = u32_at(d, o + 4)?;
                    let id = ids.get(ni as usize).copied().unwrap_or(0);
                    let val = Raw { ty: u8_at(d, o + 15)?, data: u32_at(d, o + 16)? };
                    // Shrunk apps may drop attribute names; the numbers still say which one it is.
                    let name = s(ni).filter(|n| !n.is_empty()).or_else(|| names.get(&id).map(|n| (*n).into())).unwrap_or_else(|| "".into());
                    attrs.push(Attr { name, id, text: s(u32_at(d, o + 8)?).or_else(|| if val.ty == STR { s(val.data) } else { None }), val });
                }
                if stack.len() > 200 { return None }
                stack.push(Node { name: s(u32_at(d, x + 4)?)?, attrs: Rc::new(attrs), kids: vec![], text: String::new() });
            }
            0x103 => { let n = stack.pop()?; stack.last_mut()?.kids.push(n) }
            0x104 => if let Some(s) = strings.get(u32_at(d, a + h)? as usize) { stack.last_mut()?.text.push_str(s) },
            _ => {}
        }
    }
    stack.first_mut()?.kids.pop()
}

thread_local!(static ATTRS: Rc<HashMap<u32, &'static str>> = Rc::new(table(include_str!("../assets/attrs.txt"))));
fn table(s: &'static str) -> HashMap<u32, &'static str> { s.lines().filter_map(|l| { let (a, b) = l.split_once(' ')?; Some((u32::from_str_radix(a, 16).ok()?, b)) }).collect() }
/// Android's own attributes by number.
pub fn attr_names() -> Rc<HashMap<u32, &'static str>> { ATTRS.with(|a| a.clone()) }
pub fn system_style(id: u32) -> Option<&'static str> { include_str!("../assets/styles.txt").lines().find_map(|l| { let (a, b) = l.split_once(' ')?; (u32::from_str_radix(a, 16).ok()? == id).then_some(b) }) }

#[derive(Clone, Debug)]
pub enum Item { One(Raw), Bag { parent: u32, items: Vec<(u32, Raw)> } }

#[derive(Clone, Default, Debug)]
struct Config { lang: [u8; 2], region: [u8; 2], script: [u8; 4], orient: u8, density: u16, sdk: u16, small: u16, w: u16, h: u16, ui: u8, layout: u8 }

/// What the device looks like, for choosing between alternatives of a resource.
#[derive(Clone, Copy)]
pub struct Device { pub w: i32, pub h: i32, pub density: f32, pub tv: bool, pub night: bool, /** As a resource table writes them; see `packed`. */ pub lang: [u8; 2], pub region: [u8; 2] }

/// The code of a language or a country in two bytes. Codes of three letters use the first bit to be told apart.
pub fn packed(code: &str) -> [u8; 2] {
    match *code.as_bytes() {
        [a, b] => [a, b],
        [a, b, c] => { let n = |x: u8| x.wrapping_sub(b'a') & 31; [0x80 | n(c) << 2 | n(b) >> 3, n(b) << 5 | n(a)] }
        _ => [0, 0],
    }
}

impl Config {
    fn parse(d: &[u8]) -> Option<Config> {
        let n = u32_at(d, 0)? as usize;
        let b = |o: usize| if o < n { u8_at(d, o).unwrap_or(0) } else { 0 };
        let s = |o: usize| b(o) as u16 | (b(o + 1) as u16) << 8;
        Some(Config { lang: [b(8), b(9)], region: [b(10), b(11)], script: [b(36), b(37), b(38), b(39)], orient: b(12), density: s(14), sdk: s(24), layout: b(28), ui: b(29), small: s(30), w: s(32), h: s(34) })
    }
    /// How well the language fits, `None` if it is another one. Android's order: the same country, the language alone, the
    /// language of another country, and then what the app has for every language.
    fn speaks(&self, v: &Device) -> Option<i64> {
        const ANY: i64 = 2;
        if self.lang == [0, 0] { return Some(ANY) }
        // Three languages have an old code, which tools for Android still write.
        let new = |l: [u8; 2]| match &l { b"in" => *b"id", b"iw" => *b"he", b"ji" => *b"yi", b"tl" => packed("fil"), _ => l };
        if new(self.lang) != new(v.lang) { return None }
        // Who reads the Chinese of China does not necessarily read that of Taiwan, and the other way round.
        let old = |region: &[u8; 2], script: &[u8; 4]| script == b"Hant" || *script == [0; 4] && matches!(region, b"TW" | b"HK" | b"MO");
        if &self.lang == b"zh" && old(&self.region, &self.script) != old(&v.region, &[0; 4]) { return None }
        Some(if self.region == v.region && self.region != [0, 0] { 6 } else if self.region == [0, 0] { if self.script == [0; 4] { 5 } else { 4 } }
            // What an app has for every language is mostly American English.
            else if &self.lang == b"en" && &v.region == b"US" { ANY - 1 } else { 3 })
    }
    /// `None` if it does not fit the device, otherwise how well it does.
    fn score(&self, v: &Device) -> Option<i64> {
        let (w, h) = ((v.w as f32 / v.density) as u16, (v.h as f32 / v.density) as u16);
        let mut s = 0i64;
        s += self.speaks(v)? << 40;
        if self.sdk > SDK || self.small > w.min(h) || self.w > w || self.h > h { return None }
        if self.layout & 0xc0 == 0x80 { return None } // right-to-left
        if self.layout & 15 > 2 && w.min(h) < 480 { return None }
        match self.orient { 1 if v.w > v.h => return None, 2 if v.w <= v.h => return None, 1 | 2 => s += 1 << 24, _ => {} }
        match self.ui & 15 { 0 => {} 1 => {} 4 if v.tv => s += 1 << 25, _ => return None }
        match self.ui >> 4 & 3 { 2 if !v.night => return None, 1 if v.night => return None, 0 => {} _ => s += 1 << 23 }
        s += (self.small as i64) << 26;
        s += ((self.w + self.h / 2) as i64) << 12;
        let want = v.density * 160.0;
        s += match self.density { 0 => 600, 0xfffe => 1100, 0xffff => 500, d if d as f32 >= want => 1000 - ((d as f32 - want) / 4.0) as i64, d => 400 + d as i64 / 4 };
        Some(s * 64 + self.sdk as i64)
    }
}
pub const SDK: u16 = 34;

type Entries = HashMap<u16, Item>;
struct Package { types: Vec<Rc<str>>, keys: Vec<Rc<str>>, values: HashMap<u8, Vec<(Config, Entries)>>, key_of: HashMap<u32, u32> }

#[derive(Default)]
pub struct Table { strings: Vec<Rc<str>>, packages: HashMap<u8, Package>, by_name: HashMap<String, u32> }

impl Table {
    pub fn parse(d: &[u8]) -> Option<Table> {
        let mut t = Table::default();
        for (ty, _, a, e) in chunks(d, u16_at(d, 2)? as usize, d.len()) {
            if ty == 1 { t.strings = Pool::new(&d[a..e])?.all() }
            if ty == 0x200 { let (id, p) = Self::package(&d[a..e])?; t.packages.insert(id, p); }
        }
        for (pid, p) in &t.packages {
            for (id, key) in &p.key_of {
                let ty = p.types.get((id >> 16) as usize - 1);
                if let (Some(ty), Some(k)) = (ty, p.keys.get(*key as usize)) { t.by_name.insert(format!("{ty}/{k}"), (*pid as u32) << 24 | id); }
            }
        }
        Some(t)
    }

    fn package(d: &[u8]) -> Option<(u8, Package)> {
        let id = u32_at(d, 8)? as u8;
        let mut p = Package { types: vec![], keys: vec![], values: HashMap::new(), key_of: HashMap::new() };
        let (tp, kp) = (u32_at(d, 268)? as usize, u32_at(d, 276)? as usize);
        for (ty, h, a, e) in chunks(d, u16_at(d, 2)? as usize, d.len()) {
            if ty == 1 {
                let all = Pool::new(&d[a..e])?.all();
                if a == tp { p.types = all } else if a == kp { p.keys = all }
            }
            if ty != 0x201 { continue }
            let (tid, flags, n, start) = (u8_at(d, a + 8)?, u8_at(d, a + 9)?, u32_at(d, a + 12)? as usize, a + u32_at(d, a + 16)? as usize);
            if tid == 0 { continue }
            let cfg = Config::parse(d.get(a + 20..a + h)?)?;
            let mut out = Entries::new();
            for i in 0..n {
                let (i, o) = if flags & 1 != 0 { let o = a + h + 4 * i; (u16_at(d, o)?, u16_at(d, o + 2)? as usize * 4) }
                    else if flags & 2 != 0 { match u16_at(d, a + h + 2 * i)? { 0xffff => continue, o => (i as u16, o as usize * 4) } }
                    else { match u32_at(d, a + h + 4 * i)? { 0xffff_ffff => continue, o => (i as u16, o as usize) } };
                let o = start + o;
                let f = u16_at(d, o + 2)?;
                let raw = |o: usize| Some(Raw { ty: u8_at(d, o + 3)?, data: u32_at(d, o + 4)? });
                let (key, item) = if f & 8 != 0 { (u16_at(d, o)? as u32, Item::One(Raw { ty: (f >> 8) as u8, data: u32_at(d, o + 4)? })) }
                    else if f & 1 != 0 {
                        let m = u32_at(d, o + 12)? as usize;
                        if m > d.len() / 12 { return None }
                        let q = o + u16_at(d, o)? as usize;
                        (u32_at(d, o + 4)?, Item::Bag { parent: u32_at(d, o + 8)?, items: (0..m).map(|j| Some((u32_at(d, q + 12 * j)?, raw(q + 12 * j + 4)?))).collect::<Option<_>>()? })
                    } else { (u32_at(d, o + 4)?, Item::One(raw(o + u16_at(d, o)? as usize)?)) };
                p.key_of.insert((tid as u32) << 16 | i as u32, key);
                out.insert(i, item);
            }
            p.values.entry(tid).or_default().push((cfg, out));
        }
        Some((id, p))
    }

    pub fn string(&self, i: u32) -> Option<Rc<str>> { self.strings.get(i as usize).cloned() }
    pub fn id(&self, name: &str) -> Option<u32> { self.by_name.get(name).copied() }
    /// "layout/main" for a resource number.
    pub fn name(&self, id: u32) -> Option<String> {
        let p = self.packages.get(&((id >> 24) as u8))?;
        Some(format!("{}/{}", p.types.get((id >> 16 & 255) as usize - 1)?, p.keys.get(*p.key_of.get(&(id & 0xff_ffff))? as usize)?))
    }
    pub fn lookup(&self, id: u32, v: &Device) -> Option<&Item> {
        let p = self.packages.get(&((id >> 24) as u8))?;
        let c = p.values.get(&((id >> 16) as u8))?;
        let of = |s: &dyn Fn(&Config) -> Option<i64>| c.iter().filter_map(|(c, e)| Some((s(c)?, e.get(&(id as u16))?))).max_by_key(|x| x.0).map(|x| x.1);
        // Rather anything than nothing: some apps ship a value only for other languages or screens.
        of(&|c| c.score(v)).or_else(|| of(&|c| Some(-(c.sdk as i64) - if c.lang == *b"en" { 0 } else { 100 })))
    }
}

#[cfg(test)]
mod languages {
    use super::*;
    /// The alternative that a device takes, of those with these languages: `en-GB`, `zh+Hant`, or nothing for all of them.
    fn taken<'a>(lang: &str, region: &str, all: &[&'a str]) -> &'a str {
        let v = Device { w: 360, h: 640, density: 1.0, tv: false, night: false, lang: packed(lang), region: packed(region) };
        let config = |s: &str| {
            let (s, script) = s.split_once('+').unwrap_or((s, ""));
            let (l, r) = s.split_once('-').unwrap_or((s, ""));
            Config { lang: packed(l), region: packed(r), script: script.as_bytes().try_into().unwrap_or([0; 4]), ..Default::default() }
        };
        all.iter().filter_map(|s| Some((config(s).score(&v)?, *s))).max_by_key(|x| x.0).map_or("none", |x| x.1)
    }
    #[test] fn the_language_of_the_device_is_taken() {
        let all = ["", "in", "de", "pt-PT", "pt-BR", "en-GB", "fil", "iw"];
        for (lang, region, want) in [("id", "ID", "in"), ("en", "US", ""), ("en", "GB", "en-GB"), ("fr", "FR", ""), ("de", "DE", "de"), ("pt", "BR", "pt-BR"), ("fil", "PH", "fil"), ("tl", "PH", "fil"), ("he", "", "iw")] { assert_eq!(taken(lang, region, &all), want, "{lang}-{region}") }
        assert_eq!(taken("es", "ES", &["", "es-US"]), "es-US");
        assert_eq!(taken("es", "ES", &["", "es-US", "es"]), "es");
        assert_eq!(taken("zh", "CN", &["", "zh-TW", "zh+Hant"]), "");
        assert_eq!(taken("zh", "CN", &["", "zh-TW", "zh+Hans"]), "zh+Hans");
        assert_eq!(taken("zh", "TW", &["", "zh-CN", "zh-TW"]), "zh-TW");
        assert_eq!(taken("en", "US", &["in"]), "none");
    }
}
