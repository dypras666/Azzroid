package java.io;

import java.nio.CharBuffer;
import java.nio.ReadOnlyBufferException;
import java.util.Objects;

/** Characters that come one after another. */
public abstract class Reader implements Readable, Closeable {
    protected Object lock;

    protected Reader() { lock = this; }
    protected Reader(Object lock) { this.lock = Objects.requireNonNull(lock); }

    /** A reader that is at its end, and that can be closed. */
    public static Reader nullReader() {
        return new Reader() {
            private boolean closed;
            private void open() throws IOException { if (closed) throw new IOException("Stream closed"); }
            @Override public int read() throws IOException { open(); return -1; }
            @Override public int read(char[] c, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, c.length);
                open();
                return len == 0 ? 0 : -1;
            }
            @Override public int read(CharBuffer to) throws IOException {
                Objects.requireNonNull(to);
                open();
                return to.hasRemaining() ? -1 : 0;
            }
            @Override public boolean ready() throws IOException { open(); return false; }
            @Override public long skip(long n) throws IOException { open(); return 0; }
            @Override public long transferTo(Writer out) throws IOException { Objects.requireNonNull(out); open(); return 0; }
            @Override public void close() { closed = true; }
        };
    }

    public int read(CharBuffer to) throws IOException {
        if (to.isReadOnly()) throw new ReadOnlyBufferException();
        int n = to.remaining();
        if (to.hasArray()) {
            n = read(to.array(), to.arrayOffset() + to.position(), n);
            if (n > 0) to.position(to.position() + n);
        } else {
            char[] c = new char[n];
            n = read(c, 0, n);
            if (n > 0) to.put(c, 0, n);
        }
        return n;
    }
    public int read() throws IOException {
        char[] c = new char[1];
        return read(c, 0, 1) == -1 ? -1 : c[0];
    }
    public int read(char[] c) throws IOException { return read(c, 0, c.length); }
    public abstract int read(char[] c, int off, int len) throws IOException;

    public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip value is negative");
        synchronized (lock) {
            char[] c = new char[(int) Math.min(n, 8192)];
            long left = n;
            while (left > 0) {
                int k = read(c, 0, (int) Math.min(c.length, left));
                if (k == -1) break;
                left -= k;
            }
            return n - left;
        }
    }
    public boolean ready() throws IOException { return false; }
    public boolean markSupported() { return false; }
    public void mark(int readAheadLimit) throws IOException { throw new IOException("mark() not supported"); }
    public void reset() throws IOException { throw new IOException("reset() not supported"); }
    public abstract void close() throws IOException;

    public long transferTo(Writer out) throws IOException {
        Objects.requireNonNull(out, "out");
        char[] c = new char[8192];
        long n = 0;
        for (int k; (k = read(c, 0, c.length)) >= 0; n += k) out.write(c, 0, k);
        return n;
    }
}
