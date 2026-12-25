package android.webkit;

import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class URLUtil {
    private static boolean begins(String url, String with) { return url != null && url.startsWith(with); }
    private static boolean says(String url, String scheme) { return url != null && url.regionMatches(true, 0, scheme, 0, scheme.length()); }

    public static boolean isAssetUrl(String url) { return begins(url, "file:///android_asset/"); }
    public static boolean isCookielessProxyUrl(String url) { return begins(url, "file:///cookieless_proxy/"); }
    public static boolean isFileUrl(String url) { return begins(url, "file:") && !isAssetUrl(url) && !isCookielessProxyUrl(url) && !resource(url); }
    private static boolean resource(String url) { return begins(url, "file:///android_res/"); }
    public static boolean isAboutUrl(String url) { return begins(url, "about:"); }
    public static boolean isDataUrl(String url) { return begins(url, "data:"); }
    public static boolean isJavaScriptUrl(String url) { return begins(url, "javascript:"); }
    public static boolean isContentUrl(String url) { return begins(url, "content:"); }
    public static boolean isHttpUrl(String url) { return says(url, "http://"); }
    public static boolean isHttpsUrl(String url) { return says(url, "https://"); }
    public static boolean isNetworkUrl(String url) { return isHttpUrl(url) || isHttpsUrl(url); }
    public static boolean isValidUrl(String url) { return isAssetUrl(url) || resource(url) || isFileUrl(url) || isAboutUrl(url) || isNetworkUrl(url) || isJavaScriptUrl(url) || isContentUrl(url); }

    public static String stripAnchor(String url) { int i = url.indexOf('#'); return i < 0 ? url : url.substring(0, i); }
    /** What somebody typed, as an address: "example" becomes http://www.example.com/. */
    public static String guessUrl(String url) {
        if (url == null || url.isEmpty() || isAboutUrl(url) || isDataUrl(url) || begins(url, "file:") || isJavaScriptUrl(url)) return url;
        String u = url.endsWith(".") ? url.substring(0, url.length() - 1) : url;
        int scheme = u.indexOf("://");
        String start = scheme < 0 ? u.startsWith("//") ? "" : "http://" : u.substring(0, scheme + 3).toLowerCase(Locale.ROOT), rest = scheme < 0 ? u : u.substring(scheme + 3);
        int end = 0;
        while (end < rest.length() && "/?#".indexOf(rest.charAt(end)) < 0) end++;
        String host = rest.substring(0, end), path = rest.substring(end);
        if (host.isEmpty() || host.indexOf(' ') >= 0) return url;
        int at = host.lastIndexOf('@') + 1, port = host.indexOf(':', at);
        if (port < 0) port = host.length();
        if (host.indexOf('.', at) < 0) host = host.substring(0, at) + "www." + host.substring(at, port) + ".com" + host.substring(port);
        return start + host + (path.startsWith("/") ? path : "/" + path);
    }
    public static String composeSearchUrl(String query, String template, String place) {
        int i = template.indexOf(place);
        return i < 0 ? null : template.substring(0, i) + URLEncoder.encode(query, StandardCharsets.UTF_8) + template.substring(i + place.length());
    }
    public static byte[] decode(byte[] url) throws IllegalArgumentException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(url.length);
        for (int i = 0; i < url.length; i++) {
            if (url[i] != '%') { out.write(url[i]); continue; }
            int a = i + 2 < url.length ? Character.digit((char) url[i + 1], 16) : -1, b = a < 0 ? -1 : Character.digit((char) url[i + 2], 16);
            if (b < 0) throw new IllegalArgumentException("Invalid format");
            out.write(a << 4 | b);
            i += 2;
        }
        return out.toByteArray();
    }

    /** The name for a file that is saved: what the server says, else the end of the address, with an extension that fits its type. */
    public static String guessFileName(String url, String disposition, String type) {
        String name = disposition == null ? null : named(disposition);
        if (name == null && url != null) {
            String path = Uri.decode(url);
            int query = path.indexOf('?');
            name = query < 0 ? path : path.substring(0, query);
            if (name.endsWith("/")) name = null;
        }
        if (name != null) name = name.substring(name.lastIndexOf('/') + 1);
        if (name == null || name.isEmpty()) name = "downloadfile";
        int dot = name.indexOf('.');
        String wanted = MimeTypeMap.getSingleton().getExtensionFromMimeType(type);
        if (dot < 0) return name + "." + (wanted != null ? wanted : type != null && type.toLowerCase(Locale.ROOT).startsWith("text/") ? type.equalsIgnoreCase("text/html") ? "html" : "txt" : "bin");
        String now = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.') + 1));
        return type == null || now == null || now.equalsIgnoreCase(type) || wanted == null ? name : name.substring(0, dot) + "." + wanted;
    }
    /** The name in "attachment; filename=...", or null. */
    static String named(String disposition) {
        String low = disposition.toLowerCase(Locale.ROOT);
        int i = low.indexOf("filename*=");
        if (i >= 0) {
            // UTF-8''a%20name
            String v = value(disposition, i + 10);
            int quote = v.indexOf('\'', v.indexOf('\'') + 1);
            if (quote > 0) return Uri.decode(v.substring(quote + 1));
        }
        i = low.indexOf("filename=");
        return i < 0 ? null : value(disposition, i + 9);
    }
    private static String value(String s, int from) {
        while (from < s.length() && s.charAt(from) == ' ') from++;
        if (!s.startsWith("\"", from)) { int end = s.indexOf(';', from); return s.substring(from, end < 0 ? s.length() : end).trim(); }
        StringBuilder b = new StringBuilder();
        for (int i = from + 1; i < s.length() && s.charAt(i) != '"'; i++) b.append(s.charAt(i) == '\\' && i + 1 < s.length() ? s.charAt(++i) : s.charAt(i));
        return b.toString();
    }
}
