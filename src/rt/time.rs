//! Dates, calendars, time zones and locales.
use super::*;

fn r(v: u64) -> Ref { v as Ref }

/// Days since 1970-01-01 to year, month (1-12) and day, and back.
pub fn civil(z: i64) -> (i64, i64, i64) { let z = z + 719468; let e = z.div_euclid(146097); let d = z.rem_euclid(146097); let y = (d - d / 1460 + d / 36524 - d / 146096) / 365; let n = d - (365 * y + y / 4 - y / 100); let m = (5 * n + 2) / 153; let mo = if m < 10 { m + 3 } else { m - 9 }; (y + e * 400 + (mo <= 2) as i64, mo, n - (153 * m + 2) / 5 + 1) }
pub fn days(y: i64, m: i64, d: i64) -> i64 { let y = y - (m <= 2) as i64; let e = y.div_euclid(400); let n = y.rem_euclid(400); let k = (153 * (m + if m > 2 { -3 } else { 9 }) + 2) / 5 + d - 1; e * 146097 + n * 365 + n / 4 - n / 100 + k - 719468 }

pub use super::zones::offset;

pub fn locale(vm: &mut Vm, lang: &str, country: &str) -> Ref { let l = vm.new("java/util/Locale", Data::None); let (a, b) = (vm.str(lang), vm.str(country)); vm.set(l, "lang", a as u64); vm.set(l, "country", b as u64); l }
pub fn default_locale(vm: &mut Vm) -> Ref { if let Some(l) = vm.globals.get("locale") { return *l } let g = vm.ui.lang.clone(); let l = locale(vm, &g, crate::locale::region(&g)); vm.globals.insert("locale".into(), l); l }


pub fn register(g: &mut Registry) {
    g.def("java/util/Locale", "java/lang/Object", "", "lang country", &[
        ("<init>", |vm, a, m| { vm.set(r(a[0]), "lang", a[1]); let c = if m.argc() > 1 { a[2] } else { vm.str("") as u64 }; vm.set(r(a[0]), "country", c); NOTHING }), ("getDefault", |vm, _, _| o(default_locale(vm))), ("setDefault", |vm, a, _| { vm.globals.insert("locale".into(), r(*a.last().unwrap())); NOTHING }), ("getLanguage", |vm, a, _| Ok(vm.get(r(a[0]), "lang"))), ("getCountry", |vm, a, _| Ok(vm.get(r(a[0]), "country"))), ("getVariant", |vm, _, _| o(vm.str(""))),
        ("forLanguageTag", |vm, a, _| { let s = vm.s(r(a[0])); let (x, y) = s.split_once(['-', '_']).unwrap_or((&s, "")); o(locale(vm, x, y)) }), ("toLanguageTag", |vm, a, _| { let (x, y) = (vm.s(r(vm.get(r(a[0]), "lang"))), vm.s(r(vm.get(r(a[0]), "country")))); let s = if y.is_empty() { x } else { format!("{x}-{y}") }; o(vm.str(&s)) }), ("toString", |vm, a, _| { let (x, y) = (vm.s(r(vm.get(r(a[0]), "lang"))), vm.s(r(vm.get(r(a[0]), "country")))); let s = if y.is_empty() { x } else { format!("{x}_{y}") }; o(vm.str(&s)) }),
        ("getDisplayLanguage", |vm, a, _| { let s = match &*vm.s(r(vm.get(r(a[0]), "lang"))) { "id" | "in" => "Indonesia".into(), "en" => "English".into(), x => x.to_string() }; o(vm.str(&s)) }), ("equals", |vm, a, _| z(a[1] != 0 && vm.is(r(a[1]), "java/util/Locale") && vm.s(r(vm.get(r(a[0]), "lang"))) == vm.s(r(vm.get(r(a[1]), "lang"))) && vm.s(r(vm.get(r(a[0]), "country"))) == vm.s(r(vm.get(r(a[1]), "country"))))), ("hashCode", |vm, a, _| { let x = r(vm.get(r(a[0]), "lang")); i(vm.hash(x)?) }), ("getAvailableLocales", |vm, _, _| o(vm.array("[Ljava/util/Locale;", vec![]))),
    ]);
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn dates() {
        assert_eq!(civil(0), (1970, 1, 1));
        assert_eq!(days(2024, 2, 29), 19782);
    }
}
