package same;

import java.io.*;
import java.net.*;
import javax.net.*;

/** The factories for plain sockets. */
class Factories {
    static void run(Out o) throws Exception {
        InetAddress me = InetAddress.getLoopbackAddress(); SocketFactory f = SocketFactory.getDefault(); ServerSocketFactory g = ServerSocketFactory.getDefault(); o.p("one", (f == SocketFactory.getDefault()) + " " + (g == ServerSocketFactory.getDefault()));
        ServerSocket at = g.createServerSocket(0, 5, me); int port = at.getLocalPort(); o.p("server", at.isBound() + " " + at.getInetAddress()); ServerSocket no = g.createServerSocket(); o.p("unbound", no.isBound()); no.close(); no = g.createServerSocket(0); o.p("any", no.isBound()); no.close(); no = g.createServerSocket(0, 3); o.p("any", no.isBound()); no.close();
        Socket s = f.createSocket(); o.p("unconnected", s.isConnected() + " " + s.getClass().getName()); s.connect(at.getLocalSocketAddress()); at.accept().close(); s.close();
        Socket[] all = {f.createSocket("127.0.0.1", port), f.createSocket(me, port), f.createSocket("127.0.0.1", port, me, 0), f.createSocket(me, port, me, 0)}; for (Socket x : all) { Socket y = at.accept(); y.getOutputStream().write(65); o.p("connected", x.getInputStream().read() + " " + (x.getLocalPort() == y.getPort())); x.close(); y.close(); } at.close();
        o.t("nobody", () -> { try { f.createSocket(me, port); return "somebody"; } catch (ConnectException e) { return "refused"; } });
        SocketFactory own = new SocketFactory() {
            public Socket createSocket(String h, int p) { return null; } public Socket createSocket(String h, int p, InetAddress a, int q) { return null; } public Socket createSocket(InetAddress h, int p) { return null; } public Socket createSocket(InetAddress h, int p, InetAddress a, int q) { return null; }
        };
        try { own.createSocket(); } catch (SocketException e) { o.p("own", e + " " + e.getCause()); }
        ServerSocketFactory other = new ServerSocketFactory() { public ServerSocket createServerSocket(int p) { return null; } public ServerSocket createServerSocket(int p, int b) { return null; } public ServerSocket createServerSocket(int p, int b, InetAddress a) { return null; } };
        o.t("other", () -> other.createServerSocket());
    }
}
