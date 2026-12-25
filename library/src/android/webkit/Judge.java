package android.webkit;

import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;

/** Judges the certificates of web servers as the system does, but remembers the last one, and lets one pass that the app has accepted in spite of its faults. */
final class Judge extends X509ExtendedTrustManager implements HostnameVerifier {
    /** What the server of this thread's last new connection has shown. */
    static final ThreadLocal<X509Certificate> SHOWN = new ThreadLocal<>();
    private static Judge strict;

    private final X509Certificate accepted;
    private final X509ExtendedTrustManager system;
    private final HostnameVerifier names = azz.tls.HostNames.INSTANCE;
    private final SSLSocketFactory factory;

    private Judge(X509Certificate accepted) throws GeneralSecurityException {
        this.accepted = accepted;
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        system = (X509ExtendedTrustManager) f.getTrustManagers()[0];
        SSLContext x = SSLContext.getInstance("TLS");
        x.init(null, new TrustManager[] {this}, null);
        factory = x.getSocketFactory();
    }
    /** `accepted` may be null. If it is not, the connection is not shared with anybody who has not been asked. */
    static void watch(HttpsURLConnection c, X509Certificate accepted) throws GeneralSecurityException {
        Judge j;
        synchronized (Judge.class) { j = accepted != null ? new Judge(accepted) : strict != null ? strict : (strict = new Judge(null)); }
        SHOWN.remove();
        c.setSSLSocketFactory(j.factory);
        c.setHostnameVerifier(j);
    }

    private boolean passes(X509Certificate[] chain) { SHOWN.set(chain[0]); return chain[0].equals(accepted); }
    @Override public void checkServerTrusted(X509Certificate[] c, String type) throws CertificateException { if (!passes(c)) system.checkServerTrusted(c, type); }
    @Override public void checkServerTrusted(X509Certificate[] c, String type, Socket s) throws CertificateException { if (!passes(c)) system.checkServerTrusted(c, type, s); }
    @Override public void checkServerTrusted(X509Certificate[] c, String type, SSLEngine e) throws CertificateException { if (!passes(c)) system.checkServerTrusted(c, type, e); }
    @Override public void checkClientTrusted(X509Certificate[] c, String type) throws CertificateException { system.checkClientTrusted(c, type); }
    @Override public void checkClientTrusted(X509Certificate[] c, String type, Socket s) throws CertificateException { system.checkClientTrusted(c, type, s); }
    @Override public void checkClientTrusted(X509Certificate[] c, String type, SSLEngine e) throws CertificateException { system.checkClientTrusted(c, type, e); }
    @Override public X509Certificate[] getAcceptedIssuers() { return system.getAcceptedIssuers(); }
    @Override public boolean verify(String host, SSLSession s) {
        if (names.verify(host, s)) return true;
        try { return s.getPeerCertificates()[0].equals(accepted); } catch (SSLPeerUnverifiedException e) { return false; }
    }
}
