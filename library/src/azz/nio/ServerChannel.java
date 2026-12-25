package azz.nio;

import android.system.ErrnoException;
import azz.Net;
import azz.Sock;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketOption;
import java.nio.channels.AlreadyBoundException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.NotYetBoundException;
import java.nio.channels.SelectionKey;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.util.Set;

/** A TCP server as a channel. */
final class ServerChannel extends ServerSocketChannel implements Polled {
    private final Sock s = new Sock(Sock.SERVER);
    private final Object accepting = new Object();
    private ServerSocket view;

    ServerChannel(SelectorProvider p) throws IOException { super(p); s.fd(); }

    @Override public FileDescriptor file() { return s.file(); }
    @Override public int events(int ops) { return s.bound && ops != 0 ? Flow.IN : 0; }
    @Override public int ready(int events) { return SelectionKey.OP_ACCEPT; }
    private void changed() { for (SelectionKey k : keys$()) ((Poller.Key) k).changed(); }

    private void live() throws ClosedChannelException { if (!isOpen()) throw new ClosedChannelException(); }
    @Override public ServerSocketChannel bind(SocketAddress to, int backlog) throws IOException {
        live();
        if (s.bound) throw new AlreadyBoundException();
        try { s.listen(to == null ? new InetSocketAddress(0) : Flow.check(to), backlog); } catch (ErrnoException e) { throw Flow.error(e); }
        listening();
        return this;
    }
    private void listening() throws IOException { s.address = s.local().getAddress(); changed(); }
    @Override public SocketChannel accept() throws IOException { return accept(0); }
    private SocketChannel accept(int ms) throws IOException {
        synchronized (accepting) {
            live();
            if (!s.bound) throw new NotYetBoundException();
            boolean wait = Flow.begin(this);
            FileDescriptor f = null;
            try { while (isOpen() && (f = Net.accept(s.file(), -1)) == null && wait) Flow.await(this, s.file(), Flow.IN, ms, "Accept timed out"); }
            catch (ErrnoException e) { throw Flow.error(e); }
            finally { Flow.end(this, wait, f != null); }
            return f == null ? null : new TcpChannel(provider(), new Sock(f));
        }
    }

    @Override protected void implCloseSelectableChannel() { s.close(); }
    @Override protected void implConfigureBlocking(boolean on) { }
    @Override public SocketAddress getLocalAddress() throws IOException { live(); return s.bound ? s.local() : null; }
    @Override public <T> ServerSocketChannel setOption(SocketOption<T> o, T value) throws IOException { live(); s.set(o, value); return this; }
    @Override public <T> T getOption(SocketOption<T> o) throws IOException { live(); return s.get(o); }
    @Override public Set<SocketOption<?>> supportedOptions() { return s.options(); }
    @Override public ServerSocket socket() { synchronized (s) { if (view == null) view = new View(this); return view; } }
    @Override public String toString() {
        String a = "unbound";
        try { if (s.bound) a = getLocalAddress().toString(); } catch (IOException e) { a = "closed"; }
        return "sun.nio.ch.ServerSocketChannelImpl[" + (isOpen() ? a : "closed") + "]";
    }

    /** The same server as a java.net.ServerSocket. */
    private static final class View extends ServerSocket {
        private final ServerChannel c;
        View(ServerChannel c) { super(c.s); this.c = c; }
        @Override public void bind(SocketAddress to, int backlog) throws IOException { super.bind(to, backlog); c.listening(); }
        /** Without waiting this works if somebody has called already. */
        @Override public Socket accept() throws IOException {
            SocketChannel x = c.accept(getSoTimeout());
            if (x == null) throw new IllegalBlockingModeException();
            return x.socket();
        }
        @Override public ServerSocketChannel getChannel() { return c; }
        @Override public void close() throws IOException { c.close(); }
    }
}
