package azz.tls;

import azz.Tls;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import javax.net.ssl.SNIMatcher;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLParameters;

/** What sockets, server sockets and engines can be told about their connections. */
final class Wishes implements Cloneable {
    static final String[] SUITES = Tls.suites(), PROTOCOLS = {"TLSv1.2", "TLSv1.3"};
    /** Android knows these too, so apps may ask for them, but nobody should speak them any more: they are never used. */
    private static final Set<String> OLD_PROTOCOLS = Set.of("SSLv3", "TLSv1", "TLSv1.1"), OLD_SUITES = Set.of(
        "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA", "TLS_ECDHE_ECDSA_WITH_AES_256_CBC_SHA", "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA", "TLS_ECDHE_RSA_WITH_AES_256_CBC_SHA", "TLS_ECDHE_ECDSA_WITH_AES_128_CBC_SHA256", "TLS_ECDHE_RSA_WITH_AES_128_CBC_SHA256",
        "TLS_RSA_WITH_AES_128_CBC_SHA", "TLS_RSA_WITH_AES_256_CBC_SHA", "TLS_RSA_WITH_AES_128_GCM_SHA256", "TLS_RSA_WITH_AES_256_GCM_SHA384", "SSL_RSA_WITH_3DES_EDE_CBC_SHA", "TLS_RSA_WITH_3DES_EDE_CBC_SHA",
        "TLS_PSK_WITH_AES_128_CBC_SHA", "TLS_PSK_WITH_AES_256_CBC_SHA", "TLS_ECDHE_PSK_WITH_AES_128_CBC_SHA", "TLS_ECDHE_PSK_WITH_AES_256_CBC_SHA", "TLS_ECDHE_PSK_WITH_CHACHA20_POLY1305_SHA256", "TLS_EMPTY_RENEGOTIATION_INFO_SCSV", "TLS_FALLBACK_SCSV");

    String[] protocols, suites = SUITES, applications = new String[0];
    boolean client, need, want, creation = true, order;
    /** "HTTPS" if the trust manager has to look at the host name too. */
    String identification;
    /** Null if nobody has said anything about it. */
    List<SNIServerName> names;
    Collection<SNIMatcher> matchers;

    Wishes(boolean client, int versions) { this.client = client; protocols = versions == Tls.V12 ? new String[] {"TLSv1.2"} : PROTOCOLS; }
    Wishes copy() { try { return (Wishes) clone(); } catch (CloneNotSupportedException e) { throw new AssertionError(e); } }

    void suites(String[] s) {
        if (s == null) throw new IllegalArgumentException("cipherSuites == null");
        for (int i = 0; i < s.length; i++) {
            if (s[i] == null) throw new IllegalArgumentException("cipherSuites[" + i + "] == null");
            if (!Arrays.asList(SUITES).contains(s[i]) && !OLD_SUITES.contains(s[i])) throw new IllegalArgumentException("cipherSuite " + s[i] + " is not supported.");
        }
        suites = s.clone();
    }
    void protocols(String[] p) {
        if (p == null) throw new IllegalArgumentException("protocols == null");
        for (int i = 0; i < p.length; i++) {
            if (p[i] == null) throw new IllegalArgumentException("protocols[" + i + "] == null");
            if (!Arrays.asList(PROTOCOLS).contains(p[i]) && !OLD_PROTOCOLS.contains(p[i])) throw new IllegalArgumentException("protocol " + p[i] + " is not supported");
        }
        protocols = p.clone();
    }
    /** The bits that the engine wants. */
    int versions() { List<String> p = Arrays.asList(protocols); return (p.contains("TLSv1.2") ? Tls.V12 : 0) | (p.contains("TLSv1.3") ? Tls.V13 : 0); }
    /** Nobody can choose among the suites of TLS 1.3: as on Android they are always on. */
    String[] usable() {
        List<String> r = new java.util.ArrayList<>();
        for (String s : SUITES) if (!s.contains("_WITH_")) r.add(s);
        for (String s : suites) if (s.contains("_WITH_") && !r.contains(s)) r.add(s);
        return r.toArray(new String[0]);
    }
    void need(boolean n) { need = n; want = false; }
    void want(boolean w) { want = w; need = false; }

    SSLParameters show(SSLParameters p) {
        if (need) p.setNeedClientAuth(true); else p.setWantClientAuth(want);
        p.setApplicationProtocols(applications);
        p.setEndpointIdentificationAlgorithm(identification);
        p.setUseCipherSuitesOrder(order);
        p.setServerNames(names);
        p.setSNIMatchers(matchers);
        return p;
    }
    SSLParameters show() { return show(new SSLParameters(suites, protocols)); }
    void set(SSLParameters p) {
        if (p.getCipherSuites() != null) suites(p.getCipherSuites());
        if (p.getProtocols() != null) protocols(p.getProtocols());
        if (p.getNeedClientAuth()) need(true); else want(p.getWantClientAuth());
        applications = p.getApplicationProtocols();
        for (String s : applications) if (s.length() > 255) throw new IllegalArgumentException("Protocol name too long: " + s);
        identification = p.getEndpointIdentificationAlgorithm();
        order = p.getUseCipherSuitesOrder();
        if (p.getServerNames() != null) names = Collections.unmodifiableList(p.getServerNames());
        if (p.getSNIMatchers() != null) matchers = p.getSNIMatchers();
    }
}
