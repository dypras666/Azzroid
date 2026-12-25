package javax.net.ssl;

import java.net.HttpURLConnection;
import java.net.URL;
import java.security.Principal;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Optional;

/** An HTTP request over TLS. What URL.openConnection() returns is azz.http.HttpsConnection. */
public abstract class HttpsURLConnection extends HttpURLConnection {
    private static HostnameVerifier defaultVerifier;
    private static SSLSocketFactory defaultFactory;
    protected HostnameVerifier hostnameVerifier = getDefaultHostnameVerifier();
    private SSLSocketFactory factory = getDefaultSSLSocketFactory();

    protected HttpsURLConnection(URL u) { super(u); }
    public abstract String getCipherSuite();
    public abstract Certificate[] getLocalCertificates();
    public abstract Certificate[] getServerCertificates() throws SSLPeerUnverifiedException;
    private static Principal subject(Certificate[] c) { return c == null || c.length == 0 ? null : ((X509Certificate) c[0]).getSubjectX500Principal(); }
    public Principal getPeerPrincipal() throws SSLPeerUnverifiedException { return subject(getServerCertificates()); }
    public Principal getLocalPrincipal() { return subject(getLocalCertificates()); }
    public Optional<SSLSession> getSSLSession() { throw new UnsupportedOperationException(); }

    public static synchronized void setDefaultHostnameVerifier(HostnameVerifier v) { if (v == null) throw new IllegalArgumentException("no default HostnameVerifier specified"); defaultVerifier = v; }
    public static synchronized HostnameVerifier getDefaultHostnameVerifier() { return defaultVerifier == null ? defaultVerifier = azz.tls.HostNames.INSTANCE : defaultVerifier; }
    public void setHostnameVerifier(HostnameVerifier v) { if (v == null) throw new IllegalArgumentException("no HostnameVerifier specified"); hostnameVerifier = v; }
    public HostnameVerifier getHostnameVerifier() { return hostnameVerifier; }
    public static synchronized void setDefaultSSLSocketFactory(SSLSocketFactory f) { if (f == null) throw new IllegalArgumentException("no default SSLSocketFactory specified"); defaultFactory = f; }
    public static synchronized SSLSocketFactory getDefaultSSLSocketFactory() { return defaultFactory == null ? defaultFactory = (SSLSocketFactory) SSLSocketFactory.getDefault() : defaultFactory; }
    public void setSSLSocketFactory(SSLSocketFactory f) { if (f == null) throw new IllegalArgumentException("no SSLSocketFactory specified"); factory = f; }
    public SSLSocketFactory getSSLSocketFactory() { return factory; }
}
