package android.net;

import java.net.InetAddress;
import java.util.Objects;

/** Where packets go that are for certain addresses. */
public final class RouteInfo extends Packed {
    public static final int RTN_UNICAST = 1, RTN_UNREACHABLE = 7, RTN_THROW = 9;
    private final IpPrefix to;
    private final InetAddress gateway;
    private final String on;

    /** With a gateway of null they need none. */
    RouteInfo(IpPrefix to, InetAddress gateway, String on) { this.to = to; this.gateway = gateway; this.on = on; }
    public IpPrefix getDestination() { return to; }
    public InetAddress getGateway() { return gateway != null ? gateway : new IpPrefix(to.getAddress(), 0).getAddress(); }
    public String getInterface() { return on; }
    public int getType() { return RTN_UNICAST; }
    public boolean isDefaultRoute() { return to.getPrefixLength() == 0; }
    public boolean hasGateway() { return gateway != null; }
    public boolean matches(InetAddress a) { return to.contains(a); }
    @Override public boolean equals(Object o) { return o instanceof RouteInfo && to.equals(((RouteInfo) o).to) && Objects.equals(gateway, ((RouteInfo) o).gateway) && Objects.equals(on, ((RouteInfo) o).on); }
    @Override public int hashCode() { return Objects.hash(to, gateway, on); }
    @Override public String toString() { return to + " -> " + getGateway().getHostAddress() + " " + on; }
}
