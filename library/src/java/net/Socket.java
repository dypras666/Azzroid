package java.net;

import android.system.ErrnoException;
import android.system.OsConstants;
import azz.Net;
import azz.Sock;
import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Set;

/** A TCP connection. */
public class Socket implements Closeable {
    private Sock s = new Sock(Sock.STREAM);
    private int timeout;
    private final Proxy proxy;
    private InputStream in;
    private OutputStream out;

    public Socket() { proxy = null; }
    public Socket(Proxy proxy) {
        if (proxy == null) throw new IllegalArgumentException("Invalid Proxy");
        if (proxy.type() == Proxy.Type.HTTP) throw new IllegalArgumentException("Invalid Proxy");
        this.proxy = proxy.type() == Proxy.Type.DIRECT ? null : proxy;
    }
    public Socket(String host, int port) throws UnknownHostException, IOException { this(InetAddress.getAllByName(host), port, null, 0); }
    public Socket(InetAddress address, int port) throws IOException { this(one(address), port, null, 0); }
    public Socket(String host, int port, InetAddress local, int localPort) throws IOException { this(InetAddress.getAllByName(host), port, new InetSocketAddress(local, localPort), 0); }
    public Socket(InetAddress address, int port, InetAddress local, int localPort) throws IOException { this(one(address), port, new InetSocketAddress(local, localPort), 0); }
    private static InetAddress[] one(InetAddress a) { if (a == null) throw new NullPointerException("address == null"); return new InetAddress[] {a}; }
    /** Try one address after the other, as Android does. */
    private Socket(InetAddress[] all, int port, SocketAddress local, int unused) throws IOException {
        proxy = null;
        if (port < 0 || port > 65535) throw new IllegalArgumentException("port out of range:" + port);
        IOException last = null;
        for (InetAddress a : all) {
            try {
                if (local != null) bind(local);
                connect(new InetSocketAddress(a, port));
                return;
            } catch (IOException e) { last = e; s.close(); s = new Sock(Sock.STREAM); }
        }
        s.close();
        throw last;
    }
    /** The same socket as that of a channel. */
    protected Socket(Sock s) { proxy = null; this.s = s; }
    /** Become what a server has accepted. */
    void take(FileDescriptor fd) throws SocketException { s = new Sock(fd); }

    public void bind(SocketAddress to) throws IOException {
        if (s.closed) throw new SocketException("Socket is closed");
        if (s.bound) throw new SocketException("Already bound");
        if (to != null && !(to instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress a = (InetSocketAddress) to;
        if (a != null && a.isUnresolved()) throw new SocketException("Unresolved address");
        try { s.bind(a == null ? new InetSocketAddress(0) : a); } catch (ErrnoException e) { throw because(new BindException(e.getMessage()), e); }
    }
    public void connect(SocketAddress to) throws IOException { connect(to, 0); }
    public void connect(SocketAddress to, int timeout) throws IOException {
        if (to == null) throw new IllegalArgumentException("connect: The address can't be null");
        if (timeout < 0) throw new IllegalArgumentException("connect: timeout can't be negative");
        if (s.closed) throw new SocketException("Socket is closed");
        if (s.connected) throw new SocketException("already connected");
        if (!(to instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetSocketAddress a = (InetSocketAddress) to;
        if (proxy == null) { direct(a, timeout); return; }
        try { Socks.connect(this, (InetSocketAddress) proxy.address(), a, timeout); } catch (IOException e) { s.close(); throw e; }
        s.address = a.getAddress() == null ? InetAddress.getByAddress(a.getHostString(), new byte[4]) : a.getAddress();
        s.port = a.getPort();
    }
    /** If this fails the socket is closed, but not by a method that a subclass may have made its own. */
    void direct(InetSocketAddress a, int timeout) throws IOException {
        if (a.isUnresolved()) throw new UnknownHostException(a.getHostString());
        s.address = a.getAddress();
        s.port = a.getPort();
        try { Net.connect(s.fd(), s.address.bytes, s.address.scope(), s.port, timeout); s.connected = s.bound = true; }
        catch (SocketTimeoutException e) { String m = failed() + " after " + timeout + "ms"; s.close(); throw new SocketTimeoutException(m); }
        catch (ErrnoException e) {
            String m = failed() + (timeout > 0 ? " after " + timeout + "ms" : "") + ": " + (timeout > 0 ? e.getMessage().replace("connect failed", "isConnected failed") : e.getMessage());
            s.close();
            if (e.errno == OsConstants.EHOSTUNREACH) throw new NoRouteToHostException("Host unreachable");
            if (e.errno == OsConstants.EADDRNOTAVAIL) throw new NoRouteToHostException("Address not available");
            throw because(new ConnectException(m), e);
        }
    }
    private String failed() {
        String m = "failed to connect to " + s.address + " (port " + s.port + ")";
        try { InetSocketAddress a = s.local(); return m + " from " + a.getAddress() + " (port " + a.getPort() + ")"; } catch (IOException e) { return m; }
    }
    static <T extends Throwable> T because(T t, Throwable cause) { t.initCause(cause); return t; }

    public InputStream getInputStream() throws IOException { open(); if (isInputShutdown()) throw new SocketException("Socket input is shutdown"); if (in == null) in = new In(this); return in; }
    public OutputStream getOutputStream() throws IOException { open(); if (isOutputShutdown()) throw new SocketException("Socket output is shutdown"); if (out == null) out = new Out(this); return out; }
    private void open() throws SocketException { if (isClosed()) throw new SocketException("Socket is closed"); if (!isConnected()) throw new SocketException("Socket is not connected"); }

    private static final class In extends InputStream {
        private final Socket of;
        private boolean end;
        /** Why nothing comes any more. The system says so only once. */
        private String broken;
        In(Socket of) { this.of = of; }
        private boolean end() throws SocketException { if (of.s.closed) throw new SocketException("Socket closed"); return end || of.s.inputShut; }
        @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 255; }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            if (end()) return -1;
            if (broken != null) throw new SocketException(broken);
            try {
                int k = Net.read(of.s.file(), b, from, n, of.timeout);
                if (k < 0) end = true;
                return k;
            } catch (SocketException e) { broken = e.getMessage(); throw e; }
        }
        @Override public int available() throws IOException { return end() ? 0 : Net.available(of.s.file()); }
        @Override public void close() throws IOException { of.close(); }
    }
    private static final class Out extends OutputStream {
        private final Socket of;
        Out(Socket of) { this.of = of; }
        @Override public void write(int b) throws IOException { write(new byte[] {(byte) b}, 0, 1); }
        @Override public void write(byte[] b, int from, int n) throws IOException {
            if (of.s.closed) throw new SocketException("Socket closed");
            if (n < 0) throw new ArrayIndexOutOfBoundsException("len < 0");
            while (n > 0) { int k = Net.write(of.s.file(), b, from, n, 0); from += k; n -= k; }
        }
        @Override public void close() throws IOException { of.close(); }
    }

    @Override public void close() throws IOException { s.close(); }
    public void shutdownInput() throws IOException { open(); if (isInputShutdown()) throw new SocketException("Socket input is already shutdown"); Net.shutdown(s.fd(), false); s.inputShut = true; }
    public void shutdownOutput() throws IOException { open(); if (isOutputShutdown()) throw new SocketException("Socket output is already shutdown"); Net.shutdown(s.fd(), true); s.outputShut = true; }

    public boolean isConnected() { return s.connected; }
    public boolean isBound() { return s.bound; }
    public boolean isClosed() { return s.closed; }
    public boolean isInputShutdown() { return s.inputShut; }
    public boolean isOutputShutdown() { return s.outputShut; }

    public InetAddress getInetAddress() { return isConnected() ? s.address : null; }
    public int getPort() { return isConnected() ? s.port : 0; }
    public SocketAddress getRemoteSocketAddress() { return isConnected() ? new InetSocketAddress(getInetAddress(), getPort()) : null; }
    public InetAddress getLocalAddress() { try { if (s.bound && !s.closed) return s.local().getAddress(); } catch (SocketException e) { } return InetAddress.ANY; }
    public int getLocalPort() { return s.localPort(); }
    public SocketAddress getLocalSocketAddress() { return isBound() ? new InetSocketAddress(getLocalAddress(), Math.max(getLocalPort(), 0)) : null; }
    public java.nio.channels.SocketChannel getChannel() { return null; }
    /** Hidden on Android too, but old libraries ask for it. */
    public FileDescriptor getFileDescriptor$() { return s.file(); }

    public void setSoTimeout(int ms) throws SocketException { if (s.closed) throw new SocketException("Socket is closed"); if (ms < 0) throw new IllegalArgumentException("timeout can't be negative"); timeout = ms; }
    public int getSoTimeout() throws SocketException { if (s.closed) throw new SocketException("Socket is closed"); return timeout; }
    private boolean flag(int o) throws SocketException { return Net.option(s.fd(), o) != 0; }
    private void flag(int o, boolean on) throws SocketException { Net.setOption(s.fd(), o, on ? 1 : 0); }
    private static int size(int n) { if (n <= 0) throw new IllegalArgumentException("invalid size"); return n; }
    public void setTcpNoDelay(boolean on) throws SocketException { flag(SocketOptions.TCP_NODELAY, on); }
    public boolean getTcpNoDelay() throws SocketException { return flag(SocketOptions.TCP_NODELAY); }
    public void setKeepAlive(boolean on) throws SocketException { flag(SocketOptions.SO_KEEPALIVE, on); }
    public boolean getKeepAlive() throws SocketException { return flag(SocketOptions.SO_KEEPALIVE); }
    public void setReuseAddress(boolean on) throws SocketException { flag(SocketOptions.SO_REUSEADDR, on); }
    public boolean getReuseAddress() throws SocketException { return flag(SocketOptions.SO_REUSEADDR); }
    public void setOOBInline(boolean on) throws SocketException { flag(SocketOptions.SO_OOBINLINE, on); }
    public boolean getOOBInline() throws SocketException { return flag(SocketOptions.SO_OOBINLINE); }
    public void setSoLinger(boolean on, int seconds) throws SocketException { if (on && seconds < 0) throw new IllegalArgumentException("invalid value for SO_LINGER"); Net.setOption(s.fd(), SocketOptions.SO_LINGER, on ? Math.min(seconds, 65535) : -1); }
    public int getSoLinger() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_LINGER); }
    public void setSendBufferSize(int n) throws SocketException { Net.setOption(s.fd(), SocketOptions.SO_SNDBUF, size(n)); }
    public int getSendBufferSize() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_SNDBUF); }
    public void setReceiveBufferSize(int n) throws SocketException { Net.setOption(s.fd(), SocketOptions.SO_RCVBUF, size(n)); }
    public int getReceiveBufferSize() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_RCVBUF); }
    public void setTrafficClass(int tc) throws SocketException { if (tc < 0 || tc > 255) throw new IllegalArgumentException("tc is not in range 0 -- 255"); Net.setOption(s.fd(), SocketOptions.IP_TOS, tc); }
    public int getTrafficClass() throws SocketException { return Net.option(s.fd(), SocketOptions.IP_TOS); }
    public <T> Socket setOption(SocketOption<T> o, T value) throws IOException { s.set(o, value); return this; }
    public <T> T getOption(SocketOption<T> o) throws IOException { return s.get(o); }
    public Set<SocketOption<?>> supportedOptions() { return s.options(); }
    public void setPerformancePreferences(int connectionTime, int latency, int bandwidth) { }
    public void sendUrgentData(int b) throws IOException { throw new SocketException("Urgent data not supported"); }

    @Override public String toString() { return isConnected() ? "Socket[address=" + getInetAddress() + ",port=" + getPort() + ",localPort=" + getLocalPort() + "]" : "Socket[unconnected]"; }
}
