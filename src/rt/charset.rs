//! Characters to bytes and back, and what readers and Scanner look for: the bulk of java.nio.charset, String, readers, writers and Scanner.
//! The Java side is library/stubs/azz/Text.java.
use super::*;
use std::sync::LazyLock;
use Stopped::*;

/// The charsets by number: the name of each, then what else it is called.
const NAMES: [&str; 13] = [
    "UTF-8 UTF8 unicode-1-1-utf-8",
    "US-ASCII 646 ANSI_X3.4-1968 ANSI_X3.4-1986 ASCII IBM367 ISO646-US ISO_646.irv:1991 ascii7 cp367 csASCII iso-ir-6 iso_646.irv:1983 us",
    "ISO-8859-1 819 8859_1 IBM-819 IBM819 ISO8859-1 ISO8859_1 ISO_8859-1 ISO_8859-1:1987 ISO_8859_1 cp819 csISOLatin1 iso-ir-100 l1 latin1",
    "ISO-8859-15 8859_15 923 IBM-923 IBM923 ISO8859-15 ISO8859_15 ISO8859_15_FDIS ISO_8859-15 L9 LATIN0 LATIN9 Latin-9 cp923 csISO885915 csISOlatin0 csISOlatin9",
    "windows-1250 cp1250 cp5346",
    "windows-1251 ansi-1251 cp1251 cp5347",
    "windows-1252 cp1252 cp5348 ibm-1252 ibm1252",
    "UTF-16 UTF_16 UnicodeBig unicode utf16",
    "UTF-16BE ISO-10646-UCS-2 UTF_16BE UnicodeBigUnmarked X-UTF-16BE",
    "UTF-16LE UTF_16LE UnicodeLittleUnmarked X-UTF-16LE",
    "UTF-32 UTF32 UTF_32",
    "UTF-32BE UTF_32BE X-UTF-32BE",
    "UTF-32LE UTF_32LE X-UTF-32LE",
];
pub const UTF8: usize = 0;
const ASCII: usize = 1;
const LATIN1: usize = 2;
const LATIN9: usize = 3;
const UTF16: usize = 7;
const UTF16BE: usize = 8;
const UTF16LE: usize = 9;
const UTF32: usize = 10;
const UTF32BE: usize = 11;
const UTF32LE: usize = 12;

/// The upper halves of ISO-8859-15 and windows-1250 to 1252. A place without a character is a control character, as ICU has it.
static UPPER: LazyLock<[[u16; 128]; 4]> = LazyLock::new(|| {
    let latin = |head: &str| { let mut t: [u16; 128] = std::array::from_fn(|i| i as u16 + 128); for (x, c) in t.iter_mut().zip(head.encode_utf16()) { *x = c } t };
    let mut l9 = latin("");
    for (at, c) in [(0xa4, '€'), (0xa6, 'Š'), (0xa8, 'š'), (0xb4, 'Ž'), (0xb8, 'ž'), (0xbc, 'Œ'), (0xbd, 'œ'), (0xbe, 'Ÿ')] { l9[at - 128] = c as u16 }
    [l9,
     latin("€\u{81}‚\u{83}„…†‡\u{88}‰Š‹ŚŤŽŹ\u{90}‘’“”•–—\u{98}™š›śťžź\u{a0}ˇ˘Ł¤Ą¦§¨©Ş«¬\u{ad}®Ż°±˛ł´µ¶·¸ąş»Ľ˝ľżŔÁÂĂÄĹĆÇČÉĘËĚÍÎĎĐŃŇÓÔŐÖ×ŘŮÚŰÜÝŢßŕáâăäĺćçčéęëěíîďđńňóôőö÷řůúűüýţ˙"),
     latin("ЂЃ‚ѓ„…†‡€‰Љ‹ЊЌЋЏђ‘’“”•–—\u{98}™љ›њќћџ\u{a0}ЎўЈ¤Ґ¦§Ё©Є«¬\u{ad}®Ї°±Ііґµ¶·ё№є»јЅѕїАБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдежзийклмнопрстуфхцчшщъыьэюя"),
     latin("€\u{81}‚ƒ„…†‡ˆ‰Š‹Œ\u{8d}Ž\u{8f}\u{90}‘’“”•–—˜™š›œ\u{9d}žŸ")]
});

/// Why a conversion stopped: everything is used up to the beginning of a character at the end, there is no room for the next
/// character, or so many units in a row are wrong or have no counterpart.
#[derive(Debug, PartialEq)]
enum Stopped { Used, Full, Bad(usize), Unknown(usize) }

/// A character of several bytes and how many. What is wrong is as long as it could still have become right.
fn sequence(b: &[u8]) -> Result<(u32, usize), Stopped> {
    let (n, second) = match b[0] { 0xc2..=0xdf => (2, 0x80..=0xbf), 0xe0 => (3, 0xa0..=0xbf), 0xed => (3, 0x80..=0x9f), 0xe1..=0xef => (3, 0x80..=0xbf), 0xf0 => (4, 0x90..=0xbf), 0xf1..=0xf3 => (4, 0x80..=0xbf), 0xf4 => (4, 0x80..=0x8f), _ => return Err(Bad(1)) };
    let mut c = b[0] as u32 & 0x7f >> n;
    for j in 1..n {
        match b.get(j) { None => return Err(Used), Some(x) if (if j == 1 { second.contains(x) } else { x & 0xc0 == 0x80 }) => c = c << 6 | *x as u32 & 63, _ => return Err(Bad(j)) }
    }
    Ok((c, n))
}

/// Decode as much as possible. Gives how much was used and written. A byte order mark changes `code` to what it says.
fn decode(code: &mut usize, b: &[u8], out: &mut [u16]) -> (usize, usize, Stopped) {
    let (mut i, mut k) = (0, 0);
    if *code == UTF16 || *code == UTF32 {
        if b.len() < if *code == UTF16 { 2 } else { 4 } { return (0, 0, Used) }
        (*code, i) = match (*code, b) { (UTF16, [0xfe, 0xff, ..]) => (UTF16BE, 2), (UTF16, [0xff, 0xfe, ..]) => (UTF16LE, 2), (UTF16, _) => (UTF16BE, 0), (_, [0, 0, 0xfe, 0xff, ..]) => (UTF32BE, 4), (_, [0xff, 0xfe, 0, 0, ..]) => (UTF32LE, 4), _ => (UTF32BE, 0) };
    }
    if *code < UTF16 {
        // One byte at a time gives one character, except in UTF-8.
        let upper = (*code >= LATIN9).then(|| &UPPER[*code - LATIN9]);
        loop {
            // Most text is ASCII: eight at a time.
            while let (Some(x), Some(y)) = (b.get(i..i + 8), out.get_mut(k..k + 8)) {
                if u64::from_ne_bytes(x.try_into().unwrap()) & 0x8080_8080_8080_8080 != 0 { break }
                for (y, x) in y.iter_mut().zip(x) { *y = *x as u16 }
                i += 8; k += 8;
            }
            let Some(&c) = b.get(i) else { return (i, k, Used) };
            let (c, n) = match *code { _ if c < 128 => (c as u32, 1), LATIN1 => (c as u32, 1), ASCII => return (i, k, Bad(1)), UTF8 => match sequence(&b[i..]) { Ok(x) => x, Err(e) => return (i, k, e) }, _ => (upper.map_or(0, |t| t[c as usize - 128]) as u32, 1) };
            if k + (c > 0xffff) as usize >= out.len() { return (i, k, Full) }
            if c > 0xffff { out[k] = (0xd7c0 + (c >> 10)) as u16; k += 1 }
            out[k] = if c > 0xffff { 0xdc00 | c & 0x3ff } else { c } as u16;
            i += n; k += 1;
        }
    }
    let unit = |i: usize| b.get(i..i + 2).map(|x| if *code == UTF16BE { u16::from_be_bytes([x[0], x[1]]) } else { u16::from_le_bytes([x[0], x[1]]) });
    loop {
        let (c, n) = if *code < UTF32 {
            let Some(c) = unit(i) else { return (i, k, Used) };
            match c {
                0xd800..=0xdbff => match unit(i + 2) { None => return (i, k, Used), Some(d @ 0xdc00..=0xdfff) => (0x10000 + ((c as u32 & 0x3ff) << 10 | d as u32 & 0x3ff), 4), _ => return (i, k, Bad(2)) },
                0xdc00..=0xdfff => return (i, k, Bad(2)),
                c => (c as u32, 2),
            }
        } else {
            let Some(x) = b.get(i..i + 4) else { return (i, k, Used) };
            let x = [x[0], x[1], x[2], x[3]];
            let c = if *code == UTF32BE { u32::from_be_bytes(x) } else { u32::from_le_bytes(x) };
            if char::from_u32(c).is_none() { return (i, k, Bad(4)) }
            (c, 4)
        };
        if k + (c > 0xffff) as usize >= out.len() { return (i, k, Full) }
        if c > 0xffff { out[k] = (0xd7c0 + (c >> 10)) as u16; k += 1 }
        out[k] = if c > 0xffff { 0xdc00 | c & 0x3ff } else { c } as u16;
        i += n; k += 1;
    }
}

/// Encode as much as possible. The first half of a surrogate pair at the end waits for the other one.
fn encode(code: &mut usize, c: &[u16], out: &mut [u8]) -> (usize, usize, Stopped) {
    let (mut i, mut k) = (0, 0);
    if *code == UTF16 && !c.is_empty() {
        if out.len() < 2 { return (0, 0, Full) }
        out[..2].copy_from_slice(&[0xfe, 0xff]);
        (*code, k) = (UTF16BE, 2);
    }
    if *code == UTF32 { *code = UTF32BE }
    loop {
        if *code < UTF16 { while let (Some(x @ 0..=127), Some(y)) = (c.get(i), out.get_mut(k)) { *y = *x as u8; i += 1; k += 1 } }
        let Some(&u) = c.get(i) else { return (i, k, Used) };
        let (x, n) = match u {
            0xd800..=0xdbff => match c.get(i + 1) { None => return (i, k, Used), Some(d @ 0xdc00..=0xdfff) => (0x10000 + ((u as u32 & 0x3ff) << 10 | *d as u32 & 0x3ff), 2), _ => return (i, k, Bad(1)) },
            0xdc00..=0xdfff => return (i, k, Bad(1)),
            u => (u as u32, 1),
        };
        let mut b = [0; 4];
        let m = match *code {
            UTF8 => char::from_u32(x).map_or(0, |x| x.encode_utf8(&mut b).len()),
            UTF16BE | UTF16LE => { for (y, u) in b.chunks_mut(2).zip(&c[i..i + n]) { y.copy_from_slice(&if *code == UTF16BE { u.to_be_bytes() } else { u.to_le_bytes() }) } n * 2 }
            UTF32BE => { b = x.to_be_bytes(); 4 } UTF32LE => { b = x.to_le_bytes(); 4 }
            _ => {
                let y = if x < 128 || *code == LATIN1 && x < 256 { Some(x as u8) } else if *code < LATIN9 { None } else { UPPER[*code - LATIN9].iter().position(|t| *t as u32 == x).map(|p| p as u8 + 128) };
                let Some(y) = y else { return (i, k, Unknown(n)) };
                b[0] = y;
                1
            }
        };
        let Some(y) = out.get_mut(k..k + m) else { return (i, k, Full) };
        y.copy_from_slice(&b[..m]);
        i += n; k += m;
    }
}
/// What stands for characters that a charset does not have.
fn substitute(code: usize) -> &'static [u8] { match code { UTF16 | UTF16BE => &[0xff, 0xfd], UTF16LE => &[0xfd, 0xff], UTF32 | UTF32BE => &[0, 0, 0xff, 0xfd], UTF32LE => &[0xfd, 0xff, 0, 0], _ => b"?" } }

/// All of `b` as text, with U+FFFD for what is wrong.
pub fn text(mut code: usize, b: &[u8]) -> Vec<u16> {
    // No charset makes more characters than there are bytes.
    let mut v = vec![0; b.len()];
    let (mut i, mut k) = (0, 0);
    while i < b.len() {
        let (n, m, why) = decode(&mut code, &b[i..], &mut v[k..]);
        i += n; k += m;
        let skip = match why { Bad(n) | Unknown(n) => n, _ => b.len() - i };
        if skip > 0 { v[k] = 0xfffd; k += 1; i += skip }
    }
    v.truncate(k);
    v
}
/// All of `c` as bytes, with "?" or the like for what the charset does not have.
pub fn bytes(mut code: usize, c: &[u16]) -> Vec<u8> {
    let (mut v, mut i, mut part) = (Vec::with_capacity(c.len()), 0, [0; 4096]);
    while i < c.len() {
        let (n, m, why) = encode(&mut code, &c[i..], &mut part);
        i += n;
        v.extend(&part[..m]);
        let skip = match why { Full => 0, Bad(n) | Unknown(n) => n, Used => c.len() - i };
        // Android looks at single units here, so a pair gives two of them.
        for _ in 0..if skip > 1 && matches!(code, ASCII | LATIN1) { skip } else { skip.min(1) } { v.extend(substitute(code)) }
        i += skip;
    }
    v
}

fn number(name: &str) -> Option<usize> { NAMES.iter().position(|n| n.split(' ').any(|n| n.eq_ignore_ascii_case(name))) }
/// The number of the charset that an argument of String's methods means: a name or a Charset. None for a Charset of the app itself.
fn argument(vm: &mut Vm, x: u64, named: bool) -> Result<Option<usize>, Stop> {
    if x == 0 { return Err(vm.npe(if named { "charsetName" } else { "charset" })) }
    if named { let n = vm.s(x as Ref); return match number(&n) { Some(c) => Ok(Some(c)), None => Err(vm.throw("java/io/UnsupportedEncodingException", &n)) } }
    if !vm.built_in(vm.class_of(x as Ref)) { return Ok(None) }
    Ok(Some((vm.get(x as Ref, "code") as usize).min(NAMES.len() - 1)))
}
/// `new String(bytes, charset)`, for all kinds of charsets.
pub fn to_text(vm: &mut Vm, b: &[u8], charset: u64, named: bool) -> Result<Vec<u16>, Stop> {
    if let Some(c) = argument(vm, charset, named)? { return Ok(text(c, b)) }
    let b = vm.new_bytes(b);
    let b = vm.call_static("Ljava/nio/ByteBuffer;", "wrap([B)Ljava/nio/ByteBuffer;", &[b as u64])?;
    let c = vm.call(charset as Ref, "decode(Ljava/nio/ByteBuffer;)Ljava/nio/CharBuffer;", &[b])? as Ref;
    let s = vm.call(c, "toString()Ljava/lang/String;", &[])? as Ref;
    Ok(vm.text16(s).to_vec())
}
/// `string.getBytes(charset)`, for all kinds of charsets.
pub fn to_bytes(vm: &mut Vm, s: Ref, charset: u64, named: bool) -> Result<Vec<u8>, Stop> {
    if let Some(c) = argument(vm, charset, named)? { return Ok(bytes(c, &vm.text16(s))) }
    let b = vm.call(charset as Ref, "encode(Ljava/lang/String;)Ljava/nio/ByteBuffer;", &[s as u64])? as Ref;
    let n = vm.call(b, "remaining()I", &[])? as i32;
    let to = vm.new_bytes(&vec![0; n.max(0) as usize]);
    vm.call(b, "get([B)Ljava/nio/ByteBuffer;", &[to as u64])?;
    Ok(vm.bytes(to))
}

/// The characters of a char[], String or StringBuilder.
fn units(d: &Data) -> Option<&[u16]> { match d { Data::Chars(c) | Data::Buf(c) => Some(c), Data::Str(s) => Some(s), _ => None } }
/// i8 and u8 look the same.
fn unsigned(b: &[i8]) -> &[u8] { unsafe { std::slice::from_raw_parts(b.as_ptr().cast(), b.len()) } }
fn unsigned_mut(b: &mut [i8]) -> &mut [u8] { unsafe { std::slice::from_raw_parts_mut(b.as_mut_ptr().cast(), b.len()) } }

/// decode and encode of azz.Text: from an array into another one, with where they are in `s`.
fn convert(vm: &mut Vm, a: &[u64], decoding: bool) -> R {
    let (state, src, dst, end, to, fix) = (a[0] as Ref, a[1] as Ref, a[3] as Ref, a[2] as i32, a[4] as i32, a[5] != 0);
    let (at, put, mut code) = match vm.d(state) { Data::Ints(v) if v.len() > 2 => (v[0], v[1], v[2] as usize), _ => return Err(vm.npe("state")) };
    // The source is lent out while the target changes.
    let from = std::mem::replace(vm.dm(src), Data::None);
    let size = |n: usize| n.min(i32::MAX as usize) as i32;
    let have = match &from { Data::Bytes(b) if decoding => size(b.len()), d if !decoding => units(d).map_or(-1, |c| size(c.len())), _ => -1 };
    let room = match vm.d(dst) { Data::Chars(c) if decoding => size(c.len()), Data::Bytes(b) if !decoding => size(b.len()), _ => -1 };
    if have < 0 || room < 0 || code >= NAMES.len() || at < 0 || at > end || end > have || put < 0 || put > to || to > room {
        *vm.dm(src) = from;
        return Err(if have < 0 || room < 0 { vm.npe("array") } else { vm.throw("java/lang/IndexOutOfBoundsException", &format!("{at} to {end} of {have}, {put} to {to} of {room}")) });
    }
    let (mut i, mut k, end, to) = (at as usize, put as usize, end as usize, to as usize);
    let why = loop {
        let (n, m, why) = match (&from, vm.dm(dst)) {
            (Data::Bytes(b), Data::Chars(c)) => decode(&mut code, &unsigned(b)[i..end], &mut c[k..to]),
            (d, Data::Bytes(b)) => encode(&mut code, &units(d).unwrap_or(&[])[i..end], &mut unsigned_mut(b)[k..to]),
            _ => (0, 0, Used),
        };
        i += n; k += m;
        let (Bad(n) | Unknown(n)) = why else { break why };
        if !fix { break why }
        match vm.dm(dst) {
            Data::Chars(c) if k < to => { c[k] = 0xfffd; k += 1 }
            Data::Bytes(b) if k + substitute(code).len() <= to => { let s = substitute(code); unsigned_mut(b)[k..k + s.len()].copy_from_slice(s); k += s.len() }
            _ => break Full,
        }
        i += n;
    };
    *vm.dm(src) = from;
    if let Data::Ints(v) = vm.dm(state) { (v[0], v[1], v[2]) = (i as i32, k as i32, code as i32) }
    super::i(match why { Used => 0, Full => 1, Bad(n) => n as i32 * 4 + 2, Unknown(n) => n as i32 * 4 + 3 })
}

/// The part of an array or text that a native is asked about.
fn range(vm: &mut Vm, from: u64, n: u64, size: usize) -> Result<std::ops::Range<usize>, Stop> {
    let (from, n) = (from as i32, n as i32);
    if from < 0 || n < 0 || from as usize + n as usize > size { return Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("Range [{from}, {from} + {n}) out of bounds for length {size}"))) }
    Ok(from as usize..from as usize + n as usize)
}

/// From one place to another one in a char[].
fn part(vm: &mut Vm, c: u64, from: u64, to: u64) -> Result<std::ops::Range<usize>, Stop> {
    let Some(n) = units(vm.d(c as Ref)).map(|c| c.len()) else { return Err(vm.npe("array")) };
    range(vm, from, (to as i32).wrapping_sub(from as i32) as u64, n)
}
/// Character.isWhitespace
fn space(c: u16) -> bool { matches!(c, 9..=13 | 28..=32) || c > 127 && matches!(c, 0x1680 | 0x2000..=0x2006 | 0x2008..=0x200a | 0x2028 | 0x2029 | 0x205f | 0x3000) }

/// find of azz.Text.
fn find(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    if a[0] == 0 { return Err(vm.npe("pattern")) }
    let (re, at, all) = (patterns::of(vm, vm.get(a[0] as Ref, "re"))?, part(vm, a[1], a[2], a[3])?, a[4] & 1 != 0);
    let base = if all { at.start } else { 0 };
    // It may take long and others may change the text meanwhile.
    let t = units(vm.d(a[1] as Ref)).unwrap_or(&[])[base..at.end].to_vec();
    let mut s = regex::Search::new(&re, t.len());
    if !patterns::run(vm, &re, &mut s, &t, if all { patterns::How::Whole } else if a[4] & 8 != 0 { patterns::How::Here } else { patterns::How::Find }, at.start - base)? { return NOTHING }
    let mut v: Vec<i32> = if a[4] & 4 != 0 && (s.hit_end || s.require_end) { vec![] } else { s.slots[..if a[4] & 2 != 0 { re.groups * 2 + 2 } else { 2 }].iter().map(|x| if *x == u32::MAX { -1 } else { *x as i32 + base as i32 }).collect() };
    if a[4] & 16 != 0 { v.push(s.require_end as i32) }
    let ints = vm.class("[I");
    o(vm.new_of(ints, Data::Ints(v)))
}

/// What a token is as a number, by the grammar in the documentation of Scanner.
fn number_in(c: &[u16], kind: u64, radix: u32, point: u16, group: u16) -> Option<String> {
    let digits = |c: &[u16], radix: u32| c.iter().take_while(|c| char::from_u32(**c as u32).is_some_and(|c| c.is_digit(radix))).count();
    let ascii = |c: &[u16]| c.iter().map(|c| *c as u8 as char).collect::<String>();
    let is = |c: &[u16], s: &str| c.iter().copied().eq(s.encode_utf16());
    let (sign, mut c) = match c { [43, r @ ..] => ("+", r), [45, r @ ..] => ("-", r), _ => ("", c) };
    if kind == 2 {
        if is(c, "NaN") { return Some("NaN".into()) }
        if is(c, "Infinity") { return Some(format!("{sign}Infinity")) }
    }
    let mut n = digits(c, radix);
    let mut s = format!("{sign}{}", ascii(&c[..n]));
    // The first digit of a number with groups is a decimal one in every radix.
    let grouped = c.get(n) == Some(&group) && (1..=3).contains(&n) && matches!(c[0], 49..=57);
    c = &c[n..];
    while grouped && c.first() == Some(&group) && digits(&c[1..], radix) >= 3 { s += &ascii(&c[1..4]); c = &c[4..] }
    if kind > 0 {
        if c.first() == Some(&point) {
            let f = digits(&c[1..], 10);
            if n + f == 0 { return None }
            s = s + "." + &ascii(&c[1..1 + f]);
            c = &c[1 + f..];
            n += f;
        }
        if let [101 | 69, 43 | 45, e @ ..] | [101 | 69, e @ ..] = c { if n > 0 && !e.is_empty() && digits(e, 10) == e.len() { s += &ascii(c); c = &[] } }
    }
    (n > 0 && c.is_empty()).then_some(s)
}

/// The form of readUTF and writeUTF: like UTF-8, but zero has two bytes and surrogates are written one by one.
fn modified(s: &[u16]) -> Vec<u8> { s.iter().flat_map(|c| { let c = *c; let l = 0x80 | c as u8 & 63; let b = match c { 1..=0x7f => [c as u8, 0, 0], 0..=0x7ff => [0xc0 | (c >> 6) as u8, l, 0], _ => [0xe0 | (c >> 12) as u8, 0x80 | (c >> 6) as u8 & 63, l] }; let n = match c { 1..=0x7f => 1, 0..=0x7ff => 2, _ => 3 }; b.into_iter().take(n) }).collect() }
fn unmodified(b: &[u8]) -> Result<Vec<u16>, String> {
    let (mut v, mut i) = (Vec::with_capacity(b.len()), 0);
    while i < b.len() {
        let n = match b[i] { 0..=0x7f => 1, 0xc0..=0xdf => 2, 0xe0..=0xef => 3, _ => return Err(format!("malformed input around byte {i}")) };
        let Some(x) = b.get(i..i + n) else { return Err("malformed input: partial character at end".into()) };
        i += n;
        if x[1..].iter().any(|x| x & 0xc0 != 0x80) { return Err(format!("malformed input around byte {}", if n == 2 { i } else { i - 1 })) }
        v.push(x[1..].iter().fold(if n == 1 { x[0] as u16 } else { x[0] as u16 & 0x3f >> (n - 1) }, |c, x| c << 6 | *x as u16 & 63));
    }
    Ok(v)
}

pub fn register(g: &mut Registry) {
    g.def("azz/Text", "java/lang/Object", "", "", &[
        ("decode", |vm, a, _| convert(vm, a, true)), ("encode", |vm, a, _| convert(vm, a, false)),
        ("charset", |vm, a, _| i(number(&vm.s(a[0] as Ref)).map_or(-1, |n| n as i32))), ("names", |vm, a, _| match NAMES.get(a[0] as u32 as usize) { Some(n) => o(vm.str(n)), None => NOTHING }),
        ("scan", |vm, a, _| {
            let at = part(vm, a[1], a[2], a[3])?;
            let c = &units(vm.d(a[1] as Ref)).unwrap_or(&[])[at.clone()];
            let hit = match a[0] { 0 => c.iter().position(|c| matches!(c, 10 | 13)), 1 => c.iter().position(|c| matches!(c, 10 | 13 | 0x85 | 0x2028 | 0x2029)), 2 => c.iter().position(|c| space(*c)), _ => c.iter().position(|c| !space(*c)) };
            i(hit.map_or(at.end, |p| at.start + p) as i32)
        }),
        ("find", find),
        ("number", |vm, a, _| {
            let at = part(vm, a[1], a[2], a[3])?;
            match number_in(&units(vm.d(a[1] as Ref)).unwrap_or(&[])[at], a[0], (a[4] as u32).clamp(2, 36), a[5] as u16, a[6] as u16) { Some(s) => o(vm.str(&s)), None => NOTHING }
        }),
        ("modified(Ljava/lang/String;)", |vm, a, _| {
            if a[0] == 0 { return Err(vm.npe("str")) }
            let s = vm.text16(a[0] as Ref);
            let n: usize = s.iter().map(|c| match c { 1..=0x7f => 1, 0..=0x7ff => 2, _ => 3 }).sum();
            if n > 65535 { let m = format!("encoded string ({}...{}) too long: {n} bytes", String::from_utf16_lossy(&s[..8]), String::from_utf16_lossy(&s[s.len() - 8..])); return Err(vm.throw("java/io/UTFDataFormatException", &m)) }
            let b = [&(n as u16).to_be_bytes()[..], &modified(&s)].concat();
            o(vm.new_bytes(&b))
        }),
        ("modified([BI)", |vm, a, _| { let n = crate::interp::array_len(vm.d(a[0] as Ref)); let at = range(vm, 0, a[1], n)?; let t = match vm.d(a[0] as Ref) { Data::Bytes(b) => unmodified(&unsigned(b)[at]), _ => Ok(vec![]) }; match t { Ok(t) => o(vm.str16(t.into())), Err(m) => Err(vm.throw("java/io/UTFDataFormatException", &m)) } }),
        ("low", |vm, a, _| { if a[0] == 0 { return Err(vm.npe("s")) } let b: Vec<u8> = vm.text16(a[0] as Ref).iter().map(|c| *c as u8).collect(); o(vm.new_bytes(&b)) }),
        ("console", |vm, a, _| { let n = crate::interp::array_len(vm.d(a[0] as Ref)); let at = range(vm, a[1], a[2], n)?; if let Data::Bytes(b) = vm.d(a[0] as Ref) { let _ = std::io::Write::write_all(&mut std::io::stderr(), &unsigned(b)[at]); } NOTHING }),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    fn u(s: &str) -> Vec<u16> { s.encode_utf16().collect() }

    #[test]
    fn broken_utf8_is_replaced_like_the_unicode_standard_says() {
        for b in [&b"a\xffb"[..], b"\xe2\x82", b"\xe2\x82A", b"\xf0\x9f\x98", b"\xf0\x80\x80\x80", b"\xed\xa0\x80", b"\xc0\xaf", b"\xf4\x90\x80\x80", b"\xf0\x9f\x98\x80", b"\xe0\x9f\xbf\xe0\xa0\x80", b"\x80\x80abcdefghijk\xc3\xa9", b"\xf5\xf8\xfe"] {
            assert_eq!(text(UTF8, b), u(&String::from_utf8_lossy(b)), "{b:x?}");
        }
        // Every pair and many triples of bytes.
        for x in 0..=255u8 { for y in 0..=255u8 { let b = [x, y, 0xa5, b'z']; assert_eq!(text(UTF8, &b), u(&String::from_utf8_lossy(&b)), "{b:x?}"); let b = [0xf0 | x & 7, y, x, 0x90]; assert_eq!(text(UTF8, &b), u(&String::from_utf8_lossy(&b)), "{b:x?}") } }
    }
    #[test]
    fn tables_have_every_place_once() {
        for t in UPPER.iter() { let mut v = t.to_vec(); v.sort(); v.dedup(); assert_eq!(v.len(), 128) }
        for c in LATIN9..UTF16 { let all: Vec<u8> = (0..=255).collect(); assert_eq!(bytes(c, &text(c, &all)), all) }
    }
    #[test]
    fn there_and_back() {
        let s = u("Grüße, Привет, 日本 \u{1f600}!");
        for c in [UTF8, UTF16, UTF16BE, UTF16LE, UTF32, UTF32BE, UTF32LE] { assert_eq!(text(c, &bytes(c, &s)), s, "{}", NAMES[c]) }
        assert_eq!(bytes(UTF16, &u("A")), [0xfe, 0xff, 0, 65]);
        assert_eq!(text(UTF16, &[0xff, 0xfe, 65, 0]), u("A"));
        assert_eq!(bytes(ASCII, &u("é\u{1f600}")), b"???");
        assert_eq!(bytes(UTF8, &[65, 0xd800, 66, 0xdc00, 0xdbff]), b"A?B??");
        assert_eq!(unmodified(&modified(&[0, 0x7f, 0x80, 0x7ff, 0x800, 0xd800, 0xffff])), Ok(vec![0, 0x7f, 0x80, 0x7ff, 0x800, 0xd800, 0xffff]));
    }
    #[test]
    fn natives_check_their_arguments() {
        let apk = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/apps/out/language.apk");
        if !std::path::Path::new(apk).exists() { return }
        let mut vm = crate::host::Host::load(apk, &Default::default()).unwrap();
        let (b, ints) = (vm.new_bytes(b"abc"), vm.class("[I"));
        let chars = vm.class("[C");
        let c = vm.new_of(chars, Data::Chars(vec![0; 2]));
        for (s, src, end, dst, to) in [([0, 0, 0], b, 4, c, 2), ([-1, 0, 0], b, 3, c, 2), ([0, 0, 0], b, 3, c, 3), ([0, 3, 0], b, 3, c, 2), ([2, 0, 0], b, 1, c, 2), ([0, 0, 99], b, 3, c, 2), ([0, 0, -1], b, 3, c, 2), ([0, 0, 0], 0, 0, c, 2), ([0, 0, 0], b, 3, 0, 0), ([0, 0, 0], c, 2, b, 2), ([i32::MAX, 0, 0], b, i32::MIN, c, 2)] {
            let s = vm.new_of(ints, Data::Ints(s.to_vec()));
            assert!(convert(&mut vm, &[s as u64, src as u64, end as u32 as u64, dst as u64, to as u64, 1], true).is_err());
            assert_eq!(vm.bytes(b), b"abc");
        }
        assert!(convert(&mut vm, &[0, b as u64, 3, c as u64, 2, 1], true).is_err());
        let s = vm.new_of(ints, Data::Ints(vec![0, 0, 0]));
        assert!(matches!(convert(&mut vm, &[s as u64, b as u64, 3, c as u64, 2, 1], true), Ok(1)));
        assert!(matches!(vm.d(s), Data::Ints(v) if v[..] == [2, 2, 0]));
        // What readers and Scanner ask for: every kind of range, nothing at all, a wrong kind of array, half a surrogate pair at either end.
        let text = vm.new_of(chars, Data::Chars(vec![0xdc00, 0x31, 0x20, 0xd83d, 0xde00, 0x61, 0xd800]));
        let re = { let s = vm.str("(\\d+)|x|."); vm.call_static("Ljava/util/regex/Pattern;", "compile(Ljava/lang/String;)Ljava/util/regex/Pattern;", &[s as u64]).unwrap() };
        for t in [text, 0, b] { for from in [0, 1, 4, 6, 7, 8, -1, i32::MIN, i32::MAX] { for to in [0, 1, 4, 6, 7, 8, -1, i32::MIN, i32::MAX] {
            let ok = t == text && (0..=7).contains(&from) && (from..=7).contains(&to);
            let (t, x, y) = (t as u64, from as u32 as u64, to as u32 as u64);
            for k in [0, 1, 2, 3, 99] {
                let n = vm.call_static("Lazz/Text;", "scan(I[CII)I", &[k, t, x, y]);
                assert!(match n { Ok(n) => ok && (from..=to).contains(&(n as i32)), Err(_) => !ok }, "scan {k} {from} {to}");
                assert_eq!(vm.call_static("Lazz/Text;", "number(I[CIIICC)Ljava/lang/String;", &[k, t, x, y, [10, 0, 99, u64::MAX, 16][k as usize % 5], 46, 44]).is_ok(), ok);
            }
            for how in 0..8 {
                let r = vm.call_static("Lazz/Text;", "find(Ljava/util/regex/Pattern;[CIII)[I", &[re, t, x, y, how]);
                assert_eq!(r.is_ok(), ok, "find {from} {to} {how}");
                if let Data::Ints(v) = vm.d(r.unwrap_or(0) as Ref) { assert!(v.iter().all(|p| *p == -1 || (from..=to).contains(p)), "{v:?} in {from} .. {to}, {how}") }
            }
            assert!(vm.call_static("Lazz/Text;", "find(Ljava/util/regex/Pattern;[CIII)[I", &[0, t, x, y, 0]).is_err());
        } } }
        for (from, n) in [(-1, 1), (0, 4), (4, 0), (i32::MAX, i32::MAX), (0, i32::MIN)] {
            assert!(vm.call_static("Lazz/Text;", "console([BII)V", &[b as u64, from as u32 as u64, n as u32 as u64]).is_err());
            if from == 0 { assert!(vm.call_static("Lazz/Text;", "modified([BI)Ljava/lang/String;", &[b as u64, n as u32 as u64]).is_err()) }
        }
        for n in [-1, 99, i32::MIN, i32::MAX] { assert!(matches!(vm.call_static("Lazz/Text;", "names(I)Ljava/lang/String;", &[n as u32 as u64]), Ok(0))) }
    }
    #[test]
    fn numbers_of_a_scanner() {
        let n = |s: &str, kind, radix| number_in(&u(s), kind, radix, 46, 44);
        for s in ["", "+", "-", ",", ".", "1,", ",1", "1,23", "1,2345", "0,123", "1234,567", "1..2", "1e", "1e+", "e5", "+-1", "1 ", "\u{661}\u{662}", "1\u{100}"] { for k in 0..3 { assert_eq!(n(s, k, 10), None, "{s}") } }
        assert_eq!(n("-1,234,567", 0, 10).as_deref(), Some("-1234567"));
        assert_eq!(n("+zz", 0, 36).as_deref(), Some("+zz"));
        assert_eq!(n("1,234.5e-3", 2, 10).as_deref(), Some("1234.5e-3"));
        assert_eq!(n("1.5", 0, 10), None);
    }
}
