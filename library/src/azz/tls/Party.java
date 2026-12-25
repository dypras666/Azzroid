package azz.tls;

import azz.Tls;
import java.net.Socket;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SNIMatcher;
import javax.net.ssl.SNIServerName;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;

/** One side of a connection: what sockets and engines have in common. */
final class Party {
    final Context context;
    final Wishes wishes;
    /** Null until the handshake begins. */
    Object tls;
    /** The host that the app wants to talk to, as it has written it. Null if it has only given an address. */
    String host;
    int port = -1;
    private Context.Identity own;
    /** The session that is being agreed on, and the one that has been. */
    Session half, session;

    Party(Context context, Wishes wishes) { this.context = context; this.wishes = wishes; }

    /** Hosts that a client may name to a server: no addresses, and nothing that is only a word. */
    private static boolean sayable(String h) { return h != null && (h.equalsIgnoreCase("localhost") || h.indexOf('.') >= 0) && !h.endsWith(".") && h.indexOf('\0') < 0 && h.indexOf(':') < 0 && azz.Net.parse(h) == null; }
    /** The names to say, which the app may see and change. */
    List<SNIServerName> names() {
        if (wishes.names != null || !wishes.client) return wishes.names;
        try { return sayable(host) ? Collections.singletonList(new SNIHostName(host)) : null; } catch (IllegalArgumentException e) { return null; }
    }
    void begin(Socket s, SSLEngine e, String fallback) throws SSLException {
        own = context.prepare(wishes, s, e);
        if (!wishes.client) { tls = Tls.accept(own.settings); return; }
        String say = null;
        List<SNIServerName> l = names();
        if (l != null) for (SNIServerName n : l) if (n instanceof SNIHostName) say = ((SNIHostName) n).getAsciiName();
        tls = Tls.connect(own.settings, say != null ? say : host != null ? host : fallback == null ? "" : fallback, say != null);
    }
    int state() { return Tls.state(tls); }

    /** Let the trust manager look at the other side's certificates. If this throws, only the reason goes to the other side. */
    void judge(Socket s, SSLEngine e, String shown) throws SSLHandshakeException {
        try {
            half = new Session(tls, shown, port, own.chain);
            if (half.peers == null || half.peers.length == 0) throw new CertificateException("No peer certificates");
            X509TrustManager t = context.trust;
            if (t == null) throw new CertificateException("No X.509 TrustManager");
            X509Certificate[] chain = half.peers.clone();
            String kind = half.kind();
            if (t instanceof X509ExtendedTrustManager) {
                X509ExtendedTrustManager x = (X509ExtendedTrustManager) t;
                if (e != null) { if (wishes.client) x.checkServerTrusted(chain, kind, e); else x.checkClientTrusted(chain, kind, e); }
                else if (wishes.client) x.checkServerTrusted(chain, kind, s); else x.checkClientTrusted(chain, kind, s);
            } else if (wishes.client) t.checkServerTrusted(chain, kind); else t.checkClientTrusted(chain, kind);
        } catch (Throwable x) {
            Tls.refuse(tls, x instanceof CertificateException ? Tls.CERTIFICATE_UNKNOWN : Tls.BAD_CERTIFICATE);
            half = null;
            if (x instanceof Error) throw (Error) x;
            // As on Android: whatever goes wrong here is a fault of the certificate.
            CertificateException c = x instanceof CertificateException ? (CertificateException) x : new CertificateException(x);
            throw because(c.getMessage(), c);
        }
        Tls.approve(tls);
    }
    static SSLHandshakeException because(String message, Throwable cause) { SSLHandshakeException e = new SSLHandshakeException(message); e.initCause(cause); return e; }

    /** The handshake is over. */
    void done(String shown) throws SSLException {
        if (!wishes.client && wishes.matchers != null && !wishes.matchers.isEmpty()) {
            String asked = Tls.asked(tls);
            if (asked != null) {
                boolean ok = false;
                for (SNIMatcher m : wishes.matchers) if (m.getType() == 0 && m.matches(new SNIHostName(asked))) ok = true;
                if (!ok) throw new SSLHandshakeException("Unrecognized server name indication");
            }
        }
        try { session = half != null ? half : new Session(tls, shown, port, own.chain); } catch (CertificateException e) { throw because(e.getMessage(), e); }
        half = null;
        (wishes.client ? context.clients : context.servers).add(session);
    }
    /** Null before the end of the handshake, and empty if there is none. */
    String application() { if (session == null) return null; String a = Tls.alpn(tls); return a == null ? "" : a; }
}
