package android.net;

import java.net.InetAddress;

/** An address of this computer, and how much of it belongs to the network. */
public class LinkAddress extends Packed {
    private static final int PERMANENT = 0x80, LINK = 253, HOST = 254;
    private final InetAddress address;
    private final int length;

    LinkAddress(InetAddress a, int length) { address = a; this.length = length; }
    public InetAddress getAddress() { return address; }
    public int getPrefixLength() { return length; }
    public int getFlags() { return PERMANENT; }
    public int getScope() { return address.isLoopbackAddress() ? HOST : address.isLinkLocalAddress() ? LINK : 0; }
    @Override public boolean equals(Object o) { return o instanceof LinkAddress && length == ((LinkAddress) o).length && address.equals(((LinkAddress) o).address); }
    @Override public int hashCode() { return address.hashCode() + 11 * length; }
    @Override public String toString() { return address.getHostAddress() + "/" + length; }
}
