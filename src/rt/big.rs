//! java.math.BigInteger: whole numbers of any size.
use super::*;
use std::cmp::Ordering;

/// A sign and a size. The words come lowest first, without zeros at the top; zero is not negative.
#[derive(Clone, PartialEq, Eq, Debug, Default)]
pub struct Int { neg: bool, m: Vec<u32> }

/// More bits than this are refused, as Java refuses more than 2^31: it would take minutes to work with them, and nothing
/// else could run meanwhile.
const MOST: u64 = 1 << 21;
const TOO_LARGE: &str = "BigInteger would overflow supported range";

fn trim(m: &mut Vec<u32>) { while m.last() == Some(&0) { m.pop(); } }
fn cmp(a: &[u32], b: &[u32]) -> Ordering { a.len().cmp(&b.len()).then_with(|| a.iter().rev().cmp(b.iter().rev())) }
fn add(a: &[u32], b: &[u32]) -> Vec<u32> {
    let (a, b) = if a.len() < b.len() { (b, a) } else { (a, b) };
    let (mut v, mut c) = (Vec::with_capacity(a.len() + 1), 0u64);
    for (i, x) in a.iter().enumerate() { c += *x as u64 + *b.get(i).unwrap_or(&0) as u64; v.push(c as u32); c >>= 32 }
    if c > 0 { v.push(c as u32) }
    v
}
/// `a` less `b`, which is not more.
fn sub(a: &[u32], b: &[u32]) -> Vec<u32> {
    let (mut v, mut c) = (Vec::with_capacity(a.len()), 0i64);
    for (i, x) in a.iter().enumerate() { c += *x as i64 - *b.get(i).unwrap_or(&0) as i64; v.push(c as u32); c >>= 32 }
    trim(&mut v);
    v
}
fn mul(a: &[u32], b: &[u32]) -> Vec<u32> {
    let mut v = vec![0u32; a.len() + b.len()];
    for (i, x) in a.iter().enumerate() {
        let mut c = 0u64;
        for (y, o) in b.iter().zip(&mut v[i..]) { c += *x as u64 * *y as u64 + *o as u64; *o = c as u32; c >>= 32 }
        v[i + b.len()] = c as u32;
    }
    trim(&mut v);
    v
}
fn shl(a: &[u32], n: usize) -> Vec<u32> {
    if a.is_empty() { return vec![] }
    let (w, b) = (n / 32, n % 32);
    let mut v = vec![0; w];
    let mut c = 0u64;
    for x in a { c |= (*x as u64) << b; v.push(c as u32); c >>= 32 }
    if c > 0 { v.push(c as u32) }
    v
}
fn shr(a: &[u32], n: usize) -> Vec<u32> {
    let (w, b) = (n / 32, n % 32);
    let a = a.get(w..).unwrap_or(&[]);
    let mut v: Vec<u32> = a.iter().enumerate().map(|(i, x)| ((*x as u64 | (*a.get(i + 1).unwrap_or(&0) as u64) << 32) >> b) as u32).collect();
    trim(&mut v);
    v
}
fn bits(a: &[u32]) -> usize { a.last().map_or(0, |x| a.len() * 32 - x.leading_zeros() as usize) }
fn div_small(a: &[u32], d: u32) -> (Vec<u32>, u32) {
    let (mut v, mut r) = (vec![0; a.len()], 0u64);
    for i in (0..a.len()).rev() { r = r << 32 | a[i] as u64; v[i] = (r / d as u64) as u32; r %= d as u64 }
    trim(&mut v);
    (v, r as u32)
}
/// Long division (Knuth, volume 2, algorithm D). `d` is not zero.
fn div(a: &[u32], d: &[u32]) -> (Vec<u32>, Vec<u32>) {
    if cmp(a, d).is_lt() { return (vec![], a.to_vec()) }
    if d.len() == 1 { let (q, r) = div_small(a, d[0]); return (q, if r == 0 { vec![] } else { vec![r] }) }
    let s = d[d.len() - 1].leading_zeros() as usize;
    let (mut u, v, n) = (shl(a, s), shl(d, s), d.len());
    if u.len() == a.len() { u.push(0) }
    let (top, next) = (v[n - 1] as u64, v[n - 2] as u64);
    let mut q = vec![0; u.len() - n];
    for j in (0..q.len()).rev() {
        let two = (u[j + n] as u64) << 32 | u[j + n - 1] as u64;
        let (mut g, mut r) = (two / top, two % top);
        while g >> 32 != 0 || g * next > (r << 32 | u[j + n - 2] as u64) { g -= 1; r += top; if r >> 32 != 0 { break } }
        let (mut borrow, mut carry) = (0i64, 0u64);
        for i in 0..n { carry += g * v[i] as u64; borrow += u[i + j] as i64 - (carry as u32) as i64; u[i + j] = borrow as u32; borrow >>= 32; carry >>= 32 }
        borrow += u[j + n] as i64 - carry as i64;
        u[j + n] = borrow as u32;
        if borrow < 0 {
            g -= 1;
            let mut c = 0u64;
            for i in 0..n { c += u[i + j] as u64 + v[i] as u64; u[i + j] = c as u32; c >>= 32 }
            u[j + n] = u[j + n].wrapping_add(c as u32);
        }
        q[j] = g as u32;
    }
    trim(&mut q);
    u.truncate(n);
    trim(&mut u);
    (q, shr(&u, s))
}

/// Multiplying modulo an odd number without dividing (Montgomery). Numbers have to `enter` first, and are as long as `n` then.
pub struct Mont<'a> { n: &'a [u32], inv: u32 }
impl Mont<'_> {
    pub fn of(n: &Int) -> Mont<'_> { Mont::new(&n.m) }
    pub fn enter(&self, v: &Int) -> Vec<u32> { let mut v = div(&shl(&div(&v.m, self.n).1, 32 * self.n.len()), self.n).1; v.resize(self.n.len(), 0); v }
    pub fn leave(&self, v: &[u32]) -> Int { let mut one = vec![0; self.n.len()]; one[0] = 1; Int::new(false, self.mul(v, &one)) }
    pub fn add(&self, a: &[u32], b: &[u32]) -> Vec<u32> { let v = add(a, b); let mut v = if cmp(&v, self.n).is_ge() || v.len() > self.n.len() { sub(&v, self.n) } else { v }; v.resize(self.n.len(), 0); v }
    pub fn sub(&self, a: &[u32], b: &[u32]) -> Vec<u32> { let less = a.iter().rev().lt(b.iter().rev()); let mut v = if less { sub(&add(a, self.n), b) } else { sub(a, b) }; v.resize(self.n.len(), 0); v }
    fn new(n: &[u32]) -> Mont<'_> { let mut x = 1u32; for _ in 0..5 { x = x.wrapping_mul(2u32.wrapping_sub(n[0].wrapping_mul(x))) } Mont { n, inv: x.wrapping_neg() } }
    /// a * b / 2^(32 * words), modulo n. Both have as many words as n.
    pub fn mul(&self, a: &[u32], b: &[u32]) -> Vec<u32> {
        let k = self.n.len();
        let mut t = vec![0u32; k + 2];
        for x in a {
            let mut c = 0u64;
            for j in 0..k { c += *x as u64 * b[j] as u64 + t[j] as u64; t[j] = c as u32; c >>= 32 }
            c += t[k] as u64; t[k] = c as u32; t[k + 1] = (c >> 32) as u32;
            let m = t[0].wrapping_mul(self.inv);
            let mut c = (m as u64 * self.n[0] as u64 + t[0] as u64) >> 32;
            for j in 1..k { c += m as u64 * self.n[j] as u64 + t[j] as u64; t[j - 1] = c as u32; c >>= 32 }
            c += t[k] as u64; t[k - 1] = c as u32; t[k] = t[k + 1] + (c >> 32) as u32;
        }
        let over = t[k] != 0;
        t.truncate(k);
        if over || t.iter().rev().cmp(self.n.iter().rev()).is_ge() { let mut c = 0i64; for j in 0..k { c += t[j] as i64 - self.n[j] as i64; t[j] = c as u32; c >>= 32 } }
        t
    }
}
fn pow_mod(b: &[u32], e: &[u32], n: &[u32]) -> Vec<u32> {
    if n == [1] { return vec![] }
    let b = div(b, n).1;
    let bit = |i: usize| e[i / 32] >> (i % 32) & 1 == 1;
    if n[0] & 1 == 0 {
        let mut r = vec![1];
        for i in (0..bits(e)).rev() { r = div(&mul(&r, &r), n).1; if bit(i) { r = div(&mul(&r, &b), n).1 } }
        return r;
    }
    let m = Mont::new(n);
    let (b, mut r) = (m.enter(&Int::new(false, b)), m.enter(&Int::from(1)));
    for i in (0..bits(e)).rev() { r = m.mul(&r, &r); if bit(i) { r = m.mul(&r, &b) } }
    m.leave(&r).m
}

impl Int {
    fn new(neg: bool, mut m: Vec<u32>) -> Int { trim(&mut m); Int { neg: neg && !m.is_empty(), m } }
    pub fn from(v: i128) -> Int { let u = v.unsigned_abs(); Int::new(v < 0, (0..4).map(|i| (u >> (32 * i)) as u32).collect()) }
    /// The number, if 128 bits are enough for it.
    pub fn small(&self) -> Option<i128> {
        let u = self.low();
        if self.m.len() > 4 || u > i128::MAX as u128 + self.neg as u128 { return None }
        Some(if self.neg { (u as i128).wrapping_neg() } else { u as i128 })
    }
    /// The lowest 128 bits of its size.
    fn low(&self) -> u128 { self.m.iter().take(4).rev().fold(0, |a, x| a << 32 | *x as u128) }
    /// The lowest 64 bits, as two's complement.
    fn long(&self) -> i64 { let v = self.low() as i64; if self.neg { v.wrapping_neg() } else { v } }
    /// Bytes, the highest first, without a sign.
    pub fn unsigned(b: &[u8]) -> Int { Int::new(false, b.rchunks(4).map(|c| c.iter().fold(0, |a, x| a << 8 | *x as u32)).collect()) }
    /// Two's complement, the highest byte first.
    pub fn signed(b: &[u8]) -> Int {
        if b.first().is_none_or(|x| x & 0x80 == 0) { return Int::unsigned(b) }
        let v = Int::unsigned(&b.iter().map(|x| !x).collect::<Vec<u8>>());
        Int::new(true, add(&v.m, &[1]))
    }
    /// Its size as bytes, the highest first; none for zero.
    pub fn size(&self) -> Vec<u8> { let mut v: Vec<u8> = self.m.iter().rev().flat_map(|x| x.to_be_bytes()).collect(); let n = v.iter().take_while(|x| **x == 0).count(); v.drain(..n); v }
    /// Two's complement in as few bytes as possible.
    pub fn bytes(&self) -> Vec<u8> {
        let mut v = if self.neg { let mut v = Int::new(false, sub(&self.m, &[1])).size(); v.iter_mut().for_each(|x| *x = !*x); v } else { self.size() };
        if v.first().is_none_or(|x| (x & 0x80 != 0) != self.neg) { v.insert(0, if self.neg { 255 } else { 0 }) }
        v
    }
    fn sign(&self) -> i32 { if self.m.is_empty() { 0 } else if self.neg { -1 } else { 1 } }
    fn abs(&self) -> Int { Int { neg: false, m: self.m.clone() } }
    fn minus(&self) -> Int { Int::new(!self.neg, self.m.clone()) }
    pub fn add(&self, o: &Int) -> Int {
        if self.neg == o.neg { return Int::new(self.neg, add(&self.m, &o.m)) }
        if cmp(&self.m, &o.m).is_ge() { Int::new(self.neg, sub(&self.m, &o.m)) } else { Int::new(o.neg, sub(&o.m, &self.m)) }
    }
    pub fn sub(&self, o: &Int) -> Int { self.add(&o.minus()) }
    pub fn mul(&self, o: &Int) -> Int { Int::new(self.neg != o.neg, mul(&self.m, &o.m)) }
    /// Quotient and rest, cut towards zero.
    fn div(&self, o: &Int) -> (Int, Int) { let (q, r) = div(&self.m, &o.m); (Int::new(self.neg != o.neg, q), Int::new(self.neg, r)) }
    /// The rest that is never negative.
    pub fn rem(&self, o: &Int) -> Int { let r = self.div(o).1; if r.neg { r.add(&o.abs()) } else { r } }
    pub fn cmp(&self, o: &Int) -> Ordering { match (self.neg, o.neg) { (false, true) => Ordering::Greater, (true, false) => Ordering::Less, (false, false) => cmp(&self.m, &o.m), _ => cmp(&o.m, &self.m) } }
    fn left(&self, n: usize) -> Int { Int::new(self.neg, shl(&self.m, n)) }
    /// Rounds down, also below zero.
    pub fn right(&self, n: usize) -> Int {
        let v = shr(&self.m, n);
        let lost = self.neg && cmp(&shl(&v, n), &self.m).is_ne();
        Int::new(self.neg, if lost { add(&v, &[1]) } else { v })
    }
    pub fn bits(&self) -> usize { if self.neg { bits(&sub(&self.m, &[1])) } else { bits(&self.m) } }
    /// Word `i` of the two's complement.
    fn word(&self, i: usize) -> u32 {
        let x = *self.m.get(i).unwrap_or(&0);
        if !self.neg { x } else if self.m[..i.min(self.m.len())].iter().all(|x| *x == 0) { x.wrapping_neg() } else { !x }
    }
    fn each(&self, o: &Int, f: fn(u32, u32) -> u32) -> Int {
        let n = self.m.len().max(o.m.len()) + 1;
        Int::words((0..n).map(|i| f(self.word(i), o.word(i))).collect())
    }
    /// From words in two's complement.
    fn words(mut v: Vec<u32>) -> Int {
        if v.last().is_none_or(|x| x >> 31 == 0) { return Int::new(false, v) }
        v.iter_mut().for_each(|x| *x = !*x);
        trim(&mut v);
        Int::new(true, add(&v, &[1]))
    }
    pub fn bit(&self, i: usize) -> bool { self.word(i / 32) >> (i % 32) & 1 == 1 }
    fn with_bit(&self, i: usize, on: bool) -> Int {
        let mut v: Vec<u32> = (0..self.m.len().max(i / 32 + 1) + 1).map(|k| self.word(k)).collect();
        if on { v[i / 32] |= 1 << (i % 32) } else { v[i / 32] &= !(1 << (i % 32)) }
        Int::words(v)
    }
    fn pow(&self, mut e: u32) -> Int { let (mut b, mut r) = (self.clone(), Int::from(1)); while e > 0 { if e & 1 == 1 { r = r.mul(&b) } e >>= 1; if e > 0 { b = b.mul(&b) } } r }
    /// `self` to the power of `e`, neither negative, modulo `n`, which is positive.
    pub fn pow_mod(&self, e: &Int, n: &Int) -> Int { Int::new(false, pow_mod(&self.rem(n).m, &e.m, &n.m)) }
    pub fn inverse(&self, n: &Int) -> Option<Int> {
        let (mut a, mut b, mut x, mut y) = (n.clone(), self.rem(n), Int::from(0), Int::from(1));
        while !b.m.is_empty() { let (q, r) = a.div(&b); let z = x.sub(&q.mul(&y)); (a, b, x, y) = (b, r, y, z) }
        (a == Int::from(1)).then(|| x.rem(n))
    }
    fn gcd(&self, o: &Int) -> Int { let (mut a, mut b) = (self.abs(), o.abs()); while !b.m.is_empty() { let r = a.div(&b).1; (a, b) = (b, r) } a }
    fn sqrt(&self) -> Int {
        if self.m.is_empty() { return Int::from(0) }
        let mut x = Int::from(1).left(self.bits().div_ceil(2));
        loop { let y = x.add(&self.div(&x).0).right(1); if y.cmp(&x).is_ge() { return x } x = y }
    }
    pub fn parse(s: &str, radix: u32) -> Option<Int> {
        let (neg, d) = match s.strip_prefix('-') { Some(d) => (true, d), None => (false, s.strip_prefix('+').unwrap_or(s)) };
        if d.is_empty() { return None }
        let n = (2..).take_while(|k| (radix as u64).pow(*k) <= 1 << 32).last().unwrap_or(1) as usize;
        let digits: Option<Vec<u32>> = d.chars().map(|c| c.to_digit(radix)).collect();
        let (digits, mut m) = (digits?, vec![]);
        let first = digits.len() % n;
        for c in std::iter::once(&digits[..first]).chain(digits[first..].chunks(n)) {
            let mut c64 = c.iter().fold(0u64, |a, x| a * radix as u64 + *x as u64);
            let by = (radix as u64).pow(c.len() as u32);
            for x in &mut m { c64 += *x as u64 * by; *x = c64 as u32; c64 >>= 32 }
            if c64 > 0 { m.push(c64 as u32) }
        }
        Some(Int::new(neg, m))
    }
    pub fn text(&self, radix: u32) -> String {
        if self.m.is_empty() { return "0".into() }
        let n = (1..).take_while(|k| (radix as u64).pow(*k) < 1 << 32).last().unwrap_or(1);
        let (by, mut m, mut out) = ((radix as u64).pow(n) as u32, self.m.clone(), vec![]);
        while !m.is_empty() {
            let (q, mut r) = div_small(&m, by);
            m = q;
            for _ in 0..n { if m.is_empty() && r == 0 { break } out.push(char::from_digit(r % radix, radix).unwrap_or('?')); r /= radix }
        }
        if self.neg { out.push('-') }
        out.iter().rev().collect()
    }
    pub fn f(&self) -> f64 {
        // The highest 64 bits, with the lowest of them set if anything below is: then it is rounded as if all were there.
        let n = bits(&self.m);
        if n > 1024 { return if self.neg { f64::NEG_INFINITY } else { f64::INFINITY } }
        let s = n.saturating_sub(64);
        let top = shr(&self.m, s);
        let mut v = Int::new(false, top.clone()).low() as u64;
        if cmp(&shl(&top, s), &self.m).is_ne() { v |= 1 }
        let v = v as f64 * 2f64.powi(s as i32);
        if self.neg { -v } else { v }
    }
    fn f32(&self) -> f32 {
        let n = bits(&self.m);
        if n > 128 { return if self.neg { f32::NEG_INFINITY } else { f32::INFINITY } }
        let v = self.low() as f32;
        if self.neg { -v } else { v }
    }
    fn hash(&self) -> i32 { let h = self.m.iter().rev().fold(0i32, |h, x| h.wrapping_mul(31).wrapping_add(*x as i32)); h.wrapping_mul(self.sign()) }
    /// Miller-Rabin with some rounds of random bases.
    pub fn is_prime(&self, rounds: usize) -> bool {
        const SMALL: [u32; 54] = [2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43, 47, 53, 59, 61, 67, 71, 73, 79, 83, 89, 97, 101, 103, 107, 109, 113, 127, 131, 137, 139, 149, 151, 157, 163, 167, 173, 179, 181, 191, 193, 197, 199, 211, 223, 227, 229, 233, 239, 241, 251];
        if bits(&self.m) < 2 { return false }
        for p in SMALL { if self.m == [p] { return true } if div_small(&self.m, p).1 == 0 { return false } }
        let (one, less) = (Int::from(1), self.abs().sub(&Int::from(1)));
        let twos = (0..).find(|i| less.bit(*i)).unwrap_or(0);
        let odd = less.right(twos);
        (0..rounds).all(|_| {
            let b = Int::unsigned(&random(self.m.len() * 4)).rem(&less).add(&one);
            let mut x = b.pow_mod(&odd, &self.abs());
            x == one || x == less || (1..twos).any(|_| { x = x.pow_mod(&Int::from(2), &self.abs()); x == less })
        })
    }
}
fn random(n: usize) -> Vec<u8> { let mut b = vec![0; n]; crate::hash::random(&mut b); b }

/// BigInteger.ONE and the like.
pub fn constant(vm: &mut Vm, name: &str) -> Option<u64> { let v = match name { "ZERO" => 0, "ONE" => 1, "TWO" => 2, "TEN" => 10, _ => return None }; new(vm, Int::from(v)).ok() }

fn r(v: u64) -> Ref { v as Ref }
const MATH: &str = "java/lang/ArithmeticException";
/// The value of a BigInteger.
pub fn int(vm: &mut Vm, x: u64) -> Result<Int, Stop> {
    if let Data::Any(a) = vm.d(r(x)) { if let Some(i) = a.downcast_ref::<Int>() { return Ok(i.clone()) } }
    Err(vm.npe("BigInteger"))
}
pub fn new(vm: &mut Vm, v: Int) -> R { if bits(&v.m) as u64 > MOST { return Err(vm.throw(MATH, TOO_LARGE)) } o(vm.new("java/math/BigInteger", Data::Any(Box::new(v)))) }
fn two(vm: &mut Vm, a: &[u64]) -> Result<(Int, Int), Stop> { Ok((int(vm, a[0])?, int(vm, a[1])?)) }
fn by(vm: &mut Vm, a: &[u64]) -> Result<(Int, Int), Stop> { let (x, y) = two(vm, a)?; if y.m.is_empty() { return Err(vm.throw(MATH, "BigInteger divide by zero")) } Ok((x, y)) }
fn modulus(vm: &mut Vm, a: u64) -> Result<Int, Stop> { let n = int(vm, a)?; if n.sign() <= 0 { return Err(vm.throw(MATH, "BigInteger: modulus not positive")) } Ok(n) }
fn index(vm: &mut Vm, n: u64) -> Result<usize, Stop> { if (n as i32) < 0 { return Err(vm.throw(MATH, "Negative bit address")) } Ok(n as i32 as usize) }
fn shift(vm: &mut Vm, x: Int, n: i64) -> R {
    if n <= 0 { return new(vm, x.right(n.unsigned_abs() as usize)) }
    if !x.m.is_empty() && bits(&x.m) as u64 + n as u64 > MOST { return Err(vm.throw(MATH, TOO_LARGE)) }
    new(vm, x.left(n as usize))
}
fn change(vm: &mut Vm, a: &[u64], on: fn(bool) -> bool) -> R {
    let (x, n) = (int(vm, a[0])?, index(vm, a[1])?);
    let v = on(x.bit(n));
    if v == x.bit(n) { return Ok(a[0]) }
    if n as u64 > MOST { return Err(vm.throw(MATH, TOO_LARGE)) }
    new(vm, x.with_bit(n, v))
}
fn exact(vm: &mut Vm, a: &[u64], bits: usize, what: &str) -> R { let x = int(vm, a[0])?; if x.bits() >= bits { return Err(vm.throw(MATH, &format!("BigInteger out of {what} range"))) } Ok(if bits == 64 { x.long() as u64 } else { x.long() as i32 as u32 as u64 }) }
/// Random bits from the app's own source of them, as Java takes them.
fn from_random(vm: &mut Vm, n: usize, rnd: u64) -> Result<Int, Stop> {
    let len = n.div_ceil(8);
    let b = vm.new_bytes(&vec![0; len]);
    if rnd == 0 { return Err(vm.npe("rnd")) }
    vm.call(r(rnd), "nextBytes([B)V", &[b as u64])?;
    let mut v = vm.bytes(b);
    if let Some(x) = v.first_mut() { *x &= (255u32 >> (8 * len - n)) as u8 }
    Ok(Int::unsigned(&v))
}
fn prime(vm: &mut Vm, n: i32, rnd: u64) -> Result<Int, Stop> {
    if n < 2 { return Err(vm.throw(MATH, "bitLength < 2")) }
    let n = n as usize;
    // Larger ones take minutes, and nothing else could run meanwhile.
    if n > 4096 { return Err(vm.throw(MATH, TOO_LARGE)) }
    loop {
        let mut v = if rnd == 0 { let mut b = random(n.div_ceil(8)); b[0] &= (255u32 >> (8 * b.len() - n)) as u8; Int::unsigned(&b) } else { from_random(vm, n, rnd)? }.with_bit(n - 1, true);
        if n > 2 { v = v.with_bit(0, true) }
        if v.is_prime(if n < 256 { 32 } else { 16 }) { return Ok(v) }
    }
}
fn parse(vm: &mut Vm, a: &[u64]) -> Result<Int, Stop> {
    const BAD: &str = "java/lang/NumberFormatException";
    let radix = a.get(2).map_or(10, |x| *x as i32);
    if a[1] == 0 { return Err(vm.npe("val")) }
    let s = vm.s(r(a[1]));
    let e = |vm: &mut Vm, m: &str| Err(vm.throw(BAD, m));
    if !(2..=36).contains(&radix) { return e(vm, "Radix out of range") }
    if s.is_empty() { return e(vm, "Zero length BigInteger") }
    let t = s.strip_prefix(['-', '+']).unwrap_or(&s);
    if t.contains(['-', '+']) { return e(vm, "Illegal embedded sign character") }
    if t.is_empty() { return e(vm, "Zero length BigInteger") }
    if t.len() as u64 > MOST / 2 { return Err(vm.throw(MATH, TOO_LARGE)) }
    if let Some(v) = Int::parse(&s, radix as u32) { return Ok(v) }
    // Java names the digits that it could not read: it takes as many at once as fit into an int.
    let n = (1..).take_while(|k| (radix as u64).pow(*k) < 1 << 31).last().unwrap_or(1) as usize;
    let t: Vec<char> = t.trim_start_matches('0').chars().collect();
    let first = match t.len() % n { 0 => n, k => k };
    let bad = std::iter::once(&t[..first]).chain(t[first..].chunks(n)).find(|c| c.iter().any(|c| !c.is_digit(radix as u32))).unwrap_or(&t);
    e(vm, &format!("For input string: \"{}\"{}", bad.iter().collect::<String>(), if radix == 10 { String::new() } else { format!(" under radix {radix}") }))
}
/// Raising to a power takes this many steps; more than some seconds' worth of them are refused.
fn cost(vm: &mut Vm, e: &Int, n: &Int) -> Result<(), Stop> { if (n.m.len() as u64).pow(2).saturating_mul(bits(&e.m) as u64) > 1 << 33 { return Err(vm.throw(MATH, TOO_LARGE)) } Ok(()) }
/// Bytes of the arguments from `k` on: an array, and maybe which part of it.
fn bytes(vm: &mut Vm, a: &[u64], k: usize) -> Result<Vec<u8>, Stop> {
    if !matches!(vm.d(r(a[k])), Data::Bytes(_)) { return Err(vm.npe("byte array")) }
    let b = vm.bytes(r(a[k]));
    let (at, n) = if a.len() > k + 2 { (a[k + 1] as i32, a[k + 2] as i32) } else { (0, b.len() as i32) };
    if at < 0 || n < 0 || at as usize + n as usize > b.len() { return Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("Range [{at}, {at} + {n}) out of bounds for length {}", b.len()))) }
    Ok(b[at as usize..at as usize + n as usize].to_vec())
}

pub fn register(g: &mut Registry) {
    g.def("java/math/BigInteger", "java/lang/Number", "java/lang/Comparable", "", &[
        ("<init>", |vm, a, m| {
            let v = match (m.p(0), m.p(1)) {
                ("[B", _) => { let b = bytes(vm, a, 1)?; if b.is_empty() { return Err(vm.throw("java/lang/NumberFormatException", "Zero length BigInteger")) } Int::signed(&b) }
                ("I", "[B") => {
                    let (s, b) = (a[1] as i32, bytes(vm, a, 2)?);
                    if !(-1..=1).contains(&s) { return Err(vm.throw("java/lang/NumberFormatException", "Invalid signum value")) }
                    let v = Int::unsigned(&b);
                    if s == 0 && !v.m.is_empty() { return Err(vm.throw("java/lang/NumberFormatException", "signum-magnitude mismatch")) }
                    if s < 0 { v.minus() } else { v }
                }
                ("I", "I") => prime(vm, a[1] as i32, a[3])?,
                ("I", _) => { if (a[1] as i32) < 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "numBits must be non-negative")) } if a[1] as u32 as u64 > MOST { return Err(vm.throw(MATH, TOO_LARGE)) } from_random(vm, a[1] as u32 as usize, a[2])? }
                _ => parse(vm, a)?,
            };
            *vm.dm(r(a[0])) = Data::Any(Box::new(v));
            NOTHING
        }),
        ("valueOf", |vm, a, _| new(vm, Int::from(a[0] as i64 as i128))), ("probablePrime", |vm, a, _| { let v = prime(vm, a[0] as i32, a[1])?; new(vm, v) }),
        ("nextProbablePrime", |vm, a, _| {
            let x = int(vm, a[0])?;
            if x.neg { return Err(vm.throw(MATH, &format!("start < 0: {}", x.text(10)))) }
            if x.bits() > 4096 { return Err(vm.throw(MATH, TOO_LARGE)) }
            let mut v = x.add(&Int::from(1));
            if v.bits() > 1 && !v.bit(0) && v != Int::from(2) { v = v.add(&Int::from(1)) }
            while !v.is_prime(16) { v = v.add(&Int::from(if v.bit(0) && v.bits() > 1 { 2 } else { 1 })) }
            new(vm, v)
        }),
        ("isProbablePrime", |vm, a, _| { let x = int(vm, a[0])?; if a[1] as i32 <= 0 { return z(true) } if x.bits() > 8192 { return Err(vm.throw(MATH, TOO_LARGE)) } let most = if x.bits() > 512 { 16 } else { 50 }; z(x.is_prime((a[1] as i32 as usize).div_ceil(2).clamp(8, most))) }),
        ("add", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.add(&y)) }), ("subtract", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.sub(&y)) }),
        ("multiply", |vm, a, _| { let (x, y) = two(vm, a)?; if (x.m.len() + y.m.len()) as u64 * 32 > MOST + 64 { return Err(vm.throw(MATH, TOO_LARGE)) } new(vm, x.mul(&y)) }),
        ("divide", |vm, a, _| { let (x, y) = by(vm, a)?; new(vm, x.div(&y).0) }), ("remainder", |vm, a, _| { let (x, y) = by(vm, a)?; new(vm, x.div(&y).1) }),
        ("divideAndRemainder", |vm, a, _| { let (x, y) = by(vm, a)?; let (q, m) = x.div(&y); let v = vec![r(new(vm, q)?), r(new(vm, m)?)]; o(vm.array("[Ljava/math/BigInteger;", v)) }),
        ("mod", |vm, a, _| { let x = int(vm, a[0])?; let n = modulus(vm, a[1])?; new(vm, x.rem(&n)) }),
        ("modPow", |vm, a, _| {
            let (x, e, n) = (int(vm, a[0])?, int(vm, a[1])?, modulus(vm, a[2])?);
            cost(vm, &e, &n)?;
            let x = if e.neg { match x.inverse(&n) { Some(x) => x, None => return Err(vm.throw(MATH, "BigInteger not invertible.")) } } else { x };
            new(vm, x.pow_mod(&e.abs(), &n))
        }),
        ("modInverse", |vm, a, _| { let (x, n) = (int(vm, a[0])?, modulus(vm, a[1])?); if n == Int::from(1) { return new(vm, Int::from(0)) } match x.inverse(&n) { Some(v) => new(vm, v), None => Err(vm.throw(MATH, "BigInteger not invertible.")) } }),
        ("pow", |vm, a, _| {
            let (x, e) = (int(vm, a[0])?, a[1] as i32);
            if e < 0 { return Err(vm.throw(MATH, "Negative exponent")) }
            if x.m != [1] && (bits(&x.m) as u64).saturating_sub(1) * e as u64 > MOST { return Err(vm.throw(MATH, TOO_LARGE)) }
            if x.m == [1] { return new(vm, if e % 2 == 0 { x.abs() } else { x }) }
            new(vm, x.pow(e as u32))
        }),
        ("sqrt", |vm, a, _| { let x = int(vm, a[0])?; if x.neg { return Err(vm.throw(MATH, "Negative BigInteger")) } new(vm, x.sqrt()) }), ("gcd", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.gcd(&y)) }),
        ("negate", |vm, a, _| { let x = int(vm, a[0])?; new(vm, x.minus()) }), ("abs", |vm, a, _| { let x = int(vm, a[0])?; if x.neg { new(vm, x.abs()) } else { Ok(a[0]) } }), ("signum", |vm, a, _| i(int(vm, a[0])?.sign())),
        ("max", |vm, a, _| { let (x, y) = two(vm, a)?; Ok(if x.cmp(&y).is_gt() { a[0] } else { a[1] }) }), ("min", |vm, a, _| { let (x, y) = two(vm, a)?; Ok(if x.cmp(&y).is_lt() { a[0] } else { a[1] }) }),
        ("and", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.each(&y, |a, b| a & b)) }), ("or", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.each(&y, |a, b| a | b)) }), ("xor", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.each(&y, |a, b| a ^ b)) }), ("andNot", |vm, a, _| { let (x, y) = two(vm, a)?; new(vm, x.each(&y, |a, b| a & !b)) }),
        ("not", |vm, a, _| { let x = int(vm, a[0])?; new(vm, x.minus().sub(&Int::from(1))) }),
        ("shiftLeft", |vm, a, _| { let x = int(vm, a[0])?; shift(vm, x, a[1] as i32 as i64) }), ("shiftRight", |vm, a, _| { let x = int(vm, a[0])?; shift(vm, x, -(a[1] as i32 as i64)) }),
        ("testBit", |vm, a, _| { let n = index(vm, a[1])?; z(int(vm, a[0])?.bit(n)) }), ("setBit", |vm, a, _| change(vm, a, |_| true)), ("clearBit", |vm, a, _| change(vm, a, |_| false)), ("flipBit", |vm, a, _| change(vm, a, |b| !b)),
        ("getLowestSetBit", |vm, a, _| { let x = int(vm, a[0])?; i(x.m.iter().position(|w| *w != 0).map_or(-1, |k| (k * 32) as i32 + x.m[k].trailing_zeros() as i32)) }), ("bitLength", |vm, a, _| i(int(vm, a[0])?.bits() as i32)),
        ("bitCount", |vm, a, _| { let x = int(vm, a[0])?; let m = if x.neg { sub(&x.m, &[1]) } else { x.m }; i(m.iter().map(|w| w.count_ones() as i32).sum()) }),
        ("compareTo", |vm, a, _| { let (x, y) = two(vm, a)?; i(x.cmp(&y) as i32) }), ("equals", |vm, a, _| { let x = int(vm, a[0])?; z(a[1] != 0 && matches!(vm.d(r(a[1])), Data::Any(d) if d.downcast_ref::<Int>() == Some(&x))) }), ("hashCode()", |vm, a, _| i(int(vm, a[0])?.hash())),
        ("toString()", |vm, a, _| { let s = int(vm, a[0])?.text(10); o(vm.str(&s)) }), ("toString", |vm, a, _| { let n = a[1] as i32; let s = int(vm, a[0])?.text(if (2..=36).contains(&n) { n as u32 } else { 10 }); o(vm.str(&s)) }), ("toByteArray", |vm, a, _| { let b = int(vm, a[0])?.bytes(); o(vm.new_bytes(&b)) }),
        ("intValue", |vm, a, _| i(int(vm, a[0])?.long() as i32)), ("longValue", |vm, a, _| l(int(vm, a[0])?.long())), ("doubleValue", |vm, a, _| db(int(vm, a[0])?.f())), ("floatValue", |vm, a, _| fl(int(vm, a[0])?.f32())), ("shortValue", |vm, a, _| i(int(vm, a[0])?.long() as i16 as i32)), ("byteValue", |vm, a, _| i(int(vm, a[0])?.long() as i8 as i32)),
        ("longValueExact", |vm, a, _| exact(vm, a, 64, "long")), ("intValueExact", |vm, a, _| exact(vm, a, 32, "int")), ("shortValueExact", |vm, a, _| exact(vm, a, 16, "short")), ("byteValueExact", |vm, a, _| exact(vm, a, 8, "byte")),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    fn n(s: &str) -> Int { Int::parse(s, 10).unwrap() }
    #[test] fn arithmetic() {
        let (a, b) = (n("123456789012345678901234567890123456789"), n("-987654321098765432109876543210"));
        assert_eq!(a.mul(&b).text(10), "-121932631137021795226185032733744855963362292333223746380111126352690");
        let (q, m) = a.div(&b);
        assert_eq!(q.mul(&b).add(&m), a);
        assert_eq!((q.text(10), m.text(10)), ("-124999998".into(), "850308642085030864208626543209".into()));
        assert_eq!(Int::from(2).pow(200).text(16), format!("1{}", "0".repeat(50)));
        assert_eq!(n("-5").right(1).text(10), "-3");
        for s in ["0", "-1", "127", "128", "-128", "-129", "255", "256", "4294967295", "4294967296", "-4294967296"] { assert_eq!(Int::signed(&n(s).bytes()), n(s), "{s}"); assert_eq!(n(s).text(10), s) }
        assert_eq!(n("1000000007").pow_mod(&n("123456789"), &n("998244353")), Int::from({ let mut r = 1u128; let (mut b, mut e) = (1000000007u128 % 998244353, 123456789); while e > 0 { if e & 1 == 1 { r = r * b % 998244353 } b = b * b % 998244353; e >>= 1 } r as i128 }));
        assert!(n("170141183460469231731687303715884105727").is_prime(16) && !n("170141183460469231731687303715884105729").is_prime(16));
        assert_eq!(n("-170141183460469231731687303715884105728").small(), Some(i128::MIN));
        assert_eq!(n("170141183460469231731687303715884105728").small(), None);
    }
    /// Division has a step that is needed once in four thousand million times: numbers that make it happen.
    #[test] fn division_when_the_guess_is_wrong() {
        for (a, b) in [(vec![0, 0, 0x8000_0000, 0x7fff_ffff], vec![1, 0, 0x8000_0000]), (vec![3, 0, 0x8000_0000], vec![1, 0, 0x2000_0000]), (vec![0, 0xffff_fffe, 0x8000_0000], vec![0xffff_ffff, 0x8000_0000]), (vec![u32::MAX; 7], vec![u32::MAX, 0, u32::MAX])] {
            let (q, r) = div(&a, &b);
            assert!(cmp(&r, &b).is_lt());
            let mut a = a; trim(&mut a);
            assert_eq!({ let mut v = add(&mul(&q, &b), &r); trim(&mut v); v }, a);
        }
        let mut x = 1u32;
        let mut next = || { x ^= x << 13; x ^= x >> 17; x ^= x << 5; match x % 5 { 0 => 0, 1 => u32::MAX, _ => x } };
        for k in 0..3000 { let a = Int::new(false, (0..k % 9 + 1).map(|_| next()).collect()); let b = Int::new(k % 2 == 0, (0..k % 5 + 1).map(|_| next()).collect()); if b.m.is_empty() { continue } let (q, r) = a.div(&b); assert_eq!(q.mul(&b).add(&r), a); assert!(cmp(&r.m, &b.m).is_lt()) }
    }
}
