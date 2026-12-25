package java.net;

/** Who is asked to make a connection instead of this computer. */
public class Proxy {
    public enum Type { DIRECT, HTTP, SOCKS }
    public static final Proxy NO_PROXY = new Proxy();
    private final Type type;
    private final SocketAddress address;

    private Proxy() { type = Type.DIRECT; address = null; }
    public Proxy(Type type, SocketAddress address) {
        if (type == Type.DIRECT || !(address instanceof InetSocketAddress)) throw new IllegalArgumentException("type " + type + " is not compatible with address " + address);
        this.type = type;
        this.address = address;
    }
    public Type type() { return type; }
    public SocketAddress address() { return address; }

    @Override public final boolean equals(Object o) { return o instanceof Proxy && type == ((Proxy) o).type && (address == null ? ((Proxy) o).address == null : address.equals(((Proxy) o).address)); }
    @Override public final int hashCode() { return address == null ? type.hashCode() : type.hashCode() + address.hashCode(); }
    @Override public String toString() { return type == Type.DIRECT ? "DIRECT" : type + " @ " + address; }
}
