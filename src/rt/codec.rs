//! What `azz.Crypt` in the Java library stands on: digests and codes, random numbers, base-64.
use super::*;
use crate::hash::{Hash, Hmac, Kind};

fn r(v: u64) -> Ref { v as Ref }
/// Part of a byte array: the bytes themselves.
pub fn part(vm: &mut Vm, b: u64, at: u64, n: u64) -> Result<Vec<u8>, Stop> {
    let (at, n) = (at as i32, n as i32);
    let size = match vm.d(r(b)) { Data::Bytes(v) => v.len(), _ => return Err(vm.npe("byte array")) };
    if at < 0 || n < 0 || at as usize + n as usize > size { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={size}; regionStart={at}; regionLength={n}"))) }
    match vm.d(r(b)) { Data::Bytes(v) => Ok(v[at as usize..at as usize + n as usize].iter().map(|x| *x as u8).collect()), _ => Ok(vec![]) }
}
/// Write into a byte array what is known to fit.
pub fn put(vm: &mut Vm, b: u64, at: usize, from: &[u8]) { if let Data::Bytes(v) = vm.dm(r(b)) { for (o, x) in v[at..].iter_mut().zip(from) { *o = *x as i8 } } }

#[derive(Clone)]
enum State { Hash(Hash), Mac(Hmac) }
fn state(vm: &mut Vm, x: u64) -> Result<&mut State, Stop> {
    if !matches!(vm.d(r(x)), Data::Any(a) if a.is::<State>()) { return Err(vm.npe("state")) }
    match vm.dm(r(x)) { Data::Any(a) => Ok(a.downcast_mut().unwrap()), _ => unreachable!() }
}
fn hold(vm: &mut Vm, s: State) -> R { o(vm.new("java/lang/Object", Data::Any(Box::new(s)))) }
fn kind(vm: &mut Vm, k: u64) -> Result<Kind, Stop> { Kind::of(k as i32).ok_or_else(|| vm.throw("java/lang/IllegalArgumentException", "digest")) }
fn bad(vm: &mut Vm, m: &str) -> Stop { vm.throw("java/lang/IllegalArgumentException", m) }

pub fn register(g: &mut Registry) {
    g.def("azz/Crypt", "java/lang/Object", "", "", &[
        ("hash", |vm, a, _| { let k = kind(vm, a[0])?; hold(vm, State::Hash(Hash::new(k))) }),
        ("mac", |vm, a, _| { let k = kind(vm, a[0])?; if a[1] == 0 { return Err(vm.npe("key")) } let key = vm.bytes(r(a[1])); hold(vm, State::Mac(Hmac::new(k, &key))) }),
        ("copy", |vm, a, _| { let s = state(vm, a[0])?.clone(); hold(vm, s) }),
        ("update", |vm, a, _| { let b = part(vm, a[1], a[2], a[3])?; match state(vm, a[0])? { State::Hash(h) => h.update(&b), State::Mac(h) => h.update(&b) } NOTHING }),
        ("finish", |vm, a, _| { let b = match state(vm, a[0])? { State::Hash(h) => { let k = h.kind; std::mem::replace(h, Hash::new(k)).finish() } State::Mac(h) => h.finish() }; o(vm.new_bytes(&b)) }),
        ("reset", |vm, a, _| { match state(vm, a[0])? { State::Hash(h) => *h = Hash::new(h.kind), State::Mac(h) => h.reset() } NOTHING }),
        ("random", |vm, a, _| { let mut b = part(vm, a[0], a[1], a[2])?; crate::hash::random(&mut b); put(vm, a[0], a[1] as usize, &b); NOTHING }),
        // Takes the same time wherever the difference is.
        ("same", |vm, a, _| { let (x, y) = (vm.bytes(r(a[0])), vm.bytes(r(a[1]))); let d = x.iter().zip(&y).fold(0, |d, (x, y)| d | std::hint::black_box(x ^ y)); z(x.len() == y.len() && d == 0) }),
        ("encode64", |vm, a, _| { let b = part(vm, a[0], a[1], a[2])?; let sep = vm.bytes(r(a[5])); let s = encode(&b, a[3] as i32, a[4] as i32 as usize, &sep); o(vm.new_bytes(&s)) }),
        ("decode64", |vm, a, _| { let b = part(vm, a[0], a[1], a[2])?; match decode(&b, a[3] as i32) { Ok(v) => o(vm.new_bytes(&v)), Err(m) => Err(bad(vm, &m)) } }),
        ("skim64", |vm, a, _| { let b = part(vm, a[0], a[1], a[2])?; match skim(&b, a[3] != 0) { Some(v) => o(vm.new_bytes(&v)), None => Err(bad(vm, "bad base-64")) } }),
    ]);
}

/// Bits of the first argument: no padding, the letters for file names and URLs. After every `line` letters comes `sep`.
fn encode(b: &[u8], how: i32, line: usize, sep: &[u8]) -> Vec<u8> {
    let t: &[u8; 64] = if how & 2 != 0 { b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_" } else { b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/" };
    let n = b.len().div_ceil(3) * 4;
    let mut o = Vec::with_capacity(n + if line > 0 { n / line * sep.len() } else { 0 });
    for (k, c) in b.chunks(3).enumerate() {
        if line > 0 && k > 0 && k * 4 % line == 0 { o.extend(sep) }
        let v = (c[0] as u32) << 16 | (*c.get(1).unwrap_or(&0) as u32) << 8 | *c.get(2).unwrap_or(&0) as u32;
        for j in 0..4 { if j <= c.len() { o.push(t[(v >> (18 - 6 * j) & 63) as usize]) } else if how & 1 == 0 { o.push(b'=') } }
    }
    o
}
fn value(c: u8, url: bool) -> Option<u32> { Some(match c { b'A'..=b'Z' => c - 65, b'a'..=b'z' => c - 71, b'0'..=b'9' => c + 4, b'+' if !url => 62, b'/' if !url => 63, b'-' if url => 62, b'_' if url => 63, _ => return None } as u32) }
/// As java.util.Base64 reads it: 0 strictly, 1 strictly with the letters for URLs, 2 passing over what does not belong there.
fn decode(b: &[u8], how: i32) -> Result<Vec<u8>, String> {
    let (url, loose) = (how == 1, how == 2);
    if b.len() == 1 && !loose { return Err("Input byte[] should at least have 2 bytes for base64 bytes".into()) }
    let (mut o, mut v, mut n, mut i) = (Vec::with_capacity(b.len() / 4 * 3 + 3), 0u32, 0, 0);
    while i < b.len() {
        let c = b[i];
        i += 1;
        match value(c, url) {
            Some(d) => { v = v << 6 | d; n += 1; if n == 4 { o.extend(&v.to_be_bytes()[1..]); (v, n) = (0, 0) } }
            None if c == b'=' => {
                if n == 0 || n == 2 && b.get(i) != Some(&b'=') { return Err("Input byte array has wrong 4-byte ending unit".into()) }
                if n == 2 { i += 1 }
                break;
            }
            None if loose => {}
            None => return Err(format!("Illegal base64 character {}{:x}", if c >= 128 { "-" } else { "" }, (c as i8).unsigned_abs())),
        }
    }
    match n { 1 => return Err("Last unit does not have enough valid bits".into()), 2 => o.push((v >> 4) as u8), 3 => o.extend([(v >> 10) as u8, (v >> 2) as u8]), _ => {} }
    if i < b.len() && !loose { return Err(format!("Input byte array has incorrect ending byte at {i}")) }
    if let Some(k) = b[i..].iter().position(|c| value(*c, url).is_some()) { return Err(format!("Input byte array has incorrect ending byte at {}", i + k + 1)) }
    Ok(o)
}
/// As android.util.Base64 reads it: whatever is not a letter of the alphabet is passed over, padding has to be right if there is any.
fn skim(b: &[u8], url: bool) -> Option<Vec<u8>> {
    let (mut o, mut v, mut n, mut pad) = (Vec::with_capacity(b.len() / 4 * 3 + 3), 0u32, 0, 0);
    for c in b {
        match value(*c, url) {
            Some(d) if pad == 0 => { v = v << 6 | d; n += 1; if n == 4 { o.extend(&v.to_be_bytes()[1..]); (v, n) = (0, 0) } }
            None if *c == b'=' => { pad += 1; if n < 2 || n + pad > 4 { return None } }
            None => {}
            Some(_) => return None,
        }
    }
    match n { 1 => return None, 2 if pad == 1 => return None, 2 => o.push((v >> 4) as u8), 3 => o.extend([(v >> 10) as u8, (v >> 2) as u8]), _ => {} }
    Some(o)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn base64_both_ways() {
        for s in ["", "a", "ab", "abc", "halo dunia"] { for how in 0..2 { let e = encode(s.as_bytes(), how * 2, 0, b""); assert_eq!(decode(&e, how).unwrap(), s.as_bytes()); assert_eq!(skim(&e, how == 1).unwrap(), s.as_bytes()) } }
        assert_eq!(encode(b"ab", 0, 0, b""), b"YWI=");
        assert_eq!(encode(b"ab", 1, 0, b""), b"YWI");
        assert_eq!(encode(&[0; 7], 0, 4, b"\r\n"), b"AAAA\r\nAAAA\r\nAA==");
    }
    #[test] fn anything_can_be_read() {
        let mut x = 7u32;
        for k in 0..20000 { let b: Vec<u8> = (0..k % 9).map(|_| { x = x.wrapping_mul(1664525).wrapping_add(1013904223); if x >> 30 == 0 { b'=' } else { b"AZaz09+/-_ \n\xff"[(x >> 16) as usize % 13] } }).collect(); for how in 0..3 { let _ = decode(&b, how); } skim(&b, k % 2 == 0); }
    }
}
