package javax.net.ssl;

import java.security.KeyManagementException;
import java.security.SecureRandom;

public abstract class SSLContextSpi {
    public SSLContextSpi() { }
    protected abstract void engineInit(KeyManager[] km, TrustManager[] tm, SecureRandom sr) throws KeyManagementException;
    protected abstract SSLSocketFactory engineGetSocketFactory();
    protected abstract SSLServerSocketFactory engineGetServerSocketFactory();
    protected abstract SSLEngine engineCreateSSLEngine();
    protected abstract SSLEngine engineCreateSSLEngine(String host, int port);
    protected abstract SSLSessionContext engineGetServerSessionContext();
    protected abstract SSLSessionContext engineGetClientSessionContext();
    protected SSLParameters engineGetDefaultSSLParameters() { return ((SSLSocket) socket()).getSSLParameters(); }
    protected SSLParameters engineGetSupportedSSLParameters() { SSLSocket s = socket(); return new SSLParameters(s.getSupportedCipherSuites(), s.getSupportedProtocols()); }
    private SSLSocket socket() { try { return (SSLSocket) engineGetSocketFactory().createSocket(); } catch (java.io.IOException e) { throw new UnsupportedOperationException("Could not obtain parameters", e); } }
}
