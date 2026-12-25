package azz.http;

import java.net.IDN;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.util.Locale;

/** The server that a URL means, and what to ask it for. */
final class Site {
    final boolean secure;
    /** In small letters and ASCII, an IPv6 address without its brackets. */
    final String host;
    final int port;

    Site(URL u) throws UnknownHostException, MalformedURLException {
        secure = u.getProtocol().equals("https");
        port = u.getPort() == -1 ? standard(secure) : u.getPort();
        if (port < 1 || port > 65535) throw new MalformedURLException("Invalid URL: INVALID_PORT for " + u);
        String h = u.getHost() == null ? "" : Escapes.decode(u.getHost());
        if (h.startsWith("[") && h.endsWith("]")) {
            host = h.substring(1, h.length() - 1).toLowerCase(Locale.US);
            int zone = host.indexOf('%');
            boolean good = host.indexOf(':') >= 0 && azz.Net.parse(zone < 0 ? host : host.substring(0, zone)) != null;
            // It goes into the request, where nothing may end the line.
            for (int i = zone; i >= 0 && ++i < host.length(); ) { char c = host.charAt(i); good &= c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c == '.' || c == '_' || c == '-'; }
            if (!good) throw new UnknownHostException("Invalid host: " + u);
        } else {
            try { h = IDN.toASCII(h).toLowerCase(Locale.US); } catch (IllegalArgumentException e) { h = ""; }
            for (int i = 0; i < h.length(); i++) if (h.charAt(i) <= 32 || h.charAt(i) >= 127 || "#%/:?@[\\]".indexOf(h.charAt(i)) >= 0) h = "";
            if (h.isEmpty()) throw new UnknownHostException("Invalid host: " + u);
            host = h;
        }
    }
    static int standard(boolean secure) { return secure ? 443 : 80; }
    boolean same(Site s) { return secure == s.secure && port == s.port && host.equals(s.host); }
    /** The zone of an IPv6 address means nothing to anybody else. */
    private String bare() { int zone = host.indexOf('%'); return host.indexOf(':') >= 0 ? "[" + (zone < 0 ? host : host.substring(0, zone)) + "]" : host; }
    /** For the header Host: the port only if it is not the usual one. */
    @Override public String toString() { return port == standard(secure) ? bare() : hostAndPort(); }
    String hostAndPort() { return bare() + ":" + port; }

    /** The path and the query with everything escaped that would break a request in two or that servers do not take. */
    static String target(URL u) {
        String path = Escapes.encode(u.getPath() == null ? "" : u.getPath().replace('\\', '/'), "\"<>^`{}|?#"), query = u.getQuery();
        return (path.startsWith("/") ? path : "/" + path) + (query == null ? "" : "?" + Escapes.encode(query, "\"'<>#"));
    }
    /** The address for handlers of cookies and proxies. They get no broken one: what a URI does not allow becomes an escape. */
    static URI uri(URL u, Site s) {
        String start = (s.secure ? "https://" : "http://") + s, target = target(u);
        try { return new URI(start + target); } catch (URISyntaxException e) { }
        StringBuilder b = new StringBuilder(start);
        for (int i = 0; i < target.length(); i++) { char c = target.charAt(i); if (c == '%' ? Escapes.at(target, i) : "[]\\^`{|}\"<>".indexOf(c) < 0) b.append(c); else Escapes.put(b, new byte[] {(byte) c}); }
        try { return new URI(b.toString()); } catch (URISyntaxException e) { return URI.create((s.secure ? "https:" : "http:") + "//localhost/"); }
    }
}
