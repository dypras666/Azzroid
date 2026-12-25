package java.net;

import azz.Sock.Option;

public final class StandardSocketOptions {
    private StandardSocketOptions() { }

    public static final SocketOption<Boolean> SO_BROADCAST = new Option<>("SO_BROADCAST", Boolean.class, SocketOptions.SO_BROADCAST);
    public static final SocketOption<Boolean> SO_KEEPALIVE = new Option<>("SO_KEEPALIVE", Boolean.class, SocketOptions.SO_KEEPALIVE);
    public static final SocketOption<Integer> SO_SNDBUF = new Option<>("SO_SNDBUF", Integer.class, SocketOptions.SO_SNDBUF);
    public static final SocketOption<Integer> SO_RCVBUF = new Option<>("SO_RCVBUF", Integer.class, SocketOptions.SO_RCVBUF);
    public static final SocketOption<Boolean> SO_REUSEADDR = new Option<>("SO_REUSEADDR", Boolean.class, SocketOptions.SO_REUSEADDR);
    public static final SocketOption<Boolean> SO_REUSEPORT = new Option<>("SO_REUSEPORT", Boolean.class, SocketOptions.SO_REUSEPORT);
    /** In seconds; less than 0 is off. */
    public static final SocketOption<Integer> SO_LINGER = new Option<>("SO_LINGER", Integer.class, SocketOptions.SO_LINGER);
    public static final SocketOption<Integer> IP_TOS = new Option<>("IP_TOS", Integer.class, SocketOptions.IP_TOS);
    public static final SocketOption<NetworkInterface> IP_MULTICAST_IF = new Option<>("IP_MULTICAST_IF", NetworkInterface.class, SocketOptions.IP_MULTICAST_IF2);
    public static final SocketOption<Integer> IP_MULTICAST_TTL = new Option<>("IP_MULTICAST_TTL", Integer.class, 0x0a);
    public static final SocketOption<Boolean> IP_MULTICAST_LOOP = new Option<>("IP_MULTICAST_LOOP", Boolean.class, SocketOptions.IP_MULTICAST_LOOP);
    public static final SocketOption<Boolean> TCP_NODELAY = new Option<>("TCP_NODELAY", Boolean.class, SocketOptions.TCP_NODELAY);
}
