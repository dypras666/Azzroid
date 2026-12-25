package azz.tls;

import azz.Net;
import java.security.cert.Certificate;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSession;

/** Is a certificate really that of the host? The verifier that apps get when they do not bring their own. Only the alternative names count, never the common one. */
public final class HostNames implements HostnameVerifier {
    public static final HostNames INSTANCE = new HostNames();
    @Override public boolean verify(String host, SSLSession session) {
        try {
            Certificate[] c = session.getPeerCertificates();
            return c.length > 0 && c[0] instanceof X509Certificate && fits(host, (X509Certificate) c[0]);
        } catch (SSLException e) { return false; }
    }
    static boolean fits(String host, X509Certificate c) {
        if (host == null) return false;
        Collection<List<?>> names;
        try { names = c.getSubjectAlternativeNames(); } catch (CertificateParsingException e) { return false; }
        if (names == null) return false;
        // Addresses may come in brackets, as in URLs.
        byte[] a = Net.parse(host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host);
        for (List<?> n : names) {
            if (n.size() < 2 || !(n.get(1) instanceof String)) continue;
            int kind = (Integer) n.get(0);
            String s = (String) n.get(1);
            if (a != null ? kind == 7 && Arrays.equals(a, Net.parse(s)) : kind == 2 && matches(host, s)) return true;
        }
        return false;
    }
    /** A star stands for exactly one label, the first one. */
    private static boolean matches(String host, String name) {
        if (!proper(host) || !proper(name)) return false;
        host = host.toLowerCase(Locale.US);
        name = name.toLowerCase(Locale.US);
        if (!host.endsWith(".")) host += ".";
        if (!name.endsWith(".")) name += ".";
        if (name.indexOf('*') < 0) return host.equals(name);
        if (!name.startsWith("*.") || name.indexOf('*', 1) >= 0 || name.length() < 3 || !host.endsWith(name.substring(1))) return false;
        int first = host.length() - name.length() + 1;
        return first > 0 && host.lastIndexOf('.', first - 1) < 0;
    }
    private static boolean proper(String s) {
        if (s.isEmpty() || s.startsWith(".") || s.endsWith("..")) return false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) <= ' ' || s.charAt(i) > '~') return false;
        return true;
    }
}
