package azz.more.java.lang;

import java.lang.NumberFormatException;
import java.lang.String;

final class Byte {
    private Byte() { }
    static int compareUnsigned(byte a, byte b) { return (a & 0xff) - (b & 0xff); }
    static int toUnsignedInt(byte v) { return v & 0xff; }
    static long toUnsignedLong(byte v) { return v & 0xffL; }
    static java.lang.Byte valueOf(String s) { return java.lang.Byte.parseByte(s); }
    static java.lang.Byte valueOf(String s, int radix) { return java.lang.Byte.parseByte(s, radix); }
    static java.lang.Byte decode(String s) {
        int v = java.lang.Integer.decode(s);
        if (v < java.lang.Byte.MIN_VALUE || v > java.lang.Byte.MAX_VALUE) throw new NumberFormatException("Value " + v + " out of range from input " + s);
        return (byte) v;
    }
}
