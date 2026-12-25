package azz.http;

import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.Proxy;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import javax.net.ssl.SSLSession;

/** A connection to a server. It carries one request after the other and rests in the pool meanwhile. */
final class Link {
    /** What has to be the same for a connection to be used again. */
    static final class Key {
        final Site site;
        final Proxy proxy;
        final Object factory, verifier;
        Key(Site site, Proxy proxy, Object factory, Object verifier) { this.site = site; this.proxy = proxy; this.factory = factory; this.verifier = verifier; }
        boolean same(Key k) { return site.same(k.site) && proxy.equals(k.proxy) && factory == k.factory && verifier == k.verifier; }
    }

    final Key key;
    final SSLSession session;
    final Source source;
    final Sink sink;
    /** The connection itself, and what is encrypted inside it (or the same). */
    final Socket tcp;
    private final Socket socket;
    private HttpConnection user;
    private boolean lasting;
    /** Has it served before? Then the server may have hung up in the meantime. */
    boolean used;
    long since;

    Link(Key key, Socket tcp, Socket socket, SSLSession session) throws IOException {
        this.key = key;
        this.tcp = tcp;
        this.socket = socket;
        this.session = session;
        source = new Source(socket.getInputStream());
        sink = new Sink(socket.getOutputStream());
    }

    /** For one request. The connection is good for another one afterwards if `lasts` says so. */
    void begin(HttpConnection by, int timeout) throws SocketException { synchronized (this) { user = by; } lasting = false; socket.setSoTimeout(timeout); }
    void lasts(boolean on) { lasting = on; }
    boolean lasting() { return lasting; }
    boolean patience(int ms) { try { socket.setSoTimeout(ms); return true; } catch (SocketException e) { return false; } }

    /** The answer has been read, or it never will be. */
    void done(boolean whole) {
        HttpConnection by;
        synchronized (this) { by = user; user = null; }
        // Two threads may come to the end together: one of them reads it, the other one closes it.
        if (by == null) return;
        // Whoever used it cannot cut it off any more, because it may soon belong to somebody else.
        boolean cut = by.release(tcp);
        used = true;
        if (whole && lasting && !cut && source.empty()) Pool.put(this); else close();
    }
    void close() { close(socket); close(tcp); }
    static void close(Socket s) { try { s.close(); } catch (IOException | RuntimeException e) { } }

    /** Is the server still there, and quiet? Nothing is waited for. */
    boolean alive() {
        try {
            FileDescriptor f = tcp.getFileDescriptor$();
            if (Net.available(f) == 0) return Net.read(f, new byte[1], 0, 1, -1) == 0;
            // Without encryption nothing may come before the next request. With it, there may be news that concern only the encryption.
            if (socket == tcp) return false;
            socket.setSoTimeout(1);
            socket.getInputStream().read();
            return false;
        } catch (SocketTimeoutException e) { return true; } catch (IOException e) { return false; }
    }
}
