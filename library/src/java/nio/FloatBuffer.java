package java.nio;

import azz.Memory;

/** Numbers in an array of their own, or in the bytes of a ByteBuffer. */
public class FloatBuffer extends Buffer implements Comparable<FloatBuffer> {
    private final float[] floats;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private FloatBuffer(float[] a, int from, int n) { super(0, from, from + n, a.length, false, false); floats = a; bytes = null; base = 0; little = true; }
    FloatBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 4, b.remaining() / 4, b.fixed, b.direct); floats = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private FloatBuffer(FloatBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); floats = b.floats; bytes = b.bytes; base = b.base; little = b.little; }

    public static FloatBuffer allocate(int n) { return new FloatBuffer(new float[size(n)], 0, n); }
    public static FloatBuffer wrap(float[] a) { return new FloatBuffer(a, 0, a.length); }
    public static FloatBuffer wrap(float[] a, int from, int n) { check(from, n, a.length); return new FloatBuffer(a, from, n); }
    @Override public FloatBuffer slice() { return new FloatBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public FloatBuffer slice(int from, int n) { check(from, n, limit); return new FloatBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public FloatBuffer duplicate() { FloatBuffer b = new FloatBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public FloatBuffer asReadOnlyBuffer() { FloatBuffer b = new FloatBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return floats != null && !fixed; }
    @Override public final float[] array() { if (floats == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return floats; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public FloatBuffer position(int p) { super.position(p); return this; }
    @Override public FloatBuffer limit(int l) { super.limit(l); return this; }
    @Override public FloatBuffer mark() { super.mark(); return this; }
    @Override public FloatBuffer reset() { super.reset(); return this; }
    @Override public FloatBuffer clear() { super.clear(); return this; }
    @Override public FloatBuffer flip() { super.flip(); return this; }
    @Override public FloatBuffer rewind() { super.rewind(); return this; }
    public FloatBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (floats != null) System.arraycopy(floats, offset + position, floats, offset, n);
        else System.arraycopy(bytes, base + 4 * (offset + position), bytes, base + 4 * offset, 4 * n);
        moved(n);
        return this;
    }

    private float load(int i) { return floats != null ? floats[i] : Float.intBitsToFloat((int) Memory.get(bytes, base + 4 * i, 4, little)); }
    private void store(int i, float v) { if (floats != null) floats[i] = v; else Memory.put(bytes, base + 4 * i, 4, little, Float.floatToRawIntBits(v)); }
    private void load(int i, float[] to, int from, int n) { if (floats != null) System.arraycopy(floats, i, to, from, n); else Memory.copy(bytes, base + 4 * i, to, 4 * from, 4 * n, little ? 0 : 4); }
    private void store(int i, float[] a, int from, int n) { if (floats != null) System.arraycopy(a, from, floats, i, n); else Memory.copy(a, 4 * from, bytes, base + 4 * i, 4 * n, little ? 0 : 4); }

    public float get() { return load(take(1)); }
    public float get(int i) { return load(at(i, 1)); }
    public FloatBuffer put(float v) { store(give(1), v); return this; }
    public FloatBuffer put(int i, float v) { store(change(i, 1), v); return this; }
    public FloatBuffer get(float[] to) { return get(to, 0, to.length); }
    public FloatBuffer get(float[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public FloatBuffer get(int i, float[] to) { return get(i, to, 0, to.length); }
    public FloatBuffer get(int i, float[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final FloatBuffer put(float[] a) { return put(a, 0, a.length); }
    public FloatBuffer put(float[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public FloatBuffer put(int i, float[] a) { return put(i, a, 0, a.length); }
    public FloatBuffer put(int i, float[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public FloatBuffer put(FloatBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        float[] a = new float[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public FloatBuffer put(int i, FloatBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        float[] a = new float[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    /** Zero is the same with either sign, and what is not a number is the same as that. */
    private static int compare(float a, float b) { return a < b ? -1 : a > b ? 1 : a == b ? 0 : Float.isNaN(a) ? Float.isNaN(b) ? 0 : 1 : -1; }
    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(FloatBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + (int) get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof FloatBuffer && remaining() == ((FloatBuffer) o).remaining() && mismatch((FloatBuffer) o) < 0; }
    @Override public int compareTo(FloatBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
