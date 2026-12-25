package azz;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The network that this computer is in, as it is at one moment. Whatever it really is, apps see Wi-Fi. */
public final class Link {
    public final String name;
    public final int mtu;
    public final List<InterfaceAddress> addresses;
    public final List<InetAddress> gateways, servers;

    private Link(NetworkInterface n) throws SocketException {
        name = n.getName();
        mtu = n.getMTU();
        addresses = n.getInterfaceAddresses();
        gateways = list(Status.gateways(name), n.getIndex());
        servers = list(Status.servers(), n.getIndex());
    }
    private static List<InetAddress> list(byte[][] all, int on) {
        List<InetAddress> l = new ArrayList<>();
        for (byte[] b : all) l.add(Sock.address(b, b.length == 16 && b[0] == (byte) 0xfe ? on : 0));
        return l;
    }

    private static Link last;
    private static long at;
    /** As it was half a second ago at the most: some apps ask before everything that they do. */
    public static synchronized Link recent() { return at != 0 && System.nanoTime() - at < 500_000_000 ? last : now(); }
    public static synchronized Link now() { last = find(); at = System.nanoTime(); return last; }

    /** Null if there is none: no interface but the loopback has an address that is good for more than its own cable. */
    private static Link find() {
        if (Status.offline()) return null;
        try {
            byte[] four = Status.from(false), six = Status.from(true);
            NetworkInterface best = null;
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                for (InterfaceAddress x : n.getInterfaceAddresses()) {
                    InetAddress a = x.getAddress();
                    if (a.isLinkLocalAddress() || a.isLoopbackAddress() || a.isAnyLocalAddress()) continue;
                    // The one that leads to the rest of the world comes first.
                    if (java.util.Arrays.equals(a.getAddress(), four) || four == null && java.util.Arrays.equals(a.getAddress(), six)) return new Link(n);
                    if (best == null) best = n;
                }
            }
            return best == null ? null : new Link(best);
        } catch (SocketException e) { return null; }
    }

    /** The IPv4 address, or null. */
    public InterfaceAddress four() { for (InterfaceAddress a : addresses) if (a.getAddress() instanceof Inet4Address) return a; return null; }
    /** An IPv4 address as Android has it in a number: its first byte is the lowest. 0 for others. */
    public static int number(InetAddress a) {
        if (!(a instanceof Inet4Address)) return 0;
        byte[] b = a.getAddress();
        return b[0] & 255 | (b[1] & 255) << 8 | (b[2] & 255) << 16 | b[3] << 24;
    }
    /** The mask of so many bits in the same form. */
    public static int mask(int bits) { int m = bits <= 0 ? 0 : -1 << 32 - bits; return m >>> 24 | m >> 8 & 0xff00 | m << 8 & 0xff0000 | m << 24; }
    /** The first IPv4 address after `skip` others. */
    public static int first(List<InetAddress> l, int skip) { for (InetAddress a : l) if (a instanceof Inet4Address && skip-- == 0) return number(a); return 0; }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Link)) return false;
        Link l = (Link) o;
        return name.equals(l.name) && mtu == l.mtu && addresses.equals(l.addresses) && gateways.equals(l.gateways) && servers.equals(l.servers);
    }
    @Override public int hashCode() { return name.hashCode() + addresses.hashCode(); }

    /** Throws what Android does if the app's manifest does not ask for one of these permissions. */
    public static void need(String who, String... permissions) {
        for (String p : permissions) if (Status.allowed("android.permission." + p)) return;
        throw new SecurityException(who + ": Neither user 10001 nor current process has android.permission." + permissions[0] + ".");
    }
}
