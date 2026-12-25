package java.net;

public final class Inet4Address extends InetAddress {
    public static final InetAddress ANY = InetAddress.ANY;
    public static final InetAddress ALL = new Inet4Address(null, new byte[] {-1, -1, -1, -1});
    public static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();

    Inet4Address(String name, byte[] b) { super(name, b); }

    private int b(int i) { return bytes[i] & 255; }
    @Override public boolean isLoopbackAddress() { return b(0) == 127; }
    @Override public boolean isLinkLocalAddress() { return b(0) == 169 && b(1) == 254; }
    @Override public boolean isSiteLocalAddress() { return b(0) == 10 || b(0) == 172 && b(1) >> 4 == 1 || b(0) == 192 && b(1) == 168; }
    @Override public boolean isMulticastAddress() { return b(0) >> 4 == 14; }
    @Override public boolean isMCGlobal() { return b(0) >= 224 && b(0) <= 238 && !(b(0) == 224 && b(1) == 0 && b(2) == 0); }
    @Override public boolean isMCLinkLocal() { return b(0) == 224 && b(1) == 0 && b(2) == 0; }
    @Override public boolean isMCSiteLocal() { return b(0) == 239 && b(1) == 255; }
    @Override public boolean isMCOrgLocal() { return b(0) == 239 && b(1) >= 192 && b(1) <= 195; }
}
