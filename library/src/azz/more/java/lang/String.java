package azz.more.java.lang;

import java.lang.Object;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

final class String {
    private String() { }
    static java.lang.String formatted(java.lang.String s, Object... a) { return java.lang.String.format(s, a); }
    static Object transform(java.lang.String s, Function f) { return f.apply(s); }
    static java.lang.String stripLeading(java.lang.String s) { int i = 0; while (i < s.length() && java.lang.Character.isWhitespace(s.charAt(i))) i++; return s.substring(i); }
    static java.lang.String stripTrailing(java.lang.String s) { int i = s.length(); while (i > 0 && java.lang.Character.isWhitespace(s.charAt(i - 1))) i--; return s.substring(0, i); }
    private static List<java.lang.String> split(java.lang.String s) {
        List<java.lang.String> l = new ArrayList<>();
        for (int i = 0; i < s.length(); ) {
            int e = i;
            while (e < s.length() && s.charAt(e) != '\n' && s.charAt(e) != '\r') e++;
            l.add(s.substring(i, e));
            i = e + (s.startsWith("\r\n", e) ? 2 : 1);
        }
        return l;
    }
    static Stream lines(java.lang.String s) { return split(s).stream(); }
    static java.lang.String indent(java.lang.String s, int n) {
        java.lang.StringBuilder b = new java.lang.StringBuilder();
        for (java.lang.String l : split(s)) {
            for (int i = 0; i < n; i++) b.append(' ');
            int cut = 0;
            while (cut < -n && cut < l.length() && java.lang.Character.isWhitespace(l.charAt(cut))) cut++;
            b.append(l, cut, l.length()).append('\n');
        }
        return b.toString();
    }
    static java.lang.String stripIndent(java.lang.String s) {
        if (s.isEmpty()) return s;
        List<java.lang.String> l = split(s);
        char last = s.charAt(s.length() - 1);
        boolean open = last == '\n' || last == '\r';
        if (open) l.add("");
        int min = java.lang.Integer.MAX_VALUE;
        for (int i = 0; i < l.size(); i++) { java.lang.String x = l.get(i); int n = x.length() - stripLeading(x).length(); if (n < x.length() || i == l.size() - 1) min = java.lang.Math.min(min, n); }
        java.lang.StringBuilder b = new java.lang.StringBuilder();
        for (int i = 0; i < l.size(); i++) { if (i > 0) b.append('\n'); java.lang.String x = l.get(i); b.append(x.length() < min ? "" : stripTrailing(x.substring(min))); }
        return b.toString();
    }
    static java.lang.String replaceAll(java.lang.String s, java.lang.String regex, java.lang.String replacement) { return java.util.regex.Pattern.compile(regex).matcher(s).replaceAll(replacement); }
    static java.lang.String replaceFirst(java.lang.String s, java.lang.String regex, java.lang.String replacement) { return java.util.regex.Pattern.compile(regex).matcher(s).replaceFirst(replacement); }
}
