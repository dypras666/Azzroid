package azz.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ProtocolException;
import java.nio.charset.StandardCharsets;

/** The body of a request, which the app writes. */
abstract class Upload extends OutputStream {
    private boolean closed;
    abstract void put(byte[] b, int from, int n) throws IOException;
    /** Everything is written. */
    void end() throws IOException { }
    /** Bytes that the app has written cannot be sent a second time. */
    abstract boolean lost();

    @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
    @Override public void write(byte[] b, int from, int n) throws IOException {
        if ((from | n) < 0 || n > b.length - from) throw new ArrayIndexOutOfBoundsException("size=" + b.length + " offset=" + from + " byteCount=" + n);
        if (closed) throw new IOException("closed");
        if (n > 0) put(b, from, n);
    }
    @Override public void close() throws IOException { if (closed) return; closed = true; end(); }

    /** Kept until the app asks for the answer. Then its length is known, and it can be sent again. */
    static final class Kept extends Upload {
        private final ByteArrayOutputStream all = new ByteArrayOutputStream(512);
        /** The Content-Length that the app has set itself, or -1. */
        private final long promised;
        Kept(long promised) { this.promised = promised; }
        @Override void put(byte[] b, int from, int n) throws IOException {
            if (promised >= 0 && all.size() + (long) n > promised) throw new ProtocolException("exceeded content-length limit of " + promised + " bytes");
            if (all.size() > Integer.MAX_VALUE - 1024 - n) throw new IOException("The body is too long to be kept: use setFixedLengthStreamingMode() or setChunkedStreamingMode()");
            all.write(b, from, n);
        }
        @Override void end() throws IOException { if (all.size() < promised) throw new ProtocolException("content-length promised " + promised + " bytes, but received " + all.size()); }
        @Override boolean lost() { return false; }
        int size() { return all.size(); }
        void send(Sink to) throws IOException { byte[] b = all.toByteArray(); to.write(b, 0, b.length); }
    }

    /** Goes out at once. Its length was said before. */
    static final class Fixed extends Upload {
        private final Sink sink;
        private final long all;
        private long left;
        Fixed(Sink s, long n) { sink = s; all = left = n; }
        @Override void put(byte[] b, int from, int n) throws IOException {
            if (n > left) throw new ProtocolException("expected " + left + " bytes but received " + n);
            left -= n;
            sink.write(b, from, n);
        }
        @Override public void flush() throws IOException { sink.flush(); }
        @Override void end() throws IOException { if (left > 0) throw new ProtocolException("unexpected end of stream"); sink.flush(); }
        @Override boolean lost() { return left < all; }
    }

    /** Goes out in pieces, each with its length in front. */
    static final class Chunked extends Upload {
        private final Sink sink;
        private final byte[] piece;
        private int n;
        private boolean any;
        Chunked(Sink s, int size) { sink = s; piece = new byte[Math.min(size, 1 << 20)]; }
        @Override void put(byte[] b, int from, int count) throws IOException {
            any = true;
            for (int k; count > 0; from += k, count -= k) {
                k = Math.min(count, piece.length - n);
                System.arraycopy(b, from, piece, n, k);
                if ((n += k) == piece.length) piece();
            }
        }
        private void piece() throws IOException {
            if (n == 0) return;
            sink.write((Integer.toHexString(n) + "\r\n").getBytes(StandardCharsets.US_ASCII));
            sink.write(piece, 0, n);
            sink.write(new byte[] {'\r', '\n'});
            n = 0;
        }
        @Override public void flush() throws IOException { piece(); sink.flush(); }
        @Override void end() throws IOException { piece(); sink.write(new byte[] {'0', '\r', '\n', '\r', '\n'}); sink.flush(); }
        @Override boolean lost() { return any; }
    }
}
