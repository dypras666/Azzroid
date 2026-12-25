//! `azz.Regex` in the Java library, and what String does with regular expressions: the engine is in regex.rs.
use super::regex::{Fault, Halt, Regex, Search, CASE_INSENSITIVE};
use super::*;
use std::cell::RefCell;

/// The engine's answer to a pattern, or Java's exception. The last ones are kept, since String is given the same ones again and again.
pub fn compile(vm: &mut Vm, pattern: &Rc<[u16]>, flags: u32) -> Result<Rc<Regex>, Stop> {
    type Kept = Vec<(Rc<[u16]>, u32, Rc<Regex>)>;
    thread_local!(static LAST: RefCell<Kept> = const { RefCell::new(vec![]) });
    let found = LAST.with_borrow_mut(|l| { let i = l.iter().position(|x| x.1 == flags && x.0 == *pattern)?; let x = l.remove(i); l.push(x); l.last().map(|x| x.2.clone()) });
    if let Some(r) = found { return Ok(r) }
    match Regex::new(pattern, flags) {
        Ok(r) => { let r = Rc::new(r); if pattern.len() < 10_000 { LAST.with_borrow_mut(|l| { if l.len() >= 40 { l.remove(0); } l.push((pattern.clone(), flags, r.clone())) }) } Ok(r) }
        Err(Fault { what, .. }) if what.is_empty() => Err(vm.throw("java/lang/StackOverflowError", "stack size 1024KB")),
        Err(Fault { what, at }) => {
            let (c, what, p) = (vm.class("Ljava/util/regex/PatternSyntaxException;"), vm.str(&what), vm.str16(pattern.clone()));
            Err(match vm.construct(c, "<init>(Ljava/lang/String;Ljava/lang/String;I)V", &[what as u64, p as u64, at as u32 as u64]) { Ok(e) => Stop::Throw(e), Err(e) => e })
        }
    }
}
/// How to look at a text.
#[derive(Clone, Copy, PartialEq)]
pub enum How { Find, Here, Whole }
/// Look at a text. Others go on meanwhile, however long it takes.
pub fn run(vm: &mut Vm, re: &Regex, s: &mut Search, text: &[u16], how: How, at: usize) -> Result<bool, Stop> {
    let mut tick = || -> Result<(), Stop> { vm.steps += 1; vm.give_way(); Ok(()) };
    let r = match how { How::Find => re.find(s, text, at, &mut tick), _ => re.matches(s, text, at, how == How::Whole, &mut tick) };
    match r { Ok(b) => Ok(b), Err(Halt::Stop(e)) => Err(e), Err(Halt::Deep) => Err(vm.throw("java/lang/StackOverflowError", "stack size 1024KB")) }
}

/// Does the pattern match all of the text?
pub fn matches(vm: &mut Vm, pattern: u64, text: u64) -> R {
    if pattern == 0 { return Err(vm.npe("regex")) }
    let (p, t) = (vm.text16(pattern as Ref), vm.text16(text as Ref));
    let re = compile(vm, &p, 0)?;
    let mut s = Search::new(&re, t.len());
    z(run(vm, &re, &mut s, &t, How::Whole, 0)?)
}
/// The one character that a pattern stands for, if it is nothing else.
fn plain(p: &[u16]) -> Option<u16> {
    let special = |c: u16| u8::try_from(c).is_ok_and(|c| b".$|()[{^?*+\\".contains(&c));
    match *p { [c] if !special(c) && c & 0xf800 != 0xd800 => Some(c), [92, c] if c & 0xf800 != 0xd800 && !u8::try_from(c).is_ok_and(|c| c.is_ascii_alphanumeric()) => Some(c), _ => None }
}
/// The parts of a text between the matches: with a limit no more than so many, and without one nothing empty at the end.
pub fn split(vm: &mut Vm, pattern: u64, text: u64, limit: i32) -> R {
    if pattern == 0 { return Err(vm.npe("regex")) }
    let (p, t) = (vm.text16(pattern as Ref), vm.text16(text as Ref));
    if let Some(c) = plain(&p) {
        let mut v: Vec<&[u16]> = if limit > 0 { t.splitn(limit as usize, |x| *x == c).collect() } else { t.split(|x| *x == c).collect() };
        if limit == 0 && v.len() > 1 { while v.last().is_some_and(|x| x.is_empty()) { v.pop(); } }
        return parts(vm, text, &t, &v);
    }
    let re = compile(vm, &p, 0)?;
    split_by(vm, &re, text, limit)
}
fn parts(vm: &mut Vm, text: u64, t: &[u16], v: &[&[u16]]) -> R {
    // The text itself, not another one like it, if there is nothing to split.
    if v.len() == 1 && v[0].len() == t.len() && matches!(vm.d(text as Ref), Data::Str(_)) { return o(vm.array("[Ljava/lang/String;", vec![text as Ref])) }
    let v = v.iter().map(|x| vm.str16((*x).into())).collect();
    o(vm.array("[Ljava/lang/String;", v))
}
fn split_by(vm: &mut Vm, re: &Regex, text: u64, limit: i32) -> R {
    let t = vm.text16(text as Ref);
    let mut s = Search::new(re, t.len());
    let (mut v, mut at, mut from): (Vec<&[u16]>, _, _) = (vec![], 0, 0);
    while (limit <= 0 || (v.len() as i32) < limit - 1) && from <= t.len() && run(vm, re, &mut s, &t, How::Find, from)? {
        let (a, b) = s.group(0).unwrap();
        s.previous = b;
        from = if a == b { b + 1 } else { b };
        // Nothing at the very beginning does not split off anything.
        if b == 0 { continue }
        v.push(&t[at..a]);
        at = b;
    }
    let some = !v.is_empty();
    v.push(&t[at..]);
    if limit == 0 && some { while v.last().is_some_and(|x| x.is_empty()) { v.pop(); } }
    parts(vm, text, &t, &v)
}

pub fn of(vm: &mut Vm, x: u64) -> Result<Rc<Regex>, Stop> { match vm.d(x as Ref) { Data::Any(a) if a.is::<Rc<Regex>>() => Ok(a.downcast_ref::<Rc<Regex>>().unwrap().clone()), _ => Err(vm.npe("pattern")) } }

pub fn register(g: &mut Registry) {
    g.def("azz/Regex", "java/lang/Object", "", "", &[
        ("compile", |vm, a, _| { if a[0] == 0 { return Err(vm.npe("pattern")) } let p = vm.text16(a[0] as Ref); let re = compile(vm, &p, a[1] as u32)?; o(vm.new("java/lang/Object", Data::Any(Box::new(re)))) }),
        ("flags", |vm, a, _| { let r = of(vm, a[0])?; i(r.flags as i32) }),
        ("groups", |vm, a, _| { let r = of(vm, a[0])?; i(r.groups as i32) }),
        ("names", |vm, a, _| { let r = of(vm, a[0])?; let v = r.names.iter().flat_map(|(n, k)| [vm.str(n), vm.boxed("I", *k as u64)]).collect(); o(vm.array("[Ljava/lang/Object;", v)) }),
        ("match", |vm, a, _| {
            let (re, t) = (of(vm, a[0])?, vm.text16(a[1] as Ref));
            let n = |k: usize| a[k] as i32 as usize;
            let (how, at, from, to, previous, bounds) = (match a[2] { 0 => How::Find, 1 => How::Here, _ => How::Whole }, n(3), n(4), n(5), n(6), a[7]);
            if from > at || at > to || to > t.len() || crate::interp::array_len(vm.d(a[8] as Ref)) < re.groups * 2 + 2 { return Err(vm.throw("java/lang/IndexOutOfBoundsException", "the text has changed")) }
            let mut s = Search::new(&re, to);
            (s.from, s.previous, s.anchoring, s.transparent) = (from, previous, bounds & 1 != 0, bounds & 2 != 0);
            let found = run(vm, &re, &mut s, &t, how, at)?;
            if let Data::Ints(v) = vm.dm(a[8] as Ref) { for (x, y) in v.iter_mut().zip(&s.slots[..re.groups * 2 + 2]) { *x = if found { *y as i32 } else { -1 } } }
            i(found as i32 | (s.hit_end as i32) << 1 | (s.require_end as i32) << 2)
        }),
        ("split", |vm, a, _| { let re = of(vm, a[0])?; split_by(vm, &re, a[1], a[2] as i32) }),
    ]);
    const _: () = assert!(CASE_INSENSITIVE == 2);
}
