package android.net;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;

/** All addresses that begin with the same bits. */
public final class IpPrefix extends Packed {
    private final byte[] address;
    private final int length;

    public IpPrefix(InetAddress a, int length) {
        address = a.getAddress();
        this.length = length;
        if (length < 0 || length > 8 * address.length) throw new IllegalArgumentException("Invalid prefix length: " + length);
        cut(address, length);
    }
    private static void cut(byte[] b, int bits) { for (int i = 0; i < b.length; i++) b[i] &= bits >= 8 * (i + 1) ? 255 : bits <= 8 * i ? 0 : 255 << 8 * (i + 1) - bits; }

    public InetAddress getAddress() { try { return InetAddress.getByAddress(address); } catch (UnknownHostException e) { throw new IllegalStateException(e); } }
    public byte[] getRawAddress() { return address.clone(); }
    public int getPrefixLength() { return length; }
    public boolean contains(InetAddress a) {
        byte[] b = a.getAddress();
        if (b.length != address.length) return false;
        cut(b, length);
        return Arrays.equals(b, address);
    }
    @Override public boolean equals(Object o) { return o instanceof IpPrefix && length == ((IpPrefix) o).length && Arrays.equals(address, ((IpPrefix) o).address); }
    @Override public int hashCode() { return Arrays.hashCode(address) + 11 * length; }
    @Override public String toString() { return getAddress().getHostAddress() + "/" + length; }
}
