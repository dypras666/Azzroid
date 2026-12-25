//! Certificates and keys, for `azz.X509` in the Java library: what they say, whether a signature fits, and whether a chain of
//! certificates can be trusted. How they are written is the matter of `der`.
use super::curve::{Curve, CURVES};
use super::der::{self, *};
use crate::hash::{digest, Kind};
use crate::heap::*;
use crate::rt::big::Int;
use crate::rt::*;
use crate::vm::*;
use rustls_pki_types::{alg_id, AlgorithmIdentifier, CertificateDer, InvalidSignature, SignatureVerificationAlgorithm, TrustAnchor, UnixTime};
use std::borrow::Cow;
use std::rc::Rc;
use std::sync::{Arc, OnceLock};
use std::time::Duration;

/// The certificates of the authorities that Mozilla trusts, in the order of `webpki_roots::TLS_SERVER_ROOTS`; see tools/roots.py.
pub fn roots() -> &'static [&'static [u8]] {
    static ALL: OnceLock<Vec<&'static [u8]>> = OnceLock::new();
    ALL.get_or_init(|| { let (mut d, mut v) = (Der::new(include_bytes!("../../assets/roots.der")), vec![]); while let Some(i) = d.take(SEQ) { v.push(d.whole(i)) } v })
}

// ---- signatures --------------------------------------------------------------------------

/// How a digest becomes a signature. RSA-PSS has a digest of its own for the mask, and a salt.
#[derive(Clone, Copy, PartialEq, Debug)]
pub enum How { Pkcs1, Pss(Kind, usize), Ecdsa, Ed25519 }
const DIGESTS: [(Kind, &str); 6] = [(Kind::Md5, "1.2.840.113549.2.5"), (Kind::Sha1, "1.3.14.3.2.26"), (Kind::Sha224, "2.16.840.1.101.3.4.2.4"), (Kind::Sha256, "2.16.840.1.101.3.4.2.1"), (Kind::Sha384, "2.16.840.1.101.3.4.2.2"), (Kind::Sha512, "2.16.840.1.101.3.4.2.3")];

/// What the algorithm of a certificate's signature stands for.
pub fn scheme(algorithm: &[u8]) -> Option<(How, Kind)> {
    let (oid, params) = algorithm_of(algorithm)?;
    let (family, last) = oid.rsplit_once('.')?;
    Some(match (family, last) {
        ("1.2.840.113549.1.1", "10") => {
            let mut p = Der::new(params?);
            let mut s = p.enter(SEQ)?;
            let (mut hash, mut mask, mut salt) = (Kind::Sha1, Kind::Sha1, 20);
            let kind = |a: &[u8]| { let (o, _) = algorithm_of(a)?; DIGESTS.iter().find(|d| d.1 == o).map(|d| d.0) };
            if s.tag() == Some(0xa0) { hash = kind(s.get(0xa0)?)? }
            if s.tag() == Some(0xa1) { let mut m = s.enter(0xa1)?.enter(SEQ)?; if oid_text(m.get(OID)?)? != "1.2.840.113549.1.1.8" { return None } mask = kind(m.rest())? }
            if s.tag() == Some(0xa2) { salt = s.enter(0xa2)?.small()? as usize }
            if s.tag() == Some(0xa3) && s.enter(0xa3)?.small()? != 1 { return None }
            if !s.done() { return None }
            (How::Pss(mask, salt), hash)
        }
        ("1.2.840.113549.1.1", n) => (How::Pkcs1, match n { "4" => Kind::Md5, "5" => Kind::Sha1, "14" => Kind::Sha224, "11" => Kind::Sha256, "12" => Kind::Sha384, "13" => Kind::Sha512, _ => return None }),
        ("1.2.840.10045.4", "1") => (How::Ecdsa, Kind::Sha1),
        ("1.2.840.10045.4.3", n) => (How::Ecdsa, match n { "1" => Kind::Sha224, "2" => Kind::Sha256, "3" => Kind::Sha384, "4" => Kind::Sha512, _ => return None }),
        ("1.3.101", "112") => (How::Ed25519, Kind::Sha512),
        _ => return None,
    })
}

/// The number of whole bytes of an RSA key, if it is one that can be used without waiting long.
fn width(n: &Int, e: &Int) -> Option<usize> { (n.bit(0) && (512..=16384).contains(&n.bits()) && e.bit(0) && (2..=64).contains(&e.bits())).then(|| n.bits().div_ceil(8)) }
/// A number as so many bytes.
fn wide(v: &Int, len: usize) -> Vec<u8> { let b = v.size(); let mut o = vec![0; len.saturating_sub(b.len())]; o.extend(b); o }
/// The public half of RSA: x^e modulo n.
pub fn rsa_public(n: &[u8], e: &[u8], x: &[u8]) -> Option<Vec<u8>> {
    let (n, e, x) = (Int::unsigned(n), Int::unsigned(e), Int::unsigned(x));
    let k = width(&n, &e)?;
    x.cmp(&n).is_lt().then(|| wide(&x.pow_mod(&e, &n), k))
}
/// The other half: x^d modulo n. Number and exponents are mixed with random ones, so that the time that it takes says
/// nothing about the key, and the result is tried, since a wrong one would give the key away.
pub fn rsa_secret(key: &[&[u8]], x: &[u8]) -> Option<Vec<u8>> {
    let v: Vec<Int> = key.iter().map(|b| Int::unsigned(b)).collect();
    let [n, e, _, p, q, dp, dq, qi] = &v[..] else { return None };
    let (k, x, one) = (width(n, e)?, Int::unsigned(x), Int::from(1));
    if x.cmp(n).is_ge() || p.mul(q) != *n { return None }
    let random = |len: usize| { let mut b = vec![0; len]; crate::hash::random(&mut b); Int::unsigned(&b) };
    let (r, undo) = (0..100).find_map(|_| { let r = random(k).rem(n); let i = r.inverse(n)?; Some((r, i)) })?;
    let y = x.mul(&r.pow_mod(e, n)).rem(n);
    let half = |p: &Int, d: &Int| y.pow_mod(&d.add(&random(8).mul(&p.sub(&one))), p);
    let (a, b) = (half(p, dp), half(q, dq));
    let m = b.add(&qi.mul(&a.sub(&b)).rem(p).mul(q)).mul(&undo).rem(n);
    (m.pow_mod(e, n) == x).then(|| wide(&m, k))
}

/// What PKCS #1 version 1.5 signs: the digest and which one it is, or without a digest the message itself.
fn info(hash: Option<Kind>, m: &[u8]) -> Vec<u8> {
    let Some(k) = hash else { return m.to_vec() };
    let o = DIGESTS.iter().find(|d| d.0 == k).and_then(|d| oid(d.1)).unwrap_or_default();
    item(SEQ, &[&item(SEQ, &[&item(OID, &[&o]), &item(NULL, &[])]), &item(OCTETS, &[&digest(k, m)])])
}
/// That, filled up to the width of the key.
fn padded(info: &[u8], k: usize) -> Option<Vec<u8>> { if info.len() + 11 > k { return None } let mut v = vec![0xff; k - info.len()]; v[0] = 0; v[1] = 1; *v.last_mut()? = 0; v.extend(info); Some(v) }
/// The mask of RFC 8017 (MGF1), laid over the bytes.
pub fn mask(kind: Kind, seed: &[u8], b: &mut [u8]) { for (i, c) in b.chunks_mut(kind.len()).enumerate() { let mut s = seed.to_vec(); s.extend((i as u32).to_be_bytes()); for (x, y) in c.iter_mut().zip(digest(kind, &s)) { *x ^= y } } }
/// The bits of `n` that a PSS block has: one less than the key.
fn pss_bits(n: &[u8]) -> usize { Int::unsigned(n).bits() - 1 }
fn pss_ok(block: &[u8], bits: usize, hash: Kind, mgf: Kind, salt: usize, m: &[u8]) -> bool {
    let (len, h) = (bits.div_ceil(8), digest(hash, m));
    let Some(b) = block.get(block.len().saturating_sub(len)..) else { return false };
    if block[..block.len() - b.len()].iter().any(|x| *x != 0) || b.len() < h.len() + salt + 2 || b[b.len() - 1] != 0xbc { return false }
    let (db, rest) = b.split_at(b.len() - h.len() - 1);
    let (mut db, top) = (db.to_vec(), 0xffu8 >> (8 * len - bits));
    if db[0] & !top != 0 { return false }
    mask(mgf, &rest[..h.len()], &mut db);
    db[0] &= top;
    let at = db.len() - salt - 1;
    if db[..at].iter().any(|x| *x != 0) || db[at] != 1 { return false }
    digest(hash, &[&[0; 8], &h[..], &db[at + 1..]].concat()) == rest[..h.len()]
}
fn pss_block(bits: usize, hash: Kind, mgf: Kind, salt: usize, m: &[u8]) -> Option<Vec<u8>> {
    let (len, h) = (bits.div_ceil(8), digest(hash, m));
    let at = len.checked_sub(h.len() + salt + 2)?;
    let mut db = vec![0; at];
    let mut s = vec![0; salt];
    crate::hash::random(&mut s);
    db.push(1);
    db.extend(&s);
    let h = digest(hash, &[&[0; 8], &h[..], &s].concat());
    mask(mgf, &h, &mut db);
    db[0] &= 0xff >> (8 * len - bits);
    db.extend(&h);
    db.push(0xbc);
    Some(db)
}

/// Is this the signature of the message by the owner of the key? Nothing if a key like this cannot sign in this way.
pub fn signed(spki: &[u8], how: How, hash: Option<Kind>, m: &[u8], s: &[u8]) -> Option<bool> { signed_by(&public(spki)?, how, hash, m, s) }
fn signed_by(key: &Public, how: How, hash: Option<Kind>, m: &[u8], s: &[u8]) -> Option<bool> {
    use ring::signature::*;
    match (key, how) {
        (Public::Rsa { n, e }, How::Pkcs1 | How::Pss(..)) => {
            let k = width(&Int::unsigned(n), &Int::unsigned(e))?;
            let block = if s.len() == k { rsa_public(n, e, s) } else { None };
            Some(block.is_some_and(|b| match how { How::Pss(mgf, salt) => hash.is_some_and(|h| pss_ok(&b, pss_bits(n), h, mgf, salt, m)), _ => padded(&info(hash, m), k).is_some_and(|x| x == b) }))
        }
        (Public::Ec { curve, point }, How::Ecdsa) => {
            let c = Curve::find(curve)?;
            let alg = match (c.name, hash) { ("secp256r1", Some(Kind::Sha256)) => &ECDSA_P256_SHA256_ASN1, ("secp256r1", Some(Kind::Sha384)) => &ECDSA_P256_SHA384_ASN1, ("secp384r1", Some(Kind::Sha256)) => &ECDSA_P384_SHA256_ASN1, ("secp384r1", Some(Kind::Sha384)) => &ECDSA_P384_SHA384_ASN1, _ => return Some(c.signed(point, &hash.map_or(m.to_vec(), |k| digest(k, m)), s)) };
            Some(UnparsedPublicKey::new(alg, point).verify(m, s).is_ok())
        }
        (Public::Other { algorithm, key }, How::Ed25519) if algorithm == der::ED25519 => Some(UnparsedPublicKey::new(&ED25519, key).verify(m, s).is_ok()),
        _ => None,
    }
}
/// Sign. Nothing if it cannot be done with this key.
pub fn sign(pkcs8: &[u8], how: How, hash: Option<Kind>, m: &[u8]) -> Option<Vec<u8>> {
    use ring::signature::*;
    let rng = ring::rand::SystemRandom::new();
    match (private(pkcs8)?, how) {
        (Private::Rsa(v), How::Pkcs1 | How::Pss(..)) => {
            let salted = |h: Kind| matches!(how, How::Pss(mgf, salt) if mgf == h && salt == h.len());
            let alg: Option<&'static dyn RsaEncoding> = match (hash, how) {
                (Some(Kind::Sha256), How::Pkcs1) => Some(&RSA_PKCS1_SHA256), (Some(Kind::Sha384), How::Pkcs1) => Some(&RSA_PKCS1_SHA384), (Some(Kind::Sha512), How::Pkcs1) => Some(&RSA_PKCS1_SHA512),
                (Some(Kind::Sha256), _) if salted(Kind::Sha256) => Some(&RSA_PSS_SHA256), (Some(Kind::Sha384), _) if salted(Kind::Sha384) => Some(&RSA_PSS_SHA384), (Some(Kind::Sha512), _) if salted(Kind::Sha512) => Some(&RSA_PSS_SHA512),
                _ => None,
            };
            if let (Some(alg), Ok(k)) = (alg, RsaKeyPair::from_pkcs8(pkcs8)) { let mut s = vec![0; k.public().modulus_len()]; return k.sign(alg, &rng, m, &mut s).ok().map(|_| s) }
            // Older digests and shorter keys, which ring refuses.
            let k = width(&Int::unsigned(v[0]), &Int::unsigned(v[1]))?;
            let block = match how { How::Pss(mgf, salt) => pss_block(pss_bits(v[0]), hash?, mgf, salt, m)?, _ => padded(&info(hash, m), k)? };
            rsa_secret(&v, &block)
        }
        (Private::Ec { curve, secret, point }, How::Ecdsa) => {
            let c = Curve::find(&curve)?;
            let alg = match (c.name, hash) { ("secp256r1", Some(Kind::Sha256)) => &ECDSA_P256_SHA256_ASN1_SIGNING, ("secp384r1", Some(Kind::Sha384)) => &ECDSA_P384_SHA384_ASN1_SIGNING, _ => { let (r, s) = c.sign(secret, &hash.map_or(m.to_vec(), |k| digest(k, m)))?; return Some(item(SEQ, &[&number(&r), &number(&s)])) } };
            let p = match point { Some(p) => p.to_vec(), None => c.public(secret)? };
            let k = EcdsaKeyPair::from_private_key_and_public_key(alg, &wide(&Int::unsigned(secret), c.size()), &p, &rng).ok()?;
            Some(k.sign(&rng, m).ok()?.as_ref().to_vec())
        }
        (Private::Other { algorithm }, How::Ed25519) if algorithm == der::ED25519 => Some(Ed25519KeyPair::from_pkcs8_maybe_unchecked(pkcs8).ok()?.sign(m).as_ref().to_vec()),
        _ => None,
    }
}

// ---- trust -------------------------------------------------------------------------------

/// Signatures in chains that `webpki` with ring cannot check.
#[derive(Debug)]
struct Also { key: AlgorithmIdentifier, algorithm: AlgorithmIdentifier, how: How, hash: Kind }
impl SignatureVerificationAlgorithm for Also {
    fn verify_signature(&self, key: &[u8], m: &[u8], s: &[u8]) -> Result<(), InvalidSignature> {
        let spki = item(SEQ, &[&item(SEQ, &[self.key.as_ref()]), &item(BITS, &[&[0], key])]);
        let k = public(&spki).ok_or(InvalidSignature)?;
        // As on Android, RSA keys have at least 1024 bits.
        if matches!(k, Public::Rsa { n, .. } if n.len() < 128) || signed_by(&k, self.how, Some(self.hash), m, s) != Some(true) { return Err(InvalidSignature) }
        Ok(())
    }
    fn public_key_alg_id(&self) -> AlgorithmIdentifier { self.key }
    fn signature_alg_id(&self) -> AlgorithmIdentifier { self.algorithm }
}
const fn also(key: AlgorithmIdentifier, algorithm: AlgorithmIdentifier, how: How, hash: Kind) -> Also { Also { key, algorithm, how, hash } }
static CURVED: [Also; 5] = [
    also(alg_id::ECDSA_P256, alg_id::ECDSA_SHA512, How::Ecdsa, Kind::Sha512), also(alg_id::ECDSA_P384, alg_id::ECDSA_SHA512, How::Ecdsa, Kind::Sha512),
    also(alg_id::ECDSA_P521, alg_id::ECDSA_SHA256, How::Ecdsa, Kind::Sha256), also(alg_id::ECDSA_P521, alg_id::ECDSA_SHA384, How::Ecdsa, Kind::Sha384), also(alg_id::ECDSA_P521, alg_id::ECDSA_SHA512, How::Ecdsa, Kind::Sha512),
];
/// Keys shorter than ring takes them: no public authority signs such a one, but an app's own may have.
static SHORT: [Also; 6] = [
    also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PKCS1_SHA256, How::Pkcs1, Kind::Sha256), also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PKCS1_SHA384, How::Pkcs1, Kind::Sha384), also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PKCS1_SHA512, How::Pkcs1, Kind::Sha512),
    also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PSS_SHA256, How::Pss(Kind::Sha256, 32), Kind::Sha256), also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PSS_SHA384, How::Pss(Kind::Sha384, 48), Kind::Sha384), also(alg_id::RSA_ENCRYPTION, alg_id::RSA_PSS_SHA512, How::Pss(Kind::Sha512, 64), Kind::Sha512),
];

/// Whom to trust: the certificates of authorities, and maybe keys of which one has to be in every chain.
#[derive(Default)]
pub struct Trust { pub certs: Vec<Cow<'static, [u8]>>, anchors: Vec<TrustAnchor<'static>>, /** Chains that end at this one need no pin. */ free: Vec<bool>, pub pins: Vec<[u8; 32]>, /** When the pins stop to count. */ pub until: Option<i64>, /** The app has added authorities of its own. */ own: bool }
#[derive(Debug, PartialEq)]
pub enum Fault { Unknown, Expired(i64), Early(i64), Pins, Other(String) }
impl Trust {
    pub fn add_system(&mut self, free: bool) { for (c, a) in roots().iter().zip(webpki_roots::TLS_SERVER_ROOTS) { self.certs.push(Cow::Borrowed(*c)); self.anchors.push(a.clone()); self.free.push(free) } }
    /// Another authority. False if this is no certificate.
    pub fn add(&mut self, der: Vec<u8>, free: bool) -> bool {
        if Cert::parse(&der).is_none() { return false }
        let Ok(a) = webpki::anchor_from_trusted_cert(&CertificateDer::from(&der[..])).map(|a| a.to_owned()) else { return false };
        self.certs.push(Cow::Owned(der)); self.anchors.push(a); self.free.push(free); self.own = true;
        true
    }
    pub fn system() -> Arc<Trust> { static T: OnceLock<Arc<Trust>> = OnceLock::new(); T.get_or_init(|| { let mut t = Trust::default(); t.add_system(false); Arc::new(t) }).clone() }
    /// Where among the certificates the one with this name and key is; both without the header of their sequence.
    pub fn find(&self, subject: &[u8], key: &[u8]) -> Option<usize> { self.anchors.iter().position(|a| a.subject.as_ref() == subject && a.subject_public_key_info.as_ref() == key) }
    pub fn of(&self, c: &Cert) -> Option<usize> { self.find(inside(c.part(&c.subject)), inside(c.part(&c.key))) }
    fn pinned(&self, keys: &[&[u8]], anchor: usize, now: i64) -> bool { self.pins.is_empty() || self.until.is_some_and(|t| now > t) || self.free[anchor] || keys.iter().any(|k| self.pins.iter().any(|p| p[..] == digest(Kind::Sha256, k)[..])) }

    /// Can this chain be trusted at this moment? The other side's certificate is the first one. Returns the certificates that lead
    /// from it to an authority, which comes last.
    pub fn check(&self, chain: &[Vec<u8>], server: bool, now: i64) -> Result<Vec<Vec<u8>>, Fault> {
        let first = chain.first().ok_or(Fault::Unknown)?;
        let leaf = Cert::parse(first).ok_or_else(|| Fault::Other("not a certificate".into()))?;
        // One that is itself trusted needs nobody to vouch for it.
        if let Some(i) = self.of(&leaf) { return if self.pinned(&[leaf.part(&leaf.key)], i, now) { Ok(vec![self.certs[i].to_vec()]) } else { Err(Fault::Pins) } }
        let ders: Vec<CertificateDer> = chain.iter().map(|c| CertificateDer::from(&c[..])).collect();
        let end = webpki::EndEntityCert::try_from(&ders[0]).map_err(fault)?;
        let at = |a: &TrustAnchor| self.find(a.subject.as_ref(), a.subject_public_key_info.as_ref());
        let usage = if server { webpki::KeyUsage::server_auth() } else { webpki::KeyUsage::client_auth() };
        let time = UnixTime::since_unix_epoch(Duration::from_millis(now.max(0) as u64));
        let fits = |p: &webpki::VerifiedPath| {
            // Only a key that is meant for it may sign certificates, which webpki does not look at.
            if !p.intermediate_certificates().all(|c| Cert::parse(c.der().as_ref()).is_some_and(|c| c.may_sign())) { return Err(webpki::Error::EndEntityUsedAsCa) }
            let mut keys = vec![end.subject_public_key_info()];
            keys.extend(p.intermediate_certificates().map(|c| c.subject_public_key_info()));
            keys.push(webpki::spki_for_anchor(p.anchor()));
            let keys: Vec<&[u8]> = keys.iter().map(|k| k.as_ref()).collect();
            if at(p.anchor()).is_some_and(|i| self.pinned(&keys, i, now)) { Ok(()) } else { Err(webpki::Error::CertDistrusted) }
        };
        let mut algs: Vec<&dyn SignatureVerificationAlgorithm> = if self.own { SHORT.iter().map(|a| a as _).collect() } else { vec![] };
        algs.extend(webpki::ALL_VERIFICATION_ALGS);
        algs.extend(CURVED.iter().map(|a| a as &dyn SignatureVerificationAlgorithm));
        let alone = leaf.part(&leaf.subject) == leaf.part(&leaf.issuer);
        // Somebody who only vouches for themselves is a stranger, whatever else may be wrong.
        let path = end.verify_for_usage(&algs, &self.anchors, &ders[1..], time, usage, None, Some(&fits)).map_err(|e| if alone { Fault::Unknown } else { fault(e) })?;
        let mut v = vec![first.clone()];
        v.extend(path.intermediate_certificates().map(|c| c.der().to_vec()));
        if let Some(i) = at(path.anchor()) { v.push(self.certs[i].to_vec()) }
        Ok(v)
    }
}
/// What is in the outermost item.
fn inside(b: &[u8]) -> &[u8] { let mut d = Der::new(b); d.next().map_or(&[], |i| d.bytes(i)) }
fn fault(e: webpki::Error) -> Fault {
    let ms = |t: UnixTime| (t.as_secs() as i64).saturating_mul(1000);
    match e {
        webpki::Error::CertExpired { not_after, .. } => Fault::Expired(ms(not_after)),
        webpki::Error::CertNotValidYet { not_before, .. } => Fault::Early(ms(not_before)),
        // Somebody with the name of an authority but not with its key is a stranger.
        webpki::Error::UnknownIssuer | webpki::Error::InvalidSignatureForPublicKey => Fault::Unknown,
        webpki::Error::CertDistrusted => Fault::Pins,
        e => Fault::Other(e.to_string()),
    }
}

// ---- natives -----------------------------------------------------------------------------

fn r(v: u64) -> Ref { v as Ref }
const BROKEN: &str = "java/security/cert/CertificateParsingException";
fn cert(vm: &mut Vm, x: u64) -> Result<Rc<Cert>, Stop> { match vm.d(r(x)) { Data::Any(a) if a.is::<Rc<Cert>>() => Ok(a.downcast_ref::<Rc<Cert>>().unwrap().clone()), _ => Err(vm.npe("certificate")) } }
fn hold<T: 'static>(vm: &mut Vm, v: T) -> R { o(vm.new("java/lang/Object", Data::Any(Box::new(v)))) }
fn strings(vm: &mut Vm, v: &[String]) -> Ref { let v = v.iter().map(|s| vm.str(s)).collect(); vm.array("[Ljava/lang/String;", v) }
pub fn arrays(vm: &mut Vm, v: &[impl AsRef<[u8]>]) -> Ref { let v = v.iter().map(|b| vm.new_bytes(b.as_ref())).collect(); vm.array("[[B", v) }
fn objects(vm: &mut Vm, v: Vec<Ref>) -> R { o(vm.array("[Ljava/lang/Object;", v)) }
/// The byte arrays in an array.
pub fn lists(vm: &mut Vm, x: u64) -> Result<Vec<Vec<u8>>, Stop> { let Data::Refs(v) = vm.d(r(x)) else { return Err(vm.npe("array")) }; let v = v.clone(); if v.contains(&0) { return Err(vm.npe("array")) } Ok(v.into_iter().map(|b| vm.bytes(b)).collect()) }
/// Pairs of words: an app's own names for the parts of names.
fn pairs(vm: &Vm, x: u64) -> Vec<(String, String)> { let v = match vm.d(r(x)) { Data::Refs(v) => v.clone(), _ => return vec![] }; v.chunks_exact(2).map(|p| (vm.s(p[0]), vm.s(p[1]))).collect() }
fn optional(vm: &mut Vm, b: Option<Vec<u8>>) -> R { o(b.map_or(0, |b| vm.new_bytes(&b))) }
fn bytes(vm: &mut Vm, x: u64) -> Result<Vec<u8>, Stop> { if matches!(vm.d(r(x)), Data::Bytes(_)) { Ok(vm.bytes(r(x))) } else { Err(vm.npe("byte array")) } }
/// The numbers that Java gives for a way of signing: 0 PKCS #1, 1 PSS, 2 ECDSA, 3 Ed25519; the digest or -1; the digest for the mask; the salt.
fn way(a: &[u64]) -> Option<(How, Option<Kind>)> { let how = match a[0] as i32 { 0 => How::Pkcs1, 1 => How::Pss(Kind::of(a[2] as i32)?, usize::try_from(a[3] as i32).ok()?), 2 => How::Ecdsa, 3 => How::Ed25519, _ => return None }; Some((how, Kind::of(a[1] as i32))) }

pub fn trust(vm: &mut Vm, x: u64) -> Result<Arc<Trust>, Stop> { match vm.d(r(x)) { Data::Any(a) if a.is::<Arc<Trust>>() => Ok(a.downcast_ref::<Arc<Trust>>().unwrap().clone()), _ => Err(vm.npe("trust")) } }
pub fn hold_trust(vm: &mut Vm, t: Arc<Trust>) -> R { hold(vm, t) }

pub fn register(g: &mut Registry) {
    g.def("azz/X509", "java/lang/Object", "", "", &[
        ("read", |vm, a, _| { let b = bytes(vm, a[0])?; match Cert::parse(&b) { Some(c) => hold(vm, Rc::new(c)), None => o(0) } }),
        ("split", |vm, a, _| { let b = bytes(vm, a[0])?; match split(&b) { Some(v) => o(arrays(vm, &v)), None => o(0) } }),
        ("part", |vm, a, _| {
            let c = cert(vm, a[0])?;
            let b = match a[1] as i32 { 0 => Some(&c.der[..]), 1 => Some(c.part(&c.tbs)), 2 => Some(c.part(&c.serial)), 3 => Some(c.part(&c.issuer)), 4 => Some(c.part(&c.subject)), 5 => Some(c.part(&c.key)), 6 => Some(c.part(&c.signature)), 7 | 8 => c.ids[a[1] as usize - 7].as_ref().map(|s| c.part(s)), 9 => algorithm_of(c.part(&c.algorithm)).and_then(|x| x.1), _ => None };
            optional(vm, b.map(|b| b.to_vec()))
        }),
        ("number", |vm, a, _| { let c = cert(vm, a[0])?; l(match a[1] as i32 { 0 => c.version as i64 + 1, 1 => c.from, 2 => c.until, _ => match c.path_length() { Some(n) => n as i64, None => -1 } }) }),
        ("algorithm", |vm, a, _| { let c = cert(vm, a[0])?; let s = algorithm_of(c.part(&c.algorithm)).map(|x| x.0).unwrap_or_default(); o(vm.str(&s)) }),
        ("usage", |vm, a, _| { let c = cert(vm, a[0])?; let Some(u) = c.usage() else { return o(0) }; let k = vm.class("[Z"); o(vm.new_of(k, Data::Bytes(u.iter().map(|b| *b as i8).chain(std::iter::repeat(0)).take(u.len().max(9)).collect()))) }),
        ("purposes", |vm, a, _| { let c = cert(vm, a[0])?; if c.extension(&[0x55, 0x1d, 0x25]).is_none() { return o(0) } match c.purposes() { Some(v) => o(strings(vm, &v)), None => Err(vm.throw(BROKEN, "bad extended key usage")) } }),
        // The kind of a name and the name, one after the other.
        ("names", |vm, a, _| {
            let c = cert(vm, a[0])?;
            match c.others(&[0x55, 0x1d, if a[1] != 0 { 0x12 } else { 0x11 }]) {
                None => Err(vm.throw(BROKEN, "bad alternative names")),
                Some(None) => o(0),
                Some(Some(v)) => { let mut w = vec![]; for (k, n) in v { w.push(vm.boxed("I", k as u64)); w.push(match n { Other::Text(s) => vm.str(&s), Other::Raw(b) => vm.new_bytes(&b), Other::Address(b) => match address(&b) { Some(s) => vm.str(&s), None => return Err(vm.throw(BROKEN, "bad address")) } }) } objects(vm, w) }
            }
        }),
        ("extensions", |vm, a, _| { let c = cert(vm, a[0])?; let v: Vec<String> = c.extensions.iter().filter(|e| e.critical == (a[1] != 0)).filter_map(|e| oid_text(c.part(&e.oid))).collect(); o(strings(vm, &v)) }),
        ("extension", |vm, a, _| { let c = cert(vm, a[0])?; if a[1] == 0 { return Err(vm.npe("oid")) } let id = oid(&vm.s(r(a[1]))); optional(vm, id.and_then(|i| c.extension(&i)).map(|e| item(OCTETS, &[c.part(&e.value)]))) }),
        // 1 yes, 0 no, -1 if this algorithm is unknown, -2 if the key is of another kind.
        ("vouches", |vm, a, _| { let c = cert(vm, a[0])?; let k = bytes(vm, a[1])?; i(match scheme(c.part(&c.algorithm)) { None => -1, Some(_) if c.part(&c.algorithm) != c.part(&c.signed_as) => 0, Some((how, h)) => signed(&k, how, Some(h), c.part(&c.tbs), c.part(&c.signature)).map_or(-2, |x| x as i32) }) }),

        ("name", |vm, a, _| { let b = bytes(vm, a[0])?; let how = match a[1] as i32 { 0 => Style::Rfc2253, 1 => Style::Rfc1779, 2 => Style::Canonical, _ => Style::Long }; let w = pairs(vm, a[2]); match der::name(&b, how, &w) { Some(s) => o(vm.str(&s)), None => o(0) } }),
        ("encode", |vm, a, _| { let (s, w) = (vm.s(r(a[0])), pairs(vm, a[1])); optional(vm, read_name(&s, &w)) }),

        // The number of the algorithm, then what the key is made of: {n, e}, {curve, x, y}, or the bytes of any other one.
        ("publicKey", |vm, a, _| {
            let b = bytes(vm, a[0])?;
            let v = match public(&b) {
                None => return o(0),
                Some(Public::Rsa { n, e }) => vec![vm.str(der::RSA), vm.new_bytes(n), vm.new_bytes(e)],
                Some(Public::Ec { curve, point }) => { let Some((x, y)) = Curve::find(&curve).and_then(|c| c.point(point)) else { return o(0) }; vec![vm.str(der::EC), vm.str(&curve), vm.new_bytes(&x.size()), vm.new_bytes(&y.size())] }
                Some(Public::Other { algorithm, key }) => vec![vm.str(&algorithm), vm.new_bytes(key)],
            };
            objects(vm, v)
        }),
        // The same: the eight numbers of RSA, or {curve, secret}.
        ("privateKey", |vm, a, _| {
            let b = bytes(vm, a[0])?;
            let v = match private(&b) {
                None => return o(0),
                Some(Private::Rsa(n)) => std::iter::once(vm.str(der::RSA)).chain(n.iter().map(|n| vm.new_bytes(n)).collect::<Vec<_>>()).collect(),
                Some(Private::Ec { curve, secret, .. }) => { if Curve::find(&curve).is_none() { return o(0) } vec![vm.str(der::EC), vm.str(&curve), vm.new_bytes(secret)] }
                Some(Private::Other { algorithm }) => vec![vm.str(&algorithm)],
            };
            objects(vm, v)
        }),
        ("writeRsa", |vm, a, _| { let v = lists(vm, a[0])?; let n: Vec<Vec<u8>> = v.iter().map(|b| number(b)).collect(); let n: Vec<&[u8]> = n.iter().map(|b| &b[..]).collect(); optional(vm, write_rsa(&n)) }),
        ("writeEc", |vm, a, _| { let c = vm.s(r(a[0])); let b = lists(vm, a[1])?; let b: Vec<&[u8]> = b.iter().map(|b| &b[..]).collect(); optional(vm, Curve::find(&c).and_then(|c| write_ec(c, &b))) }),
        // The public half of a private key.
        ("publicHalf", |vm, a, _| {
            let b = bytes(vm, a[0])?;
            optional(vm, match private(&b) {
                Some(Private::Rsa(n)) => write_rsa(&[&number(n[0]), &number(n[1])]),
                Some(Private::Ec { curve, secret, .. }) => Curve::find(&curve).and_then(|c| { let (x, y) = c.point(&c.public(secret)?)?; write_ec(c, &[&x.size(), &y.size()]) }),
                _ => None,
            })
        }),
        // p, a, b, x, y, n
        ("curve", |vm, a, _| { let s = vm.s(r(a[0])); match Curve::find(&s) { Some(c) => o(arrays(vm, &c.numbers())), None => o(0) } }),
        ("curves", |vm, _, _| { let v: Vec<String> = CURVES.iter().flat_map(|c| [c.oid.to_string(), c.name.to_string()]).collect(); o(strings(vm, &v)) }),
        // 1 yes, 0 no, -1 if it cannot be checked with such a key.
        ("verify", |vm, a, _| { let (k, m, s) = (bytes(vm, a[0])?, bytes(vm, a[5])?, bytes(vm, a[6])?); i(way(&a[1..5]).and_then(|w| signed(&k, w.0, w.1, &m, &s)).map_or(-1, |x| x as i32)) }),
        ("sign", |vm, a, _| { let (k, m) = (bytes(vm, a[0])?, bytes(vm, a[5])?); optional(vm, way(&a[1..5]).and_then(|w| sign(&k, w.0, w.1, &m))) }),

        ("trust", |vm, a, _| { let v = lists(vm, a[0])?; let mut t = Trust::default(); for c in v { t.add(c, false); } hold(vm, Arc::new(t)) }),
        ("system", |vm, _, _| hold(vm, Trust::system())),
        ("authorities", |vm, a, _| { let t = trust(vm, a[0])?; o(arrays(vm, &t.certs)) }),
        // The way to an authority, or as a text why there is none.
        ("path", |vm, a, _| {
            let (t, chain) = (trust(vm, a[0])?, lists(vm, a[1])?);
            match t.check(&chain, a[2] != 0, a[3] as i64) { Ok(v) => o(arrays(vm, &v)), Err(f) => { let s = match f { Fault::Unknown => "unknown".to_string(), Fault::Expired(t) => format!("expired {t}"), Fault::Early(t) => format!("early {t}"), Fault::Pins => "pins".into(), Fault::Other(s) => format!("other {s}") }; o(vm.str(&s)) } }
        }),
    ]);
}
/// An address in a certificate as a text; Java wants it in the form of its InetAddress.
fn address(b: &[u8]) -> Option<String> { Some(match b.len() { 4 => std::net::Ipv4Addr::from(<[u8; 4]>::try_from(b).ok()?).to_string(), 16 => b.chunks(2).map(|c| format!("{:x}", u16::from_be_bytes([c[0], c[1]]))).collect::<Vec<_>>().join(":"), _ => return None }) }
/// A key from its numbers: n and e are a public one, all eight a private one.
fn write_rsa(n: &[&[u8]]) -> Option<Vec<u8>> {
    let alg = item(SEQ, &[&item(OID, &[&oid(der::RSA)?]), &item(NULL, &[])]);
    match n.len() { 2 => Some(item(SEQ, &[&alg, &item(BITS, &[&[0], &item(SEQ, n)])])), 8 => { let mut v = vec![&[2u8, 1, 0][..]]; v.extend(n); Some(item(SEQ, &[&[2, 1, 0], &alg, &item(OCTETS, &[&item(SEQ, &v)])])) } _ => None }
}
/// The same for elliptic curves: the coordinates of a point, or a secret.
fn write_ec(c: &Curve, b: &[&[u8]]) -> Option<Vec<u8>> {
    let alg = item(SEQ, &[&item(OID, &[&oid(der::EC)?]), &item(OID, &[&oid(c.oid)?])]);
    match b { [x, y] => { let p = c.write(&Int::unsigned(x), &Int::unsigned(y)); c.point(&p)?; Some(item(SEQ, &[&alg, &item(BITS, &[&[0], &p])])) }
        [s] => { let p = c.public(s)?; let s = wide(&Int::unsigned(s), c.size()); Some(item(SEQ, &[&[2, 1, 0], &alg, &item(OCTETS, &[&item(SEQ, &[&[2, 1, 1], &item(OCTETS, &[&s]), &item(0xa1, &[&item(BITS, &[&[0], &p])])])])])) }
        _ => None }
}

#[cfg(test)]
mod tests {
    use super::*;
    /// The certificates and the names and keys that chains are checked with belong together.
    #[test] fn roots_fit() {
        assert_eq!(roots().len(), webpki_roots::TLS_SERVER_ROOTS.len());
        for (c, a) in roots().iter().zip(webpki_roots::TLS_SERVER_ROOTS) {
            let c = Cert::parse(c).expect("a certificate");
            assert_eq!((inside(c.part(&c.subject)), inside(c.part(&c.key))), (a.subject.as_ref(), a.subject_public_key_info.as_ref()));
            assert!(c.path_length().is_some_and(|n| n >= 0));
            assert!(public(c.part(&c.key)).is_some());
            // They sign themselves, except for some that others have signed.
            let (how, kind) = scheme(c.part(&c.algorithm)).unwrap();
            if c.part(&c.subject) == c.part(&c.issuer) { assert_eq!(signed(c.part(&c.key), how, Some(kind), c.part(&c.tbs), c.part(&c.signature)), Some(true), "{:?}", der::name(c.part(&c.subject), Style::Long, &[])) }
        }
    }
    fn key(n: usize) -> Vec<u8> {
        // Two primes of 512 bits each, for tests only.
        let p = Int::parse("d7f2d2a1b5c0a4f2b8e1b7a1c5f7d3b2a8d6f4e3c1b9a7f5e3d1c9b7a5f3e1d7c5b3a1f9e7d5c3b1a9f7e5d3c1b9a7f5e3d1c9b7a5f3e1d7c5b3a1f9e7d5c3b1a9f7", 16).unwrap();
        let next = |mut p: Int| { while !p.is_prime(16) { p = p.add(&Int::from(2)) } p };
        let p = next(p.add(&Int::from(n as i128 * 2)));
        let q = next(p.add(&Int::from(1 << 90)));
        let (one, e) = (Int::from(1), Int::from(65537));
        let (a, b) = (p.sub(&one), q.sub(&one));
        let d = e.inverse(&a.mul(&b)).unwrap();
        let v: Vec<Vec<u8>> = [p.mul(&q), e.clone(), d.clone(), p.clone(), q.clone(), d.rem(&a), d.rem(&b), q.inverse(&p).unwrap()].iter().map(|x| number(&x.size())).collect();
        write_rsa(&v.iter().map(|b| &b[..]).collect::<Vec<_>>()).unwrap()
    }
    #[test] fn rsa_both_ways() {
        let k = key(1);
        let Some(Private::Rsa(v)) = private(&k) else { panic!() };
        let spki = write_rsa(&[&number(v[0]), &number(v[1])]).unwrap();
        for how in [How::Pkcs1, How::Pss(Kind::Sha256, 32), How::Pss(Kind::Sha1, 0), How::Pss(Kind::Sha1, 20)] {
            for hash in [Some(Kind::Md5), Some(Kind::Sha1), Some(Kind::Sha224), Some(Kind::Sha256), None] {
                if hash.is_none() && how != How::Pkcs1 { continue }
                let mut s = sign(&k, how, hash, b"text").unwrap();
                assert_eq!(signed(&spki, how, hash, b"text", &s), Some(true), "{how:?}");
                assert_eq!(signed(&spki, how, hash, b"Text", &s), Some(false));
                s[20] ^= 4;
                assert_eq!(signed(&spki, how, hash, b"text", &s), Some(false));
                assert_eq!(signed(&spki, how, hash, b"text", &s[1..]), Some(false));
                assert_eq!(signed(&spki, how, hash, b"text", &[]), Some(false));
                assert_eq!(signed(&spki, how, hash, b"text", &[0xff; 128]), Some(false));
            }
        }
        assert_eq!(signed(&spki, How::Ecdsa, Some(Kind::Sha256), b"", b""), None);
    }
    #[test] fn odd_keys() {
        for (n, e) in [(&[0u8][..], &[3u8][..]), (&[2; 128], &[3]), (&[0xff; 128], &[1]), (&[0xff; 128], &[2]), (&[0xff; 128], &[0xff; 9]), (&[0xff; 4096], &[3]), (&[], &[])] { let k = write_rsa(&[&number(n), &number(e)]).unwrap(); assert_ne!(signed(&k, How::Pkcs1, Some(Kind::Sha256), b"", &vec![0; n.len()]), Some(true)) }
        // A modulus that is no product of primes still ends.
        let k = write_rsa(&[&number(&[0xff; 256]), &number(&[1, 0, 1])]).unwrap();
        assert_eq!(signed(&k, How::Pkcs1, Some(Kind::Sha256), b"", &[0xfe; 256]), Some(false));
    }
    #[test] fn ec_keys_with_and_without_their_other_half() {
        for c in &CURVES {
            let whole = write_ec(c, &[&[9; 20]]).unwrap();
            let Some(Private::Ec { curve, secret, point: Some(p) }) = private(&whole) else { panic!() };
            assert_eq!((&*curve, &secret[secret.len() - 20..]), (c.oid, &[9; 20][..]));
            let alg = item(SEQ, &[&item(OID, &[&oid(der::EC).unwrap()]), &item(OID, &[&oid(c.oid).unwrap()])]);
            let bare = item(SEQ, &[&[2, 1, 0], &alg, &item(OCTETS, &[&item(SEQ, &[&[2, 1, 1], &item(OCTETS, &[secret])])])]);
            let spki = item(SEQ, &[&alg, &item(BITS, &[&[0], p])]);
            for k in [&whole, &bare] { match sign(k, How::Ecdsa, Some(if c.name == "secp384r1" { Kind::Sha384 } else { Kind::Sha256 }), b"x") { Some(s) => assert_eq!(signed(&spki, How::Ecdsa, Some(if c.name == "secp384r1" { Kind::Sha384 } else { Kind::Sha256 }), b"x", &s), Some(true)), None => assert!(c.name == "secp224r1" || c.name == "secp521r1") } }
        }
    }
    #[test] fn strangers_are_not_trusted() {
        let t = Trust::system();
        let now = 1_766_000_000_000;
        assert_eq!(t.check(&[], true, now), Err(Fault::Unknown));
        assert!(matches!(t.check(&[vec![1, 2, 3]], true, now), Err(Fault::Other(_))));
        // An authority itself is trusted, but nobody else's anchor is.
        assert_eq!(t.check(&[roots()[0].to_vec()], true, now).unwrap(), [roots()[0].to_vec()]);
        let mut one = Trust::default();
        assert!(one.add(roots()[1].to_vec(), false));
        assert!(one.check(&[roots()[0].to_vec()], true, now).is_err());
        assert!(!one.add(vec![0x30, 0], false));
        // With a pin that fits and with one that does not.
        let c = Cert::parse(roots()[1]).unwrap();
        one.pins = vec![digest(Kind::Sha256, c.part(&c.key)).try_into().unwrap()];
        assert!(one.check(&[roots()[1].to_vec()], true, now).is_ok());
        one.pins[0][0] ^= 1;
        assert_eq!(one.check(&[roots()[1].to_vec()], true, now), Err(Fault::Pins));
        one.until = Some(now - 1);
        assert!(one.check(&[roots()[1].to_vec()], true, now).is_ok());
    }
}
