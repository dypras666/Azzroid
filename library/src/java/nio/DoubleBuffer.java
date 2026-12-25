package java.nio;

import azz.Memory;

/** Numbers in an array of their own, or in the bytes of a ByteBuffer. */
public class DoubleBuffer extends Buffer implements Comparable<DoubleBuffer> {
    private final double[] doubles;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private DoubleBuffer(double[] a, int from, int n) { super(0, from, from + n, a.length, false, false); doubles = a; bytes = null; base = 0; little = true; }
    DoubleBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 8, b.remaining() / 8, b.fixed, b.direct); doubles = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private DoubleBuffer(DoubleBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); doubles = b.doubles; bytes = b.bytes; base = b.base; little = b.little; }

    public static DoubleBuffer allocate(int n) { return new DoubleBuffer(new double[size(n)], 0, n); }
    public static DoubleBuffer wrap(double[] a) { return new DoubleBuffer(a, 0, a.length); }
    public static DoubleBuffer wrap(double[] a, int from, int n) { check(from, n, a.length); return new DoubleBuffer(a, from, n); }
    @Override public DoubleBuffer slice() { return new DoubleBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public DoubleBuffer slice(int from, int n) { check(from, n, limit); return new DoubleBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public DoubleBuffer duplicate() { DoubleBuffer b = new DoubleBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public DoubleBuffer asReadOnlyBuffer() { DoubleBuffer b = new DoubleBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return doubles != null && !fixed; }
    @Override public final double[] array() { if (doubles == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return doubles; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public DoubleBuffer position(int p) { super.position(p); return this; }
    @Override public DoubleBuffer limit(int l) { super.limit(l); return this; }
    @Override public DoubleBuffer mark() { super.mark(); return this; }
    @Override public DoubleBuffer reset() { super.reset(); return this; }
    @Override public DoubleBuffer clear() { super.clear(); return this; }
    @Override public DoubleBuffer flip() { super.flip(); return this; }
    @Override public DoubleBuffer rewind() { super.rewind(); return this; }
    public DoubleBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (doubles != null) System.arraycopy(doubles, offset + position, doubles, offset, n);
        else System.arraycopy(bytes, base + 8 * (offset + position), bytes, base + 8 * offset, 8 * n);
        moved(n);
        return this;
    }

    private double load(int i) { return doubles != null ? doubles[i] : Double.longBitsToDouble(Memory.get(bytes, base + 8 * i, 8, little)); }
    private void store(int i, double v) { if (doubles != null) doubles[i] = v; else Memory.put(bytes, base + 8 * i, 8, little, Double.doubleToRawLongBits(v)); }
    private void load(int i, double[] to, int from, int n) { if (doubles != null) System.arraycopy(doubles, i, to, from, n); else Memory.copy(bytes, base + 8 * i, to, 8 * from, 8 * n, little ? 0 : 8); }
    private void store(int i, double[] a, int from, int n) { if (doubles != null) System.arraycopy(a, from, doubles, i, n); else Memory.copy(a, 8 * from, bytes, base + 8 * i, 8 * n, little ? 0 : 8); }

    public double get() { return load(take(1)); }
    public double get(int i) { return load(at(i, 1)); }
    public DoubleBuffer put(double v) { store(give(1), v); return this; }
    public DoubleBuffer put(int i, double v) { store(change(i, 1), v); return this; }
    public DoubleBuffer get(double[] to) { return get(to, 0, to.length); }
    public DoubleBuffer get(double[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public DoubleBuffer get(int i, double[] to) { return get(i, to, 0, to.length); }
    public DoubleBuffer get(int i, double[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final DoubleBuffer put(double[] a) { return put(a, 0, a.length); }
    public DoubleBuffer put(double[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public DoubleBuffer put(int i, double[] a) { return put(i, a, 0, a.length); }
    public DoubleBuffer put(int i, double[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public DoubleBuffer put(DoubleBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        double[] a = new double[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public DoubleBuffer put(int i, DoubleBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        double[] a = new double[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    /** Zero is the same with either sign, and what is not a number is the same as that. */
    private static int compare(double a, double b) { return a < b ? -1 : a > b ? 1 : a == b ? 0 : Double.isNaN(a) ? Double.isNaN(b) ? 0 : 1 : -1; }
    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(DoubleBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + (int) get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof DoubleBuffer && remaining() == ((DoubleBuffer) o).remaining() && mismatch((DoubleBuffer) o) < 0; }
    @Override public int compareTo(DoubleBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
