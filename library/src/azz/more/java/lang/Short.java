package azz.more.java.lang;

import java.lang.NumberFormatException;
import java.lang.String;

final class Short {
    private Short() { }
    static int compareUnsigned(short a, short b) { return (a & 0xffff) - (b & 0xffff); }
    static int toUnsignedInt(short v) { return v & 0xffff; }
    static long toUnsignedLong(short v) { return v & 0xffffL; }
    static short reverseBytes(short v) { return (short) (v << 8 | v >> 8 & 0xff); }
    static java.lang.Short valueOf(String s) { return java.lang.Short.parseShort(s); }
    static java.lang.Short valueOf(String s, int radix) { return java.lang.Short.parseShort(s, radix); }
    static java.lang.Short decode(String s) {
        int v = java.lang.Integer.decode(s);
        if (v < java.lang.Short.MIN_VALUE || v > java.lang.Short.MAX_VALUE) throw new NumberFormatException("Value " + v + " out of range from input " + s);
        return (short) v;
    }
}
