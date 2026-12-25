//! java.util: collections, iterators, comparators, functional interfaces and simple streams.
use super::*;
use std::cmp::Ordering;

type Res<T> = Result<T, Stop>;
fn r(v: u64) -> Ref { v as Ref }

pub fn list(vm: &mut Vm, x: u64) -> &mut Vec<Ref> { let d = vm.dm(x as Ref); if matches!(d, Data::None) { *d = Data::List(vec![]) } match d { Data::List(v) | Data::Refs(v) => v, _ => panic!("not a list") } }
/// What a class in Rust leaves to those below it.
fn bodyless(vm: &mut Vm, _: &[u64], m: &Method) -> R { let n = format!("abstract method \"{}.{}{}\"", vm.java_name(m.class), m.info.key, m.info.ret); Err(vm.throw("java/lang/AbstractMethodError", &n)) }
/// For the lists that take no null.
fn some(vm: &mut Vm, a: &[u64], m: &Method) -> R { if a[1] == 0 { return Err(vm.npe("null element")) } let f = vm.reg.map["java/util/ArrayList"].find(&m.info).unwrap(); f(vm, a, m) }
fn is_list(vm: &Vm, x: Ref) -> bool { matches!(vm.d(x), Data::List(_)) }
pub fn map(vm: &mut Vm, x: Ref) -> &mut JMap {
    if matches!(vm.d(x), Data::None) { let b = vm.native_base(vm.class_of(x)); let sorted = b.contains("Tree") || b.contains("SkipList") || b.contains("Enum"); *vm.dm(x) = Data::Map(Box::new(JMap { sorted, ..Default::default() })) }
    match vm.dm(x) { Data::Map(m) => m, _ => panic!("not a map") }
}

/// Where a key is, or its hash and where it belongs in a sorted map. The app's own equals() may give another thread a turn
/// that changes the map. Then the search begins again, so that what is said here holds until more code of the app runs.
pub fn find(vm: &mut Vm, m: Ref, k: Ref) -> Res<Result<usize, (i32, usize)>> {
    let (sorted, cmp) = { let j = map(vm, m); (j.sorted, j.cmp) };
    if sorted && cmp == 0 && k == 0 { return Err(vm.npe("null key")) }
    let h = if sorted { 0 } else { vm.hash(k)? };
    let mut tries = 0;
    'again: loop {
        let seen = map(vm, m).changes;
        tries += 1;
        macro_rules! still { () => { if map(vm, m).changes != seen && tries < 100 { continue 'again } } }
        if sorted {
            let (mut lo, mut hi) = (0, map(vm, m).ents.len());
            while lo < hi {
                let mid = (lo + hi) / 2;
                let Some(e) = map(vm, m).ents.get(mid).copied().flatten() else { break };
                let o = vm.compare(cmp, e.1, k)?;
                still!();
                match o { Ordering::Equal => return Ok(Ok(mid)), Ordering::Less => lo = mid + 1, Ordering::Greater => hi = mid }
            }
            return Ok(Err((0, lo)));
        }
        let mut n = 0;
        while let Some(i) = map(vm, m).index.get(&h).and_then(|b| b.get(n)).copied() {
            if let Some(e) = map(vm, m).ents.get(i as usize).copied().flatten() { let same = vm.equals(e.1, k)?; still!(); if same { return Ok(Ok(i as usize)) } }
            n += 1;
        }
        return Ok(Err((h, 0)))
    }
}
pub fn map_get(vm: &mut Vm, m: Ref, k: Ref) -> Res<Option<Ref>> {
    let Ok(i) = find(vm, m, k)? else { return Ok(None) };
    let j = map(vm, m);
    let e = j.ents.get(i).copied().flatten();
    if j.lru { j.last(i) }
    Ok(e.map(|e| e.2))
}
/// Returns the old value.
pub fn map_put(vm: &mut Vm, m: Ref, k: Ref, v: Ref) -> Res<Option<Ref>> {
    let at = find(vm, m, k)?;
    let j = map(vm, m);
    match at {
        Ok(i) => { let old = j.ents.get_mut(i).and_then(|e| e.as_mut()).map(|e| std::mem::replace(&mut e.2, v)); if j.lru { j.last(i) } return Ok(old) }
        Err((h, i)) if j.sorted => j.insert(i, h, k, v),
        Err((h, _)) => j.push(h, k, v),
    }
    Ok(None)
}
pub fn map_del(vm: &mut Vm, m: Ref, k: Ref) -> Res<Option<Ref>> { Ok(match find(vm, m, k)? { Ok(i) => map(vm, m).remove(i).map(|e| e.2), Err(_) => None }) }
/// Give a key another value, or none, if it has the one that is expected.
fn map_swap(vm: &mut Vm, m: Ref, k: Ref, old: Ref, new: Option<Ref>) -> Res<bool> {
    loop {
        let Some(v) = map_get(vm, m, k)? else { return Ok(false) };
        if !vm.equals(v, old)? { return Ok(false) }
        let Ok(i) = find(vm, m, k)? else { continue };
        let j = map(vm, m);
        if j.ents.get(i).copied().flatten().map(|e| e.2) != Some(v) { continue }
        match new { Some(n) => if let Some(Some(e)) = j.ents.get_mut(i) { e.2 = n }, None => { j.remove(i); } }
        return Ok(true)
    }
}
/// Go through some objects with code of the app, which may take its time: garbage can be collected meanwhile.
fn each(vm: &mut Vm, keep: &[u64], v: &[(Ref, Ref)], mut f: impl FnMut(&mut Vm, Ref, Ref) -> Res<()>) -> R {
    let keep: Vec<Ref> = keep.iter().map(|x| *x as Ref).chain(v.iter().flat_map(|e| [e.0, e.1])).collect();
    vm.call_out(&keep, |vm| { for e in v { f(vm, e.0, e.1)? } NOTHING })
}
pub fn pairs(vm: &mut Vm, m: Ref) -> Res<Vec<(Ref, Ref)>> {
    if m == 0 { return Err(vm.npe("null map")) }
    match vm.d(m) { Data::Map(j) => return Ok(j.iter().collect()), Data::None if vm.native_base(vm.class_of(m)).ends_with("Map") && !vm.native_base(vm.class_of(m)).contains("Abstract") => return Ok(vec![]), _ => {} }
    let s = vm.call(m, "entrySet()Ljava/util/Set;", &[])?;
    let mut out = vec![];
    for e in vm.items(r(s))? { out.push((r(vm.call(e, "getKey()Ljava/lang/Object;", &[])?), r(vm.call(e, "getValue()Ljava/lang/Object;", &[])?))) }
    Ok(out)
}
fn entry(vm: &mut Vm, k: Ref, v: Ref, m: Ref) -> Ref { let e = vm.new("java/util/AbstractMap$SimpleEntry", Data::None); vm.set(e, "key", k as u64); vm.set(e, "value", v as u64); vm.set(e, "map", m as u64); e }
fn entry_at(vm: &mut Vm, m: Ref, i: Option<usize>) -> R { match i.and_then(|i| map(vm, m).ents.get(i).copied().flatten()) { Some(e) => o(entry(vm, e.1, e.2, m)), None => NOTHING } }
fn new_map(vm: &mut Vm, class: &str) -> Ref { let x = vm.new(class, Data::None); map(vm, x); x }
fn view(vm: &mut Vm, a: &[u64], kind: u64) -> R { let v = vm.new("azz/MapView", Data::None); vm.set(v, "src", a[0]); vm.set(v, "kind", kind); o(v) }

pub fn iterator(vm: &mut Vm, src: Ref) -> R {
    if is_list(vm, src) { return o(vm.new("azz/Iter", Data::Iter(Box::new(Iter { src, items: None, pos: 0, last: usize::MAX, len: usize::MAX })))) }
    let items = vm.items(src)?;
    let it = vm.new("azz/Iter", Data::Iter(Box::new(Iter { src, items: Some(items), pos: 0, last: usize::MAX, len: usize::MAX })));
    if vm.get(src, "kind") == 1 && vm.slot(src, "src") != usize::MAX { let k = pairs(vm, r(vm.get(src, "src")))?.iter().map(|p| p.0).collect(); let k = vm.list_of(k); vm.set(it, "keys", k as u64) }
    o(it)
}
fn live_iterator(vm: &mut Vm, src: Ref, pos: usize) -> R { o(vm.new("azz/Iter", Data::Iter(Box::new(Iter { src, items: None, pos, last: usize::MAX, len: usize::MAX })))) }
fn it(vm: &mut Vm, x: u64) -> &mut Iter { match vm.dm(x as Ref) { Data::Iter(i) => i, _ => panic!("not an iterator") } }
fn it_len(vm: &mut Vm, x: u64) -> Res<usize> {
    let i = it(vm, x);
    if let Some(v) = &i.items { return Ok(v.len()) }
    let s = i.src;
    size(vm, s)
}
fn it_get(vm: &mut Vm, x: u64, k: usize) -> Res<Ref> {
    let i = it(vm, x);
    if let Some(v) = &i.items { return Ok(v[k]) }
    let s = i.src;
    if let Data::List(v) = vm.d(s) { return Ok(v[k]) }
    Ok(r(vm.call(s, "get(I)Ljava/lang/Object;", &[k as u64])?))
}
fn it_step(vm: &mut Vm, x: u64, back: bool) -> R {
    let (p, src, seen) = { let i = it(vm, x); (i.pos, i.src, i.len) };
    if let Data::List(v) = vm.d(src) { let n = v.len(); if seen == usize::MAX { it(vm, x).len = n } else if seen != n { return Err(vm.throw("java/util/ConcurrentModificationException", "")) } }
    let at = if back { p.wrapping_sub(1) } else { p };
    if at >= it_len(vm, x)? { return Err(vm.throw("java/util/NoSuchElementException", "")) }
    let v = it_get(vm, x, at)?;
    let i = it(vm, x);
    i.last = at;
    i.pos = if back { at } else { at + 1 };
    o(v)
}
fn it_remove(vm: &mut Vm, x: u64) -> R {
    let (src, last, item) = { let i = it(vm, x); (i.src, i.last, i.items.as_ref().and_then(|v| v.get(i.last).copied())) };
    if last == usize::MAX { return Err(vm.throw("java/lang/IllegalStateException", "")) }
    it(vm, x).last = usize::MAX;
    it(vm, x).len = usize::MAX;
    if let Some(item) = item {
        let keys = r(vm.get(r(x), "keys"));
        if vm.slot(src, "kind") != usize::MAX {
            let m = r(vm.get(src, "src"));
            let k = if keys != 0 { list(vm, keys as u64)[last] } else if vm.get(src, "kind") == 2 { r(vm.get(item, "key")) } else { item };
            if matches!(vm.d(m), Data::Map(_)) { map_del(vm, m, k)?; } else { vm.call(m, "remove(Ljava/lang/Object;)Ljava/lang/Object;", &[k as u64])?; }
        } else if matches!(vm.d(src), Data::Map(_)) { map_del(vm, src, item)?; } else { return Err(vm.throw("java/lang/UnsupportedOperationException", "remove")) }
        return NOTHING;
    }
    if is_list(vm, src) { list(vm, src as u64).remove(last); } else { vm.call(src, "remove(I)Ljava/lang/Object;", &[last as u64])?; }
    let i = it(vm, x);
    if last < i.pos { i.pos -= 1 }
    NOTHING
}
pub fn size(vm: &mut Vm, x: Ref) -> Res<usize> { Ok(match vm.d(x) { Data::List(v) | Data::Refs(v) => v.len(), Data::Map(m) => m.live, Data::Queue(q) => q.v.len(), _ => vm.call(x, "size()I", &[])? as i32 as usize }) }

impl Vm {
    /// Everything in an array, collection or other Iterable.
    pub fn items(&mut self, x: Ref) -> Res<Vec<Ref>> {
        if x == 0 { return Ok(vec![]) }
        match self.d(x) {
            Data::List(v) | Data::Refs(v) => return Ok(v.clone()),
            Data::Map(m) => return Ok(m.iter().map(|e| e.0).collect()),
            Data::Queue(q) => return Ok(q.v.iter().map(|e| e.1).collect()),
            Data::Iter(i) => { let (p, n) = (i.pos, it_len(self, x as u64)?); let mut v = vec![]; for k in p..n { v.push(it_get(self, x as u64, k)?) } it(self, x as u64).pos = n; return Ok(v) }
            _ => {}
        }
        let base = self.native_base(self.class_of(x));
        if base == "java/util/Arrays$ArrayList" { let a = self.get(x, "of") as Ref; return self.items(a) }
        if base == "azz/MapView" {
            let (m, k) = (self.get(x, "src") as Ref, self.get(x, "kind"));
            let p = pairs(self, m)?;
            return Ok(p.into_iter().map(|(a, b)| match k { 0 => a, 1 => b, _ => entry(self, a, b, m) }).collect());
        }
        if matches!(base, "java/util/ArrayList" | "java/util/HashSet" | "java/util/LinkedHashSet" | "java/util/TreeSet" | "java/util/LinkedList" | "java/util/ArrayDeque") && matches!(self.d(x), Data::None) { return Ok(vec![]) }
        let i = if self.is(x, "java/util/Iterator") { x } else { r(self.call(x, "iterator()Ljava/util/Iterator;", &[])?) };
        if matches!(self.d(i), Data::Iter(_)) { return self.items(i) }
        let mut out = vec![];
        while self.call(i, "hasNext()Z", &[])? != 0 { out.push(r(self.call(i, "next()Ljava/lang/Object;", &[])?)); if out.len() > 1 << 24 { break } }
        Ok(out)
    }
    fn index_of(&mut self, v: &[Ref], x: Ref) -> Res<Option<usize>> { for (i, y) in v.iter().enumerate() { if self.equals(x, *y)? { return Ok(Some(i)) } } Ok(None) }
}

fn oob(vm: &mut Vm, k: i32, n: usize) -> Stop { vm.throw("java/lang/IndexOutOfBoundsException", &format!("Index: {k}, Size: {n}")) }
/// Vector is older than the other lists, and says it in its own way.
fn oob_in(vm: &mut Vm, l: Ref, k: i32, n: usize) -> Stop { if vm.is(l, "java/util/Vector") { vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("Array index out of range: {k}")) } else { oob(vm, k, n) } }
fn at(vm: &mut Vm, a: &[u64], extra: usize) -> Res<usize> { let k = a[1] as i32; let n = list(vm, a[0]).len(); if k < 0 || k as usize >= n + extra { Err(oob_in(vm, r(a[0]), k, n)) } else { Ok(k as usize) } }
fn empty(vm: &mut Vm) -> Stop { vm.throw("java/util/NoSuchElementException", "") }
fn remove_where(vm: &mut Vm, c: Ref, keep: impl Fn(&mut Vm, Ref) -> Res<bool>) -> R {
    if is_list(vm, c) {
        let old = list(vm, c as u64).clone();
        let mut v = vec![];
        for x in &old { if keep(vm, *x)? { v.push(*x) } }
        let changed = v.len() != old.len();
        *list(vm, c as u64) = v;
        return z(changed);
    }
    let i = r(vm.call(c, "iterator()Ljava/util/Iterator;", &[])?);
    let mut changed = false;
    while vm.call(i, "hasNext()Z", &[])? != 0 { let x = r(vm.call(i, "next()Ljava/lang/Object;", &[])?); if !keep(vm, x)? { vm.call(i, "remove()V", &[])?; changed = true } }
    z(changed)
}
fn contains(vm: &mut Vm, c: Ref, x: Ref) -> Res<bool> { if matches!(vm.d(c), Data::Map(_)) { return Ok(find(vm, c, x)?.is_ok()) } Ok(vm.call(c, "contains(Ljava/lang/Object;)Z", &[x as u64])? != 0) }
fn to_array(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    if m.p(0) == "Ljava/util/function/IntFunction;" { if a[1] == 0 { return Err(vm.npe("null function")) } let t = vm.call(r(a[1]), "apply(I)Ljava/lang/Object;", &[0])?; return vm.call(r(a[0]), "toArray([Ljava/lang/Object;)[Ljava/lang/Object;", &[t]) }
    let mut v = vm.items(r(a[0]))?;
    if m.p(0) != "[Ljava/lang/Object;" { return o(vm.array("[Ljava/lang/Object;", v)) }
    arr(vm, a[1])?;
    if a[1] != 0 && list(vm, a[1]).len() >= v.len() { let n = v.len(); let t = list(vm, a[1]); t[..n].copy_from_slice(&v); if t.len() > n { t[n] = 0 } return Ok(a[1]) }
    let c = vm.class_of(r(a[1]));
    v.shrink_to_fit();
    o(vm.new_of(c, Data::Refs(v)))
}
fn show_all(vm: &mut Vm, me: Ref) -> R { let mut p = vec![]; for x in vm.items(me)? { p.push(if x == me { "(this Collection)".into() } else { vm.to_s(x)? }) } let s = format!("[{}]", p.join(", ")); o(vm.str(&s)) }

fn sort_list(vm: &mut Vm, l: Ref, cmp: Ref) -> R {
    let mut v = vm.items(l)?;
    vm.sort(&mut v, cmp)?;
    if is_list(vm, l) || matches!(vm.d(l), Data::Refs(_)) { *list(vm, l as u64) = v } else { for (k, x) in v.into_iter().enumerate() { vm.call(l, "set(ILjava/lang/Object;)Ljava/lang/Object;", &[k as u64, x as u64])?; } }
    NOTHING
}
pub fn comparator(vm: &mut Vm, kind: u64, a: u64, b: u64) -> Ref { let c = vm.new("azz/Cmp", Data::None); vm.set(c, "kind", kind); vm.set(c, "a", a); vm.set(c, "b", b); c }

pub fn static_value(vm: &mut Vm, class: &'static str, name: &str) -> Res<Option<u64>> {
    Ok(match class {
        "java/math/RoundingMode" => enum_value(vm, class, &["UP", "DOWN", "CEILING", "FLOOR", "HALF_UP", "HALF_DOWN", "HALF_EVEN", "UNNECESSARY"], name),
        "java/math/BigInteger" => big::constant(vm, name),
        "java/math/BigDecimal" => { let v = match name { "ONE" => 1, "TEN" => 10, "TWO" => 2, "ZERO" => 0, n => match n { "ROUND_UP" => return Ok(Some(0)), "ROUND_DOWN" => return Ok(Some(1)), "ROUND_HALF_UP" => return Ok(Some(4)), "ROUND_HALF_EVEN" => return Ok(Some(6)), _ => return Ok(None) } }; Some(vm.new(class, Data::Any(Box::new(num::Big { v, scale: 0 }))) as u64) }
        "java/math/MathContext" => { let m = vm.new(class, Data::None); let (p, k) = match name { "DECIMAL32" => (7, 6), "DECIMAL64" => (16, 6), "DECIMAL128" => (30, 6), _ => (0, 4) }; vm.set(m, "precision", p); vm.set(m, "mode", k); Some(m as u64) }
        "java/util/Locale" => { let l = match name { "US" | "ENGLISH" => ("en", "US"), "UK" => ("en", "GB"), "ROOT" => ("", ""), "GERMANY" | "GERMAN" => ("de", "DE"), "FRANCE" | "FRENCH" => ("fr", "FR"), "JAPAN" | "JAPANESE" => ("ja", "JP"), _ => return Ok(None) }; Some(time::locale(vm, l.0, l.1) as u64) }
        _ => None,
    })
}

/// Lists that nobody can change.
const FIXED: &str = "java/util/ImmutableCollections$ListN";

/// What `List.of` and its like are given, which may not contain null.
fn given(vm: &mut Vm, a: &[u64], m: &Method) -> Res<Vec<Ref>> {
    let v = if m.p(0).starts_with(['[', 'L']) && (m.argc() == 1 && (m.p(0).starts_with('[') || &*m.info.name == "copyOf")) { if a[0] == 0 { return Err(vm.npe("null collection")) } vm.items(r(a[0]))? } else { a.iter().map(|x| r(*x)).collect() };
    if v.contains(&0) { return Err(vm.npe("null element")) }
    Ok(v)
}
fn fixed(vm: &mut Vm, x: Ref, what: &str) -> R { vm.call_static("Ljava/util/Collections;", &format!("unmodifiable{what}(Ljava/util/{what};)Ljava/util/{what};"), &[x as u64]) }
fn list_of(vm: &mut Vm, a: &[u64], m: &Method) -> R { if &*m.info.name == "copyOf" && a[0] != 0 && vm.class_name(r(a[0])) == "java.util.ImmutableCollections$ListN" { return Ok(a[0]) } let v = given(vm, a, m)?; o(vm.new(FIXED, Data::List(v))) }
fn set_of(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let v = given(vm, a, m)?;
    let s = new_map(vm, "java/util/LinkedHashSet");
    for x in v { if map_put(vm, s, x, 0)?.is_some() && &*m.info.name == "of" { let t = format!("duplicate element: {}", vm.to_s(x)?); return Err(vm.throw("java/lang/IllegalArgumentException", &t)) } }
    fixed(vm, s, "Set")
}
/// `Map.of(k, v, …)` and `Map.ofEntries(…)`.
fn map_of(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let v = given(vm, a, m)?;
    let mut w = vec![];
    if &*m.info.name == "ofEntries" { for e in v { let k = vm.call(e, "getKey()Ljava/lang/Object;", &[])?; w.push(r(k)); let x = vm.call(e, "getValue()Ljava/lang/Object;", &[])?; w.push(r(x)); } if w.contains(&0) { return Err(vm.npe("null in an entry")) } } else { w = v }
    let s = new_map(vm, "java/util/LinkedHashMap");
    for p in w.chunks_exact(2) { if map_put(vm, s, p[0], p[1])?.is_some() { let t = format!("duplicate key: {}", vm.to_s(p[0])?); return Err(vm.throw("java/lang/IllegalArgumentException", &t)) } }
    fixed(vm, s, "Map")
}

/// The things every collection can do with only iterator() and size().
fn collections(g: &mut Registry) {
    g.iface("java/lang/Iterable", "", &[]);
    g.iface("java/util/Iterator", "", &[("remove", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "remove")))]);
    g.iface("java/util/ListIterator", "java/util/Iterator", &[]); g.iface("java/util/Enumeration", "", &[]); g.iface("java/util/RandomAccess", "", &[]);
    let common: Methods = &[
        ("isEmpty", |vm, a, _| z(size(vm, r(a[0]))? == 0)), ("contains", |vm, a, _| { let v = vm.items(r(a[0]))?; z(vm.index_of(&v, r(a[1]))?.is_some()) }), ("toArray", to_array), ("toString", |vm, a, _| show_all(vm, r(a[0]))),
        ("containsAll", |vm, a, _| { for x in vm.items(r(a[1]))? { if !contains(vm, r(a[0]), x)? { return z(false) } } z(true) }), ("addAll", |vm, a, _| { let mut ch = false; for x in vm.items(r(a[1]))? { ch |= vm.call(r(a[0]), "add(Ljava/lang/Object;)Z", &[x as u64])? != 0 } z(ch) }),
        ("removeAll", |vm, a, _| { let c = r(a[1]); remove_where(vm, r(a[0]), |vm, x| Ok(!contains(vm, c, x)?)) }), ("retainAll", |vm, a, _| { let c = r(a[1]); remove_where(vm, r(a[0]), |vm, x| contains(vm, c, x)) }),
        ("remove(Ljava/lang/Object;)", |vm, a, _| { let i = r(vm.call(r(a[0]), "iterator()Ljava/util/Iterator;", &[])?); while vm.call(i, "hasNext()Z", &[])? != 0 { let x = r(vm.call(i, "next()Ljava/lang/Object;", &[])?); if vm.equals(r(a[1]), x)? { vm.call(i, "remove()V", &[])?; return z(true) } } z(false) }),
        ("clear", |vm, a, _| { remove_where(vm, r(a[0]), |_, _| Ok(false))?; NOTHING }), ("add(Ljava/lang/Object;)", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "add"))),
    ];
    g.iface("java/util/Collection", "java/lang/Iterable", common);
    g.def("java/util/AbstractCollection", "java/lang/Object", "java/util/Collection", "", common);
    let lists: Methods = &[
        ("size", bodyless),
        ("iterator", |vm, a, _| live_iterator(vm, r(a[0]), 0)), ("listIterator", |vm, a, _| live_iterator(vm, r(a[0]), a.get(1).map_or(0, |x| *x as usize))), ("indexOf", |vm, a, _| { let v = vm.items(r(a[0]))?; i(vm.index_of(&v, r(a[1]))?.map_or(-1, |x| x as i32)) }), ("lastIndexOf", |vm, a, _| { let v = vm.items(r(a[0]))?; for k in (0..v.len()).rev() { if vm.equals(r(a[1]), v[k])? { return i(k as i32) } } i(-1) }),
        ("add(Ljava/lang/Object;)", |vm, a, _| { let n = size(vm, r(a[0]))?; vm.call(r(a[0]), "add(ILjava/lang/Object;)V", &[n as u64, a[1]])?; z(true) }),
        ("equals", |vm, a, _| { if a[0] == a[1] { return z(true) } if !vm.is(r(a[1]), "java/util/List") { return z(false) } let (x, y) = (vm.items(r(a[0]))?, vm.items(r(a[1]))?); if x.len() != y.len() { return z(false) } for (p, q) in x.iter().zip(&y) { if !vm.equals(*p, *q)? { return z(false) } } z(true) }),
        ("hashCode", |vm, a, _| { let mut h = 1i32; for x in vm.items(r(a[0]))? { h = h.wrapping_mul(31).wrapping_add(vm.hash(x)?) } i(h) }), ("sort", |vm, a, _| sort_list(vm, r(a[0]), r(a[1]))),
        ("subList", |vm, a, _| { let n = size(vm, r(a[0]))?; let (f, t) = (a[1] as i32, a[2] as i32); if f < 0 || t < f || t as usize > n { return Err(oob(vm, t, n)) } let s = vm.new("azz/SubList", Data::None); vm.set(s, "src", a[0]); vm.set(s, "off", f as u64); vm.set(s, "len", (t - f) as u64); o(s) }),
        ("of", list_of), ("copyOf", list_of), ("remove(I)", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "remove"))), ("set", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "set"))), ("add(ILjava/lang/Object;)", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "add"))),
    ];
    g.iface("java/util/List", "java/util/Collection", lists);
    g.def("java/util/AbstractList", "java/util/AbstractCollection", "java/util/List", "modCount", lists);
    g.def("java/util/AbstractSequentialList", "java/util/AbstractList", "", "", &[]);
    g.def("azz/SubList", "java/util/AbstractList", "", "src off len", &[
        ("size", |vm, a, _| Ok(vm.get(r(a[0]), "len"))),
        ("get", |vm, a, _| { let (s, f, n) = (r(vm.get(r(a[0]), "src")), vm.get(r(a[0]), "off"), vm.get(r(a[0]), "len")); if a[1] as u32 as u64 >= n { return Err(oob(vm, a[1] as i32, n as usize)) } vm.call(s, "get(I)Ljava/lang/Object;", &[f + a[1]]) }), ("set", |vm, a, _| { let (s, f) = (r(vm.get(r(a[0]), "src")), vm.get(r(a[0]), "off")); vm.call(s, "set(ILjava/lang/Object;)Ljava/lang/Object;", &[f + a[1], a[2]]) }),
        ("remove(I)", |vm, a, _| { let (s, f, n) = (r(vm.get(r(a[0]), "src")), vm.get(r(a[0]), "off"), vm.get(r(a[0]), "len")); vm.set(r(a[0]), "len", n.saturating_sub(1)); vm.call(s, "remove(I)Ljava/lang/Object;", &[f + a[1]]) }), ("add(ILjava/lang/Object;)", |vm, a, _| { let (s, f, n) = (r(vm.get(r(a[0]), "src")), vm.get(r(a[0]), "off"), vm.get(r(a[0]), "len")); vm.set(r(a[0]), "len", n + 1); vm.call(s, "add(ILjava/lang/Object;)V", &[f + a[1], a[2]]) }),
        ("clear", |vm, a, _| { let (s, f, n) = (r(vm.get(r(a[0]), "src")), vm.get(r(a[0]), "off"), vm.get(r(a[0]), "len")); vm.set(r(a[0]), "len", 0); for _ in 0..n { vm.call(s, "remove(I)Ljava/lang/Object;", &[f])?; } NOTHING }),
    ]);

    let al: Methods = &[
        ("<init>", |vm, a, m| { let v = if m.argc() == 1 && m.p(0).starts_with(['L', '[']) && !m.p(0).contains("Comparator") { if a[1] == 0 { return Err(vm.npe("null collection")) } vm.items(r(a[1]))? } else { vec![] }; *vm.dm(r(a[0])) = Data::List(v); NOTHING }),
        ("size", |vm, a, _| i(list(vm, a[0]).len() as i32)), ("isEmpty", |vm, a, _| z(list(vm, a[0]).is_empty())), ("get", |vm, a, _| { let k = at(vm, a, 0)?; o(list(vm, a[0])[k]) }), ("elementAt", |vm, a, _| { let k = at(vm, a, 0)?; o(list(vm, a[0])[k]) }), ("set", |vm, a, _| { let k = at(vm, a, 0)?; o(std::mem::replace(&mut list(vm, a[0])[k], r(a[2]))) }),
        ("add(Ljava/lang/Object;)", |vm, a, _| { list(vm, a[0]).push(r(a[1])); z(true) }), ("add(ILjava/lang/Object;)", |vm, a, _| { let k = at(vm, a, 1)?; list(vm, a[0]).insert(k, r(a[2])); NOTHING }), ("addAll(Ljava/util/Collection;)", |vm, a, _| { let v = vm.items(r(a[1]))?; let ch = !v.is_empty(); list(vm, a[0]).extend(v); z(ch) }), ("addAll(ILjava/util/Collection;)", |vm, a, _| { let k = at(vm, a, 1)?; let v = vm.items(r(a[2]))?; let ch = !v.is_empty(); list(vm, a[0]).splice(k..k, v); z(ch) }),
        ("remove(I)", |vm, a, _| { let k = at(vm, a, 0)?; o(list(vm, a[0]).remove(k)) }), ("remove(Ljava/lang/Object;)", |vm, a, _| { let v = list(vm, a[0]).clone(); match vm.index_of(&v, r(a[1]))? { Some(k) => { list(vm, a[0]).remove(k); z(true) } None => z(false) } }), ("clear", |vm, a, _| { list(vm, a[0]).clear(); NOTHING }), ("iterator", |vm, a, _| { list(vm, a[0]); live_iterator(vm, r(a[0]), 0) }), ("listIterator", |vm, a, _| { list(vm, a[0]); live_iterator(vm, r(a[0]), a.get(1).map_or(0, |x| *x as usize)) }),
        ("contains", |vm, a, _| { let v = list(vm, a[0]).clone(); z(vm.index_of(&v, r(a[1]))?.is_some()) }), ("ensureCapacity", |_, _, _| NOTHING), ("trimToSize", |_, _, _| NOTHING), ("removeRange", |vm, a, _| { let n = list(vm, a[0]).len(); list(vm, a[0]).drain((a[1] as usize).min(n)..(a[2] as usize).min(n)); NOTHING }),
        // Deque, Queue, Stack and Vector.
        ("addFirst", |vm, a, _| { list(vm, a[0]).insert(0, r(a[1])); NOTHING }), ("addLast", |vm, a, _| { list(vm, a[0]).push(r(a[1])); NOTHING }), ("offer", |vm, a, _| { list(vm, a[0]).push(r(a[1])); z(true) }), ("offerLast", |vm, a, _| { list(vm, a[0]).push(r(a[1])); z(true) }), ("offerFirst", |vm, a, _| { list(vm, a[0]).insert(0, r(a[1])); z(true) }), ("addElement", |vm, a, _| { list(vm, a[0]).push(r(a[1])); NOTHING }),
        ("poll", |vm, a, _| { let l = list(vm, a[0]); if l.is_empty() { NOTHING } else { o(l.remove(0)) } }), ("pollFirst", |vm, a, _| { let l = list(vm, a[0]); if l.is_empty() { NOTHING } else { o(l.remove(0)) } }), ("pollLast", |vm, a, _| o(list(vm, a[0]).pop().unwrap_or(0))), ("peek", |vm, a, _| o(list(vm, a[0]).first().copied().unwrap_or(0))), ("peekFirst", |vm, a, _| o(list(vm, a[0]).first().copied().unwrap_or(0))), ("peekLast", |vm, a, _| o(list(vm, a[0]).last().copied().unwrap_or(0))),
        ("getFirst", |vm, a, _| match list(vm, a[0]).first().copied() { Some(x) => o(x), None => Err(empty(vm)) }), ("element", |vm, a, _| match list(vm, a[0]).first().copied() { Some(x) => o(x), None => Err(empty(vm)) }), ("firstElement", |vm, a, _| match list(vm, a[0]).first().copied() { Some(x) => o(x), None => Err(empty(vm)) }), ("getLast", |vm, a, _| match list(vm, a[0]).last().copied() { Some(x) => o(x), None => Err(empty(vm)) }), ("lastElement", |vm, a, _| match list(vm, a[0]).last().copied() { Some(x) => o(x), None => Err(empty(vm)) }),
        ("removeFirst", |vm, a, _| if list(vm, a[0]).is_empty() { Err(empty(vm)) } else { o(list(vm, a[0]).remove(0)) }), ("remove()", |vm, a, _| if list(vm, a[0]).is_empty() { Err(empty(vm)) } else { o(list(vm, a[0]).remove(0)) }), ("pop", |vm, a, _| if list(vm, a[0]).is_empty() { Err(empty(vm)) } else { o(list(vm, a[0]).remove(0)) }), ("removeLast", |vm, a, _| match list(vm, a[0]).pop() { Some(x) => o(x), None => Err(empty(vm)) }), ("push", |vm, a, _| { list(vm, a[0]).insert(0, r(a[1])); NOTHING }),
        ("descendingIterator", |vm, a, _| { let v = list(vm, a[0]).iter().rev().copied().collect(); let l = vm.list_of(v); live_iterator(vm, l, 0) }), ("removeElementAt", |vm, a, _| { let k = at(vm, a, 0)?; list(vm, a[0]).remove(k); NOTHING }), ("removeAllElements", |vm, a, _| { list(vm, a[0]).clear(); NOTHING }), ("elements", |vm, a, _| live_iterator(vm, r(a[0]), 0)), ("addIfAbsent", |vm, a, _| { let v = list(vm, a[0]).clone(); if vm.index_of(&v, r(a[1]))?.is_some() { return z(false) } list(vm, a[0]).push(r(a[1])); z(true) }), ("remainingCapacity", |_, _, _| i(i32::MAX)), ("drainTo", |vm, a, _| { let v = std::mem::take(list(vm, a[0])); let n = v.len(); for x in v { vm.call(r(a[1]), "add(Ljava/lang/Object;)Z", &[x as u64])?; } i(n as i32) }),
    ];
    g.iface("java/util/Queue", "java/util/Collection", &[]); g.iface("java/util/Deque", "java/util/Queue", &[]);
    g.def("java/util/ArrayList", "java/util/AbstractList", "java/util/RandomAccess java/lang/Cloneable java/io/Serializable", "", al);
    g.def("java/util/LinkedList", "java/util/ArrayList", "java/util/Deque", "", &[]); g.def("java/util/ArrayDeque", "java/util/ArrayList", "java/util/Deque", "", &["add(Ljava/lang/Object;)", "addFirst", "addLast", "offer", "offerFirst", "offerLast", "push"].map(|n| (n, some as Native))); g.def("java/util/Vector", "java/util/ArrayList", "", "", &[]);
    g.def("java/util/Stack", "java/util/Vector", "", "", &[("push", |vm, a, _| { list(vm, a[0]).push(r(a[1])); Ok(a[1]) }), ("pop", |vm, a, _| match list(vm, a[0]).pop() { Some(x) => o(x), None => Err(vm.throw("java/util/EmptyStackException", "")) }), ("peek", |vm, a, _| match list(vm, a[0]).last().copied() { Some(x) => o(x), None => Err(vm.throw("java/util/EmptyStackException", "")) }), ("empty", |vm, a, _| z(list(vm, a[0]).is_empty())), ("search", |vm, a, _| { let v: Vec<Ref> = list(vm, a[0]).iter().rev().copied().collect(); i(vm.index_of(&v, r(a[1]))?.map_or(-1, |x| x as i32 + 1)) })]);
    fn pq_add(vm: &mut Vm, a: &[u64], _: &Method) -> R {
        let c = r(vm.get(r(a[0]), "cmp"));
        let (mut lo, mut hi) = (0, list(vm, a[0]).len());
        while lo < hi { let m = (lo + hi) / 2; let x = list(vm, a[0])[m]; if vm.compare(c, x, r(a[1]))?.is_le() { lo = m + 1 } else { hi = m } }
        list(vm, a[0]).insert(lo, r(a[1]));
        z(true)
    }
    let pq: Methods = &[
        ("<init>", |vm, a, m| { *vm.dm(r(a[0])) = Data::List(vec![]); for k in 0..m.argc() { if m.p(k).contains("Comparator") { vm.set(r(a[0]), "cmp", a[k + 1]) } else if m.p(k).starts_with('L') { for x in vm.items(r(a[k + 1]))? { pq_add(vm, &[a[0], x as u64], m)?; } } } NOTHING }),
        ("add(Ljava/lang/Object;)", pq_add), ("offer", pq_add), ("put", pq_add), ("addAll(Ljava/util/Collection;)", |vm, a, m| { for x in vm.items(r(a[1]))? { pq_add(vm, &[a[0], x as u64], m)?; } z(true) }), ("comparator", |vm, a, _| Ok(vm.get(r(a[0]), "cmp"))),
    ];
    g.def("java/util/PriorityQueue", "java/util/ArrayList", "java/util/Queue", "cmp", pq);
    g.def("azz/Iter", "java/lang/Object", "java/util/ListIterator java/util/Enumeration", "keys", &[
        ("hasNext", |vm, a, _| { let n = it_len(vm, a[0])?; z(it(vm, a[0]).pos < n) }), ("hasMoreElements", |vm, a, _| { let n = it_len(vm, a[0])?; z(it(vm, a[0]).pos < n) }), ("next", |vm, a, _| it_step(vm, a[0], false)), ("nextElement", |vm, a, _| it_step(vm, a[0], false)), ("remove", |vm, a, _| it_remove(vm, a[0])),
        ("hasPrevious", |vm, a, _| z(it(vm, a[0]).pos > 0)), ("previous", |vm, a, _| it_step(vm, a[0], true)), ("nextIndex", |vm, a, _| i(it(vm, a[0]).pos as i32)), ("previousIndex", |vm, a, _| i(it(vm, a[0]).pos as i32 - 1)),
        ("set", |vm, a, _| { let (s, k) = (it(vm, a[0]).src, it(vm, a[0]).last); if k == usize::MAX { return Err(vm.throw("java/lang/IllegalStateException", "")) } vm.call(s, "set(ILjava/lang/Object;)Ljava/lang/Object;", &[k as u64, a[1]])?; NOTHING }),
        ("add", |vm, a, _| { let (s, k) = (it(vm, a[0]).src, it(vm, a[0]).pos); let i = it(vm, a[0]); i.pos += 1; i.last = usize::MAX; i.len = usize::MAX; vm.call(s, "add(ILjava/lang/Object;)V", &[k as u64, a[1]])?; NOTHING }),
    ]);
}

/// Navigation in sorted maps and sets: the entry before, at or after a key.
fn near(vm: &mut Vm, a: &[u64], name: &str) -> Res<Option<usize>> {
    let n = map(vm, r(a[0])).ents.len();
    if name.starts_with("first") || name.starts_with("pollFirst") { return Ok((n > 0).then_some(0)) }
    if name.starts_with("last") || name.starts_with("pollLast") { return Ok(n.checked_sub(1)) }
    let f = find(vm, r(a[0]), r(a[1]))?.map_err(|e| e.1);
    Ok(if name.starts_with("floor") { match f { Ok(i) => Some(i), Err(i) => i.checked_sub(1) } } else if name.starts_with("lower") { match f { Ok(i) | Err(i) => i.checked_sub(1) } } else if name.starts_with("ceiling") { match f { Ok(i) | Err(i) => Some(i) } } else { match f { Ok(i) => Some(i + 1), Err(i) => Some(i) } }.filter(|i| *i < n))
}
fn eldest(vm: &mut Vm, m: Ref) -> R {
    if vm.overrides(m, "removeEldestEntry(Ljava/util/Map$Entry;)Z").is_none() { return NOTHING }
    let first = map(vm, m).ents.iter().position(|e| e.is_some());
    let e = entry_at(vm, m, first)?;
    if e != 0 && vm.call(m, "removeEldestEntry(Ljava/util/Map$Entry;)Z", &[e])? != 0 { let k = r(vm.get(r(e), "key")); map_del(vm, m, k)?; }
    NOTHING
}

fn maps(g: &mut Registry) {
    let abs: Methods = &[
        ("entrySet", bodyless),
        ("size", |vm, a, _| { let s = r(vm.call(r(a[0]), "entrySet()Ljava/util/Set;", &[])?); i(size(vm, s)? as i32) }), ("isEmpty", |vm, a, _| z(size(vm, r(a[0]))? == 0)), ("containsKey", |vm, a, _| { for (k, _) in pairs(vm, r(a[0]))? { if vm.equals(k, r(a[1]))? { return z(true) } } z(false) }), ("containsValue", |vm, a, _| { for (_, v) in pairs(vm, r(a[0]))? { if vm.equals(v, r(a[1]))? { return z(true) } } z(false) }),
        ("get", |vm, a, _| { for (k, v) in pairs(vm, r(a[0]))? { if vm.equals(k, r(a[1]))? { return o(v) } } NOTHING }), ("getOrDefault", |vm, a, _| { let v = vm.call(r(a[0]), "get(Ljava/lang/Object;)Ljava/lang/Object;", &[a[1]])?; Ok(if v == 0 { a[2] } else { v }) }), ("putAll", |vm, a, _| { for (k, v) in pairs(vm, r(a[1]))? { vm.call(r(a[0]), "put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", &[k as u64, v as u64])?; } NOTHING }),
        ("putIfAbsent", |vm, a, _| { let v = vm.call(r(a[0]), "get(Ljava/lang/Object;)Ljava/lang/Object;", &[a[1]])?; if v == 0 { vm.call(r(a[0]), "put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", &[a[1], a[2]])?; } Ok(v) }), ("keySet", |vm, a, _| view(vm, a, 0)), ("values", |vm, a, _| view(vm, a, 1)), ("clear", |vm, a, _| { for (k, _) in pairs(vm, r(a[0]))? { vm.call(r(a[0]), "remove(Ljava/lang/Object;)Ljava/lang/Object;", &[k as u64])?; } NOTHING }),
        ("toString", |vm, a, _| { let mut p = vec![]; for (k, v) in pairs(vm, r(a[0]))? { p.push(format!("{}={}", vm.to_s(k)?, if v == r(a[0]) { "(this Map)".into() } else { vm.to_s(v)? })) } let s = format!("{{{}}}", p.join(", ")); o(vm.str(&s)) }),
        ("hashCode", |vm, a, _| { let mut h = 0i32; for (k, v) in pairs(vm, r(a[0]))? { h = h.wrapping_add(vm.hash(k)? ^ vm.hash(v)?) } i(h) }), ("equals", |vm, a, _| { if a[0] == a[1] { return z(true) } if !vm.is(r(a[1]), "java/util/Map") { return z(false) } let p = pairs(vm, r(a[0]))?; if p.len() != size(vm, r(a[1]))? { return z(false) } for (k, v) in p { let w = r(vm.call(r(a[1]), "get(Ljava/lang/Object;)Ljava/lang/Object;", &[k as u64])?); if !vm.equals(v, w)? { return z(false) } } z(true) }),
        ("of", map_of), ("entry", |vm, a, _| { if a[0] == 0 || a[1] == 0 { return Err(vm.npe("null in an entry")) } o(entry(vm, r(a[0]), r(a[1]), 0)) }), ("ofEntries", map_of), ("put", |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", "put"))),
    ];
    g.iface("java/util/Map", "", abs); g.iface("java/util/SortedMap", "java/util/Map", &[]); g.iface("java/util/NavigableMap", "java/util/SortedMap", &[]); g.iface("java/util/concurrent/ConcurrentMap", "java/util/Map", &[]); g.iface("java/util/concurrent/ConcurrentNavigableMap", "java/util/concurrent/ConcurrentMap java/util/NavigableMap", &[]);
    g.iface("java/util/Map$Entry", "", &[("comparingByKey()", |vm, _, _| o(comparator(vm, 6, 0, 0))), ("comparingByValue()", |vm, _, _| o(comparator(vm, 7, 0, 0))), ("comparingByKey", |vm, a, _| o(comparator(vm, 6, 0, a[0]))), ("comparingByValue", |vm, a, _| o(comparator(vm, 7, 0, a[0])))]);
    g.def("java/util/AbstractMap", "java/lang/Object", "java/util/Map", "", abs);
    let entries: Methods = &[
        ("<init>", |vm, a, m| { if m.argc() == 2 { vm.set(r(a[0]), "key", a[1]); vm.set(r(a[0]), "value", a[2]) } else { let (k, v) = (vm.call(r(a[1]), "getKey()Ljava/lang/Object;", &[])?, vm.call(r(a[1]), "getValue()Ljava/lang/Object;", &[])?); vm.set(r(a[0]), "key", k); vm.set(r(a[0]), "value", v) } NOTHING }), ("getKey", |vm, a, _| Ok(vm.get(r(a[0]), "key"))), ("getValue", |vm, a, _| Ok(vm.get(r(a[0]), "value"))),
        ("setValue", |vm, a, _| { let old = vm.get(r(a[0]), "value"); vm.set(r(a[0]), "value", a[1]); let (m, k) = (r(vm.get(r(a[0]), "map")), r(vm.get(r(a[0]), "key"))); if m != 0 { map_put(vm, m, k, r(a[1]))?; } Ok(old) }), ("toString", |vm, a, _| { let (k, v) = (r(vm.get(r(a[0]), "key")), r(vm.get(r(a[0]), "value"))); let s = format!("{}={}", vm.to_s(k)?, vm.to_s(v)?); o(vm.str(&s)) }),
        ("hashCode", |vm, a, _| { let (k, v) = (r(vm.get(r(a[0]), "key")), r(vm.get(r(a[0]), "value"))); i(vm.hash(k)? ^ vm.hash(v)?) }), ("equals", |vm, a, _| { if !vm.is(r(a[1]), "java/util/Map$Entry") { return z(false) } let (k, v) = (r(vm.call(r(a[1]), "getKey()Ljava/lang/Object;", &[])?), r(vm.call(r(a[1]), "getValue()Ljava/lang/Object;", &[])?)); let (k2, v2) = (r(vm.get(r(a[0]), "key")), r(vm.get(r(a[0]), "value"))); z(vm.equals(k, k2)? && vm.equals(v, v2)?) }),
    ];
    g.def("java/util/AbstractMap$SimpleEntry", "java/lang/Object", "java/util/Map$Entry", "key value map", entries); g.def("java/util/AbstractMap$SimpleImmutableEntry", "java/util/AbstractMap$SimpleEntry", "", "", &[]);
    let hm: Methods = &[
        ("<init>", |vm, a, m| { *vm.dm(r(a[0])) = Data::None; map(vm, r(a[0])); match (m.p(0), m.p(2)) { ("Ljava/util/Comparator;", _) => map(vm, r(a[0])).cmp = r(a[1]), (_, "Z") => map(vm, r(a[0])).lru = a[3] != 0, (p, _) if p.contains("Map;") => { for (k, v) in pairs(vm, r(a[1]))? { map_put(vm, r(a[0]), k, v)?; } } _ => {} } NOTHING }),
        ("size", |vm, a, _| i(map(vm, r(a[0])).live as i32)), ("isEmpty", |vm, a, _| z(map(vm, r(a[0])).live == 0)), ("get", |vm, a, _| o(map_get(vm, r(a[0]), r(a[1]))?.unwrap_or(0))), ("getOrDefault", |vm, a, _| Ok(map_get(vm, r(a[0]), r(a[1]))?.map_or(a[2], |v| v as u64))), ("containsKey", |vm, a, _| z(find(vm, r(a[0]), r(a[1]))?.is_ok())),
        ("put", |vm, a, _| { let old = map_put(vm, r(a[0]), r(a[1]), r(a[2]))?; if old.is_none() { eldest(vm, r(a[0]))?; } o(old.unwrap_or(0)) }), ("putIfAbsent", |vm, a, _| match map_get(vm, r(a[0]), r(a[1]))? { Some(v) if v != 0 => o(v), had => { map_put(vm, r(a[0]), r(a[1]), r(a[2]))?; if had.is_none() { eldest(vm, r(a[0]))?; } NOTHING } }), ("remove(Ljava/lang/Object;)", |vm, a, _| o(map_del(vm, r(a[0]), r(a[1]))?.unwrap_or(0))), ("remove(Ljava/lang/Object;Ljava/lang/Object;)", |vm, a, _| { let ok = map_swap(vm, r(a[0]), r(a[1]), r(a[2]), None)?; z(ok) }),
        ("replace(Ljava/lang/Object;Ljava/lang/Object;)", |vm, a, _| { if find(vm, r(a[0]), r(a[1]))?.is_ok() { o(map_put(vm, r(a[0]), r(a[1]), r(a[2]))?.unwrap_or(0)) } else { NOTHING } }), ("replace", |vm, a, _| { let ok = map_swap(vm, r(a[0]), r(a[1]), r(a[2]), Some(r(a[3])))?; z(ok) }),
        ("clear", |vm, a, _| { map(vm, r(a[0])).clear(); NOTHING }), ("entrySet", |vm, a, _| view(vm, a, 2)), ("removeEldestEntry", |_, _, _| z(false)), ("keys", |vm, a, _| { let k = view(vm, a, 0)?; iterator(vm, r(k)) }), ("elements", |vm, a, _| { let k = view(vm, a, 1)?; iterator(vm, r(k)) }), ("contains", |vm, a, _| z(find(vm, r(a[0]), r(a[1]))?.is_ok())),
        ("forEach", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("null function")) } let v = pairs(vm, r(a[0]))?; each(vm, a, &v, |vm, k, v| { vm.call(r(a[1]), "accept(Ljava/lang/Object;Ljava/lang/Object;)V", &[k as u64, v as u64])?; Ok(()) }) }), ("newKeySet", |vm, _, _| o(new_map(vm, "java/util/LinkedHashSet"))),
    ];
    g.def("java/util/HashMap", "java/util/AbstractMap", "java/lang/Cloneable java/io/Serializable", "", hm);
    for c in ["java/util/LinkedHashMap", "java/util/WeakHashMap"] { g.def(c, "java/util/HashMap", "", "", &[]) }
    // These take no null, neither for a key nor for a value, and their contains() asks for a value.
    fn no_null(vm: &mut Vm, a: &[u64], m: &Method) -> R {
        if a[1..].iter().enumerate().any(|(k, x)| *x == 0 && m.p(k).starts_with('L')) { return Err(vm.npe("null key or value")) }
        let f = vm.reg.map["java/util/HashMap"].find(&m.info).unwrap();
        f(vm, a, m)
    }
    let strict: Methods = &[("put", no_null), ("putIfAbsent", no_null), ("get", no_null), ("containsKey", no_null), ("remove", no_null), ("replace", no_null),
        ("contains", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("null value")) } for (_, v) in pairs(vm, r(a[0]))? { if vm.equals(v, r(a[1]))? { return z(true) } } z(false) })];
    g.def("java/util/Hashtable", "java/util/HashMap", "", "", strict);
    g.def("java/util/concurrent/ConcurrentHashMap", "java/util/HashMap", "java/util/concurrent/ConcurrentMap", "", strict);
    fn nav_entry(vm: &mut Vm, a: &[u64], m: &Method) -> R { let k = near(vm, a, &m.info.name)?; let e = entry_at(vm, r(a[0]), k)?; if m.info.name.starts_with("poll") { if let Some(k) = k { map(vm, r(a[0])).remove(k); } } Ok(e) }
    fn nav_key(vm: &mut Vm, a: &[u64], m: &Method) -> R { match near(vm, a, &m.info.name)?.and_then(|k| map(vm, r(a[0])).ents[k]) { Some(e) => o(e.1), None if m.info.name.starts_with("first") || m.info.name.starts_with("last") => Err(empty(vm)), None => NOTHING } }
    let tm: Methods = &[("firstEntry", nav_entry), ("lastEntry", nav_entry), ("floorEntry", nav_entry), ("ceilingEntry", nav_entry), ("lowerEntry", nav_entry), ("higherEntry", nav_entry), ("pollFirstEntry", nav_entry), ("pollLastEntry", nav_entry), ("firstKey", nav_key), ("lastKey", nav_key), ("floorKey", nav_key), ("ceilingKey", nav_key), ("lowerKey", nav_key), ("higherKey", nav_key),
        ("comparator", |vm, a, _| o(map(vm, r(a[0])).cmp))];
    g.def("java/util/TreeMap", "java/util/HashMap", "java/util/NavigableMap", "", tm); g.def("java/util/concurrent/ConcurrentSkipListMap", "java/util/TreeMap", "java/util/concurrent/ConcurrentNavigableMap", "", &[]);

    // Sets are maps without values.
    let sets: Methods = &[("equals", |vm, a, _| { if a[0] == a[1] { return z(true) } if !vm.is(r(a[1]), "java/util/Set") || size(vm, r(a[0]))? != size(vm, r(a[1]))? { return z(false) } for x in vm.items(r(a[0]))? { if !contains(vm, r(a[1]), x)? { return z(false) } } z(true) }), ("hashCode", |vm, a, _| { let mut h = 0i32; for x in vm.items(r(a[0]))? { h = h.wrapping_add(vm.hash(x)?) } i(h) }), ("of", set_of), ("copyOf", set_of)];
    g.iface("java/util/Set", "java/util/Collection", sets); g.iface("java/util/SortedSet", "java/util/Set", &[]); g.iface("java/util/NavigableSet", "java/util/SortedSet", &[]);
    g.def("java/util/AbstractSet", "java/util/AbstractCollection", "java/util/Set", "", sets);
    g.def("azz/MapView", "java/util/AbstractSet", "java/util/NavigableSet", "src kind", &[
        ("size", |vm, a, _| { let m = r(vm.get(r(a[0]), "src")); i(size(vm, m)? as i32) }), ("iterator", |vm, a, _| iterator(vm, r(a[0]))), ("contains", |vm, a, _| { let m = r(vm.get(r(a[0]), "src")); if vm.get(r(a[0]), "kind") == 0 { return vm.call(m, "containsKey(Ljava/lang/Object;)Z", &[a[1]]) } let v = vm.items(r(a[0]))?; z(vm.index_of(&v, r(a[1]))?.is_some()) }), ("clear", |vm, a, _| { let m = r(vm.get(r(a[0]), "src")); vm.call(m, "clear()V", &[]) }),
        ("first", |vm, a, _| match vm.items(r(a[0]))?.first() { Some(x) => o(*x), None => Err(empty(vm)) }), ("last", |vm, a, _| match vm.items(r(a[0]))?.last() { Some(x) => o(*x), None => Err(empty(vm)) }),
        ("remove(Ljava/lang/Object;)", |vm, a, _| { let m = r(vm.get(r(a[0]), "src")); if vm.get(r(a[0]), "kind") == 0 && matches!(vm.d(m), Data::Map(_)) { return z(map_del(vm, m, r(a[1]))?.is_some()) } let v = vm.items(r(a[0]))?; match vm.index_of(&v, r(a[1]))? { Some(k) => { let key = pairs(vm, m)?[k].0; vm.call(m, "remove(Ljava/lang/Object;)Ljava/lang/Object;", &[key as u64])?; z(true) } None => z(false) } }),
    ]);
    let hs: Methods = &[
        ("<init>", |vm, a, m| { *vm.dm(r(a[0])) = Data::None; map(vm, r(a[0])); if m.p(0) == "Ljava/util/Comparator;" { map(vm, r(a[0])).cmp = r(a[1]) } else if m.p(0).starts_with('L') { for x in vm.items(r(a[1]))? { map_put(vm, r(a[0]), x, 0)?; } } NOTHING }),
        ("size", |vm, a, _| i(map(vm, r(a[0])).live as i32)), ("add(Ljava/lang/Object;)", |vm, a, _| { if find(vm, r(a[0]), r(a[1]))?.is_ok() { return z(false) } map_put(vm, r(a[0]), r(a[1]), 0)?; z(true) }), ("contains", |vm, a, _| z(find(vm, r(a[0]), r(a[1]))?.is_ok())), ("remove(Ljava/lang/Object;)", |vm, a, _| z(map_del(vm, r(a[0]), r(a[1]))?.is_some())), ("clear", |vm, a, _| { map(vm, r(a[0])).clear(); NOTHING }), ("iterator", |vm, a, _| { map(vm, r(a[0])); iterator(vm, r(a[0])) }),
    ];
    g.def("java/util/HashSet", "java/util/AbstractSet", "java/lang/Cloneable java/io/Serializable", "", hs); g.def("java/util/LinkedHashSet", "java/util/HashSet", "", "", &[]);
}

fn arr(vm: &mut Vm, x: u64) -> Res<Ref> { if x == 0 { Err(vm.npe("null array")) } else { Ok(r(x)) } }
fn arrays(g: &mut Registry) {
    fn range(vm: &mut Vm, a: &[u64], m: &Method) -> Res<(usize, usize)> { let n = crate::interp::array_len(vm.d(r(a[0]))); if m.p(1) == "I" && m.p(2) == "I" && m.argc() > 2 { let (f, t) = (a[1] as i32, a[2] as i32); if f < 0 || t < f || t as usize > n { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("{f}..{t} of {n}"))) } Ok((f as usize, t as usize)) } else { Ok((0, n)) } }
    g.def("java/util/Arrays", "java/lang/Object", "", "", &[
        ("asList", |vm, a, _| { arr(vm, a[0])?; let l = vm.new("java/util/Arrays$ArrayList", Data::None); vm.set(l, "of", a[0]); o(l) }),
        ("fill", |vm, a, m| { let x = arr(vm, a[0])?; let (f, t) = range(vm, a, m)?; let v = *a.last().unwrap(); for k in f..t { crate::interp::store(vm.dm(x), k, v); } NOTHING }),
        ("sort", |vm, a, m| {
            let x = arr(vm, a[0])?;
            let (f, t) = if m.p(1).starts_with('L') { (0, crate::interp::array_len(vm.d(x))) } else { range(vm, a, m)? };
            match vm.dm(x) { Data::Bytes(v) => v[f..t].sort(), Data::Chars(v) => v[f..t].sort(), Data::Shorts(v) => v[f..t].sort(), Data::Ints(v) => v[f..t].sort(), Data::Longs(v) => v[f..t].sort(), Data::Floats(v) => v[f..t].sort_by(|a, b| a.total_cmp(b)), Data::Doubles(v) => v[f..t].sort_by(|a, b| a.total_cmp(b)),
                Data::Refs(v) => { let mut p = v[f..t].to_vec(); let cmp = if m.info.params.last().is_some_and(|p| p.contains("Comparator")) { r(*a.last().unwrap()) } else { 0 }; vm.sort(&mut p, cmp)?; if let Data::Refs(v) = vm.dm(x) { v[f..t].copy_from_slice(&p) } } _ => {} }
            NOTHING
        }),
        ("copyOf", copy_of), ("copyOfRange", copy_of_range),
        ("toString", |vm, a, _| { if a[0] == 0 { return o(vm.str("null")) } let mut p = vec![]; for x in boxed_items(vm, r(a[0])) { p.push(vm.to_s(x)?) } let s = format!("[{}]", p.join(", ")); o(vm.str(&s)) }), ("deepToString", |vm, a, _| { let s = deep(vm, r(a[0]))?; o(vm.str(&s)) }),
        ("equals", |vm, a, _| { if a[0] == a[1] { return z(true) } if a[0] == 0 || a[1] == 0 { return z(false) } let (x, y) = (boxed_items(vm, r(a[0])), boxed_items(vm, r(a[1]))); if x.len() != y.len() { return z(false) } for (p, q) in x.iter().zip(&y) { if !vm.equals(*p, *q)? { return z(false) } } z(true) }), ("hashCode", |vm, a, _| { let mut h = if a[0] == 0 { 0 } else { 1i32 }; for x in boxed_items(vm, r(a[0])) { h = h.wrapping_mul(31).wrapping_add(vm.hash(x)?) } i(h) }),
        ("binarySearch", |vm, a, m| { let ty = m.p(0)[1..].to_string(); let v = boxed_items(vm, r(a[0])); let k = if ty.starts_with('L') { r(a[1]) } else { vm.boxed(&ty, a[1]) }; let c = if m.argc() > 2 { r(a[2]) } else { 0 }; let (mut lo, mut hi) = (0, v.len()); while lo < hi { let mid = (lo + hi) / 2; match vm.compare(c, v[mid], k)? { Ordering::Equal => return i(mid as i32), Ordering::Less => lo = mid + 1, _ => hi = mid } } i(-(lo as i32) - 1) }),
    ]);
    // Fixed in size, and what is put in it is put into the array.
    g.def("java/util/Arrays$ArrayList", "java/util/AbstractList", "java/util/RandomAccess java/io/Serializable", "of", &[
        ("size", |vm, a, _| { let l = vm.get(r(a[0]), "of"); i(list(vm, l).len() as i32) }), ("get", |vm, a, _| { let l = vm.get(r(a[0]), "of"); let v = list(vm, l); match v.get(a[1] as i32 as usize) { Some(x) => o(*x), None => { let n = v.len(); Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={n}; index={}", a[1] as i32))) } } }),
        ("set", |vm, a, _| { let l = vm.get(r(a[0]), "of"); let v = list(vm, l); match v.get_mut(a[1] as i32 as usize) { Some(x) => o(std::mem::replace(x, r(a[2]))), None => { let n = v.len(); Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={n}; index={}", a[1] as i32))) } } }),
    ]);
    g.def("java/util/Collections", "java/lang/Object", "", "", &[
        ("sort", |vm, a, _| sort_list(vm, r(a[0]), a.get(1).map_or(0, |x| r(*x)))), 
        ("max", |vm, a, _| extreme(vm, a, true)), ("min", |vm, a, _| extreme(vm, a, false)), ("frequency", |vm, a, _| { let mut n = 0; for x in vm.items(r(a[0]))? { if vm.equals(x, r(a[1]))? { n += 1 } } i(n) }),
        ("unmodifiableList", |vm, a, _| { let l = vm.new("java/util/Collections$UnmodifiableList", Data::None); vm.set(l, "of", a[0]); o(l) }), 
        ("emptyIterator", |vm, _, _| { let l = vm.list_of(vec![]); live_iterator(vm, l, 0) }), ("singletonList", |vm, a, _| o(vm.new(FIXED, Data::List(vec![r(a[0])])))), ("nCopies", |vm, a, _| { let n = a[0] as i32; if n < 0 { return Err(vm.throw("java/lang/IllegalArgumentException", &format!("List length = {n}"))) } o(vm.new(FIXED, Data::List(vec![r(a[1]); n as usize]))) }),
        ("addAll", |vm, a, _| { for x in vm.items(r(a[1]))? { vm.call(r(a[0]), "add(Ljava/lang/Object;)Z", &[x as u64])?; } z(true) }), ("reverseOrder", |vm, a, _| o(comparator(vm, 2, a.first().copied().unwrap_or(0), 0))), ("list", |vm, a, _| { let v = vm.items(r(a[0]))?; o(vm.list_of(v)) }), ("enumeration", |vm, a, _| iterator(vm, r(a[0]))), ("binarySearch", |vm, a, _| { let v = vm.items(r(a[0]))?; let c = a.get(2).map_or(0, |x| r(*x)); let (mut lo, mut hi) = (0, v.len()); while lo < hi { let m = (lo + hi) / 2; match vm.compare(c, v[m], r(a[1]))? { Ordering::Equal => return i(m as i32), Ordering::Less => lo = m + 1, _ => hi = m } } i(-(lo as i32) - 1) }),
    ]);
}
fn extreme(vm: &mut Vm, a: &[u64], max: bool) -> R { let v = vm.items(r(a[0]))?; let c = a.get(1).map_or(0, |x| r(*x)); let Some(mut b) = v.first().copied() else { return Err(empty(vm)) }; for x in &v[1..] { let q = vm.compare(c, *x, b)?; if if max { q.is_gt() } else { q.is_lt() } { b = *x } } o(b) }
/// `class` is that of the new array, or 0 for the same.
fn copy_range(vm: &mut Vm, x: Ref, f: i32, t: i32, class: u64) -> R {
    let len = crate::interp::array_len(vm.d(x));
    if f < 0 || f as usize > len { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={len}; index={f}"))) }
    let (f, t) = (f as usize, t as usize);
    macro_rules! cut { ($($k:ident)*) => { match vm.d(x) { $(Data::$k(v) => { let mut w: Vec<_> = v.get(f..t.min(v.len())).map_or(vec![], |s| s.to_vec()); w.resize(t - f, Default::default()); Data::$k(w) })* _ => Data::None } } }
    let d = cut!(Bytes Chars Shorts Ints Longs Floats Doubles Refs);
    let mut c = vm.class_of(x);
    if class != 0 {
        c = super::lang::cls(vm, class);
        let ty = vm.classes[c as usize].name[1..].to_string();
        if let (Data::Refs(v), false) = (&d, &*ty == "Ljava/lang/Object;") {
            let e = vm.class(&ty);
            for y in v { if *y != 0 { let k = vm.class_of(*y); if !vm.is_sub(k, e) { let m = format!("{} cannot be stored in an array of type {}", vm.class_name(*y), vm.java_name(c)); return Err(vm.throw("java/lang/ArrayStoreException", &m)) } } }
        }
    }
    o(vm.new_of(c, d))
}
fn copy_of(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (x, n) = (arr(vm, a[0])?, a[1] as i32);
    if n < 0 { return Err(vm.throw("java/lang/NegativeArraySizeException", &n.to_string())) }
    copy_range(vm, x, 0, n, if m.argc() > 2 { a[2] } else { 0 })
}
fn copy_of_range(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (x, f, t) = (arr(vm, a[0])?, a[1] as i32, a[2] as i32);
    if f > t { return Err(vm.throw("java/lang/IllegalArgumentException", &format!("{f} > {t}"))) }
    copy_range(vm, x, f, t, if m.argc() > 3 { a[3] } else { 0 })
}
/// The elements of any array, numbers in their boxes.
pub fn boxed_items(vm: &mut Vm, x: Ref) -> Vec<Ref> {
    if x == 0 { return vec![] }
    if let Data::Refs(v) = vm.d(x) { return v.clone() }
    let ty = vm.classes[vm.class_of(x) as usize].name[1..].to_string();
    (0..crate::interp::array_len(vm.d(x))).map(|k| { let v = crate::interp::load(vm.d(x), k).unwrap_or(0); vm.boxed(&ty, v) }).collect()
}
fn deep(vm: &mut Vm, x: Ref) -> Res<String> { if x == 0 { return Ok("null".into()) } if vm.classes[vm.class_of(x) as usize].elem == 0 { return vm.to_s(x) } let mut p = vec![]; for y in boxed_items(vm, x) { p.push(deep(vm, y)?) } Ok(format!("[{}]", p.join(", "))) }

fn functional(g: &mut Registry) {
    let cmp: Methods = &[
        ("reversed", |vm, a, _| o(comparator(vm, 2, a[0], 0))), ("thenComparing(Ljava/util/Comparator;)", |vm, a, _| o(comparator(vm, 3, a[0], a[1]))), ("thenComparing(Ljava/util/function/Function;)", |vm, a, _| { let k = comparator(vm, 5, a[1], 0); o(comparator(vm, 3, a[0], k as u64)) }), ("thenComparingInt", |vm, a, _| { let k = comparator(vm, 8, a[1], 0); o(comparator(vm, 3, a[0], k as u64)) }),
        ("comparing", |vm, a, _| o(comparator(vm, 5, a[0], a.get(1).copied().unwrap_or(0)))), ("comparingInt", |vm, a, _| o(comparator(vm, 8, a[0], 0))), ("comparingLong", |vm, a, _| o(comparator(vm, 9, a[0], 0))), ("comparingDouble", |vm, a, _| o(comparator(vm, 10, a[0], 0))), ("naturalOrder", |vm, _, _| o(comparator(vm, 0, 0, 0))), ("reverseOrder", |vm, _, _| o(comparator(vm, 2, 0, 0))), ("nullsFirst", |vm, a, _| o(comparator(vm, 11, a[0], 0))), ("nullsLast", |vm, a, _| o(comparator(vm, 12, a[0], 0))),
    ];
    g.iface("java/util/Comparator", "", cmp);
    g.def("azz/Cmp", "java/lang/Object", "java/util/Comparator", "kind a b", &[("compare", |vm, a, _| {
        let (me, x, y) = (r(a[0]), r(a[1]), r(a[2]));
        let (p, q) = (r(vm.get(me, "a")), r(vm.get(me, "b")));
        let kind = vm.get(me, "kind");
        let by = |vm: &mut Vm, sig: &str, ty: &str| -> Res<Ordering> { let (u, v) = (vm.call(p, sig, &[x as u64])?, vm.call(p, sig, &[y as u64])?); let (u, v) = (vm.boxed(ty, u), vm.boxed(ty, v)); vm.compare(0, u, v) };
        i(match kind {
            2 => vm.compare(p, y, x)?, 3 => { let c = vm.compare(p, x, y)?; if c.is_eq() { vm.compare(q, x, y)? } else { c } }
            4 => vm.s(x).to_lowercase().cmp(&vm.s(y).to_lowercase()),
            5 => { let (u, v) = (r(vm.call(p, APPLY, &[x as u64])?), r(vm.call(p, APPLY, &[y as u64])?)); vm.compare(q, u, v)? }
            6 | 7 => { let s = if kind == 6 { "getKey()Ljava/lang/Object;" } else { "getValue()Ljava/lang/Object;" }; let (u, v) = (r(vm.call(x, s, &[])?), r(vm.call(y, s, &[])?)); vm.compare(q, u, v)? }
            8 => by(vm, "applyAsInt(Ljava/lang/Object;)I", "I")?, 9 => by(vm, "applyAsLong(Ljava/lang/Object;)J", "J")?, 10 => by(vm, "applyAsDouble(Ljava/lang/Object;)D", "D")?,
            11 | 12 if x == 0 || y == 0 => { let c = (x != 0).cmp(&(y != 0)); if kind == 11 { c } else { c.reverse() } } 11 | 12 => vm.compare(p, x, y)?,
            _ => vm.compare(0, x, y)?,
        } as i32)
    })]);
    g.def("java/util/Objects", "java/lang/Object", "", "", &[
        ("equals", |vm, a, _| z(vm.equals(r(a[0]), r(a[1]))?)), ("hashCode", |vm, a, _| i(vm.hash(r(a[0]))?)), ("hash", |vm, a, _| { let mut h = 1i32; for x in vm.items(r(a[0]))? { h = h.wrapping_mul(31).wrapping_add(vm.hash(x)?) } i(h) }), ("toString", |vm, a, _| { if a[0] == 0 && a.len() > 1 { return Ok(a[1]) } let s = vm.to_s(r(a[0]))?; o(vm.str(&s)) }), ("isNull", |_, a, _| z(a[0] == 0)), ("nonNull", |_, a, _| z(a[0] != 0)),
        ("requireNonNull", |vm, a, m| if a[0] == 0 { let s = if m.p(1) == "Ljava/lang/String;" { vm.s(r(a[1])) } else { String::new() }; Err(vm.npe(&s)) } else { Ok(a[0]) }), ("requireNonNullElse", |_, a, _| Ok(if a[0] == 0 { a[1] } else { a[0] })), ("checkIndex", |vm, a, _| if a[0] as i32 >= 0 && (a[0] as i32) < a[1] as i32 { Ok(a[0]) } else { Err(oob(vm, a[0] as i32, a[1] as usize)) }),
    ]);
}

/// A stream of these objects, or of the numbers in them: "L", "I", "J" or "D".
pub fn stream(vm: &mut Vm, v: Vec<Ref>, ty: &str) -> R {
    let c = vm.class("[Ljava/lang/Object;");
    let a = vm.new_of(c, Data::Refs(v));
    vm.call_static("Lazz/stream/Streams;", "of([Ljava/lang/Object;I)Ljava/util/stream/BaseStream;", &[a as u64, match ty { "I" => 1, "J" => 2, "D" => 3, _ => 0 }])
}

pub fn register(g: &mut Registry) {
    collections(g);
    let fixed: Native = |vm, _, _| Err(vm.throw("java/lang/UnsupportedOperationException", ""));
    g.def("java/util/Collections$UnmodifiableList", "java/util/AbstractList", "java/util/RandomAccess", "of", &["add(Ljava/lang/Object;)", "add(ILjava/lang/Object;)", "add", "addAll", "remove(I)", "remove(Ljava/lang/Object;)", "remove", "removeAll", "removeIf", "retainAll", "clear", "set", "sort", "replaceAll"].map(|n| (n, fixed)));
    g.add("java/util/Collections$UnmodifiableList", &[("size", |vm, a, _| { let l = r(vm.get(r(a[0]), "of")); i(size(vm, l)? as i32) }), ("get", |vm, a, _| { let l = r(vm.get(r(a[0]), "of")); vm.call(l, "get(I)Ljava/lang/Object;", &a[1..2]) })]);
    g.def("java/util/ImmutableCollections$ListN", "java/util/ArrayList", "", "", &["add(Ljava/lang/Object;)", "add(ILjava/lang/Object;)", "add", "addAll", "remove(I)", "remove(Ljava/lang/Object;)", "remove", "removeAll", "removeIf", "retainAll", "clear", "set", "sort", "replaceAll"].map(|n| (n, fixed)));
    maps(g);
    arrays(g);
    functional(g);
}
