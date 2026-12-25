package android.net;

import android.os.Parcel;
import android.os.Parcelable;
import azz.http.Escapes;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** An address as Android cuts it up: the first colon ends the scheme, wherever it is, and nothing is ever refused. */
public class Uri implements Parcelable, Comparable<Uri> {
    public static final Uri EMPTY = new Uri("");

    /** The whole address. The machine reads it, and makes addresses with nothing else in them. */
    private final String s;
    private Uri(String s) { this.s = s; }

    public static Uri parse(String s) { if (s == null) throw new NullPointerException("uriString"); return new Uri(s); }
    public static Uri fromFile(File f) { if (f == null) throw new NullPointerException("file"); return new Uri("file://" + encode(f.getAbsolutePath(), "/")); }
    public static Uri fromParts(String scheme, String rest, String fragment) {
        if (scheme == null) throw new NullPointerException("scheme");
        if (rest == null) throw new NullPointerException("ssp");
        return new Builder().scheme(scheme).opaquePart(rest).fragment(fragment).build();
    }
    public static Uri withAppendedPath(Uri u, String path) { return u.buildUpon().appendEncodedPath(path).build(); }

    // Where the parts are.

    private int hash() { return s.indexOf('#', s.indexOf(':')); }
    private int end(int from, String stops) { while (from < s.length() && stops.indexOf(s.charAt(from)) < 0) from++; return from; }
    /** The colon before the port, or -1. */
    private static int port(String authority) {
        int i = authority.length() - 1;
        while (i >= 0 && authority.charAt(i) >= '0' && authority.charAt(i) <= '9') i--;
        return i >= 0 && authority.charAt(i) == ':' ? i : -1;
    }

    public boolean isHierarchical() { int c = s.indexOf(':'); return c < 0 || s.startsWith("/", c + 1); }
    public boolean isOpaque() { return !isHierarchical(); }
    public boolean isRelative() { return s.indexOf(':') < 0; }
    public boolean isAbsolute() { return !isRelative(); }

    public String getScheme() { int c = s.indexOf(':'); return c < 0 ? null : s.substring(0, c); }
    public String getEncodedSchemeSpecificPart() { int h = hash(); return s.substring(s.indexOf(':') + 1, h < 0 ? s.length() : h); }
    public String getEncodedAuthority() { int c = s.indexOf(':') + 1; return s.startsWith("//", c) ? s.substring(c + 2, end(c + 2, "/\\?#")) : null; }
    public String getEncodedUserInfo() { String a = getEncodedAuthority(); int at = a == null ? -1 : a.lastIndexOf('@'); return at < 0 ? null : a.substring(0, at); }
    public String getEncodedPath() {
        if (isOpaque()) return null;
        int c = s.indexOf(':') + 1;
        if (s.startsWith("//", c)) c = end(c + 2, "/\\?#");
        return s.substring(c, end(c, "?#"));
    }
    public String getEncodedQuery() {
        int q = s.indexOf('?', s.indexOf(':')), h = hash();
        return q < 0 || h >= 0 && h < q ? null : s.substring(q + 1, h < 0 ? s.length() : h);
    }
    public String getEncodedFragment() { int h = hash(); return h < 0 ? null : s.substring(h + 1); }

    public String getSchemeSpecificPart() { return decode(getEncodedSchemeSpecificPart()); }
    public String getAuthority() { return decode(getEncodedAuthority()); }
    public String getUserInfo() { return decode(getEncodedUserInfo()); }
    public String getHost() {
        String a = getEncodedAuthority();
        if (a == null) return null;
        int p = port(a);
        return decode(a.substring(a.lastIndexOf('@') + 1, p < 0 ? a.length() : p));
    }
    public int getPort() {
        String a = getEncodedAuthority();
        int p = a == null ? -1 : port(a);
        try { return p < 0 ? -1 : Integer.parseInt(a.substring(p + 1)); } catch (NumberFormatException e) { return -1; }
    }
    public String getPath() { return decode(getEncodedPath()); }
    public String getQuery() { return decode(getEncodedQuery()); }
    public String getFragment() { return decode(getEncodedFragment()); }
    public List<String> getPathSegments() {
        List<String> all = new ArrayList<>();
        String p = getEncodedPath();
        for (int i = 0, e; p != null && i < p.length(); i = e + 1) {
            e = p.indexOf('/', i);
            if (e < 0) e = p.length();
            if (e > i) all.add(decode(p.substring(i, e)));
        }
        return Collections.unmodifiableList(all);
    }
    public String getLastPathSegment() { List<String> l = getPathSegments(); return l.isEmpty() ? null : l.get(l.size() - 1); }

    // The query. A name counts as the same only if it is written as encode() would write it.

    private String[] pairs() {
        if (isOpaque()) throw new UnsupportedOperationException("This isn't a hierarchical URI.");
        String q = getEncodedQuery();
        return q == null ? new String[0] : q.split("&", -1);
    }
    private List<String> values(String name, boolean form) {
        String[] all = pairs();
        if (name == null) throw new NullPointerException("key");
        String wanted = encode(name);
        List<String> found = new ArrayList<>();
        for (String p : all) {
            int eq = p.indexOf('=');
            if (wanted.equals(eq < 0 ? p : p.substring(0, eq))) found.add(eq < 0 ? "" : decode(p.substring(eq + 1), form));
        }
        return found;
    }
    public Set<String> getQueryParameterNames() {
        Set<String> all = new LinkedHashSet<>();
        for (String p : pairs()) { int eq = p.indexOf('='); all.add(decode(eq < 0 ? p : p.substring(0, eq))); }
        return Collections.unmodifiableSet(all);
    }
    public List<String> getQueryParameters(String name) { return Collections.unmodifiableList(values(name, false)); }
    public String getQueryParameter(String name) { List<String> v = values(name, true); return v.isEmpty() ? null : v.get(0); }
    public boolean getBooleanQueryParameter(String name, boolean other) {
        String v = getQueryParameter(name);
        return v == null ? other : !v.equalsIgnoreCase("false") && !v.equals("0");
    }

    public Uri normalizeScheme() {
        String scheme = getScheme(), low = scheme == null ? null : scheme.toLowerCase(Locale.ROOT);
        return scheme == null || scheme.equals(low) ? this : buildUpon().scheme(low).build();
    }
    public Builder buildUpon() {
        Builder b = new Builder().scheme(getScheme());
        if (isOpaque()) b.encodedOpaquePart(getEncodedSchemeSpecificPart()); else b.encodedAuthority(getEncodedAuthority()).encodedPath(getEncodedPath()).encodedQuery(getEncodedQuery());
        return b.encodedFragment(getEncodedFragment());
    }
    @Override public boolean equals(Object o) { return o instanceof Uri && s.equals(((Uri) o).s); }
    @Override public int hashCode() { return s.hashCode(); }
    @Override public int compareTo(Uri o) { return s.compareTo(o.s); }
    @Override public String toString() { return s; }
    @Override public int describeContents() { return 0; }
    /** Everything stays in one process here, so nothing is ever read from a parcel. */
    @Override public void writeToParcel(Parcel to, int flags) { }

    // Escapes.

    private static boolean plain(char c, String more) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || "_-!.~'()*".indexOf(c) >= 0 || more != null && more.indexOf(c) >= 0; }
    public static String encode(String s) { return encode(s, null); }
    public static String encode(String s, String more) {
        if (s == null) return null;
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0, n = s.length(); i < n; ) {
            int from = i;
            while (i < n && plain(s.charAt(i), more)) i++;
            if (i - from == n) return s;
            b.append(s, from, i);
            from = i;
            while (i < n && !plain(s.charAt(i), more)) i++;
            Escapes.put(b, s.substring(from, i).getBytes(StandardCharsets.UTF_8));
        }
        return b.toString();
    }
    public static String decode(String s) { return decode(s, false); }
    private static String decode(String s, boolean form) {
        if (s == null) return null;
        StringBuilder b = null;
        for (int i = s.indexOf('%'); i >= 0; i = s.indexOf('%', i + 1)) if (!Escapes.at(s, i)) { if (b == null) b = new StringBuilder(s); b.setCharAt(i, '\ufffd'); }
        return Escapes.decode(b == null ? s : b.toString(), StandardCharsets.UTF_8, form, false);
    }

    public static final class Builder {
        private String scheme, opaque, authority, path, query, fragment;

        public Builder scheme(String s) { scheme = s; return this; }
        public Builder opaquePart(String s) { return encodedOpaquePart(encode(s)); }
        public Builder encodedOpaquePart(String s) { opaque = s; return this; }
        public Builder authority(String s) { return encodedAuthority(encode(s)); }
        public Builder encodedAuthority(String s) { opaque = null; authority = s; return this; }
        public Builder path(String s) { return encodedPath(encode(s, "/")); }
        public Builder encodedPath(String s) { opaque = null; path = s; return this; }
        public Builder appendPath(String s) { return appendEncodedPath(encode(s)); }
        public Builder appendEncodedPath(String s) { String p = path == null ? "" : path; return encodedPath(p.endsWith("/") ? p + s : p + "/" + s); }
        public Builder query(String s) { return encodedQuery(encode(s)); }
        public Builder encodedQuery(String s) { opaque = null; query = s; return this; }
        public Builder appendQueryParameter(String name, String value) { String p = encode(name) + "=" + encode(value); return encodedQuery(query == null || query.isEmpty() ? p : query + "&" + p); }
        public Builder clearQuery() { return encodedQuery(null); }
        public Builder fragment(String s) { return encodedFragment(encode(s)); }
        public Builder encodedFragment(String s) { fragment = s; return this; }

        public Uri build() {
            StringBuilder b = new StringBuilder();
            if (scheme != null) b.append(scheme).append(':');
            if (opaque != null) {
                if (scheme == null) throw new UnsupportedOperationException("An opaque URI must have a scheme.");
                b.append(opaque);
            } else {
                if (authority != null) b.append("//").append(authority);
                String p = path == null ? "" : path;
                if (!p.isEmpty() && !p.startsWith("/") && b.length() > 0) b.append('/');
                b.append(p);
                if (query != null && !query.isEmpty()) b.append('?').append(query);
            }
            if (fragment != null && !fragment.isEmpty()) b.append('#').append(fragment);
            return new Uri(b.toString());
        }
        @Override public String toString() { return build().toString(); }
    }
}
