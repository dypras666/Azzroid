//! Numbers: the boxed types, Math, Random and BigDecimal.
use super::*;
use std::cmp::Ordering;

#[derive(Clone, Copy, Debug)]
pub enum Num { I(i64), F(f64) }

pub fn compare(a: Num, b: Num) -> Ordering { match (a, b) { (Num::I(x), Num::I(y)) => x.cmp(&y), (x, y) => x.f().total_cmp(&y.f()) } }
impl Num {
    pub fn f(self) -> f64 { match self { Num::I(i) => i as f64, Num::F(f) => f } }
    pub fn i(self) -> i64 { match self { Num::I(i) => i, Num::F(f) => f as i64 } }
    pub fn i32(self) -> i32 { match self { Num::I(i) => i as i32, Num::F(f) => f as i32 } }
}
/// The value of a boxed number (or of a BigDecimal, BigInteger or atomic).
pub fn number(vm: &Vm, r: Ref) -> Num {
    let b = match vm.d(r) { Data::Boxed(b) => *b, Data::Any(a) => return a.downcast_ref::<Big>().map(|b| b.f()).or_else(|| a.downcast_ref::<big::Int>().map(|b| b.f())).map_or(Num::I(0), Num::F), _ => vm.get(r, "value") };
    match vm.native_base(vm.class_of(r)) { "java/lang/Double" => Num::F(gd(b)), "java/lang/Float" => Num::F(gf(b) as f64), "java/lang/Long" | "java/util/concurrent/atomic/AtomicLong" => Num::I(b as i64), _ => Num::I(b as i32 as i64) }
}
pub fn boxed_text(vm: &Vm, r: Ref) -> String {
    let Data::Boxed(b) = vm.d(r) else { return String::new() };
    match vm.native_base(vm.class_of(r)) {
        "java/lang/Boolean" => (*b != 0).to_string(), "java/lang/Character" => String::from_utf16_lossy(&[*b as u16]), "java/lang/Long" => (*b as i64).to_string(),
        "java/lang/Double" => double_text(gd(*b)), "java/lang/Float" => float_text(gf(*b)), _ => (*b as i32).to_string(),
    }
}
/// Java writes 1.0, 1.0E10 and 1.0E-5 where Rust writes 1, 10000000000 and 0.00001.
fn java_float(neg: bool, plain: String, sci: String, v: f64) -> String {
    let a = v.abs();
    let s = if v.is_nan() { return "NaN".into() } else if v.is_infinite() { return if neg { "-Infinity".into() } else { "Infinity".into() } }
        else if a == 0.0 || (1e-3..1e7).contains(&a) { if plain.contains('.') { plain } else { plain + ".0" } }
        else { let (m, e) = sci.split_once('e').unwrap_or((&sci, "0")); format!("{}{}E{e}", m, if m.contains('.') { "" } else { ".0" }) };
    if neg && !s.starts_with('-') { format!("-{s}") } else { s }
}
pub fn double_text(v: f64) -> String { java_float(v.is_sign_negative() && !v.is_nan(), format!("{v}"), two_digits(format!("{v:e}"), format!("{v:.1e}"), |s| s.parse() == Ok(v)), v) }
pub fn float_text(v: f32) -> String { java_float(v.is_sign_negative() && !v.is_nan(), format!("{v}"), two_digits(format!("{v:e}"), format!("{v:.1e}"), |s| s.parse() == Ok(v)), v as f64) }
/// Java never shows less than two digits, and then they are the nearest two: 4.9E-324, not 5.0E-324.
fn two_digits(shortest: String, two: String, same: impl Fn(&str) -> bool) -> String { if !shortest.contains('.') && same(&two) { two } else { shortest } }

impl Vm {
    /// Box a value of a primitive type given by its descriptor. Small integers and booleans are shared, as in Java.
    pub fn boxed(&mut self, ty: &str, v: u64) -> Ref {
        let c = match ty { "Z" => "java/lang/Boolean", "C" => "java/lang/Character", "J" => "java/lang/Long", "F" => "java/lang/Float", "D" => "java/lang/Double", "B" => "java/lang/Byte", "S" => "java/lang/Short", _ => "java/lang/Integer" };
        let small = match ty { "F" | "D" => false, "J" => (-128..128).contains(&(v as i64)), _ => (-128..128).contains(&(v as i32)) };
        if !small { return self.new(c, Data::Boxed(v)) }
        let k = format!("{ty}{}", v as i64);
        if let Some(r) = self.globals.get(&k) { return *r }
        let r = self.new(c, Data::Boxed(v));
        self.globals.insert(k, r);
        r
    }
    pub fn int(&mut self, v: i32) -> Ref { self.boxed("I", v as u32 as u64) }
}

fn parse_int(vm: &mut Vm, r: Ref, radix: i32, bits: u32) -> Result<i64, Stop> {
    let s = vm.s(r);
    let v = i64::from_str_radix(&s, radix.clamp(2, 36) as u32).ok().filter(|v| r != 0 && (bits == 64 || (*v >= -(1 << (bits - 1)) && *v < 1 << (bits - 1))));
    if let Some(v) = v { return Ok(v) }
    let m = if r == 0 { "Cannot parse null string".into() } else if bits < 32 && i64::from_str_radix(&s, radix.clamp(2, 36) as u32).is_ok_and(|v| v as i32 as i64 == v) { format!("Value out of range. Value:\"{s}\" Radix:{radix}") } else if radix == 10 { format!("For input string: \"{s}\"") } else { format!("For input string: \"{s}\" under radix {radix}") };
    Err(vm.throw("java/lang/NumberFormatException", &m))
}
fn parse_float(vm: &mut Vm, r: Ref) -> Result<f64, Stop> {
    if r == 0 { return Err(vm.npe("Cannot parse null string")) }
    let s = vm.s(r);
    let t = s.trim().trim_end_matches(['f', 'F', 'd', 'D']);
    let v = match t { "NaN" => Some(f64::NAN), "Infinity" | "+Infinity" => Some(f64::INFINITY), "-Infinity" => Some(f64::NEG_INFINITY), _ if t.contains(['n', 'N', 'i', 'I']) => None, _ => t.parse().ok() };
    match v { Some(v) => Ok(v), None => { let m = if t.is_empty() { "empty String".into() } else { format!("For input string: \"{s}\"") }; Err(vm.throw("java/lang/NumberFormatException", &m)) } }
}
pub fn radix(mut v: u64, base: u64) -> String {
    let mut s = vec![];
    loop { s.push(char::from_digit((v % base) as u32, base as u32).unwrap_or('?')); v /= base; if v == 0 { break } }
    s.iter().rev().collect()
}
fn signed_radix(v: i64, base: i32) -> String { let s = radix(v.unsigned_abs(), if (2..=36).contains(&base) { base as u64 } else { 10 }); if v < 0 { format!("-{s}") } else { s } }

/// The larger one as Java sees it: NaN wins, and 0.0 is more than -0.0.
fn top(a: f64, b: f64) -> f64 { if a.is_nan() || b.is_nan() { f64::NAN } else if a == b && a.is_sign_negative() { b } else if a >= b { a } else { b } }
fn bottom(a: f64, b: f64) -> f64 { -top(-a, -b) }
fn floor_mod(a: i64, b: i64) -> i64 { let r = a.wrapping_rem(b); if r != 0 && (r < 0) != (b < 0) { r + b } else { r } }

/// A decimal number as digits and the place of the point.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct Big { pub v: i128, pub scale: i32 }
fn ten(n: i32) -> Option<i128> { 10i128.checked_pow(u32::try_from(n).ok()?) }
impl Big {
    pub fn f(&self) -> f64 { self.text().parse().unwrap_or(0.0) }
    pub fn parse(s: &str) -> Option<Big> {
        let (m, e) = match s.split_once(['e', 'E']) { Some((m, e)) => (m, e.parse::<i32>().ok()?), None => (s, 0) };
        let (a, b) = m.split_once('.').unwrap_or((m, ""));
        if a.trim_start_matches(['+', '-']).is_empty() && b.is_empty() || b.contains(['+', '-']) { return None }
        Some(Big { v: format!("{}{b}", a.trim_start_matches('+')).parse().ok()?, scale: b.len() as i32 - e }).map(|b| if b.scale < 0 { b.rescale(0, 4).unwrap_or(b) } else { b })
    }
    pub fn text(&self) -> String {
        if self.scale <= 0 { return format!("{}{}", self.v, "0".repeat(if self.v == 0 { 0 } else { (-self.scale) as usize })) }
        let s = format!("{:0>w$}", self.v.unsigned_abs(), w = self.scale as usize + 1);
        let (a, b) = s.split_at(s.len() - self.scale as usize);
        format!("{}{a}.{b}", if self.v < 0 { "-" } else { "" })
    }
    /// Rounding modes are numbered as in Java: 0 up, 1 down, 2 ceiling, 3 floor, 4 half up, 5 half down, 6 half even.
    pub fn round_div(n: i128, d: i128, mode: i32) -> Option<i128> {
        let (q, r) = (n.checked_div(d)?, n.checked_rem(d)?);
        if r == 0 { return Some(q) }
        let pos = (n < 0) == (d < 0);
        let half = r.checked_abs()?.checked_mul(2)?.cmp(&d.checked_abs()?);
        let away = match mode { 0 => true, 1 => false, 2 => pos, 3 => !pos, 4 => half.is_ge(), 5 => half.is_gt(), _ => half.is_gt() || (half.is_eq() && q % 2 != 0) };
        Some(if !away { q } else if pos { q + 1 } else { q - 1 })
    }
    pub fn rescale(&self, s: i32, mode: i32) -> Option<Big> {
        Some(Big { v: if s >= self.scale { self.v.checked_mul(ten(s - self.scale)?)? } else { Self::round_div(self.v, ten(self.scale - s)?, mode)? }, scale: s })
    }
    fn same(a: Big, b: Big) -> Option<(i128, i128, i32)> { let s = a.scale.max(b.scale); Some((a.rescale(s, 1)?.v, b.rescale(s, 1)?.v, s)) }
    fn strip(mut self) -> Big { if self.v == 0 { return Big { v: 0, scale: 0 } } while self.v % 10 == 0 && self.scale > 0 { self.v /= 10; self.scale -= 1 } self }
    fn digits(&self) -> i32 { self.v.unsigned_abs().to_string().len() as i32 }
    fn precision(self, p: i32, mode: i32) -> Option<Big> { if p <= 0 || self.digits() <= p { Some(self) } else { self.rescale(self.scale - (self.digits() - p), mode) } }
}
fn big(vm: &Vm, r: Ref) -> Big { match vm.d(r) { Data::Any(a) => a.downcast_ref::<Big>().copied().unwrap_or(Big { v: 0, scale: 0 }), Data::Boxed(_) => match number(vm, r) { Num::I(i) => Big { v: i as i128, scale: 0 }, Num::F(f) => Big::parse(&format!("{f}")).unwrap_or(Big { v: 0, scale: 0 }) }, _ => Big { v: 0, scale: 0 } } }
fn put(vm: &mut Vm, like: Ref, b: Option<Big>) -> R {
    match b { Some(b) => { let c = vm.class_of(like); o(vm.new_of(c, Data::Any(Box::new(b)))) } None => Err(vm.throw("java/lang/ArithmeticException", "number is too large")) }
}
fn mode(vm: &Vm, a: u64, ty: &str) -> i32 { if ty == "I" { a as i32 } else { vm.get(a as Ref, "ordinal") as i32 } }

fn big_op(vm: &mut Vm, a: &[u64], f: fn(Big, Big) -> Option<Big>) -> R { if a[1] == 0 { return Err(vm.npe("null number")) } let (x, y) = (big(vm, a[0] as Ref), big(vm, a[1] as Ref)); put(vm, a[0] as Ref, f(x, y)) }

/// `v` moved left by `n` bits, or right if `n` is negative; nothing if it does not fit.
fn shift(v: i128, n: i32) -> Option<Big> { let v = if n <= 0 { v >> n.unsigned_abs().min(127) } else if v == 0 { 0 } else { let w = v.checked_shl(n as u32)?; if w >> n != v { return None } w }; Some(Big { v, scale: 0 }) }
fn big_div(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (x, y) = (big(vm, a[0] as Ref), big(vm, a[1] as Ref));
    if y.v == 0 { return Err(vm.throw("java/lang/ArithmeticException", "Division by zero")) }
    let div = |scale: i32, mode: i32| -> Option<Big> {
        let e = scale + y.scale - x.scale;
        let (n, d) = if e >= 0 { (x.v.checked_mul(ten(e)?)?, y.v) } else { (x.v, y.v.checked_mul(ten(-e)?)?) };
        Some(Big { v: Big::round_div(n, d, mode)?, scale })
    };
    let r = match (m.p(1), m.p(2)) {
        ("I", t) if !t.is_empty() => div(a[2] as i32, mode(vm, a[3], t)),
        ("Ljava/math/MathContext;", _) => {
            let (p, md) = (vm.get(a[2] as Ref, "precision") as i32, vm.get(a[2] as Ref, "mode") as i32);
            // As many places as fit in 128 bits are worked out first, then the result is cut to size.
            let places = (30 - x.digits() + x.scale - y.scale).clamp(0, 30);
            div(places, 1).and_then(|r| r.precision(p, md)).map(|r| r.strip())
        }
        ("", _) => {
            let mut hit = None;
            for s in (x.scale - y.scale).max(0)..34 { if let Some(r) = div(s, 1) { if y.v.checked_mul(r.v).is_some_and(|p| Big::same(Big { v: p, scale: s + y.scale }, x).is_some_and(|(p, q, _)| p == q)) { hit = Some(r); break } } }
            if hit.is_none() { return Err(vm.throw("java/lang/ArithmeticException", "Non-terminating decimal expansion; no exact representable decimal result.")) }
            hit
        }
        (t, _) => div(x.scale, mode(vm, a[2], t)),
    };
    put(vm, a[0] as Ref, r)
}

fn rand_bits(vm: &mut Vm, r: Ref, bits: u32) -> i32 {
    let s = (vm.get(r, "seed").wrapping_mul(0x5DEECE66D).wrapping_add(0xB)) & ((1 << 48) - 1);
    vm.set(r, "seed", s);
    (s as i64 >> (48 - bits)) as i32
}
fn rand_int(vm: &mut Vm, r: Ref, n: i32) -> Result<i32, Stop> {
    if n <= 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "bound must be positive")) }
    if n & (n - 1) == 0 { return Ok(((n as i64 * rand_bits(vm, r, 31) as i64) >> 31) as i32) }
    loop { let b = rand_bits(vm, r, 31); let v = b % n; if b.wrapping_sub(v).wrapping_add(n - 1) >= 0 { return Ok(v) } }
}
fn rand_double(vm: &mut Vm, r: Ref) -> f64 { (((rand_bits(vm, r, 26) as i64) << 27) + rand_bits(vm, r, 27) as i64) as f64 / (1u64 << 53) as f64 }

fn math1(v: u64, f: fn(f64) -> f64) -> R { db(f(gd(v))) }
fn exact(vm: &mut Vm, long: bool, v: Option<i64>) -> R {
    match v.filter(|v| long || i32::try_from(*v).is_ok()) { Some(v) if long => l(v), Some(v) => i(v as i32), None => Err(vm.throw("java/lang/ArithmeticException", if long { "long overflow" } else { "integer overflow" })) }
}
fn wide(m: &Method, a: &[u64], k: usize) -> i64 { if m.p(k) == "J" { a[k] as i64 } else { a[k] as i32 as i64 } }

pub fn register(r: &mut Registry) {
    let cmp: Native = |vm, a, _| { if a[1] == 0 { return Err(vm.npe("comparing null")) } i(compare(number(vm, a[0] as Ref), number(vm, a[1] as Ref)) as i32) };
    r.def("java/lang/Number", "java/lang/Object", "", "", &[
        ("intValue", |vm, a, _| i(number(vm, a[0] as Ref).i32())), ("longValue", |vm, a, _| l(number(vm, a[0] as Ref).i())), ("floatValue", |vm, a, _| fl(number(vm, a[0] as Ref).f() as f32)),
        ("doubleValue", |vm, a, _| db(number(vm, a[0] as Ref).f())), ("shortValue", |vm, a, _| i(number(vm, a[0] as Ref).i32() as i16 as i32)), ("byteValue", |vm, a, _| i(number(vm, a[0] as Ref).i32() as i8 as i32)),
    ]);
    let boxed: &[(&'static str, Native)] = &[
        ("toString()", |vm, a, _| { let s = boxed_text(vm, a[0] as Ref); o(vm.str(&s)) }), ("compareTo", cmp),
        ("equals", |vm, a, _| z(matches!((vm.d(a[0] as Ref), vm.d(a[1] as Ref)), (Data::Boxed(x), Data::Boxed(y)) if x == y) && vm.class_of(a[0] as Ref) == vm.class_of(a[1] as Ref))),
        ("hashCode()", |vm, a, _| i(vm.hash(a[0] as Ref)?)),
    ];
    r.add("java/lang/Number", boxed);
    r.def("java/lang/Integer", "java/lang/Number", "java/lang/Comparable", "", &[
        ("<init>", |vm, a, m| { let v = if m.p(0) == "I" { a[1] } else { parse_int(vm, a[1] as Ref, 10, 32)? as u32 as u64 }; *vm.dm(a[0] as Ref) = Data::Boxed(v); NOTHING }),
        ("valueOf(I)", |vm, a, _| o(vm.boxed("I", a[0]))), ("valueOf", |vm, a, m| { let b = if m.argc() > 1 { a[1] as i32 } else { 10 }; let v = parse_int(vm, a[0] as Ref, b, 32)?; o(vm.int(v as i32)) }),
        ("parseInt", |vm, a, m| { let b = if m.argc() > 1 { a[1] as i32 } else { 10 }; i(parse_int(vm, a[0] as Ref, b, 32)? as i32) }),
        ("toString(I)", |vm, a, _| { let s = (a[0] as i32).to_string(); o(vm.str(&s)) }), ("toString(II)", |vm, a, _| { let s = signed_radix(a[0] as i32 as i64, a[1] as i32); o(vm.str(&s)) }),
        ("toHexString", |vm, a, _| { let s = format!("{:x}", a[0] as u32); o(vm.str(&s)) }), ("toBinaryString", |vm, a, _| { let s = format!("{:b}", a[0] as u32); o(vm.str(&s)) }), ("toOctalString", |vm, a, _| { let s = format!("{:o}", a[0] as u32); o(vm.str(&s)) }),
        ("compare", |_, a, _| i((a[0] as i32).cmp(&(a[1] as i32)) as i32)), ("signum", |_, a, _| i((a[0] as i32).signum())), ("bitCount", |_, a, _| i((a[0] as u32).count_ones() as i32)), ("hashCode(I)", |_, a, _| i(a[0] as i32)),
        ("max", |_, a, _| i((a[0] as i32).max(a[1] as i32))), ("min", |_, a, _| i((a[0] as i32).min(a[1] as i32))), ("sum", |_, a, _| i((a[0] as i32).wrapping_add(a[1] as i32))), ("reverse", |_, a, _| i((a[0] as i32).reverse_bits())),
        ("numberOfLeadingZeros", |_, a, _| i((a[0] as u32).leading_zeros() as i32)), ("numberOfTrailingZeros", |_, a, _| i((a[0] as u32).trailing_zeros() as i32)), ("highestOneBit", |_, a, _| { let v = a[0] as u32; i(if v == 0 { 0 } else { (1u32 << (31 - v.leading_zeros())) as i32 }) }),
        ("rotateLeft", |_, a, _| i((a[0] as i32).rotate_left(a[1] as u32 & 31))), ("rotateRight", |_, a, _| i((a[0] as i32).rotate_right(a[1] as u32 & 31))), ("toUnsignedLong", |_, a, _| Ok(a[0] as u32 as u64)),
        ("divideUnsigned", |vm, a, _| if a[1] as u32 == 0 { Err(vm.throw("java/lang/ArithmeticException", "divide by zero")) } else { Ok((a[0] as u32 / a[1] as u32) as u64) }),
    ]);
    r.def("java/lang/Long", "java/lang/Number", "java/lang/Comparable", "", &[
        ("<init>", |vm, a, m| { let v = if m.p(0) == "J" { a[1] } else { parse_int(vm, a[1] as Ref, 10, 64)? as u64 }; *vm.dm(a[0] as Ref) = Data::Boxed(v); NOTHING }),
        ("valueOf(J)", |vm, a, _| o(vm.boxed("J", a[0]))), ("valueOf", |vm, a, _| { let v = parse_int(vm, a[0] as Ref, 10, 64)?; o(vm.boxed("J", v as u64)) }),
        ("parseLong", |vm, a, m| { let b = if m.argc() > 1 { a[1] as i32 } else { 10 }; l(parse_int(vm, a[0] as Ref, b, 64)?) }),
        ("toString(J)", |vm, a, _| { let s = (a[0] as i64).to_string(); o(vm.str(&s)) }), ("toString(JI)", |vm, a, _| { let s = signed_radix(a[0] as i64, a[1] as i32); o(vm.str(&s)) }),
        ("toHexString", |vm, a, _| { let s = format!("{:x}", a[0]); o(vm.str(&s)) }), ("toBinaryString", |vm, a, _| { let s = format!("{:b}", a[0]); o(vm.str(&s)) }),
        ("compare", |_, a, _| i((a[0] as i64).cmp(&(a[1] as i64)) as i32)), ("signum", |_, a, _| i((a[0] as i64).signum() as i32)), ("bitCount", |_, a, _| i(a[0].count_ones() as i32)), ("hashCode(J)", |_, a, _| i((a[0] ^ a[0] >> 32) as i32)),
        ("max", |_, a, _| l((a[0] as i64).max(a[1] as i64))), ("min", |_, a, _| l((a[0] as i64).min(a[1] as i64))), ("sum", |_, a, _| l((a[0] as i64).wrapping_add(a[1] as i64))),
        ("numberOfLeadingZeros", |_, a, _| i(a[0].leading_zeros() as i32)), ("numberOfTrailingZeros", |_, a, _| i(a[0].trailing_zeros() as i32)),
        ("rotateLeft", |_, a, _| Ok(a[0].rotate_left(a[1] as u32 & 63))), ("rotateRight", |_, a, _| Ok(a[0].rotate_right(a[1] as u32 & 63))),
    ]);
    r.def("java/lang/Short", "java/lang/Number", "java/lang/Comparable", "", &[("valueOf(S)", |vm, a, _| o(vm.boxed("S", a[0]))), ("parseShort", |vm, a, m| { let b = if m.argc() > 1 { a[1] as i32 } else { 10 }; i(parse_int(vm, a[0] as Ref, b, 16)? as i32) }), ("compare", |_, a, _| i(a[0] as i32 - a[1] as i32)), ("hashCode(S)", |_, a, _| i(a[0] as i32)), ("toString(S)", |vm, a, _| { let s = (a[0] as i32).to_string(); o(vm.str(&s)) })]);
    r.def("java/lang/Byte", "java/lang/Number", "java/lang/Comparable", "", &[("valueOf(B)", |vm, a, _| o(vm.boxed("B", a[0]))), ("parseByte", |vm, a, m| { let b = if m.argc() > 1 { a[1] as i32 } else { 10 }; i(parse_int(vm, a[0] as Ref, b, 8)? as i32) }), ("compare", |_, a, _| i(a[0] as i32 - a[1] as i32)), ("hashCode(B)", |_, a, _| i(a[0] as i32)), ("toString(B)", |vm, a, _| { let s = (a[0] as i32).to_string(); o(vm.str(&s)) })]);
    r.def("java/lang/Double", "java/lang/Number", "java/lang/Comparable", "", &[
        ("<init>", |vm, a, m| { let v = if m.p(0) == "D" { a[1] } else { parse_float(vm, a[1] as Ref)?.to_bits() }; *vm.dm(a[0] as Ref) = Data::Boxed(v); NOTHING }),
        ("valueOf(D)", |vm, a, _| o(vm.boxed("D", a[0]))), ("valueOf", |vm, a, _| { let v = parse_float(vm, a[0] as Ref)?; o(vm.boxed("D", v.to_bits())) }), ("parseDouble", |vm, a, _| db(parse_float(vm, a[0] as Ref)?)),
        ("toString(D)", |vm, a, _| { let s = double_text(gd(a[0])); o(vm.str(&s)) }), ("compare", |_, a, _| i(gd(a[0]).total_cmp(&gd(a[1])) as i32)), ("isNaN(D)", |_, a, _| z(gd(a[0]).is_nan())), ("isInfinite(D)", |_, a, _| z(gd(a[0]).is_infinite())),
        ("isFinite", |_, a, _| z(gd(a[0]).is_finite())), ("isNaN()", |vm, a, _| z(number(vm, a[0] as Ref).f().is_nan())), ("isInfinite()", |vm, a, _| z(number(vm, a[0] as Ref).f().is_infinite())), ("doubleToLongBits", |_, a, _| Ok(a[0])), ("doubleToRawLongBits", |_, a, _| Ok(a[0])), ("longBitsToDouble", |_, a, _| Ok(a[0])),
        ("hashCode(D)", |_, a, _| i((a[0] ^ a[0] >> 32) as i32)), ("max", |_, a, _| db(top(gd(a[0]), gd(a[1])))), ("min", |_, a, _| db(bottom(gd(a[0]), gd(a[1])))), ("sum", |_, a, _| db(gd(a[0]) + gd(a[1]))),
    ]);
    r.def("java/lang/Float", "java/lang/Number", "java/lang/Comparable", "", &[
        ("<init>", |vm, a, m| { let v = match m.p(0) { "F" => a[1], "D" => (gd(a[1]) as f32).to_bits() as u64, _ => (parse_float(vm, a[1] as Ref)? as f32).to_bits() as u64 }; *vm.dm(a[0] as Ref) = Data::Boxed(v); NOTHING }),
        ("valueOf(F)", |vm, a, _| o(vm.boxed("F", a[0]))), ("valueOf", |vm, a, _| { let v = parse_float(vm, a[0] as Ref)? as f32; o(vm.boxed("F", v.to_bits() as u64)) }), ("parseFloat", |vm, a, _| fl(parse_float(vm, a[0] as Ref)? as f32)),
        ("toString(F)", |vm, a, _| { let s = float_text(gf(a[0])); o(vm.str(&s)) }), ("compare", |_, a, _| i(gf(a[0]).total_cmp(&gf(a[1])) as i32)), ("isNaN(F)", |_, a, _| z(gf(a[0]).is_nan())), ("isInfinite(F)", |_, a, _| z(gf(a[0]).is_infinite())), ("isNaN()", |vm, a, _| z(number(vm, a[0] as Ref).f().is_nan())),
        ("isFinite", |_, a, _| z(gf(a[0]).is_finite())), ("floatToIntBits", |_, a, _| Ok(a[0])), ("floatToRawIntBits", |_, a, _| Ok(a[0])), ("intBitsToFloat", |_, a, _| Ok(a[0])), ("hashCode(F)", |_, a, _| Ok(a[0])),
        ("max", |_, a, _| fl(top(gf(a[0]) as f64, gf(a[1]) as f64) as f32)), ("min", |_, a, _| fl(bottom(gf(a[0]) as f64, gf(a[1]) as f64) as f32)), ("sum", |_, a, _| fl(gf(a[0]) + gf(a[1]))),
    ]);
    r.def("java/lang/Boolean", "java/lang/Object", "java/lang/Comparable java/io/Serializable", "", &[
        ("<init>", |vm, a, m| { let v = if m.p(0) == "Z" { a[1] } else { vm.s(a[1] as Ref).eq_ignore_ascii_case("true") as u64 }; *vm.dm(a[0] as Ref) = Data::Boxed(v); NOTHING }),
        ("valueOf(Z)", |vm, a, _| o(vm.boxed("Z", a[0]))), ("valueOf", |vm, a, _| { let v = vm.s(a[0] as Ref).eq_ignore_ascii_case("true"); o(vm.boxed("Z", v as u64)) }), ("parseBoolean", |vm, a, _| z(vm.s(a[0] as Ref).eq_ignore_ascii_case("true"))),
        ("booleanValue", |vm, a, _| z(number(vm, a[0] as Ref).i() != 0)), ("toString(Z)", |vm, a, _| o(vm.str(if a[0] != 0 { "true" } else { "false" }))), ("compare", |_, a, _| i(a[0] as i32 - a[1] as i32)), ("hashCode(Z)", |_, a, _| i(if a[0] != 0 { 1231 } else { 1237 })),
        ("logicalAnd", |_, a, _| z(a[0] & a[1] != 0)), ("logicalOr", |_, a, _| z(a[0] | a[1] != 0)), ("logicalXor", |_, a, _| z(a[0] ^ a[1] != 0)),
    ]);
    r.add("java/lang/Boolean", boxed);

    fn ch(v: u64) -> char { char::from_u32(v as u32).unwrap_or('\0') }
    fn up(c: char) -> u32 { let mut u = c.to_uppercase(); if u.len() == 1 { u.next().unwrap() as u32 } else { c as u32 } }
    fn low(c: char) -> u32 { let mut u = c.to_lowercase(); if u.len() == 1 { u.next().unwrap() as u32 } else { c as u32 } }
    r.def("java/lang/Character", "java/lang/Object", "java/lang/Comparable java/io/Serializable", "", &[
        ("valueOf", |vm, a, _| o(vm.boxed("C", a[0]))), ("charValue", |vm, a, _| i(number(vm, a[0] as Ref).i32())), ("isDigit", |_, a, _| z(ch(a[0]).is_numeric() && ch(a[0]).is_alphanumeric() && ch(a[0]).to_digit(10).is_some())), ("isLetter", |_, a, _| z(ch(a[0]).is_alphabetic())),
        ("isLetterOrDigit", |_, a, _| z(ch(a[0]).is_alphanumeric())), ("isWhitespace", |_, a, _| z(ch(a[0]).is_whitespace() && a[0] != 0xa0)), ("isSpaceChar", |_, a, _| z(a[0] == 32 || a[0] == 0xa0 || a[0] == 0x3000)), ("isUpperCase", |_, a, _| z(ch(a[0]).is_uppercase())), ("isLowerCase", |_, a, _| z(ch(a[0]).is_lowercase())),
        ("toUpperCase", |_, a, _| if (0xd800..0xe000).contains(&a[0]) { Ok(a[0]) } else { Ok(up(ch(a[0])) as u64) }), ("toLowerCase", |_, a, _| if (0xd800..0xe000).contains(&a[0]) { Ok(a[0]) } else { Ok(low(ch(a[0])) as u64) }),
        ("toString(C)", |vm, a, _| o(vm.str16(vec![a[0] as u16].into()))), ("compare", |_, a, _| i(a[0] as i32 - a[1] as i32)), ("hashCode(C)", |_, a, _| Ok(a[0])), ("getNumericValue", |_, a, _| i(ch(a[0]).to_digit(36).map_or(-1, |d| d as i32))),
        ("digit", |_, a, _| i(ch(a[0]).to_digit((a[1] as u32).clamp(2, 36)).map_or(-1, |d| d as i32))), ("forDigit", |_, a, _| Ok(char::from_digit(a[0] as u32, (a[1] as u32).clamp(2, 36)).unwrap_or('\0') as u64)),
        ("charCount", |_, a, _| i(if a[0] > 0xffff { 2 } else { 1 })), ("isSurrogate", |_, a, _| z((0xd800..0xe000).contains(&a[0]))), ("isHighSurrogate", |_, a, _| z((0xd800..0xdc00).contains(&a[0]))), ("isLowSurrogate", |_, a, _| z((0xdc00..0xe000).contains(&a[0]))),
        ("toCodePoint", |_, a, _| Ok(0x10000 + ((a[0] - 0xd800) << 10) + (a[1] - 0xdc00))), ("toChars", |vm, a, _| { let mut b = [0u16; 2]; let v = ch(a[0]).encode_utf16(&mut b).to_vec(); let c = vm.class("[C"); o(vm.new_of(c, Data::Chars(v))) }),
    ]);
    r.add("java/lang/Character", boxed);

    let math: Methods = &[
        ("abs(I)", |_, a, _| i((a[0] as i32).wrapping_abs())), ("abs(J)", |_, a, _| l((a[0] as i64).wrapping_abs())), ("abs(F)", |_, a, _| fl(gf(a[0]).abs())), ("abs(D)", |_, a, _| db(gd(a[0]).abs())),
        ("max(II)", |_, a, _| i((a[0] as i32).max(a[1] as i32))), ("max(JJ)", |_, a, _| l((a[0] as i64).max(a[1] as i64))), ("max(FF)", |_, a, _| fl(top(gf(a[0]) as f64, gf(a[1]) as f64) as f32)), ("max(DD)", |_, a, _| db(top(gd(a[0]), gd(a[1])))),
        ("min(II)", |_, a, _| i((a[0] as i32).min(a[1] as i32))), ("min(JJ)", |_, a, _| l((a[0] as i64).min(a[1] as i64))), ("min(FF)", |_, a, _| fl(bottom(gf(a[0]) as f64, gf(a[1]) as f64) as f32)), ("min(DD)", |_, a, _| db(bottom(gd(a[0]), gd(a[1])))),
        ("sqrt", |_, a, _| math1(a[0], f64::sqrt)), ("cbrt", |_, a, _| math1(a[0], f64::cbrt)), ("sin", |_, a, _| math1(a[0], f64::sin)), ("cos", |_, a, _| math1(a[0], f64::cos)), ("tan", |_, a, _| math1(a[0], f64::tan)), ("asin", |_, a, _| math1(a[0], f64::asin)), ("acos", |_, a, _| math1(a[0], f64::acos)),
        ("atan", |_, a, _| math1(a[0], f64::atan)), ("sinh", |_, a, _| math1(a[0], f64::sinh)), ("cosh", |_, a, _| math1(a[0], f64::cosh)), ("tanh", |_, a, _| math1(a[0], f64::tanh)), ("exp", |_, a, _| math1(a[0], f64::exp)), ("log", |_, a, _| math1(a[0], f64::ln)), ("log10", |_, a, _| math1(a[0], f64::log10)),
        ("log1p", |_, a, _| math1(a[0], f64::ln_1p)), ("expm1", |_, a, _| math1(a[0], f64::exp_m1)), ("floor", |_, a, _| math1(a[0], f64::floor)), ("ceil", |_, a, _| math1(a[0], f64::ceil)), ("rint", |_, a, _| math1(a[0], f64::round_ties_even)), ("toRadians", |_, a, _| math1(a[0], f64::to_radians)), ("toDegrees", |_, a, _| math1(a[0], f64::to_degrees)),
        ("atan2", |_, a, _| db(gd(a[0]).atan2(gd(a[1])))), ("pow", |_, a, _| db(gd(a[0]).powf(gd(a[1])))), ("hypot", |_, a, _| db(gd(a[0]).hypot(gd(a[1])))), ("fma(DDD)", |_, a, _| db(gd(a[0]).mul_add(gd(a[1]), gd(a[2])))), ("fma(FFF)", |_, a, _| fl(gf(a[0]).mul_add(gf(a[1]), gf(a[2])))), ("IEEEremainder", |_, a, _| { let (x, y) = (gd(a[0]), gd(a[1])); db(x - y * (x / y).round_ties_even()) }),
        ("round(F)", |_, a, _| i((gf(a[0]) as f64 + 0.5).floor() as i32)), ("round(D)", |_, a, _| l((gd(a[0]) + 0.5).floor() as i64)), ("signum(F)", |_, a, _| { let v = gf(a[0]); fl(if v == 0.0 || v.is_nan() { v } else { v.signum() }) }), ("signum(D)", |_, a, _| { let v = gd(a[0]); db(if v == 0.0 || v.is_nan() { v } else { v.signum() }) }),
        ("random", |vm, _, _| { let v = vm.random() >> 11; db(v as f64 / (1u64 << 53) as f64) }),
        ("floorMod", |vm, a, m| { let (x, y) = (wide(m, a, 0), wide(m, a, 1)); if y == 0 { return Err(vm.throw("java/lang/ArithmeticException", "/ by zero")) } let v = floor_mod(x, y); if &*m.info.ret == "I" { i(v as i32) } else { l(v) } }),
        ("floorDiv", |vm, a, m| { let (x, y) = (wide(m, a, 0), wide(m, a, 1)); if y == 0 { return Err(vm.throw("java/lang/ArithmeticException", "/ by zero")) } let v = x.wrapping_div(y) - (x.wrapping_rem(y) != 0 && (x < 0) != (y < 0)) as i64; if &*m.info.ret == "I" { i(v as i32) } else { l(v) } }),
        ("addExact", |vm, a, m| { let v = wide(m, a, 0).checked_add(wide(m, a, 1)); exact(vm, m.p(0) == "J", v) }), ("subtractExact", |vm, a, m| { let v = wide(m, a, 0).checked_sub(wide(m, a, 1)); exact(vm, m.p(0) == "J", v) }),
        ("multiplyExact", |vm, a, m| { let v = wide(m, a, 0).checked_mul(wide(m, a, 1)); exact(vm, m.p(0) == "J", v) }), ("toIntExact", |vm, a, _| exact(vm, false, Some(a[0] as i64))),
    ];
    r.def("java/lang/Math", "java/lang/Object", "", "", math);
    r.def("java/lang/StrictMath", "java/lang/Object", "", "", math);

    let rnd: Methods = &[
        ("<init>()", |vm, a, _| { let s = vm.random(); vm.set(a[0] as Ref, "seed", s & ((1 << 48) - 1)); NOTHING }), ("<init>(J)", |vm, a, _| { vm.set(a[0] as Ref, "seed", (a[1] ^ 0x5DEECE66D) & ((1 << 48) - 1)); NOTHING }),
        ("setSeed", |vm, a, _| { vm.set(a[0] as Ref, "seed", (a[1] ^ 0x5DEECE66D) & ((1 << 48) - 1)); NOTHING }), ("nextInt()", |vm, a, _| i(rand_bits(vm, a[0] as Ref, 32))), ("nextInt(I)", |vm, a, _| i(rand_int(vm, a[0] as Ref, a[1] as i32)?)),
        ("nextInt(II)", |vm, a, _| { let n = (a[2] as i32).wrapping_sub(a[1] as i32); i(a[1] as i32 + rand_int(vm, a[0] as Ref, n)?) }), ("nextLong()", |vm, a, _| { let h = rand_bits(vm, a[0] as Ref, 32) as i64; l((h << 32).wrapping_add(rand_bits(vm, a[0] as Ref, 32) as i64)) }),
        ("nextBoolean", |vm, a, _| z(rand_bits(vm, a[0] as Ref, 1) != 0)), ("nextFloat()", |vm, a, _| fl(rand_bits(vm, a[0] as Ref, 24) as f32 / (1 << 24) as f32)), ("nextDouble()", |vm, a, _| db(rand_double(vm, a[0] as Ref))),
        ("nextGaussian", |vm, a, _| loop { let (x, y) = (2.0 * rand_double(vm, a[0] as Ref) - 1.0, 2.0 * rand_double(vm, a[0] as Ref) - 1.0); let s = x * x + y * y; if s > 0.0 && s < 1.0 { return db(x * (-2.0 * s.ln() / s).sqrt()) } }),
        ("nextBytes", |vm, a, _| { let n = crate::interp::array_len(vm.d(a[1] as Ref)); let mut v = Vec::with_capacity(n + 3); while v.len() < n { v.extend((rand_bits(vm, a[0] as Ref, 32) as i32).to_le_bytes().map(|b| b as i8)) } v.truncate(n); *vm.dm(a[1] as Ref) = Data::Bytes(v); NOTHING }),
    ];
    r.def("java/util/Random", "java/lang/Object", "", "seed", rnd);
    r.def("java/util/concurrent/ThreadLocalRandom", "java/util/Random", "", "", &[("current", |vm, _, _| { if let Some(r) = vm.globals.get("tlr") { return o(*r) } let r = vm.new("java/util/concurrent/ThreadLocalRandom", Data::None); let s = vm.random(); vm.set(r, "seed", s & ((1 << 48) - 1)); vm.globals.insert("tlr".into(), r); o(r) })]);

    let bigs: Methods = &[
        ("<init>", |vm, a, m| {
            let b = match m.p(0) { "I" => Some(Big { v: a[1] as i32 as i128, scale: 0 }), "J" => Some(Big { v: a[1] as i64 as i128, scale: 0 }), "D" => Big::parse(&format!("{}", gd(a[1]))), "Ljava/math/BigInteger;" => big::int(vm, a[1])?.small().map(|v| Big { v, scale: if m.p(1) == "I" { a[2] as i32 } else { 0 } }), _ => Big::parse(&vm.s(a[1] as Ref)) };
            let Some(b) = b else { return Err(vm.throw("java/lang/NumberFormatException", "not a number")) };
            *vm.dm(a[0] as Ref) = Data::Any(Box::new(b)); NOTHING
        }),
        ("valueOf", |vm, a, m| { let b = if m.p(0) == "D" { Big::parse(&double_text(gd(a[0]))) } else { Some(Big { v: a[0] as i64 as i128, scale: if m.argc() > 1 { a[1] as i32 } else { 0 } }) }; let c = m.class; match b { Some(b) => o(vm.new_of(c, Data::Any(Box::new(b)))), None => Err(vm.throw("java/lang/NumberFormatException", "not a number")) } }),
        ("add", |vm, a, _| big_op(vm, a, |x, y| { let (p, q, s) = Big::same(x, y)?; Some(Big { v: p.checked_add(q)?, scale: s }) })), ("subtract", |vm, a, _| big_op(vm, a, |x, y| { let (p, q, s) = Big::same(x, y)?; Some(Big { v: p.checked_sub(q)?, scale: s }) })),
        ("multiply", |vm, a, _| big_op(vm, a, |x, y| match x.v.checked_mul(y.v) { Some(v) => Some(Big { v, scale: x.scale + y.scale }), None => { let (x, y) = (x.strip(), y.strip()); Some(Big { v: x.v.checked_mul(y.v)?, scale: x.scale + y.scale }) } })),
        ("divide", big_div), ("remainder", |vm, a, _| { if big(vm, a[1] as Ref).v == 0 { return Err(vm.throw("java/lang/ArithmeticException", "Division by zero")) } big_op(vm, a, |x, y| { let (p, q, s) = Big::same(x, y)?; Some(Big { v: p % q, scale: s }) }) }),
        ("mod", |vm, a, _| { if big(vm, a[1] as Ref).v <= 0 { return Err(vm.throw("java/lang/ArithmeticException", "modulus not positive")) } big_op(vm, a, |x, y| Some(Big { v: x.v.rem_euclid(y.v), scale: 0 })) }),
        ("max", |vm, a, _| big_op(vm, a, |x, y| { let (p, q, _) = Big::same(x, y)?; Some(if p >= q { x } else { y }) })), ("min", |vm, a, _| big_op(vm, a, |x, y| { let (p, q, _) = Big::same(x, y)?; Some(if p <= q { x } else { y }) })),
        ("and", |vm, a, _| big_op(vm, a, |x, y| Some(Big { v: x.v & y.v, scale: 0 }))), ("or", |vm, a, _| big_op(vm, a, |x, y| Some(Big { v: x.v | y.v, scale: 0 }))), ("xor", |vm, a, _| big_op(vm, a, |x, y| Some(Big { v: x.v ^ y.v, scale: 0 }))), ("not", |vm, a, _| { let x = big(vm, a[0] as Ref); put(vm, a[0] as Ref, Some(Big { v: !x.v, scale: 0 })) }),
        ("shiftLeft", |vm, a, _| { let v = shift(big(vm, a[0] as Ref).v, a[1] as i32); put(vm, a[0] as Ref, v) }), ("shiftRight", |vm, a, _| { let v = shift(big(vm, a[0] as Ref).v, (a[1] as i32).saturating_neg()); put(vm, a[0] as Ref, v) }), ("testBit", |vm, a, _| z(shift(big(vm, a[0] as Ref).v, (a[1] as i32).saturating_neg()).is_some_and(|b| b.v & 1 != 0))), ("bitLength", |vm, a, _| { let v = big(vm, a[0] as Ref).v; i(128 - if v < 0 { v.leading_ones() } else { v.leading_zeros() } as i32) }),
        ("negate", |vm, a, _| { let x = big(vm, a[0] as Ref); put(vm, a[0] as Ref, Some(Big { v: -x.v, ..x })) }), ("abs", |vm, a, _| { let x = big(vm, a[0] as Ref); put(vm, a[0] as Ref, Some(Big { v: x.v.abs(), ..x })) }),
        ("pow", |vm, a, _| { let x = big(vm, a[0] as Ref); let n = a[1] as u32; put(vm, a[0] as Ref, x.v.checked_pow(n).map(|v| Big { v, scale: x.scale * n as i32 })) }), ("signum", |vm, a, _| i(big(vm, a[0] as Ref).v.signum() as i32)), ("scale", |vm, a, _| i(big(vm, a[0] as Ref).scale)), ("precision", |vm, a, _| i(big(vm, a[0] as Ref).digits())),
        ("setScale", |vm, a, m| { let x = big(vm, a[0] as Ref); let md = if m.argc() > 1 { mode(vm, a[2], m.p(1)) } else { 4 }; put(vm, a[0] as Ref, x.rescale(a[1] as i32, md)) }), ("round", |vm, a, _| { let x = big(vm, a[0] as Ref); let (p, md) = (vm.get(a[1] as Ref, "precision") as i32, vm.get(a[1] as Ref, "mode") as i32); put(vm, a[0] as Ref, x.precision(p, md)) }),
        ("stripTrailingZeros", |vm, a, _| { let x = big(vm, a[0] as Ref); put(vm, a[0] as Ref, Some(x.strip())) }), ("toString()", |vm, a, _| { let s = big(vm, a[0] as Ref).text(); o(vm.str(&s)) }), ("toPlainString", |vm, a, _| { let s = big(vm, a[0] as Ref).text(); o(vm.str(&s)) }),
        ("compareTo", |vm, a, _| { let (x, y) = (big(vm, a[0] as Ref), big(vm, a[1] as Ref)); i(Big::same(x, y).map_or_else(|| x.f().total_cmp(&y.f()), |(p, q, _)| p.cmp(&q)) as i32) }), ("equals", |vm, a, _| z(vm.class_of(a[0] as Ref) == vm.class_of(a[1] as Ref) && big(vm, a[0] as Ref) == big(vm, a[1] as Ref))),
        ("hashCode()", |vm, a, _| { let b = big(vm, a[0] as Ref); i(b.v as i32 ^ b.scale) }), ("doubleValue", |vm, a, _| db(big(vm, a[0] as Ref).f())), ("floatValue", |vm, a, _| fl(big(vm, a[0] as Ref).f() as f32)), ("intValue", |vm, a, _| i(big(vm, a[0] as Ref).rescale(0, 1).map_or(0, |b| b.v as i32))), ("longValue", |vm, a, _| l(big(vm, a[0] as Ref).rescale(0, 1).map_or(0, |b| b.v as i64))),
        ("toBigInteger", |vm, a, _| { let b = big(vm, a[0] as Ref).rescale(0, 1).unwrap_or(Big { v: 0, scale: 0 }); big::new(vm, big::Int::from(b.v)) }), ("unscaledValue", |vm, a, _| { let b = big(vm, a[0] as Ref); big::new(vm, big::Int::from(b.v)) }),
    ];
    r.def("java/math/BigDecimal", "java/lang/Number", "java/lang/Comparable", "", bigs);
    r.def("java/math/MathContext", "java/lang/Object", "", "precision mode", &[("<init>", |vm, a, _| { vm.set(a[0] as Ref, "precision", a[1]); let md = if a.len() > 2 { vm.get(a[2] as Ref, "ordinal") } else { 4 }; vm.set(a[0] as Ref, "mode", md); NOTHING })]);
    r.def("java/math/RoundingMode", "java/lang/Enum", "", "", &[]);
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn java_numbers() {
        for (v, s) in [(1.0, "1.0"), (0.1, "0.1"), (1e10, "1.0E10"), (1.5e-5, "1.5E-5"), (-0.0, "-0.0"), (123456.789, "123456.789"), (1e7, "1.0E7"), (f64::NAN, "NaN")] { assert_eq!(double_text(v), s) }
        assert_eq!(float_text(0.1), "0.1");
    }
    #[test] fn decimals() {
        let b = |s: &str| Big::parse(s).unwrap();
        assert_eq!(b("-1.50").text(), "-1.50");
        assert_eq!(b("2.345").rescale(2, 4).unwrap().text(), "2.35");
        assert_eq!(b("2.345").rescale(2, 6).unwrap().text(), "2.34");
        assert_eq!(b("-0.05").text(), "-0.05");
        assert_eq!(b("1E3").text(), "1000");
        assert!(Big::parse("x").is_none() && Big::parse("").is_none());
    }
}
