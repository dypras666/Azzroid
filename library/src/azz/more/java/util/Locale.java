package azz.more.java.util;

import java.util.Collections;
import java.util.Set;

final class Locale {
    private Locale() { }
    static String getScript(java.util.Locale l) { return ""; }
    static boolean hasExtensions(java.util.Locale l) { return false; }
    static String getExtension(java.util.Locale l, char c) { return null; }
    static Set getExtensionKeys(java.util.Locale l) { return Collections.emptySet(); }
    static Set getUnicodeLocaleKeys(java.util.Locale l) { return Collections.emptySet(); }
    static Set getUnicodeLocaleAttributes(java.util.Locale l) { return Collections.emptySet(); }
    static String getUnicodeLocaleType(java.util.Locale l, String key) { return null; }
    static java.util.Locale stripExtensions(java.util.Locale l) { return l; }
    static String getDisplayScript(java.util.Locale l) { return ""; }
    static String getDisplayScript(java.util.Locale l, java.util.Locale in) { return ""; }
    static String getDisplayVariant(java.util.Locale l) { return l.getVariant(); }
    static String getDisplayVariant(java.util.Locale l, java.util.Locale in) { return l.getVariant(); }
    static String getDisplayCountry(java.util.Locale l) {
        switch (l.getCountry()) {
            case "ID": return "Indonesia";
            case "US": return "United States";
            case "GB": return "United Kingdom";
            case "MY": return "Malaysia";
            case "SG": return "Singapore";
            case "AU": return "Australia";
            case "JP": return "Japan";
            case "KR": return "South Korea";
            case "CN": return "China";
            case "IN": return "India";
            case "DE": return "Germany";
            case "FR": return "France";
            case "NL": return "Netherlands";
            default: return l.getCountry();
        }
    }
    static String getDisplayCountry(java.util.Locale l, java.util.Locale in) { return getDisplayCountry(l); }
    static String getDisplayName(java.util.Locale l) { return l.getLanguage().isEmpty() ? getDisplayCountry(l) : l.getCountry().isEmpty() ? l.getDisplayLanguage() : l.getDisplayLanguage() + " (" + getDisplayCountry(l) + ")"; }
    static String getDisplayName(java.util.Locale l, java.util.Locale in) { return getDisplayName(l); }
}
