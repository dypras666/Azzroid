package azz.more.java.lang;

import java.lang.Integer;
import java.lang.Long;
import java.lang.ArithmeticException;
import java.lang.IllegalArgumentException;

final class Math {
    private Math() { }
    private static ArithmeticException over(java.lang.String what) { return new ArithmeticException(what + " overflow"); }
    static int absExact(int a) { if (a == java.lang.Integer.MIN_VALUE) throw new ArithmeticException("Overflow to represent absolute value of Integer.MIN_VALUE"); return a < 0 ? -a : a; }
    static long absExact(long a) { if (a == java.lang.Long.MIN_VALUE) throw new ArithmeticException("Overflow to represent absolute value of Long.MIN_VALUE"); return a < 0 ? -a : a; }
    static int incrementExact(int a) { if (a == java.lang.Integer.MAX_VALUE) throw over("integer"); return a + 1; }
    static long incrementExact(long a) { if (a == java.lang.Long.MAX_VALUE) throw over("long"); return a + 1; }
    static int decrementExact(int a) { if (a == java.lang.Integer.MIN_VALUE) throw over("integer"); return a - 1; }
    static long decrementExact(long a) { if (a == java.lang.Long.MIN_VALUE) throw over("long"); return a - 1; }
    static int negateExact(int a) { if (a == java.lang.Integer.MIN_VALUE) throw over("integer"); return -a; }
    static long negateExact(long a) { if (a == java.lang.Long.MIN_VALUE) throw over("long"); return -a; }
    static int divideExact(int a, int b) { int q = a / b; if ((a & b & q) < 0) throw over("integer"); return q; }
    static long divideExact(long a, long b) { long q = a / b; if ((a & b & q) < 0) throw over("long"); return q; }
    static int floorDivExact(int a, int b) { divideExact(a, b); return java.lang.Math.floorDiv(a, b); }
    static long floorDivExact(long a, long b) { divideExact(a, b); return java.lang.Math.floorDiv(a, b); }
    static int ceilDiv(int a, int b) { int q = a / b; return (a ^ b) >= 0 && q * b != a ? q + 1 : q; }
    static long ceilDiv(long a, int b) { return ceilDiv(a, (long) b); }
    static long ceilDiv(long a, long b) { long q = a / b; return (a ^ b) >= 0 && q * b != a ? q + 1 : q; }
    static int ceilDivExact(int a, int b) { divideExact(a, b); return ceilDiv(a, b); }
    static long ceilDivExact(long a, long b) { divideExact(a, b); return ceilDiv(a, b); }
    static int ceilMod(int a, int b) { return a - ceilDiv(a, b) * b; }
    static int ceilMod(long a, int b) { return (int) (a - ceilDiv(a, (long) b) * b); }
    static long ceilMod(long a, long b) { return a - ceilDiv(a, b) * b; }
    static long multiplyFull(int a, int b) { return (long) a * b; }
    static long multiplyHigh(long a, long b) {
        long a1 = a >> 32, a0 = a & 0xffffffffL, b1 = b >> 32, b0 = b & 0xffffffffL;
        long t = a1 * b0 + (a0 * b0 >>> 32);
        return a1 * b1 + (t >> 32) + ((t & 0xffffffffL) + a0 * b1 >> 32);
    }
    static long unsignedMultiplyHigh(long a, long b) { return multiplyHigh(a, b) + (a >> 63 & b) + (b >> 63 & a); }
    static int clamp(long v, int min, int max) { if (min > max) throw new IllegalArgumentException(min + " > " + max); return (int) java.lang.Math.min(max, java.lang.Math.max(v, min)); }
    static long clamp(long v, long min, long max) { if (min > max) throw new IllegalArgumentException(min + " > " + max); return java.lang.Math.min(max, java.lang.Math.max(v, min)); }
    static double clamp(double v, double min, double max) { if (!(min <= max)) throw new IllegalArgumentException(min + " > " + max); return java.lang.Math.min(max, java.lang.Math.max(v, min)); }
    static float clamp(float v, float min, float max) { if (!(min <= max)) throw new IllegalArgumentException(min + " > " + max); return java.lang.Math.min(max, java.lang.Math.max(v, min)); }
    static int getExponent(double d) { return (int) (java.lang.Double.doubleToRawLongBits(d) >> 52 & 0x7ff) - 1023; }
    static int getExponent(float f) { return (java.lang.Float.floatToRawIntBits(f) >> 23 & 0xff) - 127; }
    static double nextDown(double d) { return -java.lang.Math.nextUp(-d); }
    static float nextDown(float f) { return -java.lang.Math.nextUp(-f); }
    static double scalb(double d, int n) {
        n = java.lang.Math.max(-2200, java.lang.Math.min(2200, n));
        // In steps, so that a result that is almost zero is rounded once.
        for (; n > 1000; n -= 1000) d *= 0x1p1000;
        for (; n < -1000; n += 900) d *= 0x1p-900;
        return n < -1022 ? d * 0x1p-1000 * java.lang.Double.longBitsToDouble((long) (n + 1000 + 1023) << 52) : d * java.lang.Double.longBitsToDouble((long) (n + 1023) << 52);
    }
    static float scalb(float f, int n) { return (float) scalb((double) f, n); }
}
