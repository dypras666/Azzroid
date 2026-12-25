package java.nio;

import azz.Memory;

public class ByteBuffer extends Buffer implements Comparable<ByteBuffer> {
    final byte[] bytes;
    boolean little;

    ByteBuffer(byte[] bytes, int offset, int position, int limit, int capacity, boolean fixed, boolean direct) {
        super(offset, position, limit, capacity, fixed, direct);
        this.bytes = bytes;
    }

    public static ByteBuffer allocate(int n) { return new ByteBuffer(new byte[size(n)], 0, 0, n, n, false, false); }
    public static ByteBuffer allocateDirect(int n) { return new ByteBuffer(new byte[size(n)], 0, 0, n, n, false, true); }
    public static ByteBuffer wrap(byte[] b) { return new ByteBuffer(b, 0, 0, b.length, b.length, false, false); }
    public static ByteBuffer wrap(byte[] b, int from, int n) { check(from, n, b.length); return new ByteBuffer(b, 0, from, from + n, b.length, false, false); }

    private ByteBuffer copy(int offset, int position, int limit, int capacity, boolean fixed) { return new ByteBuffer(bytes, offset, position, limit, capacity, fixed, direct); }
    @Override public ByteBuffer slice() { return copy(offset + position, 0, remaining(), remaining(), fixed); }
    @Override public ByteBuffer slice(int from, int n) { check(from, n, limit); return copy(offset + from, 0, n, n, fixed); }
    @Override public ByteBuffer duplicate() { ByteBuffer b = copy(offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public ByteBuffer asReadOnlyBuffer() { ByteBuffer b = copy(offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return !fixed; }
    @Override public final byte[] array() { if (fixed) throw new ReadOnlyBufferException(); return bytes; }
    @Override String kind() { return "ByteBuffer"; }

    public final ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }
    public final ByteBuffer order(ByteOrder o) { little = o != ByteOrder.BIG_ENDIAN; return this; }

    @Override public ByteBuffer position(int p) { super.position(p); return this; }
    @Override public ByteBuffer limit(int l) { super.limit(l); return this; }
    @Override public ByteBuffer mark() { super.mark(); return this; }
    @Override public ByteBuffer reset() { super.reset(); return this; }
    @Override public ByteBuffer clear() { super.clear(); return this; }
    @Override public ByteBuffer flip() { super.flip(); return this; }
    @Override public ByteBuffer rewind() { super.rewind(); return this; }
    public ByteBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        System.arraycopy(bytes, offset + position, bytes, offset, n);
        moved(n);
        return this;
    }

    // These four are what loops are made of, so they call nothing.
    public byte get() {
        int p = position;
        if (p >= limit) throw new BufferUnderflowException();
        position = p + 1;
        return bytes[offset + p];
    }
    public byte get(int i) { return i >= 0 && i < limit ? bytes[offset + i] : bytes[at(i, 1)]; }
    public ByteBuffer put(byte b) {
        int p = position;
        if (fixed || p >= limit) give(1);
        position = p + 1;
        bytes[offset + p] = b;
        return this;
    }
    public ByteBuffer put(int i, byte b) { if (fixed || i < 0 || i >= limit) change(i, 1); bytes[offset + i] = b; return this; }

    public ByteBuffer get(byte[] to) { return get(to, 0, to.length); }
    public ByteBuffer get(byte[] to, int from, int n) { check(from, n, to.length); System.arraycopy(bytes, take(n), to, from, n); return this; }
    public ByteBuffer get(int i, byte[] to) { return get(i, to, 0, to.length); }
    public ByteBuffer get(int i, byte[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); System.arraycopy(bytes, offset + i, to, from, n); return this; }
    public final ByteBuffer put(byte[] b) { return put(b, 0, b.length); }
    public ByteBuffer put(byte[] b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(from, n, b.length);
        System.arraycopy(b, from, bytes, give(n), n);
        return this;
    }
    public ByteBuffer put(int i, byte[] b) { return put(i, b, 0, b.length); }
    public ByteBuffer put(int i, byte[] b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.length);
        System.arraycopy(b, from, bytes, offset + i, n);
        return this;
    }
    public ByteBuffer put(ByteBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        System.arraycopy(b.bytes, b.take(n), bytes, to, n);
        return this;
    }
    public ByteBuffer put(int i, ByteBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        System.arraycopy(b.bytes, b.offset + from, bytes, offset + i, n);
        return this;
    }

    public short getShort() { return (short) Memory.get(bytes, take(2), 2, little); }
    public short getShort(int i) { return (short) Memory.get(bytes, at(i, 2), 2, little); }
    public char getChar() { return (char) Memory.get(bytes, take(2), 2, little); }
    public char getChar(int i) { return (char) Memory.get(bytes, at(i, 2), 2, little); }
    public int getInt() { return (int) Memory.get(bytes, take(4), 4, little); }
    public int getInt(int i) { return (int) Memory.get(bytes, at(i, 4), 4, little); }
    public long getLong() { return Memory.get(bytes, take(8), 8, little); }
    public long getLong(int i) { return Memory.get(bytes, at(i, 8), 8, little); }
    public float getFloat() { return Float.intBitsToFloat((int) Memory.get(bytes, take(4), 4, little)); }
    public float getFloat(int i) { return Float.intBitsToFloat((int) Memory.get(bytes, at(i, 4), 4, little)); }
    public double getDouble() { return Double.longBitsToDouble(Memory.get(bytes, take(8), 8, little)); }
    public double getDouble(int i) { return Double.longBitsToDouble(Memory.get(bytes, at(i, 8), 8, little)); }
    public ByteBuffer putShort(short v) { Memory.put(bytes, give(2), 2, little, v); return this; }
    public ByteBuffer putShort(int i, short v) { Memory.put(bytes, change(i, 2), 2, little, v); return this; }
    public ByteBuffer putChar(char v) { Memory.put(bytes, give(2), 2, little, v); return this; }
    public ByteBuffer putChar(int i, char v) { Memory.put(bytes, change(i, 2), 2, little, v); return this; }
    public ByteBuffer putInt(int v) { Memory.put(bytes, give(4), 4, little, v); return this; }
    public ByteBuffer putInt(int i, int v) { Memory.put(bytes, change(i, 4), 4, little, v); return this; }
    public ByteBuffer putLong(long v) { Memory.put(bytes, give(8), 8, little, v); return this; }
    public ByteBuffer putLong(int i, long v) { Memory.put(bytes, change(i, 8), 8, little, v); return this; }
    public ByteBuffer putFloat(float v) { return putInt(Float.floatToRawIntBits(v)); }
    public ByteBuffer putFloat(int i, float v) { return putInt(i, Float.floatToRawIntBits(v)); }
    public ByteBuffer putDouble(double v) { return putLong(Double.doubleToRawLongBits(v)); }
    public ByteBuffer putDouble(int i, double v) { return putLong(i, Double.doubleToRawLongBits(v)); }

    public CharBuffer asCharBuffer() { return new CharBuffer(this); }
    public ShortBuffer asShortBuffer() { return new ShortBuffer(this); }
    public IntBuffer asIntBuffer() { return new IntBuffer(this); }
    public LongBuffer asLongBuffer() { return new LongBuffer(this); }
    public FloatBuffer asFloatBuffer() { return new FloatBuffer(this); }
    public DoubleBuffer asDoubleBuffer() { return new DoubleBuffer(this); }

    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(ByteBuffer b) {
        int n = Math.min(remaining(), b.remaining()), i = Memory.mismatch(bytes, offset + position, b.bytes, b.offset + b.position, n);
        return i < 0 && remaining() != b.remaining() ? n : i;
    }
    @Override public int hashCode() { int h = 1; for (int i = offset + limit - 1; i >= offset + position; i--) h = 31 * h + bytes[i]; return h; }
    @Override public boolean equals(Object o) { return o instanceof ByteBuffer && mismatch((ByteBuffer) o) < 0; }
    @Override public int compareTo(ByteBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? Byte.compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
