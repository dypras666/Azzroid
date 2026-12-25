package same;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Random;

/** java.math.BigInteger, with sizes that keys have. */
class BigInts {
    static BigInteger n(String s) { return new BigInteger(s); }

    static void run(Out o) throws Exception {
        String[] v = {"0", "1", "-1", "2", "7", "-8", "127", "128", "-128", "-129", "255", "256", "2147483647", "2147483648", "-2147483648", "-2147483649", "4294967295", "4294967296", "9223372036854775807", "9223372036854775808", "-9223372036854775808", "-9223372036854775809", "18446744073709551616", "340282366920938463463374607431768211456",
            "-1234567890123456789012345678901234567890", "115792089237316195423570985008687907853269984665640564039457584007908834671663", "99999999999999999999999999999999999999999999999999999999999999999999999999999999999999999999"};
        for (String s : v) {
            BigInteger x = n(s);
            o.p(s, x + " " + x.toString(16) + " " + x.toString(2).length() + " " + x.toString(36) + " " + x.toString(99) + " " + x.signum() + " " + x.bitLength() + " " + x.bitCount() + " " + x.getLowestSetBit() + " " + x.hashCode() + " " + x.intValue() + " " + x.longValue() + " " + x.doubleValue() + " " + x.floatValue() + " " + x.shortValue() + " " + x.byteValue());
            o.p(s + " bytes", Arrays.toString(x.toByteArray()) + " " + new BigInteger(x.toByteArray()).equals(x) + " " + new BigInteger(1, x.toByteArray()));
            o.p(s + " alone", x.negate() + " " + x.abs() + " " + x.not() + " " + x.pow(3) + " " + x.shiftLeft(37) + " " + x.shiftRight(37) + " " + x.shiftLeft(-3) + " " + x.shiftRight(-64) + " " + x.setBit(70) + " " + x.clearBit(0) + " " + x.flipBit(31) + " " + x.testBit(0) + x.testBit(31) + x.testBit(200));
            o.p(s + " prime", x.isProbablePrime(40));
            o.t(s + " long", () -> x.longValueExact());
            o.t(s + " int", () -> x.intValueExact());
            o.t(s + " short", () -> x.shortValueExact());
            o.t(s + " byte", () -> x.byteValueExact());
            for (String t : v) {
                BigInteger y = n(t);
                StringBuilder b = new StringBuilder();
                b.append(x.add(y)).append(' ').append(x.subtract(y)).append(' ').append(x.multiply(y)).append(' ').append(x.and(y)).append(' ').append(x.or(y)).append(' ').append(x.xor(y)).append(' ').append(x.andNot(y)).append(' ').append(x.gcd(y)).append(' ').append(x.compareTo(y)).append(' ').append(x.max(y)).append(' ').append(x.min(y)).append(' ').append(x.equals(y));
                if (y.signum() != 0) b.append(' ').append(x.divide(y)).append(' ').append(x.remainder(y)).append(' ').append(Arrays.toString(x.divideAndRemainder(y)));
                o.p(s + " " + t, b);
                o.t("mod", () -> x.mod(y));
                o.t("inverse", () -> x.modInverse(y));
                o.t("power", () -> x.modPow(n("65537"), y));
                o.t("power of minus one", () -> x.modPow(n("-1"), y));
            }
        }
        // As RSA uses them.
        BigInteger p = n("170141183460469231731687303715884105727"), q = BigInteger.ONE.shiftLeft(521).subtract(BigInteger.ONE), m = p.multiply(q), e = BigInteger.valueOf(65537), phi = p.subtract(BigInteger.ONE).multiply(q.subtract(BigInteger.ONE)), d = e.modInverse(phi);
        BigInteger c = n("123456789123456789123456789").modPow(e, m);
        o.p("rsa", c + " " + c.modPow(d, m) + " " + q.isProbablePrime(20) + " " + m.isProbablePrime(20));
        o.p("even modulus", n("123456789123456789").modPow(n("987654321987654321"), BigInteger.ONE.shiftLeft(100)) + " " + n("3").modPow(n("1000"), n("1000000000000000000000000000000")));
        o.p("roots", n("152415787532388367501905199875019052100").sqrt() + " " + n("99").sqrt() + " " + n("0").sqrt() + " " + n("1").sqrt() + " " + n("4").sqrt() + " " + q.sqrt());
        Random r = new Random(5);
        for (int i = 0; i < 60; i++) {
            BigInteger x = new BigInteger(r.nextInt(700), r), y = new BigInteger(r.nextInt(500) + 1, r).add(BigInteger.ONE), z = new BigInteger(r.nextInt(300), r);
            o.p("random " + i, x.toString(16) + " " + x.divide(y) + " " + x.mod(y) + " " + x.multiply(y).subtract(z).toString(36) + " " + x.modPow(z, y) + " " + new BigInteger(x.toString(7), 7).equals(x));
        }
        for (String s : new String[] {"", "-", "+", "+5", "--5", "5-", "-5+", "abc", "12x4", "1234567890123x", "123456789x12345678", " 5", "0000000000000000000000000000", "-0", "1.5"}) o.t("parse " + s, () -> new BigInteger(s));
        o.t("parse hex", () -> new BigInteger("DeadBeef", 16) + " " + new BigInteger("-zz", 36));
        o.t("parse bad hex", () -> new BigInteger("12g4", 16));
        o.t("radix", () -> new BigInteger("1", 37));
        o.t("no bytes", () -> new BigInteger(new byte[0]));
        o.t("no size", () -> new BigInteger(1, new byte[0]));
        o.t("sign", () -> new BigInteger(2, new byte[1]));
        o.t("sign of zero", () -> new BigInteger(0, new byte[] {1}));
        o.t("part", () -> new BigInteger(new byte[] {9, 1, 2, 9}, 1, 2) + " " + new BigInteger(-1, new byte[] {9, 1, 2, 9}, 1, 2));
        o.t("by zero", () -> BigInteger.ONE.divide(BigInteger.ZERO));
        o.t("rest by zero", () -> BigInteger.ONE.remainder(BigInteger.ZERO));
        o.t("negative power", () -> BigInteger.ONE.pow(-1));
        o.t("negative bit", () -> BigInteger.ONE.testBit(-1));
        o.t("negative root", () -> n("-4").sqrt());
        o.t("bits", () -> new BigInteger(-1, new Random()));
        o.t("prime", () -> { BigInteger x = BigInteger.probablePrime(200, new Random(1)); return x.bitLength() + " " + x.isProbablePrime(50); });
        o.t("small prime", () -> BigInteger.probablePrime(1, new Random(1)));
        o.p("next prime", n("0").nextProbablePrime() + " " + n("1").nextProbablePrime() + " " + n("2").nextProbablePrime() + " " + n("7").nextProbablePrime() + " " + n("100000000000000000000").nextProbablePrime());
        o.p("format", String.format("%d %x %X %o %#x %,d %030d %(d %x", n("-12345678901234567890"), n("12345678901234567890"), n("255"), n("8"), n("255"), n("12345678901234567890"), n("-42"), n("-42"), n("-255")));
        o.p("with decimals", new BigDecimal(n("12345678901234567890")) + " " + new BigDecimal(n("12345"), 2) + " " + new BigDecimal("12.75").toBigInteger() + " " + new BigDecimal("12.75").unscaledValue());
        o.p("same", BigInteger.valueOf(5).equals(n("5")) + " " + BigInteger.TEN + BigInteger.TWO + BigInteger.ONE + BigInteger.ZERO + " " + BigInteger.valueOf(5).equals(5) + " " + new Num("77").add(BigInteger.ONE));
    }
    static class Num extends BigInteger { Num(String s) { super(s); } }
}
