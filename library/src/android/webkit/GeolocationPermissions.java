package android.webkit;

import java.util.Collections;
import java.util.Set;

/** Which pages may know where the user is. Without scripts nobody asks. */
public class GeolocationPermissions {
    public interface Callback { void invoke(String origin, boolean allow, boolean retain); }
    private static final GeolocationPermissions ONE = new GeolocationPermissions();
    public static GeolocationPermissions getInstance() { return ONE; }
    public void getOrigins(ValueCallback<Set<String>> to) { WebView.MAIN.post(() -> to.onReceiveValue(Collections.emptySet())); }
    public void getAllowed(String origin, ValueCallback<Boolean> to) { WebView.MAIN.post(() -> to.onReceiveValue(false)); }
    public void allow(String origin) { }
    public void clear(String origin) { }
    public void clearAll() { }
}
