package java.nio;

import azz.Memory;

/** Numbers in an array of their own, or in the bytes of a ByteBuffer. */
public class LongBuffer extends Buffer implements Comparable<LongBuffer> {
    private final long[] longs;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private LongBuffer(long[] a, int from, int n) { super(0, from, from + n, a.length, false, false); longs = a; bytes = null; base = 0; little = true; }
    LongBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 8, b.remaining() / 8, b.fixed, b.direct); longs = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private LongBuffer(LongBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); longs = b.longs; bytes = b.bytes; base = b.base; little = b.little; }

    public static LongBuffer allocate(int n) { return new LongBuffer(new long[size(n)], 0, n); }
    public static LongBuffer wrap(long[] a) { return new LongBuffer(a, 0, a.length); }
    public static LongBuffer wrap(long[] a, int from, int n) { check(from, n, a.length); return new LongBuffer(a, from, n); }
    @Override public LongBuffer slice() { return new LongBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public LongBuffer slice(int from, int n) { check(from, n, limit); return new LongBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public LongBuffer duplicate() { LongBuffer b = new LongBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public LongBuffer asReadOnlyBuffer() { LongBuffer b = new LongBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return longs != null && !fixed; }
    @Override public final long[] array() { if (longs == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return longs; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public LongBuffer position(int p) { super.position(p); return this; }
    @Override public LongBuffer limit(int l) { super.limit(l); return this; }
    @Override public LongBuffer mark() { super.mark(); return this; }
    @Override public LongBuffer reset() { super.reset(); return this; }
    @Override public LongBuffer clear() { super.clear(); return this; }
    @Override public LongBuffer flip() { super.flip(); return this; }
    @Override public LongBuffer rewind() { super.rewind(); return this; }
    public LongBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (longs != null) System.arraycopy(longs, offset + position, longs, offset, n);
        else System.arraycopy(bytes, base + 8 * (offset + position), bytes, base + 8 * offset, 8 * n);
        moved(n);
        return this;
    }

    private long load(int i) { return longs != null ? longs[i] : Memory.get(bytes, base + 8 * i, 8, little); }
    private void store(int i, long v) { if (longs != null) longs[i] = v; else Memory.put(bytes, base + 8 * i, 8, little, v); }
    private void load(int i, long[] to, int from, int n) { if (longs != null) System.arraycopy(longs, i, to, from, n); else Memory.copy(bytes, base + 8 * i, to, 8 * from, 8 * n, little ? 0 : 8); }
    private void store(int i, long[] a, int from, int n) { if (longs != null) System.arraycopy(a, from, longs, i, n); else Memory.copy(a, 8 * from, bytes, base + 8 * i, 8 * n, little ? 0 : 8); }

    public long get() { return load(take(1)); }
    public long get(int i) { return load(at(i, 1)); }
    public LongBuffer put(long v) { store(give(1), v); return this; }
    public LongBuffer put(int i, long v) { store(change(i, 1), v); return this; }
    public LongBuffer get(long[] to) { return get(to, 0, to.length); }
    public LongBuffer get(long[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public LongBuffer get(int i, long[] to) { return get(i, to, 0, to.length); }
    public LongBuffer get(int i, long[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final LongBuffer put(long[] a) { return put(a, 0, a.length); }
    public LongBuffer put(long[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public LongBuffer put(int i, long[] a) { return put(i, a, 0, a.length); }
    public LongBuffer put(int i, long[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public LongBuffer put(LongBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        long[] a = new long[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public LongBuffer put(int i, LongBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        long[] a = new long[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(LongBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (Long.compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + (int) get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof LongBuffer && remaining() == ((LongBuffer) o).remaining() && mismatch((LongBuffer) o) < 0; }
    @Override public int compareTo(LongBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? Long.compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
