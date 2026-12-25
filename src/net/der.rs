//! Certificates, names and keys as they are written: DER (X.690), X.509 (RFC 5280), names as text (RFC 1779, RFC 2253).
//! All of it comes from servers and apps. Lengths are checked against what is there, and nothing goes deeper than the
//! format itself does, so that no input can make it panic, run for long, or use more memory than the input is long.

/// Goes through the items of a piece of DER. Only definite lengths in their shortest form are taken, as DER asks for.
#[derive(Clone, Copy)]
pub struct Der<'a> { b: &'a [u8], at: usize, end: usize }
/// One item: its tag, where it starts, and where what is in it starts and ends.
#[derive(Clone, Copy, Debug)]
pub struct Item { pub tag: u8, pub start: usize, pub body: usize, pub end: usize }

pub const INT: u8 = 2;
pub const BITS: u8 = 3;
pub const OCTETS: u8 = 4;
pub const NULL: u8 = 5;
pub const OID: u8 = 6;
pub const SEQ: u8 = 0x30;
pub const SET: u8 = 0x31;

impl<'a> Der<'a> {
    pub fn new(b: &'a [u8]) -> Der<'a> { Der { b, at: 0, end: b.len() } }
    pub fn done(&self) -> bool { self.at == self.end }
    pub fn tag(&self) -> Option<u8> { (self.at < self.end).then(|| self.b[self.at]) }
    pub fn next(&mut self) -> Option<Item> {
        let (b, start) = (&self.b[..self.end], self.at);
        let tag = *b.get(start)?;
        if tag & 31 == 31 { return None }
        let first = *b.get(start + 1)? as usize;
        let (len, body) = if first < 128 { (first, start + 2) } else {
            let l = b.get(start + 2..start + 2 + (first - 128))?;
            if l.is_empty() || l.len() > 4 || l[0] == 0 { return None }
            let len = l.iter().fold(0, |a, x| a << 8 | *x as usize);
            if len < 128 { return None }
            (len, start + 2 + l.len())
        };
        if len > self.end - body { return None }
        self.at = body + len;
        Some(Item { tag, start, body, end: body + len })
    }
    pub fn take(&mut self, tag: u8) -> Option<Item> { if self.tag()? == tag { self.next() } else { None } }
    pub fn inside(&self, i: Item) -> Der<'a> { Der { b: self.b, at: i.body, end: i.end } }
    pub fn enter(&mut self, tag: u8) -> Option<Der<'a>> { let i = self.take(tag)?; Some(self.inside(i)) }
    /// What is in an item, and all of it.
    pub fn bytes(&self, i: Item) -> &'a [u8] { &self.b[i.body..i.end] }
    pub fn whole(&self, i: Item) -> &'a [u8] { &self.b[i.start..i.end] }
    pub fn get(&mut self, tag: u8) -> Option<&'a [u8]> { let i = self.take(tag)?; Some(self.bytes(i)) }
    pub fn rest(&self) -> &'a [u8] { &self.b[self.at..self.end] }
    /// A string of whole bytes.
    pub fn bit_bytes(&mut self) -> Option<&'a [u8]> { match self.get(BITS)? { [0, v @ ..] => Some(v), _ => None } }
    /// A number that is not negative, in its shortest form, without the zero in front that only says so.
    pub fn natural(&mut self) -> Option<&'a [u8]> { match self.get(INT)? { [] => None, [0] => Some(&[0]), [0, x, ..] if x & 0x80 == 0 => None, [0, v @ ..] => Some(v), v if v[0] & 0x80 == 0 => Some(v), _ => None } }
    pub fn small(&mut self) -> Option<u32> { let v = self.natural()?; (v.len() <= 4).then(|| v.iter().fold(0, |a, x| a << 8 | *x as u32)) }
}

/// Put an item together.
pub fn item(tag: u8, parts: &[&[u8]]) -> Vec<u8> {
    let n: usize = parts.iter().map(|p| p.len()).sum();
    let mut v = vec![tag];
    if n < 128 { v.push(n as u8) } else { let l = n.to_be_bytes(); let l = &l[l.iter().take_while(|x| **x == 0).count()..]; v.push(128 + l.len() as u8); v.extend(l) }
    for p in parts { v.extend(*p) }
    v
}
/// A number that is not negative.
pub fn number(b: &[u8]) -> Vec<u8> { let b = &b[b.iter().take_while(|x| **x == 0).count()..]; item(INT, &[if b.first().is_none_or(|x| x & 0x80 != 0) { &[0] } else { &[] }, b]) }

pub fn oid_text(b: &[u8]) -> Option<String> {
    if b.is_empty() || b.last()? & 0x80 != 0 { return None }
    let (mut out, mut v, mut start) = (String::new(), 0u128, true);
    for x in b {
        if start && *x == 0x80 || v >> 121 != 0 { return None }
        v = v << 7 | (x & 0x7f) as u128;
        start = x & 0x80 == 0;
        if !start { continue }
        if out.is_empty() { let a = (v / 40).min(2); out = format!("{a}.{}", v - a * 40) } else { out += &format!(".{v}") }
        v = 0;
    }
    Some(out)
}
pub fn oid(s: &str) -> Option<Vec<u8>> {
    let mut n = vec![];
    for p in s.split('.') { if p.is_empty() || p.len() > 38 || p.len() > 1 && p.starts_with('0') || !p.bytes().all(|c| c.is_ascii_digit()) { return None } n.push(p.parse::<u128>().ok()?) }
    if n.len() < 2 || n[0] > 2 || n[0] < 2 && n[1] > 39 { return None }
    let mut v = vec![];
    for x in std::iter::once(n[0] * 40 + n[1]).chain(n[2..].iter().copied()) {
        let k = (128 - x.leading_zeros()).div_ceil(7).max(1);
        for i in (0..k).rev() { v.push((x >> (7 * i) & 0x7f) as u8 | if i > 0 { 0x80 } else { 0 }) }
    }
    Some(v)
}
/// Milliseconds since 1970 of a UTCTime or a GeneralizedTime, which certificates have to give in seconds and for Greenwich.
fn time(d: &mut Der) -> Option<i64> {
    let i = d.next()?;
    let b = d.bytes(i);
    let digits = |r: std::ops::Range<usize>| -> Option<i64> { let b = b.get(r)?; b.iter().all(|c| c.is_ascii_digit()).then(|| b.iter().fold(0, |a, c| a * 10 + (*c - b'0') as i64)) };
    let (y, r) = match (i.tag, b.len()) { (0x17, 13) => { let y = digits(0..2)?; (if y < 50 { 2000 + y } else { 1900 + y }, 2) } (0x18, 15) => (digits(0..4)?, 4), _ => return None };
    let (mo, da, h, mi, s) = (digits(r..r + 2)?, digits(r + 2..r + 4)?, digits(r + 4..r + 6)?, digits(r + 6..r + 8)?, digits(r + 8..r + 10)?);
    let leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0);
    let days = match mo { 2 => 28 + leap as i64, 4 | 6 | 9 | 11 => 30, 1..=12 => 31, _ => return None };
    if b.last() != Some(&b'Z') || !(1..=days).contains(&da) || h > 23 || mi > 59 || s > 59 { return None }
    // Days since 1970, with years that begin in March.
    let (y, m) = if mo > 2 { (y, mo - 3) } else { (y - 1, mo + 9) };
    let day = y.div_euclid(400) * 146097 + { let y = y.rem_euclid(400); y * 365 + y / 4 - y / 100 } + (153 * m + 2) / 5 + da - 1 - 719468;
    Some(((day * 24 + h) * 60 + mi) * 60_000 + s * 1000)
}

// ---- certificates ------------------------------------------------------------------------

pub type Span = std::ops::Range<usize>;
pub struct Extension { pub oid: Span, pub critical: bool, pub value: Span }
/// A certificate: its bytes, and where in them things are.
pub struct Cert {
    pub der: Vec<u8>, pub tbs: Span, pub version: u8, pub serial: Span, pub issuer: Span, pub from: i64, pub until: i64, pub subject: Span, pub key: Span,
    /// The algorithm of the signature as the signed part gives it, and as the outside does.
    pub signed_as: Span, pub algorithm: Span, pub signature: Span, pub ids: [Option<Span>; 2], pub extensions: Vec<Extension>,
}
impl Cert {
    pub fn parse(der: &[u8]) -> Option<Cert> {
        let mut top = Der::new(der);
        let mut all = top.enter(SEQ)?;
        if !top.done() { return None }
        let tbs = all.take(SEQ)?;
        let algorithm = algorithm(&mut all)?;
        let sig = all.take(BITS)?;
        if !all.done() || all.bytes(sig).first() != Some(&0) { return None }
        let mut t = all.inside(tbs);
        let version = if t.tag() == Some(0xa0) { let mut v = t.enter(0xa0)?; let n = v.small()?; if !v.done() || n > 2 { return None } n as u8 } else { 0 };
        let serial = t.take(INT)?;
        if serial.body == serial.end { return None }
        let signed_as = self::algorithm(&mut t)?;
        let issuer = t.take(SEQ)?;
        names(t.whole(issuer))?;
        let mut v = t.enter(SEQ)?;
        let (from, until) = (time(&mut v)?, time(&mut v)?);
        if !v.done() { return None }
        let subject = t.take(SEQ)?;
        names(t.whole(subject))?;
        let key = t.take(SEQ)?;
        { let mut k = t.inside(key); self::algorithm(&mut k)?; k.take(BITS)?; if !k.done() { return None } }
        let mut ids = [None, None];
        for (n, id) in ids.iter_mut().enumerate() { if t.tag() == Some(0x81 + n as u8) { let i = t.next()?; if i.end == i.body { return None } *id = Some(i.body..i.end) } }
        let mut extensions: Vec<Extension> = vec![];
        if t.tag() == Some(0xa3) {
            let mut e = t.enter(0xa3)?;
            let mut list = e.enter(SEQ)?;
            if !e.done() || list.done() { return None }
            while !list.done() {
                let mut x = list.enter(SEQ)?;
                let oid = x.take(OID)?;
                oid_text(x.bytes(oid))?;
                let critical = if x.tag() == Some(1) { match x.get(1)? { [0xff] => true, [0] => false, _ => return None } } else { false };
                let value = x.take(OCTETS)?;
                if !x.done() || extensions.iter().any(|e| der[e.oid.clone()] == der[oid.body..oid.end]) { return None }
                extensions.push(Extension { oid: oid.body..oid.end, critical, value: value.body..value.end });
            }
        }
        if !t.done() || !extensions.is_empty() && version != 2 { return None }
        let span = |i: Item| i.start..i.end;
        Some(Cert { tbs: span(tbs), version, serial: serial.body..serial.end, issuer: span(issuer), from, until, subject: span(subject), key: span(key), signed_as: span(signed_as), algorithm: span(algorithm), signature: sig.body + 1..sig.end, ids, extensions, der: der.to_vec() })
    }
    pub fn part(&self, s: &Span) -> &[u8] { &self.der[s.clone()] }
    pub fn extension(&self, oid: &[u8]) -> Option<&Extension> { self.extensions.iter().find(|e| self.part(&e.oid) == oid) }
    /// -1 for one that may not sign others; else how many may come between it and the last one, and i32::MAX if it does not say.
    pub fn path_length(&self) -> Option<i32> {
        let Some(e) = self.extension(&[0x55, 0x1d, 0x13]) else { return Some(-1) };
        let mut d = Der::new(self.part(&e.value));
        let mut s = d.enter(SEQ)?;
        let ca = s.tag() == Some(1) && s.get(1)? != [0];
        let n = if s.tag() == Some(INT) { s.small()?.min(i32::MAX as u32) as i32 } else { i32::MAX };
        (d.done() && s.done()).then_some(if ca { n } else { -1 })
    }
    /// What the key may be used for: the bits as they are, or nothing if it does not say.
    /// Whether its key may sign other certificates. If it says what it is for, that has to be among it.
    pub fn may_sign(&self) -> bool { self.extension(&[0x55, 0x1d, 0x0f]).is_none() || self.usage().is_some_and(|u| u.get(5) == Some(&true)) }
    pub fn usage(&self) -> Option<Vec<bool>> {
        let mut d = Der::new(self.part(&self.extension(&[0x55, 0x1d, 0x0f])?.value));
        let b = d.get(BITS)?;
        let (unused, b) = b.split_first()?;
        if *unused > 7 || b.is_empty() && *unused > 0 || !d.done() { return None }
        Some((0..b.len() * 8 - *unused as usize).map(|i| b[i / 8] >> (7 - i % 8) & 1 == 1).collect())
    }
    pub fn purposes(&self) -> Option<Vec<String>> {
        let mut d = Der::new(self.part(&self.extension(&[0x55, 0x1d, 0x25])?.value));
        let (mut s, mut v) = (d.enter(SEQ)?, vec![]);
        while !s.done() { v.push(oid_text(s.get(OID)?)?) }
        d.done().then_some(v)
    }
    /// The other names it is for (2.5.29.17) or from (2.5.29.18): the kind of each and what it says. Outer nothing: they cannot be read.
    pub fn others(&self, oid: &[u8]) -> Option<Option<Vec<(u8, Other)>>> {
        let Some(e) = self.extension(oid) else { return Some(None) };
        let mut d = Der::new(self.part(&e.value));
        let (mut s, mut v) = (d.enter(SEQ)?, vec![]);
        while !s.done() {
            let i = s.next()?;
            let b = s.bytes(i);
            let ascii = || b.is_ascii().then(|| String::from_utf8_lossy(b).into_owned());
            v.push((i.tag & 31, match i.tag {
                0x81 | 0x82 | 0x86 => Other::Text(ascii()?),
                0xa4 => { let mut n = s.inside(i); let all = n.take(SEQ)?; if !n.done() { return None } Other::Text(name(n.whole(all), Style::Rfc2253, &[])?) }
                0x87 => Other::Address(b.to_vec()),
                0x88 => Other::Text(oid_text(b)?),
                0xa0 | 0xa3 | 0xa5 => Other::Raw(s.whole(i).to_vec()),
                _ => return None,
            }));
        }
        d.done().then_some(Some(v))
    }
}
pub enum Other { Text(String), Address(Vec<u8>), Raw(Vec<u8>) }

/// The name of an algorithm with whatever comes after it.
fn algorithm(d: &mut Der) -> Option<Item> { let i = d.take(SEQ)?; let mut a = d.inside(i); oid_text(a.get(OID)?)?; if !a.done() { a.next()?; if !a.done() { return None } } Some(i) }
/// The number of an algorithm and what it needs to know, if it is not just NULL.
pub fn algorithm_of(whole: &[u8]) -> Option<(String, Option<&[u8]>)> { let mut d = Der::new(whole).enter(SEQ)?; let o = oid_text(d.get(OID)?)?; let p = if d.done() { None } else { let i = d.next()?; (i.tag != NULL).then(|| d.whole(i)) }; Some((o, p)) }

/// The certificates in a file: PEM with any text around them, or DER, one after the other. The end of what was read comes too.
pub fn split(b: &[u8]) -> Option<Vec<Vec<u8>>> {
    let start = b.iter().position(|c| !c.is_ascii_whitespace()).unwrap_or(b.len());
    let mut out = vec![];
    if b.get(start) == Some(&SEQ) {
        let mut d = Der::new(&b[start..]);
        while !d.done() { if d.tag().is_some_and(|t| t.is_ascii_whitespace()) && d.rest().iter().all(|c| c.is_ascii_whitespace()) { break } let i = d.take(SEQ)?; match signed_data(d.whole(i)) { Some(v) => out.extend(v), None => out.push(d.whole(i).to_vec()) } }
        return Some(out);
    }
    let mut rest = b;
    while let Some(at) = find(rest, b"-----BEGIN ") {
        rest = &rest[at + 11..];
        let end = find(rest, b"-----")?;
        let kind = &rest[..end];
        rest = &rest[end + 5..];
        let end = find(rest, b"-----END ")?;
        let body = unpem(&rest[..end]);
        rest = &rest[end + 9..];
        rest = &rest[find(rest, b"-----")? + 5..];
        match kind { b"CERTIFICATE" | b"X509 CERTIFICATE" => out.push(body?), b"TRUSTED CERTIFICATE" => { let body = body?; let mut d = Der::new(&body); let i = d.next()?; out.push(d.whole(i).to_vec()) } b"PKCS7" | b"CERTIFICATES" => out.extend(signed_data(&body?)?), _ => {} }
    }
    Some(out)
}
fn find(b: &[u8], what: &[u8]) -> Option<usize> { let mut at = 0; loop { let k = at + b[at..].iter().position(|c| *c == what[0])?; if b[k..].starts_with(what) { return Some(k) } at = k + 1 } }
/// Base-64 with anything between the letters that is no letter.
pub fn unpem(b: &[u8]) -> Option<Vec<u8>> {
    let (mut o, mut v, mut n) = (Vec::with_capacity(b.len() / 4 * 3), 0u32, 0);
    for c in b { let d = match c { b'A'..=b'Z' => c - 65, b'a'..=b'z' => c - 71, b'0'..=b'9' => c + 4, b'+' => 62, b'/' => 63, b'=' => break, c if c.is_ascii_whitespace() => continue, _ => return None }; v = v << 6 | d as u32; n += 6; if n >= 8 { n -= 8; o.push((v >> n) as u8) } }
    Some(o)
}
/// The certificates that a PKCS #7 file (RFC 2315) carries.
fn signed_data(b: &[u8]) -> Option<Vec<Vec<u8>>> {
    let mut d = Der::new(b).enter(SEQ)?;
    if d.get(OID)? != [0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 1, 7, 2] { return None }
    let mut s = d.enter(0xa0)?.enter(SEQ)?;
    s.take(INT)?; s.take(SET)?; s.take(SEQ)?;
    let (mut c, mut v) = (s.enter(0xa0)?, vec![]);
    while !c.done() { let i = c.next()?; if i.tag == SEQ { v.push(c.whole(i).to_vec()) } }
    Some(v)
}

// ---- names -------------------------------------------------------------------------------

/// How a name is written: Java's three standard ways, and how toString does it.
#[derive(Clone, Copy, PartialEq)]
pub enum Style { Rfc2253, Rfc1779, Canonical, Long }
/// One part of a name, such as CN=somebody.
pub struct Part<'a> { oid: &'a [u8], tag: u8, value: &'a [u8], whole: &'a [u8] }
/// Its parts; those in one inner list belong together.
pub fn names(der: &[u8]) -> Option<Vec<Vec<Part<'_>>>> {
    let mut d = Der::new(der);
    let mut s = d.enter(SEQ)?;
    if !d.done() { return None }
    let mut all = vec![];
    while !s.done() {
        let (mut set, mut v) = (s.enter(SET)?, vec![]);
        if set.done() { return None }
        while !set.done() {
            let mut a = set.enter(SEQ)?;
            let oid = a.get(OID)?;
            oid_text(oid)?;
            let i = a.next()?;
            if !a.done() { return None }
            v.push(Part { oid, tag: i.tag, value: a.bytes(i), whole: a.whole(i) });
        }
        all.push(v);
    }
    Some(all)
}
/// The words for the kinds of parts, and in how many of the ways of writing they are known: 3 in all of them, 2 not in RFC 1779, 1 only in the long one.
const WORDS: &[(&str, &str, u8)] = &[
    ("CN", "2.5.4.3", 3), ("C", "2.5.4.6", 3), ("L", "2.5.4.7", 3), ("ST", "2.5.4.8", 3), ("O", "2.5.4.10", 3), ("OU", "2.5.4.11", 3), ("STREET", "2.5.4.9", 3), ("DC", "0.9.2342.19200300.100.1.25", 2), ("UID", "0.9.2342.19200300.100.1.1", 2),
    ("T", "2.5.4.12", 1), ("IP", "1.3.6.1.4.1.42.2.11.2.1", 1), ("EMAILADDRESS", "1.2.840.113549.1.9.1", 1), ("SURNAME", "2.5.4.4", 1), ("GIVENNAME", "2.5.4.42", 1), ("INITIALS", "2.5.4.43", 1), ("GENERATION", "2.5.4.44", 1), ("DNQUALIFIER", "2.5.4.46", 1), ("SERIALNUMBER", "2.5.4.5", 1),
    ("S", "2.5.4.8", 0), ("DNQ", "2.5.4.46", 0), ("EMAIL", "1.2.840.113549.1.9.1", 0), ("E", "1.2.840.113549.1.9.1", 0),
];
fn string(tag: u8, b: &[u8]) -> Option<String> {
    Some(match tag {
        12 | 19 | 22 | 27 => String::from_utf8_lossy(b).into_owned(),
        20 => b.iter().map(|c| *c as char).collect(),
        28 => b.chunks(4).map(|c| c.try_into().ok().and_then(|c| char::from_u32(u32::from_be_bytes(c))).unwrap_or('\u{fffd}')).collect(),
        30 => String::from_utf16_lossy(&b.chunks_exact(2).map(|c| u16::from_be_bytes([c[0], c[1]])).collect::<Vec<u16>>()),
        _ => return None,
    })
}
fn hex(b: &[u8]) -> String { b.iter().fold("#".to_string(), |s, x| s + &format!("{x:02x}")) }
/// `words` are pairs of a number and the word that the app wants for it.
pub fn name(der: &[u8], how: Style, words: &[(String, String)]) -> Option<String> {
    let known = match how { Style::Rfc1779 => 3, Style::Long => 1, _ => 2 };
    let one = |p: &Part| {
        let o = oid_text(p.oid).unwrap_or_default();
        let word = words.iter().find(|w| w.0 == o).map(|w| w.1.clone()).or_else(|| WORDS.iter().find(|w| w.1 == o && w.2 >= known).map(|w| w.0.to_string()));
        let plain = how == Style::Rfc2253 || how == Style::Canonical;
        let s = string(p.tag, p.value).filter(|_| !plain || word.is_some() && (how != Style::Canonical || matches!(p.tag, 12 | 19)));
        let word = word.unwrap_or(if plain { o } else { format!("OID.{o}") });
        format!("{word}={}", match s { None => hex(p.whole), Some(s) => match how { Style::Rfc2253 => escaped(&s), Style::Canonical => canonical(&s), _ => quoted(&s) } })
    };
    let v = names(der)?;
    let v: Vec<String> = v.iter().rev().map(|set| { let mut v: Vec<(bool, String)> = set.iter().map(one).map(|s| (s.starts_with(|c: char| c.is_ascii_digit()), s)).collect(); if how == Style::Canonical { v.sort() } v.iter().map(|p| &*p.1).collect::<Vec<_>>().join(if how == Style::Long || how == Style::Rfc1779 { " + " } else { "+" }) }).collect();
    let s = v.join(if how == Style::Long || how == Style::Rfc1779 { ", " } else { "," });
    Some(if how == Style::Canonical { s.to_uppercase().to_lowercase() } else { s })
}
fn escaped(s: &str) -> String {
    let (lead, trail) = (s.len() - s.trim_start_matches(' ').len(), s.trim_end_matches(' ').len());
    s.char_indices().fold(String::new(), |mut o, (i, c)| { if c == '\0' { return o + "\\00" } if ",=+<>#;\"\\".contains(c) || c == ' ' && (i < lead || i >= trail) { o.push('\\') } o.push(c); o })
}
fn canonical(s: &str) -> String {
    let (mut o, mut white) = (String::new(), false);
    for (i, c) in s.chars().enumerate() {
        if c.is_ascii_whitespace() { if !white { o.push(c) } white = true; continue }
        white = false;
        if ",+<>;\"\\".contains(c) || i == 0 && c == '#' { o.push('\\') }
        o.push(c);
    }
    o.trim_matches(|c| c <= ' ').to_string()
}
fn quoted(s: &str) -> String {
    if s.len() > 1 && s.starts_with('"') && s.ends_with('"') { return s.to_string() }
    let need = s.contains([',', '+', '=', '\n', '<', '>', '#', ';', '\\', '"']) || s.starts_with(' ') || s.ends_with(' ') || s.contains("  ");
    let t = s.replace('\\', "\\\\").replace('"', "\\\"");
    if need { format!("\"{t}\"") } else { t }
}
/// Read a name that a person has written. `words` are pairs of a word in capitals and its number.
pub fn read_name(s: &str, words: &[(String, String)]) -> Option<Vec<u8>> {
    let c: Vec<char> = s.chars().collect();
    let (mut at, mut sets, mut parts) = (0, vec![], vec![]);
    let white = |at: &mut usize| while c.get(*at).is_some_and(|c| *c == ' ' || *c == '\n') { *at += 1 };
    if s.trim_matches([' ', '\n']).is_empty() { return Some(item(SEQ, &[])) }
    loop {
        white(&mut at);
        let start = at;
        while *c.get(at)? != '=' { at += 1 }
        let word: String = c[start..at].iter().collect::<String>().trim_end_matches([' ', '\n']).to_uppercase();
        at += 1;
        white(&mut at);
        let number = words.iter().find(|w| w.0 == word).map(|w| w.1.clone()).or_else(|| WORDS.iter().find(|w| w.0 == word).map(|w| w.1.to_string())).unwrap_or_else(|| word.strip_prefix("OID.").unwrap_or(&word).to_string());
        let o = item(OID, &[&oid(&number)?]);
        let value = if c.get(at) == Some(&'#') {
            let start = at + 1;
            at = start;
            while c.get(at).is_some_and(|c| c.is_ascii_hexdigit()) { at += 1 }
            let h: Vec<u8> = c[start..at].iter().map(|c| c.to_digit(16).unwrap_or(0) as u8).collect();
            if h.is_empty() || h.len() % 2 != 0 { return None }
            let v: Vec<u8> = h.chunks(2).map(|x| x[0] << 4 | x[1]).collect();
            let mut d = Der::new(&v);
            d.next()?;
            if !d.done() { return None }
            v
        } else {
            let t = value(&c, &mut at)?;
            let tag = if number == "1.2.840.113549.1.9.1" || number == "0.9.2342.19200300.100.1.25" { 22 } else if t.chars().all(|c| c.is_ascii_alphanumeric() || " '()+,-./:=?".contains(c)) { 19 } else { 12 };
            item(tag, &[t.as_bytes()])
        };
        parts.push(item(SEQ, &[&o, &value]));
        white(&mut at);
        let end = c.get(at);
        if end == Some(&'+') { at += 1; continue }
        // DER wants the members of a set in order.
        parts.sort();
        sets.push(item(SET, &parts.iter().map(|p| &p[..]).collect::<Vec<_>>()));
        parts.clear();
        match end { None => break, Some(',' | ';') => at += 1, _ => return None }
    }
    sets.reverse();
    Some(item(SEQ, &sets.iter().map(|p| &p[..]).collect::<Vec<_>>()))
}
/// A value with quotes or backslashes, up to what ends it.
fn value(c: &[char], at: &mut usize) -> Option<String> {
    let quote = c.get(*at) == Some(&'"');
    if quote { *at += 1 }
    // Bytes, since two hexadecimal digits after a backslash are one. Up to `keep`, spaces belong to it.
    let (mut o, mut keep) = (vec![], 0);
    loop {
        let x = match c.get(*at) { None if quote => return None, None => break, Some(x) => *x };
        if quote && x == '"' { *at += 1; keep = o.len(); break }
        if !quote && ",;+".contains(x) { break }
        *at += 1;
        if x == '\\' {
            let y = *c.get(*at)?;
            *at += 1;
            if let (Some(a), Some(b)) = (y.to_digit(16), c.get(*at).and_then(|z| z.to_digit(16))) { *at += 1; o.push((a << 4 | b) as u8) }
            else if ",=+<>#;\"\\ \n".contains(y) { o.push(y as u8) } else { return None }
            keep = o.len();
        } else {
            if !quote && "<>\"".contains(x) { return None }
            o.extend(x.encode_utf8(&mut [0; 4]).bytes());
            if x != ' ' && x != '\n' { keep = o.len() }
        }
    }
    o.truncate(keep);
    String::from_utf8(o).ok()
}

// ---- keys --------------------------------------------------------------------------------

pub const RSA: &str = "1.2.840.113549.1.1.1";
pub const RSA_PSS: &str = "1.2.840.113549.1.1.10";
pub const EC: &str = "1.2.840.10045.2.1";
pub const ED25519: &str = "1.3.101.112";
/// A public key: for elliptic curves the number of the curve and a point on it.
pub enum Public<'a> { Rsa { n: &'a [u8], e: &'a [u8] }, Ec { curve: String, point: &'a [u8] }, Other { algorithm: String, key: &'a [u8] } }
pub fn public(spki: &[u8]) -> Option<Public<'_>> {
    let mut top = Der::new(spki);
    let mut d = top.enter(SEQ)?;
    let mut a = d.enter(SEQ)?;
    let algorithm = oid_text(a.get(OID)?)?;
    let key = d.bit_bytes()?;
    if !top.done() || !d.done() { return None }
    match &*algorithm {
        RSA | RSA_PSS => { let mut k = Der::new(key); let mut s = k.enter(SEQ)?; let (n, e) = (s.natural()?, s.natural()?); (k.done() && s.done() && n != [0] && e != [0]).then_some(Public::Rsa { n, e }) }
        EC => { let curve = oid_text(a.get(OID)?)?; a.done().then_some(Public::Ec { curve, point: key }) }
        _ => Some(Public::Other { algorithm, key }),
    }
}
/// A private key (PKCS #8, RFC 5208): the eight numbers of an RSA key in the order in which they are written, or the secret of an elliptic curve.
pub enum Private<'a> { Rsa(Vec<&'a [u8]>), Ec { curve: String, secret: &'a [u8], point: Option<&'a [u8]> }, Other { algorithm: String } }
pub fn private(pkcs8: &[u8]) -> Option<Private<'_>> {
    let mut top = Der::new(pkcs8);
    let mut d = top.enter(SEQ)?;
    if !top.done() || d.small()? > 1 { return None }
    let mut a = d.enter(SEQ)?;
    let algorithm = oid_text(a.get(OID)?)?;
    let mut k = Der::new(d.get(OCTETS)?);
    match &*algorithm {
        RSA | RSA_PSS => { let mut s = k.enter(SEQ)?; if s.small()? > 1 { return None } let v = (0..8).map(|_| s.natural()).collect::<Option<Vec<_>>>()?; (k.done() && v.iter().all(|x| *x != [0])).then_some(Private::Rsa(v)) }
        EC => {
            let curve = oid_text(a.get(OID)?)?;
            let mut s = k.enter(SEQ)?;
            if s.small()? != 1 { return None }
            let secret = s.get(OCTETS)?;
            if s.tag() == Some(0xa0) { s.next()?; }
            let point = if s.tag() == Some(0xa1) { Some(s.enter(0xa1)?.bit_bytes()?) } else { None };
            Some(Private::Ec { curve, secret, point })
        }
        _ => Some(Private::Other { algorithm }),
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn numbers_of_things() {
        for s in ["2.5.4.3", "1.2.840.113549.1.1.11", "0.9.2342.19200300.100.1.25", "2.999.1", "1.3.6.1.4.1.311.21.8.123456789012345678901234567890"] { assert_eq!(oid_text(&oid(s).unwrap()).unwrap(), s) }
        for s in ["", "1", "3.1", "1.40", "1..2", "1.02", "1.2.", "a.b"] { assert!(oid(s).is_none(), "{s}") }
        for b in [&[][..], &[0x80, 1], &[0x81], &[0x2a, 0x80, 1]] { assert!(oid_text(b).is_none()) }
    }
    #[test] fn dates() {
        let t = |tag, s: &str| { let v = item(tag, &[s.as_bytes()]); time(&mut Der::new(&v)) };
        assert_eq!(t(0x17, "700101000000Z"), Some(0));
        assert_eq!(t(0x17, "491231235959Z"), Some(2524607999000));
        assert_eq!(t(0x18, "20000229120000Z"), Some(951825600000));
        assert_eq!(t(0x18, "00000101000000Z"), Some(-62167219200000));
        for s in ["21000229000000Z", "20001301000000Z", "20000100000000Z", "20000101240000Z", "20000101000000+", "200001010000Z", "2000010100000 Z"] { assert_eq!(t(0x18, s), None, "{s}") }
    }
    #[test] fn only_the_shortest_length() {
        for b in [&[0x30, 0x80, 0, 0][..], &[0x30, 0x81, 1, 0], &[0x30, 0x82, 0, 200], &[0x30, 0x85, 1, 0, 0, 0, 0], &[0x30, 0xff], &[0x30, 5, 0], &[0x1f, 1, 0], &[0x30]] { assert!(Der::new(b).next().is_none(), "{b:?}") }
        for n in [0, 1, 127, 128, 255, 256, 70000] { let v = item(4, &[&vec![7; n]]); let i = Der::new(&v).next().unwrap(); assert_eq!((i.end - i.body, i.end), (n, v.len())) }
    }
    /// Whatever is changed in a real certificate, reading it ends, and all that it says can be asked for.
    #[test] fn nothing_breaks_it() {
        let good = crate::net::x509::roots();
        let mut x = 12345u32;
        let mut next = |n: usize| { x ^= x << 13; x ^= x >> 17; x ^= x << 5; x as usize % n };
        let mut read = 0;
        for k in 0..60000 {
            let mut b = good[k % good.len()].to_vec();
            for _ in 0..next(3) + 1 { if b.len() < 2 { break } let i = next(b.len()); match next(5) { 0 => b[i] = next(256) as u8, 1 => b[i] ^= 1 << next(8), 2 => { b.remove(i); } 3 => b.insert(i, next(256) as u8), _ => b.truncate(i.max(1)) } }
            use_all(&b, &mut read);
            let _ = split(&b);
            let _ = (public(&b), private(&b), read_name(&String::from_utf8_lossy(&b[..b.len().min(60)]), &[]));
        }
        assert!(read > 1000, "{read}");
    }
    fn use_all(b: &[u8], read: &mut usize) {
        let Some(c) = Cert::parse(b) else { return };
        *read += 1;
        for s in [&c.tbs, &c.serial, &c.issuer, &c.subject, &c.key, &c.signed_as, &c.algorithm, &c.signature] { let _ = c.part(s); }
        for e in &c.extensions { let _ = (c.part(&e.oid), c.part(&e.value)); }
        let _ = (c.path_length(), c.usage(), c.purposes(), c.others(&[0x55, 0x1d, 0x11]), algorithm_of(c.part(&c.algorithm)), public(c.part(&c.key)));
        for how in [Style::Rfc2253, Style::Rfc1779, Style::Canonical, Style::Long] { name(c.part(&c.subject), how, &[]).unwrap(); }
    }
    #[test] fn names_as_text() {
        for (s, long, short) in [
            ("CN=Duke, OU=JavaSoft, O=Sun Microsystems, C=US", "CN=Duke, OU=JavaSoft, O=Sun Microsystems, C=US", "CN=Duke,OU=JavaSoft,O=Sun Microsystems,C=US"),
            ("cn=\"a, b\" + ou=x; c=ID", "OU=x + CN=\"a, b\", C=ID", "OU=x+CN=a\\, b,C=ID"),
            ("CN=\\ a\\20 ,1.2.3=#0c0161", "CN=\" a \", OID.1.2.3=a", "CN=\\ a\\ ,1.2.3=#0c0161"),
        ] { let d = read_name(s, &[]).unwrap(); assert_eq!(name(&d, Style::Long, &[]).unwrap(), long); assert_eq!(name(&d, Style::Rfc2253, &[]).unwrap(), short) }
        for s in ["CN", "=x", "CN=\"a", "CN=a,", "CN=\\", "XX=a", "CN=#0", "CN=a<b", "CN=\"a\"b"] { assert!(read_name(s, &[]).is_none(), "{s}") }
    }
}
