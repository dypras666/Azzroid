package java.net;

import android.system.ErrnoException;
import android.system.OsConstants;
import azz.Net;
import azz.Sock;
import java.io.Closeable;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;

/** Sends and receives packets (UDP). */
public class DatagramSocket implements Closeable {
    final Sock s;
    private int timeout;
    /** From a `connect` that could not throw it. */
    private SocketException failed;

    public DatagramSocket() throws SocketException { this(new InetSocketAddress(0)); }
    public DatagramSocket(int port) throws SocketException { this(port, null); }
    public DatagramSocket(int port, InetAddress address) throws SocketException { this(new InetSocketAddress(address, port)); }
    public DatagramSocket(SocketAddress to) throws SocketException {
        s = new Sock(Sock.PACKETS);
        setBroadcast(true);
        prepare();
        if (to != null) try { bind(to); } finally { if (!s.bound) close(); }
    }
    /** The same socket as that of a channel. */
    protected DatagramSocket(Sock s) { this.s = s; }
    /** What there is to do before it is bound. */
    void prepare() throws SocketException { }

    private void open() throws SocketException { if (s.closed) throw new SocketException("Socket is closed"); }
    private static InetSocketAddress check(SocketAddress to) throws SocketException {
        if (!(to instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type!");
        if (((InetSocketAddress) to).isUnresolved()) throw new SocketException("Unresolved address");
        return (InetSocketAddress) to;
    }

    public void bind(SocketAddress to) throws SocketException {
        open();
        if (s.bound) throw new SocketException("already bound");
        try { s.bind(check(to == null ? new InetSocketAddress(0) : to)); } catch (ErrnoException e) { throw Socket.because(new BindException(e.getMessage()), e); }
    }
    public void connect(InetAddress address, int port) {
        if (address == null) throw new IllegalArgumentException("connect: null address");
        if (port < 0 || port > 65535) throw new IllegalArgumentException("connect: " + port);
        try { connect(new InetSocketAddress(address, port)); } catch (SocketException e) { failed = e; }
    }
    public void connect(SocketAddress to) throws SocketException {
        if (to == null) throw new IllegalArgumentException("Address can't be null");
        InetSocketAddress a = check(to);
        if (s.closed) return;
        if (!s.bound) bind(null);
        if (s.connected) disconnect();
        try { Net.connect(s.fd(), a.getAddress().bytes, a.getAddress().scope(), a.getPort(), 0); }
        catch (ErrnoException e) { throw e.rethrowAsSocketException(); }
        catch (SocketException e) { throw e; }
        catch (IOException e) { throw Socket.because(new SocketException(e.getMessage()), e); }
        s.address = a.getAddress();
        s.port = a.getPort();
        s.connected = true;
        failed = null;
    }
    public void disconnect() {
        if (s.closed || !s.connected) return;
        try { Net.disconnect(s.fd()); } catch (SocketException e) { failed = e; }
        s.connected = false;
        s.address = null;
    }

    public void send(DatagramPacket p) throws IOException {
        synchronized (p) {
            if (failed != null) throw failed;
            open();
            if (!s.connected) {
                if (p.address == null) throw new IllegalArgumentException("Address not set");
            } else if (p.address == null) { p.address = s.address; p.port = s.port; }
            else if (!p.address.equals(s.address) || p.port != s.port) throw new IllegalArgumentException("connected address and packet address differ");
            if (!s.bound) bind(null);
            try {
                if (p.port == 0) throw new ErrnoException("sendto", OsConstants.EINVAL);
                Net.send(s.fd(), p.data, p.offset, p.length, s.connected ? null : p.address.bytes, p.address.scope(), p.port, 0);
            } catch (ErrnoException e) { throw e.rethrowAsIOException(); }
        }
    }
    public void receive(DatagramPacket p) throws IOException {
        synchronized (p) {
            if (failed != null) throw failed;
            open();
            if (!s.bound) bind(null);
            byte[] who = new byte[16];
            int[] about = new int[3];
            p.length = Net.receive(s.fd(), p.data, p.offset, p.room, who, about, timeout);
            p.port = about[2];
            if (about[0] != 16) who = Arrays.copyOf(who, about[0]);
            if (p.address == null || !Arrays.equals(p.address.bytes, who) || p.address.scope() != about[1]) p.address = Sock.address(who, about[1]);
        }
    }

    @Override public void close() { s.close(); }
    public boolean isBound() { return s.bound; }
    public boolean isConnected() { return s.connected; }
    public boolean isClosed() { return s.closed; }
    public java.nio.channels.DatagramChannel getChannel() { return null; }

    public InetAddress getInetAddress() { return s.connected ? s.address : null; }
    public int getPort() { return s.connected ? s.port : -1; }
    public SocketAddress getRemoteSocketAddress() { return s.connected ? new InetSocketAddress(s.address, s.port) : null; }
    public InetAddress getLocalAddress() { try { return s.closed ? null : s.bound ? s.local().getAddress() : InetAddress.ANY; } catch (SocketException e) { return InetAddress.ANY; } }
    public int getLocalPort() { try { return s.closed ? -1 : s.bound ? s.local().getPort() : 0; } catch (SocketException e) { return 0; } }
    public SocketAddress getLocalSocketAddress() { try { return s.closed || !s.bound ? null : s.local(); } catch (SocketException e) { return null; } }

    public void setSoTimeout(int ms) throws SocketException { open(); if (ms < 0) throw new IllegalArgumentException("timeout < 0"); timeout = ms; }
    public int getSoTimeout() throws SocketException { open(); return timeout; }
    boolean flag(int o) throws SocketException { return Net.option(s.fd(), o) != 0; }
    void flag(int o, boolean on) throws SocketException { Net.setOption(s.fd(), o, on ? 1 : 0); }
    public void setSendBufferSize(int n) throws SocketException { if (n <= 0) throw new IllegalArgumentException("negative send size"); Net.setOption(s.fd(), SocketOptions.SO_SNDBUF, n); }
    public int getSendBufferSize() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_SNDBUF); }
    public void setReceiveBufferSize(int n) throws SocketException { if (n <= 0) throw new IllegalArgumentException("invalid receive size"); Net.setOption(s.fd(), SocketOptions.SO_RCVBUF, n); }
    public int getReceiveBufferSize() throws SocketException { return Net.option(s.fd(), SocketOptions.SO_RCVBUF); }
    public void setReuseAddress(boolean on) throws SocketException { flag(SocketOptions.SO_REUSEADDR, on); }
    public boolean getReuseAddress() throws SocketException { return flag(SocketOptions.SO_REUSEADDR); }
    public void setBroadcast(boolean on) throws SocketException { flag(SocketOptions.SO_BROADCAST, on); }
    public boolean getBroadcast() throws SocketException { return flag(SocketOptions.SO_BROADCAST); }
    public void setTrafficClass(int tc) throws SocketException { if (tc < 0 || tc > 255) throw new IllegalArgumentException("tc is not in range 0 -- 255"); Net.setOption(s.fd(), SocketOptions.IP_TOS, tc); }
    public int getTrafficClass() throws SocketException { return Net.option(s.fd(), SocketOptions.IP_TOS); }
    public <T> DatagramSocket setOption(SocketOption<T> o, T value) throws IOException { s.set(o, value); return this; }
    public <T> T getOption(SocketOption<T> o) throws IOException { return s.get(o); }
    public Set<SocketOption<?>> supportedOptions() { return s.options(); }

    public void joinGroup(SocketAddress group, NetworkInterface on) throws IOException { group(group, on, true); }
    public void leaveGroup(SocketAddress group, NetworkInterface on) throws IOException { group(group, on, false); }
    private void group(SocketAddress to, NetworkInterface on, boolean join) throws IOException {
        open();
        if (!(to instanceof InetSocketAddress)) throw new IllegalArgumentException("Unsupported address type");
        InetAddress a = ((InetSocketAddress) to).getAddress();
        if (a == null) throw new IllegalArgumentException("Unresolved address");
        if (!a.isMulticastAddress()) throw new SocketException("Not a multicast address");
        try { Net.group(s.fd(), a.bytes, null, on != null ? on.getIndex() : a.scope() != 0 ? a.scope() : Net.option(s.fd(), SocketOptions.IP_MULTICAST_IF2), join ? 0 : 1); } catch (ErrnoException e) { throw e.rethrowAsSocketException(); }
    }
}
