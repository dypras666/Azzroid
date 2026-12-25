package java.nio;

import azz.Memory;

/** Numbers in an array of their own, or in the bytes of a ByteBuffer. */
public class ShortBuffer extends Buffer implements Comparable<ShortBuffer> {
    private final short[] shorts;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private ShortBuffer(short[] a, int from, int n) { super(0, from, from + n, a.length, false, false); shorts = a; bytes = null; base = 0; little = true; }
    ShortBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 2, b.remaining() / 2, b.fixed, b.direct); shorts = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private ShortBuffer(ShortBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); shorts = b.shorts; bytes = b.bytes; base = b.base; little = b.little; }

    public static ShortBuffer allocate(int n) { return new ShortBuffer(new short[size(n)], 0, n); }
    public static ShortBuffer wrap(short[] a) { return new ShortBuffer(a, 0, a.length); }
    public static ShortBuffer wrap(short[] a, int from, int n) { check(from, n, a.length); return new ShortBuffer(a, from, n); }
    @Override public ShortBuffer slice() { return new ShortBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public ShortBuffer slice(int from, int n) { check(from, n, limit); return new ShortBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public ShortBuffer duplicate() { ShortBuffer b = new ShortBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public ShortBuffer asReadOnlyBuffer() { ShortBuffer b = new ShortBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return shorts != null && !fixed; }
    @Override public final short[] array() { if (shorts == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return shorts; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public ShortBuffer position(int p) { super.position(p); return this; }
    @Override public ShortBuffer limit(int l) { super.limit(l); return this; }
    @Override public ShortBuffer mark() { super.mark(); return this; }
    @Override public ShortBuffer reset() { super.reset(); return this; }
    @Override public ShortBuffer clear() { super.clear(); return this; }
    @Override public ShortBuffer flip() { super.flip(); return this; }
    @Override public ShortBuffer rewind() { super.rewind(); return this; }
    public ShortBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (shorts != null) System.arraycopy(shorts, offset + position, shorts, offset, n);
        else System.arraycopy(bytes, base + 2 * (offset + position), bytes, base + 2 * offset, 2 * n);
        moved(n);
        return this;
    }

    private short load(int i) { return shorts != null ? shorts[i] : (short) Memory.get(bytes, base + 2 * i, 2, little); }
    private void store(int i, short v) { if (shorts != null) shorts[i] = v; else Memory.put(bytes, base + 2 * i, 2, little, v); }
    private void load(int i, short[] to, int from, int n) { if (shorts != null) System.arraycopy(shorts, i, to, from, n); else Memory.copy(bytes, base + 2 * i, to, 2 * from, 2 * n, little ? 0 : 2); }
    private void store(int i, short[] a, int from, int n) { if (shorts != null) System.arraycopy(a, from, shorts, i, n); else Memory.copy(a, 2 * from, bytes, base + 2 * i, 2 * n, little ? 0 : 2); }

    public short get() { return load(take(1)); }
    public short get(int i) { return load(at(i, 1)); }
    public ShortBuffer put(short v) { store(give(1), v); return this; }
    public ShortBuffer put(int i, short v) { store(change(i, 1), v); return this; }
    public ShortBuffer get(short[] to) { return get(to, 0, to.length); }
    public ShortBuffer get(short[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public ShortBuffer get(int i, short[] to) { return get(i, to, 0, to.length); }
    public ShortBuffer get(int i, short[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final ShortBuffer put(short[] a) { return put(a, 0, a.length); }
    public ShortBuffer put(short[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public ShortBuffer put(int i, short[] a) { return put(i, a, 0, a.length); }
    public ShortBuffer put(int i, short[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public ShortBuffer put(ShortBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        short[] a = new short[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public ShortBuffer put(int i, ShortBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        short[] a = new short[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(ShortBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (Short.compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + (int) get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof ShortBuffer && remaining() == ((ShortBuffer) o).remaining() && mismatch((ShortBuffer) o) < 0; }
    @Override public int compareTo(ShortBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? Short.compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
