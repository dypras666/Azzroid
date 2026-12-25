package azz.more.java.lang;

import java.util.stream.IntStream;

final class StringBuilder {
    private StringBuilder() { }
    static void getChars(java.lang.StringBuilder b, int from, int to, char[] out, int at) { b.substring(from, to).getChars(0, to - from, out, at); }
    static int compareTo(java.lang.StringBuilder b, java.lang.StringBuilder o) { return b.toString().compareTo(o.toString()); }
    static int compareTo(java.lang.StringBuilder b, java.lang.Object o) { return b.toString().compareTo(((java.lang.StringBuilder) o).toString()); }
    static IntStream chars(java.lang.StringBuilder b) { return b.toString().chars(); }
    static IntStream codePoints(java.lang.StringBuilder b) { return b.toString().codePoints(); }
    static int codePointAt(java.lang.StringBuilder b, int i) { return java.lang.Character.codePointAt(b, i); }
    static int codePointBefore(java.lang.StringBuilder b, int i) { return java.lang.Character.codePointBefore(b, i); }
    static int codePointCount(java.lang.StringBuilder b, int from, int to) { return java.lang.Character.codePointCount(b, from, to); }
    static int offsetByCodePoints(java.lang.StringBuilder b, int i, int n) { return java.lang.Character.offsetByCodePoints(b, i, n); }
}
