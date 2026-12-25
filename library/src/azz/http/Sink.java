package azz.http;

import java.io.IOException;
import java.io.OutputStream;

/** What goes to a connection: small pieces are collected, so that a request is one packet if it can be. */
final class Sink {
    private final OutputStream stream;
    private final byte[] buf = new byte[8192];
    private int n;
    Sink(OutputStream s) { stream = s; }

    void write(byte[] b, int from, int count) throws IOException {
        Source.go();
        if (count > buf.length - n) { flush(); if (count >= buf.length) { stream.write(b, from, count); return; } }
        System.arraycopy(b, from, buf, n, count);
        n += count;
    }
    void write(byte[] b) throws IOException { write(b, 0, b.length); }
    void flush() throws IOException { Source.go(); int k = n; n = 0; if (k > 0) stream.write(buf, 0, k); stream.flush(); }
}
