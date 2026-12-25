//! Names below which everybody can have one: "com", "co.id", "github.io". A cookie for all of them would reach strangers.
//! The list is the one of publicsuffix.org, made smaller by tools/suffixes.py. It is unpacked when it is first needed.
use std::sync::OnceLock;

/// Is this one of them? The name is in small letters and ASCII.
pub fn is_shared(name: &str) -> bool {
    static LIST: OnceLock<Vec<&str>> = OnceLock::new();
    let list = LIST.get_or_init(|| {
        // A gzip file: ten bytes, then the packed data.
        let d = miniz_oxide::inflate::decompress_to_vec(&include_bytes!("../../assets/suffixes.gz")[10..]).unwrap_or_default();
        String::from_utf8(d).unwrap_or_default().leak().lines().collect()
    });
    let name = name.trim_end_matches('.');
    let has = |s: &str| list.binary_search(&s).is_ok();
    // "!city.kawasaki.jp" is an exception from "*.kawasaki.jp".
    let rest = name.split_once('.').map(|x| x.1);
    !name.is_empty() && !has(&format!("!{name}")) && (rest.is_none() || has(name) || rest.is_some_and(|r| has(&format!("*.{r}"))))
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn names_that_everybody_shares() {
        for s in ["com", "id", "co.id", "co.uk", "github.io", "madeup", "x.kawasaki.jp", "xn--p1ai", "xn--55qx5d.cn"] { assert!(is_shared(s), "{s}") }
        for s in ["", "example.com", "bank.co.id", "me.github.io", "city.kawasaki.jp", "a.x.kawasaki.jp", "www.city.kawasaki.jp", "kawasaki.com"] { assert!(!is_shared(s), "{s}") }
    }
}
