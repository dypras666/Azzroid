package java.net;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Keeps cookies and hands them out again, as far as its policy allows. */
public class CookieManager extends CookieHandler {
    private volatile CookiePolicy policy;
    private final CookieStore store;

    public CookieManager() { this(null, null); }
    public CookieManager(CookieStore store, CookiePolicy policy) { this.store = store == null ? new Cookies() : store; this.policy = policy == null ? CookiePolicy.ACCEPT_ORIGINAL_SERVER : policy; }
    public void setCookiePolicy(CookiePolicy p) { if (p != null) policy = p; }
    public CookieStore getCookieStore() { return store; }

    private static int port(URI uri) { return uri.getPort() != -1 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80; }
    private static boolean listed(String ports, int port) {
        for (String p : ports.split(",")) try { if (Integer.parseInt(p.trim()) == port) return true; } catch (NumberFormatException e) { }
        return false;
    }
    private static int length(HttpCookie c) { return c.getPath() == null ? 0 : c.getPath().length(); }
    private static String slash(String path) { return path == null ? "/" : path.endsWith("/") ? path : path + "/"; }
    private static boolean below(URI uri, HttpCookie c) { return slash(uri.getPath()).startsWith(slash(c.getPath())); }

    @Override public Map<String, List<String>> get(URI uri, Map<String, List<String>> request) throws IOException {
        if (uri == null || request == null) throw new IllegalArgumentException("Argument is null");
        boolean safe = "https".equalsIgnoreCase(uri.getScheme());
        List<HttpCookie> found = new ArrayList<>();
        for (HttpCookie c : store.get(uri)) if (below(uri, c) && (safe || !c.getSecure()) && (c.getPortlist() == null || c.getPortlist().isEmpty() || listed(c.getPortlist(), port(uri)))) found.add(c);
        if (found.isEmpty()) return Collections.emptyMap();
        // Those with the longer path come first.
        found.sort((a, b) -> length(b) - length(a));
        List<String> out = new ArrayList<>();
        if (found.get(0).getVersion() > 0) out.add("$Version=\"1\"");
        for (HttpCookie c : found) out.add(c.toString());
        return Collections.singletonMap("Cookie", Collections.unmodifiableList(out));
    }

    @Override public void put(URI uri, Map<String, List<String>> response) throws IOException {
        if (uri == null || response == null) throw new IllegalArgumentException("Argument is null");
        for (Map.Entry<String, List<String>> e : response.entrySet()) {
            if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie") && !e.getKey().equalsIgnoreCase("Set-Cookie2")) continue;
            for (String line : e.getValue()) {
                List<HttpCookie> all;
                try { all = HttpCookie.parse(line); } catch (IllegalArgumentException wrong) { continue; }
                for (HttpCookie c : all) if (complete(uri, c) && policy.shouldAccept(uri, c)) store.add(uri, c);
            }
        }
    }
    /** What the server did not say follows from the address. False if what it said does not fit there. */
    private static boolean complete(URI uri, HttpCookie c) {
        String path = uri.getPath() == null ? "" : uri.getPath(), host = uri.getHost(), ports = c.getPortlist();
        if (c.getPath() == null) c.setPath(path.lastIndexOf('/') > 0 ? path.substring(0, path.lastIndexOf('/') + 1) : "/"); else if (!below(uri, c)) return false;
        if (c.getDomain() == null) c.setDomain(host != null && !host.contains(".") ? host + ".local" : host);
        if (ports != null && ports.isEmpty()) c.setPortlist("" + port(uri));
        return ports == null || ports.isEmpty() || listed(ports, port(uri));
    }
}
