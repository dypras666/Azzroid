package java.net;

import azz.http.Dates;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** One cookie: that of Netscape (version 0), which nearly all servers send, or that of RFC 2965 (version 1). */
public final class HttpCookie implements Cloneable {
    private final String name;
    private final long created = System.currentTimeMillis();
    private String value, comment, commentUrl, domain, path, ports;
    private boolean discard, secure, httpOnly;
    private long maxAge = -1;
    private int version = 1;

    public HttpCookie(String name, String value) {
        name = name.trim();
        boolean fine = !name.isEmpty() && name.charAt(0) != '$';
        for (int i = 0; i < name.length(); i++) { char c = name.charAt(i); if (c <= 32 || c >= 127 || c == ',' || c == ';') fine = false; }
        if (!fine) throw new IllegalArgumentException("Illegal cookie name");
        this.name = name;
        this.value = value;
    }

    /** The cookies of one header, with its name or without. */
    public static List<HttpCookie> parse(String header) {
        String low = header.toLowerCase(Locale.ROOT);
        boolean second = low.startsWith("set-cookie2:");
        boolean rfc = !low.contains("expires=") && (low.contains("version=") || low.contains("max-age") || second);
        if (second || low.startsWith("set-cookie:")) header = header.substring(header.indexOf(':') + 1);
        List<HttpCookie> all = new ArrayList<>();
        // Only the newer form may have several in one line. The commas in quotes do not count.
        for (int from = 0, i = 0, quotes = 0, n = header.length(); i <= n; i++) {
            if (i < n && header.charAt(i) == '"') quotes++;
            if (i < n && (!rfc || header.charAt(i) != ',' || quotes % 2 != 0)) continue;
            HttpCookie c = one(header.substring(from, i));
            c.setVersion(rfc ? 1 : 0);
            all.add(c);
            from = i + 1;
        }
        return all;
    }
    private static HttpCookie one(String s) {
        HttpCookie c = null;
        for (String part : s.split(";")) {
            if (part.isEmpty()) continue;
            int at = part.indexOf('=');
            String name = (at < 0 ? part : part.substring(0, at)).trim(), v = at < 0 ? null : bare(part.substring(at + 1).trim());
            if (c != null) c.take(name.toLowerCase(Locale.ROOT), v);
            else if (at < 0) throw new IllegalArgumentException("Invalid cookie name-value pair");
            else c = new HttpCookie(name, v);
        }
        if (c == null) throw new IllegalArgumentException("Empty cookie header string");
        return c;
    }
    private static String bare(String s) { int n = s.length() - 1; return n > 1 && s.charAt(0) == s.charAt(n) && (s.charAt(0) == '"' || s.charAt(0) == '\'') ? s.substring(1, n) : s; }
    /** An attribute. The first of each kind counts. */
    private void take(String name, String v) {
        switch (name) {
            case "comment": if (comment == null) comment = v; break;
            case "commenturl": if (commentUrl == null) commentUrl = v; break;
            case "discard": discard = true; break;
            case "domain": if (domain == null) setDomain(v); break;
            case "max-age":
                try { long s = Long.parseLong(v); if (maxAge == -1) maxAge = s; } catch (NumberFormatException e) { throw new IllegalArgumentException("Illegal cookie max-age attribute"); }
                break;
            case "expires": if (maxAge == -1 && v != null) { long t = Dates.parse(v); maxAge = t == Dates.NONE ? 0 : Math.max(0, (t - created) / 1000); } break;
            case "path": if (path == null) path = v; break;
            case "port": if (ports == null) ports = v == null ? "" : v; break;
            case "secure": secure = true; break;
            case "httponly": httpOnly = true; break;
            case "version": try { setVersion(Integer.parseInt(v)); } catch (NumberFormatException e) { } break;
        }
    }

    /** Without an age it lives until the program ends. */
    public boolean hasExpired() { return maxAge == 0 || maxAge > 0 && (System.currentTimeMillis() - created) / 1000 > maxAge; }

    public String getName() { return name; }
    public String getValue() { return value; }
    public void setValue(String v) { value = v; }
    public String getComment() { return comment; }
    public void setComment(String s) { comment = s; }
    public String getCommentURL() { return commentUrl; }
    public void setCommentURL(String s) { commentUrl = s; }
    public boolean getDiscard() { return discard; }
    public void setDiscard(boolean on) { discard = on; }
    public String getPortlist() { return ports; }
    public void setPortlist(String s) { ports = s; }
    public String getDomain() { return domain; }
    public void setDomain(String s) { domain = s == null ? null : s.toLowerCase(Locale.ROOT); }
    public long getMaxAge() { return maxAge; }
    public void setMaxAge(long seconds) { maxAge = seconds; }
    public String getPath() { return path; }
    public void setPath(String s) { path = s; }
    public boolean getSecure() { return secure; }
    public void setSecure(boolean on) { secure = on; }
    public boolean isHttpOnly() { return httpOnly; }
    public void setHttpOnly(boolean on) { httpOnly = on; }
    public int getVersion() { return version; }
    public void setVersion(int v) { if (v != 0 && v != 1) throw new IllegalArgumentException("cookie version should be 0 or 1"); version = v; }

    /** Does the host belong to the domain, by RFC 2965: at most one word more in front of it. */
    public static boolean domainMatches(String domain, String host) {
        if (domain == null || host == null) return false;
        int dot = domain.indexOf('.', 1), more = host.length() - domain.length();
        boolean local = domain.equalsIgnoreCase(".local");
        if (!local && (dot < 0 || dot == domain.length() - 1)) return false;
        if (host.indexOf('.') < 0 && (local || domain.equalsIgnoreCase(host + ".local"))) return true;
        if (more == -1) return domain.charAt(0) == '.' && host.equalsIgnoreCase(domain.substring(1));
        return more >= 0 && host.regionMatches(true, more, domain, 0, domain.length()) && host.lastIndexOf('.', more - 1) < 0;
    }

    /** As it goes back to the server. */
    @Override public String toString() {
        if (version == 0) return name + "=" + value;
        return name + "=\"" + value + "\"" + (path == null ? "" : ";$Path=\"" + path + "\"") + (domain == null ? "" : ";$Domain=\"" + domain + "\"") + (ports == null ? "" : ";$Port=\"" + ports + "\"");
    }
    @Override public boolean equals(Object o) {
        if (!(o instanceof HttpCookie)) return false;
        HttpCookie c = (HttpCookie) o;
        return name.equalsIgnoreCase(c.name) && (domain == null ? c.domain == null : domain.equalsIgnoreCase(c.domain)) && Objects.equals(path, c.path);
    }
    @Override public int hashCode() { return name.toLowerCase(Locale.ROOT).hashCode() + (domain == null ? 0 : domain.toLowerCase(Locale.ROOT).hashCode()) + (path == null ? 0 : path.hashCode()); }
    @Override public Object clone() { try { return super.clone(); } catch (CloneNotSupportedException e) { throw new RuntimeException(e.getMessage()); } }
}
