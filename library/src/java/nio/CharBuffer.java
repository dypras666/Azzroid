package java.nio;

import azz.Memory;
import java.io.IOException;
import java.util.stream.IntStream;

/** Characters in an array of their own, or in the bytes of a ByteBuffer. */
public class CharBuffer extends Buffer implements Comparable<CharBuffer>, Appendable, CharSequence, Readable {
    private final char[] chars;
    private final byte[] bytes;
    /** Where the first number is in the bytes. */
    private final int base;
    private final boolean little;

    private CharBuffer(char[] a, int from, int n) { super(0, from, from + n, a.length, false, false); chars = a; bytes = null; base = 0; little = true; }
    CharBuffer(ByteBuffer b) { super(0, 0, b.remaining() / 2, b.remaining() / 2, b.fixed, b.direct); chars = null; bytes = b.bytes; base = b.offset + b.position; little = b.little; }
    private CharBuffer(CharBuffer b, int offset, int position, int limit, int capacity, boolean fixed) { super(offset, position, limit, capacity, fixed, b.direct); chars = b.chars; bytes = b.bytes; base = b.base; little = b.little; }

    public static CharBuffer allocate(int n) { return new CharBuffer(new char[size(n)], 0, n); }
    public static CharBuffer wrap(char[] a) { return new CharBuffer(a, 0, a.length); }
    public static CharBuffer wrap(char[] a, int from, int n) { check(from, n, a.length); return new CharBuffer(a, from, n); }
    public static CharBuffer wrap(CharSequence s) { return wrap(s, 0, s.length()); }
    public static CharBuffer wrap(CharSequence s, int from, int to) {
        if (from < 0 || to < from || to > s.length()) throw new IndexOutOfBoundsException();
        char[] c = s.toString().toCharArray();
        return new CharBuffer(new CharBuffer(c, 0, c.length), 0, from, to, c.length, true);
    }
    @Override public CharBuffer slice() { return new CharBuffer(this, offset + position, 0, remaining(), remaining(), fixed); }
    @Override public CharBuffer slice(int from, int n) { check(from, n, limit); return new CharBuffer(this, offset + from, 0, n, n, fixed); }
    @Override public CharBuffer duplicate() { CharBuffer b = new CharBuffer(this, offset, position, limit, capacity, fixed); b.mark = mark; return b; }
    public CharBuffer asReadOnlyBuffer() { CharBuffer b = new CharBuffer(this, offset, position, limit, capacity, true); b.mark = mark; return b; }
    @Override public final boolean hasArray() { return chars != null && !fixed; }
    @Override public final char[] array() { if (chars == null) throw new UnsupportedOperationException(); if (fixed) throw new ReadOnlyBufferException(); return chars; }
    public ByteOrder order() { return little ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN; }

    @Override public CharBuffer position(int p) { super.position(p); return this; }
    @Override public CharBuffer limit(int l) { super.limit(l); return this; }
    @Override public CharBuffer mark() { super.mark(); return this; }
    @Override public CharBuffer reset() { super.reset(); return this; }
    @Override public CharBuffer clear() { super.clear(); return this; }
    @Override public CharBuffer flip() { super.flip(); return this; }
    @Override public CharBuffer rewind() { super.rewind(); return this; }
    public CharBuffer compact() {
        if (fixed) throw new ReadOnlyBufferException();
        int n = remaining();
        if (chars != null) System.arraycopy(chars, offset + position, chars, offset, n);
        else System.arraycopy(bytes, base + 2 * (offset + position), bytes, base + 2 * offset, 2 * n);
        moved(n);
        return this;
    }

    private char load(int i) { return chars != null ? chars[i] : (char) Memory.get(bytes, base + 2 * i, 2, little); }
    private void store(int i, char v) { if (chars != null) chars[i] = v; else Memory.put(bytes, base + 2 * i, 2, little, v); }
    private void load(int i, char[] to, int from, int n) { if (chars != null) System.arraycopy(chars, i, to, from, n); else Memory.copy(bytes, base + 2 * i, to, 2 * from, 2 * n, little ? 0 : 2); }
    private void store(int i, char[] a, int from, int n) { if (chars != null) System.arraycopy(a, from, chars, i, n); else Memory.copy(a, 2 * from, bytes, base + 2 * i, 2 * n, little ? 0 : 2); }

    public char get() {
        int p = position;
        if (p >= limit) throw new BufferUnderflowException();
        position = p + 1;
        return chars != null ? chars[offset + p] : load(offset + p);
    }
    public char get(int i) { return load(at(i, 1)); }
    public CharBuffer put(char v) { store(give(1), v); return this; }
    public CharBuffer put(int i, char v) { store(change(i, 1), v); return this; }
    public CharBuffer get(char[] to) { return get(to, 0, to.length); }
    public CharBuffer get(char[] to, int from, int n) { check(from, n, to.length); load(take(n), to, from, n); return this; }
    public CharBuffer get(int i, char[] to) { return get(i, to, 0, to.length); }
    public CharBuffer get(int i, char[] to, int from, int n) { check(i, n, limit); check(from, n, to.length); load(offset + i, to, from, n); return this; }
    public final CharBuffer put(char[] a) { return put(a, 0, a.length); }
    public CharBuffer put(char[] a, int from, int n) { if (fixed) throw new ReadOnlyBufferException(); check(from, n, a.length); store(give(n), a, from, n); return this; }
    public CharBuffer put(int i, char[] a) { return put(i, a, 0, a.length); }
    public CharBuffer put(int i, char[] a, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, a.length);
        store(offset + i, a, from, n);
        return this;
    }
    /** By way of an array of their own, since the two may lie over each other. */
    public CharBuffer put(CharBuffer b) {
        if (b == this) throw new IllegalArgumentException("The source buffer is this buffer");
        int n = b.remaining(), to = give(n);
        char[] a = new char[n];
        b.get(a);
        store(to, a, 0, n);
        return this;
    }
    public CharBuffer put(int i, CharBuffer b, int from, int n) {
        if (fixed) throw new ReadOnlyBufferException();
        check(i, n, limit); check(from, n, b.limit);
        char[] a = new char[n];
        b.get(from, a);
        store(offset + i, a, 0, n);
        return this;
    }

    public final CharBuffer put(String s) { return put(s, 0, s.length()); }
    public CharBuffer put(String s, int from, int to) {
        check(from, to - from, s.length());
        if (fixed) throw new ReadOnlyBufferException();
        if (to - from > remaining()) throw new BufferOverflowException();
        char[] c = new char[to - from];
        s.getChars(from, to, c, 0);
        return put(c, 0, c.length);
    }
    @Override public int read(CharBuffer to) throws IOException {
        int n = Math.min(remaining(), to.remaining());
        if (!hasRemaining()) return -1;
        CharBuffer part = duplicate();
        part.limit(position + n);
        to.put(part);
        position += n;
        return n;
    }

    @Override public final int length() { return remaining(); }
    @Override public final boolean isEmpty() { return remaining() == 0; }
    @Override public final char charAt(int i) { if (i < 0) throw new IndexOutOfBoundsException("index=" + i + " out of bounds (limit=" + remaining() + ")"); return get(position + i); }
    @Override public CharBuffer subSequence(int from, int to) {
        if (from < 0 || to < from || to > length()) throw new IndexOutOfBoundsException();
        return new CharBuffer(this, offset, position + from, position + to, capacity, fixed);
    }
    @Override public IntStream chars() { return toString().chars(); }
    @Override public CharBuffer append(CharSequence s) { return put(String.valueOf(s)); }
    @Override public CharBuffer append(CharSequence s, int from, int to) { return put(String.valueOf(s).substring(from, to)); }
    @Override public CharBuffer append(char c) { return put(c); }
    @Override public String toString() {
        if (chars != null) return new String(chars, offset + position, remaining());
        char[] c = new char[remaining()];
        load(offset + position, c, 0, c.length);
        return new String(c);
    }

    /** Where the rest of this one is not the same as that of the other, or -1. */
    public int mismatch(CharBuffer b) {
        int n = Math.min(remaining(), b.remaining());
        for (int i = 0; i < n; i++) if (Character.compare(get(position + i), b.get(b.position + i)) != 0) return i;
        return remaining() == b.remaining() ? -1 : n;
    }
    @Override public int hashCode() { int h = 1; for (int i = limit - 1; i >= position; i--) h = 31 * h + get(i); return h; }
    @Override public boolean equals(Object o) { return o instanceof CharBuffer && remaining() == ((CharBuffer) o).remaining() && mismatch((CharBuffer) o) < 0; }
    @Override public int compareTo(CharBuffer b) {
        int i = mismatch(b);
        return i >= 0 && i < Math.min(remaining(), b.remaining()) ? Character.compare(get(position + i), b.get(b.position + i)) : remaining() - b.remaining();
    }
}
