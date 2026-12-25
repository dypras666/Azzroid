package same;

import java.util.*;

/** Boxes and arithmetic. */
class Numbers {
    static void run(Out o) throws Exception {
        long[] ls = {0, 1, -1, 7, -10, 0x123456789abcdefL, Long.MIN_VALUE, Long.MAX_VALUE, 0xffffffff00000000L};
        for (long a : ls) {
            o.p("long " + a, Long.toUnsignedString(a) + " " + Long.toUnsignedString(a, 16) + " " + Long.toOctalString(a) + " " + Long.reverse(a) + " " + Long.reverseBytes(a) + " " + Long.compareUnsigned(a, 5));
            for (long b : ls) if (b != 0) o.p("unsigned", Long.divideUnsigned(a, b) + " " + Long.remainderUnsigned(a, b) + " " + Math.multiplyHigh(a, b) + " " + Math.floorMod(a, b));
            o.p("again", Long.parseUnsignedLong(Long.toUnsignedString(a)) == a && Long.parseUnsignedLong(Long.toUnsignedString(a, 36), 36) == a);
        }
        for (String s : new String[] {"18446744073709551615", "18446744073709551616", "-1", "", "+5", "12x", "99999999999999999999"}) o.t("unsigned " + s, () -> Long.toUnsignedString(Long.parseUnsignedLong(s)));
        for (String s : new String[] {"0x1F", "-0x10", "#ff", "010", "0", "-0", "9223372036854775807", "-9223372036854775808", "0x", "", "--1", "+077"}) { o.t("decode " + s, () -> Long.decode(s)); o.t("decode int " + s, () -> Integer.decode(s)); }
        for (String s : new String[] {"127", "-128", "128", "0x7f", "32768"}) { o.t("byte " + s, () -> Byte.decode(s)); o.t("short " + s, () -> Short.decode(s)); }
        for (String s : new String[] {null, "", "x", "ff", "2147483648", "-2147483648", "+7", "-"}) { o.t("int " + s, () -> Integer.parseInt(s)); o.t("hex " + s, () -> Integer.parseInt(s, 16)); o.t("short " + s, () -> Short.parseShort(s)); o.t("long hex " + s, () -> Long.parseLong(s, 16)); }
        for (int a : new int[] {0, 1, -1, 0x12345678, Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            o.p("int " + a, Integer.toUnsignedString(a) + " " + Integer.toUnsignedString(a, 2) + " " + Integer.reverseBytes(a) + " " + Integer.compareUnsigned(a, 100) + " " + Integer.divideUnsigned(a, 10) + " " + Integer.remainderUnsigned(a, 10) + " " + Integer.toUnsignedLong(a) + " " + Integer.parseUnsignedInt(Integer.toUnsignedString(a)));
            o.t("inc", () -> Math.incrementExact(a)); o.t("dec", () -> Math.decrementExact(a)); o.t("neg", () -> Math.negateExact(a));
            o.t("long inc", () -> Math.incrementExact((long) a)); o.p("full", Math.multiplyFull(a, a));
        }
        o.p("short", Short.reverseBytes((short) 0x1234) + " " + Short.toUnsignedInt((short) -2) + " " + Short.toUnsignedLong((short) -2) + " " + Short.compareUnsigned((short) -1, (short) 1) + " " + Short.valueOf("12") + " " + Short.valueOf("ff", 16));
        o.p("byte", Byte.toUnsignedInt((byte) -2) + " " + Byte.toUnsignedLong((byte) -1) + " " + Byte.compareUnsigned((byte) -1, (byte) 1) + " " + Byte.valueOf("12") + " " + Byte.valueOf("7f", 16));
        for (double d : new double[] {0, -0.0, 1, -1.5, 0.1, 1e300, Double.MIN_VALUE, Double.MIN_NORMAL, Double.MAX_VALUE, Double.NaN, Double.NEGATIVE_INFINITY}) {
            o.p("double " + d, Double.toHexString(d) + " " + Math.getExponent(d) + " " + Math.nextDown(d) + " " + Math.nextUp(d) + " " + Math.scalb(d, 3) + " " + Math.scalb(d, -1050) + " " + Math.scalb(d, 5000));
            o.p("float", Float.toHexString((float) d) + " " + Math.getExponent((float) d) + " " + Math.nextDown((float) d) + " " + Math.scalb((float) d, -5) + " " + Float.valueOf((float) d).isInfinite());
        }
        o.p("smallest float", Float.toHexString(Float.MIN_VALUE) + " " + Float.toHexString(Float.MIN_NORMAL) + " " + Float.toHexString(-3 * Float.MIN_VALUE));
        o.p("fma", Math.fma(0.1, 10, -1) + " " + Math.fma(1e200, 1e200, -1e300) + " " + Math.fma(3f, 4f, 5f) + " " + Math.fma(Double.NaN, 1, 1) + " " + Math.fma(1, 1, Double.POSITIVE_INFINITY));
        o.p("texts", String.join("|", " a b ".strip(), "x".repeat(3)));
        o.p("text", Character.getNumericValue('7') + " " + Character.isAlphabetic('q') + Character.isAlphabetic('1') + " " + Character.isIdeographic(0x6f22) + " " + Character.isValidCodePoint(0x110000) + Character.isBmpCodePoint(0x10000) + Character.isSupplementaryCodePoint(0x1f600));
        o.p("surrogates", (int) Character.highSurrogate(0x1f600) + " " + (int) Character.lowSurrogate(0x1f600) + " " + Character.isSurrogatePair('\ud83d', '\ude00') + " " + (int) Character.reverseBytes('\u1234'));
        String s = "a\ud83d\ude00b\ud83d";
        o.p("points", Character.codePointCount(s, 0, 5) + " " + s.codePointCount(0, 3) + " " + Character.offsetByCodePoints(s, 0, 3) + " " + Character.offsetByCodePoints(s, 5, -3) + " " + Character.codePointCount(s.toCharArray(), 1, 3));
        o.t("too far", () -> Character.offsetByCodePoints(s, 0, 9));
        StringBuilder b = new StringBuilder(s);
        char[] c = new char[6];
        b.getChars(1, 4, c, 2);
        o.p("builder", (int) c[2] + " " + (int) c[4] + " " + b.codePointAt(1) + " " + b.codePointBefore(3) + " " + b.codePointCount(0, 5) + " " + b.offsetByCodePoints(0, 2) + " " + b.chars().sum() + " " + b.codePoints().count() + " " + b.compareTo(new StringBuilder("b")));
    }
}
