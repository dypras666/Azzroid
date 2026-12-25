package java.net;

/** Knows the names and passwords that servers and proxies ask for. */
public abstract class Authenticator {
    public enum RequestorType { PROXY, SERVER }
    private static Authenticator current;

    private String host, protocol, prompt, scheme;
    private InetAddress site;
    private int port;
    private URL url;
    private RequestorType type;

    public static synchronized void setDefault(Authenticator a) { current = a; }
    public static Authenticator getDefault() { return current; }

    public static PasswordAuthentication requestPasswordAuthentication(InetAddress site, int port, String protocol, String prompt, String scheme) { return requestPasswordAuthentication(null, site, port, protocol, prompt, scheme, null, RequestorType.SERVER); }
    public static PasswordAuthentication requestPasswordAuthentication(String host, InetAddress site, int port, String protocol, String prompt, String scheme) { return requestPasswordAuthentication(host, site, port, protocol, prompt, scheme, null, RequestorType.SERVER); }
    public static PasswordAuthentication requestPasswordAuthentication(String host, InetAddress site, int port, String protocol, String prompt, String scheme, URL url, RequestorType type) {
        Authenticator a = current;
        if (a == null) return null;
        synchronized (a) {
            a.host = host;
            a.site = site;
            a.port = port;
            a.protocol = protocol;
            a.prompt = prompt;
            a.scheme = scheme;
            a.url = url;
            a.type = type;
            return a.getPasswordAuthentication();
        }
    }

    protected PasswordAuthentication getPasswordAuthentication() { return null; }
    protected final String getRequestingHost() { return host; }
    protected final InetAddress getRequestingSite() { return site; }
    protected final int getRequestingPort() { return port; }
    protected final String getRequestingProtocol() { return protocol; }
    protected final String getRequestingPrompt() { return prompt; }
    protected final String getRequestingScheme() { return scheme; }
    protected URL getRequestingURL() { return url; }
    protected RequestorType getRequestorType() { return type; }
}
