package java.net;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

/** Knows how the addresses of one protocol are written and how to connect to them. */
public abstract class URLStreamHandler {
    protected abstract URLConnection openConnection(URL u) throws IOException;
    protected URLConnection openConnection(URL u, Proxy p) throws IOException { throw new UnsupportedOperationException("Method not implemented."); }
    protected int getDefaultPort() { return -1; }

    /**
     * Read what follows the protocol, from `start` up to the fragment at `limit`. What the URL has already is that of its context.
     * As on Android: a backslash ends the host too, "." and ".." always go, and a query alone keeps the path.
     */
    protected void parseURL(URL u, String spec, int start, int limit) {
        String authority = u.getAuthority(), user = u.getUserInfo(), host = u.getHost(), path = u.getPath(), query = u.getQuery();
        int port = u.getPort(), mark = start < limit ? spec.indexOf('?', start) : -1;
        boolean asks = mark >= 0 && mark < limit;
        if (asks) { query = spec.substring(mark + 1, limit); limit = mark; }
        if (start + 2 <= limit && spec.startsWith("//", start)) {
            int end = start += 2;
            while (end < limit && spec.charAt(end) != '/' && spec.charAt(end) != '\\') end++;
            host = authority = spec.substring(start, end);
            user = null;
            port = -1;
            int at = authority.indexOf('@');
            // More than one @ is no server, so that nobody takes a wrong part for the host.
            if (at >= 0 && at != authority.lastIndexOf('@')) host = "";
            else if (at >= 0) { user = authority.substring(0, at); host = authority.substring(at + 1); }
            int colon = host.indexOf(':');
            if (host.startsWith("[")) {
                colon = host.indexOf(']') + 1;
                if (colon <= 3 || colon < host.length() && host.charAt(colon) != ':') throw new IllegalArgumentException("Invalid authority field: " + authority);
                String ip = host.substring(1, colon - 1);
                if (ip.indexOf(':') < 0 || !InetAddress.isNumeric(ip)) throw new IllegalArgumentException("Invalid host: [" + ip + "]");
            }
            if (colon >= 0 && colon < host.length()) {
                String number = host.substring(colon + 1);
                if (!number.isEmpty()) {
                    if (number.charAt(0) < '0' || number.charAt(0) > '9') throw new IllegalArgumentException("invalid port: " + number);
                    port = Integer.parseInt(number);
                }
                host = host.substring(0, colon);
            }
            path = "";
            if (!asks) query = null;
            start = end;
        }
        if (start < limit) {
            String rest = spec.substring(start, limit);
            if (rest.charAt(0) != '/' && rest.charAt(0) != '\\') {
                int dir = path == null ? 0 : path.lastIndexOf('/') + 1;
                rest = (dir == 0 ? "" : path.substring(0, dir)) + (dir == 0 && authority != null ? "/" : "") + rest;
            }
            path = rest;
        }
        setURL(u, u.getProtocol(), host == null ? "" : host, port, authority, user, path == null ? "" : clean(path), query, u.getRef());
    }
    /** Without "." and "..", as far as there is something for ".." to take back. */
    private static String clean(String p) {
        if (p.startsWith("./") && p.length() > 2) p = p.substring(2);
        if (!p.contains("/.")) return p;
        StringBuilder b = new StringBuilder(p.length());
        for (int i = 0, n = p.length(), end; i < n; i = end) {
            end = p.indexOf('/', i + 1);
            if (end < 0) end = n;
            int k = end - i, up = b.lastIndexOf("/");
            if (k == 2 && p.startsWith("/.", i)) { if (end == n) b.append('/'); }
            else if (k != 3 || !p.startsWith("/..", i) || up < 0 && (b.length() > 0 || end == n)) b.append(p, i, end);
            else if (up >= 0) b.setLength(end == n ? up + 1 : up);
        }
        return b.toString();
    }

    protected void setURL(URL u, String protocol, String host, int port, String authority, String userInfo, String path, String query, String ref) {
        if (this != u.handler) throw new SecurityException("handler for url different from this handler");
        u.set(u.getProtocol(), host, port, authority, userInfo, path, query, ref);
    }
    @Deprecated protected void setURL(URL u, String protocol, String host, int port, String file, String ref) {
        String user = null, authority = null, query = null;
        if (host != null && !host.isEmpty()) {
            authority = port == -1 ? host : host + ":" + port;
            int at = host.lastIndexOf('@');
            if (at >= 0) { user = host.substring(0, at); host = host.substring(at + 1); }
        }
        int mark = file == null ? -1 : file.lastIndexOf('?');
        if (mark >= 0) { query = file.substring(mark + 1); file = file.substring(0, mark); }
        setURL(u, protocol, host, port, authority, user, file, query, ref);
    }

    protected String toExternalForm(URL u) {
        String s = u.getProtocol() + ":";
        if (u.getAuthority() != null) s += "//" + u.getAuthority();
        if (u.getFile() != null) s += u.getFile();
        return u.getRef() == null ? s : s + "#" + u.getRef();
    }

    // Android compares names without asking what addresses they have.
    protected boolean equals(URL a, URL b) { return Objects.equals(a.getRef(), b.getRef()) && Objects.equals(a.getQuery(), b.getQuery()) && sameFile(a, b); }
    protected int hashCode(URL u) { return Objects.hash(u.getProtocol(), u.getHost() == null ? null : u.getHost().toLowerCase(Locale.ROOT), port(u), u.getFile(), u.getRef()); }
    private static int port(URL u) { return u.getPort() == -1 ? u.getDefaultPort() : u.getPort(); }
    protected boolean sameFile(URL a, URL b) { return a.getProtocol().equalsIgnoreCase(b.getProtocol()) && Objects.equals(a.getFile(), b.getFile()) && port(a) == port(b) && hostsEqual(a, b); }
    protected boolean hostsEqual(URL a, URL b) { return a.getHost() == null || b.getHost() == null ? a.getHost() == b.getHost() : a.getHost().equalsIgnoreCase(b.getHost()); }
    protected InetAddress getHostAddress(URL u) {
        if (u.getHost() == null || u.getHost().isEmpty()) return null;
        try { return InetAddress.getByName(u.getHost()); } catch (UnknownHostException | SecurityException e) { return null; }
    }
}
