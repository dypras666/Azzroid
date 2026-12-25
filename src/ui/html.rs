//! HTML as text with spans, for Html.fromHtml and for WebView: there is no layout engine here and no scripts.
use super::graphics::{new_span, parse_color};
use super::widget::r;
use super::*;

/// Part of a text that a tag covers, with the tag's colour, style or address.
struct Mark { a: usize, b: usize, tag: String, val: String }
#[derive(Default)]
struct Page { text: Vec<u16>, marks: Vec<Mark>, title: Option<String>, base: Option<String>, refresh: Option<String> }

/// Tags that change how the text in them looks.
const LOOKS: &[&str] = &["b", "strong", "i", "em", "u", "s", "del", "strike", "font", "span", "a", "big", "small", "sup", "sub", "tt", "code", "pre", "h1", "h2", "h3", "h4", "h5", "h6", "th", "cite"];
/// Elements that hold no text to read.
const HIDDEN: &[&str] = &["script", "style", "title", "template", "iframe", "noembed", "noframes", "svg", "select", "audio", "video", "canvas"];
/// Deeper tags change nothing. A page with a million of them must not take for ever.
const DEEP: usize = 64;

/// Begin a new line, with `n` - 1 empty ones before it.
fn newline(o: &mut Vec<u16>, n: usize) { while o.last() == Some(&32) { o.pop(); } if o.is_empty() { return } let have = o.iter().rev().take(n).take_while(|c| **c == 10).count(); for _ in have..n { o.push(10) } }

fn read(s: &str, pictures: bool) -> Page {
    let mut p = Page::default();
    let mut open: Vec<Mark> = vec![];
    let mut list: Vec<Option<i32>> = vec![];
    let (mut rest, mut pre) = (s, 0);
    while !rest.is_empty() {
        let k = tag(rest);
        plain(&rest[..k], &mut p.text, pre > 0);
        rest = &rest[k..];
        if rest.starts_with("<!--") { rest = rest.find("-->").map_or("", |e| &rest[e + 3..]); continue }
        let Some(e) = close(rest) else { break };
        let t = &rest[1..e];
        rest = &rest[e + 1..];
        let end = t.starts_with('/');
        let body = t.trim_start_matches('/');
        let name = body.split(|c: char| c.is_ascii_whitespace() || c == '/').next().unwrap_or("").to_ascii_lowercase();
        let out = &mut p.text;
        if !end && HIDDEN.contains(&&*name) && !t.ends_with('/') {
            let (inside, after) = until(rest, &name);
            if name == "title" && p.title.is_none() { let mut v = vec![]; plain(inside, &mut v, false); p.title = Some(String::from_utf16_lossy(&v).trim().into()) }
            rest = after;
            continue
        }
        match &*name {
            "br" => { while out.last() == Some(&32) { out.pop(); } out.push(10) }
            "ul" => { newline(out, 1); if end { list.pop(); } else { list.push(None) } } "ol" => { newline(out, 1); if end { list.pop(); } else { list.push(Some(0)) } }
            "li" if !end => { newline(out, 1); let t = match list.last_mut() { Some(Some(n)) => { *n += 1; format!("{n}. ") } _ => "• ".into() }; out.extend(t.encode_utf16()) }
            "hr" => { newline(out, 1); out.extend("————————".encode_utf16()); out.push(10) }
            "td" | "th" if end => out.push(32),
            "pre" => { newline(out, 1); if end { pre = 0.max(pre - 1) } else { pre += 1; rest = rest.strip_prefix('\n').unwrap_or(rest) } }
            "p" | "h1" | "h2" | "h3" | "h4" | "h5" | "h6" | "blockquote" | "header" | "footer" => newline(out, 2),
            "div" | "tr" | "section" | "article" | "table" | "main" | "nav" | "aside" | "form" | "fieldset" | "figure" | "figcaption" | "address" | "details" | "summary" | "center" | "dl" | "dt" | "dd" | "caption" => newline(out, 1),
            "base" => if p.base.is_none() { p.base = attr(body, "href") },
            "meta" => if p.refresh.is_none() && attr(body, "http-equiv").is_some_and(|v| v.eq_ignore_ascii_case("refresh")) { p.refresh = attr(body, "content") },
            // Small ones are ornaments, or there to count readers.
            "img" if pictures && !end => {
                let size = |n: &str| attr(body, n).and_then(|v| v.trim().trim_end_matches("px").parse::<u32>().ok());
                let (w, h) = (size("width"), size("height"));
                if let Some(src) = attr(body, "src").filter(|s| !s.trim().is_empty() && w.unwrap_or(99) > 32 && h.unwrap_or(99) > 32) {
                    newline(out, 1);
                    out.push(0xfffc);
                    p.marks.push(Mark { a: out.len() - 1, b: out.len(), tag: "img".into(), val: format!("{}\n{}\n{}", src.trim().replace('\n', ""), w.unwrap_or(0), attr(body, "alt").unwrap_or_default()) });
                    out.push(10);
                } else if let Some(alt) = attr(body, "alt") { out.extend(alt.encode_utf16()) }
            }
            _ => {}
        }
        if !LOOKS.contains(&&*name) { continue }
        let n = p.text.len();
        if end { if let Some(k) = open.iter().rposition(|o| o.tag == name) { let m = open.remove(k); p.marks.push(Mark { b: n, ..m }) } } else if open.len() < DEEP { let v = match &*name { "font" => attr(body, "color"), "a" => attr(body, "href"), "span" => attr(body, "style"), _ => None }; open.push(Mark { a: n, b: n, tag: name, val: v.unwrap_or_default() }) }
    }
    while matches!(p.text.last(), Some(32 | 10)) { p.text.pop(); }
    let n = p.text.len();
    p.marks.extend(open.into_iter().rev().map(|m| Mark { b: n, ..m }));
    p.marks.iter_mut().for_each(|m| m.b = m.b.min(n));
    p.marks.retain(|m| m.a < m.b);
    // What is inside another one, and so was closed before it, comes after it and wins.
    p.marks.reverse();
    p.marks.sort_by(|x, y| x.a.cmp(&y.a).then(y.b.cmp(&x.b)));
    p
}
/// Where the next tag begins, or the end. "a < b" has none.
fn tag(s: &str) -> usize {
    let mut i = 0;
    while let Some(k) = s[i..].find('<') { i += k; if s[i + 1..].starts_with(|c: char| c.is_ascii_alphabetic() || "/!?".contains(c)) { return i } i += 1 }
    s.len()
}
/// Where a tag ends. In quotes, > is nothing special.
fn close(s: &str) -> Option<usize> {
    let (mut quote, mut before) = (0, 0);
    for (i, c) in s.bytes().enumerate() {
        if quote != 0 { if c == quote { quote = 0 } } else if c == b'>' { return Some(i) } else if (c == b'"' || c == b'\'') && before == b'=' { quote = c }
        if !c.is_ascii_whitespace() { before = c }
    }
    s.find('>')
}
/// What is before </name> and what is after it.
fn until<'a>(s: &'a str, name: &str) -> (&'a str, &'a str) {
    let mut i = 0;
    while let Some(k) = s[i..].find("</") {
        i += k + 2;
        if s.as_bytes()[i..].len() >= name.len() && s.as_bytes()[i..i + name.len()].eq_ignore_ascii_case(name.as_bytes()) { return (&s[..i - 2], s[i..].find('>').map_or("", |e| &s[i + e + 1..])) }
    }
    (s, "")
}
/// The value of an attribute.
fn attr(tag: &str, name: &str) -> Option<String> {
    let b = tag.as_bytes();
    let space = |i: usize| i < b.len() && b[i].is_ascii_whitespace();
    let mut i = b.iter().position(|c| c.is_ascii_whitespace() || *c == b'/')?;
    loop {
        while space(i) || i < b.len() && b[i] == b'/' { i += 1 }
        if i >= b.len() { return None }
        let from = i;
        i += 1;
        while i < b.len() && !space(i) && b[i] != b'=' && b[i] != b'/' { i += 1 }
        let (n, mut v) = (&b[from..i], &b[..0]);
        while space(i) { i += 1 }
        if i < b.len() && b[i] == b'=' {
            i += 1;
            while space(i) { i += 1 }
            let q = b.get(i).copied().filter(|c| *c == b'"' || *c == b'\'');
            if q.is_some() { i += 1 }
            let from = i;
            while i < b.len() && match q { Some(q) => b[i] != q, None => !space(i) } { i += 1 }
            v = &b[from..i];
            if q.is_some() { i += 1 }
        }
        if n.eq_ignore_ascii_case(name.as_bytes()) { return std::str::from_utf8(v).ok().map(unescape) }
    }
}

// Characters.

/// The names of the characters from U+00A0 to U+00FF, in their order.
const LATIN: &str = "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr deg plusmn sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml";
const NAMED: &[(&str, char)] = &[("quot", '"'), ("apos", '\''), ("lsquo", '‘'), ("rsquo", '’'), ("sbquo", '‚'), ("ldquo", '“'), ("rdquo", '”'), ("bdquo", '„'), ("lsaquo", '‹'), ("rsaquo", '›'), ("ndash", '–'), ("mdash", '—'), ("hellip", '…'), ("bull", '•'), ("dagger", '†'), ("Dagger", '‡'), ("permil", '‰'), ("prime", '′'), ("Prime", '″'), ("euro", '€'), ("trade", '™'), ("larr", '←'), ("uarr", '↑'), ("rarr", '→'), ("darr", '↓'), ("harr", '↔'), ("rArr", '⇒'), ("minus", '−'), ("infin", '∞'), ("asymp", '≈'), ("ne", '≠'), ("le", '≤'), ("ge", '≥'), ("radic", '√'), ("sum", '∑'), ("pi", 'π'), ("Omega", 'Ω'), ("ensp", '\u{2002}'), ("emsp", '\u{2003}'), ("thinsp", '\u{2009}'), ("zwnj", '\u{200c}'), ("zwj", '\u{200d}'), ("OElig", 'Œ'), ("oelig", 'œ'), ("Scaron", 'Š'), ("scaron", 'š'), ("Yuml", 'Ÿ'), ("fnof", 'ƒ'), ("circ", 'ˆ'), ("tilde", '˜'), ("check", '✓'), ("star", '☆'), ("starf", '★'), ("hearts", '♥')];
/// Numbers from 128 to 159 were always meant as those of Windows.
const WINDOWS: &str = "€\u{81}‚ƒ„…†‡ˆ‰Š‹Œ\u{8d}Ž\u{8f}\u{90}‘’“”•–—˜™š›œ\u{9d}žŸ";

/// The character that a text with & at its start names, and how long the name is.
fn entity(s: &str) -> Option<(char, usize)> {
    let e = s.bytes().take(12).position(|c| c == b';')?;
    let n = &s[1..e];
    let c = match n.strip_prefix('#') {
        Some(d) => { let v = match d.strip_prefix(['x', 'X']) { Some(h) => u32::from_str_radix(h, 16), None => d.parse() }.ok()?; if (128..160).contains(&v) { WINDOWS.chars().nth(v as usize - 128)? } else { char::from_u32(v).filter(|c| *c != '\0').unwrap_or('\u{fffd}') } }
        None => match n { "amp" => '&', "lt" => '<', "gt" => '>', "nbsp" => '\u{a0}', _ => match NAMED.iter().find(|x| x.0 == n) { Some(x) => x.1, None => char::from_u32(0xa0 + LATIN.split(' ').position(|x| x == n)? as u32)? } },
    };
    Some((c, e + 1))
}
fn unescape(s: &str) -> String {
    let (mut o, mut rest) = (String::new(), s);
    while let Some(i) = rest.find('&') { o += &rest[..i]; let (c, n) = entity(&rest[i..]).unwrap_or(('&', 1)); o.push(c); rest = &rest[i + n..] }
    o + rest
}
/// Text between tags. Outside of <pre>, any white space is one space.
fn plain(s: &str, out: &mut Vec<u16>, pre: bool) {
    let mut it = s.char_indices();
    while let Some((i, c)) = it.next() {
        if c.is_ascii_whitespace() && !pre { if !matches!(out.last(), None | Some(32 | 10)) { out.push(32) } continue }
        let c = match c { '&' => match entity(&s[i..]) { Some((v, n)) => { for _ in 1..n { it.next(); } v } None => c }, '\r' => continue, '\t' => { out.extend([32; 4]); continue } _ => c };
        out.extend(c.encode_utf16(&mut [0; 2]).iter());
    }
}

// Texts of the app.

/// `link` is the colour of links, if it is not the usual one.
fn spanned<'a>(vm: &mut Vm, text: &[u16], marks: impl Iterator<Item = (usize, usize, &'a Mark)>, link: Option<u32>) -> Ref {
    let x = vm.new("android/text/SpannableStringBuilder", Data::Buf(text.to_vec()));
    vm.pins.push(x);
    for (a, b, m) in marks {
        let put = |vm: &mut Vm, class: &str, val: u64| { let w = vm.new(&format!("android/text/style/{class}"), Data::None); vm.set(w, "v", val); if class == "URLSpan" { let s = vm.str(&m.val); vm.set(w, "url", s as u64) } if class == "TypefaceSpan" { let s = vm.str("monospace"); vm.set(w, "family", s as u64) } new_span(vm, x, w, a, b, 33) };
        let size = |vm: &mut Vm, k: f32| put(vm, "RelativeSizeSpan", k.to_bits() as u64);
        match &*m.tag {
            "b" | "strong" | "th" => put(vm, "StyleSpan", 1), "i" | "em" | "cite" => put(vm, "StyleSpan", 2), "u" => put(vm, "UnderlineSpan", 0), "s" | "del" | "strike" => put(vm, "StrikethroughSpan", 0), "big" => size(vm, 1.25), "small" => size(vm, 0.8), "tt" | "code" | "pre" => put(vm, "TypefaceSpan", 0),
            "sup" => put(vm, "SuperscriptSpan", 0), "sub" => put(vm, "SubscriptSpan", 0), "a" => if !m.val.is_empty() { put(vm, "URLSpan", 0); if let Some(c) = link { put(vm, "ForegroundColorSpan", c as u64) } },
            "font" => if let Some(c) = parse_color(&m.val) { put(vm, "ForegroundColorSpan", c as u64) },
            "span" => for p in m.val.split(';') { let Some((k, c)) = p.split_once(':') else { continue }; if let Some(c) = parse_color(c.trim()) { match k.trim() { "color" => put(vm, "ForegroundColorSpan", c as u64), "background-color" | "background" => put(vm, "BackgroundColorSpan", c as u64), _ => {} } } },
            _ => { put(vm, "StyleSpan", 1); size(vm, HEADS[(m.tag.as_bytes()[1] - b'1') as usize % 6]) }
        }
    }
    vm.pins.pop();
    x
}
/// How much larger than the text the headings are.
const HEADS: [f32; 6] = [1.5, 1.4, 1.3, 1.2, 1.1, 1.0];
/// Simple HTML as text with spans.
pub fn html(vm: &mut Vm, s: &str) -> Ref { let p = read(s, false); spanned(vm, &p.text, p.marks.iter().map(|m| (m.a, m.b, m)), None) }

/// Where to cut a page so that each piece can be a view of its own: from, to. Headings stand alone, because the largest letters decide how high all the lines of a view are, and long texts are cut anywhere.
fn cuts(p: &Page) -> Vec<(usize, usize)> {
    const LONG: usize = 4000;
    let t = &p.text;
    let mut tall = p.marks.iter().filter(|m| m.tag == "big" || m.tag == "img" || m.tag.starts_with('h')).map(|m| (m.a, m.b)).peekable();
    // One piece for each paragraph: from, to, whether it is tall. The line ends after it are not in it.
    let (mut o, mut i, mut now): (Vec<(usize, usize, bool)>, usize, Option<(usize, usize)>) = (vec![], 0, None);
    while i < t.len() {
        if t[i] == 10 { i += 1; continue }
        let mut e = t[i..].iter().take(LONG).position(|c| *c == 10).map_or(t.len().min(i + LONG), |k| i + k);
        if e < t.len() && t[e] != 10 { if let Some(k) = t[i..e].iter().rposition(|c| *c == 32).filter(|k| *k > LONG / 2) { e = i + k + 1 } else if (0xdc00..0xe000).contains(&t[e]) { e -= 1 } }
        while now.is_none_or(|n| n.1 <= i) && tall.peek().is_some() { now = tall.next() }
        o.push((i, e, now.is_some_and(|n| n.0 < e && n.1 > i)));
        i = e;
    }
    let mut all: Vec<(usize, usize, bool)> = vec![];
    for (a, b, high) in o {
        match all.last_mut() {
            Some(l) if !high && !l.2 && l.1 - l.0 < 1500 && b - l.0 <= LONG => l.1 = b,
            // Empty lines are as high as the text and not as the heading: they go to the piece that is not tall.
            Some(l) => { let k = (a - l.1).saturating_sub(1); if l.2 { all.push((a - if high { 0 } else { k }, b, high)) } else { l.1 += k; all.push((a, b, high)) } }
            None => all.push((a, b, high)),
        }
    }
    all.into_iter().map(|x| (x.0, x.1)).collect()
}
/// A page for a WebView: its title, its base address, where it leads by itself, and then what stands below each other: texts, and for pictures the address, the width, the words instead and the link. Colours that nobody could read on this background are left out.
fn page(vm: &mut Vm, s: &str, dark: bool) -> Vec<Ref> {
    let mut p = read(s, true);
    let seen = |c: &str| parse_color(c.trim()).is_none_or(|c| { let light = (c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255); if dark { light > 1000 } else { light < 1900 } });
    p.marks.retain(|m| match &*m.tag { "font" => seen(&m.val), "span" => m.val.split(';').filter_map(|x| x.split_once(':')).all(|(k, c)| k.trim() != "color" || seen(c)) && !m.val.contains("background"), _ => true });
    let keep = vm.pins.len();
    let text = |vm: &mut Vm, s: &Option<String>| { let x = s.as_ref().map_or(0, |s| vm.str(s)); vm.pins.push(x); x };
    let mut o = vec![text(vm, &p.title), text(vm, &p.base), text(vm, &p.refresh)];
    // The marks are sorted by where they begin: those that go on from piece to piece are taken along.
    let (mut on, mut next): (Vec<&Mark>, usize) = (vec![], 0);
    for (a, b) in cuts(&p) {
        on.retain(|m| m.b > a);
        while next < p.marks.len() && p.marks[next].a < b { if p.marks[next].b > a { on.push(&p.marks[next]) } next += 1 }
        let x = match on.iter().find(|m| m.tag == "img" && m.a >= a) {
            Some(m) => { let mut v: Vec<Ref> = m.val.splitn(3, '\n').map(|s| vm.str(s)).collect(); v.push(on.iter().rfind(|m| m.tag == "a" && !m.val.is_empty()).map_or(0, |m| vm.str(&m.val))); vm.array("[Ljava/lang/String;", v) }
            None => spanned(vm, &p.text[a..b], on.iter().filter(|m| m.a < b).map(|m| (m.a.max(a) - a, m.b.min(b) - a, *m)), Some(if dark { 0xff8ab4f8 } else { 0xff1a0dab })),
        };
        vm.pins.push(x);
        o.push(x);
    }
    vm.pins.truncate(keep);
    o
}

pub fn register(g: &mut Registry) {
    // What web pages and downloads, which are written in Java, need from here.
    g.def("azz/App", "java/lang/Object", "", "", &[("context", |vm, _, _| o(vm.ui.app)), ("report", |vm, a, _| { let s = vm.s(r(a[0])); vm.report(s); NOTHING }), ("word", |vm, a, _| { let s = vm.s(r(a[0])); let s = crate::words::tr(&vm.ui.lang, &s); o(vm.str(s)) }), ("page", |vm, a, _| { let s = vm.s(r(a[0])); let v = page(vm, &s, a[1] != 0); o(vm.array("[Ljava/lang/Object;", v)) })]);
}

#[cfg(test)] mod tests {
    use super::*;
    fn text(s: &str) -> String { String::from_utf16_lossy(&read(s, false).text) }
    fn marks(s: &str) -> Vec<String> { let p = read(s, false); p.marks.iter().map(|m| format!("{} {} {}", m.tag, String::from_utf16_lossy(&p.text[m.a..m.b]), m.val)).collect() }
    #[test] fn text_and_lines() {
        assert_eq!(text("<p>One\n  two</p><p>Three<br>four</p>"), "One two\n\nThree\nfour");
        assert_eq!(text("<ul><li>a<li>b</ul><ol><li>c</li><li>d</li></ol>"), "• a\n• b\n1. c\n2. d");
        assert_eq!(text("1 < 2 and 3 > 2 &amp; a&nbsp;b &#8364; &#x41; &#146; &eacute;&yuml;&nothing; &"), "1 < 2 and 3 > 2 & a\u{a0}b € A ’ éÿ&nothing; &");
        assert_eq!(text("a<script>if (x<y) { z = '</div>' }</SCRIPT>b<style>p > b {}</style>c<!-- <b> -->d"), "abcd");
        assert_eq!(text("x<pre>\na  b\n\tc</pre>y"), "x\na  b\n    c\ny");
        assert_eq!(text("<a title=\"a > b\" href='q'>link</a>"), "link");
        for s in ["", "<", "<a", "<a href=\"", "</", "<!--", "<script>", "&", "&#;", "&#xffffffffff;", "&#xd800;", "<\u{130}\u{130} href=x>", "<a \u{130}\u{130}=\u{130} href=\u{130}>", "<h1", "<a b=\"\u{e9}>\u{e9}"] { read(s, true); }
    }
    #[test] fn looks() {
        assert_eq!(marks("<a data-href=no href=\"a?b=1&amp;c=2\"><b>x</b></a>"), ["a x a?b=1&c=2", "b x "]);
        assert_eq!(marks("<h1>Head</h1><b>never closed"), ["h1 Head\n\n ", "b never closed "]);
        assert_eq!(read(&"<b>".repeat(100_000), false).marks.len(), 0);
        assert_eq!(read(&format!("{}x", "<b>".repeat(100_000)), false).marks.len(), DEEP);
    }
    #[test] fn pieces() {
        let whole = |s: &str| { let p = read(s, true); cuts(&p).iter().map(|c| String::from_utf16_lossy(&p.text[c.0..c.1])).collect::<Vec<_>>() };
        assert_eq!(whole("<title>T</title><p>a</p><p>b</p><h1>Head</h1><p>c</p><img src=x><p>d</p>"), ["a\n\nb\n", "Head", "\nc\n", "\u{fffc}", "\nd"]);
        assert_eq!(whole(""), Vec::<String>::new());
        let long = "word ".repeat(10_000);
        assert_eq!(whole(&long).concat(), long.trim_end());
        assert!(whole(&long).iter().all(|p| p.len() <= 4000));
        assert_eq!(whole(&"\u{1f600}".repeat(5000)).concat(), "\u{1f600}".repeat(5000));
        let p = read("<title> A &amp; B </title><base href='/x/'><meta http-equiv=Refresh content='0;url=y'><body>z", true);
        assert_eq!((p.title.as_deref(), p.base.as_deref(), p.refresh.as_deref()), (Some("A & B"), Some("/x/"), Some("0;url=y")));
    }
}
