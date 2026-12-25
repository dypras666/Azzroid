package java.security.spec;

import java.math.BigInteger;

public class EllipticCurve {
    private final ECField field;
    private final BigInteger a, b;
    private final byte[] seed;
    public EllipticCurve(ECField field, BigInteger a, BigInteger b) { this(field, a, b, null); }
    public EllipticCurve(ECField field, BigInteger a, BigInteger b, byte[] seed) {
        if (field == null) throw new NullPointerException("field is null");
        if (a == null) throw new NullPointerException("first coefficient is null");
        if (b == null) throw new NullPointerException("second coefficient is null");
        check(field, a, "first coefficient");
        check(field, b, "second coefficient");
        this.field = field;
        this.a = a;
        this.b = b;
        this.seed = seed == null ? null : seed.clone();
    }
    private static void check(ECField field, BigInteger v, String what) {
        if (field instanceof ECFieldFp && ((ECFieldFp) field).getP().compareTo(v) != 1) throw new IllegalArgumentException(what + " is too large");
        if (field instanceof ECFieldFp && v.signum() < 0) throw new IllegalArgumentException(what + " is negative");
    }
    public ECField getField() { return field; }
    public BigInteger getA() { return a; }
    public BigInteger getB() { return b; }
    public byte[] getSeed() { return seed == null ? null : seed.clone(); }
    @Override public boolean equals(Object obj) { return this == obj || obj instanceof EllipticCurve && field.equals(((EllipticCurve) obj).field) && a.equals(((EllipticCurve) obj).a) && b.equals(((EllipticCurve) obj).b); }
    @Override public int hashCode() { return field.hashCode() << 6 + (a.hashCode() << 4) + (b.hashCode() << 2); }
}
