package java.net;

import java.util.Objects;

/** An address that this computer has on one of its networks. */
public class InterfaceAddress {
    private final InetAddress address;
    private final Inet4Address broadcast;
    private final short prefix;

    InterfaceAddress(InetAddress address, Inet4Address broadcast, short prefix) { this.address = address; this.broadcast = broadcast; this.prefix = prefix; }

    public InetAddress getAddress() { return address; }
    public InetAddress getBroadcast() { return broadcast; }
    public short getNetworkPrefixLength() { return prefix; }

    @Override public boolean equals(Object o) { return o instanceof InterfaceAddress && address.equals(((InterfaceAddress) o).address) && prefix == ((InterfaceAddress) o).prefix && Objects.equals(broadcast, ((InterfaceAddress) o).broadcast); }
    @Override public int hashCode() { return address.hashCode() + Objects.hashCode(broadcast) + prefix; }
    @Override public String toString() { return address + "/" + prefix + " [" + broadcast + "]"; }
}
