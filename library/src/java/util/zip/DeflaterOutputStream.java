package java.util.zip;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Compresses what is written to it. */
public class DeflaterOutputStream extends FilterOutputStream {
    protected Deflater def;
    protected byte[] buf;
    /** flush() also gives out what the Deflater holds. */
    private final boolean flushes;
    private boolean closed;
    /** The Deflater was made here, so it also ends here. */
    boolean own;

    public DeflaterOutputStream(OutputStream out) { this(out, false); }
    public DeflaterOutputStream(OutputStream out, boolean flushes) { this(out, out == null ? null : new Deflater(), 512, flushes); own = true; }
    public DeflaterOutputStream(OutputStream out, Deflater def) { this(out, def, 512, false); }
    public DeflaterOutputStream(OutputStream out, Deflater def, boolean flushes) { this(out, def, 512, flushes); }
    public DeflaterOutputStream(OutputStream out, Deflater def, int size) { this(out, def, size, false); }
    public DeflaterOutputStream(OutputStream out, Deflater def, int size, boolean flushes) {
        super(out);
        if (out == null || def == null) throw new NullPointerException();
        if (size <= 0) throw new IllegalArgumentException("buffer size <= 0");
        this.def = def; this.flushes = flushes;
        buf = new byte[size];
    }

    @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
    @Override public void write(byte[] b, int from, int n) throws IOException {
        if (def.finished()) throw new IOException("write beyond end of stream");
        InflaterInputStream.check(b, from, n);
        if (n == 0) return;
        def.setInput(b, from, n);
        while (!def.needsInput()) deflate();
    }
    protected void deflate() throws IOException {
        int n = def.deflate(buf, 0, buf.length);
        if (n > 0) out.write(buf, 0, n);
    }
    public void finish() throws IOException {
        if (def.finished()) return;
        def.finish();
        while (!def.finished()) deflate();
    }
    @Override public void flush() throws IOException {
        // Less than what fits means that it was all.
        if (flushes && !def.finished()) for (int n = buf.length; n == buf.length; ) if ((n = def.deflate(buf, 0, n, Deflater.SYNC_FLUSH)) > 0) out.write(buf, 0, n);
        out.flush();
    }
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try { finish(); } finally { if (own) def.end(); out.close(); }
    }
}
