package android.webkit;

import android.content.Context;
import azz.App;
import azz.http.Dates;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cookies of web pages, by the rules of RFC 6265. They outlive the app. The app's own connections do not see them: those ask a java.net.CookieHandler. */
public class CookieManager {
    private static final int EACH = 180, MOST = 3300, LONG = 4096;
    private static final long LIFE = 400L * 24 * 3600 * 1000;
    private static final CookieManager ONE = new CookieManager();

    private static final class Cookie {
        String name = "", value, domain, path;
        /** For this host and not for those below it; only over TLS; not for scripts. */
        boolean only, secure, web;
        /** When it ends, or 0 if with the session; and when it came. */
        long until, made;
        boolean over(long now) { return until != 0 && until <= now; }
        boolean goesTo(String host, String to) {
            return (host.equals(domain) || !only && host.endsWith("." + domain)) && to.startsWith(path) && (to.length() == path.length() || path.endsWith("/") || to.charAt(path.length()) == '/');
        }
    }
    private ArrayList<Cookie> all;
    private boolean accept = true, strangers;
    private long last;

    public static CookieManager getInstance() { return ONE; }
    public static boolean allowFileSchemeCookies() { return false; }
    public static void setAcceptFileSchemeCookies(boolean on) { }
    public synchronized void setAcceptCookie(boolean on) { accept = on; }
    public synchronized boolean acceptCookie() { return accept; }
    public synchronized void setAcceptThirdPartyCookies(WebView v, boolean on) { strangers = on; }
    public synchronized boolean acceptThirdPartyCookies(WebView v) { return strangers; }

    public void setCookie(String url, String value) { setCookie(url, value, null); }
    public void setCookie(String url, String value, ValueCallback<Boolean> to) {
        URL u = site(url);
        // ".example.com" is not an address but all hosts of that name.
        if (u != null && value != null && url.trim().startsWith(".") && !value.toLowerCase(Locale.ROOT).contains("domain=")) value += "; Domain=" + u.getHost();
        boolean done = u != null && value != null && put(u, value, true);
        if (done) save();
        tell(to, done);
    }
    /** "a=1; b=2" for this address, or null. */
    public synchronized String getCookie(String url) {
        URL u = site(url);
        if (u == null) return null;
        String host = host(u), path = u.getPath().isEmpty() ? "/" : u.getPath();
        long now = System.currentTimeMillis();
        ArrayList<Cookie> fit = new ArrayList<>();
        for (Cookie c : all()) if (c.goesTo(host, path) && (!c.secure || u.getProtocol().equals("https")) && !c.over(now)) fit.add(c);
        fit.sort((a, b) -> a.path.length() != b.path.length() ? b.path.length() - a.path.length() : Long.compare(a.made, b.made));
        StringBuilder b = new StringBuilder();
        for (Cookie c : fit) b.append(b.length() == 0 ? "" : "; ").append(c.name).append(c.name.isEmpty() ? "" : "=").append(c.value);
        return b.length() == 0 ? null : b.toString();
    }
    /** What a server has sent. */
    void store(URL from, List<String> cookies) {
        boolean change = false;
        for (String c : cookies) change |= put(from, c, false);
        if (change) save();
    }
    public void removeSessionCookie() { removeSessionCookies(null); }
    public void removeSessionCookies(ValueCallback<Boolean> to) { remove(to, true); }
    public void removeAllCookie() { removeAllCookies(null); }
    public void removeAllCookies(ValueCallback<Boolean> to) { remove(to, false); }
    private void remove(ValueCallback<Boolean> to, boolean session) {
        boolean some;
        synchronized (this) { some = all().removeIf(c -> !session || c.until == 0); }
        if (some) save();
        tell(to, some);
    }
    public synchronized void removeExpiredCookie() { long now = System.currentTimeMillis(); all().removeIf(c -> c.over(now)); }
    public synchronized boolean hasCookies() { return !all().isEmpty(); }
    /** They are saved whenever they change. */
    public void flush() { }
    private static void tell(ValueCallback<Boolean> to, boolean what) { if (to != null) WebView.MAIN.post(() -> to.onReceiveValue(what)); }

    private static URL site(String url) {
        if (url == null) return null;
        url = url.trim();
        try {
            URL u = new URL(url.contains("://") ? url : "http://" + (url.startsWith(".") ? url.substring(1) : url));
            return u.getHost().isEmpty() ? null : u;
        } catch (MalformedURLException e) { return null; }
    }
    private static String host(URL u) { return u.getHost().toLowerCase(Locale.ROOT); }
    private static boolean shared(String domain) { try { return azz.Net.shared(java.net.IDN.toASCII(domain).toLowerCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return true; } }
    private static boolean number(String host) { return host.startsWith("[") || host.matches("[0-9.]+"); }

    /** True if something has changed. What the app itself sets is trusted more than what comes over an open line. */
    private synchronized boolean put(URL from, String s, boolean byApp) {
        if (s.length() > LONG) return false;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) < 32 || s.charAt(i) == 127) return false;
        String[] parts = s.split(";");
        if (parts.length == 0) return false;
        Cookie c = new Cookie();
        int eq = parts[0].indexOf('=');
        if (eq >= 0) c.name = parts[0].substring(0, eq).trim();
        c.value = parts[0].substring(eq + 1).trim();
        if (c.name.isEmpty() && c.value.isEmpty()) return false;
        String host = host(from), domain = "";
        boolean safe = from.getProtocol().equals("https"), aged = false;
        long now = System.currentTimeMillis();
        for (int i = 1; i < parts.length; i++) {
            eq = parts[i].indexOf('=');
            String v = eq < 0 ? "" : parts[i].substring(eq + 1).trim();
            switch ((eq < 0 ? parts[i] : parts[i].substring(0, eq)).trim().toLowerCase(Locale.ROOT)) {
                case "domain": domain = (v.startsWith(".") ? v.substring(1) : v).toLowerCase(Locale.ROOT); break;
                case "path": c.path = v.startsWith("/") ? v : null; break;
                case "secure": c.secure = true; break;
                case "httponly": c.web = true; break;
                case "expires":
                    long t = Dates.parse(v);
                    if (!aged && t != Dates.NONE) c.until = Math.max(1, t);
                    break;
                case "max-age":
                    if (!v.matches("-?[0-9]+")) break;
                    aged = true;
                    c.until = v.startsWith("-") ? 1 : v.length() > 9 ? Long.MAX_VALUE : now + Long.parseLong(v) * 1000;
            }
        }
        if (c.until != 0) c.until = Math.min(c.until, now + LIFE);
        c.domain = domain.isEmpty() ? host : domain;
        // Nobody may set one for all of "co.id".
        c.only = domain.isEmpty() || number(host) || shared(domain);
        if (!host.equals(c.domain) && (c.only || !host.endsWith("." + domain))) return false;
        if (c.path == null) { String p = from.getPath(); int end = p.lastIndexOf('/'); c.path = end < 1 ? "/" : p.substring(0, end); }
        if (c.secure && !safe && !byApp) return false;
        if (c.name.startsWith("__Secure-") && !c.secure || c.name.startsWith("__Host-") && !(c.secure && c.only && c.path.equals("/"))) return false;
        Cookie old = null;
        int same = 0;
        for (Cookie o : all()) {
            if (o.domain.equals(c.domain)) same++;
            if (!o.name.equals(c.name) || !o.path.equals(c.path) || !o.domain.equals(c.domain)) continue;
            if (o.secure && !safe && !byApp) return false;
            if (o.only == c.only) old = o;
        }
        c.made = old != null ? old.made : (last = Math.max(last + 1, now));
        if (old != null) all.remove(old);
        else if (same >= EACH) drop(c.domain);
        else if (all.size() >= MOST) drop(null);
        if (c.over(now)) return old != null;
        all.add(c);
        return true;
    }
    /** Forget the oldest one, of all or of a domain. */
    private void drop(String domain) {
        Cookie old = null;
        for (Cookie c : all) if ((domain == null || c.domain.equals(domain)) && (old == null || c.made < old.made)) old = c;
        all.remove(old);
    }

    // One line for each, in the app's own folder.

    private static File file() { Context c = (Context) App.context(); return c == null ? null : new File(c.getDir("webview", 0), "Cookies"); }
    private ArrayList<Cookie> all() {
        if (all != null) return all;
        all = new ArrayList<>();
        File f = file();
        if (f == null || !f.exists()) return all;
        byte[] b = new byte[(int) f.length()];
        int n = 0;
        try (InputStream in = new FileInputStream(f)) { for (int k; n < b.length && (k = in.read(b, n, b.length - n)) > 0; ) n += k; } catch (IOException e) { return all; }
        for (String line : new String(b, 0, n, StandardCharsets.UTF_8).split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length != 7) continue;
            Cookie c = new Cookie();
            c.domain = p[0];
            c.path = p[1];
            c.only = p[2].indexOf('o') >= 0;
            c.secure = p[2].indexOf('s') >= 0;
            c.web = p[2].indexOf('w') >= 0;
            try { c.until = Long.parseLong(p[3]); c.made = Long.parseLong(p[4]); } catch (NumberFormatException e) { continue; }
            c.name = p[5];
            c.value = p[6];
            last = Math.max(last, c.made);
            all.add(c);
        }
        return all;
    }
    private synchronized void save() {
        File f = file();
        if (f == null) return;
        StringBuilder b = new StringBuilder();
        for (Cookie c : all) b.append(c.domain).append('\t').append(c.path).append('\t').append(c.only ? "o" : "").append(c.secure ? "s" : "").append(c.web ? "w" : "").append('\t').append(c.until).append('\t').append(c.made).append('\t').append(c.name).append('\t').append(c.value).append('\n');
        File n = new File(f.getPath() + ".new");
        try (OutputStream out = new FileOutputStream(n)) { out.write(b.toString().getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { return; }
        n.renameTo(f);
    }
}
