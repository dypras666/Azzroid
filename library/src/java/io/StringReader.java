package java.io;

import java.util.Objects;

/** Reads a string. */
public class StringReader extends Reader {
    /** Null when closed. */
    private char[] text;
    private int pos, mark;

    public StringReader(String s) { text = s.toCharArray(); }

    private char[] open() throws IOException {
        char[] t = text;
        if (t == null) throw new IOException("Stream closed");
        return t;
    }
    @Override public int read() throws IOException {
        // No lock: threads change only at calls and loops.
        char[] t = text;
        if (t == null) open();
        return pos < t.length ? t[pos++] : -1;
    }
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            char[] t = open();
            Objects.checkFromIndexSize(off, len, c.length);
            int n = t.length - pos, p = pos;
            if (len == 0) return 0;
            if (n == 0) return -1;
            if (n > len) n = len;
            pos += n;
            System.arraycopy(t, p, c, off, n);
            return n;
        }
    }
    /** Also backwards, but not from the end. */
    @Override public long skip(long n) throws IOException {
        synchronized (lock) {
            char[] t = open();
            if (pos >= t.length) return 0;
            int k = (int) Math.max(-pos, Math.min(t.length - pos, n));
            pos += k;
            return k;
        }
    }
    @Override public boolean ready() throws IOException { open(); return true; }
    @Override public boolean markSupported() { return true; }
    @Override public void mark(int readAheadLimit) throws IOException {
        if (readAheadLimit < 0) throw new IllegalArgumentException("Read-ahead limit < 0");
        open();
        mark = pos;
    }
    @Override public void reset() throws IOException { open(); pos = mark; }
    @Override public void close() { text = null; }
}
