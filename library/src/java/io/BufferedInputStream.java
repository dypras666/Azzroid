package java.io;

import java.util.Arrays;
import java.util.Objects;

/** Reads another stream in larger pieces and can go back to a mark. */
public class BufferedInputStream extends FilterInputStream {
    /** What came from the stream: buf[pos .. count) is still to be read. Null when closed. */
    protected volatile byte[] buf;
    protected int count, pos;
    protected int markpos = -1, marklimit;

    public BufferedInputStream(InputStream in) { this(in, 8192); }
    public BufferedInputStream(InputStream in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("Buffer size <= 0");
        buf = new byte[size];
    }

    private byte[] open() throws IOException {
        byte[] b = buf;
        if (b == null) throw new IOException("Stream closed");
        return b;
    }
    private InputStream source() throws IOException {
        InputStream s = in;
        if (s == null) throw new IOException("Stream closed");
        return s;
    }
    /** Read once from the stream when everything has been taken. What a mark still needs stays. */
    private void fill() throws IOException {
        byte[] b = open();
        if (markpos < 0) pos = 0;
        else if (pos >= b.length) {
            if (markpos > 0) {
                int n = pos - markpos;
                System.arraycopy(b, markpos, b, 0, n);
                pos = n;
                markpos = 0;
            } else if (b.length >= marklimit) {
                // More was read than the mark was made for.
                markpos = -1;
                pos = 0;
            } else {
                b = Arrays.copyOf(b, (int) Math.min(Math.min(pos * 2L, MOST), marklimit));
                // Another thread may have closed it.
                open();
                buf = b;
            }
        }
        count = pos;
        int n = source().read(b, pos, b.length - pos);
        if (n > 0) count = pos + n;
    }

    /** No lock while there is something: threads change only at calls and loops. */
    @Override public int read() throws IOException {
        byte[] b = buf;
        return b != null && pos < count ? b[pos++] & 255 : next();
    }
    private synchronized int next() throws IOException {
        if (pos >= count) {
            fill();
            if (pos >= count) return -1;
        }
        return open()[pos++] & 255;
    }

    private int some(byte[] b, int off, int len) throws IOException {
        int n = count - pos;
        if (n <= 0) {
            // Large pieces need no way through the buffer.
            if (len >= open().length && markpos < 0) return source().read(b, off, len);
            fill();
            n = count - pos;
            if (n <= 0) return -1;
        }
        if (n > len) n = len;
        byte[] from = open();
        int p = pos;
        pos += n;
        System.arraycopy(from, p, b, off, n);
        return n;
    }
    /** As much as there is without waiting, but at least one byte. */
    @Override public synchronized int read(byte[] b, int off, int len) throws IOException {
        byte[] from = buf;
        if (from == null) open();
        if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        int p = pos;
        if (count - p >= len) {
            pos = p + len;
            System.arraycopy(from, p, b, off, len);
            return len;
        }
        for (int n = 0;;) {
            int k = some(b, off + n, len - n);
            if (k <= 0) return n == 0 ? k : n;
            n += k;
            if (n >= len) return n;
            InputStream s = in;
            if (s != null && s.available() <= 0) return n;
        }
    }

    @Override public synchronized long skip(long n) throws IOException {
        open();
        if (n <= 0) return 0;
        if (pos >= count) {
            if (markpos < 0) return source().skip(n);
            fill();
            if (pos >= count) return 0;
        }
        int k = count - pos;
        if (k > n) k = (int) n;
        pos += k;
        return k;
    }
    @Override public synchronized int available() throws IOException {
        int n = count - pos, more = source().available();
        return n > Integer.MAX_VALUE - more ? Integer.MAX_VALUE : n + more;
    }
    @Override public synchronized void mark(int readlimit) { marklimit = readlimit; markpos = pos; }
    @Override public synchronized void reset() throws IOException {
        open();
        if (markpos < 0) throw new IOException("Resetting to invalid mark");
        pos = markpos;
    }
    @Override public boolean markSupported() { return true; }
    /** Without the lock, so that it can end a read that waits. */
    @Override public void close() throws IOException {
        InputStream s = in;
        buf = null;
        in = null;
        if (s != null) s.close();
    }

    @Override public synchronized long transferTo(OutputStream out) throws IOException {
        if (getClass() != BufferedInputStream.class || markpos >= 0) return super.transferTo(out);
        Objects.requireNonNull(out, "out");
        byte[] b = open();
        int n = count - pos;
        if (n > 0) {
            // A copy: whoever gets the array could keep it.
            b = Arrays.copyOfRange(b, pos, count);
            pos = count;
            out.write(b);
        }
        return Math.max(n, 0) + source().transferTo(out);
    }
}
