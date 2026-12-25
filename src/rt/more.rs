//! Methods that apps seldom use, kept apart from the classes they belong to.
use super::*;

fn r(v: u64) -> Ref { v as Ref }
fn deep_hash(vm: &mut Vm, x: Ref) -> Result<i32, Stop> {
    let mut h = 1i32;
    match vm.d(x) { Data::Refs(p) => { for k in p.clone() { let n = deep_hash(vm, k)?; h = h.wrapping_mul(31).wrapping_add(n) } } _ => return if x == 0 { Ok(0) } else if vm.classes[vm.class_of(x) as usize].elem != 0 { Ok(vm.call_static("Ljava/util/Arrays;", &format!("hashCode({})I", vm.classes[vm.class_of(x) as usize].name), &[x as u64])? as i32) } else { vm.hash(x) } }
    Ok(h)
}
fn deep(vm: &mut Vm, x: Ref, y: Ref) -> Result<bool, Stop> {
    if x == y { return Ok(true) }
    if x == 0 || y == 0 { return Ok(false) }
    if let (Data::Refs(p), Data::Refs(q)) = (vm.d(x), vm.d(y)) { let (p, q) = (p.clone(), q.clone()); if p.len() != q.len() { return Ok(false) } for (a, b) in p.iter().zip(&q) { if !deep(vm, *a, *b)? { return Ok(false) } } return Ok(true) }
    Ok(match (vm.d(x), vm.d(y)) { (Data::Ints(p), Data::Ints(q)) => p == q, (Data::Bytes(p), Data::Bytes(q)) => p == q, (Data::Chars(p), Data::Chars(q)) => p == q, (Data::Longs(p), Data::Longs(q)) => p == q, (Data::Floats(p), Data::Floats(q)) => p == q, (Data::Doubles(p), Data::Doubles(q)) => p == q, _ => return vm.equals(x, y) })
}
/// The character at `k`, two units long when they belong together.
fn point(s: &[u16], k: usize) -> i32 { match (s.get(k), s.get(k + 1)) { (Some(a @ 0xd800..=0xdbff), Some(b @ 0xdc00..=0xdfff)) => 0x10000 + ((*a as i32 - 0xd800) << 10) + (*b as i32 - 0xdc00), (Some(a), _) => *a as i32, _ => -1 } }
fn before(s: &[u16], k: usize) -> i32 { if k >= 2 && matches!(s[k - 2], 0xd800..=0xdbff) && matches!(s[k - 1], 0xdc00..=0xdfff) { point(s, k - 2) } else { s.get(k.wrapping_sub(1)).map_or(-1, |c| *c as i32) } }
fn seq(vm: &mut Vm, x: u64) -> Result<Rc<[u16]>, Stop> { let s = r(vm.call(r(x), "toString()Ljava/lang/String;", &[])?); Ok(vm.text16(s)) }

pub fn register(g: &mut Registry) {
    g.add("java/lang/String", &[
        ("chars", |vm, a, _| { let v = vm.text16(r(a[0])).iter().map(|c| vm.int(*c as i32)).collect(); util::stream(vm, v, "I") }),
        ("codePoints", |vm, a, _| { let s = vm.text16(r(a[0])); let (mut v, mut k) = (vec![], 0); while k < s.len() { let c = point(&s, k); v.push(vm.int(c)); k += if c > 0xffff { 2 } else { 1 } } util::stream(vm, v, "I") }),
        ("codePointBefore", |vm, a, _| i(before(&vm.text16(r(a[0])), a[1] as usize))),
        ("offsetByCodePoints", |vm, a, _| { let s = vm.text16(r(a[0])); let (mut k, n) = (a[1] as usize, a[2] as i32); for _ in 0..n.unsigned_abs() { if n > 0 { k += if point(&s, k) > 0xffff { 2 } else { 1 } } else { k -= if before(&s, k) > 0xffff { 2 } else { 1 } } } i(k as i32) }),
    ]);
    g.add("java/lang/Character", &[
        ("codePointAt", |vm, a, _| { let s = seq(vm, a[0])?; i(point(&s, a[1] as usize)) }), ("codePointBefore", |vm, a, _| { let s = seq(vm, a[0])?; i(before(&s, a[1] as usize)) }),
        ("isISOControl", |_, a, _| z(matches!(a[0] as u32, 0..=31 | 127..=159))), ("isDefined", |_, _, _| z(true)), ("isTitleCase", |_, _, _| z(false)), ("toTitleCase", |_, a, _| i(char::from_u32(a[0] as u32).and_then(|c| c.to_uppercase().next()).map_or(a[0] as i32, |c| c as i32))),
        ("isJavaIdentifierStart", |_, a, _| z(char::from_u32(a[0] as u32).is_some_and(|c| c.is_alphabetic() || c == '_' || c == '$'))), ("isJavaIdentifierPart", |_, a, _| z(char::from_u32(a[0] as u32).is_some_and(|c| c.is_alphanumeric() || c == '_' || c == '$'))), ("isIdentifierIgnorable", |_, _, _| z(false)),
        ("getDirectionality", |_, _, _| i(0)),
        ("getType", |_, a, _| i(char::from_u32(a[0] as u32).map_or(0, |c| if c.is_uppercase() { 1 } else if c.is_lowercase() { 2 } else if c.is_alphabetic() { 5 } else if c.is_numeric() { 9 } else if c == ' ' { 12 } else if c.is_control() { 15 } else { 24 }))),
    ]);
    g.add("java/lang/Integer", &[("lowestOneBit", |_, a, _| i(a[0] as i32 & (a[0] as i32).wrapping_neg()))]);
    g.add("java/lang/Long", &[("lowestOneBit", |_, a, _| l(a[0] as i64 & (a[0] as i64).wrapping_neg())), ("highestOneBit", |_, a, _| Ok(if a[0] == 0 { 0 } else { 1 << (63 - a[0].leading_zeros()) }))]);
    g.add("java/lang/Math", &[
        ("copySign(DD)", |_, a, _| db(gd(a[0]).copysign(gd(a[1])))), ("copySign(FF)", |_, a, _| fl(gf(a[0]).copysign(gf(a[1])))), ("nextUp(D)", |_, a, _| db(gd(a[0]).next_up())), ("nextUp(F)", |_, a, _| fl(gf(a[0]).next_up())),
        ("ulp(D)", |_, a, _| { let x = gd(a[0]).abs(); db(x.next_up() - x) }), ("ulp(F)", |_, a, _| { let x = gf(a[0]).abs(); fl(x.next_up() - x) }), ("nextAfter(FD)", |_, a, _| { let (x, y) = (gf(a[0]), gd(a[1])); fl(if y > x as f64 { x.next_up() } else if y < x as f64 { x.next_down() } else { y as f32 }) }), ("nextAfter(DD)", |_, a, _| { let (x, y) = (gd(a[0]), gd(a[1])); db(if y > x { x.next_up() } else if y < x { x.next_down() } else { y }) }),
    ]);
    /// A system property as a number, such as "-5", "0x1F", "#ff" or "017"; what else is given is for when there is none.
    fn number_property(vm: &mut Vm, a: &[u64], m: &Method) -> R {
        let v = if a[0] == 0 { 0 } else { lang::property(vm, a[0])? };
        let s = vm.s(v as Ref);
        let (minus, t) = match s.strip_prefix(['-', '+']) { Some(t) => (s.starts_with('-'), t), None => (false, &*s) };
        let (radix, t) = if let Some(h) = t.strip_prefix("0x").or(t.strip_prefix("0X")).or(t.strip_prefix('#')) { (16, h) } else if t.len() > 1 && t.starts_with('0') { (8, &t[1..]) } else { (10, t) };
        let n = i128::from_str_radix(t, radix).ok().filter(|_| v != 0 && !t.starts_with(['-', '+'])).map(|n| if minus { -n } else { n });
        let n = n.and_then(|n| if &*m.info.ret == "Ljava/lang/Long;" { Some(("J", i64::try_from(n).ok()? as u64)) } else { Some(("I", i32::try_from(n).ok()? as u32 as u64)) });
        if let Some((ty, v)) = n { return o(vm.boxed(ty, v)) }
        Ok(match m.p(1) { "I" | "J" => vm.boxed(m.p(1), a[1]) as u64, "" => 0, _ => a[1] })
    }
    g.add("java/lang/Integer", &[("getInteger", number_property)]);
    g.add("java/lang/Long", &[("getLong", number_property)]);
    g.add("java/lang/Boolean", &[("getBoolean", |vm, a, _| { let v = if a[0] == 0 { 0 } else { lang::property(vm, a[0])? }; z(v != 0 && vm.s(v as Ref).eq_ignore_ascii_case("true")) })]);
    g.add("java/util/Arrays", &[("deepHashCode", |vm, a, _| i(deep_hash(vm, r(a[0]))?))]);
    g.add("java/util/Arrays", &[("deepEquals", |vm, a, _| { let b = deep(vm, r(a[0]), r(a[1]))?; z(b) })]);
    g.add("java/util/Collections", &[("fill", |vm, a, _| { let n = vm.items(r(a[0]))?.len(); for k in 0..n { vm.call(r(a[0]), "set(ILjava/lang/Object;)Ljava/lang/Object;", &[k as u64, a[1]])?; } NOTHING })]);
    g.add("java/util/concurrent/ThreadLocalRandom", &[("nextLong(J)", |vm, a, _| l((vm.random() >> 1) as i64 % (a[1] as i64).max(1))), ("nextLong(JJ)", |vm, a, _| l(a[1] as i64 + (vm.random() >> 1) as i64 % (a[2] as i64 - a[1] as i64).max(1))), ("nextDouble(D)", |vm, a, _| db((vm.random() >> 11) as f64 / (1u64 << 53) as f64 * gd(a[1]))), ("nextDouble(DD)", |vm, a, _| db(gd(a[1]) + (vm.random() >> 11) as f64 / (1u64 << 53) as f64 * (gd(a[2]) - gd(a[1]))))]);
    for n in ["java/lang/IllegalAccessError", "java/lang/InstantiationError", "java/lang/UnsupportedClassVersionError"] { g.def(n, "java/lang/LinkageError", "", "", &[]) }
    for n in ["java/io/InvalidObjectException", "java/io/NotSerializableException"] { g.def(n, "java/io/IOException", "", "", &[]) }
}
