package java.net;

public final class Inet6Address extends InetAddress {
    private final int scope;
    private final NetworkInterface on;

    Inet6Address(String name, byte[] b, int scope, NetworkInterface on) { super(name, b); this.scope = scope; this.on = on; }

    public static Inet6Address getByAddress(String host, byte[] b, int scope) throws UnknownHostException { return make(host, b, scope, null); }
    public static Inet6Address getByAddress(String host, byte[] b, NetworkInterface on) throws UnknownHostException { return make(host, b, on == null ? 0 : on.getIndex(), on); }
    private static Inet6Address make(String host, byte[] b, int scope, NetworkInterface on) throws UnknownHostException {
        if (b == null || b.length != 16) throw new UnknownHostException("addr is of illegal length");
        return new Inet6Address(host, b.clone(), scope, on);
    }

    @Override int scope() { return scope; }
    public int getScopeId() { return scope; }
    public NetworkInterface getScopedInterface() { return on; }
    @Override public String getHostAddress() { String s = super.getHostAddress(); return on != null ? s + "%" + on.getName() : scope != 0 ? s + "%" + scope : s; }

    @Override public boolean isLoopbackAddress() { for (int i = 0; i < 15; i++) if (bytes[i] != 0) return false; return bytes[15] == 1; }
    @Override public boolean isLinkLocalAddress() { return bytes[0] == (byte) 0xfe && (bytes[1] & 0xc0) == 0x80; }
    @Override public boolean isSiteLocalAddress() { return bytes[0] == (byte) 0xfe && (bytes[1] & 0xc0) == 0xc0; }
    @Override public boolean isMulticastAddress() { return bytes[0] == -1; }
    private boolean mc(int s) { return bytes[0] == -1 && (bytes[1] & 15) == s; }
    @Override public boolean isMCGlobal() { return mc(14); }
    @Override public boolean isMCNodeLocal() { return mc(1); }
    @Override public boolean isMCLinkLocal() { return mc(2); }
    @Override public boolean isMCSiteLocal() { return mc(5); }
    @Override public boolean isMCOrgLocal() { return mc(8); }
    public boolean isIPv4CompatibleAddress() { for (int i = 0; i < 12; i++) if (bytes[i] != 0) return false; return true; }
}
