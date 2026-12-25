package java.net;

import azz.Net;
import azz.http.Escapes;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** An identifier in the form of RFC 2396, with the addresses in brackets of RFC 2732. Its parts are kept as they were written. */
public final class URI implements Comparable<URI>, Serializable {
    // What may stand in a part besides letters, digits, these marks, escapes (%41) and visible characters outside ASCII.
    private static final String MARKS = "_-!.~'()*", USER = ",;:$&+=", NAME = USER + "@", SERVER = NAME + "[]", PATH = NAME + "/", ANY = PATH + "?[]";

    private String scheme, authority, userInfo, host, path, query, fragment;
    private int port = -1;
    /** Everything between the scheme and the fragment. Null until somebody asks, if the parts are known. */
    private String specific;
    private transient String text;

    private URI() { }
    public URI(String text) throws URISyntaxException { parse(text, false); }
    public URI(String scheme, String userInfo, String host, int port, String path, String query, String fragment) throws URISyntaxException {
        String s = join(scheme, null, null, userInfo, host, port, path, query, fragment);
        checkPath(s, scheme, path);
        parse(s, true);
    }
    public URI(String scheme, String authority, String path, String query, String fragment) throws URISyntaxException {
        String s = join(scheme, null, authority, null, null, -1, path, query, fragment);
        checkPath(s, scheme, path);
        parse(s, false);
    }
    public URI(String scheme, String host, String path, String fragment) throws URISyntaxException { this(scheme, null, host, -1, path, null, fragment); }
    public URI(String scheme, String specific, String fragment) throws URISyntaxException { parse(join(scheme, specific, null, null, null, -1, null, null, fragment), false); }
    public static URI create(String text) { try { return new URI(text); } catch (URISyntaxException e) { throw new IllegalArgumentException(e.getMessage(), e); } }

    // Taking a text apart.

    private static boolean letter(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'; }
    private static boolean digit(char c) { return c >= '0' && c <= '9'; }
    private static boolean hex(char c) { return digit(c) || c >= 'a' && c <= 'f' || c >= 'A' && c <= 'F'; }
    private static boolean plain(char c, String more) { return letter(c) || digit(c) || MARKS.indexOf(c) >= 0 || more.indexOf(c) >= 0; }
    private static boolean visible(char c) { return c > 128 && !Character.isSpaceChar(c) && !Character.isISOControl(c); }
    /** The place of the first of these characters, or `to`. */
    private static int first(String s, int from, int to, String of) { while (from < to && of.indexOf(s.charAt(from)) < 0) from++; return from; }
    /** The place of the first character that may not stand there, or `to`. */
    private static int legal(String s, int from, int to, String more) throws URISyntaxException {
        for (int i = from; i < to; i++) {
            char c = s.charAt(i);
            if (plain(c, more)) continue;
            if (c == '%') {
                if (i + 3 > to || !hex(s.charAt(i + 1)) || !hex(s.charAt(i + 2))) throw new URISyntaxException(s, "Malformed escape pair", i);
                i += 2;
            } else if (!visible(c)) return i;
        }
        return to;
    }
    private static String check(String s, int from, int to, String more, String what) throws URISyntaxException {
        int i = legal(s, from, to, more);
        if (i < to) throw new URISyntaxException(s, "Illegal character in " + what, i);
        return s.substring(from, to);
    }

    private void parse(String s, boolean server) throws URISyntaxException {
        text = s;
        int n = s.length(), hash = s.indexOf('#'), end = hash < 0 ? n : hash, at = 0, p = first(s, 0, end, ":/?");
        if (p < end && s.charAt(p) == ':') {
            if (p == 0) throw new URISyntaxException(s, "Expected scheme name", 0);
            for (int i = 0; i < p; i++) if (!letter(s.charAt(i)) && (i == 0 || !digit(s.charAt(i)) && "+-.".indexOf(s.charAt(i)) < 0)) throw new URISyntaxException(s, "Illegal character in scheme name", i);
            scheme = s.substring(0, p);
            at = p + 1;
            if (at == end) throw new URISyntaxException(s, "Expected scheme-specific part", at);
        }
        if (scheme != null && s.charAt(at) != '/') specific = check(s, at, end, ANY, "opaque part");
        else {
            p = at;
            if (s.startsWith("//", at)) {
                p = first(s, at + 2, end, "/?");
                if (p > at + 2) authority(s, at + 2, p, server); else if (p == n) throw new URISyntaxException(s, "Expected authority", p);
            }
            int q = first(s, p, end, "?");
            path = check(s, p, q, PATH, "path");
            if (q < end) query = check(s, q + 1, end, ANY, "query");
        }
        if (hash >= 0) fragment = check(s, hash + 1, n, ANY, "fragment");
    }

    /** A server that can be connected to, or some name of another kind that no host can be taken from. */
    private void authority(String s, int from, int to, boolean server) throws URISyntaxException {
        boolean all = legal(s, from, to, s.charAt(from) == ']' ? SERVER : SERVER + "%") == to;
        int name = legal(s, from, to, NAME);
        if (!all) throw new URISyntaxException(s, "Illegal character in authority", name);
        try { server(s, from, to); } catch (URISyntaxException e) {
            userInfo = host = null;
            port = -1;
            if (server || name < to) throw e;
        }
        authority = s.substring(from, to);
    }
    private void server(String s, int p, int to) throws URISyntaxException {
        int at = s.indexOf('@', p);
        if (at >= 0 && at < to) { userInfo = check(s, p, at, USER, "user info"); p = at + 1; }
        int end;
        if (p < to && s.charAt(p) == '[') {
            end = first(s, p, to, "]");
            if (end == to || end == p + 1) throw new URISyntaxException(s, "Expected closing bracket for IPv6 address", end);
            int zone = first(s, p, end, "%");
            byte[] b = first(s, p + 1, zone, ":") == zone ? null : Net.parse(s.substring(p + 1, zone));
            if (b == null) throw new URISyntaxException(s, "Malformed IPv6 address", p + 1);
            if (zone + 1 == end) throw new URISyntaxException(s, "scope id expected");
            for (int i = zone + 1; i < end; i++) if (!letter(s.charAt(i)) && !digit(s.charAt(i)) && "_.".indexOf(s.charAt(i)) < 0) throw new URISyntaxException(s, "Illegal character in scope id", i);
            host = s.substring(p, ++end);
            if (end < to && s.charAt(end) != ':') throw new URISyntaxException(s, "Expected port number", end);
        } else {
            end = first(s, p, to, ":");
            host = s.substring(p, end);
            if (!v4(host)) hostName(s, p, end);
        }
        if (++end >= to) return;
        for (int i = end; i < to; i++) if (!digit(s.charAt(i))) throw new URISyntaxException(s, "Illegal character in port number", i);
        try { port = Integer.parseInt(s.substring(end, to)); } catch (NumberFormatException e) { throw new URISyntaxException(s, "Malformed port number", end); }
    }
    /** Four numbers of up to 255, with zeros before them or not. */
    private static boolean v4(String s) {
        int parts = 1, digits = 0, value = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (digit(c) && (value = value * 10 + c - '0') <= 255) digits++;
            else if (c == '.' && digits > 0 && ++parts <= 4) digits = value = 0;
            else return false;
        }
        return parts == 4 && digits > 0;
    }
    /** Words of letters, digits, - and _ (which Android allows) with dots between them; the last one starts with a letter. */
    private static void hostName(String s, int from, int to) throws URISyntaxException {
        int last = -1, i = from;
        while (i < to && (letter(s.charAt(i)) || digit(s.charAt(i)))) {
            last = i;
            while (i < to && (letter(s.charAt(i)) || digit(s.charAt(i)) || s.charAt(i) == '-' || s.charAt(i) == '_')) i++;
            if (s.charAt(i - 1) == '-') throw new URISyntaxException(s, "Illegal character in hostname", i - 1);
            if (i == to || s.charAt(i) != '.') break;
            i++;
        }
        if (i < to) throw new URISyntaxException(s, "Illegal character in hostname", i);
        if (last < 0) throw new URISyntaxException(s, "Expected hostname", from);
        if (last > from && !letter(s.charAt(last))) throw new URISyntaxException(s, "Illegal character in hostname", last);
    }
    public URI parseServerAuthority() throws URISyntaxException {
        if (host == null && authority != null) new URI().parse(toString(), true);
        return this;
    }

    // Putting parts together.

    private static void checkPath(String s, String scheme, String path) throws URISyntaxException { if (scheme != null && path != null && !path.isEmpty() && path.charAt(0) != '/') throw new URISyntaxException(s, "Relative path in absolute URI"); }
    private static void escape(StringBuilder to, String s) { Escapes.put(to, s.getBytes(StandardCharsets.UTF_8)); }
    /** Every character that may not stand there becomes an escape, and so does each %. */
    private static StringBuilder quote(StringBuilder to, String s, String more) {
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c < 128 ? plain(c, more) : !Character.isSpaceChar(c) && !Character.isISOControl(c)) to.append(c); else escape(to, String.valueOf(c)); }
        return to;
    }
    /** An address in brackets at the start stays as it is; the rest is quoted. */
    private static void quoteAfterAddress(StringBuilder to, String s, int bracket, String more) {
        int end = s.startsWith("[", bracket) && s.indexOf(':') >= 0 ? s.indexOf(']') + 1 : 0;
        quote(to.append(s, 0, end), s.substring(end), more);
    }
    private static void address(StringBuilder b, String userInfo, String host, int port) {
        if (userInfo != null) b.append(userInfo).append('@');
        if (host.indexOf(':') >= 0 && !host.startsWith("[") && !host.endsWith("]")) b.append('[').append(host).append(']'); else b.append(host);
        if (port != -1) b.append(':').append(port);
    }
    private static String join(String scheme, String specific, String authority, String userInfo, String host, int port, String path, String query, String fragment) {
        StringBuilder b = new StringBuilder();
        if (scheme != null) b.append(scheme).append(':');
        if (specific != null) quoteAfterAddress(b, specific, specific.startsWith("//") ? 2 : specific.length(), ANY);
        else {
            if (host != null) address(b.append("//"), userInfo == null ? null : quote(new StringBuilder(), userInfo, USER).toString(), host, port);
            else if (authority != null) quoteAfterAddress(b.append("//"), authority, 0, SERVER);
            if (path != null) quote(b, path, PATH);
            if (query != null) quote(b.append('?'), query, ANY);
        }
        if (fragment != null) quote(b.append('#'), fragment, ANY);
        return b.toString();
    }
    @Override public String toString() {
        if (text == null) text = (scheme == null ? "" : scheme + ":") + getRawSchemeSpecificPart() + (fragment == null ? "" : "#" + fragment);
        return text;
    }
    /** Without characters outside ASCII. (Java also joins letters with accents that follow them; this does not.) */
    public String toASCIIString() {
        String s = toString();
        StringBuilder b = null;
        for (int i = 0, n = s.length(); i < n; i++) {
            if (s.charAt(i) < 128) { if (b != null) b.append(s.charAt(i)); continue; }
            if (b == null) b = new StringBuilder(n + 16).append(s, 0, i);
            int from = i;
            while (i + 1 < n && s.charAt(i + 1) >= 128) i++;
            escape(b, s.substring(from, i + 1));
        }
        return b == null ? s : b.toString();
    }

    // The parts.

    /** Escapes become characters, but not those between brackets if `keep`. */
    private static String decode(String s, boolean keep) {
        if (s == null || s.indexOf('%') < 0) return s;
        if (!keep || s.indexOf('[') < 0) return Escapes.decode(s);
        StringBuilder b = new StringBuilder(s.length());
        for (int at = 0; at < s.length(); ) {
            int open = s.indexOf('[', at), close = open < 0 ? -1 : s.indexOf(']', open);
            b.append(Escapes.decode(s.substring(at, open < 0 ? s.length() : open)));
            if (open < 0) break;
            b.append(s, open, at = close < 0 ? s.length() : close + 1);
        }
        return b.toString();
    }
    public String getScheme() { return scheme; }
    public boolean isAbsolute() { return scheme != null; }
    public boolean isOpaque() { return path == null; }
    public String getRawSchemeSpecificPart() {
        if (specific == null) {
            StringBuilder b = new StringBuilder();
            if (host != null) address(b.append("//"), userInfo, host, port); else if (authority != null) b.append("//").append(authority);
            b.append(path);
            if (query != null) b.append('?').append(query);
            // What was parsed may begin with an empty authority, which the parts do not show.
            if (text != null) { int from = scheme == null ? 0 : scheme.length() + 1, to = fragment == null ? text.length() : text.indexOf('#'); specific = text.substring(from, to); } else specific = b.toString();
        }
        return specific;
    }
    public String getSchemeSpecificPart() { return decode(getRawSchemeSpecificPart(), true); }
    public String getRawAuthority() { return authority; }
    public String getAuthority() { return decode(authority, true); }
    public String getRawUserInfo() { return userInfo; }
    public String getUserInfo() { return decode(userInfo, true); }
    public String getHost() { return host; }
    public int getPort() { return port; }
    public String getRawPath() { return path; }
    public String getPath() { return decode(path, false); }
    public String getRawQuery() { return query; }
    public String getQuery() { return decode(query, false); }
    public String getRawFragment() { return fragment; }
    public String getFragment() { return decode(fragment, false); }
    public URL toURL() throws MalformedURLException {
        if (!isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        return new URL(toString());
    }

    // One seen from another.

    private URI with(String path, String query, String fragment) {
        URI u = new URI();
        u.scheme = scheme;
        u.authority = authority;
        u.userInfo = userInfo;
        u.host = host;
        u.port = port;
        u.path = path;
        u.query = query;
        u.fragment = fragment;
        return u;
    }
    /** Without "." and "..", as far as there is something for ".." to take back; from the root nothing is, and `rooted` drops those that are left there. */
    private static String clean(String p, boolean rooted) {
        if (!p.contains("//") && !p.contains("/.") && !p.startsWith(".")) return p;
        boolean root = p.startsWith("/"), open = false;
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        for (int i = 0, n = p.length(); i < n; ) {
            int end = p.indexOf('/', i);
            boolean last = end < 0;
            String s = p.substring(i, last ? n : end);
            i = last ? n : end + 1;
            if (s.isEmpty()) continue;
            open = !last;
            boolean up = s.equals("..");
            if (s.equals(".") || up && !out.isEmpty() && !out.get(out.size() - 1).equals("..")) { if (up) out.remove(out.size() - 1); open = true; }
            else if (!up || !rooted || !root) out.add(s);
        }
        StringBuilder b = new StringBuilder(p.length());
        if (root) b.append('/');
        // Or the first word would look like a scheme when it is read again.
        else if (!out.isEmpty() && out.get(0).indexOf(':') >= 0) b.append("./");
        for (int i = 0; i < out.size(); i++) b.append(i == 0 ? "" : "/").append(out.get(i));
        if (open && !out.isEmpty()) b.append('/');
        return b.toString();
    }
    public URI normalize() {
        if (isOpaque() || path.isEmpty()) return this;
        String p = clean(path, false);
        return p.equals(path) ? this : with(p, query, fragment);
    }
    /** As Android does it, which follows RFC 3986 where RFC 2396 gives strange results: a query alone keeps the path, and ".." never climbs above the root. */
    public URI resolve(URI to) {
        if (to.isOpaque() || isOpaque() || to.scheme != null) return to;
        if (to.authority != null) { URI u = to.with(to.path, to.query, to.fragment); u.scheme = scheme; return u; }
        if (to.path.isEmpty()) {
            if (to.query == null && to.fragment != null && to.fragment.equals(fragment)) return this;
            return with(path, to.query == null ? query : to.query, to.fragment);
        }
        int dir = path.lastIndexOf('/') + 1;
        return with(clean(to.path.charAt(0) == '/' ? to.path : dir == 0 && scheme != null ? "/" + to.path : path.substring(0, dir) + to.path, true), to.query, to.fragment);
    }
    public URI resolve(String to) { return resolve(create(to)); }
    public URI relativize(URI to) {
        if (to.isOpaque() || isOpaque() || !(scheme == null ? to.scheme == null : scheme.equalsIgnoreCase(to.scheme)) || !same(authority, to.authority)) return to;
        String from = clean(path, false), p = clean(to.path, false);
        if (from.equals(p)) p = "";
        else {
            if (!from.endsWith("/")) from += "/";
            if (!p.startsWith(from)) return to;
            p = p.substring(from.length());
        }
        URI u = new URI();
        u.path = p;
        u.query = to.query;
        u.fragment = to.fragment;
        return u;
    }

    // Comparing. %2f and %2F are the same.

    private static String upper(String s) {
        if (s == null || s.indexOf('%') < 0) return s;
        StringBuilder b = new StringBuilder(s);
        for (int i = s.indexOf('%'); i >= 0; i = s.indexOf('%', i + 1)) for (int k = i + 1; k < Math.min(i + 3, s.length()); k++) b.setCharAt(k, Character.toUpperCase(s.charAt(k)));
        return b.toString();
    }
    private static String lower(String s) { return s == null ? null : s.toLowerCase(java.util.Locale.ROOT); }
    private static boolean same(String a, String b) { return Objects.equals(upper(a), upper(b)); }
    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof URI)) return false;
        URI u = (URI) o;
        if (isOpaque() != u.isOpaque() || !Objects.equals(lower(scheme), lower(u.scheme)) || !same(fragment, u.fragment)) return false;
        if (isOpaque()) return same(specific, u.specific);
        if (!same(path, u.path) || !same(query, u.query)) return false;
        return host != null && u.host != null ? same(userInfo, u.userInfo) && lower(host).equals(lower(u.host)) && port == u.port : same(authority, u.authority);
    }
    @Override public int hashCode() { return isOpaque() ? Objects.hash(lower(scheme), upper(fragment), upper(specific)) : Objects.hash(lower(scheme), upper(fragment), upper(path), upper(query), host == null ? upper(authority) : lower(host), upper(userInfo), port); }
    private static int compare(String a, String b) { return same(a, b) ? 0 : a == null ? -1 : b == null ? 1 : a.compareTo(b); }
    @Override public int compareTo(URI u) {
        int c = compare(lower(scheme), lower(u.scheme));
        if (c != 0) return c;
        if (isOpaque() != u.isOpaque()) return isOpaque() ? 1 : -1;
        if (isOpaque()) return (c = compare(specific, u.specific)) != 0 ? c : compare(fragment, u.fragment);
        if (host != null && u.host != null) {
            if ((c = compare(userInfo, u.userInfo)) != 0 || (c = compare(lower(host), lower(u.host))) != 0 || (c = port - u.port) != 0) return c;
        } else if ((c = compare(authority, u.authority)) != 0) return c;
        return (c = compare(path, u.path)) != 0 || (c = compare(query, u.query)) != 0 ? c : compare(fragment, u.fragment);
    }
}
