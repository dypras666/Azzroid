package java.io;

import java.util.Arrays;
import java.util.Objects;

/** Bytes that come one after another. */
public abstract class InputStream implements Closeable {
    /** The longest array that Java programs expect to be possible. */
    static final int MOST = Integer.MAX_VALUE - 8;

    public InputStream() {}

    /** A stream that is at its end, and that can be closed. */
    public static InputStream nullInputStream() {
        return new InputStream() {
            private boolean closed;
            private void open() throws IOException { if (closed) throw new IOException("Stream closed"); }
            @Override public int available() throws IOException { open(); return 0; }
            @Override public int read() throws IOException { open(); return -1; }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, b.length);
                if (len == 0) return 0;
                open();
                return -1;
            }
            @Override public byte[] readAllBytes() throws IOException { open(); return new byte[0]; }
            @Override public byte[] readNBytes(int len) throws IOException {
                if (len < 0) throw new IllegalArgumentException("len < 0");
                open();
                return new byte[0];
            }
            @Override public int readNBytes(byte[] b, int off, int len) throws IOException {
                Objects.checkFromIndexSize(off, len, b.length);
                open();
                return 0;
            }
            @Override public long skip(long n) throws IOException { open(); return 0; }
            @Override public void skipNBytes(long n) throws IOException { open(); if (n > 0) throw new EOFException(); }
            @Override public long transferTo(OutputStream out) throws IOException { Objects.requireNonNull(out); open(); return 0; }
            @Override public void close() { closed = true; }
        };
    }

    public abstract int read() throws IOException;
    public int read(byte[] b) throws IOException { return read(b, 0, b.length); }
    public int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        int c = read();
        if (c == -1) return -1;
        b[off] = (byte) c;
        int n = 1;
        // An error after the first byte is the end; whoever reads on meets it again.
        try { for (; n < len && (c = read()) != -1; n++) b[off + n] = (byte) c; } catch (IOException e) {}
        return n;
    }

    public byte[] readAllBytes() throws IOException { return readNBytes(Integer.MAX_VALUE); }
    public byte[] readNBytes(int len) throws IOException {
        if (len < 0) throw new IllegalArgumentException("len < 0");
        byte[] b = new byte[Math.min(len, 8192)];
        int n = 0;
        while (n < len) {
            if (n == b.length) {
                if (n == MOST) throw new OutOfMemoryError("Required array size too large");
                b = Arrays.copyOf(b, (int) Math.min(Math.min(len, MOST), n * 2L));
            }
            int k = read(b, n, b.length - n);
            if (k < 0) break;
            n += k;
        }
        return n == b.length ? b : Arrays.copyOf(b, n);
    }
    public int readNBytes(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        int n = 0;
        while (n < len) {
            int k = read(b, off + n, len - n);
            if (k < 0) break;
            n += k;
        }
        return n;
    }

    public long skip(long n) throws IOException {
        long left = n;
        if (n <= 0) return 0;
        byte[] b = new byte[(int) Math.min(2048, n)];
        while (left > 0) {
            int k = read(b, 0, (int) Math.min(b.length, left));
            if (k < 0) break;
            left -= k;
        }
        return n - left;
    }
    public void skipNBytes(long n) throws IOException {
        while (n > 0) {
            long k = skip(n);
            if (k < 0 || k > n) throw new IOException("Unable to skip exactly");
            // Nothing skipped may mean the end or not.
            if (k == 0) { if (read() < 0) throw new EOFException(); k = 1; }
            n -= k;
        }
    }
    public int available() throws IOException { return 0; }
    public void close() throws IOException {}
    public void mark(int readlimit) {}
    public void reset() throws IOException { throw new IOException("mark/reset not supported"); }
    public boolean markSupported() { return false; }

    public long transferTo(OutputStream out) throws IOException {
        Objects.requireNonNull(out, "out");
        byte[] b = new byte[8192];
        long n = 0;
        for (int k; (k = read(b, 0, b.length)) >= 0; n += k) out.write(b, 0, k);
        return n;
    }
}
