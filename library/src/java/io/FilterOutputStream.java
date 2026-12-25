package java.io;

import java.util.Objects;

/** A stream that stands before another one. */
public class FilterOutputStream extends OutputStream {
    protected OutputStream out;
    private boolean closed;

    public FilterOutputStream(OutputStream out) { this.out = out; }

    @Override public void write(int b) throws IOException { out.write(b); }
    @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); }
    @Override public void write(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        for (int i = 0; i < len; i++) write(b[off + i]);
    }
    @Override public void flush() throws IOException { out.flush(); }
    /** Flushes and closes what is behind it, even if flushing fails. Only once. */
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try { flush(); } catch (Throwable e) {
            try { out.close(); } catch (Throwable f) { if (f != e) f.addSuppressed(e); throw f; }
            throw e;
        }
        out.close();
    }
}
