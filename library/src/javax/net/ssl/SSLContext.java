package javax.net.ssl;

import azz.tls.Engines;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;
import java.security.SecureRandom;

public class SSLContext {
    private static SSLContext byDefault;
    private final SSLContextSpi spi;
    private final Provider provider;
    private final String protocol;

    protected SSLContext(SSLContextSpi contextSpi, Provider provider, String protocol) { spi = contextSpi; this.provider = provider; this.protocol = protocol; }
    public static synchronized SSLContext getDefault() throws NoSuchAlgorithmException { if (byDefault == null) byDefault = getInstance("Default"); return byDefault; }
    public static synchronized void setDefault(SSLContext context) { if (context == null) throw new NullPointerException(); byDefault = context; }
    public static SSLContext getInstance(String protocol) throws NoSuchAlgorithmException { return of(Engines.find("SSLContext", protocol), protocol); }
    public static SSLContext getInstance(String protocol, String provider) throws NoSuchAlgorithmException, NoSuchProviderException { return of(Engines.find("SSLContext", protocol, provider), protocol); }
    public static SSLContext getInstance(String protocol, Provider provider) throws NoSuchAlgorithmException { return of(Engines.find("SSLContext", protocol, provider), protocol); }
    private static SSLContext of(Engines e, String protocol) { return new SSLContext((SSLContextSpi) e.spi, e.provider, protocol); }

    public final String getProtocol() { return protocol; }
    public final Provider getProvider() { return provider; }
    public final void init(KeyManager[] km, TrustManager[] tm, SecureRandom random) throws KeyManagementException { spi.engineInit(km, tm, random); }
    public final SSLSocketFactory getSocketFactory() { return spi.engineGetSocketFactory(); }
    public final SSLServerSocketFactory getServerSocketFactory() { return spi.engineGetServerSocketFactory(); }
    public final SSLEngine createSSLEngine() { return spi.engineCreateSSLEngine(); }
    public final SSLEngine createSSLEngine(String peerHost, int peerPort) { return spi.engineCreateSSLEngine(peerHost, peerPort); }
    public final SSLSessionContext getServerSessionContext() { return spi.engineGetServerSessionContext(); }
    public final SSLSessionContext getClientSessionContext() { return spi.engineGetClientSessionContext(); }
    public final SSLParameters getDefaultSSLParameters() { return spi.engineGetDefaultSSLParameters(); }
    public final SSLParameters getSupportedSSLParameters() { return spi.engineGetSupportedSSLParameters(); }
}
