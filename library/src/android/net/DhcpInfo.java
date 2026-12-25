package android.net;

/** What an old kind of program wants to know about its network, as numbers: see `Formatter.formatIpAddress`. */
public class DhcpInfo extends Packed {
    public int ipAddress, gateway, netmask, dns1, dns2, serverAddress, leaseDuration;
    public DhcpInfo() { }
    private static String text(int n) { return (n & 255) + "." + (n >> 8 & 255) + "." + (n >> 16 & 255) + "." + (n >>> 24); }
    @Override public String toString() { return "ipaddr " + text(ipAddress) + " gateway " + text(gateway) + " netmask " + text(netmask) + " dns1 " + text(dns1) + " dns2 " + text(dns2) + " DHCP server " + text(serverAddress) + " lease " + leaseDuration + " seconds"; }
}
