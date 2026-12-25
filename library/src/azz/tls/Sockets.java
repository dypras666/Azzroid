package azz.tls;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.SSLSocketFactory;

/** Makes the sockets of a context. */
final class Sockets extends SSLSocketFactory {
    private final Context c;
    Sockets(Context c) { this.c = c; }
    @Override public String[] getDefaultCipherSuites() { return Wishes.SUITES.clone(); }
    @Override public String[] getSupportedCipherSuites() { return Wishes.SUITES.clone(); }
    private Socket above(Socket s, boolean owner, String host, int port) { return new TlsSocket(c, new Wishes(true, c.versions), s, owner, host, port); }
    @Override public Socket createSocket() { return above(new Socket(), true, null, -1); }
    @Override public Socket createSocket(String host, int port) throws IOException { return above(new Socket(host, port), true, host, port); }
    @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException { return above(new Socket(host, port, local, localPort), true, host, port); }
    @Override public Socket createSocket(InetAddress a, int port) throws IOException { return above(new Socket(a, port), true, null, port); }
    @Override public Socket createSocket(InetAddress a, int port, InetAddress local, int localPort) throws IOException { return above(new Socket(a, port, local, localPort), true, null, port); }
    @Override public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
        if (s == null) throw new NullPointerException("socket");
        if (!s.isConnected()) throw new SocketException("Socket is not connected.");
        return above(s, autoClose, host, port);
    }
    @Override public Socket createSocket(Socket s, InputStream consumed, boolean autoClose) throws IOException { throw new UnsupportedOperationException(); }
}
