package java.net;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

/** The store that CookieManager uses if it gets none: in memory, by the host that sent the cookie, as Android does it. */
final class Cookies implements CookieStore {
    private final LinkedHashMap<URI, List<HttpCookie>> all = new LinkedHashMap<>();

    /** http and https, all ports and all paths of a host are one place. */
    private static URI place(URI uri) { try { return uri == null ? null : new URI("http", uri.getHost(), null, null, null); } catch (URISyntaxException e) { return uri; } }

    @Override public synchronized void add(URI uri, HttpCookie cookie) {
        if (cookie == null) throw new NullPointerException("cookie is null");
        List<HttpCookie> l = all.computeIfAbsent(place(uri), k -> new ArrayList<>());
        l.remove(cookie);
        l.add(cookie);
    }
    @Override public synchronized List<HttpCookie> get(URI uri) {
        if (uri == null) throw new NullPointerException("uri is null");
        LinkedHashSet<HttpCookie> found = new LinkedHashSet<>();
        String host = uri.getHost();
        URI here = place(uri);
        for (List<HttpCookie> l : all.values()) for (HttpCookie c : alive(l)) if (c.getVersion() == 0 ? within(c.getDomain(), host) : c.getVersion() == 1 && HttpCookie.domainMatches(c.getDomain(), host)) found.add(c);
        List<HttpCookie> own = all.get(here);
        if (own != null) found.addAll(own);
        return new ArrayList<>(found);
    }
    private static List<HttpCookie> alive(List<HttpCookie> l) { l.removeIf(HttpCookie::hasExpired); return l; }
    /** The rule of Netscape: the domain itself and everything below it. */
    private static boolean within(String domain, String host) {
        if (domain == null || host == null) return false;
        if (domain.equalsIgnoreCase(".local")) return host.indexOf('.') < 0;
        String d = domain.startsWith(".") ? domain.substring(1) : domain;
        int dot = d.indexOf('.'), more = host.length() - d.length();
        if (dot < 0 || dot == d.length() - 1) return false;
        return more >= 0 && host.regionMatches(true, more, d, 0, d.length()) && (more == 0 || host.charAt(more - 1) == '.');
    }
    @Override public synchronized List<HttpCookie> getCookies() {
        LinkedHashSet<HttpCookie> found = new LinkedHashSet<>();
        for (List<HttpCookie> l : all.values()) found.addAll(alive(l));
        return Collections.unmodifiableList(new ArrayList<>(found));
    }
    @Override public synchronized List<URI> getURIs() {
        List<URI> l = new ArrayList<>(all.keySet());
        l.remove(null);
        return Collections.unmodifiableList(l);
    }
    @Override public synchronized boolean remove(URI uri, HttpCookie cookie) {
        if (cookie == null) throw new NullPointerException("cookie is null");
        List<HttpCookie> l = all.get(place(uri));
        return l != null && l.remove(cookie);
    }
    @Override public synchronized boolean removeAll() { boolean any = !all.isEmpty(); all.clear(); return any; }
}
