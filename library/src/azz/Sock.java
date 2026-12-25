package azz;

import android.system.ErrnoException;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.StandardSocketOptions;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** A socket of the system and what has to be known about it: java.net and the channels are two ways to use the same one. */
public final class Sock {
    public static final int STREAM = 0, SERVER = 1, PACKETS = 2;
    private final int kind;
    private final boolean four;
    private FileDescriptor fd;
    /** The port that it had when it was closed. */
    private int last = -1;
    public boolean bound, connected, closed, inputShut, outputShut;
    /** What a server listens on, and whom the others are connected to. */
    public InetAddress address;
    public int port;

    public Sock(int kind) { this(kind, false); }
    /** `four`: for packets, only those of IPv4. */
    public Sock(int kind, boolean four) { this.kind = kind; this.four = four; }
    /** One that a server has accepted. */
    public Sock(FileDescriptor fd) throws SocketException {
        this(STREAM);
        this.fd = fd;
        bound = connected = true;
        byte[] b = Net.address(fd, true);
        address = b == null ? new InetSocketAddress(0).getAddress() : address(b, Net.scope(fd, true));
        port = Math.max(Net.port(fd, true), 0);
    }

    /** Its file, which is made when it is first needed. */
    public FileDescriptor fd() throws SocketException {
        if (closed) throw new SocketException("Socket is closed");
        if (fd == null) {
            try { fd = Net.socket(kind != PACKETS, four); } catch (ErrnoException e) { throw e.rethrowAsSocketException(); }
            if (kind == SERVER) Net.setOption(fd, 0x04, 1);
        }
        return fd;
    }
    /** The file even if it is closed: then using it says so. */
    public FileDescriptor file() { return fd; }
    public void close() { if (closed) return; last = localPort(); closed = true; if (fd != null) Net.close(fd); }

    public static InetAddress address(byte[] b, int scope) {
        try { return b.length == 16 ? Inet6Address.getByAddress(null, b, scope) : InetAddress.getByAddress(b); } catch (UnknownHostException e) { throw new IllegalArgumentException(e); }
    }
    private static byte[] bytes(InetAddress a) { return a.isAnyLocalAddress() ? null : a.getAddress(); }
    public static int scope(InetAddress a) { return a instanceof Inet6Address ? ((Inet6Address) a).getScopeId() : 0; }
    public void bind(InetSocketAddress a) throws ErrnoException, SocketException { Net.bind(fd(), bytes(a.getAddress()), scope(a.getAddress()), a.getPort()); bound = true; }
    public void listen(InetSocketAddress a, int backlog) throws ErrnoException, SocketException { Net.listen(fd(), bytes(a.getAddress()), scope(a.getAddress()), a.getPort(), backlog); address = a.getAddress(); bound = true; }

    /** This end. "Any" is that of IPv4, whatever the system calls it. */
    public InetSocketAddress local() throws SocketException {
        byte[] b = Net.address(fd(), false);
        int port = Math.max(Net.port(fd, false), 0);
        for (int i = 0; b != null && i < b.length; i++) if (b[i] != 0) return new InetSocketAddress(address(b, Net.scope(fd, false)), port);
        return new InetSocketAddress(port);
    }

    public int localPort() { try { return !bound ? -1 : closed ? last : Net.port(fd, false); } catch (SocketException e) { return last; } }

    /** One of the options of Java, with its number in java.net.SocketOptions or in Net. */
    public static final class Option<T> implements SocketOption<T> {
        private final String name;
        private final Class<T> type;
        final int number;
        public Option(String name, Class<T> type, int number) { this.name = name; this.type = type; this.number = number; }
        @Override public String name() { return name; }
        @Override public Class<T> type() { return type; }
        @Override public String toString() { return name; }
    }
    private static final class Options {
        static final Set<SocketOption<?>> STREAM = set(StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_KEEPALIVE, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_LINGER, StandardSocketOptions.TCP_NODELAY, StandardSocketOptions.IP_TOS);
        static final Set<SocketOption<?>> SERVER = set(StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT);
        static final Set<SocketOption<?>> PACKETS = set(StandardSocketOptions.SO_SNDBUF, StandardSocketOptions.SO_RCVBUF, StandardSocketOptions.SO_REUSEADDR, StandardSocketOptions.SO_REUSEPORT, StandardSocketOptions.SO_BROADCAST, StandardSocketOptions.IP_TOS, StandardSocketOptions.IP_MULTICAST_IF, StandardSocketOptions.IP_MULTICAST_TTL, StandardSocketOptions.IP_MULTICAST_LOOP);
        private static Set<SocketOption<?>> set(SocketOption<?>... all) { return new HashSet<>(Arrays.asList(all)); }
    }
    private Set<SocketOption<?>> known() { return kind == STREAM ? Options.STREAM : kind == SERVER ? Options.SERVER : Options.PACKETS; }
    public Set<SocketOption<?>> options() { return Collections.unmodifiableSet(new HashSet<>(known())); }
    private int number(SocketOption<?> o) {
        if (o == null) throw new NullPointerException();
        if (!known().contains(o)) throw new UnsupportedOperationException("'" + o + "' not supported");
        return ((Option<?>) o).number;
    }
    public void set(SocketOption<?> o, Object v) throws IOException {
        int k = number(o), n;
        if (v == null) throw new IllegalArgumentException("Cannot set " + o + " to 'null'");
        if (o.type() == NetworkInterface.class) n = ((NetworkInterface) v).getIndex();
        else n = o.type() == Boolean.class ? ((Boolean) v ? 1 : 0) : (Integer) v;
        if (o == StandardSocketOptions.SO_LINGER) n = Math.max(-1, Math.min(n, 65535));
        if (o == StandardSocketOptions.IP_TOS && (n < 0 || n > 255)) throw new IllegalArgumentException("Invalid IP_TOS value");
        if (o == StandardSocketOptions.IP_MULTICAST_TTL && (n < 0 || n > 255)) throw new IllegalArgumentException("Invalid TTL/hop value");
        if ((o == StandardSocketOptions.SO_SNDBUF || o == StandardSocketOptions.SO_RCVBUF) && n < 0) throw new IllegalArgumentException("Invalid send/receive buffer size");
        Net.setOption(fd(), k, n);
    }
    @SuppressWarnings("unchecked") public <T> T get(SocketOption<T> o) throws IOException {
        int n = Net.option(fd(), number(o));
        return (T) (o.type() == Boolean.class ? (Object) (n != 0) : o.type() == Integer.class ? (Object) n : n == 0 ? null : NetworkInterface.getByIndex(n));
    }
}
