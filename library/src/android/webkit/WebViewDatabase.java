package android.webkit;

import android.content.Context;
import java.util.HashMap;

/** Names and passwords for servers, as long as the app runs. */
public class WebViewDatabase {
    private static final WebViewDatabase ONE = new WebViewDatabase();
    private final HashMap<String, String[]> logins = new HashMap<>();
    public static WebViewDatabase getInstance(Context c) { return ONE; }
    public synchronized void setHttpAuthUsernamePassword(String host, String realm, String user, String password) { logins.put(host + "\n" + realm, new String[] {user, password}); }
    public synchronized String[] getHttpAuthUsernamePassword(String host, String realm) { String[] l = logins.get(host + "\n" + realm); return l == null ? null : l.clone(); }
    public synchronized boolean hasHttpAuthUsernamePassword() { return !logins.isEmpty(); }
    public synchronized void clearHttpAuthUsernamePassword() { logins.clear(); }
    public boolean hasUsernamePassword() { return false; }
    public void clearUsernamePassword() { }
    public boolean hasFormData() { return false; }
    public void clearFormData() { }
}
