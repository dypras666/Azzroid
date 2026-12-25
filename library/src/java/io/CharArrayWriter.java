package java.io;

import java.util.Arrays;
import java.util.Objects;

/** Collects characters in an array. */
public class CharArrayWriter extends Writer {
    protected char[] buf;
    protected int count;

    public CharArrayWriter() { this(32); }
    public CharArrayWriter(int size) {
        if (size < 0) throw new IllegalArgumentException("Negative initial size: " + size);
        buf = new char[size];
    }

    private void room(int more) {
        if (more > InputStream.MOST - count) throw new OutOfMemoryError("Required length exceeds implementation limit");
        if (more > buf.length - count) buf = Arrays.copyOf(buf, (int) Math.max(Math.min(buf.length * 2L, InputStream.MOST), count + more));
    }
    @Override public void write(int c) {
        synchronized (lock) {
            room(1);
            buf[count++] = (char) c;
        }
    }
    @Override public void write(char[] c, int off, int len) {
        Objects.checkFromIndexSize(off, len, c.length);
        synchronized (lock) {
            room(len);
            System.arraycopy(c, off, buf, count, len);
            count += len;
        }
    }
    @Override public void write(String s, int off, int len) {
        synchronized (lock) {
            room(Math.max(len, 0));
            s.getChars(off, off + len, buf, count);
            count += len;
        }
    }
    public void writeTo(Writer out) throws IOException { synchronized (lock) { out.write(buf, 0, count); } }
    @Override public CharArrayWriter append(CharSequence s) {
        String t = String.valueOf(s);
        write(t, 0, t.length());
        return this;
    }
    @Override public CharArrayWriter append(CharSequence s, int from, int to) { return append((s == null ? "null" : s).subSequence(from, to)); }
    @Override public CharArrayWriter append(char c) {
        write(c);
        return this;
    }
    public void reset() { count = 0; }
    public char[] toCharArray() { synchronized (lock) { return Arrays.copyOf(buf, count); } }
    public int size() { return count; }
    @Override public String toString() { synchronized (lock) { return new String(buf, 0, count); } }
    @Override public void flush() {}
    @Override public void close() {}
}
