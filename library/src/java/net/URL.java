package java.net;

import azz.http.FileHandler;
import azz.http.HttpHandler;
import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Locale;

/** Where something is, and by which protocol it can be had. */
public final class URL implements Serializable {
    private static final HashMap<String, URLStreamHandler> handlers = new HashMap<>();
    private static URLStreamHandlerFactory factory;

    private String protocol, authority, userInfo, host, path, query, ref;
    private int port = -1;
    transient URLStreamHandler handler;

    public URL(String protocol, String host, int port, String file) throws MalformedURLException { this(protocol, host, port, file, null); }
    public URL(String protocol, String host, String file) throws MalformedURLException { this(protocol, host, -1, file, null); }
    public URL(String protocol, String host, int port, String file, URLStreamHandler handler) throws MalformedURLException {
        this.protocol = protocol.toLowerCase(Locale.ROOT);
        if (host != null) {
            this.host = host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host;
            if (port < -1) throw new MalformedURLException("Invalid port number :" + port);
            this.port = port;
            authority = port == -1 ? this.host : this.host + ":" + port;
        }
        int hash = file.indexOf('#');
        if (hash >= 0) { ref = file.substring(hash + 1); file = file.substring(0, hash); }
        int mark = file.lastIndexOf('?');
        if (mark >= 0) { query = file.substring(mark + 1); file = file.substring(0, mark); }
        // Android puts in the / that is missing.
        path = !file.isEmpty() && file.charAt(0) != '/' && host != null && !host.isEmpty() ? "/" + file : file;
        this.handler = handler == null ? handler(this.protocol) : handler;
    }
    public URL(String spec) throws MalformedURLException { this(null, spec, (URLStreamHandler) null); }
    public URL(URL context, String spec) throws MalformedURLException { this(context, spec, null); }
    public URL(URL context, String spec, URLStreamHandler handler) throws MalformedURLException {
        try {
            int start = 0, limit = spec.length();
            while (limit > 0 && spec.charAt(limit - 1) <= ' ') limit--;
            while (start < limit && spec.charAt(start) <= ' ') start++;
            if (spec.regionMatches(true, start, "url:", 0, 4)) start += 4;
            int colon = start;
            while (colon < limit && spec.charAt(colon) != ':' && spec.charAt(colon) != '/' && (colon > start || spec.charAt(colon) != '#')) colon++;
            String own = colon < limit && spec.charAt(colon) == ':' && protocol(spec, start, colon) ? spec.substring(start, colon).toLowerCase(Locale.ROOT) : null;
            if (own != null) start = colon + 1;
            protocol = own;
            boolean relative = false;
            if (context != null && (own == null || own.equalsIgnoreCase(context.protocol))) {
                if (handler == null) handler = context.handler;
                // "http:x" next to an address of http is x there, as it was before RFC 2396.
                relative = own == null || context.path != null && context.path.startsWith("/");
                if (relative) {
                    protocol = context.protocol;
                    authority = context.authority;
                    userInfo = context.userInfo;
                    host = context.host;
                    port = context.port;
                    path = context.path;
                }
            }
            if (protocol == null) throw new MalformedURLException("no protocol: " + spec);
            this.handler = handler == null ? handler(protocol) : handler;
            int hash = spec.indexOf('#', start);
            if (hash >= 0 && hash < limit) { ref = spec.substring(hash + 1, limit); limit = hash; }
            if (relative && start == limit) { query = context.query; if (ref == null) ref = context.ref; }
            this.handler.parseURL(this, spec, start, limit);
        } catch (MalformedURLException e) { throw e; } catch (RuntimeException e) {
            MalformedURLException m = new MalformedURLException(e.getMessage());
            m.initCause(e);
            throw m;
        }
    }
    public static URL of(URI uri, URLStreamHandler handler) throws MalformedURLException {
        if (!uri.isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        return new URL(null, uri.toString(), handler);
    }
    private static boolean protocol(String s, int from, int to) {
        if (from == to || !Character.isLetter(s.charAt(from))) return false;
        for (int i = from + 1; i < to; i++) if (!Character.isLetterOrDigit(s.charAt(i)) && "+-.".indexOf(s.charAt(i)) < 0) return false;
        return true;
    }

    private static URLStreamHandler handler(String protocol) throws MalformedURLException {
        URLStreamHandlerFactory f;
        synchronized (handlers) {
            URLStreamHandler h = handlers.get(protocol);
            if (h != null) return h;
            f = factory;
        }
        URLStreamHandler h = f == null ? null : f.createURLStreamHandler(protocol);
        if (h == null) switch (protocol) {
            case "http": h = new HttpHandler(false); break;
            case "https": h = new HttpHandler(true); break;
            case "file": h = new FileHandler(); break;
            default: throw new MalformedURLException("unknown protocol: " + protocol);
        }
        synchronized (handlers) { URLStreamHandler other = handlers.putIfAbsent(protocol, h); return other == null ? h : other; }
    }
    public static void setURLStreamHandlerFactory(URLStreamHandlerFactory f) {
        synchronized (handlers) {
            if (factory != null) throw new Error("factory already defined");
            handlers.clear();
            factory = f;
        }
    }
    /** For the handler, which has read the text. */
    void set(String protocol, String host, int port, String authority, String userInfo, String path, String query, String ref) {
        this.protocol = protocol;
        this.host = host;
        this.port = port;
        this.authority = authority;
        this.userInfo = userInfo;
        this.path = path;
        this.query = query;
        this.ref = ref;
    }

    public String getProtocol() { return protocol; }
    public String getAuthority() { return authority; }
    public String getUserInfo() { return userInfo; }
    public String getHost() { return host; }
    public int getPort() { return port; }
    public int getDefaultPort() { return handler.getDefaultPort(); }
    public String getPath() { return path; }
    public String getQuery() { return query; }
    public String getFile() { return query == null ? path : path + "?" + query; }
    public String getRef() { return ref; }

    @Override public boolean equals(Object o) { return o instanceof URL && handler.equals(this, (URL) o); }
    @Override public int hashCode() { return handler.hashCode(this); }
    public boolean sameFile(URL o) { return handler.sameFile(this, o); }
    @Override public String toString() { return toExternalForm(); }
    public String toExternalForm() { return handler.toExternalForm(this); }
    public URI toURI() throws URISyntaxException { return new URI(toString()); }

    public URLConnection openConnection() throws IOException { return handler.openConnection(this); }
    public URLConnection openConnection(Proxy proxy) throws IOException {
        if (proxy == null) throw new IllegalArgumentException("proxy can not be null");
        return handler.openConnection(this, proxy);
    }
    public final InputStream openStream() throws IOException { return openConnection().getInputStream(); }
    public final Object getContent() throws IOException { return openConnection().getContent(); }
    public final Object getContent(Class<?>[] types) throws IOException { return openConnection().getContent(types); }
}
