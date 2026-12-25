package java.io;

import java.util.Objects;

/** A place for characters, one after another. */
public abstract class Writer implements Appendable, Closeable, Flushable {
    protected Object lock;

    protected Writer() { lock = this; }
    protected Writer(Object lock) { this.lock = Objects.requireNonNull(lock); }

    /** A writer that forgets everything, and that can be closed. */
    public static Writer nullWriter() {
        return new Writer() {
            private boolean closed;
            private void open() throws IOException { if (closed) throw new IOException("Stream closed"); }
            @Override public Writer append(char c) throws IOException { open(); return this; }
            @Override public Writer append(CharSequence s) throws IOException { open(); return this; }
            @Override public Writer append(CharSequence s, int from, int to) throws IOException {
                open();
                (s == null ? "null" : s).subSequence(from, to);
                return this;
            }
            @Override public void write(int c) throws IOException { open(); }
            @Override public void write(char[] c, int off, int len) throws IOException { Objects.checkFromIndexSize(off, len, c.length); open(); }
            @Override public void write(String s) throws IOException { Objects.requireNonNull(s); open(); }
            @Override public void write(String s, int off, int len) throws IOException { Objects.checkFromIndexSize(off, len, s.length()); open(); }
            @Override public void flush() throws IOException { open(); }
            @Override public void close() { closed = true; }
        };
    }

    public void write(int c) throws IOException { synchronized (lock) { write(new char[] {(char) c}, 0, 1); } }
    public void write(char[] c) throws IOException { write(c, 0, c.length); }
    public abstract void write(char[] c, int off, int len) throws IOException;
    public void write(String s) throws IOException { write(s, 0, s.length()); }
    public void write(String s, int off, int len) throws IOException {
        synchronized (lock) {
            char[] c = new char[Math.max(len, 0)];
            s.getChars(off, off + len, c, 0);
            write(c, 0, len);
        }
    }
    public Writer append(CharSequence s) throws IOException {
        write(String.valueOf(s));
        return this;
    }
    public Writer append(CharSequence s, int from, int to) throws IOException { return append((s == null ? "null" : s).subSequence(from, to)); }
    public Writer append(char c) throws IOException {
        write(c);
        return this;
    }
    public abstract void flush() throws IOException;
    public abstract void close() throws IOException;
}
