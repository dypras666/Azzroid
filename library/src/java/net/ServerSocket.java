package java.net;

import android.system.ErrnoException;
import azz.Net;
import azz.Sock;
import java.io.Closeable;
import java.io.IOException;
import java.util.Set;

/** Waits for others to connect. */
public class ServerSocket implements Closeable {
    private final Sock s;
    private int timeout;

    public ServerSocket() throws IOException { this(new Sock(Sock.SERVER)); }
    /** The same socket as that of a channel. */
    protected ServerSocket(Sock s) { this.s = s; }
    public ServerSocket(int port) throws IOException { this(port, 50, null); }
    public ServerSocket(int port, int backlog) throws IOException { this(port, backlog, null); }
    public ServerSocket(int port, int backlog, InetAddress address) throws IOException {
        this(new Sock(Sock.SERVER));
        if (port < 0 || port > 65535) throw new IllegalArgumentException("Port value out of range: " + port);
        try { bind(new InetSocketAddress(address, port), backlog); } catch (IOException | SecurityException e) { close(); throw e; }
    }

    public void bind(SocketAddress to) throws IOException { bind(to, 50); }
    public void bind(SocketAddress to, int backlog) throws IOException {
        if (isClosed()) throw new SocketException("Socket is closed");
        if (isBound()) throw new SocketException("Already bound");
        if (to == null) to = new InetSocketAddress(0);
        if (!(to instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress a = (InetSocketAddress) to;
        if (a.isUnresolved()) throw new SocketException("Unresolved address");
        try { s.listen(a, backlog); } catch (ErrnoException e) { throw Socket.because(new BindException(e.getMessage()), e); }
    }
    public Socket accept() throws IOException {
        if (isClosed()) throw new SocketException("Socket is closed");
        if (!isBound()) throw new SocketException("Socket is not bound yet");
        Socket c = new Socket();
        implAccept(c);
        return c;
    }
    protected final void implAccept(Socket c) throws IOException { try { c.take(Net.accept(s.fd(), timeout)); } catch (ErrnoException e) { throw e.rethrowAsSocketException(); } }

    @Override public void close() throws IOException { s.close(); }
    public boolean isBound() { return s.bound; }
    public boolean isClosed() { return s.closed; }
    public InetAddress getInetAddress() { return isBound() ? s.address : null; }
    public int getLocalPort() { return s.localPort(); }
    public SocketAddress getLocalSocketAddress() { return isBound() ? new InetSocketAddress(s.address, Math.max(getLocalPort(), 0)) : null; }
    public java.nio.channels.ServerSocketChannel getChannel() { return null; }

    public void setSoTimeout(int ms) throws SocketException { if (isClosed()) throw new SocketException("Socket is closed"); if (ms < 0) throw new IllegalArgumentException("timeout < 0"); timeout = ms; }
    public int getSoTimeout() throws IOException { if (isClosed()) throw new SocketException("Socket is closed"); return timeout; }
    public void setReuseAddress(boolean on) throws SocketException { Net.setOption(s.fd(), SocketOptions.SO_REUSEADDR, on ? 1 : 0); }
    public boolean getReuseAddress() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_REUSEADDR) != 0; }
    public void setReceiveBufferSize(int n) throws SocketException { if (n <= 0) throw new IllegalArgumentException("negative receive size"); Net.setOption(s.fd(), SocketOptions.SO_RCVBUF, n); }
    public int getReceiveBufferSize() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_RCVBUF); }
    public <T> ServerSocket setOption(SocketOption<T> o, T value) throws IOException { s.set(o, value); return this; }
    public <T> T getOption(SocketOption<T> o) throws IOException { return s.get(o); }
    public Set<SocketOption<?>> supportedOptions() { return s.options(); }
    public void setPerformancePreferences(int connectionTime, int latency, int bandwidth) { }
    @Override public String toString() { return isBound() ? "ServerSocket[addr=" + getInetAddress() + ",localport=" + getLocalPort() + "]" : "ServerSocket[unbound]"; }
}
