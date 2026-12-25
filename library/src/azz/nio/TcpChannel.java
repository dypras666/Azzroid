package azz.nio;

import android.system.ErrnoException;
import azz.Net;
import azz.Sock;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.ConnectionPendingException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.NoConnectionPendingException;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.util.Set;

/** A TCP connection as a channel. */
final class TcpChannel extends SocketChannel implements Polled {
    private final Sock s;
    private final Flow flow;
    /** Only one thread at a time connects. */
    private final Object connecting = new Object();
    private boolean pending;
    private Socket view;

    TcpChannel(SelectorProvider p, Sock s) throws IOException { super(p); this.s = s; flow = new Flow(this, s.fd()); }

    // ---- for a selector ----

    @Override public FileDescriptor file() { return s.file(); }
    /** Before it connects there is nothing to wait for. Reading and writing have the same numbers for `poll`. */
    @Override public int events(int ops) { return pending ? (ops & SelectionKey.OP_CONNECT) != 0 ? Flow.OUT : 0 : s.connected ? ops & (Flow.IN | Flow.OUT) : 0; }
    @Override public int ready(int events) { return pending ? SelectionKey.OP_CONNECT : events; }
    private void changed() { for (SelectionKey k : keys$()) ((Poller.Key) k).changed(); }

    // ---- connecting ----

    private void live() throws ClosedChannelException { if (!isOpen()) throw new ClosedChannelException(); }
    @Override public SocketChannel bind(SocketAddress to) throws IOException {
        live();
        if (pending) throw new ConnectionPendingException();
        if (s.bound) throw new AlreadyBoundException();
        try { s.bind(to == null ? new InetSocketAddress(0) : Flow.check(to)); } catch (ErrnoException e) { throw Flow.error(e); }
        return this;
    }
    @Override public boolean connect(SocketAddress to) throws IOException { return connect(to, 0); }
    private boolean connect(SocketAddress to, int ms) throws IOException {
        InetSocketAddress a = Flow.check(to);
        synchronized (connecting) {
            live();
            if (s.connected) throw new AlreadyConnectedException();
            if (pending) throw new ConnectionPendingException();
            return arrive(a, ms);
        }
    }
    @Override public boolean finishConnect() throws IOException {
        synchronized (connecting) {
            live();
            if (s.connected) return true;
            if (!pending) throw new NoConnectionPendingException();
            return arrive(null, 0);
        }
    }
    /** Connect, or with null see what has become of it. If it fails, the channel is closed. Without waiting it never ends at once, as an app may expect OP_CONNECT. */
    private boolean arrive(InetSocketAddress to, int ms) throws IOException {
        boolean wait = Flow.begin(this), done = false;
        try {
            try {
                if (to != null && isOpen()) {
                    s.address = to.getAddress();
                    s.port = to.getPort();
                    done = Net.connect(s.file(), s.address.getAddress(), Sock.scope(s.address), s.port, -1);
                    s.bound = pending = true;
                    if (!done) changed();
                }
                while (!done && isOpen() && (wait || to == null) && !(done = Net.finish(s.file(), -1)) && wait) Flow.await(this, s.file(), Flow.OUT, ms, null);
            } finally { Flow.end(this, wait, done); }
        } catch (ErrnoException e) { close(); throw Flow.error(e); } catch (IOException e) { close(); throw e; }
        if (done) { s.connected = true; pending = false; changed(); }
        return done;
    }
    @Override public boolean isConnected() { return s.connected && isOpen(); }
    @Override public boolean isConnectionPending() { return pending && isOpen(); }

    // ---- reading and writing ----

    private void connected() throws IOException { live(); if (!s.connected) throw new NotYetConnectedException(); }
    /** False if reading is over. */
    private boolean readable() throws IOException { connected(); return !s.inputShut; }
    private void writable() throws IOException { connected(); if (s.outputShut) throw new ClosedChannelException(); }
    @Override public int read(ByteBuffer b) throws IOException { if (b == null) throw new NullPointerException(); return readable() ? flow.read(b) : -1; }
    @Override public long read(ByteBuffer[] b, int at, int n) throws IOException { Flow.remaining(b, at, n, true); return readable() ? flow.read(b, at, n) : -1; }
    @Override public int write(ByteBuffer b) throws IOException { if (b == null) throw new NullPointerException(); writable(); return flow.write(b); }
    @Override public long write(ByteBuffer[] b, int at, int n) throws IOException { Flow.remaining(b, at, n, false); writable(); return flow.write(b, at, n); }
    @Override public SocketChannel shutdownInput() throws IOException { connected(); if (!s.inputShut) { s.inputShut = true; Net.shutdown(s.file(), false); } return this; }
    @Override public SocketChannel shutdownOutput() throws IOException { connected(); if (!s.outputShut) { s.outputShut = true; Net.shutdown(s.file(), true); } return this; }

    // ---- the rest ----

    @Override protected void implCloseSelectableChannel() { s.close(); }
    @Override protected void implConfigureBlocking(boolean on) { }
    @Override public SocketAddress getRemoteAddress() throws IOException { live(); return s.address == null ? null : new InetSocketAddress(s.address, s.port); }
    @Override public SocketAddress getLocalAddress() throws IOException { live(); return s.bound ? s.local() : null; }
    @Override public <T> SocketChannel setOption(SocketOption<T> o, T value) throws IOException { live(); s.set(o, value); return this; }
    @Override public <T> T getOption(SocketOption<T> o) throws IOException { live(); return s.get(o); }
    @Override public Set<SocketOption<?>> supportedOptions() { return s.options(); }
    @Override public Socket socket() { synchronized (connecting) { if (view == null) view = new View(this); return view; } }
    @Override public String toString() {
        StringBuilder b = new StringBuilder("java.nio.channels.SocketChannel[");
        if (!isOpen()) return b.append("closed]").toString();
        b.append(s.connected ? "connected" : pending ? "connection-pending" : "unconnected");
        if (s.inputShut) b.append(" ishut");
        if (s.outputShut) b.append(" oshut");
        try { if (s.bound) b.append(" local=").append(s.local()); } catch (IOException e) { }
        if (s.address != null) b.append(" remote=").append(new InetSocketAddress(s.address, s.port));
        return b.append("]").toString();
    }

    /** The same connection as a java.net.Socket. Reading and writing with that need the blocking mode. */
    private static final class View extends Socket {
        private final TcpChannel c;
        private final InputStream in = new InputStream() {
            @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
            @Override public int read(byte[] b, int from, int n) throws IOException { blocking(); return c.readable() ? c.flow.read(b, from, n, getSoTimeout()) : -1; }
            @Override public int available() throws IOException { return c.readable() ? Net.available(c.file()) : 0; }
            @Override public void close() throws IOException { c.close(); }
        };
        private final OutputStream out = new OutputStream() {
            @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
            @Override public void write(byte[] b, int from, int n) throws IOException { blocking(); c.writable(); c.flow.write(b, from, n); }
            @Override public void close() throws IOException { c.close(); }
        };

        View(TcpChannel c) { super(c.s); this.c = c; }
        private void blocking() { if (!c.isBlocking()) throw new IllegalBlockingModeException(); }
        @Override public void connect(SocketAddress to, int timeout) throws IOException {
            if (to == null) throw new IllegalArgumentException("connect: The address can't be null");
            if (timeout < 0) throw new IllegalArgumentException("connect: timeout can't be negative");
            blocking();
            c.connect(to, timeout);
        }
        @Override public InputStream getInputStream() throws IOException { super.getInputStream(); return in; }
        @Override public OutputStream getOutputStream() throws IOException { super.getOutputStream(); return out; }
        @Override public SocketChannel getChannel() { return c; }
        @Override public void close() throws IOException { c.close(); }
    }
}
