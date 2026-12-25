//! Files and streams. An app sees only its own folder: any path outside it leads nowhere.
use super::*;
use std::path::PathBuf;

fn r(v: u64) -> Ref { v as Ref }
fn ioe(vm: &mut Vm, m: &str) -> Stop { vm.throw("java/io/IOException", m) }

/// The real place of a path an app uses. The app's own folder is shown to it as /data/data/<package>, shared storage as /sdcard.
pub fn real(vm: &Vm, p: &str) -> Option<PathBuf> {
    let mut parts: Vec<&str> = vec![];
    for c in p.split('/') { match c { "" | "." => {} ".." => { parts.pop(); } c => parts.push(c) } }
    let at = |n: usize| parts.get(n).copied().unwrap_or("");
    let (base, skip) = match at(0) { "data" if at(1) == "data" && at(2) == vm.ui.package => ("data", 3), "sdcard" => ("shared", 1), "storage" if at(1) == "emulated" && at(2) == "0" => ("shared", 3), _ => return None };
    let mut out = vm.ui.home.join(base);
    for c in &parts[skip.min(parts.len())..] {
        out.push(c);
        // A link could lead out of the folder.
        if out.symlink_metadata().is_ok_and(|m| m.is_symlink()) { return None }
    }
    Some(out)
}
pub fn file(vm: &mut Vm, p: &str) -> Ref { let f = vm.new("java/io/File", Data::None); let s = vm.str(&clean(p)); vm.set(f, "path", s as u64); f }
fn clean(p: &str) -> String { let mut o = String::new(); for c in p.chars() { if !(c == '/' && o.ends_with('/')) { o.push(c) } } if o.len() > 1 && o.ends_with('/') { o.pop(); } o }
pub fn path(vm: &Vm, f: Ref) -> String { vm.s(r(vm.get(f, "path"))) }

/// A stream that gives these bytes.
pub fn input(vm: &mut Vm, b: Vec<u8>) -> Ref {
    let (x, buf) = (vm.new("java/io/ByteArrayInputStream", Data::None), vm.new_bytes(&b));
    vm.set(x, "buf", buf as u64);
    vm.set(x, "count", b.len() as u64);
    x
}
/// Read up to `n` bytes from any stream, the app's own ones included. None at the end; nothing only from a stream that gives nothing.
pub fn read(vm: &mut Vm, x: Ref, n: usize) -> Result<Option<Vec<u8>>, Stop> {
    if x == 0 { return Err(vm.npe("null stream")) }
    // The usual stream needs no Java code.
    if &*vm.class_name(x) == "java.io.ByteArrayInputStream" {
        let (buf, at, end) = (r(vm.get(x, "buf")), vm.get(x, "pos") as i32, vm.get(x, "count") as i32);
        let end = end.min(at.saturating_add(n.min(i32::MAX as usize) as i32));
        let v = match vm.d(buf) { Data::Bytes(b) => b.get(at as usize..end as usize).map(|b| b.iter().map(|x| *x as u8).collect::<Vec<_>>()), _ => None };
        if let Some(v) = &v { vm.set(x, "pos", at as u64 + v.len() as u64) }
        return Ok(v.filter(|v| n == 0 || !v.is_empty()));
    }
    let n = n.min(1 << 16);
    let b = vm.new_bytes(&vec![0; n]);
    // It may wait for long.
    let k = vm.call_out(&[x, b], |vm| vm.call(x, "read([BII)I", &[b as u64, 0, n as u64]))? as i32;
    Ok(match vm.d(b) { Data::Bytes(b) if k >= 0 => Some(b.iter().take(k as usize).map(|x| *x as u8).collect()), _ => None })
}
/// All that is left in a stream.
pub fn read_all(vm: &mut Vm, x: Ref) -> Result<Vec<u8>, Stop> {
    let mut v = vec![];
    while let Some(b) = read(vm, x, 1 << 16)? {
        if b.is_empty() { break }
        v.extend(b);
        if v.len() > 256 << 20 { return Err(ioe(vm, "too much data")) }
    }
    Ok(v)
}
/// System.out, err or in.
pub fn standard(vm: &mut Vm, name: &str) -> R {
    if name == "in" { return o(input(vm, vec![])) }
    let (c, p) = (vm.class("Lazz/Console;"), vm.class("Ljava/io/PrintStream;"));
    let c = vm.construct(c, "<init>()V", &[])?;
    o(vm.construct(p, "<init>(Ljava/io/OutputStream;Z)V", &[c as u64, 1])?)
}

/// What a file held when it was opened, and a file being written: for the two classes below, until they are in Java.
#[allow(dead_code)] struct Input { b: Vec<u8>, at: usize, mark: usize }
struct Output(std::fs::File);
fn taken(vm: &mut Vm, x: u64, n: usize) -> Vec<u8> { match vm.dm(r(x)) { Data::Any(a) => a.downcast_mut::<Input>().map_or(vec![], |i| { let b = i.b[i.at..].iter().take(n).copied().collect::<Vec<_>>(); i.at += b.len(); b }), _ => vec![] } }
fn put(vm: &mut Vm, x: u64, b: &[u8]) -> R { let ok = match vm.dm(r(x)) { Data::Any(a) => a.downcast_mut::<Output>().is_some_and(|o| std::io::Write::write_all(&mut o.0, b).is_ok()), _ => false }; if ok { NOTHING } else { Err(ioe(vm, "write failed")) } }
fn slice(vm: &mut Vm, a: &[u64]) -> Result<std::ops::Range<usize>, Stop> { let n = crate::interp::array_len(vm.d(r(a[1]))); let (f, k) = (a[2] as i32, a[3] as i32); if f < 0 || k < 0 || f as usize + k as usize > n { return Err(vm.throw("java/lang/IndexOutOfBoundsException", "")) } Ok(f as usize..f as usize + k as usize) }

pub fn register(g: &mut Registry) {

    g.add("java/io/FileInputStream", &[
        ("read()", |vm, a, _| i(taken(vm, a[0], 1).first().map_or(-1, |b| *b as i32))),
        ("read([BII)", |vm, a, _| { let to = slice(vm, a)?; let b = taken(vm, a[0], to.len()); if let Data::Bytes(v) = vm.dm(r(a[1])) { for (x, b) in v[to.clone()].iter_mut().zip(&b) { *x = *b as i8 } } i(if b.is_empty() && !to.is_empty() { -1 } else { b.len() as i32 }) }),
        ("skip", |vm, a, _| l(taken(vm, a[0], (a[1] as i64).max(0) as usize).len() as i64)), ("available", |vm, a, _| i(match vm.dm(r(a[0])) { Data::Any(x) => x.downcast_mut::<Input>().map_or(0, |i| i.b.len() - i.at), _ => 0 } as i32)),
    ]);
    g.add("java/io/FileOutputStream", &[
        ("write(I)", |vm, a, _| put(vm, a[0], &[a[1] as u8])), ("write([BII)", |vm, a, _| { let at = slice(vm, a)?; let b = vm.bytes(r(a[1]))[at].to_vec(); put(vm, a[0], &b) }),
    ]);
    g.def("java/io/InterruptedIOException", "java/io/IOException", "", "bytesTransferred", &[]);
    fn set_standard(vm: &mut Vm, name: &str, x: u64) -> R { let c = vm.class("Ljava/lang/System;"); let (_, slot) = vm.find_static(c, name)?; vm.statics[slot] = x; NOTHING }
    g.add("java/lang/System", &[("setOut", |vm, a, _| set_standard(vm, "out", a[0])), ("setErr", |vm, a, _| set_standard(vm, "err", a[0])), ("setIn", |vm, a, _| set_standard(vm, "in", a[0]))]);

    // The network: no app traffic leaves the machine.

}
pub fn percent(s: &str, plus: bool) -> String { let b = s.as_bytes(); let (mut o, mut i) = (vec![], 0); while i < b.len() { match b[i] { b'%' if i + 2 < b.len() + 0 && s.get(i + 1..i + 3).is_some_and(|h| u8::from_str_radix(h, 16).is_ok()) => { o.push(u8::from_str_radix(&s[i + 1..i + 3], 16).unwrap_or(b'?')); i += 3 } b'+' if plus => { o.push(b' '); i += 1 } c => { o.push(c); i += 1 } } } String::from_utf8_lossy(&o).into_owned() }

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn percent_decoding() { assert_eq!(percent("a%20b+c%", true), "a b c%") }
}
