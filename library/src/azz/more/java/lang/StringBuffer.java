package azz.more.java.lang;

import java.util.stream.IntStream;

final class StringBuffer {
    private StringBuffer() { }
    static void getChars(java.lang.StringBuffer b, int from, int to, char[] out, int at) { b.substring(from, to).getChars(0, to - from, out, at); }
    static int compareTo(java.lang.StringBuffer b, java.lang.StringBuffer o) { return b.toString().compareTo(o.toString()); }
    static int compareTo(java.lang.StringBuffer b, java.lang.Object o) { return b.toString().compareTo(((java.lang.StringBuffer) o).toString()); }
    static IntStream chars(java.lang.StringBuffer b) { return b.toString().chars(); }
    static IntStream codePoints(java.lang.StringBuffer b) { return b.toString().codePoints(); }
    static int codePointAt(java.lang.StringBuffer b, int i) { return java.lang.Character.codePointAt(b, i); }
    static int codePointBefore(java.lang.StringBuffer b, int i) { return java.lang.Character.codePointBefore(b, i); }
    static int codePointCount(java.lang.StringBuffer b, int from, int to) { return java.lang.Character.codePointCount(b, from, to); }
    static int offsetByCodePoints(java.lang.StringBuffer b, int i, int n) { return java.lang.Character.offsetByCodePoints(b, i, n); }
}
