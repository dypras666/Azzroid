package java.net;

public interface SocketOptions {
    int TCP_NODELAY = 0x0001, SO_BINDADDR = 0x000F, SO_REUSEADDR = 0x04, SO_REUSEPORT = 0x0E, SO_BROADCAST = 0x0020, IP_MULTICAST_IF = 0x10, IP_MULTICAST_IF2 = 0x1f, IP_MULTICAST_LOOP = 0x12, IP_TOS = 0x3, SO_LINGER = 0x0080, SO_TIMEOUT = 0x1006, SO_SNDBUF = 0x1001, SO_RCVBUF = 0x1002, SO_KEEPALIVE = 0x0008, SO_OOBINLINE = 0x1003;

    void setOption(int option, Object value) throws SocketException;
    Object getOption(int option) throws SocketException;
}
