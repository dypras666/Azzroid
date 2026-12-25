//! What the app's manifest and its network security configuration say about connections: `azz.Policy` in the Java library.
//! Hosts that may be spoken to without encryption, whom to trust when talking to a host, and keys that have to be in its chain.
use super::x509::{self, Trust};
use crate::heap::*;
use crate::res::{Node, DEC, REF, STR};
use crate::rt::*;
use crate::ui::Ui;
use crate::vm::*;
use std::rc::Rc;
use std::sync::Arc;

/// What counts for some hosts.
struct Rule { cleartext: bool, trust: Arc<Trust> }
struct Domain { name: String, below: bool, rule: Rc<Rule> }
pub struct Rules { base: Rc<Rule>, domains: Vec<Domain> }

/// What an element of the configuration says; the rest is as its parent says.
#[derive(Clone)]
struct Said { cleartext: bool, anchors: Vec<(Source, bool)>, pins: Vec<[u8; 32]>, until: Option<i64> }
#[derive(Clone)]
enum Source { System, /** Certificates that somebody has added to the system: there are none. */ Nobody, Own(Rc<Vec<Vec<u8>>>) }

impl Rules {
    /// As Android does, a configuration with mistakes is not used in part: `Err` says what is wrong.
    fn of(ui: &mut Ui) -> Result<Rules, String> {
        let app = ui.application().cloned().unwrap_or_default();
        let told = app.attr("networkSecurityConfig").filter(|a| a.val.data != 0).map(|a| a.val);
        let old = ui.target_sdk() < 28;
        let Some(file) = told else {
            let c = ui.flag(&app, "usesCleartextTraffic").unwrap_or(old);
            return Ok(Rules { base: Rc::new(Rule { cleartext: c, trust: Trust::system() }), domains: vec![] });
        };
        let path = ui.file(file).ok_or("no such file")?;
        let x = ui.xml(&path).filter(|x| &*x.name == "network-security-config").ok_or("not a network security configuration")?;
        // What a build for testing adds to everything.
        let mut extra = vec![];
        if ui.flag(&app, "debuggable") == Some(true) { for d in x.find("debug-overrides") { extra.extend(anchors(ui, d, true)?.unwrap_or_default()) } }
        let start = Said { cleartext: old, anchors: vec![(Source::System, false)], pins: vec![], until: None };
        let base = match x.find("base-config").next() { Some(b) => said(ui, b, &start)?, None => start };
        let mut r = Rules { base: rule(&base, &extra)?, domains: vec![] };
        for d in x.find("domain-config") { r.add(ui, d, &base, &extra, 0)? }
        Ok(r)
    }
    fn add(&mut self, ui: &mut Ui, x: &Node, parent: &Said, extra: &[(Source, bool)], depth: usize) -> Result<(), String> {
        if depth > 20 { return Err("too deep".into()) }
        let s = said(ui, x, parent)?;
        let made = rule(&s, extra)?;
        let mut none = true;
        for d in x.find("domain") {
            let name = d.text.trim().to_lowercase();
            if name.is_empty() { return Err("domain without a name".into()) }
            if self.domains.iter().any(|o| o.name == name) { return Err(format!("{name} has already been specified")) }
            self.domains.push(Domain { name, below: ui.flag(d, "includeSubdomains").unwrap_or(false), rule: made.clone() });
            none = false;
        }
        if none { return Err("No domain elements in domain-config".into()) }
        for k in x.find("domain-config") { self.add(ui, k, &s, extra, depth + 1)? }
        Ok(())
    }
    /// The most exact one that fits.
    fn find(&self, host: &str) -> &Rc<Rule> {
        let h = host.to_lowercase();
        let h = h.strip_suffix('.').unwrap_or(&h);
        let fits = |d: &&Domain| d.name == h || d.below && h.strip_suffix(&d.name).is_some_and(|r| r.ends_with('.'));
        self.domains.iter().filter(fits).max_by_key(|d| d.name.len()).map_or(&self.base, |d| &d.rule)
    }
}

fn said(ui: &mut Ui, x: &Node, parent: &Said) -> Result<Said, String> {
    let mut s = parent.clone();
    if let Some(c) = ui.flag(x, "cleartextTrafficPermitted") { s.cleartext = c }
    if let Some(a) = anchors(ui, x, false)? { s.anchors = a }
    if let Some(p) = x.find("pin-set").next() {
        s.until = match p.attr("expiration") { Some(a) => Some(ui.attr_text(a).and_then(|t| day(t.trim())).ok_or("Invalid expiration date in pin-set")?), None => None };
        s.pins.clear();
        for k in p.find("pin") {
            if k.attr("digest").and_then(|a| ui.attr_text(a)).as_deref() != Some("SHA-256") { return Err("Unsupported pin digest algorithm".into()) }
            s.pins.push(base64(k.text.trim()).and_then(|b| b.try_into().ok()).ok_or("bad pin")?);
        }
    }
    Ok(s)
}
/// Whom an element trusts. Nothing if it does not say.
fn anchors(ui: &mut Ui, x: &Node, debug: bool) -> Result<Option<Vec<(Source, bool)>>, String> {
    let mut v = None;
    for t in x.find("trust-anchors") {
        let v = v.get_or_insert_with(Vec::new);
        for c in t.find("certificates") {
            let free = ui.flag(c, "overridePins").unwrap_or(debug);
            let a = c.attr("src").ok_or("certificates element missing src attribute")?;
            let s = if a.val.ty == REF {
                let b = ui.file(a.val).and_then(|p| ui.zip.read(&p)).ok_or("certificates that are not there")?;
                Source::Own(Rc::new(super::der::split(&b).ok_or("certificates that cannot be read")?))
            } else { match ui.attr_text(a).as_deref() { Some("system") => Source::System, Some("user" | "wfa") => Source::Nobody, _ => return Err("Unknown certificates src. Should be one of system|user|@resourceVal".into()) } };
            v.push((s, free));
        }
    }
    Ok(v)
}
fn rule(s: &Said, extra: &[(Source, bool)]) -> Result<Rc<Rule>, String> {
    let all: Vec<_> = s.anchors.iter().chain(extra).collect();
    let trust = if s.pins.is_empty() && matches!(all[..], [(Source::System, _)]) { Trust::system() } else {
        let mut t = Trust::default();
        t.pins = s.pins.clone();
        t.until = s.until;
        // Those that need no pins come first: the first of the same is the one that counts.
        for free in [true, false] { for (s, f) in &all { if *f == free { match s { Source::System => t.add_system(free), Source::Nobody => {}, Source::Own(v) => for c in v.iter() { if !t.add(c.clone(), free) { return Err("certificates that cannot be read".into()) } } } } } }
        Arc::new(t)
    };
    Ok(Rc::new(Rule { cleartext: s.cleartext, trust }))
}
/// A date as milliseconds since 1970: 2030-12-31.
fn day(s: &str) -> Option<i64> {
    let mut p = s.splitn(3, '-').map(|n| n.parse::<i64>().ok());
    let (y, m, d) = (p.next()??, p.next()??, p.next()??);
    if !(1970..10_000).contains(&y) || !(1..=12).contains(&m) || !(1..=31).contains(&d) { return None }
    let (y, m) = if m > 2 { (y, m - 3) } else { (y - 1, m + 9) };
    Some((y * 365 + y / 4 - y / 100 + y / 400 + (m * 153 + 2) / 5 + d - 1 - 719_468) * 86_400_000)
}
fn base64(s: &str) -> Option<Vec<u8>> {
    let (mut v, mut n, mut k) = (vec![], 0u32, 0);
    for c in s.trim_end_matches('=').bytes() {
        n = n << 6 | match c { b'A'..=b'Z' => c - b'A', b'a'..=b'z' => c - b'a' + 26, b'0'..=b'9' => c - b'0' + 52, b'+' | b'-' => 62, b'/' | b'_' => 63, _ => return None } as u32;
        k += 6;
        if k >= 8 { k -= 8; v.push((n >> k) as u8) }
    }
    Some(v)
}

impl Ui {
    /// An attribute that is true or false. The value may stand in the resources.
    pub fn flag(&self, x: &Node, name: &str) -> Option<bool> {
        let a = x.attr(name)?;
        match a.val.ty { STR => match a.text.as_deref()?.trim() { "true" | "1" => Some(true), "false" | "0" => Some(false), _ => None }, _ => self.deref(a.val).map(|v| v.data != 0) }
    }
    /// The version of Android that the app was made for.
    pub fn target_sdk(&self) -> u32 {
        let Some(u) = self.manifest.find("uses-sdk").next() else { return 1 };
        let n = |k: &str| u.attr(k).and_then(|a| if a.val.ty == DEC { Some(a.val.data) } else { self.attr_text(a)?.parse().ok() });
        n("targetSdkVersion").or_else(|| n("minSdkVersion")).unwrap_or(1)
    }
    /// The file that a resource stands for.
    fn file(&self, v: crate::res::Raw) -> Option<String> { self.deref(v).filter(|v| v.ty == STR).and_then(|v| self.text_of(v)) }
}

fn rules(vm: &mut Vm) -> Result<Rc<Rules>, Stop> {
    if vm.ui.rules.is_none() {
        match Rules::of(&mut vm.ui) {
            Ok(r) => vm.ui.rules = Some(Rc::new(r)),
            Err(e) => return Err(vm.throw("java/lang/RuntimeException", &format!("Failed to parse the network security configuration: {e}"))),
        }
    }
    Ok(vm.ui.rules.clone().unwrap())
}
fn rule_for(vm: &mut Vm, host: u64) -> Result<Rc<Rule>, Stop> { let r = rules(vm)?; Ok(if host == 0 { r.base.clone() } else { let h = vm.s(host as Ref); r.find(&h).clone() }) }

pub fn register(g: &mut Registry) {
    g.def("azz/Policy", "java/lang/Object", "", "", &[
        ("cleartext", |vm, a, _| { let r = rule_for(vm, a[0])?; z(r.cleartext) }),
        ("trust", |vm, a, _| { let r = rule_for(vm, a[0])?; x509::hold_trust(vm, r.trust.clone()) }),
        ("differs", |vm, _, _| { let r = rules(vm)?; z(!r.domains.is_empty()) }),
        ("same", |vm, a, _| { let (x, y) = (rule_for(vm, a[0])?, rule_for(vm, a[1])?); z(Rc::ptr_eq(&x, &y)) }),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn the_most_exact_domain_counts() {
        let rule = |cleartext| Rc::new(Rule { cleartext, trust: Trust::system() });
        let d = |name: &str, below, c| Domain { name: name.into(), below, rule: rule(c) };
        let r = Rules { base: rule(false), domains: vec![d("example.com", true, true), d("safe.example.com", true, false), d("one.org", false, true)] };
        for (h, c) in [("example.com", true), ("EXAMPLE.com.", true), ("a.b.example.com", true), ("safe.example.com", false), ("x.safe.example.com", false), ("notexample.com", false), ("one.org", true), ("www.one.org", false), ("", false)] { assert_eq!(r.find(h).cleartext, c, "{h}") }
    }
    #[test] fn dates_and_pins() {
        assert_eq!(day("1970-01-01"), Some(0));
        assert_eq!(day("2000-03-01"), Some(951_868_800_000));
        assert_eq!(day("2026-12-25"), Some(1_798_156_800_000));
        for s in ["", "2026", "2026-13-01", "2026-1", "a-b-c"] { assert_eq!(day(s), None) }
        assert_eq!(base64("AAEC/w=="), Some(vec![0, 1, 2, 255]));
        assert_eq!(base64("A*"), None);
    }
}
