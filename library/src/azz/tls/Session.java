package azz.tls;

import azz.Tls;
import java.security.Principal;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.net.ssl.ExtendedSSLSession;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSessionBindingEvent;
import javax.net.ssl.SSLSessionBindingListener;
import javax.net.ssl.SSLSessionContext;

/** What two sides have agreed on. */
final class Session extends ExtendedSSLSession {
    private final String host, protocol, suite;
    private final int port;
    final X509Certificate[] peers;
    private final X509Certificate[] own;
    private final List<SNIServerName> asked;
    final byte[] id;
    final long made;
    long used;
    private boolean valid;
    Sessions of;
    private final Map<String, Object> values = Collections.synchronizedMap(new LinkedHashMap<>());

    /** That of a connection that did not come about. */
    Session(String host, int port) { this.host = host; this.port = port; protocol = "NONE"; suite = "SSL_NULL_WITH_NULL_NULL"; peers = own = null; asked = Collections.emptyList(); id = new byte[0]; made = used = System.currentTimeMillis(); }
    Session(Object tls, String host, int port, X509Certificate[] own) throws CertificateException {
        this.host = host; this.port = port; this.own = own;
        String p = Tls.protocol(tls), s = Tls.suite(tls), h = Tls.asked(tls);
        protocol = p == null ? "NONE" : p;
        suite = s == null ? "SSL_NULL_WITH_NULL_NULL" : s;
        byte[][] c = Tls.peers(tls);
        peers = c == null ? null : azz.tls.Certificate.all(c);
        asked = h == null ? Collections.emptyList() : Collections.singletonList(new SNIHostName(h));
        new SecureRandom().nextBytes(id = new byte[32]);
        made = used = System.currentTimeMillis();
        valid = true;
    }
    /** How the key was agreed on, as trust managers want to know it. */
    String kind() { int n = suite.indexOf("_WITH_"); return n < 0 ? "GENERIC" : suite.substring(4, n); }

    @Override public byte[] getId() { return id.clone(); }
    @Override public SSLSessionContext getSessionContext() { return isValid() ? of : null; }
    @Override public long getCreationTime() { return made; }
    @Override public long getLastAccessedTime() { return used; }
    @Override public void invalidate() { valid = false; if (of != null) of.remove(this); }
    @Override public boolean isValid() { return valid && (of == null || of.fresh(this)); }
    @Override public void putValue(String name, Object value) {
        if (name == null || value == null) throw new IllegalArgumentException("name == null || value == null");
        Object old = values.put(name, value);
        if (value instanceof SSLSessionBindingListener) ((SSLSessionBindingListener) value).valueBound(new SSLSessionBindingEvent(this, name));
        gone(name, old);
    }
    private void gone(String name, Object old) { if (old instanceof SSLSessionBindingListener) ((SSLSessionBindingListener) old).valueUnbound(new SSLSessionBindingEvent(this, name)); }
    @Override public Object getValue(String name) { if (name == null) throw new IllegalArgumentException("name == null"); return values.get(name); }
    @Override public void removeValue(String name) { if (name == null) throw new IllegalArgumentException("name == null"); gone(name, values.remove(name)); }
    @Override public String[] getValueNames() { synchronized (values) { return values.keySet().toArray(new String[0]); } }
    private X509Certificate[] shown() throws SSLPeerUnverifiedException { if (peers == null || peers.length == 0) throw new SSLPeerUnverifiedException("No peer certificates"); return peers; }
    @Override public Certificate[] getPeerCertificates() throws SSLPeerUnverifiedException { return shown().clone(); }
    @Override public Certificate[] getLocalCertificates() { return own == null ? null : own.clone(); }
    @Override public Principal getPeerPrincipal() throws SSLPeerUnverifiedException { return shown()[0].getSubjectX500Principal(); }
    @Override public Principal getLocalPrincipal() { return own == null || own.length == 0 ? null : own[0].getSubjectX500Principal(); }
    @Override public String getCipherSuite() { return suite; }
    @Override public String getProtocol() { return protocol; }
    @Override public String getPeerHost() { return host; }
    @Override public int getPeerPort() { return port; }
    @Override public int getPacketBufferSize() { return 16709; }
    @Override public int getApplicationBufferSize() { return 16384; }
    @Override public String[] getLocalSupportedSignatureAlgorithms() { return new String[] {"SHA512withRSA", "SHA512withECDSA", "SHA384withRSA", "SHA384withECDSA", "SHA256withRSA", "SHA256withECDSA"}; }
    @Override public String[] getPeerSupportedSignatureAlgorithms() { return new String[0]; }
    @Override public List<SNIServerName> getRequestedServerNames() { return asked; }
    @Override public List<byte[]> getStatusResponses() { return Collections.emptyList(); }
    @Override public String toString() { return "Session(" + made + "|" + suite + ")"; }
}
