package azz.http;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;

/** http: and https: addresses. */
public final class HttpHandler extends URLStreamHandler {
    private final boolean secure;
    public HttpHandler(boolean secure) { this.secure = secure; }
    @Override protected int getDefaultPort() { return Site.standard(secure); }
    @Override protected URLConnection openConnection(URL u) throws IOException { return open(u, null); }
    @Override protected URLConnection openConnection(URL u, Proxy p) throws IOException {
        if (u == null || p == null) throw new IllegalArgumentException("url == null || proxy == null");
        return open(u, p);
    }
    private URLConnection open(URL u, Proxy p) { return secure ? new HttpsConnection(u, p) : new HttpConnection(u, p); }

    /** A connection for web pages and downloads. On Android the system makes those, so the cookies, passwords and checks that the app has set for its own ones do not count. */
    public static HttpURLConnection own(URL u) {
        if (u.getProtocol().equals("https")) return new HttpsConnection(u);
        HttpConnection c = new HttpConnection(u, null);
        c.own = true;
        return c;
    }
    /** An address as browsers write it: the host in small letters, no usual port, everything escaped that has to be. */
    public static String address(URL u) throws IOException {
        Site s = new Site(u);
        String user = u.getUserInfo(), ref = u.getRef();
        return u.getProtocol() + "://" + (user == null ? "" : user + "@") + s + Site.target(u) + (ref == null ? "" : "#" + Escapes.encode(ref, "\"<>`"));
    }
}
