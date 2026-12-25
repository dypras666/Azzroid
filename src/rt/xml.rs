//! `azz.Scan` in the Java library: what the readers of XML and JSON do for each character.
use super::*;
use std::ops::Range;

fn span(vm: &mut Vm, from: u64, to: u64, n: usize) -> Result<Range<usize>, Stop> {
    let (a, b) = (from as i32, to as i32);
    if a < 0 || b as i64 > n as i64 || a > b { return Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("{a}..{b} of {n}"))) }
    Ok(a as usize..b as usize)
}
fn chars(vm: &mut Vm, c: u64, from: u64, to: u64) -> Result<Range<usize>, Stop> {
    let Data::Chars(v) = vm.d(c as Ref) else { return Err(vm.npe("array")) };
    let n = v.len();
    span(vm, from, to, n)
}
fn units(vm: &Vm, c: u64) -> &[u16] { match vm.d(c as Ref) { Data::Chars(v) => v, _ => &[] } }
/// Is the character in the set? It has a bit for each of the characters 0 to 127, and all others or none of them.
fn has(c: u16, set: u128, others: bool) -> bool { if c < 128 { set >> c & 1 != 0 } else { others } }

pub fn register(g: &mut Registry) {
    g.def("azz/Scan", "java/lang/Object", "", "", &[
        ("find", |vm, a, m| {
            let (set, others) = (a[3] as u128 | (a[4] as u128) << 64, a[5] != 0);
            let look = |t: &[u16], r: Range<usize>| t[r.clone()].iter().position(|c| has(*c, set, others)).map_or(r.end, |i| r.start + i);
            let at = if m.p(0) == "[C" { let r = chars(vm, a[0], a[1], a[2])?; look(units(vm, a[0]), r) } else { if a[0] == 0 { return Err(vm.npe("s")) } let t = vm.text16(a[0] as Ref); let r = span(vm, a[1], a[2], t.len())?; look(&t, r) };
            i(at as i32)
        }),
        ("text", |vm, a, _| { let r = chars(vm, a[0], a[1], a[2])?; let s: Rc<[u16]> = units(vm, a[0])[r].into(); o(vm.str16(s)) }),
        ("starts", |vm, a, _| { let r = chars(vm, a[0], a[1], a[2])?; if a[3] == 0 { return Err(vm.npe("s")) } let s = vm.text16(a[3] as Ref); z(units(vm, a[0])[r].starts_with(&s)) }),
        ("name", |vm, a, _| {
            let r = chars(vm, a[0], a[1], a[2])?;
            let n = match vm.d(a[3] as Ref) { Data::Refs(v) if v.len().is_power_of_two() => v.len(), _ => return Err(vm.throw("java/lang/IllegalArgumentException", "table")) };
            let t = &units(vm, a[0])[r.clone()];
            let h = t.iter().fold(0u32, |h, c| h.wrapping_mul(31).wrapping_add(*c as u32));
            let h = (h ^ h >> 15) as usize;
            let slot = |vm: &Vm, k: usize| match vm.d(a[3] as Ref) { Data::Refs(v) => v[(h + k) & (n - 1)], _ => 0 };
            let mut free = h & (n - 1);
            for k in 0..8 {
                let s = slot(vm, k);
                if s == 0 { free = (h + k) & (n - 1); break }
                if matches!(vm.d(s), Data::Str(x) if x[..] == *t) { return i(((h + k) & (n - 1)) as i32) }
            }
            let s: Rc<[u16]> = t.into();
            let s = vm.str16(s);
            if let Data::Refs(v) = vm.dm(a[3] as Ref) { v[free] = s }
            i(!(free as i32))
        }),
        ("settle", |vm, a, _| {
            let (r, strict) = (chars(vm, a[0], a[1], a[2])?, a[3] != 0);
            let Data::Chars(b) = vm.dm(a[0] as Ref) else { return NOTHING };
            let (mut o, mut k) = (r.start, r.start);
            while k < r.end {
                let c = b[k];
                k += 1;
                let bad = strict && (c < 32 && !matches!(c, 9 | 10 | 13) || c >= 0xfffe || c & 0xf800 == 0xd800 && (c >= 0xdc00 || k == r.end || b[k] & 0xfc00 != 0xdc00));
                if bad { b[o] = c; return i(!(o as i32)) }
                if c == 13 { if k < r.end && b[k] == 10 { k += 1 } b[o] = 10 } else { b[o] = c }
                o += 1;
                if strict && c & 0xf800 == 0xd800 { b[o] = b[k]; o += 1; k += 1 }
            }
            i(o as i32)
        }),
        ("lines", |vm, a, _| {
            let r = chars(vm, a[0], a[1], a[2])?;
            let t = &units(vm, a[0])[r];
            let n = t.iter().filter(|c| **c == 10).count();
            l((n as i64) << 32 | (t.len() - t.iter().rposition(|c| *c == 10).map_or(0, |i| i + 1)) as i64)
        }),
    ]);
}
