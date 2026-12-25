package android.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import javax.net.SocketFactory;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import azz.tls.HostNames;
import azz.tls.TlsSocket;

/** Old: sockets that look at the host name themselves. */
@Deprecated
public class SSLCertificateSocketFactory extends SSLSocketFactory {
    private final int timeout;
    private TrustManager[] trust;
    private KeyManager[] keys;
    private byte[] alpn;
    private SSLSocketFactory of;

    @Deprecated public SSLCertificateSocketFactory(int handshakeTimeoutMillis) { timeout = handshakeTimeoutMillis; }
    public static SocketFactory getDefault(int handshakeTimeoutMillis) { return new SSLCertificateSocketFactory(handshakeTimeoutMillis); }
    public static SSLSocketFactory getDefault(int handshakeTimeoutMillis, SSLSessionCache cache) { return new SSLCertificateSocketFactory(handshakeTimeoutMillis); }
    /** On Android this one checks nothing only on phones for developers; everywhere else it is as strict as the others. */
    public static SSLSocketFactory getInsecure(int handshakeTimeoutMillis, SSLSessionCache cache) { return new SSLCertificateSocketFactory(handshakeTimeoutMillis); }
    private synchronized SSLSocketFactory of() {
        if (of == null) try { SSLContext c = SSLContext.getInstance("TLS"); c.init(keys, trust, null); of = c.getSocketFactory(); } catch (NoSuchAlgorithmException | KeyManagementException e) { throw new IllegalStateException(e); }
        return of;
    }
    public synchronized void setTrustManagers(TrustManager[] trustManager) { trust = trustManager; of = null; }
    public synchronized void setKeyManagers(KeyManager[] keyManagers) { keys = keyManagers; of = null; }
    public void setAlpnProtocols(byte[][] protocols) {
        int n = 0;
        for (byte[] p : protocols) { if (p.length == 0 || p.length > 255) throw new IllegalArgumentException("s.length == 0 || s.length > 255: " + p.length); n += p.length + 1; }
        byte[] r = new byte[n];
        n = 0;
        for (byte[] p : protocols) { r[n++] = (byte) p.length; System.arraycopy(p, 0, r, n, p.length); n += p.length; }
        alpn = r;
    }
    public void setNpnProtocols(byte[][] npnProtocols) { }
    public byte[] getNpnSelectedProtocol(Socket socket) { return null; }
    public byte[] getAlpnSelectedProtocol(Socket socket) { return own(socket).getAlpnSelectedProtocol(); }
    public void setUseSessionTickets(Socket socket, boolean useSessionTickets) { own(socket).setUseSessionTickets(useSessionTickets); }
    public void setHostname(Socket socket, String hostName) { own(socket).setHostname(hostName); }
    private static TlsSocket own(Socket s) { if (!(s instanceof TlsSocket)) throw new IllegalArgumentException("Socket not created by this factory: " + s); return (TlsSocket) s; }

    private Socket made(Socket s) { if (alpn != null) own(s).setAlpnProtocols(alpn); return s; }
    /** Shake hands now, and see whether it is the right host. */
    private Socket checked(Socket s, String host) throws IOException {
        made(s);
        boolean good = false;
        try {
            int t = s.getSoTimeout();
            s.setSoTimeout(timeout);
            ((SSLSocket) s).startHandshake();
            s.setSoTimeout(t);
            if (!HostNames.INSTANCE.verify(host, ((SSLSocket) s).getSession())) throw new SSLPeerUnverifiedException("Cannot verify hostname: " + host);
            good = true;
            return s;
        } finally { if (!good) s.close(); }
    }
    @Override public Socket createSocket(Socket k, String host, int port, boolean close) throws IOException { return checked(of().createSocket(k, host, port, close), host); }
    @Override public Socket createSocket() throws IOException { return made(of().createSocket()); }
    @Override public Socket createSocket(InetAddress addr, int port, InetAddress localAddr, int localPort) throws IOException { return made(of().createSocket(addr, port, localAddr, localPort)); }
    @Override public Socket createSocket(InetAddress addr, int port) throws IOException { return made(of().createSocket(addr, port)); }
    @Override public Socket createSocket(String host, int port, InetAddress localAddr, int localPort) throws IOException { return checked(of().createSocket(host, port, localAddr, localPort), host); }
    @Override public Socket createSocket(String host, int port) throws IOException { return checked(of().createSocket(host, port), host); }
    @Override public String[] getDefaultCipherSuites() { return of().getSupportedCipherSuites(); }
    @Override public String[] getSupportedCipherSuites() { return of().getSupportedCipherSuites(); }
}
