package java.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/** 128 bits that nobody else has. */
public final class UUID implements java.io.Serializable, Comparable<UUID> {
    private static SecureRandom random;
    private final long high, low;

    public UUID(long high, long low) { this.high = high; this.low = low; }
    private static UUID of(byte[] b, int version) {
        b[6] = (byte) (b[6] & 15 | version << 4);
        b[8] = (byte) (b[8] & 63 | 128);
        long h = 0, l = 0;
        for (int i = 0; i < 8; i++) { h = h << 8 | b[i] & 255; l = l << 8 | b[i + 8] & 255; }
        return new UUID(h, l);
    }
    public static UUID randomUUID() {
        if (random == null) random = new SecureRandom();
        byte[] b = new byte[16];
        random.nextBytes(b);
        return of(b, 4);
    }
    public static UUID nameUUIDFromBytes(byte[] name) {
        try { return of(MessageDigest.getInstance("MD5").digest(name), 3); } catch (NoSuchAlgorithmException e) { throw new InternalError(e); }
    }
    public static UUID fromString(String s) {
        long[] v = new long[5];
        int at = 0;
        for (int i = 0; i < 5; i++) {
            int end = i == 4 ? s.length() : s.indexOf('-', at);
            if (end <= at || i == 4 && s.indexOf('-', at) >= 0) throw new IllegalArgumentException("Invalid UUID string: " + s);
            v[i] = Long.parseLong(s.substring(at, end), 16);
            at = end + 1;
        }
        return new UUID((v[0] & 0xffffffffL) << 32 | (v[1] & 0xffff) << 16 | v[2] & 0xffff, (v[3] & 0xffff) << 48 | v[4] & 0xffffffffffffL);
    }
    public long getMostSignificantBits() { return high; }
    public long getLeastSignificantBits() { return low; }
    public int version() { return (int) (high >> 12) & 15; }
    public int variant() { return (int) (low >>> 64 - (low >>> 62) & low >> 63); }
    private void time() { if (version() != 1) throw new UnsupportedOperationException("Not a time-based UUID"); }
    public long timestamp() { time(); return (high & 0xfff) << 48 | (high >> 16 & 0xffff) << 32 | high >>> 32; }
    public int clockSequence() { time(); return (int) (low >>> 48 & 0x3fff); }
    public long node() { time(); return low & 0xffffffffffffL; }
    private static void hex(StringBuilder b, long v, int digits) { for (int i = digits * 4 - 4; i >= 0; i -= 4) b.append(Character.forDigit((int) (v >> i) & 15, 16)); }
    @Override public String toString() {
        StringBuilder b = new StringBuilder(36);
        hex(b, high >>> 32, 8);
        hex(b.append('-'), high >> 16, 4);
        hex(b.append('-'), high, 4);
        hex(b.append('-'), low >>> 48, 4);
        hex(b.append('-'), low, 12);
        return b.toString();
    }
    @Override public int hashCode() { long x = high ^ low; return (int) (x >> 32) ^ (int) x; }
    @Override public boolean equals(Object o) { return o instanceof UUID && ((UUID) o).high == high && ((UUID) o).low == low; }
    @Override public int compareTo(UUID o) { return high != o.high ? Long.compare(high, o.high) : Long.compare(low, o.low); }
}
