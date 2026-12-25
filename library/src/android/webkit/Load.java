package android.webkit;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.net.http.SslError;
import android.text.TextUtils;
import azz.http.Escapes;
import azz.http.HttpConnection;
import azz.http.HttpHandler;
import azz.http.Types;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

/** Something that a WebView fetches: a page, or a picture in one. That happens in a thread of its own; the app is asked and the page is shown in the main thread. */
final class Load implements Runnable, WebResourceRequest {
    /** More of a page is not shown, and a larger picture not at all. */
    private static final int PAGE = 3 << 20, PICTURE = 20 << 20, REDIRECTS = 20;

    /** What goes wrong, with the number and the text that apps know from Android. */
    static final class Failure extends IOException {
        final int code;
        Failure(int code, String text) { super("net::ERR_" + text); this.code = code; }
    }
    /** An answer: from a server, a file or the app. */
    private static final class Found {
        int status = 200;
        String type = "", charset, reason = "OK", disposition = "", next;
        long length = -1;
        InputStream in;
        Map<String, String> headers;
        Found(String type, InputStream in) { if (type != null) type(type); this.in = in; }
        /** "text/html; charset=utf-8" */
        void type(String s) {
            String[] parts = s.split(";");
            type = parts.length == 0 ? "" : parts[0].trim().toLowerCase(Locale.ROOT);
            for (int i = 1; i < parts.length; i++) if (parts[i].trim().toLowerCase(Locale.ROOT).startsWith("charset=")) charset = parts[i].trim().substring(8).replace("\"", "").replace("'", "").trim();
        }
    }

    final WebView view;
    /** The page's place in the history, or null for a picture. */
    final WebHistoryItem item;
    String url, referer;
    byte[] post;
    /** Headers that the app wants. */
    final Map<String, String> more = new LinkedHashMap<>();
    /** Whether somebody tapped, whether it is a reload, and whether a server sent us here. */
    boolean gesture, again, redirect;
    /** Nobody waits for it any more. */
    volatile boolean over;
    private volatile HttpURLConnection connection;
    private String login;
    private boolean refused, asking;
    /** The certificate that the app was asked about last, and the one that it accepts for this server. */
    private X509Certificate shown, accepted;
    private int hops;

    Load(WebView v, WebHistoryItem i, String url) { view = v; item = i; this.url = url; }

    @Override public Uri getUrl() { return Uri.parse(url); }
    @Override public boolean isForMainFrame() { return item != null; }
    @Override public boolean isRedirect() { return redirect; }
    @Override public boolean hasGesture() { return gesture; }
    @Override public String getMethod() { return post == null ? "GET" : "POST"; }
    @Override public Map<String, String> getRequestHeaders() {
        Map<String, String> h = new LinkedHashMap<>();
        if (item != null) h.put("Upgrade-Insecure-Requests", "1");
        h.put("User-Agent", view.getSettings().getUserAgentString());
        h.put("Accept", item == null ? "image/png,image/jpeg,image/gif,image/webp,image/*;q=0.8,*/*;q=0.5" : "text/html,application/xhtml+xml,application/xml;q=0.9,image/*;q=0.8,*/*;q=0.7");
        if (referer != null) h.put("Referer", referer);
        h.putAll(more);
        return h;
    }

    void start() { new Thread(this, "WebView").start(); }
    void stop() {
        over = true;
        HttpURLConnection c = connection;
        if (c != null) c.disconnect();
    }
    /** In the main thread, as long as somebody waits. */
    private void main(Runnable r) { WebView.MAIN.post(() -> { if (!over) r.run(); }); }

    // A page.

    @Override public void run() {
        String of = url;
        main(() -> view.client().onLoadResource(view, of));
        try {
            Found f = open();
            if (f != null && !over) page(f);
        } catch (IOException | RuntimeException e) {
            if (asking) throw (RuntimeException) e;
            if (over) return;
            Failure x = failure(e);
            shown = Judge.SHOWN.get();
            int bad = x.code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE && shown != null && !shown.equals(accepted) ? doubt(e) : -1;
            if (bad < 0) main(() -> view.failed(this, x)); else main(() -> view.client().onReceivedSslError(view, new SslErrorHandler(this), new SslError(bad, shown, url)));
        }
    }
    private void page(Found f) throws IOException {
        if (f.next != null) {
            f.in.close();
            if (++hops > REDIRECTS) throw new Failure(WebViewClient.ERROR_REDIRECT_LOOP, "TOO_MANY_REDIRECTS");
            go(f.next);
            main(() -> view.redirected(this));
            return;
        }
        if (f.status == 204 || f.status == 205) { f.in.close(); main(() -> view.finished(this)); return; }
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        if (f.type.isEmpty() || f.type.equals("application/octet-stream") && f.disposition.isEmpty()) f.type = guess(read(f, b, 1024) ? b.toByteArray() : new byte[0], f.type);
        if (f.status < 400 && (f.disposition.toLowerCase(Locale.ROOT).startsWith("attachment") || !shown(f.type))) {
            f.in.close();
            main(() -> view.saved(this, f.disposition, f.type, f.length));
            return;
        }
        if (f.status >= 400) {
            WebResourceResponse r = new WebResourceResponse(f.status, f.reason, f.type, f.charset, f.headers);
            main(() -> view.client().onReceivedHttpError(view, this, r));
        }
        main(() -> view.started(this));
        // What came before it broke off is better than nothing.
        try { read(f, b, PAGE); } catch (IOException e) { }
        f.in.close();
        if (over) return;
        // The answer to a form cannot be asked for again.
        if (post != null) { item.data = b.toByteArray(); item.type = f.type + (f.charset == null ? "" : "; charset=" + f.charset); item.base = url; }
        if (f.type.startsWith("image/")) { Bitmap p = decode(b.toByteArray()); main(() -> view.arrived(this, null, p)); return; }
        String s = text(b.toByteArray(), f.charset);
        main(() -> view.arrived(this, html(f.type) ? s : "<pre>" + TextUtils.htmlEncode(s) + "</pre>", null));
    }
    static boolean html(String type) { return type.equals("text/html") || type.equals("application/xhtml+xml") || type.equals("application/vnd.wap.xhtml+xml"); }
    /** The rest can be downloaded. */
    private static boolean shown(String t) { return t.startsWith("text/") && !t.equals("text/calendar") && !t.equals("text/x-vcard") || html(t) || t.startsWith("image/") || t.endsWith("+xml") || t.endsWith("/xml") || t.endsWith("json") || t.endsWith("javascript"); }
    private static String guess(byte[] b, String type) {
        String t = Types.ofBytes(b, Math.min(b.length, 16));
        if (t != null && (t.startsWith("image/") || t.equals("text/html"))) return t;
        for (int i = 0; i < b.length; i++) if (b[i] == 0) return type.isEmpty() ? "application/octet-stream" : type;
        String s = new String(b, StandardCharsets.UTF_8).trim();
        return s.startsWith("<") ? "text/html" : type.isEmpty() ? "text/plain" : type;
    }
    /** Read until there are so many bytes, or to the end; the app sees how far it is. */
    private boolean read(Found f, ByteArrayOutputStream b, int most) throws IOException {
        byte[] x = new byte[8192];
        int before = 10;
        for (int n; b.size() < most && (n = f.in.read(x, 0, Math.min(x.length, most - b.size()))) >= 0; ) {
            if (over) return false;
            b.write(x, 0, n);
            int p = f.length <= 0 ? before : 10 + (int) (Math.min(b.size(), f.length) * 80 / f.length);
            if (item == null || p < before + 10) continue;
            before = p;
            main(() -> view.progress(p));
        }
        return b.size() > 0;
    }
    /** The charset is what the server says, the first bytes, the page itself, or else the setting. */
    private String text(byte[] b, String named) {
        int skip = b.length > 2 && b[0] == (byte) 0xef && b[1] == (byte) 0xbb && b[2] == (byte) 0xbf ? 3 : 0;
        String name = skip > 0 ? "UTF-8" : b.length > 1 && b[0] == (byte) 0xfe && b[1] == (byte) 0xff ? "UTF-16BE" : b.length > 1 && b[0] == (byte) 0xff && b[1] == (byte) 0xfe ? "UTF-16LE" : named;
        if (name != null && name.startsWith("UTF-16")) skip = 2;
        if (name == null) {
            StringBuilder head = new StringBuilder();
            for (int i = 0; i < Math.min(b.length, 2048); i++) head.append((char) (b[i] & 127));
            String low = head.toString().toLowerCase(Locale.ROOT);
            int i = low.indexOf("charset="), from = i + 8;
            if (i >= 0 && low.lastIndexOf("<meta", i) >= 0) {
                while (from < low.length() && "\"' ".indexOf(low.charAt(from)) >= 0) from++;
                int to = from;
                while (to < low.length() && "\"' />;".indexOf(low.charAt(to)) < 0) to++;
                name = low.substring(from, to);
            }
        }
        for (String n : new String[] {name, view.getSettings().getDefaultTextEncodingName()}) if (n != null) try { return new String(b, skip, b.length - skip, Charset.forName(n)); } catch (IllegalArgumentException e) { }
        return new String(b, skip, b.length - skip, StandardCharsets.UTF_8);
    }

    // What the app decides.

    private void go(String to) {
        // What was meant for one server is not for the next.
        if (!same(url, to)) { login = null; accepted = null; more.clear(); }
        url = to;
        redirect = true;
    }
    void trusted(boolean go) {
        if (over) return;
        if (!go) { view.failed(this, new Failure(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE, "SSL_PROTOCOL_ERROR")); return; }
        accepted = shown;
        start();
    }
    void login(String user, String password) {
        if (over) return;
        if (user == null || password == null) refused = true; else login = HttpConnection.basic(user, password);
        start();
    }
    static boolean same(String a, String b) {
        try { URL x = new URL(a), y = new URL(b); return x.getProtocol().equals(y.getProtocol()) && x.getHost().equalsIgnoreCase(y.getHost()) && port(x) == port(y); } catch (MalformedURLException e) { return false; }
    }
    private static int port(URL u) { return u.getPort() < 0 ? u.getDefaultPort() : u.getPort(); }

    // A picture.

    /** Null if there is none. */
    Bitmap picture() {
        try {
            Found f = open();
            for (; f != null && f.next != null && hops < REDIRECTS; hops++) { f.in.close(); go(f.next); f = open(); }
            if (f == null || f.status >= 400) return null;
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            boolean some = read(f, b, PICTURE);
            f.in.close();
            return some && b.size() < PICTURE ? decode(b.toByteArray()) : null;
        } catch (IOException | RuntimeException e) { if (asking) throw (RuntimeException) e; return null; }
    }
    private static Bitmap decode(byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while ((long) o.outWidth * o.outHeight / o.inSampleSize / o.inSampleSize > 4_000_000) o.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
    }

    // Where things come from.

    /** One request. Null if the app is asked for a password first, or nobody waits. */
    private Found open() throws IOException {
        // What goes wrong in there is the app's own fault, and it ends the app as on Android.
        asking = true;
        WebResourceResponse r = view.client().shouldInterceptRequest(view, this);
        asking = false;
        if (over) return null;
        if (r != null) {
            Found f = new Found(r.getMimeType(), r.getData() == null ? new ByteArrayInputStream(new byte[0]) : r.getData());
            if (r.getEncoding() != null && !r.getEncoding().isEmpty()) f.charset = r.getEncoding();
            if (r.getStatusCode() != 0) { f.status = r.getStatusCode(); f.reason = r.getReasonPhrase(); }
            f.headers = r.getResponseHeaders();
            return f;
        }
        if (item != null && item.data != null) return new Found(item.type, new ByteArrayInputStream(item.data));
        return URLUtil.isNetworkUrl(url) ? fetch() : local();
    }
    private Found fetch() throws IOException {
        if (view.getSettings().getBlockNetworkLoads()) throw new Failure(WebViewClient.ERROR_UNKNOWN, "CACHE_MISS");
        URL u = new URL(url);
        HttpURLConnection c = connection = HttpHandler.own(u);
        if (over) return null;
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(30_000);
        c.setReadTimeout(60_000);
        for (Map.Entry<String, String> h : getRequestHeaders().entrySet()) try { c.setRequestProperty(h.getKey(), h.getValue()); } catch (IllegalArgumentException e) { }
        if (c.getRequestProperty("Accept-Language") == null) c.setRequestProperty("Accept-Language", languages());
        if (again) c.setRequestProperty("Cache-Control", "max-age=0");
        CookieManager jar = CookieManager.getInstance();
        boolean cookies = jar.acceptCookie() && (item != null || jar.acceptThirdPartyCookies(view) || same(url, referer == null ? "" : referer));
        String crumbs = cookies ? jar.getCookie(url) : null;
        if (crumbs != null) c.setRequestProperty("Cookie", crumbs);
        int colon = u.getUserInfo() == null ? -1 : u.getUserInfo().indexOf(':');
        if (login == null && colon >= 0) login = HttpConnection.basic(Uri.decode(u.getUserInfo().substring(0, colon)), Uri.decode(u.getUserInfo().substring(colon + 1)));
        if (login != null) c.setRequestProperty("Authorization", login);
        if (c instanceof HttpsURLConnection) try { Judge.watch((HttpsURLConnection) c, accepted); } catch (GeneralSecurityException e) { throw new Failure(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE, "SSL_PROTOCOL_ERROR"); }
        if (post != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(post.length);
            try (OutputStream out = c.getOutputStream()) { out.write(post); }
        }
        int status = c.getResponseCode();
        Found f = new Found(c.getContentType(), status < 400 ? c.getInputStream() : c.getErrorStream());
        if (f.in == null) f.in = new ByteArrayInputStream(new byte[0]);
        f.status = status;
        f.reason = String.valueOf(c.getResponseMessage());
        f.length = c.getContentLengthLong();
        Map<String, StringBuilder> all = new LinkedHashMap<>();
        List<String> sent = new ArrayList<>();
        for (int i = 0; c.getHeaderFieldKey(i) != null; i++) {
            String name = c.getHeaderFieldKey(i), value = c.getHeaderField(i);
            if (name.equalsIgnoreCase("Set-Cookie")) sent.add(value);
            if (name.equalsIgnoreCase("Content-Disposition")) f.disposition = value;
            StringBuilder b = all.get(name);
            if (b == null) all.put(name, new StringBuilder(value)); else b.append(", ").append(value);
        }
        f.headers = new LinkedHashMap<>();
        for (Map.Entry<String, StringBuilder> h : all.entrySet()) f.headers.put(h.getKey(), h.getValue().toString());
        if (cookies) jar.store(u, sent);
        String place = c.getHeaderField("Location");
        if (place != null && (status >= 301 && status <= 303 || status == 307 || status == 308)) {
            f.next = WebView.absolute(url, place);
            if (f.next == null) throw new Failure(WebViewClient.ERROR_UNKNOWN, "INVALID_REDIRECT");
            // Not to the app's own files either. Addresses of other kinds are for the app to understand.
            if (WebView.inside(f.next) || f.next.regionMatches(true, 0, "data:", 0, 5)) throw new Failure(WebViewClient.ERROR_UNKNOWN, "UNSAFE_REDIRECT");
            if (status < 307) post = null;
        }
        if (status != 401 || item == null || refused) return f;
        for (int i = 0; c.getHeaderFieldKey(i) != null; i++) {
            String realm = "WWW-Authenticate".equalsIgnoreCase(c.getHeaderFieldKey(i)) ? HttpConnection.basic(c.getHeaderField(i)) : null;
            if (realm == null) continue;
            f.in.close();
            HttpAuthHandler h = new HttpAuthHandler(this, login == null);
            main(() -> view.client().onReceivedHttpAuthRequest(view, h, u.getHost(), realm));
            return null;
        }
        return f;
    }
    private static String languages() {
        Locale l = Locale.getDefault();
        String s = l.getLanguage().equals("in") ? "id" : l.getLanguage();
        return (l.getCountry().isEmpty() ? s : s + "-" + l.getCountry() + "," + s + ";q=0.9") + (s.equals("en") ? "" : ",en;q=0.7");
    }
    private Found local() throws IOException {
        Context c = view.getContext();
        String s = url, low = s.toLowerCase(Locale.ROOT);
        if (low.startsWith("about:")) return new Found("text/html", new ByteArrayInputStream(new byte[0]));
        if (low.startsWith("data:")) return data(s);
        if (low.startsWith("content:") && view.getSettings().getAllowContentAccess()) {
            Uri u = Uri.parse(s);
            String type = c.getContentResolver().getType(u);
            return new Found(type == null ? Types.ofFile(s) : type, c.getContentResolver().openInputStream(u));
        }
        if (!low.startsWith("file:")) throw new Failure(WebViewClient.ERROR_UNSUPPORTED_SCHEME, "UNKNOWN_URL_SCHEME");
        int end = 5;
        while (end < s.length() && "?#".indexOf(s.charAt(end)) < 0) end++;
        String path = Uri.decode(s.substring(5, end)), type = Types.ofFile(path);
        while (path.startsWith("//")) path = path.substring(1);
        try {
            if (path.startsWith("/android_asset/")) return new Found(type, c.getAssets().open(path.substring(15)));
            if (path.startsWith("/android_res/")) {
                String name = path.substring(13);
                Resources r = c.getResources();
                int dot = name.indexOf('.'), id = r.getIdentifier(dot < 0 ? name : name.substring(0, dot), null, c.getPackageName());
                if (id != 0) return new Found(type, r.openRawResource(id));
            } else if (view.getSettings().getAllowFileAccess()) return new Found(type, new FileInputStream(path));
        } catch (IOException | RuntimeException e) { }
        throw new Failure(WebViewClient.ERROR_UNKNOWN, "FILE_NOT_FOUND");
    }
    /** data:text/html;charset=utf-8;base64,... */
    private static Found data(String s) throws IOException {
        int comma = s.indexOf(',');
        if (comma < 0) throw new Failure(WebViewClient.ERROR_BAD_URL, "INVALID_URL");
        Found f = new Found(comma == 5 ? "text/plain" : s.substring(5, comma), null);
        if (f.type.isEmpty()) f.type = "text/plain";
        f.in = new ByteArrayInputStream(bytes(s.substring(comma + 1), s.substring(5, comma).toLowerCase(Locale.ROOT).trim().endsWith(";base64")));
        return f;
    }
    /** Apps often forget to escape their %, so one that makes no sense stays. */
    static byte[] bytes(String s, boolean base64) throws Failure {
        if (base64) try { return Base64.getMimeDecoder().decode(Escapes.decode(s)); } catch (IllegalArgumentException e) { throw new Failure(WebViewClient.ERROR_BAD_URL, "INVALID_URL"); }
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        int n = 0;
        for (int i = 0; i < b.length; i++) {
            int x = b[i] == '%' && i + 2 < b.length ? Character.digit((char) b[i + 1], 16) << 4 | Character.digit((char) b[i + 2], 16) : -1;
            if (x >= 0) i += 2;
            b[n++] = x >= 0 ? (byte) x : b[i];
        }
        return Arrays.copyOf(b, n);
    }

    // What can go wrong.

    private static Failure failure(Exception e) {
        String m = String.valueOf(e.getMessage()), why = e.getCause() == null ? m : String.valueOf(e.getCause().getMessage());
        if (e instanceof Failure) return (Failure) e;
        if (e instanceof UnknownHostException) return m.startsWith("Invalid host") ? new Failure(WebViewClient.ERROR_BAD_URL, "INVALID_URL") : new Failure(WebViewClient.ERROR_HOST_LOOKUP, "NAME_NOT_RESOLVED");
        if (e instanceof MalformedURLException) return new Failure(WebViewClient.ERROR_BAD_URL, "INVALID_URL");
        if (e instanceof SocketTimeoutException) return new Failure(WebViewClient.ERROR_TIMEOUT, "CONNECTION_TIMED_OUT");
        if (e instanceof SSLException) return new Failure(WebViewClient.ERROR_FAILED_SSL_HANDSHAKE, "SSL_PROTOCOL_ERROR");
        if (m.startsWith("Cleartext HTTP traffic")) return new Failure(WebViewClient.ERROR_UNKNOWN, "CLEARTEXT_NOT_PERMITTED");
        // Android's text for an app without the permission INTERNET.
        if (e instanceof SecurityException || m.contains("EACCES")) return new Failure(WebViewClient.ERROR_UNKNOWN, "CACHE_MISS");
        if (e instanceof ConnectException) return why.contains("UNREACH") ? new Failure(WebViewClient.ERROR_HOST_LOOKUP, "ADDRESS_UNREACHABLE") : new Failure(WebViewClient.ERROR_CONNECT, "CONNECTION_REFUSED");
        if (e instanceof SocketException) return new Failure(WebViewClient.ERROR_CONNECT, "CONNECTION_RESET");
        return m.startsWith("unexpected end of stream") ? new Failure(WebViewClient.ERROR_UNKNOWN, "EMPTY_RESPONSE") : new Failure(WebViewClient.ERROR_UNKNOWN, "INVALID_HTTP_RESPONSE");
    }
    /** What is wrong with the certificate, as a number of SslError; -1 if it is something else. */
    private static int doubt(Exception e) {
        if (e instanceof SSLPeerUnverifiedException) return SslError.SSL_IDMISMATCH;
        for (Throwable t = e.getCause(); e instanceof SSLHandshakeException && t != null; t = t.getCause()) {
            if (t instanceof CertificateExpiredException) return SslError.SSL_EXPIRED;
            if (t instanceof CertificateNotYetValidException) return SslError.SSL_NOTYETVALID;
            if (t instanceof GeneralSecurityException && t.getCause() == null) return SslError.SSL_UNTRUSTED;
        }
        return -1;
    }
}
