package azz.tls;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;

/** Makes the sockets that wait for others. */
final class ServerSockets extends SSLServerSocketFactory {
    private final Context c;
    ServerSockets(Context c) { this.c = c; }
    @Override public String[] getDefaultCipherSuites() { return Wishes.SUITES.clone(); }
    @Override public String[] getSupportedCipherSuites() { return Wishes.SUITES.clone(); }
    @Override public ServerSocket createServerSocket() throws IOException { return new Waiting(c); }
    @Override public ServerSocket createServerSocket(int port) throws IOException { return new Waiting(c, port, 50, null); }
    @Override public ServerSocket createServerSocket(int port, int backlog) throws IOException { return new Waiting(c, port, backlog, null); }
    @Override public ServerSocket createServerSocket(int port, int backlog, InetAddress a) throws IOException { return new Waiting(c, port, backlog, a); }

    private static final class Waiting extends SSLServerSocket {
        private final Context c;
        private final Wishes w;
        Waiting(Context c) throws IOException { this.c = c; w = new Wishes(false, c.versions); }
        Waiting(Context c, int port, int backlog, InetAddress a) throws IOException { super(port, backlog, a); this.c = c; w = new Wishes(false, c.versions); }
        /** Hands are only shaken when somebody reads or writes, so that one slow caller does not stop the others. */
        @Override public Socket accept() throws IOException { Socket s = new Socket(); implAccept(s); return new TlsSocket(c, w.copy(), s, true, null, s.getPort()); }
        @Override public String[] getSupportedCipherSuites() { return Wishes.SUITES.clone(); }
        @Override public String[] getEnabledCipherSuites() { return w.suites.clone(); }
        @Override public void setEnabledCipherSuites(String[] s) { w.suites(s); }
        @Override public String[] getSupportedProtocols() { return Wishes.PROTOCOLS.clone(); }
        @Override public String[] getEnabledProtocols() { return w.protocols.clone(); }
        @Override public void setEnabledProtocols(String[] p) { w.protocols(p); }
        @Override public void setUseClientMode(boolean on) { w.client = on; }
        @Override public boolean getUseClientMode() { return w.client; }
        @Override public void setNeedClientAuth(boolean on) { w.need(on); }
        @Override public boolean getNeedClientAuth() { return w.need; }
        @Override public void setWantClientAuth(boolean on) { w.want(on); }
        @Override public boolean getWantClientAuth() { return w.want; }
        @Override public void setEnableSessionCreation(boolean on) { w.creation = on; }
        @Override public boolean getEnableSessionCreation() { return w.creation; }
        @Override public SSLParameters getSSLParameters() { return w.show(); }
        @Override public void setSSLParameters(SSLParameters p) { w.set(p); }
    }
}
