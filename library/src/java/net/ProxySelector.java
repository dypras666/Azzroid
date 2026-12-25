package java.net;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Says which proxies to try for an address. The one that apps get when they do not set their own reads the system properties, as on Android. */
public abstract class ProxySelector {
    private static ProxySelector current = new Properties();

    public static synchronized ProxySelector getDefault() { return current; }
    public static synchronized void setDefault(ProxySelector s) { current = s; }
    /** One proxy for all http and https addresses; none if it is null. */
    public static ProxySelector of(InetSocketAddress proxy) {
        List<Proxy> one = Collections.singletonList(proxy == null ? Proxy.NO_PROXY : new Proxy(Proxy.Type.HTTP, proxy)), none = Collections.singletonList(Proxy.NO_PROXY);
        return new ProxySelector() {
            @Override public List<Proxy> select(URI uri) { return scheme(uri).equals("http") || scheme(uri).equals("https") ? one : none; }
            @Override public void connectFailed(URI uri, SocketAddress address, IOException e) { }
        };
    }
    public abstract List<Proxy> select(URI uri);
    public abstract void connectFailed(URI uri, SocketAddress address, IOException e);

    private static String scheme(URI uri) {
        if (uri == null) throw new IllegalArgumentException("uri == null");
        if (uri.getScheme() == null) throw new IllegalArgumentException("scheme == null");
        return uri.getScheme().toLowerCase(Locale.ROOT);
    }

    private static final class Properties extends ProxySelector {
        @Override public List<Proxy> select(URI uri) { return Collections.singletonList(one(scheme(uri), uri.getHost())); }
        @Override public void connectFailed(URI uri, SocketAddress address, IOException e) { if (uri == null || address == null || e == null) throw new IllegalArgumentException(); }

        private static Proxy one(String scheme, String host) {
            boolean web = scheme.equals("http") || scheme.equals("https") || scheme.equals("ftp");
            if (!web && !scheme.equals("socket")) return Proxy.NO_PROXY;
            Proxy p = null;
            if (web) {
                if (host != null && listed(host, System.getProperty(scheme + ".nonProxyHosts"))) return Proxy.NO_PROXY;
                int port = scheme.equals("https") ? 443 : 80;
                p = read(scheme + ".proxy", Proxy.Type.HTTP, port);
                if (p == null) p = read("proxy", Proxy.Type.HTTP, port);
            }
            if (p == null) p = read("socksProxy", Proxy.Type.SOCKS, 1080);
            return p == null ? Proxy.NO_PROXY : p;
        }
        private static Proxy read(String name, Proxy.Type type, int port) {
            String host = System.getProperty(name + "Host"), number = System.getProperty(name + "Port");
            if (host == null || host.isEmpty()) return null;
            try { if (number != null) port = Integer.parseInt(number.trim()); } catch (NumberFormatException e) { }
            return new Proxy(type, InetSocketAddress.createUnresolved(host, port < 0 || port > 65535 ? 80 : port));
        }
        /** Names with | between them, in which * stands for anything. */
        private static boolean listed(String host, String names) {
            if (names != null) for (String n : names.split("\\|")) if (fits(host.toLowerCase(Locale.ROOT), n.trim().toLowerCase(Locale.ROOT))) return true;
            return false;
        }
        private static boolean fits(String s, String pattern) {
            String[] parts = pattern.split("\\*", -1);
            if (parts.length == 1) return s.equals(pattern);
            if (!s.startsWith(parts[0])) return false;
            int at = parts[0].length(), last = parts.length - 1;
            for (int i = 1; i < last; i++) { int k = s.indexOf(parts[i], at); if (k < 0) return false; at = k + parts[i].length(); }
            return s.length() - parts[last].length() >= at && s.endsWith(parts[last]);
        }
    }
}
