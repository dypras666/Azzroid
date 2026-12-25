//! Strings, builders, formatting and regular expressions.
use super::*;
use crate::locale;
use std::rc::Rc;

fn t(vm: &Vm, r: u64) -> Rc<[u16]> { vm.text16(r as Ref) }
fn oob(vm: &mut Vm, i: i32, n: usize) -> Stop { let m = format!("length={n}; index={i}"); vm.throw("java/lang/StringIndexOutOfBoundsException", &m) }
fn find(h: &[u16], n: &[u16], from: i32) -> i32 {
    let from = from.max(0) as usize;
    if n.is_empty() { return from.min(h.len()) as i32 }
    if from >= h.len() { return -1 }
    h[from..].windows(n.len()).position(|w| w == n).map_or(-1, |p| (p + from) as i32)
}
fn rfind(h: &[u16], n: &[u16], from: i32) -> i32 { if from < 0 || n.len() > h.len() { return -1 } (0..=(h.len() - n.len()).min(from as usize)).rev().find(|p| h[*p..].starts_with(n)).map_or(-1, |p| p as i32) }
/// What a CharSequence says.
fn said(vm: &mut Vm, x: u64) -> Result<Vec<u16>, Stop> {
    if x == 0 { return Err(vm.npe("null text")) }
    let s = match vm.d(x as Ref) { Data::Str(_) => x as Ref, _ => vm.call(x as Ref, "toString()Ljava/lang/String;", &[])? as Ref };
    Ok(t(vm, s as u64).to_vec())
}
/// The needle of indexOf: a string, or one character given as a number.
fn needle(vm: &mut Vm, m: &Method, a: &[u64]) -> Result<Vec<u16>, Stop> { if m.p(0) == "I" { let mut b = [0; 2]; Ok(match char::from_u32(a[1] as u32) { Some(c) => c.encode_utf16(&mut b).to_vec(), None => vec![a[1] as u16] }) } else if a[1] == 0 { Err(vm.npe("indexOf(null)")) } else { Ok(t(vm, a[1]).to_vec()) } }
fn trim(s: &[u16], f: impl Fn(u16) -> bool) -> &[u16] { let a = s.iter().position(|c| !f(*c)).unwrap_or(s.len()); let b = s.iter().rposition(|c| !f(*c)).map_or(a, |p| p + 1); &s[a..b] }
fn blank(c: u16) -> bool { char::from_u32(c as u32).is_some_and(|c| c.is_whitespace()) }
fn sub(vm: &mut Vm, s: &[u16], a: i32, b: i32) -> R { if a < 0 || b < a || b as usize > s.len() { return Err(oob(vm, if a < 0 || a as usize > s.len() { a } else { b }, s.len())) } o(vm.str16(s[a as usize..b as usize].into())) }
fn mapped(vm: &mut Vm, r: u64, f: impl Fn(&str) -> String) -> R { let s = vm.s(r as Ref); let u = f(&s); if u == s { Ok(r) } else { o(vm.str(&u)) } }

/// Text for `append` and `valueOf`, by the type of the argument.
pub fn show(vm: &mut Vm, ty: &str, v: u64) -> Result<Vec<u16>, Stop> {
    Ok(match ty {
        "C" => return Ok(vec![v as u16]),
        "[C" => return match vm.d(v as Ref) { Data::Chars(c) => Ok(c.clone()), _ => Err(vm.npe("null char[]")) },
        "I" | "S" | "B" => (v as i32).to_string(), "J" => (v as i64).to_string(), "Z" => (v != 0).to_string(), "F" => num::float_text(gf(v)), "D" => num::double_text(gd(v)),
        _ => { if let Data::Str(s) = vm.d(v as Ref) { return Ok(s.to_vec()) } vm.to_s(v as Ref)? }
    }.encode_utf16().collect())
}

fn buf(vm: &mut Vm, r: u64) -> &mut Vec<u16> { let d = vm.dm(r as Ref); if !matches!(d, Data::Buf(_)) { *d = Data::Buf(vec![]) } match d { Data::Buf(b) => b, _ => unreachable!() } }

/// The language and the country of a Locale; without one, those of the device.
fn place(vm: &Vm, loc: Ref) -> (String, String) {
    if loc == 0 { return (vm.ui.lang.clone(), locale::region(&vm.ui.lang).into()) }
    let part = |n| { let s = vm.get(loc, n) as Ref; if s == 0 { String::new() } else { vm.s(s).to_string() } };
    (part("lang"), part("country"))
}
/// The marks before the decimals and between the thousands.
pub fn marks(vm: &Vm, loc: Ref) -> (char, char) { let (l, c) = place(vm, loc); locale::marks(&l, &c) }

pub fn group(digits: &str, sep: char) -> String { let n = digits.len(); digits.chars().enumerate().flat_map(|(i, c)| (i > 0 && (n - i) % 3 == 0).then_some(sep).into_iter().chain([c])).collect() }

/// The exceptions of java.util for wrong formats make their messages themselves from what was wrong.
fn wrong(vm: &mut Vm, class: &str, what: &str) -> Stop {
    let (c, s) = (vm.class(&format!("L{class};")), vm.str(what));
    match vm.construct(c, "<init>(Ljava/lang/String;)V", &[s as u64]) { Ok(e) => Stop::Throw(e), Err(e) => e }
}
fn misfit(vm: &mut Vm, conv: char, v: Ref) -> Stop {
    let (c, k) = (vm.class("Ljava/util/IllegalFormatConversionException;"), vm.class_of(v));
    let k = vm.class_object(k);
    match vm.construct(c, "<init>(CLjava/lang/Class;)V", &[conv as u64, k as u64]) { Ok(e) => Stop::Throw(e), Err(e) => e }
}
pub fn format(vm: &mut Vm, loc: Ref, f: &str, args: &[Ref]) -> Result<String, Stop> {
    let (dec, grp) = marks(vm, loc);
    let (mut out, c, mut i, mut next) = (String::new(), f.chars().collect::<Vec<_>>(), 0, 0);
    while i < c.len() {
        if c[i] != '%' { out.push(c[i]); i += 1; continue }
        i += 1;
        let start = i;
        let mut n = 0usize;
        while i < c.len() && c[i].is_ascii_digit() { n = (n * 10 + c[i] as usize - 48).min(9999); i += 1 }
        let mut which = None;
        if i < c.len() && c[i] == '$' && n > 0 { which = Some(n - 1); i += 1 } else { i = start }
        let mut flags = String::new();
        while i < c.len() && "-#+ 0,(<".contains(c[i]) { if c[i] == '<' { which = Some(usize::max(next, 1) - 1) } flags.push(c[i]); i += 1 }
        let num = |i: &mut usize| { let a = *i; let mut n = 0usize; while *i < c.len() && c[*i].is_ascii_digit() { n = (n * 10 + c[*i] as usize - 48).min(9999); *i += 1 } (*i > a).then_some(n) };
        let width = num(&mut i).unwrap_or(0);
        let prec = if i < c.len() && c[i] == '.' { i += 1; num(&mut i) } else { None };
        let Some(&conv) = c.get(i) else { return Err(wrong(vm, "java/util/UnknownFormatConversionException", "%")) };
        i += 1;
        if conv == 'n' { out.push('\n'); continue }
        if conv == '%' { out.push_str(&format!("{:>width$}", "%")); continue }
        let at = which.unwrap_or_else(|| { next += 1; next - 1 });
        let Some(&v) = args.get(at) else { let m = format!("%{conv}"); return Err(wrong(vm, "java/util/MissingFormatArgumentException", &m)) };
        let has = |x| flags.contains(x);
        let sign = |neg: bool, s: String| if neg { if has('(') { format!("({s})") } else { format!("-{s}") } } else if has('+') { format!("+{s}") } else if has(' ') { format!(" {s}") } else { s };
        let mut s = match conv.to_ascii_lowercase() {
            _ if v == 0 && conv != 'b' && conv != 'B' => "null".to_string(),
            's' => { let s = vm.to_s(v)?; match prec { Some(p) => s.chars().take(p).collect(), None => s } }
            'b' => if v == 0 { "false".into() } else if vm.is(v, "java/lang/Boolean") { num::boxed_text(vm, v) } else { "true".into() },
            'c' if !matches!(vm.d(v), Data::Boxed(_)) || !matches!(num::number(vm, v), num::Num::I(_)) => return Err(misfit(vm, conv, v)),
            'c' => char::from_u32(num::number(vm, v).i() as u32).unwrap_or('?').to_string(),
            'd' | 'x' | 'o' | 'f' | 'e' | 'g' if !vm.is(v, "java/lang/Number") => return Err(misfit(vm, conv, v)),
            'd' => { if matches!(num::number(vm, v), num::Num::F(_)) && vm.native_base(vm.class_of(v)) != "java/math/BigInteger" { return Err(misfit(vm, conv, v)) }
                     let n = if let Data::Any(_) = vm.d(v) { vm.to_s(v)? } else { num::number(vm, v).i().to_string() }; let neg = n.starts_with('-'); let n = n.trim_start_matches('-'); sign(neg, if has(',') { group(n, grp) } else { n.to_string() }) }
            'x' | 'o' if vm.is(v, "java/math/BigInteger") => { let n = big::int(vm, v as u64)?.text(if conv == 'o' { 8 } else { 16 }); let neg = n.starts_with('-'); sign(neg, format!("{}{}", if !has('#') { "" } else if conv == 'o' { "0" } else { "0x" }, n.trim_start_matches('-'))) }
            'x' | 'o' => { let n = num::number(vm, v).i(); let u = if vm.is(v, "java/lang/Long") { n as u64 } else if vm.is(v, "java/lang/Byte") { n as u8 as u64 } else { n as u32 as u64 }; let s = if conv == 'o' { format!("{u:o}") } else { format!("{u:x}") }; if has('#') { format!("0x{s}") } else { s } }
            'f' | 'e' | 'g' => {
                if matches!(num::number(vm, v), num::Num::I(_)) { return Err(misfit(vm, conv, v)) }
                let (x, p) = (num::number(vm, v).f(), prec.unwrap_or(6));
                if !x.is_finite() { if x.is_nan() { "NaN".into() } else { sign(x < 0.0, "Infinity".into()) } } else {
                    let mut s = if conv.eq_ignore_ascii_case(&'e') { let s = format!("{:.p$e}", x.abs()); let (m, e) = s.split_once('e').unwrap_or((&s, "0")); let e: i32 = e.parse().unwrap_or(0); format!("{m}e{}{:02}", if e < 0 { '-' } else { '+' }, e.abs()) } else { half_up(x.abs(), p) };
                    let (a, b) = match s.split_once('.') { Some((a, b)) => (a.to_string(), Some(b.to_string())), None => (s.clone(), None) };
                    let a = if has(',') { group(&a, grp) } else { a };
                    s = match b { Some(b) => format!("{a}{dec}{b}"), None => a };
                    sign(x.is_sign_negative(), s)
                }
            }
            't' => {
                let Some(&k) = c.get(i) else { return Err(wrong(vm, "java/util/UnknownFormatConversionException", "t")) };
                i += 1;
                let t = vm.call_static("Lazz/time/Stamp;", "of(CLjava/lang/Object;Ljava/util/Locale;)Ljava/lang/String;", &[k as u64, v as u64, loc as u64])?;
                vm.s(t as Ref)
            }
            _ => { let m = conv.to_string(); return Err(wrong(vm, "java/util/UnknownFormatConversionException", &m)) }
        };
        if conv.is_ascii_uppercase() { s = s.to_uppercase() }
        let n = s.chars().count();
        if n < width {
            let pad = width - n;
            s = if has('-') { s + &" ".repeat(pad) } else if has('0') { let k = s.find(|c: char| c.is_ascii_alphanumeric()).unwrap_or(0); format!("{}{}{}", &s[..k], "0".repeat(pad), &s[k..]) } else { " ".repeat(pad) + &s };
        }
        out.push_str(&s);
    }
    Ok(out)
}
/// Java rounds the shortest decimal half up; Rust rounds the exact binary value half to even.
pub fn half_up(x: f64, p: usize) -> String { num::Big::parse(&format!("{x}")).and_then(|b| b.rescale(p as i32, 4)).map_or_else(|| format!("{x:.p$}"), |b| b.text()) }

/// v[from .. from + n), checked like Android does it for constructors of String.
fn some<'a, T>(v: &'a [T], from: i32, n: i32) -> Result<&'a [T], String> { if from < 0 || n < 0 || from as usize + n as usize > v.len() { Err(format!("length={}; regionStart={from}; regionLength={n}", v.len())) } else { Ok(&v[from as usize..][..n as usize]) } }
/// The characters of a part of a char[].
fn part(vm: &mut Vm, x: u64, from: u64, n: u64) -> Result<Vec<u16>, Stop> {
    let v = match vm.d(x as Ref) { Data::Chars(c) => some(c, from as i32, n as i32).map(<[u16]>::to_vec), _ => return Err(vm.npe("char[]")) };
    v.map_err(|m| vm.throw("java/lang/StringIndexOutOfBoundsException", &m))
}
/// What a constructor of String makes: from characters, code points, bytes in some charset, or other text.
fn made(vm: &mut Vm, a: &[u64], m: &Method) -> Result<Rc<[u16]>, Stop> {
    let n = m.argc();
    if n == 0 { return Ok(Rc::new([])) }
    if a[1] == 0 { return Err(vm.npe("null")) }
    let whole = crate::interp::array_len(vm.d(a[1] as Ref)) as u64;
    if m.p(0) == "[C" { return Ok(if n == 1 { part(vm, a[1], 0, whole) } else { part(vm, a[1], a[2], a[3]) }?.into()) }
    if !matches!(m.p(0), "[B" | "[I") { return Ok(t(vm, a[1])) }
    // Bytes can have the upper byte of all characters in front of their range, or a charset after it.
    let high = n == 2 && m.p(1) == "I" || n == 4 && m.p(3) == "I";
    let (from, len) = if n < 3 { (0, whole) } else if high { (a[3], a[4]) } else { (a[2], a[3]) };
    let v = match vm.d(a[1] as Ref) {
        Data::Ints(v) => some(v, from as i32, len as i32).map(|v| {
            let mut s = Vec::with_capacity(v.len());
            for c in v { match *c as u32 { c @ 0..=0xffff => s.push(c as u16), c @ 0x10000..=0x10ffff => s.extend([(0xd7c0 + (c >> 10)) as u16, (0xdc00 | c & 0x3ff) as u16]), _ => return Err(*c) } }
            Ok(s)
        }),
        Data::Bytes(v) if high => some(v, from as i32, len as i32).map(|v| Ok(v.iter().map(|b| (a[2] as u16) << 8 | *b as u8 as u16).collect())),
        Data::Bytes(v) => match some(v, from as i32, len as i32).map(|v| v.iter().map(|b| *b as u8).collect::<Vec<_>>()) {
            Ok(b) => return Ok(match (n, m.p(n - 1)) { (1, _) | (3, "I") => charset::text(charset::UTF8, &b), (_, kind) => { let named = kind == "Ljava/lang/String;"; charset::to_text(vm, &b, a[n], named)? } }.into()),
            Err(m) => Err(m),
        },
        _ => return Err(vm.npe("array")),
    };
    match v {
        Ok(Ok(s)) => Ok(s.into()),
        Ok(Err(c)) => Err(vm.throw("java/lang/IllegalArgumentException", &format!("Not a valid Unicode code point: 0x{c:X}"))),
        Err(m) => Err(vm.throw("java/lang/StringIndexOutOfBoundsException", &m)),
    }
}
/// getChars, and the old getBytes that drops the upper bytes: this[a1 .. a2) goes to the array a3 at a4.
fn copy_out(vm: &mut Vm, a: &[u64]) -> R {
    let s = t(vm, a[0]);
    let (from, to, at) = (a[1] as i32, a[2] as i32, a[4] as i32);
    if from < 0 || from > to || to as usize > s.len() { return Err(vm.throw("java/lang/StringIndexOutOfBoundsException", &format!("begin {from}, end {to}, length {}", s.len()))) }
    let v = &s[from as usize..to as usize];
    if a[3] == 0 { return Err(vm.npe("dst")) }
    let room = crate::interp::array_len(vm.d(a[3] as Ref));
    if at < 0 || at as usize + v.len() > room { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("offset {at}, count {}, length {room}", v.len()))) }
    match vm.dm(a[3] as Ref) {
        Data::Chars(c) => c[at as usize..][..v.len()].copy_from_slice(v),
        Data::Bytes(b) => for (b, c) in b[at as usize..].iter_mut().zip(v) { *b = *c as i8 },
        _ => {}
    }
    NOTHING
}

pub fn register(r: &mut Registry) {
    r.iface("java/lang/CharSequence", "", &[("isEmpty", |vm, a, _| z(vm.call(a[0] as Ref, "length()I", &[])? == 0))]);
    r.def("java/lang/String", "java/lang/Object", "java/lang/CharSequence java/lang/Comparable java/io/Serializable", "", &[
        ("<init>", |vm, a, m| { let s = made(vm, a, m)?; *vm.dm(a[0] as Ref) = Data::Str(s); NOTHING }),
        ("length", |vm, a, _| i(match vm.d(a[0] as Ref) { Data::Str(s) => s.len(), _ => 0 } as i32)), ("isEmpty", |vm, a, _| z(t(vm, a[0]).is_empty())), ("isBlank", |vm, a, _| z(t(vm, a[0]).iter().all(|c| blank(*c)))),
        ("charAt", |vm, a, _| { let c = match vm.d(a[0] as Ref) { Data::Str(s) => s.get(a[1] as i32 as usize).copied(), _ => None }; match c { Some(c) => Ok(c as u64), None => { let n = t(vm, a[0]).len(); Err(oob(vm, a[1] as i32, n)) } } }),
        ("codePointAt", |vm, a, _| { let s = t(vm, a[0]); let k = a[1] as i32 as usize; if k >= s.len() { return Err(oob(vm, a[1] as i32, s.len())) } Ok(char::decode_utf16(s[k..].iter().copied()).next().map_or(0, |c| c.map_or(s[k] as u64, |c| c as u64))) }), ("codePointCount", |vm, a, _| { let s = t(vm, a[0]); i(char::decode_utf16(s[a[1] as usize..(a[2] as usize).min(s.len())].iter().copied()).count() as i32) }),
        ("substring", |vm, a, _| { let s = t(vm, a[0]); let e = if a.len() > 2 { a[2] as i32 } else { s.len() as i32 }; sub(vm, &s, a[1] as i32, e) }), ("subSequence", |vm, a, _| { let s = t(vm, a[0]); sub(vm, &s, a[1] as i32, a[2] as i32) }),
        ("indexOf", |vm, a, m| { let n = needle(vm, m, a)?; i(find(&t(vm, a[0]), &n, if a.len() > 2 { a[2] as i32 } else { 0 })) }), ("lastIndexOf", |vm, a, m| { let n = needle(vm, m, a)?; i(rfind(&t(vm, a[0]), &n, if a.len() > 2 { a[2] as i32 } else { i32::MAX })) }),
        ("contains", |vm, a, _| { let n = said(vm, a[1])?; z(find(&t(vm, a[0]), &n, 0) >= 0) }), ("startsWith", |vm, a, _| { let s = t(vm, a[0]); let k = if a.len() > 2 { a[2] as i32 } else { 0 }; z(k >= 0 && s.get(k as usize..).is_some_and(|x| x.starts_with(&t(vm, a[1])))) }), ("endsWith", |vm, a, _| z(t(vm, a[0]).ends_with(&t(vm, a[1])))),
        ("equals", |vm, a, _| z(a[0] == a[1] || matches!((vm.d(a[0] as Ref), vm.d(a[1] as Ref)), (Data::Str(x), Data::Str(y)) if x == y))), ("contentEquals", |vm, a, _| z(t(vm, a[0]) == t(vm, a[1]))), ("equalsIgnoreCase", |vm, a, _| z(a[1] != 0 && vm.s(a[0] as Ref).to_lowercase() == vm.s(a[1] as Ref).to_lowercase())),
        ("compareTo", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("compareTo(null)")) } let (x, y) = (t(vm, a[0]), t(vm, a[1])); i(x.iter().zip(y.iter()).find(|(p, q)| p != q).map_or(x.len() as i32 - y.len() as i32, |(p, q)| *p as i32 - *q as i32)) }), ("compareToIgnoreCase", |vm, a, _| i(vm.s(a[0] as Ref).to_lowercase().cmp(&vm.s(a[1] as Ref).to_lowercase()) as i32)),
        ("hashCode", |vm, a, _| i(vm.hash(a[0] as Ref)?)), ("toString", |_, a, _| Ok(a[0])), ("intern", |vm, a, _| { let s = t(vm, a[0]); o(vm.intern(s)) }), ("trim", |vm, a, _| { let s = t(vm, a[0]); o(vm.str16(trim(&s, |c| c <= 32).into())) }), ("strip", |vm, a, _| { let s = t(vm, a[0]); o(vm.str16(trim(&s, blank).into())) }),
        ("toLowerCase", |vm, a, _| mapped(vm, a[0], |s| s.to_lowercase())), ("toUpperCase", |vm, a, _| mapped(vm, a[0], |s| s.to_uppercase())), ("concat", |vm, a, _| { let s = [&*t(vm, a[0]), &*t(vm, a[1])].concat(); o(vm.str16(s.into())) }), ("repeat", |vm, a, _| { let n = a[1] as i32; if !(0..=1 << 24).contains(&n) { return Err(vm.throw("java/lang/IllegalArgumentException", "count is out of range")) } let s = t(vm, a[0]).repeat(n as usize); o(vm.str16(s.into())) }),
        ("replace(CC)", |vm, a, _| { let s = t(vm, a[0]).iter().map(|c| if *c == a[1] as u16 { a[2] as u16 } else { *c }).collect(); o(vm.str16(s)) }), ("replace", |vm, a, _| {
            let (s, x, y) = (t(vm, a[0]), said(vm, a[1])?, said(vm, a[2])?);
            let mut i = find(&s, &x, 0);
            if i < 0 { return Ok(a[0]) }
            let (mut v, mut from) = (Vec::with_capacity(s.len()), 0);
            // Nothing is found between all characters, and at both ends.
            while i >= 0 {
                let at = i as usize;
                v.extend(&s[from..at]); v.extend(&y);
                from = at + x.len();
                if x.is_empty() { if at == s.len() { break } v.push(s[at]); from += 1 }
                i = find(&s, &x, from as i32);
            }
            v.extend(&s[from.min(s.len())..]);
            o(vm.str16(v.into()))
        }),
        ("matches", |vm, a, _| super::patterns::matches(vm, a[1], a[0])), ("split", |vm, a, _| super::patterns::split(vm, a[1], a[0], if a.len() > 2 { a[2] as i32 } else { 0 })),
        ("toCharArray", |vm, a, _| { let v = t(vm, a[0]).to_vec(); let c = vm.class("[C"); o(vm.new_of(c, Data::Chars(v))) }), ("getBytes", |vm, a, m| {
            if m.argc() == 4 { return copy_out(vm, a) }
            let b = if m.argc() == 0 { charset::bytes(charset::UTF8, &t(vm, a[0])) } else { charset::to_bytes(vm, a[0] as Ref, a[1], m.p(0) == "Ljava/lang/String;")? };
            o(vm.new_bytes(&b))
        }),
        ("getChars", |vm, a, _| copy_out(vm, a)),
        ("regionMatches", |vm, a, m| { let k = if m.p(0) == "Z" { 1 } else { 0 }; let ic = k == 1 && a[1] != 0; let (s, u) = (t(vm, a[0]), t(vm, a[2 + k])); let (x, y, n) = (a[1 + k] as i32, a[3 + k] as i32, a[4 + k] as i32); if x < 0 || y < 0 { return z(false) } z(match (s.get(x as usize..(x + n) as usize), u.get(y as usize..(y + n) as usize)) { (Some(p), Some(q)) => p == q || (ic && String::from_utf16_lossy(p).to_lowercase() == String::from_utf16_lossy(q).to_lowercase()), _ => false }) }),
        ("valueOf", |vm, a, m| { if m.p(0) == "Ljava/lang/Object;" && matches!(vm.d(a[0] as Ref), Data::Str(_)) { return Ok(a[0]) } let s = show(vm, m.p(0), a[0])?; o(vm.str16(s.into())) }), ("copyValueOf", |vm, a, _| { let s = show(vm, "[C", a[0])?; o(vm.str16(s.into())) }),
        ("format", |vm, a, m| { let k = if m.p(0) == "Ljava/util/Locale;" { 1 } else { 0 }; let v = vm.items(a[k + 1] as Ref)?; let f = vm.s(a[k] as Ref); let s = format(vm, if k == 1 { a[0] as Ref } else { 0 }, &f, &v)?; o(vm.str(&s)) }),
        ("join", |vm, a, _| { let v = vm.items(a[1] as Ref)?; let mut p = vec![]; for x in v { p.push(vm.to_s(x)?) } let s = p.join(&vm.s(a[0] as Ref)); o(vm.str(&s)) }),
    ]);

    let sb: Methods = &[
        ("<init>", |vm, a, m| { let v = match m.p(0) { "" | "I" => vec![], p => show(vm, p, a[1])? }; *vm.dm(a[0] as Ref) = Data::Buf(v); NOTHING }),
        ("append(C)", |vm, a, _| { buf(vm, a[0]).push(a[1] as u16); Ok(a[0]) }), ("append([CII)", |vm, a, _| { let v = part(vm, a[1], a[2], a[3])?; buf(vm, a[0]).extend(v); Ok(a[0]) }), ("append", |vm, a, m| { let mut v = show(vm, m.p(0), a[1])?; if m.argc() == 3 { let (x, y) = (a[2] as usize, a[3] as usize); if x > y || y > v.len() { return Err(oob(vm, y as i32, v.len())) } v = v[x..y].to_vec() } buf(vm, a[0]).extend(v); Ok(a[0]) }), ("appendCodePoint", |vm, a, _| { let mut b = [0; 2]; let c = char::from_u32(a[1] as u32).unwrap_or('?').encode_utf16(&mut b).to_vec(); buf(vm, a[0]).extend(c); Ok(a[0]) }),
        ("toString", |vm, a, _| { let s = t(vm, a[0]); o(vm.str16(s)) }), ("length", |vm, a, _| i(buf(vm, a[0]).len() as i32)), ("capacity", |vm, a, _| i(buf(vm, a[0]).capacity() as i32)), ("ensureCapacity", |_, _, _| NOTHING), ("trimToSize", |_, _, _| NOTHING),
        ("charAt", |vm, a, _| { let b = buf(vm, a[0]); let (n, c) = (b.len(), b.get(a[1] as i32 as usize).copied()); match c { Some(c) => Ok(c as u64), None => Err(oob(vm, a[1] as i32, n)) } }), ("setCharAt", |vm, a, _| { let b = buf(vm, a[0]); let n = b.len(); match b.get_mut(a[1] as i32 as usize) { Some(c) => { *c = a[2] as u16; NOTHING } None => Err(oob(vm, a[1] as i32, n)) } }),
        ("setLength", |vm, a, _| { buf(vm, a[0]).resize((a[1] as i32).max(0) as usize, 0); NOTHING }), ("reverse", |vm, a, _| { let s: String = vm.s(a[0] as Ref).chars().rev().collect(); *buf(vm, a[0]) = s.encode_utf16().collect(); Ok(a[0]) }),
        ("deleteCharAt", |vm, a, _| { let b = buf(vm, a[0]); let (n, k) = (b.len(), a[1] as i32 as usize); if k >= n { return Err(oob(vm, a[1] as i32, n)) } b.remove(k); Ok(a[0]) }), ("delete", |vm, a, _| { let b = buf(vm, a[0]); let (x, n) = (a[1] as i32, b.len()); let y = (a[2] as i32).min(n as i32); if x < 0 || x > y { return Err(oob(vm, x, n)) } b.drain(x as usize..y as usize); Ok(a[0]) }),
        ("insert", |vm, a, m| { let v = show(vm, m.p(1), a[2])?; let b = buf(vm, a[0]); let (k, n) = (a[1] as i32 as usize, b.len()); if k > n { return Err(oob(vm, a[1] as i32, n)) } b.splice(k..k, v); Ok(a[0]) }),
        ("replace", |vm, a, _| { let v = t(vm, a[3]); let b = buf(vm, a[0]); let (x, n) = (a[1] as i32, b.len()); let y = (a[2] as i32).min(n as i32); if x < 0 || x > y { return Err(oob(vm, x, n)) } b.splice(x as usize..y as usize, v.iter().copied()); Ok(a[0]) }),
        ("indexOf", |vm, a, m| { let n = needle(vm, m, a)?; i(find(&t(vm, a[0]), &n, if a.len() > 2 { a[2] as i32 } else { 0 })) }), ("lastIndexOf", |vm, a, m| { let n = needle(vm, m, a)?; i(rfind(&t(vm, a[0]), &n, i32::MAX)) }), ("substring", |vm, a, _| { let s = t(vm, a[0]); let e = if a.len() > 2 { a[2] as i32 } else { s.len() as i32 }; sub(vm, &s, a[1] as i32, e) }), ("subSequence", |vm, a, _| { let s = t(vm, a[0]); sub(vm, &s, a[1] as i32, a[2] as i32) }),
    ];
    r.def("java/lang/StringBuilder", "java/lang/Object", "java/lang/CharSequence java/lang/Appendable", "", sb);
    r.def("java/lang/StringBuffer", "java/lang/Object", "java/lang/CharSequence java/lang/Appendable", "", sb);

    // DecimalFormat keeps its pattern; everything about it is worked out when it is used.
    r.def("java/text/Format", "java/lang/Object", "", "", &[("format(Ljava/lang/Object;)", |vm, a, _| {
        if vm.is(a[0] as Ref, "java/text/NumberFormat") { if a[1] == 0 || !vm.is(a[1] as Ref, "java/lang/Number") { return Err(vm.throw("java/lang/IllegalArgumentException", "Cannot format given Object as a Number")) } let v = num::number(vm, a[1] as Ref).f(); let s = decimal(vm, a[0] as Ref, v); return o(vm.str(&s)) }
        let (b, p) = (vm.new("java/lang/StringBuffer", Data::None), vm.new("java/text/FieldPosition", Data::None));
        vm.pins.push(b);
        let b = vm.call(a[0] as Ref, "format(Ljava/lang/Object;Ljava/lang/StringBuffer;Ljava/text/FieldPosition;)Ljava/lang/StringBuffer;", &[a[1], b as u64, p as u64]);
        vm.pins.pop();
        let s = vm.to_s(b? as Ref)?;
        o(vm.str(&s))
    })]);
    r.def("java/text/NumberFormat", "java/text/Format", "", "pattern locale min max group symbols", &[
        ("getInstance", |vm, a, _| decimal_format(vm, "#,##0.###", a.first().copied())), ("getNumberInstance", |vm, a, _| decimal_format(vm, "#,##0.###", a.first().copied())), ("getIntegerInstance", |vm, a, _| decimal_format(vm, "#,##0", a.first().copied())), ("getPercentInstance", |vm, a, _| { let (l, c) = place(vm, a.first().copied().unwrap_or(0) as Ref); decimal_format(vm, locale::percent_pattern(&l, &c), a.first().copied()) }),
        ("getCurrencyInstance", |vm, a, _| { let (l, c) = place(vm, a.first().copied().unwrap_or(0) as Ref); decimal_format(vm, locale::money_pattern(&l, &c), a.first().copied()) }),
        ("format(D)", |vm, a, _| { let s = decimal(vm, a[0] as Ref, gd(a[1])); o(vm.str(&s)) }), ("format(J)", |vm, a, _| { let s = decimal(vm, a[0] as Ref, a[1] as i64 as f64); o(vm.str(&s)) }),
        ("setMaximumFractionDigits", |vm, a, _| { vm.set(a[0] as Ref, "max", a[1] + 1); let m = vm.get(a[0] as Ref, "min"); if m > a[1] + 1 { vm.set(a[0] as Ref, "min", a[1] + 1) } NOTHING }), ("setMinimumFractionDigits", |vm, a, _| { vm.set(a[0] as Ref, "min", a[1] + 1); NOTHING }), ("setGroupingUsed", |vm, a, _| { vm.set(a[0] as Ref, "group", 2 - (a[1] & 1)); NOTHING }), ("setRoundingMode", |_, _, _| NOTHING), ("setCurrency", |_, _, _| NOTHING),
        ("parse", |vm, a, _| { let s = vm.s(a[1] as Ref); let (dec, _) = marks(vm, vm.get(a[0] as Ref, "locale") as Ref); let n: String = s.chars().filter_map(|c| match c { '0'..='9' | '-' => Some(c), c if c == dec => Some('.'), _ => None }).collect(); match n.parse::<f64>() { Ok(v) if v.fract() == 0.0 => o(vm.boxed("J", v as i64 as u64)), Ok(v) => o(vm.boxed("D", v.to_bits())), Err(_) => { let m = format!("Unparseable number: \"{s}\""); Err(vm.throw("java/text/ParseException", &m)) } } }),
    ]);
    r.def("java/text/DecimalFormat", "java/text/NumberFormat", "", "", &[("<init>", |vm, a, m| { let p = if m.argc() > 0 { a[1] } else { vm.str("#,##0.###") as u64 }; vm.set(a[0] as Ref, "pattern", p); if m.argc() > 1 { vm.set(a[0] as Ref, "symbols", a[2]); let l = vm.get(a[2] as Ref, "locale"); vm.set(a[0] as Ref, "locale", l) } NOTHING }), ("applyPattern", |vm, a, _| { vm.set(a[0] as Ref, "pattern", a[1]); NOTHING }), ("setDecimalFormatSymbols", |vm, a, _| { vm.set(a[0] as Ref, "symbols", a[1]); NOTHING }), ("getDecimalFormatSymbols", |vm, a, _| { let s = vm.get(a[0] as Ref, "symbols"); if s != 0 { return Ok(s) } let r = vm.new("java/text/DecimalFormatSymbols", Data::None); vm.set(a[0] as Ref, "symbols", r as u64); o(r) })]);
    r.def("java/text/DecimalFormatSymbols", "java/lang/Object", "", "locale dec grp", &[
        ("<init>", |vm, a, m| { if m.argc() > 0 { vm.set(a[0] as Ref, "locale", a[1]) } NOTHING }), ("getInstance", |vm, a, _| { let r = vm.new("java/text/DecimalFormatSymbols", Data::None); vm.set(r, "locale", a.first().copied().unwrap_or(0)); o(r) }), ("setDecimalSeparator", |vm, a, _| { vm.set(a[0] as Ref, "dec", a[1]); NOTHING }), ("setGroupingSeparator", |vm, a, _| { vm.set(a[0] as Ref, "grp", a[1]); NOTHING }),
        ("getDecimalSeparator", |vm, a, _| { let d = vm.get(a[0] as Ref, "dec"); Ok(if d != 0 { d } else { marks(vm, vm.get(a[0] as Ref, "locale") as Ref).0 as u64 }) }), ("getGroupingSeparator", |vm, a, _| { let d = vm.get(a[0] as Ref, "grp"); Ok(if d != 0 { d } else { marks(vm, vm.get(a[0] as Ref, "locale") as Ref).1 as u64 }) }),
    ]);
    r.def("java/text/MessageFormat", "java/text/Format", "", "", &[("format", |vm, a, _| { let mut s = vm.s(a[0] as Ref); for (k, v) in vm.items(a[1] as Ref)?.into_iter().enumerate() { let v = vm.to_s(v)?; s = s.replace(&format!("{{{k}}}"), &v) } let s = s.replace("''", "'"); o(vm.str(&s)) })]);
}
fn decimal_format(vm: &mut Vm, p: &str, loc: Option<u64>) -> R { let r = vm.new("java/text/DecimalFormat", Data::None); let p = vm.str(p); vm.set(r, "pattern", p as u64); vm.set(r, "locale", loc.unwrap_or(0)); o(r) }
fn decimal(vm: &Vm, f: Ref, v: f64) -> String {
    let p = vm.s(vm.get(f, "pattern") as Ref);
    let p = p.split(';').next().unwrap_or("");
    let sym = vm.get(f, "symbols") as Ref;
    let loc = vm.get(f, "locale") as Ref;
    let own = marks(vm, loc);
    let sep = |n: &str, d: char| if sym != 0 && vm.get(sym, n) != 0 { char::from_u32(vm.get(sym, n) as u32).unwrap_or(d) } else { d };
    let (dec, grp) = (sep("dec", own.0), sep("grp", own.1));
    let p = p.replace('¤', locale::money(&place(vm, loc).1));
    decimal_text(&p, v, dec, grp, vm.get(f, "min") as i32 - 1, vm.get(f, "max") as i32 - 1, vm.get(f, "group") as i32)
}
fn decimal_text(p: &str, v: f64, dec: char, grp: char, min: i32, max: i32, grouping: i32) -> String {
    if v.is_nan() { return "NaN".into() }
    let a = p.find(['#', '0']).unwrap_or(p.len());
    let b = p.rfind(['#', '0']).map_or(a, |x| x + 1);
    let (pre, body, post) = (&p[..a], &p[a..b], &p[b..]);
    let (ip, fp) = body.split_once('.').unwrap_or((body, ""));
    let v = if p.contains('%') { v * 100.0 } else { v };
    let (min, max) = (if min >= 0 { min as usize } else { fp.matches('0').count() }, if max >= 0 { max as usize } else { fp.len() });
    let max = max.max(min);
    let s = num::Big::parse(&format!("{}", v.abs())).and_then(|b| b.rescale(max as i32, 6)).map_or_else(|| format!("{:.max$}", v.abs()), |b| b.text());
    let (i, f) = s.split_once('.').unwrap_or((&s, ""));
    let mut f = f.to_string();
    while f.len() > min && f.ends_with('0') { f.pop(); }
    let need = ip.matches('0').count();
    let i = if need == 0 && i == "0" && !f.is_empty() { String::new() } else { format!("{i:0>need$}") };
    let i = if grouping == 1 || (grouping == 0 && ip.contains(',')) { group(&i, grp) } else { i };
    let zero = i.chars().chain(f.chars()).all(|c| !c.is_ascii_digit() || c == '0');
    let clean = |s: &str| s.replace('\'', "");
    format!("{}{}{i}{}{f}{}", if v < 0.0 && !zero { "-" } else { "" }, clean(pre), if f.is_empty() { String::new() } else { dec.to_string() }, clean(post))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn decimal_patterns() {
        let f = |p, v| decimal_text(p, v, '.', ',', -1, -1, 0);
        assert_eq!(f("#,##0.00", 1234567.891), "1,234,567.89");
        assert_eq!(f("0.##", 3.0), "3");
        assert_eq!(f("#.##", 0.5), ".5");
        assert_eq!(f("Rp #,##0", -1500.0), "-Rp 1,500");
        assert_eq!(f("0%", 0.256), "26%");
        assert_eq!(half_up(0.125, 2), "0.13");
    }
}
