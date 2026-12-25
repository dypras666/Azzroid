//! Digests, the authentication codes made from them, and random numbers. SHA-1, SHA-256, SHA-384 and SHA-512 are ring's; MD5 and SHA-224,
//! which ring does not have, are here.
use ring::digest;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Kind { Md5, Sha1, Sha224, Sha256, Sha384, Sha512 }
impl Kind {
    pub fn of(n: i32) -> Option<Kind> { [Kind::Md5, Kind::Sha1, Kind::Sha224, Kind::Sha256, Kind::Sha384, Kind::Sha512].get(usize::try_from(n).ok()?).copied() }
    /// How many bytes are hashed at once: HMAC needs it.
    fn block(self) -> usize { match self { Kind::Sha384 | Kind::Sha512 => 128, _ => 64 } }
    pub fn len(self) -> usize { match self { Kind::Md5 => 16, Kind::Sha1 => 20, Kind::Sha224 => 28, Kind::Sha256 => 32, Kind::Sha384 => 48, Kind::Sha512 => 64 } }
}

/// What has been hashed so far with an algorithm of 64-byte blocks and 32-bit words.
#[derive(Clone)]
struct Blocks { h: [u32; 8], buf: [u8; 64], n: u64, md5: bool }
impl Blocks {
    fn step(h: &mut [u32; 8], b: &[u8], md5: bool) { if md5 { md5_block(h, b) } else { sha256_block(h, b) } }
    fn update(&mut self, mut b: &[u8]) {
        let at = (self.n % 64) as usize;
        self.n = self.n.wrapping_add(b.len() as u64);
        if at > 0 {
            let k = (64 - at).min(b.len());
            self.buf[at..at + k].copy_from_slice(&b[..k]);
            if at + k < 64 { return }
            Self::step(&mut self.h, &self.buf, self.md5);
            b = &b[k..];
        }
        let mut c = b.chunks_exact(64);
        for x in &mut c { Self::step(&mut self.h, x, self.md5) }
        self.buf[..c.remainder().len()].copy_from_slice(c.remainder());
    }
    fn finish(mut self) -> Vec<u8> {
        let bits = self.n.wrapping_mul(8);
        let mut pad = vec![0x80];
        while (self.n as usize % 64 + pad.len()) % 64 != 56 { pad.push(0) }
        pad.extend(if self.md5 { bits.to_le_bytes() } else { bits.to_be_bytes() });
        self.update(&pad);
        if self.md5 { self.h[..4].iter().flat_map(|x| x.to_le_bytes()).collect() } else { self.h[..7].iter().flat_map(|x| x.to_be_bytes()).collect() }
    }
}

#[derive(Clone)]
enum State { Ring(digest::Context), Own(Blocks) }
#[derive(Clone)]
pub struct Hash { pub kind: Kind, s: State }
impl Hash {
    pub fn new(kind: Kind) -> Hash {
        let own = |h, md5| State::Own(Blocks { h, buf: [0; 64], n: 0, md5 });
        Hash { kind, s: match kind {
            Kind::Md5 => own([0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476, 0, 0, 0, 0], true),
            Kind::Sha224 => own([0xc1059ed8, 0x367cd507, 0x3070dd17, 0xf70e5939, 0xffc00b31, 0x68581511, 0x64f98fa7, 0xbefa4fa4], false),
            Kind::Sha1 => State::Ring(digest::Context::new(&digest::SHA1_FOR_LEGACY_USE_ONLY)),
            Kind::Sha256 => State::Ring(digest::Context::new(&digest::SHA256)),
            Kind::Sha384 => State::Ring(digest::Context::new(&digest::SHA384)),
            Kind::Sha512 => State::Ring(digest::Context::new(&digest::SHA512)),
        } }
    }
    pub fn update(&mut self, b: &[u8]) { match &mut self.s { State::Ring(c) => c.update(b), State::Own(c) => c.update(b) } }
    pub fn finish(self) -> Vec<u8> { match self.s { State::Ring(c) => c.finish().as_ref().to_vec(), State::Own(c) => c.finish() } }
}
pub fn digest(kind: Kind, b: &[u8]) -> Vec<u8> { let mut h = Hash::new(kind); h.update(b); h.finish() }

/// HMAC (RFC 2104). A finished one is ready for the next message with the same key.
#[derive(Clone)]
pub struct Hmac { inner: Hash, outer: Hash, now: Hash }
impl Hmac {
    pub fn new(kind: Kind, key: &[u8]) -> Hmac {
        let mut k = if key.len() > kind.block() { digest(kind, key) } else { key.to_vec() };
        k.resize(kind.block(), 0);
        let with = |x: u8| { let mut h = Hash::new(kind); h.update(&k.iter().map(|b| b ^ x).collect::<Vec<u8>>()); h };
        let (inner, outer) = (with(0x36), with(0x5c));
        Hmac { now: inner.clone(), inner, outer }
    }
    pub fn update(&mut self, b: &[u8]) { self.now.update(b) }
    pub fn finish(&mut self) -> Vec<u8> { let i = std::mem::replace(&mut self.now, self.inner.clone()).finish(); let mut o = self.outer.clone(); o.update(&i); o.finish() }
    pub fn reset(&mut self) { self.now = self.inner.clone() }
}

/// Fill `b` from the system's random numbers.
pub fn random(b: &mut [u8]) {
    use ring::rand::SecureRandom;
    // The kernel gives as many as anybody wants. Going on with numbers that can be guessed would be worse than ending.
    if ring::rand::SystemRandom::new().fill(b).is_err() { eprintln!("azzroid: the system gives no random numbers"); std::process::abort() }
}

fn md5_block(h: &mut [u32; 8], b: &[u8]) {
    const S: [[u32; 4]; 4] = [[7, 12, 17, 22], [5, 9, 14, 20], [4, 11, 16, 23], [6, 10, 15, 21]];
    static K: std::sync::OnceLock<[u32; 64]> = std::sync::OnceLock::new();
    let k = K.get_or_init(|| std::array::from_fn(|i| (((i + 1) as f64).sin().abs() * 4294967296.0) as u32));
    let w: [u32; 16] = std::array::from_fn(|i| u32::from_le_bytes([b[i * 4], b[i * 4 + 1], b[i * 4 + 2], b[i * 4 + 3]]));
    let [mut a, mut b, mut c, mut d, ..] = *h;
    for i in 0..64 {
        let (f, g) = match i / 16 { 0 => (b & c | !b & d, i), 1 => (d & b | !d & c, (5 * i + 1) % 16), 2 => (b ^ c ^ d, (3 * i + 5) % 16), _ => (c ^ (b | !d), 7 * i % 16) };
        let t = d; d = c; c = b;
        b = b.wrapping_add(a.wrapping_add(f).wrapping_add(k[i]).wrapping_add(w[g]).rotate_left(S[i / 16][i % 4]));
        a = t;
    }
    for (x, y) in h.iter_mut().zip([a, b, c, d]) { *x = x.wrapping_add(y) }
}
fn sha256_block(h: &mut [u32; 8], b: &[u8]) {
    // The constants are the first 32 bits of the fractional parts of the cube roots of the first primes.
    static K: std::sync::OnceLock<[u32; 64]> = std::sync::OnceLock::new();
    let k = K.get_or_init(|| { let mut p = (2u32..).filter(|n| (2..*n).all(|d| n % d != 0)); std::array::from_fn(|_| { let x = (p.next().unwrap() as f64).cbrt(); ((x - x.floor()) * 4294967296.0) as u32 }) });
    let mut w = [0u32; 64];
    for i in 0..16 { w[i] = u32::from_be_bytes([b[i * 4], b[i * 4 + 1], b[i * 4 + 2], b[i * 4 + 3]]) }
    for i in 16..64 { let (a, b) = (w[i - 15], w[i - 2]); w[i] = w[i - 16].wrapping_add(a.rotate_right(7) ^ a.rotate_right(18) ^ a >> 3).wrapping_add(w[i - 7]).wrapping_add(b.rotate_right(17) ^ b.rotate_right(19) ^ b >> 10) }
    let mut v = *h;
    for i in 0..64 {
        let t1 = v[7].wrapping_add(v[4].rotate_right(6) ^ v[4].rotate_right(11) ^ v[4].rotate_right(25)).wrapping_add(v[4] & v[5] ^ !v[4] & v[6]).wrapping_add(k[i]).wrapping_add(w[i]);
        let t2 = (v[0].rotate_right(2) ^ v[0].rotate_right(13) ^ v[0].rotate_right(22)).wrapping_add(v[0] & v[1] ^ v[0] & v[2] ^ v[1] & v[2]);
        v.rotate_right(1);
        v[4] = v[4].wrapping_add(t1);
        v[0] = t1.wrapping_add(t2);
    }
    for (x, y) in h.iter_mut().zip(v) { *x = x.wrapping_add(y) }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn hex(b: &[u8]) -> String { b.iter().map(|x| format!("{x:02x}")).collect() }
    #[test] fn known_answers() {
        for (k, abc) in [
            (Kind::Md5, "900150983cd24fb0d6963f7d28e17f72"),
            (Kind::Sha1, "a9993e364706816aba3e25717850c26c9cd0d89d"),
            (Kind::Sha224, "23097d223405d8228642a477bda255b32aadbce4bda0b3f7e36c9da7"),
            (Kind::Sha256, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"),
            (Kind::Sha384, "cb00753f45a35e8bb5a03d699ac65007272c32ab0eded1631a8b605a43ff5bed8086072ba1e7cc2358baeca134c825a7"),
            (Kind::Sha512, "ddaf35a193617abacc417349ae20413112e6fa4e89a97ea20a9eeee64b55d39a2192992a274fc1a836ba3c23a3feebbd454d4423643ce80e2a9ac94fa54ca49f"),
        ] { assert_eq!(hex(&digest(k, b"abc")), abc); assert_eq!(digest(k, b"").len(), k.len()) }
    }
    #[test] fn pieces_make_the_same_digest() {
        let all: Vec<u8> = (0..1000u32).map(|x| (x * 7 % 251) as u8).collect();
        for k in 0..6 {
            let k = Kind::of(k).unwrap();
            for n in [0, 1, 55, 56, 57, 63, 64, 65, 119, 120, 127, 128, 129, 1000] {
                for step in [1, 3, 64, 100] { let mut h = Hash::new(k); for c in all[..n].chunks(step) { h.update(c) } assert_eq!(h.finish(), digest(k, &all[..n]), "{k:?} {n} {step}") }
            }
        }
        assert!(Kind::of(6).is_none() && Kind::of(-1).is_none());
    }
    #[test] fn codes_of_rfc_2202_and_4231() {
        let mac = |k, key: &[u8], m: &[u8]| { let mut h = Hmac::new(k, key); h.update(m); let a = h.finish(); h.update(m); assert_eq!(a, h.finish()); hex(&a) };
        let q = b"what do ya want for nothing?";
        assert_eq!(mac(Kind::Md5, b"Jefe", q), "750c783e6ab0b503eaa86e310a5db738");
        assert_eq!(mac(Kind::Sha1, b"Jefe", q), "effcdf6ae5eb2fa2d27416d5f184df9c259a7c79");
        assert_eq!(mac(Kind::Sha224, b"Jefe", q), "a30e01098bc6dbbf45690f3a7e9e6d0f8bbea2a39e6148008fd05e44");
        assert_eq!(mac(Kind::Sha256, b"Jefe", q), "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843");
        // A key that is longer than a block.
        assert_eq!(mac(Kind::Sha256, &[0xaa; 131], b"Test Using Larger Than Block-Size Key - Hash Key First"), "60e431591ee0b67f0d8a26aacbf5b77f8e0bc6213728c5140546040f0ee37f54");
        assert_eq!(mac(Kind::Sha512, b"Jefe", q), "164b7a7bfcf819e2e395fbe73b56e0a387bd64222e831fd610270cd7ea2505549758bf75c05a994a6d034f65f8f0e6fdcaeab1a34d4a6b4b636e070a38bce737");
    }
}
