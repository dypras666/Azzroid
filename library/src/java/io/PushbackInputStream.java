package java.io;

import java.util.Arrays;
import java.util.Objects;

/** A stream that takes bytes back. */
public class PushbackInputStream extends FilterInputStream {
    /** buf[pos ..] has been given back and is read first. */
    protected byte[] buf;
    protected int pos;

    public PushbackInputStream(InputStream in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("size <= 0");
        buf = new byte[size];
        pos = size;
    }
    public PushbackInputStream(InputStream in) { this(in, 1); }

    private void open() throws IOException { if (in == null) throw new IOException("Stream closed"); }

    @Override public int read() throws IOException {
        open();
        return pos < buf.length ? buf[pos++] & 255 : super.read();
    }
    @Override public int read(byte[] b, int off, int len) throws IOException {
        open();
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        int n = Math.min(buf.length - pos, len);
        if (n > 0) {
            System.arraycopy(buf, pos, b, off, n);
            pos += n;
        }
        if (n == len) return n;
        int k = super.read(b, off + n, len - n);
        return k < 0 ? n == 0 ? -1 : n : n + k;
    }
    public void unread(int b) throws IOException {
        open();
        if (pos == 0) throw new IOException("Push back buffer is full");
        buf[--pos] = (byte) b;
    }
    public void unread(byte[] b, int off, int len) throws IOException {
        open();
        if (len > pos) throw new IOException("Push back buffer is full");
        pos -= len;
        System.arraycopy(b, off, buf, pos, len);
    }
    public void unread(byte[] b) throws IOException { unread(b, 0, b.length); }

    @Override public int available() throws IOException {
        open();
        int n = buf.length - pos, more = super.available();
        return n > Integer.MAX_VALUE - more ? Integer.MAX_VALUE : n + more;
    }
    @Override public long skip(long n) throws IOException {
        open();
        if (n <= 0) return 0;
        long k = Math.min(buf.length - pos, n);
        pos += k;
        return k < n ? k + super.skip(n - k) : k;
    }
    @Override public boolean markSupported() { return false; }
    @Override public void mark(int readlimit) {}
    @Override public void reset() throws IOException { throw new IOException("mark/reset not supported"); }
    @Override public synchronized void close() throws IOException {
        if (in == null) return;
        in.close();
        in = null;
        buf = null;
    }
    @Override public long transferTo(OutputStream out) throws IOException {
        Objects.requireNonNull(out, "out");
        open();
        if (getClass() != PushbackInputStream.class) return super.transferTo(out);
        int n = buf.length - pos;
        if (n > 0) {
            byte[] b = Arrays.copyOfRange(buf, pos, buf.length);
            pos = buf.length;
            out.write(b);
        }
        return n + in.transferTo(out);
    }
}
