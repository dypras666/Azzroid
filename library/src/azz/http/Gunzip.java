package azz.http;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** The body without the compression that the app has not asked for itself. */
final class Gunzip extends InputStream {
    private final Body body;
    private InputStream plain;
    private IOException failure;
    private boolean closed, over;
    Gunzip(Body b) { body = b; over = b.ended(); }

    @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
    @Override public int read(byte[] b, int from, int n) throws IOException {
        if ((from | n) < 0 || n > b.length - from) throw new ArrayIndexOutOfBoundsException("size=" + b.length + " offset=" + from + " byteCount=" + n);
        if (closed) throw new IOException("closed");
        if (failure != null) throw failure;
        if (over) return -1;
        if (n == 0) return 0;
        try {
            // The head of the format is read with the first bytes, and not when the app only asks for the stream.
            if (plain == null) plain = new GZIPInputStream(body, 8192);
            int k = plain.read(b, from, n);
            // The compressed data knows its own end. What follows, at least the last chunk, has to be read before the connection is free.
            if (k < 0) { over = true; body.finish(); }
            return k;
        } catch (IOException e) { failure = e; body.close(); throw e; }
    }
    @Override public int available() throws IOException { if (closed) throw new IOException("closed"); return over || plain == null || failure != null ? 0 : plain.available(); }
    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        body.close();
        if (plain != null) plain.close();
    }
}
