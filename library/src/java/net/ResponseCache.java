package java.net;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Where an app may keep answers. Azzroid remembers it but asks the server every time. */
public abstract class ResponseCache {
    private static ResponseCache current;
    public static synchronized ResponseCache getDefault() { return current; }
    public static synchronized void setDefault(ResponseCache c) { current = c; }
    public abstract CacheResponse get(URI uri, String method, Map<String, List<String>> request) throws IOException;
    public abstract CacheRequest put(URI uri, URLConnection c) throws IOException;
}
