package java.io;

import java.util.Arrays;
import java.util.Objects;

/** Reads from an array. src/rt/io.rs makes and reads such streams, too. */
public class ByteArrayInputStream extends InputStream {
    protected byte[] buf;
    protected int pos, mark, count;

    public ByteArrayInputStream(byte[] b) { buf = b; count = b.length; }
    public ByteArrayInputStream(byte[] b, int off, int len) {
        buf = b;
        pos = mark = off;
        count = Math.min(off + len, b.length);
    }

    /** No lock: threads change only at calls and loops. */
    @Override public int read() { return pos < count ? buf[pos++] & 255 : -1; }
    @Override public synchronized int read(byte[] b, int off, int len) {
        if (off < 0 || len < 0 || len > b.length - off) Objects.checkFromIndexSize(off, len, b.length);
        int n = count - pos, p = pos;
        if (n <= 0) return -1;
        if (n > len) n = len;
        if (n == 0) return 0;
        pos += n;
        System.arraycopy(buf, p, b, off, n);
        return n;
    }
    @Override public synchronized byte[] readAllBytes() {
        int p = pos;
        if (p < count) pos = count;
        return Arrays.copyOfRange(buf, p, pos);
    }
    @Override public int readNBytes(byte[] b, int off, int len) { return Math.max(read(b, off, len), 0); }
    @Override public synchronized long transferTo(OutputStream out) throws IOException {
        int n = count - pos;
        if (n > 0) out.write(buf, pos, n); else Objects.requireNonNull(out);
        pos = count;
        return Math.max(n, 0);
    }
    @Override public synchronized long skip(long n) {
        int k = count - pos;
        if (k > n) k = (int) Math.max(n, 0);
        pos += k;
        return k;
    }
    @Override public synchronized int available() { return count - pos; }
    @Override public boolean markSupported() { return true; }
    @Override public void mark(int readlimit) { mark = pos; }
    @Override public synchronized void reset() { pos = mark; }
    @Override public void close() throws IOException {}
}
