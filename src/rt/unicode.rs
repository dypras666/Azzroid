//! What characters are: categories, scripts, blocks and a few properties. The tables come from the JDK, by `tools/Unicode.java`.
use std::sync::OnceLock;

static DATA: &[u8] = include_bytes!("../../assets/unicode.bin");
pub const LAST: u32 = 0x10ffff;
/// The categories, each at the place that `Character.getType` gives it.
const KINDS: &str = "Cn Lu Ll Lt Lm Lo Mn Me Mc Nd Nl No Zs Zl Zp Cc Cf ?? Co Cs Pd Ps Pe Pc Po Sm Sc Sk So Pi Pf";
pub const LETTER: u32 = 0b111110;
pub const DIGIT: u32 = 1 << 9;
const CASED: u32 = 0b1110;
const MARK: u32 = 0b111 << 6;
const PUNCT: u32 = 0b11111 << 20 | 0b11 << 29;

/// Characters as ranges: in order, apart from each other, both ends included.
#[derive(Clone, Default, PartialEq, Debug)]
pub struct Set(Vec<(u32, u32)>);

impl Set {
    pub fn new(mut r: Vec<(u32, u32)>) -> Set {
        r.sort_unstable();
        let mut v: Vec<(u32, u32)> = Vec::with_capacity(r.len());
        for (a, b) in r { match v.last_mut() { Some(l) if a <= l.1.saturating_add(1) => l.1 = l.1.max(b), _ => v.push((a, b)) } }
        Set(v)
    }
    pub fn one(c: u32) -> Set { Set(vec![(c, c)]) }
    pub fn all() -> Set { Set(vec![(0, LAST)]) }
    pub fn ranges(&self) -> &[(u32, u32)] { &self.0 }
    pub fn or(&self, o: &Set) -> Set { Set::new([&self.0[..], &o.0[..]].concat()) }
    pub fn not(&self) -> Set {
        let (mut v, mut at) = (vec![], 0);
        for &(a, b) in &self.0 { if a > at { v.push((at, a - 1)) } at = b + 1; }
        if at <= LAST { v.push((at, LAST)) }
        Set(v)
    }
    pub fn and(&self, o: &Set) -> Set {
        let (mut v, mut i, mut k) = (vec![], 0, 0);
        while let (Some(&(a, b)), Some(&(c, d))) = (self.0.get(i), o.0.get(k)) {
            if a.max(c) <= b.min(d) { v.push((a.max(c), b.min(d))) }
            if b < d { i += 1 } else { k += 1 }
        }
        Set(v)
    }
    pub fn has(&self, c: u32) -> bool { let i = self.0.partition_point(|r| r.1 < c); self.0.get(i).is_some_and(|r| r.0 <= c) }
}

struct Numbers(&'static [u8]);
impl Iterator for Numbers {
    type Item = u32;
    fn next(&mut self) -> Option<u32> {
        let (mut v, mut s) = (0, 0);
        loop { let (&b, rest) = self.0.split_first()?; self.0 = rest; v |= (b as u32 & 127) << s; s += 7; if b < 128 { return Some(v) } }
    }
}

fn part(n: usize) -> &'static [u8] {
    let mut d = DATA;
    for k in 0.. { let (a, b) = d[2..].split_at((d[0] as usize) << 8 | d[1] as usize); if k == n { return a } d = b; }
    &[]
}

/// Calls `f` with every run of characters of one category.
fn runs(mut f: impl FnMut(u32, u32, u8)) {
    let (mut d, mut c) = (Numbers(part(0)), 0);
    while let Some((&b, rest)) = d.0.split_first() {
        d.0 = rest;
        let n = match b >> 5 { 7 => 8 + d.next().unwrap_or(0), n => n as u32 + 1 };
        f(c, c + n - 1, b & 31);
        c += n;
    }
}

/// The characters whose category has its bit in `kinds`.
pub fn category(kinds: u32) -> Set { let mut v = vec![]; runs(|a, b, k| if kinds >> k & 1 != 0 { v.push((a, b)) }); Set::new(v) }

fn listed(n: usize) -> Set {
    let (mut d, mut at, mut v) = (Numbers(part(n)), 0, vec![]);
    while let (Some(gap), Some(n)) = (d.next(), d.next()) { at += gap + n; v.push((at - n, at - 1)); }
    Set(v)
}

/// The entry of a list of names that has this one, however it is written.
fn named(n: usize, name: &str) -> Option<usize> {
    let name: String = name.chars().filter(|c| !matches!(c, ' ' | '_' | '-')).collect::<String>().to_uppercase();
    if name.is_empty() { return None }
    std::str::from_utf8(part(n)).ok()?.split(';').position(|e| e.split(',').any(|e| e == name))
}

pub fn script(name: &str) -> Option<Set> {
    let (n, mut d, mut c, mut v) = (named(2, name)?, Numbers(part(1)), 0, vec![]);
    while let Some((&s, rest)) = d.0.split_first() { d.0 = rest; let len = d.next()? + 1; if s as usize == n { v.push((c, c + len - 1)) } c += len; }
    Some(Set(v))
}

pub fn block(name: &str) -> Option<Set> {
    let (n, mut at) = (named(4, name)?, 0);
    for (k, len) in Numbers(part(3)).enumerate() { if k == n { return Some(Set(vec![(at, at + len * 16 - 1)])) } at += len * 16; }
    None
}

/// `Lu`, `L`, `LC` and so on.
fn kinds(name: &str) -> Option<u32> {
    match name { "LC" => return Some(CASED), "LD" => return Some(LETTER | DIGIT), "" => return None, _ => {} }
    let bits = KINDS.split(' ').enumerate().filter(|(_, k)| *k == name || name.len() == 1 && k.starts_with(name)).fold(0, |b, (i, _)| b | 1 << i);
    (bits != 0 && name != "?" && name != "??").then_some(bits)
}

fn alphabetic() -> Set { category(LETTER | 1 << 10).or(&listed(5)) }
fn ascii(r: &[(char, char)]) -> Set { Set::new(r.iter().map(|&(a, b)| (a as u32, b as u32)).collect()) }
/// The characters whose lower, upper or title case is asked for: all three when the case of letters does not count.
fn case(kind: u32, extra: usize, fold: bool) -> Set { let s = category(if fold { CASED } else { 1 << kind }); if extra > 0 { s.or(&listed(extra)) } else { s } }

/// The names after `Is`, and with UNICODE_CHARACTER_CLASS those of POSIX.
fn unicode(name: &str, fold: bool) -> Option<Set> {
    Some(match name.to_uppercase().as_str() {
        "ALPHABETIC" => alphabetic(),
        "LETTER" => category(LETTER),
        "IDEOGRAPHIC" => listed(8),
        "LOWERCASE" => case(2, 6, fold).or(&if fold { listed(7) } else { Set::default() }),
        "UPPERCASE" => case(1, 7, fold).or(&if fold { listed(6) } else { Set::default() }),
        "TITLECASE" => case(3, 0, fold),
        "WHITE_SPACE" | "WHITESPACE" => category(0b111 << 12).or(&Set::new(vec![(9, 13), (0x85, 0x85)])),
        "CONTROL" => category(1 << 15),
        "PUNCTUATION" => category(PUNCT),
        "HEX_DIGIT" | "HEXDIGIT" => category(DIGIT).or(&ascii(&[('0', '9'), ('A', 'F'), ('a', 'f'), ('\u{ff10}', '\u{ff19}'), ('\u{ff21}', '\u{ff26}'), ('\u{ff41}', '\u{ff46}')])),
        "ASSIGNED" => category(!1),
        "NONCHARACTER_CODE_POINT" | "NONCHARACTERCODEPOINT" => Set::new((0..=16).map(|p| (p << 16 | 0xfffe, p << 16 | 0xffff)).chain([(0xfdd0, 0xfdef)]).collect()),
        "DIGIT" => category(DIGIT),
        "ALNUM" => alphabetic().or(&category(DIGIT)),
        "BLANK" => category(1 << 12).or(&Set::one(9)),
        "GRAPH" => category(!(0b1111 << 12 | 1 << 19 | 1)),
        "PRINT" => category(!(0b1110 << 12 | 1 << 19 | 1)),
        "WORD" => alphabetic().or(&category(MARK | DIGIT | 1 << 23)).or(&Set::new(vec![(0x200c, 0x200d)])),
        "JOIN_CONTROL" | "JOINCONTROL" => Set::new(vec![(0x200c, 0x200d)]),
        "EMOJI" => listed(10),
        "EMOJI_PRESENTATION" => listed(11),
        "EMOJI_MODIFIER" => listed(12),
        "EMOJI_MODIFIER_BASE" => listed(13),
        "EMOJI_COMPONENT" => listed(14),
        "EXTENDED_PICTOGRAPHIC" => listed(15),
        _ => return None,
    })
}

/// What the names of POSIX mean with UNICODE_CHARACTER_CLASS.
pub fn posix(name: &str, fold: bool) -> Option<Set> {
    unicode(match name.to_uppercase().as_str() {
        "ALPHA" => "ALPHABETIC", "LOWER" => "LOWERCASE", "UPPER" => "UPPERCASE", "SPACE" => "WHITE_SPACE", "PUNCT" => "PUNCTUATION", "XDIGIT" => "HEX_DIGIT", "CNTRL" => "CONTROL",
        "ALNUM" => "ALNUM", "DIGIT" => "DIGIT", "BLANK" => "BLANK", "GRAPH" => "GRAPH", "PRINT" => "PRINT", _ => return None,
    }, fold)
}

/// The names that stand alone: categories, POSIX in ASCII, and the methods of Character.
pub fn property(name: &str, fold: bool) -> Option<Set> {
    if fold && matches!(name, "Lu" | "Ll" | "Lt" | "Lower" | "Upper") { return Some(category(CASED)) }
    if let Some(k) = kinds(name) { return Some(category(k)) }
    let ident = |extra: &[usize], kinds: u32| extra.iter().fold(category(LETTER | 1 << 10 | kinds), |s, &n| s.or(&listed(n)));
    let ignorable = || category(1 << 16).or(&Set::new(vec![(0, 8), (14, 27), (127, 159)]));
    Some(match name {
        "L1" => Set::new(vec![(0, 255)]),
        "all" => Set::all(),
        "ASCII" => Set::new(vec![(0, 127)]),
        "Lower" => ascii(&[('a', 'z')]),
        "Upper" => ascii(&[('A', 'Z')]),
        "Alpha" => ascii(&[('a', 'z'), ('A', 'Z')]),
        "Digit" => ascii(&[('0', '9')]),
        "Alnum" => ascii(&[('a', 'z'), ('A', 'Z'), ('0', '9')]),
        "Punct" => ascii(&[('!', '/'), (':', '@'), ('[', '`'), ('{', '~')]),
        "Graph" => ascii(&[('!', '~')]),
        "Print" => ascii(&[(' ', '~')]),
        "Blank" => ascii(&[(' ', ' '), ('\t', '\t')]),
        "Cntrl" => ascii(&[('\0', '\x1f'), ('\x7f', '\x7f')]),
        "XDigit" => ascii(&[('0', '9'), ('a', 'f'), ('A', 'F')]),
        "Space" => ascii(&[('\t', '\r'), (' ', ' ')]),
        "javaLowerCase" => unicode("LOWERCASE", fold)?,
        "javaUpperCase" => unicode("UPPERCASE", fold)?,
        "javaTitleCase" => unicode("TITLECASE", fold)?,
        "javaAlphabetic" => alphabetic(),
        "javaIdeographic" => listed(8),
        "javaDigit" => category(DIGIT),
        "javaDefined" => category(!1),
        "javaLetter" => category(LETTER),
        "javaLetterOrDigit" => category(LETTER | DIGIT),
        "javaJavaIdentifierStart" => category(LETTER | 1 << 10 | 1 << 26 | 1 << 23),
        "javaJavaIdentifierPart" => category(LETTER | DIGIT | 1 << 10 | 1 << 26 | 1 << 23 | 1 << 6 | 1 << 8).or(&ignorable()),
        "javaUnicodeIdentifierStart" => ident(&[16], 0),
        "javaUnicodeIdentifierPart" => ident(&[16, 17], DIGIT | 1 << 23 | 1 << 6 | 1 << 8).or(&ignorable()),
        "javaIdentifierIgnorable" => ignorable(),
        "javaSpaceChar" => category(0b111 << 12),
        "javaWhitespace" => category(0b111 << 12).and(&Set::new(vec![(0xa0, 0xa0), (0x2007, 0x2007), (0x202f, 0x202f)]).not()).or(&Set::new(vec![(9, 13), (28, 31)])),
        "javaISOControl" => Set::new(vec![(0, 31), (127, 159)]),
        "javaMirrored" => listed(9),
        _ => return None,
    })
}

/// The names after `Is`: a property, a name that also stands alone, or a script.
pub fn is(name: &str, fold: bool) -> Option<Set> { unicode(name, fold).or_else(|| property(name, fold)).or_else(|| script(name)) }

/// `Character.toUpperCase` and `toLowerCase`, which give one character for one.
pub fn upper(c: u32) -> u32 {
    if c < 128 { return if (97..123).contains(&c) { c - 32 } else { c } }
    let Some(k) = char::from_u32(c) else { return c };
    let mut u = k.to_uppercase();
    if u.len() == 1 { return u.next().map_or(c, |u| u as u32) }
    match c { 0x1f80..=0x1f87 | 0x1f90..=0x1f97 | 0x1fa0..=0x1fa7 => c + 8, 0x1fb3 | 0x1fc3 | 0x1ff3 => c + 9, _ => c }
}
pub fn lower(c: u32) -> u32 {
    if c < 128 { return if (65..91).contains(&c) { c + 32 } else { c } }
    if c == 0x130 { return 'i' as u32 }
    let mut l = match char::from_u32(c) { Some(k) => k.to_lowercase(), None => return c };
    if l.len() == 1 { l.next().map_or(c, |l| l as u32) } else { c }
}
/// Characters are the same when only their case differs if this is.
pub fn fold(c: u32) -> u32 { lower(upper(c)) }

/// The characters that have another case, with their upper case and what `fold` says.
pub fn cased() -> &'static [(u32, u32, u32)] {
    static CASES: OnceLock<Vec<(u32, u32, u32)>> = OnceLock::new();
    CASES.get_or_init(|| category(CASED | 1 << 6 | 1 << 10 | 1 << 28).0.iter().flat_map(|&(a, b)| a..=b).map(|c| (c, upper(c), fold(c))).filter(|&(c, u, f)| u != c || f != c).collect())
}

/// The character at `at`, of one or two units, and how many.
pub fn char_at(t: &[u16], at: usize) -> (u32, usize) {
    let c = t[at] as u32;
    match t.get(at + 1) { Some(&d) if c & 0xfc00 == 0xd800 && d & 0xfc00 == 0xdc00 => (0x10000 + ((c & 0x3ff) << 10) + (d as u32 & 0x3ff), 2), _ => (c, 1) }
}
/// The character that ends before `at`, which is not the beginning.
pub fn char_before(t: &[u16], at: usize) -> (u32, usize) {
    if at > 1 && t[at - 1] & 0xfc00 == 0xdc00 && t[at - 2] & 0xfc00 == 0xd800 { char_at(t, at - 2) } else { (t[at - 1] as u32, 1) }
}

/// How a character joins with its neighbours in a cluster (what a reader sees as one character).
#[derive(Clone, Copy, PartialEq)]
enum Join { Other, Control, Extend, Joiner, Prepend, Spacing, Flag, L, V, T, LV, LVT }

struct Joins { kinds: Vec<(u32, Join)>, pictures: Set, consonants: Set, signs: Set }

fn joins() -> &'static Joins {
    static JOINS: OnceLock<Joins> = OnceLock::new();
    JOINS.get_or_init(|| {
        const ALL: [Join; 6] = [Join::Other, Join::Control, Join::Extend, Join::Joiner, Join::Prepend, Join::Spacing];
        let mut own: Vec<(u32, u32, Join)> = (0..6).flat_map(|k| listed(18 + k).0.into_iter().map(move |(a, b)| (a, b, ALL[k]))).collect();
        own.extend([(0x1100, 0x115f, Join::L), (0xa960, 0xa97c, Join::L), (0x1160, 0x11a7, Join::V), (0xd7b0, 0xd7c6, Join::V), (0x11a8, 0x11ff, Join::T), (0xd7cb, 0xd7fb, Join::T), (0xac00, 0xd7a3, Join::LV), (0x1f1e6, 0x1f1ff, Join::Flag)]);
        own.sort_unstable_by_key(|o| o.0);
        // Where the tables have nothing of its own for a character, its category tells.
        let (mut kinds, mut i) = (vec![], 0);
        runs(|a, b, k| {
            let guess = match k { 0 | 13..=16 | 19 => Join::Control, 6 | 7 => Join::Extend, 8 => Join::Spacing, _ => Join::Other };
            let mut at = a;
            while at <= b {
                while i < own.len() && own[i].1 < at { i += 1 }
                match own.get(i) {
                    Some(&(from, to, j)) if from <= at => { kinds.push((at, j)); at = to.min(b) + 1 }
                    Some(&(from, ..)) if from <= b => { kinds.push((at, guess)); at = from }
                    _ => { kinds.push((at, guess)); at = b + 1 }
                }
            }
        });
        kinds.dedup_by_key(|k| k.1);
        Joins { kinds, pictures: listed(15), consonants: listed(24), signs: listed(25) }
    })
}

/// Where the cluster that begins at `at` ends.
pub fn cluster(t: &[u16], at: usize, to: usize) -> usize {
    let j = joins();
    let kind = |c: u32| match j.kinds[j.kinds.partition_point(|k| k.0 <= c) - 1].1 { Join::LV if (c - 0xac00) % 28 != 0 => Join::LVT, k => k };
    let (mut c, n) = char_at(t, at);
    let (mut p, mut was, mut picture, mut flags) = (at + n, kind(c), j.pictures.has(c), 0);
    // A consonant, and whether a sign that joins it with the next one has come.
    let (mut consonant, mut sign) = (j.consonants.has(c), false);
    while p < to {
        let (d, n) = char_at(t, p);
        let now = kind(d);
        flags += (was == Join::Flag) as u32;
        let joined = match (was, now) {
            _ if c == 13 && d == 10 => true,
            (Join::Control, _) | (_, Join::Control) => false,
            (_, Join::Extend | Join::Joiner | Join::Spacing) | (Join::Prepend, _) => true,
            (Join::L, Join::L | Join::V | Join::LV | Join::LVT) | (Join::V | Join::LV, Join::V | Join::T) | (Join::T | Join::LVT, Join::T) => true,
            (Join::Joiner, _) if picture && j.pictures.has(d) => true,
            (Join::Flag, Join::Flag) => flags % 2 == 1,
            _ => consonant && sign && j.consonants.has(d),
        };
        if !joined { break }
        if now != Join::Extend && now != Join::Joiner { picture = j.pictures.has(d) }
        if j.signs.has(d) { sign = true } else if now != Join::Extend && now != Join::Joiner || d == 0x200c { (consonant, sign) = (j.consonants.has(d), false) }
        (c, was, p) = (d, now, p + n);
    }
    p
}
