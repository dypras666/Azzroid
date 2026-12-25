package java.io;

import java.util.Objects;

/** Writes to another writer in larger pieces. */
public class BufferedWriter extends Writer {
    /** Null when closed. */
    private Writer out;
    private char[] buf;
    private int count;

    public BufferedWriter(Writer out) { this(out, 8192); }
    public BufferedWriter(Writer out, int size) {
        super(out);
        if (size <= 0) throw new IllegalArgumentException("Buffer size <= 0");
        this.out = out;
        buf = new char[size];
    }

    private void open() throws IOException { if (out == null) throw new IOException("Stream closed"); }
    /** For PrintWriter: the text goes on, and the writer is not flushed. */
    void flushBuffer() throws IOException {
        synchronized (lock) {
            open();
            if (count > 0) {
                out.write(buf, 0, count);
                count = 0;
            }
        }
    }
    @Override public void write(int c) throws IOException {
        synchronized (lock) {
            open();
            if (count >= buf.length) flushBuffer();
            buf[count++] = (char) c;
        }
    }
    @Override public void write(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            if (off < 0 || len < 0 || len > c.length - off) Objects.checkFromIndexSize(off, len, c.length);
            if (len == 0) return;
            if (len >= buf.length) {
                // Large pieces need no way through the buffer.
                flushBuffer();
                out.write(c, off, len);
                return;
            }
            int n = Math.min(buf.length - count, len);
            System.arraycopy(c, off, buf, count, n);
            count += n;
            if (count >= buf.length) flushBuffer();
            if (n < len) {
                System.arraycopy(c, off + n, buf, 0, len - n);
                count = len - n;
            }
        }
    }
    /** A negative `len` writes nothing: that is documented. */
    @Override public void write(String s, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            for (int end = off + len; off < end;) {
                int n = buf.length - count;
                if (n > end - off) n = end - off;
                s.getChars(off, off + n, buf, count);
                off += n;
                count += n;
                if (count >= buf.length) flushBuffer();
            }
        }
    }
    public void newLine() throws IOException { write("\n"); }
    @Override public void flush() throws IOException {
        synchronized (lock) {
            flushBuffer();
            out.flush();
        }
    }
    @Override public void close() throws IOException {
        synchronized (lock) {
            if (out == null) return;
            // An error of the first one is what counts, but both are done.
            try (Writer w = out) { flushBuffer(); } finally {
                out = null;
                buf = null;
            }
        }
    }
}
