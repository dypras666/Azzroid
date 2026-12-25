package android.webkit;

import java.util.Collections;
import java.util.Map;

/** What scripts have stored: nothing. */
public class WebStorage {
    private static final WebStorage ONE = new WebStorage();
    public static WebStorage getInstance() { return ONE; }
    public void getOrigins(ValueCallback<Map> to) { WebView.MAIN.post(() -> to.onReceiveValue(Collections.emptyMap())); }
    public void getUsageForOrigin(String origin, ValueCallback<Long> to) { WebView.MAIN.post(() -> to.onReceiveValue(0L)); }
    public void getQuotaForOrigin(String origin, ValueCallback<Long> to) { WebView.MAIN.post(() -> to.onReceiveValue(0L)); }
    public void setQuotaForOrigin(String origin, long bytes) { }
    public void deleteOrigin(String origin) { }
    public void deleteAllData() { }
}
