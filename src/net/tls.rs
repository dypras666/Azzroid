//! TLS, for `azz.Tls` in the Java library: bytes go in and out of a connection, and the Java side moves them, so that TLS
//! works above any `java.net.Socket`.
//!
//! The signatures of a handshake are always checked here. Whether the certificates can be trusted is for a TrustManager to
//! say, and that is Java, maybe the app's own. So as soon as the other side has shown its certificates, a connection *asks*:
//! until it is approved, nothing leaves it that was made after that, not even the end of the handshake, and no data can be
//! read or written.
use super::x509;
use crate::heap::*;
use crate::rt::*;
use crate::vm::*;
use rustls::client::danger::{HandshakeSignatureValid, ServerCertVerified, ServerCertVerifier};
use rustls::crypto::{ring, verify_tls12_signature, verify_tls13_signature, CryptoProvider, WebPkiSupportedAlgorithms};
use rustls::pki_types::{CertificateDer, PrivateKeyDer, PrivatePkcs8KeyDer, ServerName, UnixTime};
use rustls::server::danger::{ClientCertVerified, ClientCertVerifier};
use rustls::{ClientConfig, ClientConnection, Connection, DigitallySignedStruct, DistinguishedName, Error, HandshakeKind, ProtocolVersion, ServerConfig, ServerConnection, SignatureScheme};
use std::io::{Read, Write};
use std::sync::Arc;

/// Checks signatures, and leaves the certificates to those who are asked afterwards.
#[derive(Debug)]
struct Signatures { known: WebPkiSupportedAlgorithms, need: bool }
impl ServerCertVerifier for Signatures {
    fn verify_server_cert(&self, _: &CertificateDer, _: &[CertificateDer], _: &ServerName, _: &[u8], _: UnixTime) -> Result<ServerCertVerified, Error> { Ok(ServerCertVerified::assertion()) }
    fn verify_tls12_signature(&self, m: &[u8], c: &CertificateDer, s: &DigitallySignedStruct) -> Result<HandshakeSignatureValid, Error> { verify_tls12_signature(m, c, s, &self.known) }
    fn verify_tls13_signature(&self, m: &[u8], c: &CertificateDer, s: &DigitallySignedStruct) -> Result<HandshakeSignatureValid, Error> { verify_tls13_signature(m, c, s, &self.known) }
    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> { self.known.supported_schemes() }
}
impl ClientCertVerifier for Signatures {
    fn root_hint_subjects(&self) -> &[DistinguishedName] { &[] }
    fn client_auth_mandatory(&self) -> bool { self.need }
    fn verify_client_cert(&self, _: &CertificateDer, _: &[CertificateDer], _: UnixTime) -> Result<ClientCertVerified, Error> { Ok(ClientCertVerified::assertion()) }
    fn verify_tls12_signature(&self, m: &[u8], c: &CertificateDer, s: &DigitallySignedStruct) -> Result<HandshakeSignatureValid, Error> { verify_tls12_signature(m, c, s, &self.known) }
    fn verify_tls13_signature(&self, m: &[u8], c: &CertificateDer, s: &DigitallySignedStruct) -> Result<HandshakeSignatureValid, Error> { verify_tls13_signature(m, c, s, &self.known) }
    fn supported_verify_schemes(&self) -> Vec<SignatureScheme> { self.known.supported_schemes() }
}

/// What many connections have in common. Sessions to resume are kept here too.
#[derive(Clone)]
enum Settings { Client { /** One that says which host it wants, and one that does not. */ named: Arc<ClientConfig>, silent: Arc<ClientConfig> }, Server(Arc<ServerConfig>) }

/// What encrypts, all of it from `ring`.
// It is deprecated because it has no algorithms against quantum computers. The other one, aws-lc, is far larger and harder to build for ARM.
#[allow(deprecated)]
fn ciphers() -> CryptoProvider { ring::default_provider() }

/// How Java calls a cipher suite.
fn java_name(s: rustls::CipherSuite) -> String { s.as_str().unwrap_or("SSL_NULL_WITH_NULL_NULL").replacen("TLS13_", "TLS_", 1) }

/// Who asks for a client's certificate: nobody, or everybody who can live without one, or not.
#[derive(Clone, Copy, PartialEq)]
enum Want { Nothing, Maybe, Always }

struct Wishes { versions: i32, suites: Vec<String>, protocols: Vec<Vec<u8>>, chain: Vec<Vec<u8>>, key: Vec<u8> }
impl Wishes {
    fn provider(&self) -> CryptoProvider { let mut p = ciphers(); p.cipher_suites.retain(|s| self.suites.contains(&java_name(s.suite()))); p }
    fn versions(&self) -> Vec<&'static rustls::SupportedProtocolVersion> { let mut v = vec![]; if self.versions & 2 != 0 { v.push(&rustls::version::TLS13) } if self.versions & 1 != 0 { v.push(&rustls::version::TLS12) } v }
    fn identity(&self) -> Option<(Vec<CertificateDer<'static>>, PrivateKeyDer<'static>)> { (!self.key.is_empty() && !self.chain.is_empty()).then(|| (self.chain.iter().map(|c| CertificateDer::from(c.clone())).collect(), PrivateKeyDer::Pkcs8(PrivatePkcs8KeyDer::from(self.key.clone())))) }
    fn client(&self) -> Result<Settings, Error> {
        let p = self.provider();
        let look = Arc::new(Signatures { known: p.signature_verification_algorithms, need: false });
        let b = ClientConfig::builder_with_provider(Arc::new(p)).with_protocol_versions(&self.versions())?.dangerous().with_custom_certificate_verifier(look);
        let mut c = match self.identity() { Some((chain, key)) => b.with_client_auth_cert(chain, key)?, None => b.with_no_client_auth() };
        c.alpn_protocols = self.protocols.clone();
        let mut silent = c.clone();
        silent.enable_sni = false;
        Ok(Settings::Client { named: Arc::new(c), silent: Arc::new(silent) })
    }
    fn server(&self, want: Want) -> Result<Settings, Error> {
        let p = self.provider();
        let look = Signatures { known: p.signature_verification_algorithms, need: want == Want::Always };
        let b = ServerConfig::builder_with_provider(Arc::new(p)).with_protocol_versions(&self.versions())?;
        let b = if want == Want::Nothing { b.with_no_client_auth() } else { b.with_client_cert_verifier(Arc::new(look)) };
        let (chain, key) = self.identity().ok_or(Error::NoCertificatesPresented)?;
        let mut c = b.with_single_cert(chain, key)?;
        c.alpn_protocols = self.protocols.clone();
        Ok(Settings::Server(Arc::new(c)))
    }
}

/// One connection.
struct Tls { c: Connection, client: bool, approved: bool, /** An error or a refusal ended it. */ dead: bool, /** The other side has said that nothing more comes. */ ended: bool, /** So much can be read. */ plain: usize, /** What may be sent, and how much of it has been taken. */ out: Vec<u8>, taken: usize }
impl Tls {
    fn new(c: Connection, client: bool) -> Tls { Tls { c, client, approved: false, dead: false, ended: false, plain: 0, out: vec![], taken: 0 } }
    /// Is there somebody whom nobody has approved? A server always shows who it is.
    fn asks(&self) -> bool { !self.approved && !self.dead && (self.c.peer_certificates().is_some() || self.client && !self.c.is_handshaking()) }
    /// Let go what may be sent.
    fn release(&mut self) { if !self.asks() && !self.dead { while self.c.wants_write() { if self.c.write_tls(&mut self.out).is_err() { break } } } }
    /// Take in what has come; says how much of it. The rest has to wait until what can be read has been read, or until the other side is approved.
    fn feed(&mut self, b: &[u8]) -> Result<usize, Error> {
        if self.dead { return Err(Error::General("connection closed".into())) }
        if self.ended { return Ok(b.len()) }
        self.release();
        let mut at = 0;
        while at < b.len() && self.plain == 0 && !self.asks() && !self.ended {
            let mut rest = &b[at..];
            match self.c.read_tls(&mut rest) { Ok(0) => break, Ok(n) => at += n, Err(e) => { self.dead = true; return Err(Error::General(e.to_string())) } }
            match self.c.process_new_packets() {
                Ok(s) => { self.plain = s.plaintext_bytes_to_read(); self.ended = s.peer_has_closed() }
                // An alert is waiting to be sent, but nothing else must go with it to somebody who has not been approved.
                Err(e) => { self.release(); self.dead = true; return Err(e) }
            }
        }
        Ok(at)
    }
    fn take(&mut self, to: &mut [u8]) -> usize {
        self.release();
        let n = (self.out.len() - self.taken).min(to.len());
        to[..n].copy_from_slice(&self.out[self.taken..self.taken + n]);
        self.taken += n;
        if self.taken == self.out.len() { self.taken = 0; self.out.clear(); if self.out.capacity() > 1 << 17 { self.out = vec![] } }
        n
    }
    /// Data for the app. Nothing at the end, and 0 bytes if more has to be fed first.
    fn read(&mut self, to: &mut [u8]) -> Option<usize> {
        if self.dead || self.asks() || self.c.is_handshaking() || to.is_empty() { return Some(0) }
        if self.plain == 0 { return (!self.ended).then_some(0) }
        let n = self.c.reader().read(to).unwrap_or(0);
        self.plain = if n == 0 { 0 } else { self.plain.saturating_sub(n) };
        Some(n)
    }
    fn write(&mut self, b: &[u8]) -> usize { if self.dead || self.asks() || self.c.is_handshaking() { 0 } else { self.c.writer().write(b).unwrap_or(0) } }
    /// The certificates are not good enough. Nothing of what waits is sent, only why: servers accept this without cipher as long as they have seen none.
    fn refuse(&mut self, why: u8) { self.dead = true; if self.client { self.out.extend([21, 3, 3, 0, 2, 2, why]) } }
    fn close(&mut self) { if !self.dead && !self.asks() { self.c.send_close_notify(); self.release() } }
}

/// The names of alerts in Android's messages.
const ALERTS: &[(u8, &str)] = &[
    (10, "SSLV3_ALERT_UNEXPECTED_MESSAGE"), (20, "SSLV3_ALERT_BAD_RECORD_MAC"), (40, "SSLV3_ALERT_HANDSHAKE_FAILURE"), (41, "SSLV3_ALERT_NO_CERTIFICATE"), (42, "SSLV3_ALERT_BAD_CERTIFICATE"), (43, "SSLV3_ALERT_UNSUPPORTED_CERTIFICATE"), (44, "SSLV3_ALERT_CERTIFICATE_REVOKED"),
    (45, "SSLV3_ALERT_CERTIFICATE_EXPIRED"), (46, "SSLV3_ALERT_CERTIFICATE_UNKNOWN"), (47, "SSLV3_ALERT_ILLEGAL_PARAMETER"), (48, "TLSV1_ALERT_UNKNOWN_CA"), (49, "TLSV1_ALERT_ACCESS_DENIED"), (50, "TLSV1_ALERT_DECODE_ERROR"), (51, "TLSV1_ALERT_DECRYPT_ERROR"), (70, "TLSV1_ALERT_PROTOCOL_VERSION"),
    (71, "TLSV1_ALERT_INSUFFICIENT_SECURITY"), (80, "TLSV1_ALERT_INTERNAL_ERROR"), (86, "TLSV1_ALERT_INAPPROPRIATE_FALLBACK"), (90, "TLSV1_ALERT_USER_CANCELLED"), (112, "TLSV1_UNRECOGNIZED_NAME"), (116, "TLSV1_CERTIFICATE_REQUIRED"), (120, "TLSV1_ALERT_NO_APPLICATION_PROTOCOL"),
];
fn text(e: &Error) -> String {
    let (code, name) = match e {
        Error::AlertReceived(d) => { let k: u8 = (*d).into(); (1000 + k as u32, ALERTS.iter().find(|a| a.0 == k).map_or("TLSV1_ALERT".to_string(), |a| a.1.to_string())) }
        Error::InvalidMessage(_) | Error::InappropriateMessage { .. } => (247, "WRONG_VERSION_NUMBER".into()),
        Error::PeerIncompatible(_) => (240, "UNSUPPORTED_PROTOCOL".into()),
        Error::DecryptError => (139, "DECRYPTION_FAILED_OR_BAD_RECORD_MAC".into()),
        Error::General(s) => return s.clone(),
        _ => return e.to_string(),
    };
    format!("Failure in SSL library, usually a protocol error\nerror:{:x}:SSL routines:OPENSSL_internal:{name} ({e})", 0x1000_0000 + code)
}
fn failed(vm: &mut Vm, handshake: bool, e: &Error) -> Stop { let s = text(e); vm.throw(if handshake { "javax/net/ssl/SSLHandshakeException" } else { "javax/net/ssl/SSLException" }, &s) }

// ---- natives -----------------------------------------------------------------------------

fn r(v: u64) -> Ref { v as Ref }
fn settings(vm: &mut Vm, x: u64) -> Result<Settings, Stop> { match vm.d(r(x)) { Data::Any(a) if a.is::<Settings>() => Ok(a.downcast_ref::<Settings>().unwrap().clone()), _ => Err(vm.npe("settings")) } }
/// Do something with a connection. It is not in the heap meanwhile, so that arrays can be used at the same time.
fn with<T>(vm: &mut Vm, x: u64, f: impl FnOnce(&mut Vm, &mut Tls) -> T) -> Result<T, Stop> {
    let mut b = match vm.d(r(x)) { Data::Any(a) if a.is::<Tls>() => match std::mem::replace(vm.dm(r(x)), Data::None) { Data::Any(a) => a, _ => unreachable!() }, _ => return Err(vm.npe("connection")) };
    let v = f(vm, b.downcast_mut().unwrap());
    *vm.dm(r(x)) = Data::Any(b);
    Ok(v)
}
/// b[from .. from + n] of a byte array.
fn part<'a>(vm: &'a mut Vm, a: &[u64]) -> Result<&'a mut [u8], Stop> {
    let (from, n) = (a[1] as i32 as usize, a[2] as i32 as usize);
    let ok = matches!(vm.d(r(a[0])), Data::Bytes(b) if from <= b.len() && n <= b.len() - from.min(b.len()));
    if !ok { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", "")) }
    let Data::Bytes(b) = vm.dm(r(a[0])) else { unreachable!() };
    let b = &mut b[from..from + n];
    // i8 and u8 look the same.
    Ok(unsafe { std::slice::from_raw_parts_mut(b.as_mut_ptr().cast(), n) })
}
fn words(vm: &Vm, x: u64) -> Vec<String> { match vm.d(r(x)) { Data::Refs(v) => v.clone().into_iter().map(|s| vm.s(s)).collect(), _ => vec![] } }
fn wishes(vm: &mut Vm, a: &[u64]) -> Result<Wishes, Stop> {
    // The names of protocols are bytes, which Java writes as characters.
    let protocols = words(vm, a[2]).iter().map(|s| s.chars().map(|c| c as u8).collect()).collect();
    Ok(Wishes { versions: a[0] as i32, suites: words(vm, a[1]), protocols, chain: if a[3] == 0 { vec![] } else { x509::lists(vm, a[3])? }, key: if a[4] == 0 { vec![] } else { vm.bytes(r(a[4])) } })
}
fn hold<T: 'static>(vm: &mut Vm, v: T) -> R { o(vm.new("java/lang/Object", Data::Any(Box::new(v)))) }
fn made<T: 'static>(vm: &mut Vm, v: Result<T, Error>) -> R { match v { Ok(v) => hold(vm, v), Err(e) => Err(failed(vm, false, &e)) } }

pub fn register(g: &mut Registry) {
    g.def("azz/Tls", "java/lang/Object", "", "", &[
        ("suites", |vm, _, _| { let v = ciphers().cipher_suites.iter().map(|s| java_name(s.suite())).collect::<Vec<_>>(); let v = v.iter().map(|s| vm.str(s)).collect(); o(vm.array("[Ljava/lang/String;", v)) }),
        ("client", |vm, a, _| { let w = wishes(vm, a)?; made(vm, w.client()) }),
        ("server", |vm, a, _| { let w = wishes(vm, a)?; let want = match a[5] as i32 { 0 => Want::Nothing, 1 => Want::Maybe, _ => Want::Always }; made(vm, w.server(want)) }),
        ("connect", |vm, a, _| {
            let Settings::Client { named, silent } = settings(vm, a[0])? else { return Err(vm.npe("client")) };
            let host = vm.s(r(a[1]));
            // Sessions are kept by this name. One that cannot be said to a server becomes another one, which stands for it.
            let (name, sayable) = match ServerName::try_from(host.clone()) { Ok(n) => (n, a[2] != 0), Err(_) => (ServerName::try_from(format!("x{}.invalid", crate::hash::digest(crate::hash::Kind::Sha1, host.as_bytes()).iter().map(|b| format!("{b:02x}")).collect::<String>())).unwrap(), false) };
            let c = ClientConnection::new(if sayable { named } else { silent }, name).map(|c| Tls::new(c.into(), true));
            made(vm, c)
        }),
        ("accept", |vm, a, _| { let Settings::Server(s) = settings(vm, a[0])? else { return Err(vm.npe("server")) }; let c = ServerConnection::new(s).map(|c| Tls::new(c.into(), false)); made(vm, c) }),
        ("feed", |vm, a, _| match with(vm, a[0], |vm, t| { let h = t.c.is_handshaking() || t.asks(); part(vm, &a[1..]).map(|b| (t.feed(b), h)) })?? { (Ok(n), _) => i(n as i32), (Err(e), h) => Err(failed(vm, h, &e)) }),
        ("take", |vm, a, _| { let n = with(vm, a[0], |vm, t| part(vm, &a[1..]).map(|b| t.take(b)))??; i(n as i32) }),
        ("read", |vm, a, _| { let n = with(vm, a[0], |vm, t| part(vm, &a[1..]).map(|b| t.read(b)))??; i(n.map_or(-1, |n| n as i32)) }),
        ("write", |vm, a, _| { let n = with(vm, a[0], |vm, t| part(vm, &a[1..]).map(|b| t.write(b)))??; i(n as i32) }),
        ("state", |vm, a, _| { let v = with(vm, a[0], |_, t| (!t.dead && t.c.is_handshaking()) as i32 | (t.asks() as i32) << 1 | (t.ended as i32) << 2 | (t.dead as i32) << 3 | ((t.out.len() > t.taken || !t.dead && !t.asks() && t.c.wants_write()) as i32) << 4)?; i(v) }),
        ("available", |vm, a, _| { let n = with(vm, a[0], |_, t| if t.asks() { 0 } else { t.plain })?; i(n as i32) }),
        ("approve", |vm, a, _| { with(vm, a[0], |_, t| t.approved = true)?; NOTHING }),
        ("refuse", |vm, a, _| { with(vm, a[0], |_, t| t.refuse(a[1] as u8))?; NOTHING }),
        ("close", |vm, a, _| { with(vm, a[0], |_, t| t.close())?; NOTHING }),
        ("peers", |vm, a, _| { let v = with(vm, a[0], |_, t| t.c.peer_certificates().map(|c| c.iter().map(|c| c.to_vec()).collect::<Vec<_>>()))?; match v { Some(v) => o(x509::arrays(vm, &v)), None => o(0) } }),
        ("protocol", |vm, a, _| { let v = with(vm, a[0], |_, t| t.c.protocol_version())?; match v { Some(v) => o(vm.str(if v == ProtocolVersion::TLSv1_3 { "TLSv1.3" } else { "TLSv1.2" })), None => o(0) } }),
        ("suite", |vm, a, _| { let v = with(vm, a[0], |_, t| t.c.negotiated_cipher_suite().map(|s| java_name(s.suite())))?; match v { Some(s) => o(vm.str(&s)), None => o(0) } }),
        ("alpn", |vm, a, _| { let v = with(vm, a[0], |_, t| t.c.alpn_protocol().map(|b| b.iter().map(|b| *b as char).collect::<String>()))?; match v { Some(s) => o(vm.str(&s)), None => o(0) } }),
        ("asked", |vm, a, _| { let v = with(vm, a[0], |_, t| match &t.c { Connection::Server(s) => s.server_name().map(|s| s.to_string()), _ => None })?; match v { Some(s) => o(vm.str(&s)), None => o(0) } }),
        ("resumed", |vm, a, _| { let v = with(vm, a[0], |_, t| t.c.handshake_kind() == Some(HandshakeKind::Resumed))?; z(v) }),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    fn wishes(versions: i32) -> Wishes { Wishes { versions, suites: ciphers().cipher_suites.iter().map(|s| java_name(s.suite())).collect(), protocols: vec![b"h2".to_vec(), b"http/1.1".to_vec()], chain: vec![include_bytes!("../../tests/keys/server.der").to_vec()], key: include_bytes!("../../tests/keys/server.key.der").to_vec() } }
    fn pair(versions: i32, want: Want) -> (Tls, Tls) {
        let Ok(Settings::Client { named, .. }) = wishes(versions).client() else { panic!() };
        let Ok(Settings::Server(s)) = wishes(3).server(want) else { panic!() };
        (Tls::new(ClientConnection::new(named, "localhost".try_into().unwrap()).unwrap().into(), true), Tls::new(ServerConnection::new(s).unwrap().into(), false))
    }
    /// Carry what one has for the other, and say how much that was.
    fn carry(a: &mut Tls, b: &mut Tls) -> usize { let (mut all, mut buf) = (vec![], [0; 999]); loop { let n = a.take(&mut buf); if n == 0 { break } all.extend(&buf[..n]) } let mut at = 0; while at < all.len() { let n = b.feed(&all[at..]).unwrap(); if n == 0 { break } at += n } all.len() }
    #[test] fn nothing_leaves_before_the_other_side_is_approved() {
        for v in [1, 2, 3] {
            let (mut c, mut s) = pair(v, Want::Nothing);
            carry(&mut c, &mut s);
            carry(&mut s, &mut c);
            assert!(c.asks(), "{v}");
            assert_eq!((c.take(&mut [0; 99]), c.write(b"secret"), c.read(&mut [0; 9])), (0, 0, Some(0)));
            c.approved = true;
            for _ in 0..3 { carry(&mut c, &mut s); carry(&mut s, &mut c); }
            assert!(!c.c.is_handshaking() && !s.c.is_handshaking());
            assert_eq!(c.c.alpn_protocol(), Some(&b"h2"[..]));
            let big = vec![7; 100_000];
            let (mut sent, mut got, mut buf) = (0, Vec::<u8>::new(), [0; 5000]);
            while got.len() < big.len() { sent += c.write(&big[sent..]); let mut b = [0; 30_000]; let n = c.take(&mut b); let mut at = 0; while at < n { at += s.feed(&b[at..n]).unwrap(); while let Some(k @ 1..) = s.read(&mut buf) { got.extend(&buf[..k]) } } }
            assert!(got == big);
            c.close();
            carry(&mut c, &mut s);
            assert_eq!(s.read(&mut buf), None);
        }
    }
    #[test] fn a_refusal_says_only_why() {
        for v in [1, 2] {
            let (mut c, mut s) = pair(v, Want::Maybe);
            carry(&mut c, &mut s);
            carry(&mut s, &mut c);
            c.refuse(46);
            let mut b = [0; 99];
            let n = c.take(&mut b);
            assert_eq!(b[..n], [21, 3, 3, 0, 2, 2, 46]);
            assert!(!c.asks() && c.dead && c.write(b"x") == 0);
            c.close();
            assert_eq!(c.take(&mut b), 0);
        }
    }
    #[test] fn garbage_ends_it() {
        assert!(pair(3, Want::Nothing).0.feed(b"HTTP/1.1 400 Bad Request\r\n\r\n").is_err());
        let mut x = 1u32;
        for round in 0..300 {
            let (mut c, mut s) = pair(1 + round % 3, Want::Maybe);
            carry(&mut c, &mut s);
            let mut b = vec![0; 20_000];
            let n = s.take(&mut b);
            for _ in 0..1 + round % 4 { x = x.wrapping_mul(1_664_525).wrapping_add(1_013_904_223); let k = (x >> 8) as usize % n; b[k] ^= x as u8 | 1 }
            let mut at = 0;
            while at < n { match c.feed(&b[at..n]) { Ok(0) | Err(_) => break, Ok(k) => at += k } }
            assert_eq!(c.read(&mut [0; 9]), Some(0));
        }
    }
}
