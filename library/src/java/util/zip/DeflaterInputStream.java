package java.util.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads data and gives it compressed. */
public class DeflaterInputStream extends FilterInputStream {
    protected final Deflater def;
    protected final byte[] buf;
    private final boolean own;
    private boolean closed, over;

    public DeflaterInputStream(InputStream in) { this(in, in == null ? null : new Deflater(), 512, true); }
    public DeflaterInputStream(InputStream in, Deflater def) { this(in, def, 512, false); }
    public DeflaterInputStream(InputStream in, Deflater def, int size) { this(in, def, size, false); }
    private DeflaterInputStream(InputStream in, Deflater def, int size, boolean own) {
        super(in);
        if (in == null) throw new NullPointerException("Null input");
        if (def == null) throw new NullPointerException("Null deflater");
        if (size < 1) throw new IllegalArgumentException("Buffer size < 1");
        this.def = def; this.own = own;
        buf = new byte[size];
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream closed"); }

    @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        check();
        InflaterInputStream.check(b, from, n);
        if (n == 0) return 0;
        int all = 0;
        while (all < n && !def.finished()) {
            if (def.needsInput()) {
                int k = in.read(buf, 0, buf.length);
                if (k < 0) def.finish(); else def.setInput(buf, 0, k);
            }
            all += def.deflate(b, from + all, n - all);
        }
        if (all > 0) return all;
        over = true;
        return -1;
    }
    @Override public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("negative skip length");
        check();
        byte[] b = new byte[(int) Math.min(n, 512)];
        long all = 0;
        for (int k; all < n && (k = read(b, 0, (int) Math.min(n - all, b.length))) >= 0; ) all += k;
        return all;
    }
    @Override public int available() throws IOException { check(); return over ? 0 : 1; }
    @Override public boolean markSupported() { return false; }
    @Override public void mark(int limit) {}
    @Override public void reset() throws IOException { throw new IOException("mark/reset not supported"); }
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        if (own) def.end();
        in.close();
    }
}
