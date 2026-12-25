package same;

import java.net.*;
import java.util.*;

/** Internet addresses in numbers. */
class Addresses {
    static void run(Out o) throws Exception {
        for (String s : new String[] {"127.0.0.1", "10.0.2.2", "192.168.1.255", "172.31.0.1", "224.0.0.251", "239.255.255.250", "0.0.0.0", "169.254.1.1", "8.8.8.8", "ff02::1", "ff0e::1", "2001:db8::1", "::ffff:1.2.3.4", "fec0::1"}) {
            InetAddress a = InetAddress.getByName(s);
            o.p(s, a.getClass().getSimpleName() + " " + a.isLoopbackAddress() + a.isAnyLocalAddress() + a.isLinkLocalAddress() + a.isSiteLocalAddress() + a.isMulticastAddress() + a.isMCGlobal() + a.isMCLinkLocal() + a.isMCNodeLocal() + a.isMCOrgLocal() + a.isMCSiteLocal());
            o.p("bytes", a.getAddress());
            if (a instanceof Inet4Address) { o.p("text", a.getHostAddress() + " " + a + " " + a.hashCode()); }
        }
        InetAddress a = InetAddress.getByAddress("box", new byte[] {10, 0, 0, 1});
        o.p("named", a + " " + a.getHostName() + " " + a.equals(InetAddress.getByName("10.0.0.1")));
        o.t("three bytes", () -> InetAddress.getByAddress(new byte[3]));
        InetSocketAddress s = new InetSocketAddress("10.0.0.1", 80), u = InetSocketAddress.createUnresolved("nowhere", 81);
        o.p("socket address", s.getPort() + " " + s.getAddress() + " " + s.getHostString() + " " + s.isUnresolved() + " " + s.equals(new InetSocketAddress(a, 80)) + " " + s.hashCode());
        o.p("unresolved", u + " " + u.getAddress() + " " + u.getHostString() + " " + u.getHostName() + " " + u.equals(InetSocketAddress.createUnresolved("NOWHERE", 81)) + " " + u.hashCode());
        o.t("bad port", () -> new InetSocketAddress("10.0.0.1", 65536));
        o.p("proxy", new Proxy(Proxy.Type.SOCKS, s) + " " + Proxy.NO_PROXY + " " + new Proxy(Proxy.Type.HTTP, s).equals(new Proxy(Proxy.Type.HTTP, new InetSocketAddress(a, 80))));
        NetworkInterface lo = NetworkInterface.getByInetAddress(InetAddress.getByName("127.0.0.1"));
        o.p("loopback", lo.isLoopback() + " " + lo.isUp() + " " + lo.isPointToPoint() + " " + lo.equals(NetworkInterface.getByName(lo.getName())) + " " + (lo.getIndex() == NetworkInterface.getByIndex(lo.getIndex()).getIndex()));
        boolean found = false;
        for (InterfaceAddress x : lo.getInterfaceAddresses()) if (x.getAddress() instanceof Inet4Address) { found = true; o.p("prefix", x.getNetworkPrefixLength() + " " + x.getBroadcast()); }
        o.p("found", found);
    }
}
