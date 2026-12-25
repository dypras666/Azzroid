package android.net;

import android.content.Context;

/** What old programs ask for the proxy of the system. There is none; one that the app sets is in its properties. */
public final class Proxy {
    public static final String PROXY_CHANGE_ACTION = "android.intent.action.PROXY_CHANGE";
    public Proxy() { }
    public static String getHost(Context c) { return getDefaultHost(); }
    public static int getPort(Context c) { return getDefaultPort(); }
    public static String getDefaultHost() { String s = System.getProperty("http.proxyHost"); return s == null || s.isEmpty() ? null : s; }
    public static int getDefaultPort() { try { return getDefaultHost() == null ? -1 : Integer.parseInt(System.getProperty("http.proxyPort")); } catch (NumberFormatException e) { return -1; } }
}
