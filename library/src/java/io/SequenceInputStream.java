package java.io;

import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Objects;

/** Several streams, one after another. */
public class SequenceInputStream extends InputStream {
    private final Enumeration<? extends InputStream> rest;
    private InputStream in;

    public SequenceInputStream(Enumeration<? extends InputStream> streams) {
        rest = streams;
        next();
    }
    public SequenceInputStream(InputStream first, InputStream second) { this(Collections.enumeration(Arrays.asList(first, second))); }

    private void next() { in = rest.hasMoreElements() ? Objects.requireNonNull(rest.nextElement()) : null; }
    private void leave() throws IOException {
        if (in != null) in.close();
        next();
    }

    @Override public int available() throws IOException { return in == null ? 0 : in.available(); }
    @Override public int read() throws IOException {
        while (in != null) {
            int c = in.read();
            if (c != -1) return c;
            leave();
        }
        return -1;
    }
    @Override public int read(byte[] b, int off, int len) throws IOException {
        if (in == null) return -1;
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        while (in != null) {
            int n = in.read(b, off, len);
            if (n > 0) return n;
            leave();
        }
        return -1;
    }
    /** Closes all of them, even if one fails. */
    @Override public void close() throws IOException {
        IOException failed = null;
        while (in != null) {
            try { in.close(); } catch (IOException e) { if (failed == null) failed = e; else failed.addSuppressed(e); }
            next();
        }
        if (failed != null) throw failed;
    }
    @Override public long transferTo(OutputStream out) throws IOException {
        Objects.requireNonNull(out, "out");
        if (getClass() != SequenceInputStream.class) return super.transferTo(out);
        long n = 0;
        while (in != null) {
            n += in.transferTo(out);
            leave();
        }
        return n;
    }
}
