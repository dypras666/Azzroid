package java.nio;

import azz.Memory;

/** Numbers in an array of their own, or in the bytes of a ByteBuffer. */
public class IntBuffer extends Buffer implements Comparable<IntBuffer> {
    private final int[] ints;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private IntBuffer(int[] a, int from, int n) { super(0, from, from + n, a.length, false, false); ints = a; bytes = null; base = 0; little = true; }
    IntBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 4, b.remaining() / 4, b.fixed, b.direct); ints = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private IntBuffer(IntBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); ints = b.ints; bytes = b.bytes; base = b.base; little = b.little; }

    public static IntBuffer allocate(int n) { return new IntBuffer(new int[size(n)], 0, n); }
    public static IntBuffer wrap(int[] a) { return new IntBuffer(a, 0, a.length); }
    public static IntBuffer wrap(int[] a, int from, int n) { check(from, n, a.length); return new IntBuffer(a, from, n); }
    @Override public IntBuffer slice() { return new IntBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public IntBuffer slice(int from, int n) { check(from, n, limit); return new IntBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public IntBuffer duplicate() { IntBuffer b = new IntBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public IntBuffer asReadOnlyBuffer() { IntBuffer b = new IntBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return ints != null && !fixed; }
    @Override public final int[] array() { if (ints == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return ints; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public IntBuffer position(int p) { super.position(p); return this; }
    @Override public IntBuffer limit(int l) { super.limit(l); return this; }
    @Override public IntBuffer mark() { super.mark(); return this; }
    @Override public IntBuffer reset() { super.reset(); return this; }
    @Override public IntBuffer clear() { super.clear(); return this; }
    @Override public IntBuffer flip() { super.flip(); return this; }
    @Override public IntBuffer rewind() { super.rewind(); return this; }
    public IntBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (ints != null) System.arraycopy(ints, offset + position, ints, offset, n);
        else System.arraycopy(bytes, base + 4 * (offset + position), bytes, base + 4 * offset, 4 * n);
        moved(n);
        return this;
    }

    private int load(int i) { return ints != null ? ints[i] : (int) Memory.get(bytes, base + 4 * i, 4, little); }
    private void store(int i, int v) { if (ints != null) ints[i] = v; else Memory.put(bytes, base + 4 * i, 4, little, v); }
    private void load(int i, int[] to, int from, int n) { if (ints != null) System.arraycopy(ints, i, to, from, n); else Memory.copy(bytes, base + 4 * i, to, 4 * from, 4 * n, little ? 0 : 4); }
    private void store(int i, int[] a, int from, int n) { if (ints != null) System.arraycopy(a, from, ints, i, n); else Memory.copy(a, 4 * from, bytes, base + 4 * i, 4 * n, little ? 0 : 4); }

    public int get() { return load(take(1)); }
    public int get(int i) { return load(at(i, 1)); }
    public IntBuffer put(int v) { store(give(1), v); return this; }
    public IntBuffer put(int i, int v) { store(change(i, 1), v); return this; }
    public IntBuffer get(int[] to) { return get(to, 0, to.length); }
    public IntBuffer get(int[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public IntBuffer get(int i, int[] to) { return get(i, to, 0, to.length); }
    public IntBuffer get(int i, int[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final IntBuffer put(int[] a) { return put(a, 0, a.length); }
    public IntBuffer put(int[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public IntBuffer put(int i, int[] a) { return put(i, a, 0, a.length); }
    public IntBuffer put(int i, int[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public IntBuffer put(IntBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        int[] a = new int[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public IntBuffer put(int i, IntBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        int[] a = new int[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(IntBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (Integer.compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof IntBuffer && remaining() == ((IntBuffer) o).remaining() && mismatch((IntBuffer) o) < 0; }
    @Override public int compareTo(IntBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? Integer.compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
