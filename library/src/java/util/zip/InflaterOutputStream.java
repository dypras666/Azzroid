package java.util.zip;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Takes compressed data and writes what it was. */
public class InflaterOutputStream extends FilterOutputStream {
    protected final Inflater inf;
    protected final byte[] buf;
    private boolean closed;
    private final boolean own;

    public InflaterOutputStream(OutputStream out) { this(out, out == null ? null : new Inflater(), 512, true); }
    public InflaterOutputStream(OutputStream out, Inflater inf) { this(out, inf, 512, false); }
    public InflaterOutputStream(OutputStream out, Inflater inf, int size) { this(out, inf, size, false); }
    private InflaterOutputStream(OutputStream out, Inflater inf, int size, boolean own) {
        super(out);
        if (out == null) throw new NullPointerException("Null output");
        if (inf == null) throw new NullPointerException("Null inflater");
        if (size <= 0) throw new IllegalArgumentException("Buffer size < 1");
        this.inf = inf; this.own = own;
        buf = new byte[size];
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream closed"); }

    @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
    @Override public void write(byte[] b, int from, int n) throws IOException {
        check();
        InflaterInputStream.check(b, from, n);
        if (n == 0) return;
        for (;;) {
            if (inf.needsInput()) {
                if (n == 0) return;
                int k = Math.min(n, 4096);
                inf.setInput(b, from, k);
                from += k; n -= k;
            }
            through();
            if (inf.finished()) return;
            if (inf.needsDictionary()) throw new ZipException("ZLIB dictionary missing");
        }
    }
    private void through() throws IOException {
        try { for (int k; (k = inf.inflate(buf, 0, buf.length)) > 0; ) out.write(buf, 0, k); } catch (DataFormatException e) { throw InflaterInputStream.wrong(e); }
    }
    @Override public void flush() throws IOException {
        check();
        if (!inf.finished() && !inf.needsInput()) through();
        super.flush();
    }
    public void finish() throws IOException { check(); flush(); if (own) inf.end(); }
    @Override public void close() throws IOException {
        if (closed) return;
        try { finish(); } finally { closed = true; out.close(); }
    }
}
