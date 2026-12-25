//! What differs from language to language, beyond the words: the country that goes with it, how numbers and money are
//! written, and which form of a word goes with a number. The facts are from CLDR.

/// The code of a language such as `en`, from what the system says (`en_GB.UTF-8`). English if it says nothing useful.
pub fn code(s: &str) -> String {
    let c = s.split(['_', '-', '.', '@']).next().unwrap_or("");
    match c { "in" => "id", "iw" => "he", "ji" => "yi", "tl" => "fil", "no" => "nb", _ if matches!(c.len(), 2 | 3) && c.bytes().all(|b| b.is_ascii_lowercase()) => c, _ => "en" }.into()
}

/// The country where most of the people who speak a language live, or an empty text.
pub fn region(lang: &str) -> &'static str {
    match lang {
        "id" | "in" | "jv" | "su" => "ID", "en" => "US", "ms" => "MY", "es" => "ES", "fr" => "FR", "de" => "DE", "pt" => "BR", "it" => "IT", "nl" => "NL", "ru" => "RU", "uk" => "UA",
        "pl" => "PL", "cs" => "CZ", "sk" => "SK", "ro" => "RO", "hu" => "HU", "tr" => "TR", "sv" => "SE", "da" => "DK", "nb" => "NO", "fi" => "FI", "el" => "GR", "bg" => "BG", "vi" => "VN",
        "th" => "TH", "fil" => "PH", "ja" => "JP", "ko" => "KR", "zh" => "CN", "hi" => "IN",
        _ => "",
    }
}

/// The marks before the decimals and between the thousands.
pub fn marks(lang: &str, country: &str) -> (char, char) {
    match (lang, country) {
        ("es", "MX" | "US" | "PR" | "GT" | "HN" | "NI" | "PA" | "PE" | "SV" | "DO") => ('.', ','),
        ("de", "CH" | "LI") | ("it", "CH") => ('.', '’'),
        ("de", "AT") => (',', '\u{a0}'),
        ("pt", "PT") => (',', '\u{a0}'),
        ("fr", "CA") => (',', '\u{a0}'),
        ("id" | "in" | "jv" | "su" | "es" | "de" | "pt" | "it" | "nl" | "ro" | "tr" | "da" | "el" | "vi" | "hr" | "sl", _) => (',', '.'),
        ("fr", _) => (',', '\u{202f}'),
        ("ru" | "uk" | "pl" | "cs" | "sk" | "hu" | "sv" | "nb" | "fi" | "bg", _) => (',', '\u{a0}'),
        _ => ('.', ','),
    }
}

/// The sign of a country's money.
pub fn money(country: &str) -> &'static str {
    match country {
        "ID" => "Rp", "US" => "$", "MY" => "RM", "GB" => "£", "JP" => "￥", "CN" => "¥", "IN" => "₹", "BR" => "R$", "KR" => "₩", "PH" => "₱", "VN" => "₫", "TR" => "₺", "RU" => "₽", "UA" => "₴",
        "PL" => "zł", "CZ" => "Kč", "HU" => "Ft", "SE" | "NO" => "kr", "DK" => "kr.", "RO" => "RON", "TH" => "฿", "SG" | "AU" | "CA" | "MX" => "$",
        "ES" | "FR" | "DE" | "IT" | "NL" | "AT" | "BE" | "FI" | "GR" | "IE" | "PT" | "SK" => "€",
        _ => "¤",
    }
}
/// The pattern of an amount of money, with `¤` where the sign goes.
pub fn money_pattern(lang: &str, country: &str) -> &'static str {
    match (lang, country) {
        ("ja", "JP") | ("ko", "KR") => "¤#,##0",
        ("vi", _) => "#,##0\u{a0}¤",
        ("en" | "ja" | "ko" | "zh" | "hi" | "th" | "fil", _) | ("tr", _) | ("es", "MX" | "US") => "¤#,##0.00",
        ("id" | "in" | "ms" | "pt" | "nl" | "jv" | "su", _) if country != "PT" => "¤\u{a0}#,##0.00",
        ("", _) => "¤\u{a0}#,##0.00",
        _ => "#,##0.00\u{a0}¤",
    }
}

/// The pattern of a part of a hundred.
pub fn percent_pattern(lang: &str, country: &str) -> &'static str {
    match (lang, country) {
        ("tr", _) => "%#,##0",
        ("es", "MX" | "US") | ("de", "CH" | "LI") => "#,##0%",
        ("es" | "fr" | "de" | "ru" | "cs" | "sk" | "ro" | "sv" | "da" | "nb" | "fi" | "bg" | "sl" | "hr", _) => "#,##0\u{a0}%",
        _ => "#,##0%",
    }
}

/// The form of a word that goes with a whole number, in the order of Android's `quantity`:
/// 4 for all others, 5 zero, 6 one, 7 two, 8 few, 9 many.
pub fn plural(lang: &str, n: i32) -> u32 {
    const OTHER: u32 = 4;
    const ZERO: u32 = 5;
    const ONE: u32 = 6;
    const TWO: u32 = 7;
    const FEW: u32 = 8;
    const MANY: u32 = 9;
    let n = n.unsigned_abs();
    let (ten, hundred) = (n % 10, n % 100);
    let few = (2..=4).contains(&ten) && !(12..=14).contains(&hundred);
    let million = n != 0 && n % 1_000_000 == 0;
    match lang {
        "id" | "in" | "ms" | "jv" | "su" | "ja" | "ko" | "zh" | "vi" | "th" | "lo" | "my" | "km" => OTHER,
        "fr" | "pt" => if n < 2 { ONE } else if million { MANY } else { OTHER },
        "hi" | "bn" | "fa" | "gu" | "kn" | "am" | "zu" | "hy" => if n < 2 { ONE } else { OTHER },
        "es" | "it" | "ca" => if n == 1 { ONE } else if million { MANY } else { OTHER },
        "ru" | "uk" | "be" => if ten == 1 && hundred != 11 { ONE } else if few { FEW } else { MANY },
        "hr" | "sr" | "bs" => if ten == 1 && hundred != 11 { ONE } else if few { FEW } else { OTHER },
        "pl" => if n == 1 { ONE } else if few { FEW } else { MANY },
        "cs" | "sk" => if n == 1 { ONE } else if (2..=4).contains(&n) { FEW } else { OTHER },
        "ro" => if n == 1 { ONE } else if n == 0 || (1..=19).contains(&hundred) { FEW } else { OTHER },
        "sl" => match hundred { 1 => ONE, 2 => TWO, 3 | 4 => FEW, _ => OTHER },
        "lt" => if ten == 1 && !(11..=19).contains(&hundred) { ONE } else if ten > 1 && !(11..=19).contains(&hundred) { FEW } else { OTHER },
        "lv" => if ten == 0 || (11..=19).contains(&hundred) { ZERO } else if ten == 1 { ONE } else { OTHER },
        "he" | "iw" => match n { 1 => ONE, 2 => TWO, _ => OTHER },
        "ar" => match n { 0 => ZERO, 1 => ONE, 2 => TWO, _ if (3..=10).contains(&hundred) => FEW, _ if hundred >= 11 => MANY, _ => OTHER },
        "fil" | "tl" => if matches!(n, 1..=3) || !matches!(ten, 4 | 6 | 9) { ONE } else { OTHER },
        _ => if n == 1 { ONE } else { OTHER },
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn codes_of_languages() {
        for (s, want) in [("en_GB.UTF-8", "en"), ("id_ID", "id"), ("in", "id"), ("pt-BR", "pt"), ("fil_PH", "fil"), ("C", "en"), ("C.UTF-8", "en"), ("POSIX", "en"), ("", "en"), ("dé", "en"), ("../x", "en")] { assert_eq!(code(s), want, "{s}") }
    }
    #[test] fn forms_that_go_with_numbers() {
        let all = |l: &str, n: &[i32]| n.iter().map(|n| plural(l, *n)).collect::<Vec<_>>();
        assert_eq!(all("en", &[0, 1, 2, -1]), [4, 6, 4, 6]);
        assert_eq!(all("id", &[0, 1, 2]), [4, 4, 4]);
        assert_eq!(all("fr", &[0, 1, 2, 1_000_000]), [6, 6, 4, 9]);
        assert_eq!(all("ru", &[1, 2, 5, 11, 12, 21, 22, 25, 111]), [6, 8, 9, 9, 9, 6, 8, 9, 9]);
        assert_eq!(all("pl", &[1, 2, 5, 12, 21, 22]), [6, 8, 9, 9, 9, 8]);
        assert_eq!(all("ar", &[0, 1, 2, 3, 11, 100, 102, i32::MIN]), [5, 6, 7, 8, 9, 4, 4, 9]);
    }
}
