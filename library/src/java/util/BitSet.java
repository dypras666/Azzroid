package java.util;

import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import java.util.stream.IntStream;

/** As many bits as are needed. */
public class BitSet implements Cloneable, java.io.Serializable {
    private long[] words;

    public BitSet() { this(64); }
    public BitSet(int bits) { if (bits < 0) throw new NegativeArraySizeException("nbits < 0: " + bits); words = new long[(bits + 63) / 64]; }
    public static BitSet valueOf(long[] v) { BitSet s = new BitSet(0); s.words = v.clone(); return s; }
    public static BitSet valueOf(LongBuffer b) { long[] v = new long[b.remaining()]; b.slice().get(v); return valueOf(v); }
    public static BitSet valueOf(byte[] b) { BitSet s = new BitSet(b.length * 8); for (int i = 0; i < b.length; i++) s.words[i / 8] |= (b[i] & 255L) << i % 8 * 8; return s; }
    public static BitSet valueOf(ByteBuffer b) { byte[] v = new byte[b.remaining()]; b.slice().get(v); return valueOf(v); }

    private static void check(int i, String what) { if (i < 0) throw new IndexOutOfBoundsException(what + " < 0: " + i); }
    private static void check(int from, int to) { check(from, "fromIndex"); check(to, "toIndex"); if (from > to) throw new IndexOutOfBoundsException("fromIndex: " + from + " > toIndex: " + to); }
    private void room(int word) { if (word >= words.length) words = Arrays.copyOf(words, Math.max(words.length * 2, word + 1)); }
    /** The number of words up to the last one that is not zero. */
    private int used() { int n = words.length; while (n > 0 && words[n - 1] == 0) n--; return n; }
    /** The bits of word `w` that lie between the two. */
    private static long mask(int w, int from, int to) {
        long m = -1;
        if (from > w * 64) m &= -1L << from;
        if (to < w * 64 + 64) m &= (1L << to) - 1;
        return m;
    }

    public boolean get(int i) { check(i, "bitIndex"); int w = i >> 6; return w < words.length && (words[w] >> i & 1) != 0; }
    public void set(int i) { check(i, "bitIndex"); room(i >> 6); words[i >> 6] |= 1L << i; }
    public void set(int i, boolean on) { if (on) set(i); else clear(i); }
    public void clear(int i) { check(i, "bitIndex"); if (i >> 6 < words.length) words[i >> 6] &= ~(1L << i); }
    public void clear() { Arrays.fill(words, 0); }
    public void flip(int i) { check(i, "bitIndex"); room(i >> 6); words[i >> 6] ^= 1L << i; }
    public void set(int from, int to) { check(from, to); if (from == to) return; room(to - 1 >> 6); for (int w = from >> 6; w <= to - 1 >> 6; w++) words[w] |= mask(w, from, to); }
    public void set(int from, int to, boolean on) { if (on) set(from, to); else clear(from, to); }
    public void clear(int from, int to) { check(from, to); if (from == to) return; for (int w = from >> 6; w <= to - 1 >> 6 && w < words.length; w++) words[w] &= ~mask(w, from, to); }
    public void flip(int from, int to) { check(from, to); if (from == to) return; room(to - 1 >> 6); for (int w = from >> 6; w <= to - 1 >> 6; w++) words[w] ^= mask(w, from, to); }
    public BitSet get(int from, int to) { check(from, to); BitSet s = new BitSet(0); for (int i = nextSetBit(from); i >= 0 && i < to; i = nextSetBit(i + 1)) { s.set(i - from); if (i == Integer.MAX_VALUE) break; } return s; }

    public int nextSetBit(int i) {
        check(i, "fromIndex");
        int w = i >> 6;
        if (w >= words.length) return -1;
        for (long v = words[w] & -1L << i; ; v = words[w]) { if (v != 0) return w * 64 + Long.numberOfTrailingZeros(v); if (++w == words.length) return -1; }
    }
    public int nextClearBit(int i) {
        check(i, "fromIndex");
        int w = i >> 6;
        if (w >= words.length) return i;
        for (long v = ~words[w] & -1L << i; ; v = ~words[w]) { if (v != 0) return w * 64 + Long.numberOfTrailingZeros(v); if (++w == words.length) return w * 64; }
    }
    public int previousSetBit(int i) {
        if (i < 0) { if (i == -1) return -1; throw new IndexOutOfBoundsException("fromIndex < -1: " + i); }
        int w = i >> 6;
        if (w >= words.length) return length() - 1;
        for (long v = words[w] & -1L >>> -(i + 1); ; v = words[w]) { if (v != 0) return w * 64 + 63 - Long.numberOfLeadingZeros(v); if (w-- == 0) return -1; }
    }
    public int previousClearBit(int i) {
        if (i < 0) { if (i == -1) return -1; throw new IndexOutOfBoundsException("fromIndex < -1: " + i); }
        int w = i >> 6;
        if (w >= words.length) return i;
        for (long v = ~words[w] & -1L >>> -(i + 1); ; v = ~words[w]) { if (v != 0) return w * 64 + 63 - Long.numberOfLeadingZeros(v); if (w-- == 0) return -1; }
    }

    public int length() { int n = used(); return n == 0 ? 0 : n * 64 - Long.numberOfLeadingZeros(words[n - 1]); }
    public int size() { return words.length * 64; }
    public boolean isEmpty() { return used() == 0; }
    public int cardinality() { int n = 0; for (long w : words) n += Long.bitCount(w); return n; }
    public boolean intersects(BitSet o) { for (int i = Math.min(words.length, o.words.length) - 1; i >= 0; i--) if ((words[i] & o.words[i]) != 0) return true; return false; }
    public void and(BitSet o) { for (int i = 0; i < words.length; i++) words[i] &= i < o.words.length ? o.words[i] : 0; }
    public void or(BitSet o) { int n = o.used(); if (n > 0) room(n - 1); for (int i = 0; i < n; i++) words[i] |= o.words[i]; }
    public void xor(BitSet o) { int n = o.used(); if (n > 0) room(n - 1); for (int i = 0; i < n; i++) words[i] ^= o.words[i]; }
    public void andNot(BitSet o) { for (int i = Math.min(words.length, o.words.length) - 1; i >= 0; i--) words[i] &= ~o.words[i]; }
    public long[] toLongArray() { return Arrays.copyOf(words, used()); }
    public byte[] toByteArray() { byte[] b = new byte[(length() + 7) / 8]; for (int i = 0; i < b.length; i++) b[i] = (byte) (words[i / 8] >> i % 8 * 8); return b; }
    public IntStream stream() { int[] v = new int[cardinality()]; for (int i = nextSetBit(0), k = 0; i >= 0; i = nextSetBit(i + 1)) { v[k++] = i; if (i == Integer.MAX_VALUE) break; } return Arrays.stream(v); }

    @Override public int hashCode() { long h = 1234; for (int i = used(); --i >= 0; ) h ^= words[i] * (i + 1); return (int) (h >> 32 ^ h); }
    @Override public boolean equals(Object o) {
        if (!(o instanceof BitSet)) return false;
        BitSet s = (BitSet) o;
        int n = used();
        if (n != s.used()) return false;
        for (int i = 0; i < n; i++) if (words[i] != s.words[i]) return false;
        return true;
    }
    @Override public Object clone() { try { BitSet s = (BitSet) super.clone(); s.words = words.clone(); return s; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
    @Override public String toString() { StringBuilder b = new StringBuilder("{"); for (int i = nextSetBit(0); i >= 0; i = nextSetBit(i + 1)) { if (b.length() > 1) b.append(", "); b.append(i); if (i == Integer.MAX_VALUE) break; } return b.append('}').toString(); }
}
