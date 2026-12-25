package java.net;

/** A computer and a port on it. */
public class InetSocketAddress extends SocketAddress {
    private final String host;
    private final InetAddress address;
    private final int port;

    private InetSocketAddress(String host, InetAddress address, int port) {
        if (port < 0 || port > 65535) throw new IllegalArgumentException("port out of range:" + port);
        this.host = host;
        this.address = address;
        this.port = port;
    }
    public InetSocketAddress(int port) { this(null, InetAddress.ANY, port); }
    public InetSocketAddress(InetAddress address, int port) { this(null, address == null ? InetAddress.ANY : address, port); }
    public InetSocketAddress(String host, int port) { this(check(host), find(host), port); }
    public static InetSocketAddress createUnresolved(String host, int port) { return new InetSocketAddress(check(host), null, port); }

    private static String check(String host) { if (host == null) throw new IllegalArgumentException("hostname can't be null"); return host; }
    private static InetAddress find(String host) { try { return InetAddress.getByName(host); } catch (UnknownHostException e) { return null; } }

    public final int getPort() { return port; }
    public final InetAddress getAddress() { return address; }
    public final boolean isUnresolved() { return address == null; }
    public final String getHostName() { return address != null ? address.getHostName() : host; }
    /** The name if there is one, otherwise the address; without asking anybody. */
    public final String getHostString() { return host != null ? host : address.knownName() != null ? address.knownName() : address.getHostAddress(); }

    @Override public final boolean equals(Object o) {
        if (!(o instanceof InetSocketAddress)) return false;
        InetSocketAddress a = (InetSocketAddress) o;
        return port == a.port && (address != null ? address.equals(a.address) : a.address == null && host.equalsIgnoreCase(a.host));
    }
    @Override public final int hashCode() { return (address != null ? address.hashCode() : host.toLowerCase().hashCode()) + port; }
    @Override public String toString() { return address == null ? host + "/<unresolved>:" + port : address instanceof Inet6Address ? (address.knownName() == null ? "" : address.knownName()) + "/[" + address.getHostAddress() + "]:" + port : address + ":" + port; }
}
