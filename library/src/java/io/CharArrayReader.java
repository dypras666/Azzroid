package java.io;

import java.nio.CharBuffer;
import java.util.Objects;

/** Reads an array. */
public class CharArrayReader extends Reader {
    /** Null when closed. */
    protected char[] buf;
    protected int pos, markedPos, count;

    public CharArrayReader(char[] c) { buf = c; count = c.length; }
    public CharArrayReader(char[] c, int off, int len) {
        if (off < 0 || off > c.length || len < 0 || off + len < 0) throw new IllegalArgumentException();
        buf = c;
        pos = markedPos = off;
        count = Math.min(off + len, c.length);
    }

    private void open() throws IOException { if (buf == null) throw new IOException("Stream closed"); }
    @Override public int read() throws IOException {
        synchronized (lock) {
            open();
            return pos < count ? buf[pos++] : -1;
        }
    }
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            Objects.checkFromIndexSize(off, len, c.length);
            int n = count - pos;
            if (n <= 0) return -1;
            if (n > len) n = len;
            System.arraycopy(buf, pos, c, off, n);
            pos += n;
            return n;
        }
    }
    @Override public int read(CharBuffer to) throws IOException {
        synchronized (lock) {
            open();
            int n = Math.min(count - pos, to.remaining());
            if (count <= pos) return -1;
            to.put(buf, pos, n);
            pos += n;
            return n;
        }
    }
    @Override public long skip(long n) throws IOException {
        synchronized (lock) {
            open();
            long k = Math.max(Math.min(count - pos, n), 0);
            pos += k;
            return k;
        }
    }
    @Override public boolean ready() throws IOException {
        synchronized (lock) {
            open();
            return count > pos;
        }
    }
    @Override public boolean markSupported() { return true; }
    @Override public void mark(int readAheadLimit) throws IOException {
        synchronized (lock) {
            open();
            markedPos = pos;
        }
    }
    @Override public void reset() throws IOException {
        synchronized (lock) {
            open();
            pos = markedPos;
        }
    }
    @Override public void close() { synchronized (lock) { buf = null; } }
}
