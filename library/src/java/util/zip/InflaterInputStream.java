package java.util.zip;

import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads compressed data and gives what it was. */
public class InflaterInputStream extends FilterInputStream {
    protected Inflater inf;
    protected byte[] buf;
    protected int len;
    private boolean closed, over;
    /** The Inflater was made here, so it also ends here. */
    boolean own;

    public InflaterInputStream(InputStream in) { this(in, in == null ? null : new Inflater()); own = true; }
    public InflaterInputStream(InputStream in, Inflater inf) { this(in, inf, 512); }
    public InflaterInputStream(InputStream in, Inflater inf, int size) {
        super(in);
        if (in == null || inf == null) throw new NullPointerException();
        if (size <= 0) throw new IllegalArgumentException("buffer size <= 0");
        this.inf = inf;
        buf = new byte[size];
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream closed"); }
    static void check(byte[] b, int from, int n) { if (from < 0 || n < 0 || n > b.length - from) throw new IndexOutOfBoundsException(); }
    static ZipException wrong(DataFormatException e) { return new ZipException(e.getMessage() != null ? e.getMessage() : "Invalid ZLIB data format"); }

    @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        check();
        check(b, from, n);
        if (n == 0) return 0;
        try {
            for (;;) {
                int k = inf.inflate(b, from, n);
                if (k != 0) return k;
                if (inf.finished() || inf.needsDictionary()) { over = true; return -1; }
                if (inf.needsInput()) fill();
            }
        } catch (DataFormatException e) { throw wrong(e); }
    }
    protected void fill() throws IOException {
        check();
        len = in.read(buf, 0, buf.length);
        if (len < 0) throw new EOFException("Unexpected end of ZLIB input stream");
        inf.setInput(buf, 0, len);
    }

    @Override public int available() throws IOException {
        check();
        return over || (over = inf.finished()) ? 0 : 1;
    }
    @Override public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("negative skip length");
        check();
        byte[] b = new byte[(int) Math.min(n, 4096)];
        long all = 0;
        while (all < n) {
            int k = read(b, 0, (int) Math.min(n - all, b.length));
            if (k < 0) { over = true; break; }
            all += k;
        }
        return all;
    }
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        if (own) inf.end();
        in.close();
    }
    @Override public boolean markSupported() { return false; }
    @Override public synchronized void mark(int limit) {}
    @Override public synchronized void reset() throws IOException { throw new IOException("mark/reset not supported"); }
}
