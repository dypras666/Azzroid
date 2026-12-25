package android.net;

import azz.Net;
import azz.Sock;
import java.net.InetAddress;

/** Addresses in numbers. Nobody is ever asked for a name. */
public class InetAddresses {
    private InetAddresses() { }
    public static boolean isNumericAddress(String s) { return Net.parse(s) != null; }
    public static InetAddress parseNumericAddress(String s) {
        byte[] b = Net.parse(s);
        if (b == null) throw new IllegalArgumentException("Not a numeric address: " + s);
        return Sock.address(b, 0);
    }
}
