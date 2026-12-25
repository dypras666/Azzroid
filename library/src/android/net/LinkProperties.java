package android.net;

import azz.Link;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Addresses, routes and servers of a network. */
public final class LinkProperties extends Packed {
    private String name, domains;
    private int mtu;
    private List<LinkAddress> addresses = new ArrayList<>();
    private List<InetAddress> servers = new ArrayList<>();
    private final List<RouteInfo> routes = new ArrayList<>();
    private ProxyInfo proxy;
    private Inet4Address dhcp;
    private IpPrefix nat64;

    public LinkProperties() { }
    static LinkProperties of(Link l) {
        LinkProperties p = new LinkProperties();
        p.name = l.name;
        p.mtu = l.mtu;
        p.servers.addAll(l.servers);
        for (InterfaceAddress a : l.addresses) {
            p.addresses.add(new LinkAddress(a.getAddress(), a.getNetworkPrefixLength()));
            p.addRoute(new RouteInfo(new IpPrefix(a.getAddress(), a.getNetworkPrefixLength()), null, l.name));
        }
        for (InetAddress g : l.gateways) {
            p.addRoute(new RouteInfo(new IpPrefix(g, 0), g, l.name));
            if (p.dhcp == null && g instanceof Inet4Address) p.dhcp = (Inet4Address) g;
        }
        return p;
    }

    public String getInterfaceName() { return name; }
    public void setInterfaceName(String name) { this.name = name; }
    public List<LinkAddress> getLinkAddresses() { return new ArrayList<>(addresses); }
    public void setLinkAddresses(Collection<LinkAddress> all) { addresses = new ArrayList<>(all); }
    public List<InetAddress> getDnsServers() { return new ArrayList<>(servers); }
    public void setDnsServers(Collection<InetAddress> all) { servers = new ArrayList<>(all); }
    public boolean isPrivateDnsActive() { return false; }
    public String getPrivateDnsServerName() { return null; }
    public String getDomains() { return domains; }
    public void setDomains(String domains) { this.domains = domains; }
    public int getMtu() { return mtu; }
    public void setMtu(int mtu) { this.mtu = mtu; }
    public List<RouteInfo> getRoutes() { return new ArrayList<>(routes); }
    public boolean addRoute(RouteInfo r) { return !routes.contains(r) && routes.add(r); }
    public ProxyInfo getHttpProxy() { return proxy; }
    public void setHttpProxy(ProxyInfo p) { proxy = p; }
    public Inet4Address getDhcpServerAddress() { return dhcp; }
    public void setDhcpServerAddress(Inet4Address a) { dhcp = a; }
    public IpPrefix getNat64Prefix() { return nat64; }
    public void setNat64Prefix(IpPrefix p) { nat64 = p; }
    public boolean isWakeOnLanSupported() { return false; }
    public void clear() { name = domains = null; mtu = 0; addresses.clear(); servers.clear(); routes.clear(); proxy = null; dhcp = null; nat64 = null; }

    @Override public boolean equals(Object o) {
        if (!(o instanceof LinkProperties)) return false;
        LinkProperties p = (LinkProperties) o;
        return mtu == p.mtu && Objects.equals(name, p.name) && Objects.equals(domains, p.domains) && addresses.equals(p.addresses) && servers.equals(p.servers) && routes.equals(p.routes) && Objects.equals(proxy, p.proxy) && Objects.equals(dhcp, p.dhcp) && Objects.equals(nat64, p.nat64);
    }
    @Override public int hashCode() { return Objects.hash(name, addresses, servers, routes); }
    @Override public String toString() { return "{InterfaceName: " + name + " LinkAddresses: " + addresses + " DnsAddresses: " + servers + " Domains: " + domains + " MTU: " + mtu + (dhcp == null ? "" : " ServerAddress: " + dhcp) + " Routes: " + routes + (proxy == null ? "" : " HttpProxy: " + proxy) + " }"; }
}
