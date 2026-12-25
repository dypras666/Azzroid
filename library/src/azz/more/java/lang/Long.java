package azz.more.java.lang;

import java.lang.CharSequence;
import java.lang.NumberFormatException;
import java.lang.String;

/** What Rust does not have of java.lang.Long. Methods of an object get it as the first argument. */
final class Long {
    private Long() { }
    static int compareUnsigned(long a, long b) { return java.lang.Long.compare(a + java.lang.Long.MIN_VALUE, b + java.lang.Long.MIN_VALUE); }
    static long divideUnsigned(long a, long b) {
        if (b < 0) return compareUnsigned(a, b) < 0 ? 0 : 1;
        if (a >= 0) return a / b;
        long q = (a >>> 1) / b << 1;
        return compareUnsigned(a - q * b, b) >= 0 ? q + 1 : q;
    }
    static long remainderUnsigned(long a, long b) { return a - divideUnsigned(a, b) * b; }
    static long reverse(long v) {
        v = (v & 0x5555555555555555L) << 1 | v >>> 1 & 0x5555555555555555L;
        v = (v & 0x3333333333333333L) << 2 | v >>> 2 & 0x3333333333333333L;
        v = (v & 0x0f0f0f0f0f0f0f0fL) << 4 | v >>> 4 & 0x0f0f0f0f0f0f0f0fL;
        return reverseBytes(v);
    }
    static long reverseBytes(long v) {
        v = (v & 0x00ff00ff00ff00ffL) << 8 | v >>> 8 & 0x00ff00ff00ff00ffL;
        return v << 48 | (v & 0xffff0000L) << 16 | v >>> 16 & 0xffff0000L | v >>> 48;
    }
    static String toOctalString(long v) {
        char[] c = new char[22];
        int i = 22;
        do c[--i] = (char) ('0' + (v & 7)); while ((v >>>= 3) != 0);
        return new String(c, i, 22 - i);
    }
    static String toUnsignedString(long v) { return toUnsignedString(v, 10); }
    static String toUnsignedString(long v, int radix) {
        if (radix < 2 || radix > 36) radix = 10;
        if (v >= 0) return java.lang.Long.toString(v, radix);
        long q = divideUnsigned(v, radix);
        return java.lang.Long.toString(q, radix) + java.lang.Character.forDigit((int) (v - q * radix), radix);
    }
    static long parseUnsignedLong(String s) { return parseUnsignedLong(s, 10); }
    static long parseUnsignedLong(CharSequence s, int from, int to, int radix) { return parseUnsignedLong(s.subSequence(from, to).toString(), radix); }
    static long parseUnsignedLong(String s, int radix) {
        if (s == null) throw new NumberFormatException("null");
        int i = s.length() > 1 && s.charAt(0) == '+' ? 1 : 0;
        if (s.length() == i || s.charAt(0) == '-') throw new NumberFormatException(s.isEmpty() ? "For input string: \"\"" : "Illegal leading minus sign on unsigned string " + s + ".");
        long v = 0, most = divideUnsigned(-1, radix);
        for (; i < s.length(); i++) {
            int d = java.lang.Character.digit(s.charAt(i), radix);
            if (d < 0) throw new NumberFormatException("For input string: \"" + s + "\"");
            long n = v * radix + d;
            if (compareUnsigned(v, most) > 0 || compareUnsigned(n, v * radix) < 0) throw new NumberFormatException("String value " + s + " exceeds range of unsigned long.");
            v = n;
        }
        return v;
    }
    static java.lang.Long decode(String s) {
        int i = start(s), radix = radix(s, i);
        return java.lang.Long.parseLong((s.charAt(0) == '-' ? "-" : "") + s.substring(i + marks(s, i, radix)), radix);
    }
    private static int start(String s) {
        if (s.isEmpty()) throw new NumberFormatException("Zero length string");
        int i = s.charAt(0) == '-' || s.charAt(0) == '+' ? 1 : 0, n = i + marks(s, i, radix(s, i));
        if (s.startsWith("-", n) || s.startsWith("+", n)) throw new NumberFormatException("Sign character in wrong position");
        return i;
    }
    private static int radix(String s, int i) { return s.startsWith("0x", i) || s.startsWith("0X", i) || s.startsWith("#", i) ? 16 : s.startsWith("0", i) && s.length() > i + 1 ? 8 : 10; }
    private static int marks(String s, int i, int radix) { return radix == 10 ? 0 : radix == 8 || s.charAt(i) == '#' ? 1 : 2; }
    /** What Integer.decode says about a number that is none, or too large. */
    static NumberFormatException wrong(String s) {
        int i = start(s), radix = radix(s, i);
        return new NumberFormatException("For input string: \"" + (s.charAt(0) == '-' ? "-" : "") + s.substring(i + marks(s, i, radix)) + "\"" + (radix == 10 ? "" : " under radix " + radix));
    }
}
