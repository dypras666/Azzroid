package azz.tls;

import azz.Policy;
import azz.X509;
import java.net.Socket;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.X509ExtendedTrustManager;

/** Trusts chains that lead to an authority: one of those that it was given, or of those that count for the host by the app's network security configuration. */
public final class Trust extends X509ExtendedTrustManager {
    /** Null: what the configuration says. */
    private final Object given;
    private X509Certificate[] issuers;
    Trust(Object given) { this.given = given; }

    private List<X509Certificate> check(X509Certificate[] chain, String kind, String host, boolean named, boolean server) throws CertificateException {
        if (chain == null || chain.length == 0) throw new IllegalArgumentException("null or zero-length chain");
        if (kind == null || kind.isEmpty()) throw new IllegalArgumentException("null or zero-length authentication type");
        if (given == null && !named && server && Policy.differs()) throw new CertificateException("Domain specific configurations require that hostname aware checkServerTrusted(X509Certificate[], String, String) is used");
        long now = System.currentTimeMillis();
        Object p = X509.path(given != null ? given : Policy.trust(host), Certificate.ders(chain), server, now);
        if (p instanceof byte[][]) {
            boolean[] use = chain[0].getKeyUsage();
            // Both sides sign to prove who they are; only the old exchange of keys by RSA did without.
            if (((byte[][]) p).length > 1 && use != null && !use[0] && !(server && kind.startsWith("RSA") && use[2])) throw new CertificateException("KeyUsage does not allow digital signatures");
            return Arrays.asList(Certificate.all((byte[][]) p));
        }
        String s = (String) p, more = s.substring(s.indexOf(' ') + 1);
        if (s.equals("pins")) throw new CertificateException("Pin verification failed");
        if (s.startsWith("expired ")) throw dated(new CertificateExpiredException("Certificate expired at " + new Date(Long.parseLong(more)) + " (compared to " + new Date(now) + ")"));
        if (s.startsWith("early ")) throw dated(new CertificateNotYetValidException("Certificate not valid until " + new Date(Long.parseLong(more)) + " (compared to " + new Date(now) + ")"));
        if (s.startsWith("other ")) throw new CertificateException("Chain validation failed", new CertPathValidatorException(more));
        throw new CertificateException(new CertPathValidatorException("Trust anchor for certification path not found."));
    }
    private static CertificateException dated(CertificateException e) { return new CertificateException("Chain validation failed", new CertPathValidatorException("timestamp check failed", e)); }

    private void check(X509Certificate[] chain, String kind, SSLSession s, String identification, boolean server) throws CertificateException {
        String host = s == null ? null : s.getPeerHost();
        check(chain, kind, host, host != null, server);
        if (server && "HTTPS".equalsIgnoreCase(identification) && (host == null || !HostNames.fits(host, chain[0]))) throw new CertificateException("No subjectAltNames on the certificate match");
    }
    @Override public void checkServerTrusted(X509Certificate[] chain, String kind) throws CertificateException { check(chain, kind, null, false, true); }
    @Override public void checkClientTrusted(X509Certificate[] chain, String kind) throws CertificateException { check(chain, kind, null, false, false); }
    private void socket(X509Certificate[] chain, String kind, Socket s, boolean server) throws CertificateException {
        if (!(s instanceof SSLSocket)) { check(chain, kind, null, false, server); return; }
        SSLSocket t = (SSLSocket) s;
        SSLSession h = t.getHandshakeSession();
        if (h == null) throw new CertificateException("Not in handshake; no session available");
        check(chain, kind, h, t.getSSLParameters().getEndpointIdentificationAlgorithm(), server);
    }
    @Override public void checkServerTrusted(X509Certificate[] chain, String kind, Socket s) throws CertificateException { socket(chain, kind, s, true); }
    @Override public void checkClientTrusted(X509Certificate[] chain, String kind, Socket s) throws CertificateException { socket(chain, kind, s, false); }
    private void engine(X509Certificate[] chain, String kind, SSLEngine e, boolean server) throws CertificateException {
        SSLSession h = e.getHandshakeSession();
        if (h == null) throw new CertificateException("Not in handshake; no session available");
        check(chain, kind, h, e.getSSLParameters().getEndpointIdentificationAlgorithm(), server);
    }
    @Override public void checkServerTrusted(X509Certificate[] chain, String kind, SSLEngine e) throws CertificateException { engine(chain, kind, e, true); }
    @Override public void checkClientTrusted(X509Certificate[] chain, String kind, SSLEngine e) throws CertificateException { engine(chain, kind, e, false); }
    /** Hidden on Android too: the certificates that lead to the authority. */
    public List<X509Certificate> checkServerTrusted(X509Certificate[] chain, String kind, String host) throws CertificateException { return check(chain, kind, host, true, true); }
    public boolean isSameTrustConfiguration(String one, String other) { return given != null || Policy.same(one, other); }

    @Override public synchronized X509Certificate[] getAcceptedIssuers() {
        if (issuers == null) try { issuers = Certificate.all(X509.authorities(given != null ? given : Policy.trust(null))); } catch (CertificateException e) { throw new IllegalStateException(e); }
        return issuers.clone();
    }
}
