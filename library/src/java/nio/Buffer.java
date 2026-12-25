package java.nio;

/** Positions in an array that is read or written in order. */
public abstract class Buffer {
    int mark = -1, position, limit;
    final int capacity, offset;
    /** `direct` only tells what the app asked for: all memory is the same here. */
    final boolean fixed, direct;

    Buffer(int offset, int position, int limit, int capacity, boolean fixed, boolean direct) {
        this.offset = offset; this.position = position; this.limit = limit; this.capacity = capacity; this.fixed = fixed; this.direct = direct;
    }
    static int size(int n) { if (n < 0) throw new IllegalArgumentException("capacity < 0: (" + n + " < 0)"); return n; }
    static void check(int from, int n, int size) {
        if (from < 0 || n < 0 || n > size - from) throw new IndexOutOfBoundsException("Range [" + from + ", " + from + " + " + n + ") out of bounds for length " + size);
    }

    public final int capacity() { return capacity; }
    public final int position() { return position; }
    public final int limit() { return limit; }
    public final int remaining() { return limit - position; }
    public final boolean hasRemaining() { return position < limit; }
    public boolean isReadOnly() { return fixed; }
    public boolean isDirect() { return direct; }
    public abstract boolean hasArray();
    public abstract Object array();
    public int arrayOffset() { array(); return offset; }
    public abstract Buffer slice();
    public abstract Buffer slice(int from, int n);
    public abstract Buffer duplicate();

    public Buffer position(int p) {
        if (p > limit) throw new IllegalArgumentException("newPosition > limit: (" + p + " > " + limit + ")");
        if (p < 0) throw new IllegalArgumentException("newPosition < 0: (" + p + " < 0)");
        position = p;
        if (mark > p) mark = -1;
        return this;
    }
    public Buffer limit(int l) {
        if (l > capacity) throw new IllegalArgumentException("newLimit > capacity: (" + l + " > " + capacity + ")");
        if (l < 0) throw new IllegalArgumentException("newLimit < 0: (" + l + " < 0)");
        limit = l;
        if (position > l) position = l;
        if (mark > l) mark = -1;
        return this;
    }
    public Buffer mark() { mark = position; return this; }
    public Buffer reset() { if (mark < 0) throw new InvalidMarkException(); position = mark; return this; }
    public Buffer clear() { position = 0; limit = capacity; mark = -1; return this; }
    public Buffer flip() { limit = position; position = 0; mark = -1; return this; }
    public Buffer rewind() { position = 0; mark = -1; return this; }

    /** The place in the array of the next `n` items to read. */
    final int take(int n) {
        int p = position;
        if (limit - p < n) throw new BufferUnderflowException();
        position = p + n;
        return offset + p;
    }
    /** The place in the array of the next `n` items to write. */
    final int give(int n) {
        if (fixed) throw new ReadOnlyBufferException();
        int p = position;
        if (limit - p < n) throw new BufferOverflowException();
        position = p + n;
        return offset + p;
    }
    final int at(int i, int n) {
        if (i < 0 || n > limit - i) throw new IndexOutOfBoundsException("index=" + i + " out of bounds (limit=" + limit + (n == 1 ? ")" : ", nb=" + n + ")"));
        return offset + i;
    }
    final int change(int i, int n) { if (fixed) throw new ReadOnlyBufferException(); return at(i, n); }
    /** The rest has been moved to the front. */
    final void moved(int n) { position = n; limit = capacity; mark = -1; }
    String kind() { return getClass().getSimpleName(); }
    @Override public String toString() { return "java.nio." + (direct ? "Direct" : "Heap") + kind() + (fixed ? "R" : "") + "[pos=" + position + " lim=" + limit + " cap=" + capacity + "]"; }
}
