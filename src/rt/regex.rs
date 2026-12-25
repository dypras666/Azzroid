//! Regular expressions as java.util.regex has them, on UTF-16 text: a parser, and a matcher that goes back when something fails.
//! What is found, the groups, `hitEnd` and the messages follow the JDK, also where it is odd. The matcher keeps what it can go
//! back to in a list of its own, never on the machine's stack.
use super::unicode::{self as uni, Set, char_at, char_before};

pub const UNIX_LINES: u32 = 1;
pub const CASE_INSENSITIVE: u32 = 2;
pub const COMMENTS: u32 = 4;
pub const MULTILINE: u32 = 8;
pub const LITERAL: u32 = 16;
pub const DOTALL: u32 = 32;
pub const UNICODE_CASE: u32 = 64;
pub const CANON_EQ: u32 = 128;
pub const UNICODE_CLASS: u32 = 256;

/// No end to the turns of a loop, or to the length of what it matches.
const MANY: u32 = 0x7fff_ffff;
const NONE: u32 = u32::MAX;
/// Groups in groups: deeper than this Java's stack is full too.
const DEEP: u32 = 1000;
/// Entries of twelve bytes to go back to.
const LIMIT: usize = 2 << 20;
/// Steps between two calls that let others run.
const SLICE: u32 = 10_000;

/// Why a pattern does not compile, and where; it has no text when the pattern is nested too deeply.
#[derive(Debug)]
pub struct Fault { pub what: String, pub at: i32 }
/// Why a match did not come to its end: too much to go back to, or what the caller said while others ran.
#[derive(Debug)]
pub enum Halt<E> { Deep, Stop(E) }

type Parsed<T> = Result<T, Fault>;

#[derive(Clone, Copy, PartialEq, Debug)]
enum Mode { Greedy, Lazy, Possessive }
#[derive(Clone, Copy, PartialEq, Debug)]
enum At { Begin, Line, UnixLine, End, Last, UnixLast, LineEnd, UnixLineEnd, Word { not: bool, unicode: bool }, Previous, Cluster }

enum Node {
    Empty,
    Char(u32),
    One(Chars),
    At(At),
    Back(u32, u32),
    Line,
    Cluster,
    Seq(Vec<usize>),
    Either(Vec<usize>),
    /// A group with its number; 0 when it does not capture.
    Group(usize, u32),
    Atomic(usize),
    Look { body: usize, ahead: bool, not: bool },
    /// `sign`: once or not at all, which is a choice and not a loop.
    Loop { body: usize, min: u32, max: u32, mode: Mode, sign: bool },
}

/// What is known about a part of a pattern: its length in characters, and whether there is only one way to match it.
/// `open`: the JDK counts nothing after it. That shows in what a search looks at near the end of the text.
#[derive(Clone, Copy)]
struct Info { min: u32, max: u32, fixed: bool, open: bool }

/// Characters, and whether some take two units (or were written in a way that the JDK takes for such).
#[derive(Clone, PartialEq)]
struct Chars { low: [u64; 4], set: Set, wide: bool }
impl Chars {
    fn new(set: Set, wide: bool) -> Chars {
        let mut low = [0; 4];
        for &(a, b) in set.ranges() { for c in a..=b.min(255) { low[c as usize / 64] |= 1 << (c % 64) } }
        Chars { low, wide: wide || set.ranges().last().is_some_and(|r| r.1 >= 0xd800), set }
    }
    fn or(self, o: &Chars) -> Chars { Chars::new(self.set.or(&o.set), self.wide || o.wide) }
    #[inline(always)]
    fn has(&self, c: u32) -> bool { if c < 256 { self.low[c as usize / 64] >> (c % 64) & 1 != 0 } else { self.set.has(c) } }
    /// The one character that it consists of, if that takes one unit.
    fn single(&self) -> Option<u16> { match self.set.ranges() { &[(a, b)] if a == b && a < 0xd800 => Some(a as u16), _ => None } }
}

enum Escape { Char(u32), Class(Chars), Node(Node) }

struct Parser { t: Vec<u32>, n: usize, at: usize, flags: u32, nodes: Vec<Node>, info: Vec<Info>, names: Vec<(String, u32)>, groups: u32, refers: bool, depth: u32 }

fn ch(c: u32) -> char { char::from_u32(c).unwrap_or('\u{fffd}') }
fn digit(c: u32) -> bool { (48..58).contains(&c) }
fn hex(c: u32) -> Option<u32> { ch(c).to_digit(16) }
fn latin(c: u32) -> bool { c < 128 && ch(c).is_ascii_alphabetic() }

/// Writes `\Q…\E` as single escapes, so that nothing after this needs to know it.
fn unquote(t: Vec<u32>) -> Vec<u32> {
    const SLASH: u32 = '\\' as u32;
    let (mut v, mut i, mut quoted, mut first) = (Vec::with_capacity(t.len()), 0, false, false);
    while i < t.len() {
        let (c, next) = (t[i], t.get(i + 1).copied());
        i += 1;
        if !quoted {
            if c != SLASH { v.push(c); continue }
            if next == Some('Q' as u32) { (quoted, first) = (true, true); i += 1; continue }
            v.push(c);
            if let Some(d) = next { v.push(d); i += 1 }
            continue
        }
        if c == SLASH && next == Some('E' as u32) { quoted = false; i += 1; continue }
        // A digit could belong to an escape before the quotation.
        if digit(c) && first { v.extend([SLASH, 'x' as u32, '3' as u32]) } else if c < 128 && !ch(c).is_ascii_alphanumeric() { v.push(SLASH) }
        v.push(c);
        first = false;
    }
    v
}

impl Parser {
    fn has(&self, flag: u32) -> bool { self.flags & flag != 0 }
    fn fault<T>(&self, what: impl Into<String>) -> Parsed<T> { Err(Fault { what: what.into(), at: self.at as i32 - 1 }) }
    fn raw(&self, i: usize) -> u32 { self.t.get(i).copied().unwrap_or(0) }

    /// The character at the cursor, which first passes blanks and remarks if they do not count.
    fn peek(&mut self) -> u32 {
        while self.has(COMMENTS) && self.at < self.n {
            match self.raw(self.at) {
                9..=13 | 32 => self.at += 1,
                35 => { self.at += 1; while self.at < self.n && !self.ends_line(self.raw(self.at)) { self.at += 1 } }
                _ => break,
            }
        }
        self.raw(self.at)
    }
    fn next(&mut self) -> u32 { self.at += 1; self.peek() }
    fn read(&mut self) -> u32 { let c = self.peek(); self.at += 1; c }
    /// The character after the one at the cursor, which is behind both then.
    fn skip(&mut self) -> u32 { self.at += 2; self.raw(self.at - 1) }
    fn ends_line(&self, c: u32) -> bool { c == 10 || !self.has(UNIX_LINES) && matches!(c, 13 | 0x85 | 0x2028 | 0x2029) }

    fn node(&mut self, n: Node) -> usize {
        let i = |k: usize| self.info[k];
        let new = |min, max, fixed| Info { min, max, fixed, open: false };
        let info = match &n {
            Node::Empty | Node::At(_) | Node::Look { .. } => new(0, 0, true),
            Node::Char(_) | Node::One(_) => new(1, 1, true),
            Node::Back(..) => new(0, MANY, true),
            Node::Line => new(1, 2, true),
            Node::Cluster => new(1, MANY, true),
            Node::Seq(v) => v.iter().fold(new(0, 0, true), |a, &k| Info { min: if a.open { a.min } else { a.min.saturating_add(i(k).min).min(MANY) }, max: a.max.saturating_add(i(k).max).min(MANY), fixed: a.fixed && i(k).fixed, open: a.open || i(k).open }),
            Node::Either(v) => v.iter().fold(new(MANY, 0, false), |a, &k| new(a.min.min(i(k).min), a.max.max(i(k).max), false)),
            &Node::Group(b, _) => i(b),
            &Node::Atomic(b) => Info { open: false, ..i(b) },
            &Node::Loop { body, min, max, mode, sign } => {
                let (b, group) = (i(body), matches!(self.nodes[body], Node::Group(..)) && mode != Mode::Possessive && !sign);
                let most = if b.max == 0 { 0 } else { b.max.saturating_mul(max).min(MANY) };
                if group && !b.fixed { Info { min: 0, max: most, fixed: false, open: true } } else { new(b.min.saturating_mul(min).min(MANY), most, b.fixed && min == max && !sign) }
            }
        };
        self.nodes.push(n);
        self.info.push(info);
        self.nodes.len() - 1
    }

    fn either(&mut self) -> Parsed<usize> {
        self.depth += 1;
        if self.depth > DEEP { return Err(Fault { what: String::new(), at: 0 }) }
        let mut v = vec![self.sequence()?];
        while self.peek() == '|' as u32 { self.next(); v.push(self.sequence()?); }
        self.depth -= 1;
        Ok(if v.len() == 1 { v[0] } else { self.node(Node::Either(v)) })
    }

    fn sequence(&mut self) -> Parsed<usize> {
        let mut v = vec![];
        loop {
            let c = self.peek();
            let n = match ch(c) {
                '(' => { if let Some(n) = self.group()? { v.push(n) } continue }
                '|' | ')' => break,
                '\0' if self.at >= self.n => break,
                '?' | '*' | '+' => { self.next(); return self.fault(format!("Dangling meta character '{}'", ch(c))) }
                // A loop over nothing: Java takes `{2}` where a character should be.
                '{' => Node::Empty,
                '[' => Node::One(self.class(true)?),
                '\\' if matches!(ch(self.raw(self.at + 1)), 'p' | 'P') => { self.at += 1; Node::One(self.family()?) }
                '\\' => match self.escape(false, false)? { Escape::Char(c) => self.letter(c), Escape::Class(s) => Node::One(s), Escape::Node(n) => n },
                '^' => { self.next(); Node::At(if !self.has(MULTILINE) { At::Begin } else if self.has(UNIX_LINES) { At::UnixLine } else { At::Line }) }
                '$' => { self.next(); Node::At(match (self.has(MULTILINE), self.has(UNIX_LINES)) { (false, false) => At::Last, (false, true) => At::UnixLast, (true, false) => At::LineEnd, _ => At::UnixLineEnd }) }
                '.' => { self.next(); Node::One(Chars::new(self.dot(), true)) }
                _ => { self.next(); self.letter(c) }
            };
            let n = self.node(n);
            let n = self.repeated(n)?;
            v.push(n);
        }
        Ok(if v.len() == 1 { v[0] } else { self.node(Node::Seq(v)) })
    }
    fn dot(&self) -> Set {
        if self.has(DOTALL) { return Set::all() }
        Set::new(if self.has(UNIX_LINES) { vec![(10, 10)] } else { vec![(10, 10), (13, 13), (0x85, 0x85), (0x2028, 0x2029)] }).not()
    }
    fn letter(&self, c: u32) -> Node { let s = self.single(c); if s.set == Set::one(c) && c & !0x7ff != 0xd800 { Node::Char(c) } else { Node::One(s) } }

    /// One character, or all that differ from it only in case.
    fn single(&self, c: u32) -> Chars {
        let s = if !self.has(CASE_INSENSITIVE) { vec![] }
            else if self.has(UNICODE_CASE) { let f = uni::fold(c); uni::cased().iter().filter(|k| k.2 == f).map(|k| (k.0, k.0)).chain([(f, f)]).collect() }
            else if latin(c) { vec![(c ^ 32, c ^ 32)] } else { vec![] };
        Chars::new(Set::new(s).or(&Set::one(c)), false)
    }
    fn range(&self, a: u32, b: u32) -> Chars {
        let (has, mut v) = (|c: u32| a <= c && c <= b, vec![(a, b)]);
        if self.has(CASE_INSENSITIVE) {
            if self.has(UNICODE_CASE) { v.extend(uni::cased().iter().filter(|k| has(k.1) || has(k.2)).map(|k| (k.0, k.0))) }
            else { v.extend((0..128).filter(|&c| latin(c) && has(c ^ 32)).map(|c| (c, c))) }
        }
        Chars::new(Set::new(v), self.has(CASE_INSENSITIVE))
    }

    /// The quantifiers after something.
    fn repeated(&mut self, body: usize) -> Parsed<usize> {
        let (min, max, sign) = match ch(self.peek()) {
            '?' => { self.next(); (0, 1, true) }
            '*' => { self.next(); (0, MANY, false) }
            '+' => { self.next(); (1, MANY, false) }
            '{' => {
                let c = self.skip();
                if !digit(c) { return self.fault("Illegal repetition") }
                let (min, mut c) = self.number(c)?;
                let mut max = min;
                if c == ',' as u32 {
                    c = self.read();
                    if digit(c) { (max, c) = self.number(c)? } else if c == '}' as u32 { max = MANY }
                }
                if c != '}' as u32 { return self.fault("Unclosed counted closure") }
                if max < min { return self.fault("Illegal repetition range") }
                (min, max, (min, max) == (0, 1))
            }
            _ => return Ok(body),
        };
        let mode = match ch(self.peek()) { '?' => Mode::Lazy, '+' => Mode::Possessive, _ => Mode::Greedy };
        if mode != Mode::Greedy { self.next(); }
        Ok(self.node(Node::Loop { body, min, max, mode, sign }))
    }
    /// A number that begins with this digit, and the character after it.
    fn number(&mut self, mut c: u32) -> Parsed<(u32, u32)> {
        let mut n = 0u32;
        while digit(c) {
            n = match n.checked_mul(10).and_then(|n| n.checked_add(c - 48)) { Some(n) if n <= MANY => n, _ => return self.fault("Illegal repetition range") };
            c = self.read();
        }
        Ok((n, c))
    }

    /// A group, with its quantifiers. Nothing for `(?i)`, which only changes the flags.
    fn group(&mut self) -> Parsed<Option<usize>> {
        let flags = self.flags;
        let c = self.next();
        let node = if c != '?' as u32 { self.capture()? } else {
            match ch(self.skip()) {
                ':' => Node::Group(self.either()?, 0),
                '=' => Node::Look { body: self.either()?, ahead: true, not: false },
                '!' => Node::Look { body: self.either()?, ahead: true, not: true },
                '>' => Node::Atomic(self.either()?),
                '<' => match ch(self.read()) {
                    c @ ('=' | '!') => {
                        let body = self.either()?;
                        let mut s = Study { max: 0, known: true };
                        self.study(body, &mut s);
                        if !s.known { return self.fault("Look-behind group does not have an obvious maximum length") }
                        Node::Look { body, ahead: false, not: c == '!' }
                    }
                    c => {
                        let name = self.name(c as u32)?;
                        if self.names.iter().any(|n| n.0 == name) { return self.fault(format!("Named capturing group <{name}> is already defined")) }
                        self.names.push((name, self.groups + 1));
                        self.capture()?
                    }
                },
                '$' | '@' => return self.fault("Unknown group type"),
                _ => {
                    self.at -= 1;
                    self.switches();
                    match ch(self.read()) { ')' => return Ok(None), ':' => Node::Group(self.either()?, 0), _ => return self.fault("Unknown inline modifier") }
                }
            }
        };
        if self.read() != ')' as u32 { return self.fault("Unclosed group") }
        self.flags = flags;
        let n = self.node(node);
        self.repeated(n).map(Some)
    }
    fn capture(&mut self) -> Parsed<Node> { self.groups += 1; let n = self.groups; Ok(Node::Group(self.either()?, n)) }
    fn name(&mut self, mut c: u32) -> Parsed<String> {
        if !latin(c) { return self.fault("capturing group name does not start with a Latin letter") }
        let mut s = String::new();
        while latin(c) || digit(c) { s.push(ch(c)); c = self.read(); }
        if c != '>' as u32 { return self.fault("named capturing group is missing trailing '>'") }
        Ok(s)
    }
    fn switches(&mut self) {
        let mut off = false;
        loop {
            let f = match ch(self.peek()) {
                'i' => CASE_INSENSITIVE, 'm' => MULTILINE, 's' => DOTALL, 'd' => UNIX_LINES, 'u' => UNICODE_CASE, 'c' => CANON_EQ, 'x' => COMMENTS,
                'U' => if off { UNICODE_CLASS } else { UNICODE_CLASS | UNICODE_CASE },
                '-' if !off => { off = true; 0 }
                _ => return,
            };
            if off { self.flags &= !f } else { self.flags |= f }
            self.next();
        }
    }

    /// How long a part can be, as the JDK counts it: that decides which look-behinds it takes.
    fn study(&self, n: usize, s: &mut Study) {
        match &self.nodes[n] {
            Node::Empty | Node::At(_) | Node::Look { .. } => {}
            Node::Char(_) | Node::One(_) | Node::Cluster => s.max = s.max.wrapping_add(1),
            Node::Line => s.max = s.max.wrapping_add(2),
            Node::Back(..) => s.known = false,
            Node::Seq(v) => for &k in v { self.study(k, s) },
            Node::Either(v) => {
                let mut most = -1;
                for &k in v { let mut a = Study { max: 0, known: true }; self.study(k, &mut a); most = most.max(a.max); s.known &= a.known; }
                s.max = s.max.wrapping_add(most);
            }
            &Node::Group(b, _) | &Node::Atomic(b) => self.study(b, s),
            &Node::Loop { body, max, mode, sign, .. } => {
                let one = matches!(self.nodes[body], Node::Char(_) | Node::One(_));
                if one && max == MANY && mode == Mode::Greedy { s.max = s.max.wrapping_add(MANY as i32); return }
                let mut a = Study { max: 0, known: true };
                self.study(body, &mut a);
                if matches!(self.nodes[body], Node::Group(..)) && mode != Mode::Possessive && !sign && !self.info[body].fixed { s.known = false }
                let most = a.max.wrapping_mul(max as i32).wrapping_add(s.max);
                s.known &= a.known && (sign || most >= s.max);
                s.max = most;
            }
        }
    }

    /// What a backslash begins; the cursor is on it. `range`: a character is wanted, for one end of a range.
    fn escape(&mut self, class: bool, range: bool) -> Parsed<Escape> {
        let c = self.skip();
        let unicode = self.has(UNICODE_CLASS);
        let set = |s: Set| Ok(Escape::Class(Chars::new(s, unicode)));
        let kind = |name: &str| { let s = if unicode { uni::posix(name, false) } else { uni::property(name, false) }; Chars::new(s.unwrap_or_default(), unicode) };
        let not = |s: Chars| Ok(Escape::Class(Chars::new(s.set.not(), true)));
        let word = || if unicode { Chars::new(uni::is("Word", false).unwrap_or_default(), true) } else { Chars::new(uni::property("Alnum", false).unwrap_or_default().or(&Set::one('_' as u32)), false) };
        const ACROSS: [(u32, u32); 8] = [(9, 9), (32, 32), (0xa0, 0xa0), (0x1680, 0x1680), (0x180e, 0x180e), (0x2000, 0x200a), (0x202f, 0x202f), (0x205f, 0x205f)];
        let across = || Set::new(ACROSS.into_iter().chain([(0x3000, 0x3000)]).collect());
        let down = || Set::new(vec![(10, 13), (0x85, 0x85), (0x2028, 0x2029)]);
        let at = |a: At| Ok(Escape::Node(Node::At(a)));
        match ch(c) {
            '0' => self.octal().map(Escape::Char),
            'a' => Ok(Escape::Char(7)), 'e' => Ok(Escape::Char(27)), 'f' => Ok(Escape::Char(12)), 'n' => Ok(Escape::Char(10)), 'r' => Ok(Escape::Char(13)), 't' => Ok(Escape::Char(9)),
            'c' => if self.at < self.n { let c = self.read(); Ok(Escape::Char(c ^ 64)) } else { self.fault("Illegal control escape sequence") },
            'u' => self.unit().and_then(|c| {
                let back = self.at;
                if c & !0x3ff == 0xd800 && self.read() == '\\' as u32 && self.read() == 'u' as u32 {
                    let d = self.unit()?;
                    if d & !0x3ff == 0xdc00 { return Ok(Escape::Char(0x10000 + ((c & 0x3ff) << 10) + (d & 0x3ff))) }
                }
                self.at = back;
                Ok(Escape::Char(c))
            }),
            'x' => self.hexadecimal().map(Escape::Char),
            'N' => self.called(),
            'v' if range => Ok(Escape::Char(11)),
            'd' => Ok(Escape::Class(kind("Digit"))), 'D' => not(kind("Digit")),
            's' => Ok(Escape::Class(kind("Space"))), 'S' => not(kind("Space")),
            'w' => Ok(Escape::Class(word())), 'W' => not(word()),
            'h' => set(across()), 'H' => set(across().not()),
            'v' => set(down()), 'V' => set(down().not()),
            '1'..='9' if !class => {
                let mut n = c - 48;
                loop { let d = self.peek(); if !digit(d) || n * 10 + d - 48 > self.groups { break } n = n * 10 + d - 48; self.at += 1; }
                Ok(Escape::Node(self.back(n)))
            }
            'k' if !class => {
                if self.read() != '<' as u32 { return self.fault("\\k is not followed by '<' for named capturing group") }
                let c = self.read();
                let name = self.name(c)?;
                match self.names.iter().find(|n| n.0 == name) { Some(&(_, n)) => Ok(Escape::Node(self.back(n))), None => self.fault(format!("named capturing group <{name}> does not exist")) }
            }
            'A' if !class => at(At::Begin), 'z' if !class => at(At::End), 'G' if !class => at(At::Previous),
            'Z' if !class => at(if self.has(UNIX_LINES) { At::UnixLast } else { At::Last }),
            'b' if !class && self.peek() == '{' as u32 && self.raw(self.at + 1) == 'g' as u32 => { self.at += 2; if self.read() == '}' as u32 { at(At::Cluster) } else { self.fault("Illegal/unsupported escape sequence") } }
            'b' | 'B' if !class => at(At::Word { not: c == 'B' as u32, unicode }),
            'R' if !class => Ok(Escape::Node(Node::Line)), 'X' if !class => Ok(Escape::Node(Node::Cluster)),
            _ if latin(c) => self.fault("Illegal/unsupported escape sequence"),
            _ => Ok(Escape::Char(c)),
        }
    }
    fn back(&mut self, group: u32) -> Node { self.refers = true; Node::Back(group, self.flags & (CASE_INSENSITIVE | UNICODE_CASE)) }
    fn octal(&mut self) -> Parsed<u32> {
        let mut v = self.read().wrapping_sub(48);
        if v > 7 { return self.fault("Illegal octal escape sequence") }
        for most in [31, 31] { let d = self.read().wrapping_sub(48); if d > 7 || v > most { self.at -= 1; break } v = v * 8 + d; }
        Ok(v)
    }
    fn unit(&mut self) -> Parsed<u32> {
        let mut v = 0;
        for _ in 0..4 { let c = self.read(); match hex(c) { Some(d) => v = v * 16 + d, None => return self.fault("Illegal Unicode escape sequence") } }
        Ok(v)
    }
    fn hexadecimal(&mut self) -> Parsed<u32> {
        let c = self.read();
        if let Some(a) = hex(c) { let d = self.read(); if let Some(b) = hex(d) { return Ok(a * 16 + b) } }
        else if c == '{' as u32 && hex(self.peek()).is_some() {
            let mut v = 0;
            loop {
                let c = self.read();
                let Some(d) = hex(c) else { return if c == '}' as u32 { Ok(v) } else { self.fault("Unclosed hexadecimal escape sequence") } };
                v = v * 16 + d;
                if v > uni::LAST { return self.fault("Hexadecimal codepoint is too big") }
            }
        }
        self.fault("Illegal hexadecimal escape sequence")
    }
    /// `\N{…}`: the names of characters are not here, they would take half a megabyte.
    fn called(&mut self) -> Parsed<Escape> {
        if self.read() != '{' as u32 { return self.fault("Illegal character name escape sequence") }
        let from = self.at;
        while self.read() != '}' as u32 { if self.at >= self.n { return self.fault("Unclosed character name escape sequence") } }
        let name: String = self.t[from..self.at - 1].iter().map(|&c| ch(c)).collect();
        self.fault(format!("Unknown character name [{name}]"))
    }

    /// `\p{…}`; the cursor is on the p.
    fn family(&mut self) -> Parsed<Chars> {
        let not = self.raw(self.at) == 'P' as u32;
        let name: String = if self.next() == '{' as u32 {
            self.next();
            let from = self.at;
            while self.read() != '}' as u32 { if self.at > self.n { return self.fault("Unclosed character family") } }
            if self.at - from < 2 { return self.fault("Empty character family") }
            self.t[from..self.at - 1].iter().map(|&c| ch(c)).collect()
        } else { let c = self.read(); ch(c).to_string() };
        let fold = self.has(CASE_INSENSITIVE);
        let set = if let Some((key, value)) = name.split_once('=') {
            let key = key.to_lowercase();
            match &*key { "sc" | "script" => uni::script(value), "blk" | "block" => uni::block(value), "gc" | "general_category" => uni::property(value, fold), _ => None }
                .ok_or(format!("Unknown Unicode property {{name=<{key}>, value=<{value}>}}"))
        } else {
            if let Some(b) = name.strip_prefix("In") { uni::block(b) } else if let Some(n) = name.strip_prefix("Is") { uni::is(n, fold) }
            else { if self.has(UNICODE_CLASS) { uni::posix(&name, fold) } else { None }.or_else(|| uni::property(&name, fold)) }
                .ok_or(format!("Unknown character property name {{{name}}}"))
        };
        match set { Err(e) => self.fault(e), Ok(s) => { let wide = not || s.ranges().last().is_some_and(|r| r.1 > 127); Ok(Chars::new(if not { s.not() } else { s }, wide)) } }
    }

    /// A class; the cursor is on its bracket. Without `whole` it is what stands after `&&`, up to the bracket at the end.
    fn class(&mut self, whole: bool) -> Parsed<Chars> {
        self.depth += 1;
        if self.depth > DEEP { return Err(Fault { what: String::new(), at: 0 }) }
        let join = |a: Option<Chars>, b: Chars| Some(match a { Some(a) => a.or(&b), None => b });
        // Single characters below 256 are collected on their own; after `&&` the JDK adds the ones from before it again.
        let (mut set, mut low, mut fresh, mut not, mut last) = (None, Chars::new(Set::default(), false), false, false, None);
        let mut c = self.next();
        let first = self.at;
        loop {
            match ch(c) {
                '^' if self.at == first && self.raw(self.at - 1) == '[' as u32 => { not = true; c = self.next(); continue }
                '[' => { let s = self.class(true)?; last = Some(s.clone()); set = join(set, s); c = self.peek(); continue }
                '&' => {
                    if self.next() == '&' as u32 {
                        let mut right = None;
                        c = self.next();
                        while c != ']' as u32 && c != '&' as u32 {
                            if c != '[' as u32 { self.at -= 1 }
                            right = join(right, self.class(c == '[' as u32)?);
                            c = self.peek();
                        }
                        if fresh { if set.is_none() { last = Some(low.clone()) } set = join(set, low.clone()); fresh = false }
                        if right.is_some() { last = right.clone() }
                        set = match (set, &last) {
                            (None, _) => match right { Some(r) => Some(r), None => return self.fault("Bad class syntax") },
                            (Some(a), Some(b)) => Some(Chars::new(a.set.and(&b.set), a.wide || b.wide)),
                            (a, None) => a,
                        };
                        continue
                    }
                    self.at -= 1;
                }
                '\0' if self.at >= self.n => return self.fault("Unclosed character class"),
                ']' if set.is_some() || fresh => {
                    if whole { self.next(); }
                    if fresh { set = join(set, low) }
                    self.depth -= 1;
                    let s = set.unwrap_or_else(|| Chars::new(Set::default(), false));
                    return Ok(if not { Chars::new(s.set.not(), true) } else { s })
                }
                _ => {}
            }
            last = self.span(&mut low)?;
            match last.clone() { Some(s) => set = join(set, s), None => fresh = true }
            c = self.peek();
        }
    }
    /// One character of a class, a range or an escape; characters below 256 only go to `low`.
    fn span(&mut self, low: &mut Chars) -> Parsed<Option<Chars>> {
        let mut c = self.peek();
        if c == '\\' as u32 {
            if matches!(ch(self.raw(self.at + 1)), 'p' | 'P') { self.at += 1; return self.family().map(Some) }
            let range = self.raw(self.at + 2) == '-' as u32;
            match self.escape(true, range)? { Escape::Char(k) => c = k, Escape::Class(s) => return Ok(Some(s)), Escape::Node(_) => {} }
        } else { self.next(); }
        if self.peek() == '-' as u32 && !matches!(ch(self.raw(self.at + 1)), '[' | ']') {
            let mut end = Some(self.next());
            if end == Some('\\' as u32) { end = match self.escape(true, true)? { Escape::Char(k) => Some(k), _ => None } } else { self.next(); }
            return match end { Some(end) if end >= c => Ok(Some(self.range(c, end))), _ => self.fault("Illegal character range") }
        }
        let s = self.single(c);
        if c > 255 { return Ok(Some(s)) }
        *low = Chars::new(low.set.or(&s.set), false);
        Ok(None)
    }
}

/// The JDK's count of the greatest length, which goes over in its own way.
struct Study { max: i32, known: bool }

#[derive(Clone, Copy, Debug)]
enum Op {
    Char(u16),
    /// Units of `text`: where, and how many.
    Text(u32, u32),
    One(u32),
    /// A loop over one set, which needs one entry for all its turns.
    Run(u32),
    /// Tries what follows, and then the other place.
    Fork(u32),
    Jump(u32),
    /// Keeps the position where a group begins; `Open` can be undone, which a loop needs.
    Open(u32),
    Mark(u32),
    Close(u32, u32),
    /// A loop whose turns can be tried again in another way: its beginning, and the end of each turn.
    Each(u32),
    Again(u32),
    /// A loop whose turns are final once they are over.
    Many(u32),
    More(u32),
    Hold,
    Cut,
    Ahead { not: bool, nested: bool, end: u32 },
    AheadEnd,
    Behind(u32),
    BehindEnd,
    Back(u32, u32),
    At(At),
    Cluster,
    Done,
}

/// What a match of the rest can begin with, as far as it helps a loop before it.
#[derive(Clone, Copy, PartialEq, Debug)]
enum Then { Anything, Char(u16), Else }

struct Loop { set: u32, min: u32, max: u32, mode: Mode, then: Then, count: u32, begin: u32, group: u32, body: u32, exit: u32, memo: u32, save: bool }
struct Behind { min: u32, max: u32, not: bool, end: u32, slot: u32 }
/// Where a search can begin.
enum Start { Anywhere, Fixed, Char(u16), One(u32) }

pub struct Regex {
    pub flags: u32,
    pub groups: usize,
    pub names: Vec<(String, u32)>,
    ops: Vec<Op>, text: Vec<u16>, sets: Vec<Chars>, loops: Vec<Loop>, behinds: Vec<Behind>,
    slots: usize, memos: usize, min: usize, start: Start, wide: bool, late: bool,
}

/// Makes the steps of the matcher from the nodes of the parser.
struct Maker { p: Parser, r: Regex, slot: u32, looped: bool, repeated: bool, ahead: bool }

impl Maker {
    fn op(&mut self, o: Op) -> usize { self.r.ops.push(o); self.r.ops.len() - 1 }
    fn here(&self) -> u32 { self.r.ops.len() as u32 }
    fn new_slot(&mut self) -> u32 { self.slot += 1; self.slot - 1 }
    fn set(&mut self, s: Chars) -> u32 {
        if s.wide { self.r.wide = true }
        if let Some(i) = self.r.sets.iter().rev().take(16).position(|k| *k == s) { return (self.r.sets.len() - 1 - i) as u32 }
        self.r.sets.push(s);
        self.r.sets.len() as u32 - 1
    }
    fn one(&mut self, s: Chars) { match s.single() { Some(c) if !s.wide => self.op(Op::Char(c)), _ => { let s = self.set(s); self.op(Op::One(s)) } }; }

    /// The set of a part that is always one character.
    fn single(&self, n: usize) -> Option<Chars> {
        match &self.p.nodes[n] {
            &Node::Char(c) => Some(Chars::new(Set::one(c), false)),
            Node::One(s) => Some(s.clone()),
            &Node::Group(b, 0) => self.single(b),
            Node::Either(v) => v.iter().map(|&k| self.single(k)).reduce(|a, b| Some(a?.or(&b?)))?,
            _ => None,
        }
    }

    fn emit(&mut self, n: usize) {
        match std::mem::replace(&mut self.p.nodes[n], Node::Empty) {
            Node::Empty => {}
            Node::Char(c) => self.word(&[c]),
            Node::One(s) => self.one(s),
            Node::At(a) => { self.op(Op::At(a)); }
            Node::Back(g, f) => { self.op(Op::Back(g, f)); }
            Node::Line => {
                let fork = self.op(Op::Fork(0));
                self.word(&[13, 10]);
                let jump = self.op(Op::Jump(0));
                self.r.ops[fork] = Op::Fork(self.here());
                self.one(Chars::new(Set::new(vec![(10, 13), (0x85, 0x85), (0x2028, 0x2029)]), false));
                self.r.ops[jump] = Op::Jump(self.here());
            }
            Node::Cluster => { self.op(Op::Cluster); }
            Node::Seq(v) => {
                let mut word = vec![];
                for k in v {
                    if let Node::Char(c) = self.p.nodes[k] { word.push(c); continue }
                    self.word(&std::mem::take(&mut word));
                    self.emit(k);
                }
                self.word(&word);
            }
            Node::Either(v) => {
                let one = v.iter().map(|&k| self.single(k)).reduce(|a, b| Some(a?.or(&b?)));
                if let Some(Some(s)) = one { return self.one(s) }
                let (mut jumps, last) = (vec![], v.len() - 1);
                for (i, k) in v.into_iter().enumerate() {
                    if i == last { self.emit(k); break }
                    let fork = self.op(Op::Fork(0));
                    self.emit(k);
                    jumps.push(self.op(Op::Jump(0)));
                    self.r.ops[fork] = Op::Fork(self.here());
                }
                for j in jumps { self.r.ops[j] = Op::Jump(self.here()) }
            }
            Node::Group(b, 0) => self.emit(b),
            Node::Group(b, g) => {
                let slot = self.new_slot();
                self.op(if self.looped { Op::Open(slot) } else { Op::Mark(slot) });
                self.emit(b);
                self.op(Op::Close(g, slot));
            }
            Node::Atomic(b) => self.atomic(b),
            Node::Look { body, ahead: true, not } => {
                let (at, nested) = (self.op(Op::Hold), self.ahead);
                self.ahead = true;
                self.apart(body);
                self.ahead = nested;
                let end = self.op(Op::AheadEnd) as u32;
                self.r.ops[at] = Op::Ahead { not, nested, end };
            }
            Node::Look { body, not, .. } => {
                let (slot, info) = (self.new_slot(), self.p.info[body]);
                self.new_slot();
                self.r.behinds.push(Behind { min: info.min, max: info.max, not, end: 0, slot });
                let b = self.r.behinds.len() - 1;
                self.op(Op::Behind(b as u32));
                self.apart(body);
                self.r.behinds[b].end = self.op(Op::BehindEnd) as u32;
            }
            Node::Loop { body, min, max, mode, sign } => self.repeat(body, min, max, mode, sign),
        }
    }
    fn word(&mut self, w: &[u32]) {
        let from = self.r.text.len();
        for &c in w { if c > 0xffff { self.r.wide = true; self.r.text.extend([(0xd7c0 + (c >> 10)) as u16, (0xdc00 + (c & 0x3ff)) as u16]) } else { self.r.text.push(c as u16) } }
        let n = self.r.text.len() - from;
        if n == 1 { if let Some(c) = self.r.text.pop() { self.op(Op::Char(c)); } } else if n > 0 { self.op(Op::Text(from as u32, n as u32)); }
    }
    /// A part that nothing goes back into once it is over: what it keeps needs no undoing by a loop around it.
    fn apart(&mut self, body: usize) { let l = std::mem::replace(&mut self.looped, false); self.emit(body); self.looped = l; }
    fn atomic(&mut self, body: usize) { self.op(Op::Hold); self.apart(body); self.op(Op::Cut); }

    fn repeat(&mut self, body: usize, min: u32, max: u32, mode: Mode, sign: bool) {
        if max == 0 || matches!(self.p.nodes[body], Node::Empty) { return }
        let mut l = Loop { set: 0, min, max, mode, then: Then::Anything, count: 0, begin: 0, group: 0, body: 0, exit: 0, memo: NONE, save: self.looped };
        let id = self.r.loops.len();
        if let Some(s) = self.single(body) {
            if (min, max) == (1, 1) { return self.one(s) }
            l.set = self.set(s);
            self.r.loops.push(l);
            self.op(Op::Run(id as u32));
            return
        }
        let repeated = std::mem::replace(&mut self.repeated, true);
        let group = match self.p.nodes[body] { Node::Group(b, g) if mode != Mode::Possessive => Some((b, g)), _ => None };
        if sign && mode != Mode::Possessive {
            let fork = self.op(Op::Fork(0));
            let jump = (mode == Mode::Lazy).then(|| { let j = self.op(Op::Jump(0)); self.r.ops[fork] = Op::Fork(self.here()); j });
            if group.is_some() { self.emit(body) } else { self.atomic(body) }
            let end = self.here();
            match jump { Some(j) => self.r.ops[j] = Op::Jump(end), None => self.r.ops[fork] = Op::Fork(end) }
        } else if let Some((b, g)) = group.filter(|&(b, _)| !self.p.info[b].fixed) {
            // Its turns can be tried in other ways, so the group and the number of turns have to be undone.
            (l.count, l.begin, l.group) = (self.new_slot(), self.new_slot(), g);
            if mode == Mode::Greedy && max == MANY && !repeated && !self.p.refers { l.memo = self.r.memos as u32; self.r.memos += 1 }
            let begin = l.begin;
            self.r.loops.push(l);
            self.op(Op::Each(id as u32));
            self.r.loops[id].body = self.here();
            self.op(Op::Open(begin));
            let looped = std::mem::replace(&mut self.looped, true);
            self.emit(b);
            self.looped = looped;
            if g > 0 { self.op(Op::Close(g, begin)); }
            self.op(Op::Again(id as u32));
            self.r.loops[id].exit = self.here();
        } else {
            let (b, g) = group.unwrap_or((body, 0));
            (l.count, l.group) = (self.new_slot(), g);
            if self.looped && g > 0 && mode == Mode::Greedy && min < max { self.r.late = true }
            self.r.loops.push(l);
            self.op(Op::Many(id as u32));
            self.r.loops[id].body = self.here();
            self.apart(b);
            self.op(Op::More(id as u32));
            self.r.loops[id].exit = self.here();
        }
        self.repeated = repeated;
    }

    /// The characters that a match can begin with when it goes on at `pc`. Nothing if it can be over without one, or if it
    /// cannot be told, or if looking at another character there would show (at the end of the text, or in a look-ahead).
    fn first(&self, mut pc: usize, seen: &mut Vec<usize>) -> Option<Set> {
        loop {
            if seen.contains(&pc) { return Some(Set::default()) }
            if seen.len() > 64 { return None }
            seen.push(pc);
            let both = |a: u32, b: u32, seen: &mut Vec<usize>| Some(self.first(a as usize, seen)?.or(&self.first(b as usize, seen)?));
            let inner = |l: &Loop, seen: &mut Vec<usize>| if l.min > 0 { self.first(l.body as usize, seen) } else { both(l.body, l.exit, seen) };
            match self.r.ops[pc] {
                Op::Char(c) => return Some(Set::one(c as u32)),
                Op::Text(at, _) => return Some(Set::one(char_at(&self.r.text, at as usize).0)),
                Op::One(s) => return Some(self.r.sets[s as usize].set.clone()),
                Op::Run(l) => { let l = &self.r.loops[l as usize]; let s = &self.r.sets[l.set as usize].set; return if l.min > 0 { Some(s.clone()) } else { Some(self.first(pc + 1, seen)?.or(s)) } }
                Op::Fork(other) => return both(pc as u32 + 1, other, seen),
                Op::Jump(to) => pc = to as usize,
                Op::Each(l) | Op::Many(l) => return inner(&self.r.loops[l as usize], seen),
                Op::Again(l) | Op::More(l) => { let l = &self.r.loops[l as usize]; return both(l.body, l.exit, seen) }
                Op::Open(_) | Op::Mark(_) | Op::Close(..) | Op::Hold | Op::Cut | Op::At(At::Begin | At::Line | At::UnixLine | At::Previous | At::Word { .. }) => pc += 1,
                _ => return None,
            }
        }
    }

    fn finish(mut self, root: usize) -> Regex {
        self.r.min = self.p.info[root].min as usize;
        let fixed = match &self.p.nodes[root] { Node::At(At::Begin) => true, Node::Seq(v) => matches!(v.first().map(|&k| &self.p.nodes[k]), Some(Node::At(At::Begin))), _ => false };
        self.emit(root);
        self.op(Op::Done);
        for pc in 0..self.r.ops.len() {
            let Op::Run(l) = self.r.ops[pc] else { continue };
            let Some(next) = self.first(pc + 1, &mut vec![]) else { continue };
            let own = &self.r.sets[self.r.loops[l as usize].set as usize].set;
            let one = Chars::new(next.clone(), false).single();
            self.r.loops[l as usize].then = if own.and(&next) == Set::default() && self.r.loops[l as usize].mode != Mode::Lazy { Then::Else } else { one.map_or(Then::Anything, Then::Char) };
        }
        self.r.start = if fixed { Start::Fixed } else {
            match self.first(0, &mut vec![]) {
                None => Start::Anywhere,
                Some(s) => { let s = Chars::new(s, false); match s.single() { Some(c) => Start::Char(c), None => { let wide = self.r.wide; let n = self.set(s); self.r.wide = wide; Start::One(n) } } }
            }
        };
        self.r.slots = self.slot as usize;
        self.r
    }
}

/// Something to go back to: its kind and a number of a step, a slot, a group or a loop, then what that needs.
#[derive(Clone, Copy)]
struct Entry { k: u32, a: u32, b: u32 }
const FORK: u32 = 0;
const SLOT: u32 = 1;
const GROUP: u32 = 2;
const RUN: u32 = 3;
const LAZY: u32 = 4;
/// Where something begins that is final when it is over; `b` is the wall around it.
const WALL: u32 = 5;
const EXIT: u32 = 6;
const TURN: u32 = 7;
const BACK: u32 = 8;
const MORE: u32 = 9;

/// A text with what is to be searched, and what has been found.
pub struct Search {
    /// Two for each group, `u32::MAX` if it matched nothing; then what the matcher keeps for itself.
    pub slots: Vec<u32>,
    pub from: usize, pub to: usize,
    pub anchoring: bool, pub transparent: bool,
    /// Where `\G` matches.
    pub previous: usize,
    pub hit_end: bool, pub require_end: bool,
    memos: Vec<Vec<u64>>, base: usize, fuel: u32,
}

impl Search {
    pub fn new(r: &Regex, to: usize) -> Search { Search { slots: vec![NONE; r.slots], from: 0, to, anchoring: true, transparent: false, previous: 0, hit_end: false, require_end: false, memos: vec![], base: 0, fuel: SLICE } }
    pub fn group(&self, n: usize) -> Option<(usize, usize)> { let (a, b) = (self.slots[n * 2], self.slots[n * 2 + 1]); (a != NONE).then_some((a as usize, b as usize)) }
}

thread_local! { static SPARE: std::cell::RefCell<Vec<Entry>> = const { std::cell::RefCell::new(vec![]) } }

impl Regex {
    pub fn new(pattern: &[u16], flags: u32) -> Result<Regex, Fault> {
        let (mut t, mut at) = (vec![], 0);
        while at < pattern.len() { let (c, n) = char_at(pattern, at); t.push(c); at += n; }
        let flags = if flags & UNICODE_CLASS != 0 { flags | UNICODE_CASE } else { flags };
        if flags & LITERAL == 0 { t = unquote(t) }
        let mut p = Parser { n: t.len(), t, at: 0, flags, nodes: vec![], info: vec![], names: vec![], groups: 0, refers: false, depth: 0 };
        let root = if flags & LITERAL != 0 {
            let v = p.t.iter().map(|&c| p.letter(c)).collect::<Vec<_>>().into_iter().map(|n| p.node(n)).collect();
            p.node(Node::Seq(v))
        } else {
            let root = p.either()?;
            if p.peek() == ')' as u32 { return p.fault("Unmatched closing ')'") }
            if p.at > p.n { return p.fault("Unescaped trailing backslash") }
            root
        };
        let r = Regex { flags: p.flags, groups: p.groups as usize, names: std::mem::take(&mut p.names), ops: vec![], text: vec![], sets: vec![], loops: vec![], behinds: vec![], slots: 0, memos: 0, min: 0, start: Start::Anywhere, wide: false, late: false };
        Ok(Maker { slot: p.groups * 2 + 2, p, r, looped: false, repeated: false, ahead: false }.finish(root))
    }

    fn begin(&self, s: &mut Search, at: usize) {
        s.slots.clear();
        s.slots.resize(self.slots, NONE);
        (s.hit_end, s.require_end, s.base) = (false, false, at);
        s.memos.iter_mut().for_each(Vec::clear);
        s.memos.resize(self.memos, vec![]);
    }

    /// Finds the first match that begins at `at` or later. `tick` is called every now and then.
    pub fn find<E>(&self, s: &mut Search, t: &[u16], mut at: usize, tick: &mut dyn FnMut() -> Result<(), E>) -> Result<bool, Halt<E>> {
        self.begin(s, at);
        if let Start::Fixed = self.start { return self.attempt(s, t, at, false, tick) }
        while at + self.min <= s.to {
            let last = s.to - self.min;
            match &self.start {
                Start::Char(c) => match t[at..(last + 1).min(s.to)].iter().position(|u| u == c) { Some(n) => at += n, None => break },
                Start::One(n) => { let set = &self.sets[*n as usize]; while at <= last && self.one(set, t, at, s.to, &mut false) == 0 { at += self.step(t, at) } if at > last { break } }
                _ => {}
            }
            if self.attempt(s, t, at, false, tick)? { return Ok(true) }
            at += self.step(t, at);
        }
        s.hit_end = true;
        Ok(false)
    }
    /// How far the next place to look is: a pattern that names characters beyond the first 65536 does not look inside of one.
    fn step(&self, t: &[u16], at: usize) -> usize { if self.wide && at < t.len() { char_at(t, at).1 } else { 1 } }

    /// Whether a match begins at `at`, and with `whole` goes on to the end.
    pub fn matches<E>(&self, s: &mut Search, t: &[u16], at: usize, whole: bool, tick: &mut dyn FnMut() -> Result<(), E>) -> Result<bool, Halt<E>> {
        self.begin(s, at);
        self.attempt(s, t, at, whole, tick)
    }

    fn attempt<E>(&self, s: &mut Search, t: &[u16], at: usize, whole: bool, tick: &mut dyn FnMut() -> Result<(), E>) -> Result<bool, Halt<E>> {
        let mut stack = SPARE.with(|v| std::mem::take(&mut *v.borrow_mut()));
        stack.clear();
        let r = self.go(s, &mut stack, t, at, whole, tick);
        if stack.capacity() <= 1 << 14 { SPARE.with(|v| *v.borrow_mut() = stack) }
        r
    }

    /// How many units one character of the set takes at `p`; 0 if there is none.
    #[inline(always)]
    fn one(&self, s: &Chars, t: &[u16], p: usize, to: usize, hit: &mut bool) -> usize {
        if p >= to { *hit = true; return 0 }
        let c = t[p] as u32;
        if c < 256 || !s.wide || c & 0xfc00 != 0xd800 { return s.has(c) as usize }
        let (c, n) = char_at(t, p);
        if p + n > to { *hit = true; return 0 }
        if s.has(c) { n } else { 0 }
    }

    fn go<E>(&self, s: &mut Search, stack: &mut Vec<Entry>, t: &[u16], start: usize, whole: bool, tick: &mut dyn FnMut() -> Result<(), E>) -> Result<bool, Halt<E>> {
        let (mut pc, mut pos, mut to, mut wall, mut hit) = (0usize, start, s.to, NONE, s.hit_end);
        macro_rules! push { ($k:expr, $n:expr, $a:expr, $b:expr) => {{
            if stack.len() >= LIMIT { s.hit_end = hit; return Err(Halt::Deep) }
            stack.push(Entry { k: $k << 28 | $n as u32, a: $a as u32, b: $b as u32 })
        }} }
        macro_rules! spend { ($n:expr) => {{
            let n = $n as u32;
            if s.fuel <= n { s.fuel = SLICE; tick().map_err(Halt::Stop)? } else { s.fuel -= n }
        }} }
        // Leaves what is final now: everything to go back to inside is forgotten, and with it what would undo its groups.
        macro_rules! leave { () => {{
            let e = stack[wall as usize];
            if self.late { self.late(stack, wall as usize, &mut s.slots) }
            stack.truncate(wall as usize);
            wall = e.b;
            e.a as usize
        }} }
        // One more turn of a loop whose turns are final.
        macro_rules! turn { ($l:expr) => {{
            let l = &self.loops[$l as usize];
            let n = s.slots[l.count as usize];
            if n >= l.max { pc = l.exit as usize }
            else if l.mode == Mode::Lazy && n >= l.min { push!(MORE, $l, pos, n); pc = l.exit as usize }
            else { push!(WALL, l.body - 1, pos, wall); wall = stack.len() as u32 - 1; pc = l.body as usize }
        }} }
        loop {
            match self.ops[pc] {
                Op::Char(c) => if pos >= to { hit = true } else if t[pos] == c { pos += 1; pc += 1; continue },
                Op::Text(a, n) => {
                    let (want, have) = (&self.text[a as usize..(a + n) as usize], &t[pos..to]);
                    if have.len() < want.len() { hit |= want.starts_with(have) } else if have.starts_with(want) { pos += want.len(); pc += 1; continue }
                }
                Op::One(n) => { let n = self.one(&self.sets[n as usize], t, pos, to, &mut hit); if n > 0 { pos += n; pc += 1; continue } }
                Op::Run(n) => {
                    let l = &self.loops[n as usize];
                    let set = &self.sets[l.set as usize];
                    let (mut p, mut n) = (pos, 0);
                    while n < l.min { let k = self.one(set, t, p, to, &mut hit); if k == 0 { break } p += k; n += 1 }
                    if n == l.min {
                        if l.mode == Mode::Lazy {
                            if let Some((p, n)) = self.seek(l, t, p, n, to, &mut hit) { if n < l.max { push!(LAZY, pc, p, n) } spend!((p - pos) / 16); pos = p; pc += 1; continue }
                        } else {
                            let low = p;
                            while n < l.max { let k = self.one(set, t, p, to, &mut hit); if k == 0 { break } p += k; n += 1 }
                            if p > low && l.mode == Mode::Greedy && l.then != Then::Else { push!(RUN, pc, low, p) }
                            spend!((p - pos) / 16);
                            pos = p; pc += 1;
                            continue
                        }
                    }
                }
                Op::Fork(other) => { push!(FORK, other, pos, 0); pc += 1; continue }
                Op::Jump(n) => { pc = n as usize; continue }
                Op::Open(n) => { push!(SLOT, n, s.slots[n as usize], 0); s.slots[n as usize] = pos as u32; pc += 1; continue }
                Op::Mark(n) => { s.slots[n as usize] = pos as u32; pc += 1; continue }
                Op::Close(g, n) => {
                    let i = g as usize * 2;
                    push!(GROUP, g, s.slots[i], s.slots[i + 1]);
                    (s.slots[i], s.slots[i + 1]) = (s.slots[n as usize], pos as u32);
                    pc += 1;
                    continue
                }
                Op::Each(n) | Op::Again(n) => {
                    let (l, first) = (&self.loops[n as usize], matches!(self.ops[pc], Op::Each(_)));
                    if first { if l.save { push!(SLOT, l.count, s.slots[l.count as usize], 0) } s.slots[l.count as usize] = 0 }
                    spend!(1);
                    let turns = s.slots[l.count as usize];
                    pc = l.exit as usize;
                    // A turn that matched nothing is the last one, also when there should be more.
                    if !first && pos as u32 == s.slots[l.begin as usize] { continue }
                    if turns < l.min { push!(SLOT, l.count, turns, 0) }
                    else if turns >= l.max || !first && l.memo != NONE && pos >= s.base && s.memos[l.memo as usize].get((pos - s.base) / 64).is_some_and(|w| w >> ((pos - s.base) % 64) & 1 != 0) { continue }
                    else if l.mode == Mode::Lazy { push!(TURN, n, pos, turns); continue }
                    else { push!(EXIT, n, pos, turns) }
                    s.slots[l.count as usize] = turns + 1;
                    pc = l.body as usize;
                    continue
                }
                Op::Many(n) => { s.slots[self.loops[n as usize].count as usize] = 0; turn!(n); continue }
                Op::More(n) => {
                    let (l, from) = (&self.loops[n as usize], leave!());
                    spend!(1);
                    let turns = s.slots[l.count as usize];
                    let (enough, empty) = (turns >= l.min, from == pos);
                    if !(enough && empty) {
                        if enough && l.mode == Mode::Greedy { push!(BACK, n, from, pos) }
                        if l.group > 0 {
                            let i = l.group as usize * 2;
                            push!(GROUP, l.group, s.slots[i], s.slots[i + 1]);
                            (s.slots[i], s.slots[i + 1]) = (from as u32, pos as u32);
                        }
                        // Turns that match nothing are all the same: one more is enough.
                        s.slots[l.count as usize] = if empty && turns + 2 < l.min { l.min - 1 } else { turns + 1 };
                        turn!(n);
                        continue
                    }
                    if l.mode != Mode::Lazy { pc = l.exit as usize; continue }
                }
                Op::Hold => { push!(WALL, pc, pos, wall); wall = stack.len() as u32 - 1; pc += 1; continue }
                Op::Cut => { leave!(); pc += 1; continue }
                Op::Ahead { not, .. } => {
                    push!(WALL, pc, pos, wall);
                    wall = stack.len() as u32 - 1;
                    if s.transparent { to = t.len() }
                    if not && pos >= to { s.require_end = true }
                    pc += 1;
                    continue
                }
                Op::AheadEnd => {
                    let Op::Ahead { not, nested, end } = self.ops[(stack[wall as usize].k & 0xfff_ffff) as usize] else { return Ok(false) };
                    pos = leave!();
                    if !nested { to = s.to }
                    if !not { pc = end as usize + 1; continue }
                }
                Op::Behind(n) => {
                    let b = &self.behinds[n as usize];
                    push!(WALL, pc, pos, wall);
                    wall = stack.len() as u32 - 1;
                    (s.slots[b.slot as usize], s.slots[b.slot as usize + 1]) = (pos as u32, 0);
                    if b.min == 0 { pc += 1; continue }
                }
                Op::BehindEnd => if pos == stack[wall as usize].a as usize {
                    let Op::Behind(n) = self.ops[(stack[wall as usize].k & 0xfff_ffff) as usize] else { return Ok(false) };
                    leave!();
                    if !self.behinds[n as usize].not { pc += 1; continue }
                },
                Op::Back(g, fold) => {
                    let (a, b) = (s.slots.get(g as usize * 2).copied().filter(|_| g as usize <= self.groups).unwrap_or(NONE), s.slots.get(g as usize * 2 + 1).copied().unwrap_or(NONE));
                    if a != NONE {
                        let n = (b - a) as usize;
                        if pos + n > to { hit = true } else if same(&t[a as usize..b as usize], &t[pos..pos + n], fold) { pos += n; pc += 1; spend!(n / 16); continue }
                    }
                }
                Op::At(a) => { s.hit_end = hit; let ok = self.at(a, s, t, pos, to); hit = s.hit_end; if ok { pc += 1; continue } }
                Op::Cluster => if pos < to { pos = uni::cluster(t, pos, to).min(to); pc += 1; continue } else { hit = true },
                Op::Done => if !whole || pos == to {
                    if self.late { self.late(stack, 0, &mut s.slots) }
                    (s.slots[0], s.slots[1], s.hit_end) = (start as u32, pos as u32, hit);
                    return Ok(true)
                },
            }
            // It failed: back to the last place where there is something else to try.
            loop {
                let Some(e) = stack.pop() else { s.hit_end = hit; return Ok(false) };
                spend!(1);
                let n = (e.k & 0xfff_ffff) as usize;
                match e.k >> 28 {
                    FORK => (pc, pos) = (n, e.a as usize),
                    SLOT => { s.slots[n] = e.a; continue }
                    GROUP => { (s.slots[n * 2], s.slots[n * 2 + 1]) = (e.a, e.b); continue }
                    RUN => {
                        let Op::Run(l) = self.ops[n] else { return Ok(false) };
                        let l = &self.loops[l as usize];
                        let (low, high) = (e.a as usize, e.b as usize);
                        let p = match l.then {
                            Then::Char(c) => t[low..high].iter().rposition(|&u| u == c).map(|i| low + i),
                            _ => Some(if self.sets[l.set as usize].wide && high - low > 1 { high - char_before(t, high).1 } else { high - 1 }),
                        };
                        let Some(p) = p else { spend!((high - low) / 16); continue };
                        spend!((high - p) / 16);
                        if p > low { stack.push(Entry { b: p as u32, ..e }) }
                        (pc, pos) = (n + 1, p);
                    }
                    LAZY => {
                        let Op::Run(l) = self.ops[n] else { return Ok(false) };
                        let l = &self.loops[l as usize];
                        let p = e.a as usize;
                        let k = self.one(&self.sets[l.set as usize], t, p, to, &mut hit);
                        if k == 0 { continue }
                        let Some((q, turns)) = self.seek(l, t, p + k, e.b + 1, to, &mut hit) else { spend!(1); continue };
                        spend!((q - p) / 16);
                        if turns < l.max { stack.push(Entry { a: q as u32, b: turns, ..e }) }
                        (pc, pos) = (n + 1, q);
                    }
                    WALL => {
                        wall = e.b;
                        match self.ops[n] {
                            Op::Ahead { not, nested, end } => {
                                if !nested { to = s.to }
                                if !not { continue }
                                (pc, pos) = (end as usize + 1, e.a as usize);
                            }
                            Op::Behind(b) => {
                                let b = &self.behinds[b as usize];
                                let (mut p, mut far) = (s.slots[b.slot as usize] as usize, s.slots[b.slot as usize + 1]);
                                let low = if s.transparent { 0 } else { s.from };
                                loop { if p <= low || far >= b.max { far = NONE; break } p -= char_before(t, p).1; far += 1; if far >= b.min { break } }
                                if far != NONE {
                                    (s.slots[b.slot as usize], s.slots[b.slot as usize + 1]) = (p as u32, far);
                                    stack.push(e);
                                    wall = stack.len() as u32 - 1;
                                    (pc, pos) = (n + 1, p);
                                } else if b.not { (pc, pos) = (b.end as usize + 1, e.a as usize) } else { continue }
                            }
                            Op::Many(l) => {
                                let l = &self.loops[l as usize];
                                if l.mode == Mode::Lazy || s.slots[l.count as usize] < l.min { continue }
                                (pc, pos) = (l.exit as usize, e.a as usize);
                            }
                            _ => continue,
                        }
                    }
                    EXIT => {
                        let l = &self.loops[n];
                        s.slots[l.count as usize] = e.b;
                        (pc, pos) = (l.exit as usize, e.a as usize);
                        if e.b > 0 && l.memo != NONE && pos >= s.base {
                            // What failed from here once fails always: this keeps nested loops from taking forever.
                            let (m, i) = (&mut s.memos[l.memo as usize], pos - s.base);
                            if m.len() <= i / 64 { m.resize(i / 64 + 1, 0) }
                            m[i / 64] |= 1 << (i % 64);
                        }
                    }
                    TURN => {
                        let l = &self.loops[n];
                        stack.push(Entry { k: SLOT << 28 | l.count, a: e.b, b: 0 });
                        s.slots[l.count as usize] = e.b + 1;
                        (pc, pos) = (l.body as usize, e.a as usize);
                    }
                    BACK => (pc, pos) = (self.loops[n].exit as usize, e.a as usize),
                    _ => {
                        let l = &self.loops[n];
                        s.slots[l.count as usize] = e.b;
                        stack.push(Entry { k: WALL << 28 | (l.body - 1), a: e.a, b: wall });
                        wall = stack.len() as u32 - 1;
                        (pc, pos) = (l.body as usize, e.a as usize);
                    }
                }
                break
            }
        }
    }

    /// The next place where what follows a lazy loop can begin, from `p` after `n` turns.
    fn seek(&self, l: &Loop, t: &[u16], mut p: usize, mut n: u32, to: usize, hit: &mut bool) -> Option<(usize, u32)> {
        let Then::Char(c) = l.then else { return Some((p, n)) };
        while p < to && t[p] != c {
            if n >= l.max { return None }
            let k = self.one(&self.sets[l.set as usize], t, p, to, hit);
            if k == 0 { return None }
            p += k;
            n += 1;
        }
        Some((p, n))
    }

    /// The JDK sets the group of a greedy loop again when all that follows has matched. If a loop around it made several turns,
    /// the first one that repeated the group has the last word.
    fn late(&self, stack: &[Entry], wall: usize, slots: &mut [u32]) {
        let mut done = NONE;
        for e in stack[wall..].iter().rev() {
            let n = e.k & 0xfff_ffff;
            match e.k >> 28 {
                BACK if done != n => { let g = self.loops[n as usize].group as usize * 2; if g > 0 { (slots[g], slots[g + 1]) = (e.a, e.b) } done = n }
                BACK => {}
                GROUP if done != NONE && self.loops[done as usize].group == n => {}
                _ => done = NONE,
            }
        }
    }

    fn at(&self, a: At, s: &mut Search, t: &[u16], pos: usize, to: usize) -> bool {
        let (first, last) = if s.anchoring { (s.from, to) } else { (0, t.len()) };
        let ends = |c: u16| matches!(c, 10 | 13 | 0x85 | 0x2028 | 0x2029);
        match a {
            At::Begin => pos == first,
            At::Previous => pos == s.previous,
            At::Line | At::UnixLine => {
                if pos == last { s.hit_end = true; return false }
                if pos <= first { return true }
                let c = t[pos - 1];
                if a == At::UnixLine { c == 10 } else { ends(c) && !(c == 13 && t[pos] == 10) }
            }
            At::End => { if pos == last { s.hit_end = true } pos == last }
            At::Last | At::UnixLast | At::LineEnd | At::UnixLineEnd => {
                let (unix, each) = (matches!(a, At::UnixLast | At::UnixLineEnd), matches!(a, At::LineEnd | At::UnixLineEnd));
                if pos < last {
                    let c = t[pos];
                    if unix { if c != 10 { return false } } else if !ends(c) || c == 10 && pos > 0 && t[pos - 1] == 13 { return false }
                    if each { return true }
                    if pos + 1 < last && !(!unix && pos + 2 == last && c == 13 && t[pos + 1] == 10) { return false }
                }
                // More text could change this.
                (s.hit_end, s.require_end) = (true, true);
                true
            }
            At::Word { not, unicode } => {
                let (first, last) = if s.transparent { (0, t.len()) } else { (s.from, to) };
                let left = pos > first && word(t, pos - char_before(t, pos).1, first, unicode);
                let right = pos < last && word(t, pos, first, unicode);
                if pos >= last { (s.hit_end, s.require_end) = (true, true) }
                (left != right) != not
            }
            At::Cluster => {
                let (first, last) = if s.transparent { (0, t.len()) } else { (s.from, to) };
                if pos <= first { return true }
                if pos >= last { (s.hit_end, s.require_end) = (true, true); return true }
                // Clusters do not go over the end of a line, so one certainly begins after it.
                let mut p = t[first..pos].iter().rposition(|&c| c == 10).map_or(first, |i| first + i + 1);
                while p < pos { p = uni::cluster(t, p, last) }
                p == pos
            }
        }
    }
}

/// Whether the character at `at` belongs to a word. A mark does when the letter before it does.
fn word(t: &[u16], at: usize, first: usize, unicode: bool) -> bool {
    thread_local! { static SETS: [Set; 3] = [uni::is("Word", false).unwrap_or_default(), uni::category(1 << 6), uni::category(uni::LETTER | uni::DIGIT)] }
    let (c, _) = char_at(t, at);
    if c < 128 { return c == '_' as u32 || ch(c).is_ascii_alphanumeric() }
    SETS.with(|[words, marks, letters]| {
        if unicode && words.has(c) { return true }
        if !marks.has(c) { return false }
        let mut p = at;
        while p > first { let (c, n) = char_before(t, p); if letters.has(c) { return true } if !marks.has(c) { return false } p -= n; }
        false
    })
}

/// Whether two texts of the same length are the same, for a back reference.
fn same(a: &[u16], b: &[u16], fold: u32) -> bool {
    if fold & CASE_INSENSITIVE == 0 { return a == b }
    let lower = |c: u16| if (65..91).contains(&c) { c + 32 } else { c };
    if fold & UNICODE_CASE == 0 { return a.iter().zip(b).all(|(&x, &y)| lower(x) == lower(y)) }
    let mut p = 0;
    while p < a.len() {
        let ((x, n), (y, _)) = (char_at(a, p), char_at(b, p));
        if x != y && uni::fold(x) != uni::fold(y) { return false }
        p += n;
    }
    true
}
