package java.net;

import android.system.ErrnoException;
import android.system.OsConstants;
import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.io.Serializable;
import java.util.Arrays;

/** The address of a computer, and its name if one is known. */
public class InetAddress implements Serializable {
    private static final InetAddress LOOPBACK = new Inet4Address("localhost", new byte[] {127, 0, 0, 1});
    static final InetAddress ANY = new Inet4Address("0.0.0.0", new byte[4]);

    String name;
    final byte[] bytes;
    private String canonical;

    InetAddress(String name, byte[] bytes) { this.name = name; this.bytes = bytes; }

    private static InetAddress make(String name, byte[] b, int scope, NetworkInterface on) throws UnknownHostException {
        if (b == null || b.length != 4 && b.length != 16) throw new UnknownHostException("addr is of illegal length");
        if (b.length == 4) return new Inet4Address(name, b.clone());
        for (int i = 0; i < 12; i++) if (b[i] != (i < 10 ? 0 : -1)) return new Inet6Address(name, b.clone(), scope, on);
        return new Inet4Address(name, Arrays.copyOfRange(b, 12, 16));
    }
    /** From what a socket says about itself. */
    static InetAddress of(byte[] b, int scope) { try { return b == null ? ANY : make(null, b, scope, null); } catch (UnknownHostException e) { return ANY; } }

    public static InetAddress getByAddress(byte[] address) throws UnknownHostException { return make(null, address, 0, null); }
    public static InetAddress getByAddress(String host, byte[] address) throws UnknownHostException { return make(host, address, 0, null); }
    static InetAddress getByAddress(String host, byte[] address, int scope, NetworkInterface on) throws UnknownHostException { return make(host, address, scope, on); }

    /** An address in numbers, or null. What follows a % is the interface that it is meant for. */
    private static InetAddress numeric(String s) throws UnknownHostException {
        byte[] b = Net.parse(s);
        if (b == null) return null;
        int at = s.indexOf('%');
        if (at < 0 || b.length == 4) return make(null, b, 0, null);
        String zone = s.substring(at + 1).replace("]", "");
        try { return make(null, b, Integer.parseInt(zone), null); } catch (NumberFormatException e) { }
        NetworkInterface on = null;
        try { on = NetworkInterface.getByName(zone); } catch (SocketException e) { }
        return make(null, b, on == null ? 0 : on.getIndex(), on);
    }
    public static boolean isNumeric(String address) { return Net.parse(address) != null; }
    public static InetAddress parseNumericAddress(String s) {
        try { InetAddress a = s == null || s.isEmpty() ? LOOPBACK : numeric(s); if (a != null) return a; } catch (UnknownHostException e) { }
        throw new IllegalArgumentException("Not a numeric address: " + s);
    }

    public static InetAddress getByName(String host) throws UnknownHostException { return getAllByName(host)[0]; }
    public static InetAddress[] getAllByName(String host) throws UnknownHostException {
        if (host == null || host.isEmpty()) return new InetAddress[] {LOOPBACK};
        InetAddress n = numeric(host);
        if (n != null) return new InetAddress[] {n};
        byte[][] found;
        try { found = Net.lookup(host); }
        catch (ErrnoException e) {
            if (e.errno == OsConstants.EACCES) throw new SecurityException("Permission denied (missing INTERNET permission?)", e);
            found = null;
        }
        if (found == null) throw new UnknownHostException("Unable to resolve host \"" + host + "\": No address associated with hostname");
        InetAddress[] all = new InetAddress[found.length];
        for (int i = 0; i < all.length; i++) all[i] = make(host, found[i], 0, null);
        return all;
    }
    public static InetAddress getLocalHost() throws UnknownHostException { return LOOPBACK; }
    public static InetAddress getLoopbackAddress() { return LOOPBACK; }

    public byte[] getAddress() { return bytes.clone(); }
    public String getHostAddress() { return Net.text(bytes); }
    public String getHostName() {
        if (name == null) { String s = Net.reverse(bytes); name = s == null ? getHostAddress() : s; }
        return name;
    }
    /** The name if it is known already. */
    String knownName() { return name; }
    public String getCanonicalHostName() {
        if (canonical == null) { String s = Net.reverse(bytes); canonical = s == null ? getHostAddress() : s; }
        return canonical;
    }

    public boolean isAnyLocalAddress() { for (byte b : bytes) if (b != 0) return false; return true; }
    public boolean isLoopbackAddress() { return false; }
    public boolean isLinkLocalAddress() { return false; }
    public boolean isSiteLocalAddress() { return false; }
    public boolean isMulticastAddress() { return false; }
    public boolean isMCGlobal() { return false; }
    public boolean isMCNodeLocal() { return false; }
    public boolean isMCLinkLocal() { return false; }
    public boolean isMCSiteLocal() { return false; }
    public boolean isMCOrgLocal() { return false; }

    public boolean isReachable(int timeout) throws IOException { return isReachable(null, 0, timeout); }
    /** Asks with a ping and at TCP port 7 at the same time. An answer of any kind means that somebody is there. */
    public boolean isReachable(NetworkInterface on, int ttl, int timeout) throws IOException {
        if (ttl < 0) throw new IllegalArgumentException("ttl can't be negative");
        if (timeout < 0) throw new IllegalArgumentException("timeout can't be negative");
        FileDescriptor[] ways;
        try { ways = Net.knock(bytes, scope(), ttl); } catch (ErrnoException e) { throw e.rethrowAsSocketException(); }
        try { return Net.answered(ways[0], ways[1], timeout); } finally { for (FileDescriptor f : ways) Net.close(f); }
    }

    int scope() { return 0; }
    @Override public int hashCode() { return bytes.length == 4 ? (bytes[0] & 255) << 24 | (bytes[1] & 255) << 16 | (bytes[2] & 255) << 8 | bytes[3] & 255 : Arrays.hashCode(bytes); }
    @Override public boolean equals(Object o) { return o instanceof InetAddress && Arrays.equals(bytes, ((InetAddress) o).bytes); }
    @Override public String toString() { return (name == null ? "" : name) + "/" + getHostAddress(); }
}
