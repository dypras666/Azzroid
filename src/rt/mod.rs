//! The Java library, in Rust. Each class is a table of names and functions.
pub mod big;
pub mod charset;
pub mod codec;
pub mod conc;
pub mod files;
pub mod io;
pub mod json;
pub mod lang;
pub mod more;
pub mod num;
pub mod patterns;
pub mod reflect;
pub mod regex;
pub mod text;
pub mod time; pub mod zones;
pub mod unicode;
pub mod util;
pub mod xml;
pub mod zlib;
use crate::heap::*;
use crate::vm::*;
use std::collections::HashMap;
use std::rc::Rc;

pub struct Def { pub sup: &'static str, pub ifaces: Vec<&'static str>, pub fields: Vec<&'static str>, pub interface: bool, methods: HashMap<&'static str, Native> }
impl Def {
    /// A method listed with its parameters wins over one listed by name alone, which takes every overload.
    pub fn find(&self, s: &SigInfo) -> Option<Native> { self.methods.get(&*s.key).or_else(|| self.methods.get(&*s.name)).copied() }
}
#[derive(Default)]
pub struct Registry { pub map: HashMap<&'static str, Def>, natives: HashMap<&'static str, Def> }

pub type Methods = &'static [(&'static str, Native)];
impl Registry {
    pub fn def(&mut self, name: &'static str, sup: &'static str, ifaces: &'static str, fields: &'static str, methods: &[(&'static str, Native)]) {
        self.map.insert(name, Def { sup, ifaces: ifaces.split_whitespace().collect(), fields: fields.split_whitespace().collect(), interface: false, methods: methods.iter().copied().collect() });
    }
    /// More methods for a class that is already there.
    pub fn add(&mut self, name: &'static str, methods: &[(&'static str, Native)]) { if let Some(d) = self.map.get_mut(name) { d.methods.extend(methods.iter().copied()) } }
    pub fn iface(&mut self, name: &'static str, ifaces: &'static str, methods: &[(&'static str, Native)]) { self.def(name, "", ifaces, "", methods); self.map.get_mut(name).unwrap().interface = true }
    /// The native methods of a class of library/src. Such a class is written in Java, and only what has to be quick or needs the machine is here.
    pub fn natives(&mut self, name: &'static str, methods: &[(&'static str, Native)]) { let d = Def { sup: "", ifaces: vec![], fields: vec![], interface: false, methods: methods.iter().copied().collect() }; self.natives.insert(name, d); }
    pub fn native(&self, class: &str, s: &SigInfo) -> Option<Native> { self.natives.get(class.strip_prefix('L')?.trim_end_matches(';'))?.find(s) }
    /// Several names for classes that add nothing of their own.
    pub fn same(&mut self, names: &'static str, sup: &'static str, ifaces: &'static str) { for n in names.split_whitespace() { self.def(n, sup, ifaces, "", &[]) } }
}

pub fn registry() -> Registry {
    let mut r = Registry::default();
    lang::register(&mut r);
    text::register(&mut r);
    patterns::register(&mut r);
    xml::register(&mut r);
    num::register(&mut r);
    big::register(&mut r);
    util::register(&mut r);
    conc::register(&mut r);
    time::register(&mut r);
    zones::register(&mut r);
    io::register(&mut r);
    codec::register(&mut r);
    files::register(&mut r);
    zlib::register(&mut r);
    charset::register(&mut r);
    reflect::register(&mut r);
    json::register(&mut r);
    more::register(&mut r);
    crate::net::register(&mut r);
    crate::ui::register(&mut r);
    reflect::complete(&mut r);
    r
}

// What natives return.
pub const NOTHING: R = Ok(0);
pub fn i(v: i32) -> R { Ok(v as u32 as u64) }
pub fn z(v: bool) -> R { Ok(v as u64) }
pub fn l(v: i64) -> R { Ok(v as u64) }
pub fn fl(v: f32) -> R { Ok(v.to_bits() as u64) }
pub fn db(v: f64) -> R { Ok(v.to_bits()) }
pub fn o(v: Ref) -> R { Ok(v as u64) }
pub fn gf(v: u64) -> f32 { f32::from_bits(v as u32) }
pub fn gd(v: u64) -> f64 { f64::from_bits(v) }

/// Static fields of the classes that Azzroid provides.
pub fn static_value(vm: &mut Vm, class: &'static str, name: &str) -> Result<Option<u64>, Stop> {
    if let Some(v) = lang::static_value(vm, class, name)? { return Ok(Some(v)) }
    if let Some(v) = util::static_value(vm, class, name)? { return Ok(Some(v)) }
    crate::ui::static_value(vm, class, name)
}

/// One constant of an enum that Azzroid provides.
pub fn enum_value(vm: &mut Vm, class: &str, names: &[&str], name: &str) -> Option<u64> {
    let i = names.iter().position(|n| *n == name)?;
    let r = vm.new(class, Data::None);
    let s = vm.str(name);
    vm.set(r, "name", s as u64);
    vm.set(r, "ordinal", i as u64);
    Some(r as u64)
}

/// An exception with its trace, what it suppressed and its causes, as text, the way `printStackTrace` shows it.
pub fn describe(vm: &mut Vm, e: Ref) -> String {
    let mut out = String::new();
    tell(vm, e, "", "", &[], &mut vec![], &mut out);
    out.pop();
    out
}
fn tell(vm: &mut Vm, e: Ref, caption: &str, indent: &str, above: &[String], seen: &mut Vec<Ref>, out: &mut String) {
    let name = match vm.call(e, "toString()Ljava/lang/String;", &[]) { Ok(m) if m != 0 => vm.s(m as Ref), _ => vm.class_name(e) };
    if seen.contains(&e) { return *out += &format!("{indent}{caption}[CIRCULAR REFERENCE: {name}]\n") }
    if seen.len() > 100 { return }
    seen.push(e);
    *out += &format!("{indent}{caption}{name}\n");
    let given = vm.get(e, "trace") as Ref;
    let at: Vec<String> = if given == 0 { vm.trace(e).iter().map(|(k, n)| format!("{}.{n}(Unknown Source)", vm.java_name(*k))).collect() } else {
        let v = match vm.d(given) { Data::Refs(v) => v.clone(), _ => vec![] };
        v.into_iter().map(|x| vm.to_s(x).unwrap_or_default()).collect()
    };
    // What a cause has in common with the exception above it is said once.
    let common = at.iter().rev().zip(above.iter().rev()).take_while(|(a, b)| a == b).count();
    for a in &at[..at.len() - common] { *out += &format!("{indent}\tat {a}\n") }
    if common > 0 { *out += &format!("{indent}\t... {common} more\n") }
    let l = vm.get(e, "suppressed") as Ref;
    for x in if l == 0 { vec![] } else { vm.items(l).unwrap_or_default() } { tell(vm, x, "Suppressed: ", &format!("{indent}\t"), &at, seen, out) }
    let next = vm.call(e, "getCause()Ljava/lang/Throwable;", &[]).unwrap_or(0) as Ref;
    if next != 0 { tell(vm, next, "Caused by: ", indent, &at, seen, out) }
}

pub const APPLY: &str = "apply(Ljava/lang/Object;)Ljava/lang/Object;";
pub const RUN: &str = "run()V";

impl Vm {
    pub fn equals(&mut self, a: Ref, b: Ref) -> Result<bool, Stop> {
        if a == b { return Ok(true) }
        if a == 0 || b == 0 { return Ok(false) }
        Ok(match (self.d(a), self.d(b)) {
            (Data::Str(x), Data::Str(y)) => x == y,
            (Data::Boxed(x), Data::Boxed(y)) => x == y && self.class_of(a) == self.class_of(b),
            (Data::Str(_) | Data::Boxed(_), _) => false,
            _ => self.call(a, "equals(Ljava/lang/Object;)Z", &[b as u64])? != 0,
        })
    }
    pub fn hash(&mut self, a: Ref) -> Result<i32, Stop> {
        Ok(match self.d(a) {
            _ if a == 0 => 0,
            Data::Str(s) => s.iter().fold(0i32, |h, c| h.wrapping_mul(31).wrapping_add(*c as i32)),
            Data::Boxed(b) => match self.native_base(self.class_of(a)) { "java/lang/Long" | "java/lang/Double" => (*b ^ *b >> 32) as i32, "java/lang/Boolean" => if *b != 0 { 1231 } else { 1237 }, _ => *b as i32 },
            _ => self.call(a, "hashCode()I", &[])? as i32,
        })
    }
    pub fn to_s(&mut self, a: Ref) -> Result<String, Stop> {
        Ok(match self.d(a) {
            _ if a == 0 => "null".into(),
            Data::Str(s) => String::from_utf16_lossy(s),
            Data::Boxed(_) => num::boxed_text(self, a),
            _ => { let r = self.call(a, "toString()Ljava/lang/String;", &[])? as Ref; self.s(r) }
        })
    }
    /// The order of two objects, by a Comparator or their own.
    pub fn compare(&mut self, cmp: Ref, a: Ref, b: Ref) -> Result<std::cmp::Ordering, Stop> {
        if cmp != 0 { return Ok((self.call(cmp, "compare(Ljava/lang/Object;Ljava/lang/Object;)I", &[a as u64, b as u64])? as i32).cmp(&0)) }
        if a == 0 || b == 0 { return Err(self.npe("comparing null")) }
        Ok(match (self.d(a), self.d(b)) {
            (Data::Str(x), Data::Str(y)) => x.cmp(y),
            (Data::Boxed(_), Data::Boxed(_)) => { let (x, y) = (num::number(self, a), num::number(self, b)); num::compare(x, y) }
            _ => {
                let c = self.class("Ljava/lang/Comparable;");
                if !self.is_sub(self.class_of(a), c) { let n = self.class_name(a); return Err(self.throw("java/lang/ClassCastException", &format!("{n} cannot be cast to java.lang.Comparable"))) }
                (self.call(a, "compareTo(Ljava/lang/Object;)I", &[b as u64])? as i32).cmp(&0)
            }
        })
    }
    /// Sort with a comparator that is app code and may throw.
    pub fn sort(&mut self, v: &mut [Ref], cmp: Ref) -> Result<(), Stop> {
        let mut err = None;
        // A merge sort, like Java's: stable, and it does not mind a comparator that contradicts itself.
        let mut buf = v.to_vec();
        let mut w = 1;
        while w < v.len() && err.is_none() {
            for a in (0..v.len()).step_by(2 * w) {
                let (m, e) = ((a + w).min(v.len()), (a + 2 * w).min(v.len()));
                let (mut i, mut j) = (a, m);
                for b in &mut buf[a..e] {
                    let left = if i >= m { false } else if j >= e { true } else if err.is_some() { true } else {
                        match self.compare(cmp, v[i], v[j]) { Ok(o) => o.is_le(), Err(s) => { err = Some(s); true } }
                    };
                    if left { *b = v[i]; i += 1 } else { *b = v[j]; j += 1 }
                }
            }
            v.copy_from_slice(&buf);
            w *= 2;
        }
        err.map_or(Ok(()), Err)
    }
    pub fn list_of(&mut self, v: Vec<Ref>) -> Ref { self.new("java/util/ArrayList", Data::List(v)) }
    pub fn bytes(&self, r: Ref) -> Vec<u8> { match self.d(r) { Data::Bytes(b) => b.iter().map(|x| *x as u8).collect(), _ => vec![] } }
    pub fn new_bytes(&mut self, b: &[u8]) -> Ref { let c = self.class("[B"); self.new_of(c, Data::Bytes(b.iter().map(|x| *x as i8).collect())) }
}
