package java.net;

import azz.Net;
import java.io.IOException;

/** A socket for packets that can also hear those sent to a group. */
public class MulticastSocket extends DatagramSocket {
    private static final int TTL = 0x0a;

    public MulticastSocket() throws IOException { this(new InetSocketAddress(0)); }
    public MulticastSocket(int port) throws IOException { this(new InetSocketAddress(port)); }
    public MulticastSocket(SocketAddress to) throws IOException { super(to); }
    /** Several programs may hear the same group. */
    @Override void prepare() throws SocketException { setReuseAddress(true); }

    public void setTimeToLive(int ttl) throws IOException { if (ttl < 0 || ttl > 255) throw new IllegalArgumentException("ttl out of range"); Net.setOption(s.fd(), TTL, ttl); }
    public int getTimeToLive() throws IOException { return Net.option(s.fd(), TTL); }
    @Deprecated public void setTTL(byte ttl) throws IOException { setTimeToLive(ttl & 255); }
    @Deprecated public byte getTTL() throws IOException { return (byte) getTimeToLive(); }

    @Deprecated public void joinGroup(InetAddress group) throws IOException { joinGroup(new InetSocketAddress(nonNull(group), 0), null); }
    @Deprecated public void leaveGroup(InetAddress group) throws IOException { leaveGroup(new InetSocketAddress(nonNull(group), 0), null); }
    private static InetAddress nonNull(InetAddress a) { if (a == null) throw new NullPointerException("group == null"); return a; }
    @Override public void joinGroup(SocketAddress group, NetworkInterface on) throws IOException { super.joinGroup(group, on); }
    @Override public void leaveGroup(SocketAddress group, NetworkInterface on) throws IOException { super.leaveGroup(group, on); }

    /** The interface that packets for groups leave by. */
    public void setNetworkInterface(NetworkInterface on) throws SocketException { if (on == null) throw new SocketException("bad argument for IP_MULTICAST_IF2"); Net.setOption(s.fd(), SocketOptions.IP_MULTICAST_IF2, on.getIndex()); }
    public NetworkInterface getNetworkInterface() throws SocketException { int n = Net.option(s.fd(), SocketOptions.IP_MULTICAST_IF2); return n == 0 ? NetworkInterface.ANY : NetworkInterface.getByIndex(n); }
    @Deprecated public void setInterface(InetAddress a) throws SocketException {
        NetworkInterface on = NetworkInterface.getByInetAddress(a);
        if (on == null) throw new SocketException("No interface has the address " + a);
        setNetworkInterface(on);
    }
    @Deprecated public InetAddress getInterface() throws SocketException { NetworkInterface on = getNetworkInterface(); return on.getInetAddresses().hasMoreElements() ? on.getInetAddresses().nextElement() : InetAddress.ANY; }

    /** True means that this computer does not hear what it sends to a group. */
    @Deprecated public void setLoopbackMode(boolean off) throws SocketException { flag(SocketOptions.IP_MULTICAST_LOOP, !off); }
    @Deprecated public boolean getLoopbackMode() throws SocketException { return !flag(SocketOptions.IP_MULTICAST_LOOP); }

    @Deprecated public void send(DatagramPacket p, byte ttl) throws IOException {
        int old = getTimeToLive();
        setTimeToLive(ttl & 255);
        try { send(p); } finally { setTimeToLive(old); }
    }
}
