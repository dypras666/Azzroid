package azz.http;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProtocolException;

/** The body of an answer. It ends where the server has said, and then the connection is free for the next request. */
abstract class Body extends InputStream {
    /** So much is read and thrown away, so that the connection can be used again when the app closes the stream early. */
    private static final int REST = 128 << 10, REST_MS = 100;
    final Source source;
    private Link link;
    private IOException failure;
    private boolean closed;
    private volatile boolean busy;

    Body(Link link) { this.link = link; source = link.source; }

    /** At least one byte, or -1 after the last one. */
    abstract int some(byte[] b, int from, int n) throws IOException;
    /** How many bytes can follow at most, or -1. */
    abstract long left();
    /** The last byte has been read, and it is known. */
    abstract boolean over();

    @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        if ((from | n) < 0 || n > b.length - from) throw new ArrayIndexOutOfBoundsException("size=" + b.length + " offset=" + from + " byteCount=" + n);
        if (closed) throw new IOException("closed");
        if (failure != null) throw failure;
        if (n == 0) return 0;
        if (link == null) return -1;
        busy = true;
        try {
            int k = some(b, from, n);
            if (k < 0 || over()) end(true);
            return k;
        } catch (IOException e) { failure = e; end(false); throw e; } finally { busy = false; }
    }
    @Override public int available() throws IOException {
        if (closed) throw new IOException("closed");
        if (link == null || failure != null) return 0;
        long left = left();
        int n = source.available();
        return left < 0 ? n : (int) Math.min(n, left);
    }
    private void end(boolean whole) {
        Link l = link;
        link = null;
        if (l != null) l.done(whole);
    }
    /** If another thread is reading, its read ends with an exception. */
    @Override public void close() {
        if (closed) return;
        closed = true;
        if (link != null) end(!busy && link.lasting() && left() <= REST && rest());
    }
    private boolean rest() {
        byte[] b = new byte[4096];
        long until = System.nanoTime() + REST_MS * 1000000L;
        try {
            for (int all = 0; all <= REST; ) {
                int ms = (int) ((until - System.nanoTime()) / 1000000);
                if (ms <= 0 || !link.patience(ms)) return false;
                int k = some(b, 0, b.length);
                if (k < 0 || over()) return true;
                all += k;
            }
        } catch (IOException e) { }
        return false;
    }
    boolean ended() { return link == null; }
    /** For what stands around this stream and knows that the app needs no more. */
    void finish() { if (link != null && !closed) try { if (read() < 0) return; } catch (IOException e) { } close(); }

    /** Content-Length says how much it is. */
    static final class Fixed extends Body {
        private long left;
        Fixed(Link l, long n) { super(l); left = n; if (n == 0) ((Body) this).end(true); }
        @Override int some(byte[] b, int from, int n) throws IOException {
            int k = source.read(b, from, (int) Math.min(n, left));
            if (k < 0) throw new ProtocolException("unexpected end of stream");
            left -= k;
            return k;
        }
        @Override long left() { return left; }
        @Override boolean over() { return left == 0; }
    }

    /** It ends when the connection does. */
    static final class Rest extends Body {
        Rest(Link l) { super(l); }
        @Override int some(byte[] b, int from, int n) throws IOException { return source.read(b, from, n); }
        @Override long left() { return -1; }
        @Override boolean over() { return false; }
    }

    /** In pieces, each with its length in front. */
    static final class Chunked extends Body {
        private long left;
        private boolean first = true, last;
        Chunked(Link l) { super(l); }
        @Override int some(byte[] b, int from, int n) throws IOException {
            if (left == 0) { next(); if (last) return -1; }
            int k = source.read(b, from, (int) Math.min(n, left));
            if (k < 0) throw new ProtocolException("unexpected end of stream");
            left -= k;
            return k;
        }
        private void next() throws IOException {
            String s;
            try {
                source.head();
                if (!first && !source.line().isEmpty()) throw new ProtocolException("expected the end of a chunk");
                first = false;
                s = source.line().trim();
                int i = 0;
                for (int d; (d = Escapes.hex(s, i)) >= 0; i++) { if (left >> 59 != 0) throw new ProtocolException("Number too large: " + s); left = left << 4 | d; }
                if (i == 0 || i < s.length() && s.charAt(i) != ';' && s.charAt(i) > ' ') throw new ProtocolException("expected chunk size and optional extensions but was \"" + s + "\"");
                if (left > 0) return;
                last = true;
                // What may follow are more headers, which nobody asks for.
                while (!source.line().isEmpty()) { }
            } catch (java.io.EOFException e) { ProtocolException p = new ProtocolException("unexpected end of stream"); p.initCause(e); throw p; }
        }
        @Override long left() { return left; }
        @Override boolean over() { return last; }
    }
}
