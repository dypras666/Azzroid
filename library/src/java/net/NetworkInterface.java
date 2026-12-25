package java.net;

import azz.Net;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;

/** A way out of this computer, such as its Wi-Fi. */
public final class NetworkInterface {
    private static final int UP = 1, LOOPBACK = 8, POINT_TO_POINT = 0x10, RUNNING = 0x40, MULTICAST = 0x1000;
    private final String name;
    private final int index, flags, mtu;
    private final List<InterfaceAddress> addresses = new ArrayList<>();

    /** Stands for the choice of the system. */
    static final NetworkInterface ANY = new NetworkInterface();
    private NetworkInterface() { name = "0.0.0.0"; index = flags = mtu = 0; addresses.add(new InterfaceAddress(InetAddress.ANY, null, (short) 0)); }
    private NetworkInterface(Object[] row) {
        name = (String) row[0];
        int[] n = (int[]) row[1], scopes = (int[]) row[5];
        index = n[0];
        flags = n[1];
        mtu = n[2];
        byte[][] a = (byte[][]) row[2], masks = (byte[][]) row[3], casts = (byte[][]) row[4];
        for (int i = 0; i < a.length; i++) {
            int bits = 0;
            if (masks[i] != null) for (byte b : masks[i]) bits += Integer.bitCount(b & 255);
            InetAddress ip = a[i].length == 4 ? new Inet4Address(null, a[i]) : new Inet6Address(null, a[i], scopes[i], scopes[i] != 0 ? this : null);
            addresses.add(new InterfaceAddress(ip, casts[i] == null ? null : new Inet4Address(null, casts[i]), (short) bits));
        }
    }
    private static List<NetworkInterface> all() { List<NetworkInterface> l = new ArrayList<>(); for (Object[] row : Net.interfaces()) l.add(new NetworkInterface(row)); return l; }

    public static Enumeration<NetworkInterface> getNetworkInterfaces() throws SocketException { return Collections.enumeration(all()); }
    public static Stream<NetworkInterface> networkInterfaces() throws SocketException { return all().stream(); }
    public static NetworkInterface getByName(String name) throws SocketException { if (name == null) throw new NullPointerException("name == null"); for (NetworkInterface n : all()) if (n.name.equals(name)) return n; return null; }
    public static NetworkInterface getByIndex(int index) throws SocketException { if (index < 0) throw new IllegalArgumentException("Interface index can't be negative"); for (NetworkInterface n : all()) if (n.index == index) return n; return null; }
    public static NetworkInterface getByInetAddress(InetAddress a) throws SocketException { if (a == null) throw new NullPointerException("addr == null"); for (NetworkInterface n : all()) for (InterfaceAddress x : n.addresses) if (x.getAddress().equals(a)) return n; return null; }

    public String getName() { return name; }
    public String getDisplayName() { return name; }
    public int getIndex() { return index; }
    public int getMTU() throws SocketException { return mtu; }
    public Enumeration<InetAddress> getInetAddresses() { List<InetAddress> l = new ArrayList<>(); for (InterfaceAddress a : addresses) l.add(a.getAddress()); return Collections.enumeration(l); }
    public Stream<InetAddress> inetAddresses() { return addresses.stream().map(InterfaceAddress::getAddress); }
    public List<InterfaceAddress> getInterfaceAddresses() { return new ArrayList<>(addresses); }
    public Enumeration<NetworkInterface> getSubInterfaces() { return Collections.enumeration(new ArrayList<NetworkInterface>()); }
    public Stream<NetworkInterface> subInterfaces() { return new ArrayList<NetworkInterface>().stream(); }
    public NetworkInterface getParent() { return null; }
    /** Switched on, and there is something at the other end of the cable. */
    public boolean isUp() throws SocketException { return (flags & (UP | RUNNING)) == (UP | RUNNING); }
    public boolean isLoopback() throws SocketException { return (flags & LOOPBACK) != 0; }
    public boolean isPointToPoint() throws SocketException { return (flags & POINT_TO_POINT) != 0; }
    public boolean supportsMulticast() throws SocketException { return (flags & MULTICAST) != 0; }
    public boolean isVirtual() { return false; }
    /** Null, as for every app on Android 11 and later: it would tell this computer from all others. */
    public byte[] getHardwareAddress() throws SocketException { return null; }

    @Override public boolean equals(Object o) { return o instanceof NetworkInterface && index == ((NetworkInterface) o).index && name.equals(((NetworkInterface) o).name); }
    @Override public int hashCode() { return name.hashCode(); }
    @Override public String toString() { return "name:" + name + " (" + name + ")"; }
}
