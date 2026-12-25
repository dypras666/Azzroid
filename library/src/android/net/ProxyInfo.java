package android.net;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Another computer through which connections go. */
public class ProxyInfo extends Packed {
    private final String host;
    private final int port;
    private final String[] except;
    private final Uri script;

    private ProxyInfo(String host, int port, String[] except, Uri script) { this.host = host; this.port = port; this.except = except; this.script = script; }
    public ProxyInfo(ProxyInfo p) { this(p == null ? null : p.host, p == null ? 0 : p.port, p == null ? new String[0] : p.except, p == null ? Uri.EMPTY : p.script); }
    public static ProxyInfo buildDirectProxy(String host, int port) { return buildDirectProxy(host, port, new ArrayList<>()); }
    public static ProxyInfo buildDirectProxy(String host, int port, List<String> except) { return new ProxyInfo(host, port, except.toArray(new String[0]), Uri.EMPTY); }
    public static ProxyInfo buildPacProxy(Uri script) { return buildPacProxy(script, -1); }
    public static ProxyInfo buildPacProxy(Uri script, int port) {
        if (script == null) throw new NullPointerException();
        return new ProxyInfo("localhost", port, new String[0], script);
    }

    public String getHost() { return host; }
    public int getPort() { return port; }
    public String[] getExclusionList() { return except; }
    public Uri getPacFileUrl() { return script; }
    public boolean isValid() { return !Uri.EMPTY.equals(script) || host != null && !host.isEmpty() && port > 0 && port < 65536; }
    @Override public boolean equals(Object o) {
        if (!(o instanceof ProxyInfo)) return false;
        ProxyInfo p = (ProxyInfo) o;
        return Objects.equals(host, p.host) && port == p.port && Arrays.equals(except, p.except) && Objects.equals(script, p.script);
    }
    @Override public int hashCode() { return Objects.hashCode(host) + Arrays.hashCode(except) + port; }
    @Override public String toString() { return (Uri.EMPTY.equals(script) ? "" : "PAC Script: " + script) + (host == null ? "[ProxyProperties.mHost == null]" : "[" + host + "] " + port + (except.length == 0 ? "" : " xl=" + String.join(",", except))); }
}
