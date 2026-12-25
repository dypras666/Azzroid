package java.io;

import java.util.Objects;

/** Collects characters in a string. */
public class StringWriter extends Writer {
    private final StringBuffer buf;

    public StringWriter() { this(16); }
    public StringWriter(int size) {
        if (size < 0) throw new IllegalArgumentException("Negative buffer size");
        buf = new StringBuffer(size);
        lock = buf;
    }

    @Override public void write(int c) { buf.append((char) c); }
    @Override public void write(char[] c, int off, int len) {
        Objects.checkFromIndexSize(off, len, c.length);
        if (len > 0) buf.append(c, off, len);
    }
    @Override public void write(String s) { buf.append(s); }
    @Override public void write(String s, int off, int len) { buf.append(s, off, off + len); }
    @Override public StringWriter append(CharSequence s) {
        write(String.valueOf(s));
        return this;
    }
    @Override public StringWriter append(CharSequence s, int from, int to) { return append((s == null ? "null" : s).subSequence(from, to)); }
    @Override public StringWriter append(char c) {
        write(c);
        return this;
    }
    @Override public String toString() { return buf.toString(); }
    public StringBuffer getBuffer() { return buf; }
    @Override public void flush() {}
    @Override public void close() throws IOException {}
}
