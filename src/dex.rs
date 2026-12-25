//! Reads classes.dex: the tables, each class's fields, methods and code, and annotations.
use crate::res::{u16_at, u32_at, u8_at};
use std::rc::Rc;

pub struct Dex {
    d: Vec<u8>,
    strings: (usize, usize), types: Vec<u32>, protos: Vec<(u32, Vec<u16>)>, pub fields: Vec<(u16, u16, u32)>, pub methods: Vec<(u16, u16, u32)>,
    pub classes: Vec<ClassDef>,
    /** How much more may be unpacked; see `spend`. */ left: std::cell::Cell<usize>,
}

#[derive(Clone)]
pub struct ClassDef { pub ty: u32, pub flags: u32, pub sup: Option<u32>, pub ifaces: Vec<u16>, notes: usize, data: usize, statics: usize }

pub struct FieldDef { pub index: u32, pub flags: u32 }
pub struct MethodDef { pub index: u32, pub flags: u32, pub code: Option<Rc<Code>> }
pub struct ClassData { pub sfields: Vec<FieldDef>, pub ifields: Vec<FieldDef>, pub methods: Vec<MethodDef> }

pub struct Try { pub start: u32, pub end: u32, pub handlers: Vec<(u32, u32)>, pub any: Option<u32> }
pub struct Code { pub dex: usize, pub regs: usize, pub ins: usize, pub insns: Vec<u16>, pub tries: Vec<Try> }

/// A constant from the static values of a class or from an annotation. Everything but `Bits` is a number in one of the tables.
pub enum Const { Bits(u64), Str(u32), Type(u32), Method(u32), Enum(u32), Array(Vec<Const>), Note(Note), Null }

/// An annotation. `seen` says for whom it is: 0 for tools, 1 for the app, 2 for the machine (what class files have attributes for).
pub struct Note { pub seen: u8, pub ty: u32, pub values: Vec<(u32, Const)> }
impl Note { pub fn get(&self, d: &Dex, name: &str) -> Option<&Const> { self.values.iter().find(|v| d.string(v.0) == name).map(|v| &v.1) } }
/// What an annotation can be on. Fields and methods go by their number in the tables.
#[derive(Clone, Copy)]
pub enum Of { Class, Field(u32), Method(u32) }

/// No annotations take up more than this many bytes, and no method has more handlers of exceptions: a damaged file could
/// have a list that names the same large one again and again.
const MOST: usize = 1 << 20;

fn uleb(d: &[u8], o: &mut usize) -> Option<u32> {
    let (mut r, mut s) = (0u32, 0);
    loop {
        let b = u8_at(d, *o)?;
        *o += 1;
        if s < 32 { r |= ((b & 0x7f) as u32) << s }
        if b & 0x80 == 0 { return Some(r) }
        s += 7;
    }
}
fn sleb(d: &[u8], o: &mut usize) -> Option<i32> {
    let (mut r, mut s) = (0i64, 0);
    loop {
        let b = u8_at(d, *o)?;
        *o += 1;
        if s < 35 { r |= ((b & 0x7f) as i64) << s }
        s += 7;
        if b & 0x80 == 0 { if b & 0x40 != 0 && s < 64 { r |= -1i64 << s } return Some(r as i32) }
    }
}

impl Dex {
    pub fn parse(d: Vec<u8>) -> Option<Dex> {
        if !d.starts_with(b"dex\n") { return None }
        let pair = |o: usize| Some((u32_at(&d, o)? as usize, u32_at(&d, o + 4)? as usize));
        let (strings, (tn, to), (pn, po), (fnn, fo), (mn, mo), (cn, co)) = (pair(56)?, pair(64)?, pair(72)?, pair(80)?, pair(88)?, pair(96)?);
        if [tn, pn, fnn, mn, cn, strings.0].iter().any(|n| *n > d.len() / 4) { return None }
        let left = std::cell::Cell::new(MOST << 4);
        let list = |o: usize| -> Option<Vec<u16>> { if o == 0 { return Some(vec![]) } let n = u32_at(&d, o)? as usize; left.set(left.get().checked_sub(n)?); (0..n).map(|i| u16_at(&d, o + 4 + 2 * i)).collect() };
        let types = (0..tn).map(|i| u32_at(&d, to + 4 * i)).collect::<Option<Vec<_>>>()?;
        // Names may overlap in a file that somebody made by hand: together they must not be longer than it.
        let mut names = d.len();
        for t in &types { if let Some(mut o) = u32_at(&d, strings.1 + 4 * *t as usize).filter(|_| (*t as usize) < strings.0).map(|o| o as usize) { names = names.checked_sub(uleb(&d, &mut o).unwrap_or(0) as usize)? } }
        let protos = (0..pn).map(|i| Some((u32_at(&d, po + 12 * i + 4)?, list(u32_at(&d, po + 12 * i + 8)? as usize)?))).collect::<Option<_>>()?;
        let ids = |n: usize, o: usize| (0..n).map(|i| Some((u16_at(&d, o + 8 * i)?, u16_at(&d, o + 8 * i + 2)?, u32_at(&d, o + 8 * i + 4)?))).collect::<Option<Vec<_>>>();
        let (fields, methods) = (ids(fnn, fo)?, ids(mn, mo)?);
        let classes = (0..cn).map(|i| {
            let o = co + 32 * i;
            let u = |k: usize| u32_at(&d, o + 4 * k);
            Some(ClassDef { ty: u(0)?, flags: u(1)?, sup: Some(u(2)?).filter(|s| *s != u32::MAX), ifaces: list(u(3)? as usize)?, notes: u(5)? as usize, data: u(6)? as usize, statics: u(7)? as usize })
        }).collect::<Option<_>>()?;
        let left = std::cell::Cell::new((MOST + d.len()) << 4);
        Some(Dex { strings, types, protos, fields, methods, classes, left, d })
    }

    /// DEX strings are "modified UTF-8": each UTF-16 unit is encoded by itself.
    pub fn string16(&self, i: u32) -> Vec<u16> { self.str16(i).unwrap_or_default() }
    fn str16(&self, i: u32) -> Option<Vec<u16>> {
        if i as usize >= self.strings.0 { return None }
        let mut o = u32_at(&self.d, self.strings.1 + 4 * i as usize)? as usize;
        let n = uleb(&self.d, &mut o)? as usize;
        let mut out = Vec::with_capacity(n.min(self.d.len()));
        loop {
            let a = u8_at(&self.d, o)? as u16;
            let b = |k: usize| u8_at(&self.d, o + k).map(|x| x as u16 & 0x3f);
            match a {
                0 => return Some(out),
                _ if out.len() == n => return None,
                0x01..=0x7f => { out.push(a); o += 1 }
                0xc0..=0xdf => { out.push((a & 0x1f) << 6 | b(1)?); o += 2 }
                _ => { out.push((a & 0x0f) << 12 | b(1)? << 6 | b(2)?); o += 3 }
            }
        }
    }
    /// Classes are unpacked once. A file in which many of them are the same bytes is only there to fill the memory: false if this was too much.
    pub fn spend(&self, n: usize) -> bool { match self.left.get().checked_sub(n) { Some(n) => { self.left.set(n); true } None => false } }
    pub fn string(&self, i: u32) -> String { String::from_utf16_lossy(&self.string16(i)) }
    pub fn type_name(&self, i: u32) -> String { self.types.get(i as usize).map(|s| self.string(*s)).unwrap_or_default() }
    pub fn type_count(&self) -> usize { self.types.len() }
    pub fn string_count(&self) -> usize { self.strings.0 }
    /// Parameter types and return type.
    pub fn proto(&self, i: u32) -> (Vec<String>, String) {
        self.protos.get(i as usize).map(|(r, p)| (p.iter().map(|t| self.type_name(*t as u32)).collect(), self.type_name(*r))).unwrap_or_default()
    }

    /// The members of a class; the code of its methods only for whoever says which file this is.
    pub fn class_data(&self, c: &ClassDef, dex: Option<usize>) -> Option<ClassData> {
        let mut r = ClassData { sfields: vec![], ifields: vec![], methods: vec![] };
        if c.data == 0 { return Some(r) }
        let (d, mut o) = (&self.d[..], c.data);
        let n: Vec<u32> = (0..4).map(|_| uleb(d, &mut o)).collect::<Option<_>>()?;
        for (k, n) in n.into_iter().enumerate() {
            let mut index = 0u32;
            for _ in 0..n {
                index = index.wrapping_add(uleb(d, &mut o)?);
                let flags = uleb(d, &mut o)?;
                match k {
                    0 => r.sfields.push(FieldDef { index, flags }),
                    1 => r.ifields.push(FieldDef { index, flags }),
                    _ => { let at = uleb(d, &mut o)? as usize; r.methods.push(MethodDef { index, flags, code: match dex { Some(dex) if at != 0 => Some(Rc::new(self.code(at, dex)?)), _ => None } }) }
                }
            }
        }
        Some(r)
    }

    fn code(&self, o: usize, dex: usize) -> Option<Code> {
        let d = &self.d[..];
        let (regs, ins, tn, n) = (u16_at(d, o)? as usize, u16_at(d, o + 2)? as usize, u16_at(d, o + 6)? as usize, u32_at(d, o + 12)? as usize);
        let insns: Vec<u16> = d.get(o + 16..o + 16 + n.checked_mul(2)?)?.chunks(2).map(|c| u16::from_le_bytes([c[0], c[1]])).collect();
        let t0 = o + 16 + 2 * n + if n % 2 == 1 { 2 } else { 0 };
        let h0 = t0 + 8 * tn;
        let (mut tries, mut left) = (vec![], MOST);
        for i in 0..tn {
            let t = t0 + 8 * i;
            let start = u32_at(d, t)?;
            let end = start + u16_at(d, t + 4)? as u32;
            let mut h = h0 + u16_at(d, t + 6)? as usize;
            let k = sleb(d, &mut h)?;
            left = left.checked_sub(k.unsigned_abs() as usize)?;
            let handlers = (0..k.unsigned_abs()).map(|_| Some((uleb(d, &mut h)?, uleb(d, &mut h)?))).collect::<Option<_>>()?;
            tries.push(Try { start, end, handlers, any: if k <= 0 { Some(uleb(d, &mut h)?) } else { None } });
        }
        if !self.spend(n + tries.iter().map(|t| 8 + t.handlers.len()).sum::<usize>()) { return None }
        Some(Code { dex, regs, ins, insns, tries })
    }

    pub fn statics(&self, c: &ClassDef) -> Vec<Const> {
        if c.statics == 0 { return vec![] }
        let mut o = c.statics;
        let n = uleb(&self.d, &mut o).unwrap_or(0);
        let mut v = vec![];
        for _ in 0..n { match self.constant(&mut o, self.d.len(), 0) { Some(c) => v.push(c), None => break } }
        v
    }

    /// The annotations of a class, or of one of its members.
    pub fn notes(&self, c: &ClassDef, of: Of) -> Vec<Note> {
        if c.notes == 0 { return vec![] }
        let at = match of { Of::Class => u32_at(&self.d, c.notes).map(|o| o as usize), Of::Field(i) => self.listed(c, 0, i), Of::Method(i) => self.listed(c, 1, i) };
        at.and_then(|o| self.note_set(o, &mut { MOST })).unwrap_or_default()
    }
    /// The annotations of each parameter of a method. The last ones may be all there are: what the compiler added in front has none.
    pub fn param_notes(&self, c: &ClassDef, m: u32) -> Vec<Vec<Note>> {
        let Some(o) = self.listed(c, 2, m) else { return vec![] };
        let (n, mut left) = (u32_at(&self.d, o).unwrap_or(0).min(255) as usize, MOST);
        (0..n).map(|i| u32_at(&self.d, o + 4 + 4 * i).and_then(|o| self.note_set(o as usize, &mut left)).unwrap_or_default()).collect()
    }
    /// Where the annotations of a field, a method or a method's parameters (table 0, 1, 2) are.
    fn listed(&self, c: &ClassDef, table: usize, index: u32) -> Option<usize> {
        if c.notes == 0 { return None }
        let u = |k: usize| u32_at(&self.d, c.notes + 4 * k).map(|x| x as usize);
        let n = [u(1)?, u(2)?, u(3)?];
        let first = 4 + 2 * n[..table].iter().sum::<usize>();
        (0..n[table]).map_while(|i| Some((u(first + 2 * i)?, u(first + 2 * i + 1)?))).find(|x| x.0 == index as usize).map(|x| x.1)
    }
    fn note_set(&self, o: usize, left: &mut usize) -> Option<Vec<Note>> {
        if o == 0 { return None }
        let mut v = vec![];
        for i in 0..u32_at(&self.d, o)? as usize {
            let from = u32_at(&self.d, o + 4 + 4 * i)? as usize;
            let mut at = from + 1;
            let mut note = self.note(&mut at, from + *left, 0)?;
            note.seen = u8_at(&self.d, from)?;
            *left = left.checked_sub(at - from)?;
            v.push(note);
        }
        Some(v)
    }
    fn note(&self, o: &mut usize, end: usize, depth: u32) -> Option<Note> {
        let (ty, n) = (uleb(&self.d, o)?, uleb(&self.d, o)?);
        Some(Note { seen: 1, ty, values: (0..n).map(|_| Some((uleb(&self.d, o)?, self.constant(o, end, depth + 1)?))).collect::<Option<_>>()? })
    }

    fn constant(&self, o: &mut usize, end: usize, depth: u32) -> Option<Const> {
        let h = u8_at(&self.d, *o)?;
        *o += 1;
        let (kind, arg) = (h & 31, (h >> 5) as usize);
        if depth > 32 || *o > end { return None }
        Some(match kind {
            0x1c => { let n = uleb(&self.d, o)?; Const::Array((0..n).map(|_| self.constant(o, end, depth + 1)).collect::<Option<_>>()?) }
            0x1d => Const::Note(self.note(o, end, depth)?),
            0x1e => Const::Null,
            0x1f => Const::Bits(arg as u64),
            _ => {
                let b = self.d.get(*o..*o + arg + 1)?;
                *o += arg + 1;
                let mut u = 0u64;
                for (i, x) in b.iter().enumerate() { u |= (*x as u64) << (8 * i) }
                let bits = 8 * (arg as u32 + 1);
                match kind {
                    0 | 2 | 4 => Const::Bits((((u << (64 - bits)) as i64 >> (64 - bits)) as i32) as u32 as u64),
                    3 => Const::Bits(u),
                    6 => Const::Bits(((u << (64 - bits)) as i64 >> (64 - bits)) as u64),
                    // Floating-point constants are stored without their trailing zero bytes.
                    0x10 => Const::Bits((u << (32 - bits.min(32))) & 0xffff_ffff),
                    0x11 => Const::Bits(u << (64 - bits)),
                    0x17 => Const::Str(u as u32),
                    0x18 => Const::Type(u as u32),
                    0x1a => Const::Method(u as u32),
                    0x1b => Const::Enum(u as u32),
                    // Fields, method types and handles do not occur in annotations.
                    _ => Const::Null,
                }
            }
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Reads everything in a file, and says how many annotations there are.
    fn read(d: &Dex) -> usize {
        fn all(d: &Dex, v: &[Note]) -> usize { v.iter().map(|n| { d.type_name(n.ty); 1 + n.values.iter().map(|v| { d.string(v.0); value(d, &v.1) }).sum::<usize>() }).sum() }
        fn value(d: &Dex, v: &Const) -> usize { match v { Const::Array(v) => v.iter().map(|v| value(d, v)).sum(), Const::Note(n) => all(d, std::slice::from_ref(n)), Const::Str(s) => d.string(*s).len() / usize::MAX, _ => 0 } }
        let mut n = 0;
        for c in &d.classes {
            n += all(d, &d.notes(c, Of::Class));
            d.statics(c);
            let Some(x) = d.class_data(c, Some(0)) else { continue };
            for f in x.sfields.iter().chain(&x.ifields) { n += all(d, &d.notes(c, Of::Field(f.index))) }
            for m in &x.methods { n += all(d, &d.notes(c, Of::Method(m.index))) + d.param_notes(c, m.index).iter().map(|v| all(d, v)).sum::<usize>() }
        }
        n
    }

    #[test] fn damaged_files() {
        let good = include_bytes!("../assets/library.dex");
        assert!(read(&Dex::parse(good.to_vec()).unwrap()) > 100);
        let mut x = 88172645463325252u64;
        let mut next = |n: usize| { x ^= x << 13; x ^= x >> 7; x ^= x << 17; (x % n as u64) as usize };
        for _ in 0..std::env::var("ROUNDS").ok().and_then(|n| n.parse().ok()).unwrap_or(100) {
            let mut d = good.to_vec();
            for _ in 0..1 + next(40) { let at = next(d.len()); d[at] = [0, 1, 0x7f, 0x80, 0xff, next(256) as u8][next(6)] }
            if next(4) == 0 { d.truncate(next(good.len())) }
            if let Some(d) = Dex::parse(d) { read(&d); }
        }
    }

    /// Many classes whose names, or whose code, are the same few bytes.
    #[test] fn small_files_that_want_to_be_large() {
        let put = |d: &mut Vec<u8>, o: usize, v: u32| d[o..o + 4].copy_from_slice(&v.to_le_bytes());
        // 2,000 types, each called what the file has 5,000 letters of.
        let (n, long) = (2000, 5000);
        for (says, fine) in [(5000u32, false), (3, true)] {
            let mut d = b"dex\n035\0".to_vec();
            d.resize(112 + 8 * n, 0);
            for (at, v) in [(56, n), (60, 112), (64, n), (68, 112 + 4 * n)] { put(&mut d, at, v as u32) }
            for i in 0..n { let name = 112 + 8 * n; put(&mut d, 112 + 4 * i, name as u32); put(&mut d, 112 + 4 * n + 4 * i, i as u32) }
            d.extend([(says & 127) as u8 | 128, (says >> 7) as u8]);
            d.extend(vec![b'a'; long]);
            d.push(0);
            let x = Dex::parse(d);
            assert_eq!(x.is_some(), fine);
            // Longer than it says it is: that is no name.
            if let Some(x) = x { assert_eq!(x.type_name(0), "") }
        }
        let d = file(&[0; 16]);
        assert!(d.spend(MOST) && !d.spend(usize::MAX) && !d.spend(MOST << 5));
    }

    /// A file with one class, "La;", whose annotations are what `notes` says. The offsets in there start at 160.
    fn file(notes: &[u8]) -> Dex {
        let mut d = b"dex\n035\0".to_vec();
        d.resize(160, 0);
        // One string at 152, one type, one class.
        for (at, v) in [(56, 1), (60, 112), (64, 1), (68, 116), (96, 1), (100, 120), (112, 152), (128, u32::MAX), (140, 160)] { d[at..at + 4].copy_from_slice(&u32::to_le_bytes(v)) }
        d[152..157].copy_from_slice(b"\x03La;\0");
        d.extend(notes);
        Dex::parse(d).unwrap()
    }
    fn words(v: &[u32]) -> Vec<u8> { v.iter().flat_map(|v| v.to_le_bytes()).collect() }

    #[test] fn hostile_annotations() {
        let of = |notes: &[u8]| { let d = file(notes); d.notes(&d.classes[0], Of::Class) };
        // The directory, then a set with one annotation at 184: "La;" for the app, with one value.
        let head = [words(&[176, 0, 0, 0, 1, 184]), vec![1, 0, 1, 0]].concat();
        let with = |v: &[u8]| of(&[&head[..], v].concat());
        assert!(matches!(with(&[0x04, 5])[0].values[..], [(0, Const::Bits(5))]));
        assert!(matches!(with(&[0x00, 0xfe])[0].values[0].1, Const::Bits(0xffff_fffe)));
        assert!(matches!(with(&[0xe6, 1, 2, 3, 4, 5, 6, 7, 0x88])[0].values[0].1, Const::Bits(0x8807_0605_0403_0201)));
        assert!(matches!(with(&[0x31, 0xf8, 0x3f])[0].values[0].1, Const::Bits(0x3ff8_0000_0000_0000)));
        assert!(matches!(with(&[0x3f])[0].values[0].1, Const::Bits(1)));
        assert!(matches!(&with(&[0x1c, 2, 0x1e, 0x17, 0])[0].values[0].1, Const::Array(v) if matches!(v[..], [Const::Null, Const::Str(0)])));
        // Cut off, too deep, and longer than the file.
        assert!(with(&[0x1c, 2, 0x1e]).is_empty());
        assert!(with(&[0xe4, 1, 2]).is_empty());
        assert!(!with(&[[0x1c, 1].repeat(20), vec![0x1e]].concat()).is_empty());
        assert!(with(&[[0x1c, 1].repeat(100_000), vec![0x1e]].concat()).is_empty());
        assert!(with(&[[0x1d, 0, 1, 0].repeat(100_000), vec![0x1e]].concat()).is_empty());
        assert!(with(&[0x1c, 0xff, 0xff, 0xff, 0xff, 0x0f, 0x1e]).is_empty());
        // A million times the same large annotation.
        let mut v = words(&[176, 0, 0, 0, 1 << 20]);
        v.extend(words(&[176 + 4 + (4 << 20)]).repeat(1 << 20));
        v.extend([1, 0, 1, 0, 0x1c, 0x80, 0x80, 0x08]);
        v.extend([0x1e; 1 << 17]);
        assert!(of(&v).is_empty());
        // Lists of members that are not there.
        let d = file(&words(&[0, u32::MAX, u32::MAX, u32::MAX, 7, 160]));
        for i in 0..9 { assert!(d.notes(&d.classes[0], Of::Method(i)).is_empty() && d.param_notes(&d.classes[0], i).is_empty()); d.notes(&d.classes[0], Of::Field(i)); }
    }
}
