package java.net;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Connections by way of a SOCKS 5 proxy (RFC 1928 and 1929). */
final class Socks {
    static void connect(Socket s, InetSocketAddress proxy, InetSocketAddress to, int timeout) throws IOException {
        InetAddress at = proxy.getAddress() != null ? proxy.getAddress() : InetAddress.getByName(proxy.getHostString());
        s.direct(new InetSocketAddress(at, proxy.getPort()), timeout);
        int before = s.getSoTimeout();
        s.setSoTimeout(timeout);
        DataInputStream in = new DataInputStream(s.getInputStream());
        OutputStream out = s.getOutputStream();
        out.write(new byte[] {5, 2, 0, 2});
        if (in.readUnsignedByte() != 5) throw new SocketException("Malformed reply from SOCKS server");
        int how = in.readUnsignedByte();
        if (how == 2) {
            PasswordAuthentication who = Authenticator.requestPasswordAuthentication(proxy.getHostString(), at, proxy.getPort(), "SOCKS5", "SOCKS authentication", null);
            if (who == null) throw new SocketException("SOCKS : authentication failed");
            byte[] u = who.getUserName().getBytes(StandardCharsets.UTF_8), p = new String(who.getPassword()).getBytes(StandardCharsets.UTF_8), b = new byte[3 + u.length + p.length];
            if (u.length > 255 || p.length > 255) throw new SocketException("SOCKS : user name or password is too long");
            b[0] = 1;
            b[1] = (byte) u.length;
            System.arraycopy(u, 0, b, 2, u.length);
            b[2 + u.length] = (byte) p.length;
            System.arraycopy(p, 0, b, 3 + u.length, p.length);
            out.write(b);
            in.readUnsignedByte();
            if (in.readUnsignedByte() != 0) throw new SocketException("SOCKS : authentication failed");
        } else if (how != 0) throw new SocketException("SOCKS : No acceptable methods");
        byte[] a = to.isUnresolved() ? to.getHostString().getBytes(StandardCharsets.UTF_8) : to.getAddress().bytes;
        // Its length is a single byte.
        if (a.length > 255) throw new SocketException("SOCKS : host name is too long");
        byte[] b = new byte[(to.isUnresolved() ? 5 : 4) + a.length + 2];
        b[0] = 5;
        b[1] = 1;
        int n = 3;
        b[n++] = (byte) (to.isUnresolved() ? 3 : a.length == 4 ? 1 : 4);
        if (to.isUnresolved()) b[n++] = (byte) a.length;
        System.arraycopy(a, 0, b, n, a.length);
        b[b.length - 2] = (byte) (to.getPort() >> 8);
        b[b.length - 1] = (byte) to.getPort();
        out.write(b);
        if (in.readUnsignedByte() != 5) throw new SocketException("Malformed reply from SOCKS server");
        int error = in.readUnsignedByte();
        if (error != 0) {
            String[] why = {"SOCKS server general failure", "SOCKS: Connection not allowed by ruleset", "SOCKS: Network unreachable", "SOCKS: Host unreachable", "SOCKS: Connection refused", "SOCKS: TTL expired", "SOCKS: Command not supported", "SOCKS: address type not supported"};
            throw new SocketException(error <= why.length ? why[error - 1] : "SOCKS error " + error);
        }
        in.readUnsignedByte();
        int kind = in.readUnsignedByte();
        in.readFully(new byte[(kind == 1 ? 4 : kind == 4 ? 16 : in.readUnsignedByte()) + 2]);
        s.setSoTimeout(before);
    }
}
