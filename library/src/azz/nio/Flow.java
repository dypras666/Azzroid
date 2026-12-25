package azz.nio;

import android.system.ErrnoException;
import android.system.OsConstants;
import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.BindException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.ProtocolException;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.Channel;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.UnresolvedAddressException;
import java.nio.channels.UnsupportedAddressTypeException;

/** Moves bytes between buffers and a file, and waits if the channel is in blocking mode. Below is what everything that waits has in common. */
final class Flow {
    /** What `poll` is asked for. */
    static final int IN = 1, OUT = 4;
    /** So much is copied at once where the bytes cannot go straight to a buffer. */
    private static final int SOME = 65536;
    private final SelectableChannel c;
    private final FileDescriptor f;
    private final Object reading = new Object(), writing = new Object();

    Flow(SelectableChannel c, FileDescriptor f) { this.c = c; this.f = f; }

    /** How many bytes came: -1 at the end, and 0 if there are none and the channel does not wait. It waits `ms`, or with 0 for ever. */
    int read(byte[] b, int from, int n, int ms) throws IOException {
        if (n == 0) return 0;
        synchronized (reading) {
            boolean wait = begin(c);
            int k = 0;
            try { while (c.isOpen() && (k = Net.read(f, b, from, n, -1)) == 0 && wait) await(c, f, IN, ms, "Read timed out"); } finally { end(c, wait, k != 0); }
            return k;
        }
    }
    int read(ByteBuffer b) throws IOException {
        writable(b);
        int at = b.position();
        if (!b.hasArray()) {
            byte[] some = new byte[Math.min(b.remaining(), SOME)];
            int k = read(some, 0, some.length, 0);
            if (k > 0) b.put(some, 0, k);
            return k;
        }
        int k = read(b.array(), b.arrayOffset() + at, b.remaining(), 0);
        if (k > 0) b.position(at + k);
        return k;
    }
    long read(ByteBuffer[] b, int at, int n) throws IOException {
        byte[] some = new byte[(int) Math.min(remaining(b, at, n, true), SOME)];
        int k = read(some, 0, some.length, 0);
        if (k > 0) scatter(some, k, b, at);
        return k;
    }

    /** How many bytes were taken: all of them if the channel waits. */
    int write(byte[] b, int from, int n) throws IOException {
        synchronized (writing) {
            boolean wait = begin(c);
            int k = 0;
            try {
                while (k < n && c.isOpen()) {
                    int more = Net.write(f, b, from + k, n - k, -1);
                    k += more;
                    if (more > 0) continue;
                    if (!wait) break;
                    await(c, f, OUT, 0, null);
                }
            } catch (SocketException e) { if (c.isOpen()) throw e; } finally { end(c, wait, k > 0 || n == 0); }
            return k;
        }
    }
    int write(ByteBuffer b) throws IOException {
        int at = b.position(), n = b.remaining(), k = 0;
        if (b.hasArray()) { k = write(b.array(), b.arrayOffset() + at, n); b.position(at + k); return k; }
        synchronized (writing) {
            do {
                byte[] some = new byte[Math.min(n - k, SOME)];
                b.duplicate().get(some);
                int more = write(some, 0, some.length);
                k += more;
                b.position(at + k);
                if (more < some.length) break;
            } while (k < n);
        }
        return k;
    }
    long write(ByteBuffer[] b, int at, int n) throws IOException {
        long all = remaining(b, at, n, false), done = 0;
        synchronized (writing) {
            // Small pieces belong into one packet.
            if (n > 1 && all <= SOME) { byte[] some = gather(b, at, n, (int) all); int k = write(some, 0, some.length); taken(k, b, at); return k; }
            for (int i = at; i < at + n; i++) { int want = b[i].remaining(), k = write(b[i]); done += k; if (k < want) break; }
        }
        return done;
    }

    // ---- several buffers ----

    static void writable(ByteBuffer b) { if (b.isReadOnly()) throw new IllegalArgumentException("Read-only buffer"); }
    static long remaining(ByteBuffer[] b, int at, int n, boolean write) {
        if (at < 0 || n < 0 || at > b.length - n) throw new IndexOutOfBoundsException("Range [" + at + ", " + at + " + " + n + ") out of bounds for length " + b.length);
        long sum = 0;
        for (int i = at; i < at + n; i++) { if (write) writable(b[i]); sum += b[i].remaining(); }
        return sum;
    }
    /** The first `size` bytes of all of them together. The buffers stay as they are. */
    static byte[] gather(ByteBuffer[] b, int at, int n, int size) {
        byte[] all = new byte[size];
        for (int i = at, k = 0; i < at + n && k < size; i++) { int m = Math.min(b[i].remaining(), size - k); b[i].duplicate().get(all, k, m); k += m; }
        return all;
    }
    /** So many of their bytes have been used. */
    static void taken(long k, ByteBuffer[] b, int at) { for (; k > 0; at++) { int m = (int) Math.min(k, b[at].remaining()); b[at].position(b[at].position() + m); k -= m; } }
    static void scatter(byte[] from, int n, ByteBuffer[] b, int at) { for (int k = 0; k < n; at++) { int m = Math.min(b[at].remaining(), n - k); b[at].put(from, k, m); k += m; } }

    // ---- waiting ----

    /** Goes before something that may wait, and says if it does so. An interrupted thread closes the channel instead. */
    static boolean begin(SelectableChannel c) { boolean wait = c.isBlocking(); if (wait) interrupted(c); return wait; }
    /** Goes after it: if it has not come to its end, and the channel has been closed, then that is why. */
    static void end(Channel c, boolean wait, boolean done) throws AsynchronousCloseException {
        if (wait && interrupted(c)) throw new ClosedByInterruptException();
        if (!done && !c.isOpen()) throw new AsynchronousCloseException();
    }
    private static boolean interrupted(Channel c) {
        if (!Thread.currentThread().isInterrupted()) return false;
        try { c.close(); } catch (IOException e) { }
        return true;
    }
    /** Wait until there is news of the file or the channel is closed, also by an interrupt. SocketTimeoutException after `ms`, if that is not 0. */
    static void await(Channel c, FileDescriptor f, int events, int ms, String late) throws IOException {
        if (Net.await(f, events, ms) == 0 && !interrupted(c)) throw new SocketTimeoutException(late);
    }

    // ---- addresses and errors ----

    static InetSocketAddress check(SocketAddress a) {
        if (a == null) throw new NullPointerException();
        if (!(a instanceof InetSocketAddress)) throw new UnsupportedAddressTypeException();
        if (((InetSocketAddress) a).isUnresolved()) throw new UnresolvedAddressException();
        return (InetSocketAddress) a;
    }
    static SocketException error(ErrnoException e) throws IOException {
        int n = e.errno;
        String m = Net.error(n, false);
        if (n == OsConstants.EPROTO) throw new ProtocolException(m);
        SocketException x = n == OsConstants.ECONNREFUSED || n == OsConstants.ETIMEDOUT || n == OsConstants.ENOTCONN ? new ConnectException(m)
            : n == OsConstants.EHOSTUNREACH ? new NoRouteToHostException(m)
            : n == OsConstants.EADDRINUSE || n == OsConstants.EADDRNOTAVAIL || n == OsConstants.EACCES || n == OsConstants.EPERM ? new BindException(m) : new SocketException(m);
        x.initCause(e);
        return x;
    }
}
