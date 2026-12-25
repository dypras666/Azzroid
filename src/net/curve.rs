//! Elliptic curves over prime fields (SEC 1). TLS and the usual signatures are ring's work: it is quicker, and nobody learns
//! a key from the time that it takes. This is for what ring does not offer: checking signatures with other digests or on other
//! curves, where nothing is secret, and the public half of a private key that came without it.
use super::der::{self, Der};
use crate::rt::big::{Int, Mont};

/// The curves that Android knows. On all of them a = p - 3, and the cofactor is 1.
pub struct Curve { pub oid: &'static str, pub name: &'static str, p: &'static str, b: &'static str, x: &'static str, y: &'static str, n: &'static str }
pub const CURVES: [Curve; 4] = [
    Curve {
        oid: "1.3.132.0.33", name: "secp224r1", p: "ffffffffffffffffffffffffffffffff000000000000000000000001", b: "b4050a850c04b3abf54132565044b0b7d7bfd8ba270b39432355ffb4",
        x: "b70e0cbd6bb4bf7f321390b94a03c1d356c21122343280d6115c1d21", y: "bd376388b5f723fb4c22dfe6cd4375a05a07476444d5819985007e34", n: "ffffffffffffffffffffffffffff16a2e0b8f03e13dd29455c5c2a3d",
    },
    Curve {
        oid: "1.2.840.10045.3.1.7", name: "secp256r1", p: "ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", b: "5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b",
        x: "6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296", y: "4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5", n: "ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551",
    },
    Curve {
        oid: "1.3.132.0.34", name: "secp384r1", p: "fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffeffffffff0000000000000000ffffffff", b: "b3312fa7e23ee7e4988e056be3f82d19181d9c6efe8141120314088f5013875ac656398d8a2ed19d2a85c8edd3ec2aef",
        x: "aa87ca22be8b05378eb1c71ef320ad746e1d3b628ba79b9859f741e082542a385502f25dbf55296c3a545e3872760ab7", y: "3617de4a96262c6f5d9e98bf9292dc29f8f41dbd289a147ce9da3113b5f0b8c00a60b1ce1d7e819d7a431d7c90ea0e5f", n: "ffffffffffffffffffffffffffffffffffffffffffffffffc7634d81f4372ddf581a0db248b0a77aecec196accc52973",
    },
    Curve {
        oid: "1.3.132.0.35", name: "secp521r1", p: "1ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
        b: "51953eb9618e1c9a1f929a21a0b68540eea2da725b99b315f3b8b489918ef109e156193951ec7e937b1652c0bd3bb1bf073573df883d2c34f1ef451fd46b503f00",
        x: "c6858e06b70404e9cd9e3ecb662395b4429c648139053fb521f828af606b4d3dbaa14b5e77efe75928fe1dc127a2ffa8de3348b3c1856a429bf97e7e31c2e5bd66",
        y: "11839296a789a3bc0045c8a5fb42c7d1bd998f54449579b446817afbd17273e662c97ee72995ef42640c550b9013fad0761353c7086a272c24088be94769fd16650",
        n: "1fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffa51868783bf2f966b7fcc0148f709a5d03bb5c9b8899c47aebb6fb71e91386409",
    },
];
fn int(s: &str) -> Int { Int::parse(s, 16).unwrap_or_default() }

/// X/Z², Y/Z³; nothing is the point at infinity.
type Point = Option<[Vec<u32>; 3]>;
struct Field<'a> { m: Mont<'a>, a: Vec<u32>, b: Vec<u32> }
impl Field<'_> {
    fn zero(&self, v: &[u32]) -> bool { v.iter().all(|x| *x == 0) }
    fn double(&self, p: &Point) -> Point {
        let (m, [x, y, z]) = (&self.m, p.as_ref()?);
        if self.zero(y) { return None }
        let yy = m.mul(y, y);
        let s = { let t = m.mul(x, &yy); let t = m.add(&t, &t); m.add(&t, &t) };
        let zz = m.mul(z, z);
        let t = { let xx = m.mul(x, x); let az = m.mul(&self.a, &m.mul(&zz, &zz)); m.add(&m.add(&m.add(&xx, &xx), &xx), &az) };
        let x3 = m.sub(&m.sub(&m.mul(&t, &t), &s), &s);
        let y4 = { let v = m.mul(&yy, &yy); let v = m.add(&v, &v); let v = m.add(&v, &v); m.add(&v, &v) };
        let y3 = m.sub(&m.mul(&t, &m.sub(&s, &x3)), &y4);
        let z3 = { let v = m.mul(y, z); m.add(&v, &v) };
        Some([x3, y3, z3])
    }
    fn add(&self, p: &Point, q: &Point) -> Point {
        let (Some([x1, y1, z1]), Some([x2, y2, z2])) = (p, q) else { return p.clone().or_else(|| q.clone()) };
        let m = &self.m;
        let (z11, z22) = (m.mul(z1, z1), m.mul(z2, z2));
        let (u1, u2, s1, s2) = (m.mul(x1, &z22), m.mul(x2, &z11), m.mul(y1, &m.mul(&z22, z2)), m.mul(y2, &m.mul(&z11, z1)));
        let (h, r) = (m.sub(&u2, &u1), m.sub(&s2, &s1));
        if self.zero(&h) { return if self.zero(&r) { self.double(p) } else { None } }
        let hh = m.mul(&h, &h);
        let (hhh, v) = (m.mul(&hh, &h), m.mul(&u1, &hh));
        let x3 = m.sub(&m.sub(&m.sub(&m.mul(&r, &r), &hhh), &v), &v);
        let y3 = m.sub(&m.mul(&r, &m.sub(&v, &x3)), &m.mul(&s1, &hhh));
        Some([x3, y3, m.mul(&h, &m.mul(z1, z2))])
    }
    /// a * p + b * q
    fn sum(&self, a: &Int, p: &Point, b: &Int, q: &Point) -> Point {
        let both = self.add(p, q);
        (0..a.bits().max(b.bits())).rev().fold(None, |r, i| { let r = self.double(&r); match (a.bit(i), b.bit(i)) { (true, true) => self.add(&r, &both), (true, false) => self.add(&r, p), (false, true) => self.add(&r, q), _ => r } })
    }
    fn on(&self, x: &[u32], y: &[u32]) -> bool { let m = &self.m; m.mul(y, y) == m.add(&m.mul(&m.add(&m.mul(x, x), &self.a), x), &self.b) }
    fn leave(&self, p: &Point, n: &Int) -> Option<(Int, Int)> {
        let (m, [x, y, z]) = (&self.m, p.as_ref()?);
        let i = m.enter(&m.leave(z).inverse(n)?);
        let ii = m.mul(&i, &i);
        Some((m.leave(&m.mul(x, &ii)), m.leave(&m.mul(y, &m.mul(&ii, &i)))))
    }
}
impl Curve {
    pub fn find(oid: &str) -> Option<&'static Curve> { CURVES.iter().find(|c| c.oid == oid) }
    /// How many bytes a coordinate has.
    pub fn size(&self) -> usize { int(self.p).bits().div_ceil(8) }
    /// p, a, b, the two coordinates of the generator, and its order.
    pub fn numbers(&self) -> [Vec<u8>; 6] { let p = int(self.p); [p.size(), p.sub(&Int::from(3)).size(), int(self.b).size(), int(self.x).size(), int(self.y).size(), int(self.n).size()] }
    fn with<T>(&self, f: impl FnOnce(&Field, &Int) -> T) -> T { let p = int(self.p); let m = Mont::of(&p); let (a, b) = (m.enter(&p.sub(&Int::from(3))), m.enter(&int(self.b))); f(&Field { m, a, b }, &p) }
    fn at(f: &Field, x: &Int, y: &Int) -> Point { Some([f.m.enter(x), f.m.enter(y), f.m.enter(&Int::from(1))]) }
    /// The coordinates of a point as it is written, if it is one of this curve.
    pub fn point(&self, b: &[u8]) -> Option<(Int, Int)> {
        let n = self.size();
        let (x, y) = match b { [4, v @ ..] if v.len() == 2 * n => (Int::unsigned(&v[..n]), Some(Int::unsigned(&v[n..]))), [2 | 3, v @ ..] if v.len() == n => (Int::unsigned(v), None), _ => return None };
        self.with(|f, p| {
            if x.cmp(p).is_ge() || y.as_ref().is_some_and(|y| y.cmp(p).is_ge()) { return None }
            let m = &f.m;
            let y = match y { Some(y) => y, None => {
                // A root of v is v^((p + 1) / 4) when p is 3 modulo 4, which is so for all but secp224r1.
                if !p.bit(1) { return None }
                let ex = m.enter(&x);
                let v = m.leave(&m.add(&m.mul(&m.add(&m.mul(&ex, &ex), &f.a), &ex), &f.b));
                let y = v.pow_mod(&p.add(&Int::from(1)).right(2), p);
                if y.bit(0) == (b[0] == 3) { y } else { p.sub(&y) }
            } };
            f.on(&m.enter(&x), &m.enter(&y)).then_some((x, y))
        })
    }
    pub fn write(&self, x: &Int, y: &Int) -> Vec<u8> { let n = self.size(); let mut v = vec![4]; for i in [x, y] { let b = i.size(); v.extend(vec![0; n.saturating_sub(b.len())]); v.extend(b) } v }
    /// The point that belongs to a secret number.
    pub fn public(&self, secret: &[u8]) -> Option<Vec<u8>> {
        let d = Int::unsigned(secret);
        if d.bits() == 0 || d.cmp(&int(self.n)).is_ge() { return None }
        let (x, y) = self.with(|f, p| { let g = Curve::at(f, &int(self.x), &int(self.y)); f.leave(&f.sum(&d, &g, &Int::from(0), &None), p) })?;
        Some(self.write(&x, &y))
    }
    /// Is this the signature (ECDSA, as DER) of something with this digest?
    pub fn signed(&self, point: &[u8], digest: &[u8], signature: &[u8]) -> bool { self.fits(point, digest, signature).unwrap_or(false) }
    fn fits(&self, point: &[u8], digest: &[u8], signature: &[u8]) -> Option<bool> {
        let (mut d, n) = (Der::new(signature), int(self.n));
        let mut s = d.enter(der::SEQ)?;
        let (r, w) = (Int::unsigned(s.natural()?), Int::unsigned(s.natural()?));
        if !d.done() || !s.done() || [&r, &w].iter().any(|v| v.bits() == 0 || v.cmp(&n).is_ge()) { return None }
        let (x, y) = self.point(point)?;
        // Of a longer digest only as many bits count as the order has.
        let z = Int::unsigned(digest).right((digest.len() * 8).saturating_sub(n.bits()));
        let w = w.inverse(&n)?;
        let (u, v) = (z.mul(&w).rem(&n), r.mul(&w).rem(&n));
        let (x, _) = self.with(|f, p| f.leave(&f.sum(&u, &Curve::at(f, &int(self.x), &int(self.y)), &v, &Curve::at(f, &x, &y)), p))?;
        Some(x.rem(&n) == r)
    }
    /// The two numbers of a signature. Unlike ring this takes a little longer or shorter depending on the numbers, so it is only for what ring cannot do.
    pub fn sign(&self, secret: &[u8], digest: &[u8]) -> Option<(Vec<u8>, Vec<u8>)> {
        let (n, one) = (int(self.n), Int::from(1));
        let z = Int::unsigned(digest).right((digest.len() * 8).saturating_sub(n.bits()));
        loop {
            // Eight bytes more than needed, so that every number is as likely as another.
            let mut b = vec![0; self.size() + 8];
            crate::hash::random(&mut b);
            let k = Int::unsigned(&b).rem(&n.sub(&one)).add(&one);
            let r = self.point(&self.public(&k.size())?)?.0.rem(&n);
            let s = k.inverse(&n)?.mul(&z.add(&r.mul(&Int::unsigned(secret)))).rem(&n);
            if r.bits() > 0 && s.bits() > 0 { return Some((r.size(), s.size())) }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    /// The generator is on the curve, and as many steps as its order lead to nothing: then all the numbers are right.
    #[test] fn curves_are_right() {
        for c in &CURVES {
            let (g, n) = (c.write(&int(c.x), &int(c.y)), int(c.n));
            assert!(c.point(&g).is_some(), "{}", c.name);
            c.with(|f, _| { let g = Curve::at(f, &int(c.x), &int(c.y)); assert!(f.sum(&n, &g, &Int::from(0), &None).is_none(), "{}", c.name) });
            assert_eq!(c.public(&[1]).unwrap(), g);
            // n - 1 is the generator with the other y.
            let last = c.public(&n.sub(&Int::from(1)).size()).unwrap();
            assert_eq!(c.point(&last).unwrap(), (int(c.x), int(c.p).sub(&int(c.y))));
            assert!(c.public(&n.size()).is_none() && c.public(&[]).is_none() && c.public(&[0]).is_none());
            if c.name != "secp224r1" { let mut short = vec![2 + int(c.y).bit(0) as u8]; short.extend(&g[1..1 + c.size()]); assert_eq!(c.point(&short), c.point(&g)) }
            let mut off = g.clone(); *off.last_mut().unwrap() ^= 1;
            assert!(c.point(&off).is_none());
        }
    }
    /// What ring signs is right here too, and nothing else is.
    #[test] fn same_as_ring() {
        use ring::{rand::SystemRandom, signature::*};
        let rng = SystemRandom::new();
        for (alg, oid, hash) in [(&ECDSA_P256_SHA256_ASN1_SIGNING, "1.2.840.10045.3.1.7", &ring::digest::SHA256), (&ECDSA_P384_SHA384_ASN1_SIGNING, "1.3.132.0.34", &ring::digest::SHA384)] {
            let c = Curve::find(oid).unwrap();
            for i in 0..4 {
                let p = EcdsaKeyPair::generate_pkcs8(alg, &rng).unwrap();
                let k = EcdsaKeyPair::from_pkcs8(alg, p.as_ref(), &rng).unwrap();
                let der::Private::Ec { secret, point, .. } = der::private(p.as_ref()).unwrap() else { panic!() };
                assert_eq!(c.public(secret).unwrap(), k.public_key().as_ref());
                assert_eq!(point.unwrap(), k.public_key().as_ref());
                let m = vec![i; 50];
                let (s, h) = (k.sign(&rng, &m).unwrap(), ring::digest::digest(hash, &m));
                assert!(c.signed(k.public_key().as_ref(), h.as_ref(), s.as_ref()));
                let mut wrong = s.as_ref().to_vec(); *wrong.last_mut().unwrap() ^= 1;
                assert!(!c.signed(k.public_key().as_ref(), h.as_ref(), &wrong));
                assert!(!c.signed(k.public_key().as_ref(), &h.as_ref()[1..], s.as_ref()));
            }
        }
    }
    #[test] fn no_signature_at_all() {
        let c = &CURVES[1];
        let k = c.public(&[7]).unwrap();
        for s in [&[][..], &[0x30, 0], &[0x30, 6, 2, 1, 0, 2, 1, 0], &[0x30, 6, 2, 1, 1, 2, 1, 0], &[0x30, 6, 2, 1, 1, 2, 1, 1, 0], &[0x30, 3, 2, 1, 1], &[0x30, 6, 2, 1, 0xff, 2, 1, 1]] { assert!(!c.signed(&k, &[1; 32], s)) }
        assert!(!c.signed(&[4; 65], &[1; 32], &[0x30, 6, 2, 1, 1, 2, 1, 1]));
        assert!(!c.signed(&[], &[], &[0x30, 6, 2, 1, 1, 2, 1, 1]));
    }
}
