package java.io;

import java.util.Objects;

/** A reader that takes characters back. */
public class PushbackReader extends FilterReader {
    /** buf[pos ..] has been given back and is read first. Null when closed. */
    private char[] buf;
    private int pos;

    public PushbackReader(Reader in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("size <= 0");
        buf = new char[size];
        pos = size;
    }
    public PushbackReader(Reader in) { this(in, 1); }

    private void open() throws IOException { if (buf == null) throw new IOException("Stream closed"); }
    @Override public int read() throws IOException {
        synchronized (lock) {
            open();
            return pos < buf.length ? buf[pos++] : super.read();
        }
    }
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            Objects.checkFromIndexSize(off, len, c.length);
            if (len == 0) return 0;
            int n = Math.min(buf.length - pos, len);
            if (n > 0) {
                System.arraycopy(buf, pos, c, off, n);
                pos += n;
            }
            if (n == len) return n;
            int k = super.read(c, off + n, len - n);
            return k == -1 ? n == 0 ? -1 : n : n + k;
        }
    }
    public void unread(int c) throws IOException {
        synchronized (lock) {
            open();
            if (pos == 0) throw new IOException("Pushback buffer overflow");
            buf[--pos] = (char) c;
        }
    }
    public void unread(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            if (len > pos) throw new IOException("Pushback buffer overflow");
            pos -= len;
            System.arraycopy(c, off, buf, pos, len);
        }
    }
    public void unread(char[] c) throws IOException { unread(c, 0, c.length); }
    @Override public boolean ready() throws IOException {
        synchronized (lock) {
            open();
            return pos < buf.length || super.ready();
        }
    }
    @Override public void mark(int readAheadLimit) throws IOException { throw new IOException("mark/reset not supported"); }
    @Override public void reset() throws IOException { throw new IOException("mark/reset not supported"); }
    @Override public boolean markSupported() { return false; }
    @Override public void close() throws IOException {
        synchronized (lock) {
            super.close();
            buf = null;
        }
    }
    @Override public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip value is negative");
        synchronized (lock) {
            open();
            long k = Math.min(buf.length - pos, n);
            pos += k;
            return k < n ? k + super.skip(n - k) : k;
        }
    }
}
