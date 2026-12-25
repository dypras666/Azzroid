package azz.http;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ProtocolException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/** What comes from a connection, with a buffer of its own: heads are read line by line, bodies as they come. */
final class Source {
    private static final int HEAD = 256 << 10;
    private final InputStream stream;
    private final byte[] buf = new byte[8192];
    private int at, end;
    /** How many bytes the lines of this head may still have. */
    private int room;
    /** Has anything come since the last request? */
    boolean heard;

    Source(InputStream s) { stream = s; }

    /** As on Android, a thread that was interrupted reads and writes no more. */
    static void go() throws InterruptedIOException { if (Thread.interrupted()) throw new InterruptedIOException("thread interrupted"); }
    private int receive(byte[] b, int from, int n) throws IOException {
        go();
        try {
            int k = stream.read(b, from, n);
            if (k > 0) heard = true;
            return k;
        } catch (SocketTimeoutException e) { SocketTimeoutException t = new SocketTimeoutException("timeout"); t.initCause(e); throw t; }
    }
    private boolean fill() throws IOException { at = 0; end = Math.max(receive(buf, 0, buf.length), 0); return end > 0; }

    /** As much as there is, but at least one byte; -1 at the end. */
    int read(byte[] b, int from, int n) throws IOException {
        if (at == end) { if (n >= buf.length) return receive(b, from, n); if (!fill()) return -1; }
        n = Math.min(n, end - at);
        System.arraycopy(buf, at, b, from, n);
        at += n;
        return n;
    }
    int available() throws IOException { return at < end ? end - at : stream.available(); }
    /** Nothing is left of what has come. */
    boolean empty() { return at == end; }

    void head() { room = HEAD; heard = false; }
    /** The next line without its end. */
    String line() throws IOException {
        ByteArrayOutputStream part = null;
        while (true) {
            if (at == end && !fill()) throw new EOFException("\\n not found");
            int from = at, i = from;
            while (i < end && buf[i] != '\n') i++;
            if ((room -= i - from + 1) < 0) throw new ProtocolException("The head of the answer is longer than " + HEAD + " bytes");
            at = i < end ? i + 1 : end;
            if (i < end && part == null) return text(buf, from, i - from);
            if (part == null) part = new ByteArrayOutputStream(1024);
            part.write(buf, from, i - from);
            if (i < end) return text(part.toByteArray(), 0, part.size());
        }
    }
    private static String text(byte[] b, int from, int n) { if (n > 0 && b[from + n - 1] == '\r') n--; return new String(b, from, n, StandardCharsets.UTF_8); }
}
