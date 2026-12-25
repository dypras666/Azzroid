package azz.more.java.lang;

import java.lang.CharSequence;
import java.lang.NumberFormatException;
import java.lang.String;

final class Integer {
    private Integer() { }
    static int compareUnsigned(int a, int b) { return java.lang.Integer.compare(a + java.lang.Integer.MIN_VALUE, b + java.lang.Integer.MIN_VALUE); }
    static int divideUnsigned(int a, int b) { return (int) ((a & 0xffffffffL) / (b & 0xffffffffL)); }
    static int remainderUnsigned(int a, int b) { return (int) ((a & 0xffffffffL) % (b & 0xffffffffL)); }
    static int reverseBytes(int v) { return v << 24 | (v & 0xff00) << 8 | v >>> 8 & 0xff00 | v >>> 24; }
    static String toUnsignedString(int v) { return java.lang.Long.toString(v & 0xffffffffL); }
    static String toUnsignedString(int v, int radix) { return java.lang.Long.toString(v & 0xffffffffL, radix); }
    static int parseUnsignedInt(String s) { return parseUnsignedInt(s, 10); }
    static int parseUnsignedInt(CharSequence s, int from, int to, int radix) { return parseUnsignedInt(s.subSequence(from, to).toString(), radix); }
    static int parseUnsignedInt(String s, int radix) {
        if (s == null) throw new NumberFormatException("null");
        if (s.startsWith("-")) throw new NumberFormatException("Illegal leading minus sign on unsigned string " + s + ".");
        long v = java.lang.Long.parseLong(s, radix);
        if (v > 0xffffffffL) throw new NumberFormatException("String value " + s + " exceeds range of unsigned int.");
        return (int) v;
    }
    static java.lang.Integer decode(String s) {
        long v;
        try { v = java.lang.Long.decode(s); } catch (NumberFormatException e) { if (s.isEmpty() || e.getMessage().startsWith("Sign")) throw e; throw Long.wrong(s); }
        if ((int) v != v) throw Long.wrong(s);
        return (int) v;
    }
}
