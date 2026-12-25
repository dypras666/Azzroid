package android.net.http;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.net.CacheRequest;
import java.net.CacheResponse;
import java.net.ResponseCache;
import java.net.URI;
import java.net.URLConnection;
import java.util.List;
import java.util.Map;

/** Apps can install it and ask for its numbers, but it is empty: every answer comes from the network. */
public final class HttpResponseCache extends ResponseCache implements Closeable {
    private final File folder;
    private final long most;
    private HttpResponseCache(File folder, long most) { this.folder = folder; this.most = most; }

    public static HttpResponseCache getInstalled() { ResponseCache c = ResponseCache.getDefault(); return c instanceof HttpResponseCache ? (HttpResponseCache) c : null; }
    public static synchronized HttpResponseCache install(File folder, long most) throws IOException {
        HttpResponseCache c = getInstalled();
        if (c != null && c.folder.equals(folder) && c.most == most) return c;
        if (most <= 0) throw new IllegalArgumentException("maxSize <= 0");
        if (folder == null) throw new NullPointerException("directory == null");
        c = new HttpResponseCache(folder, most);
        ResponseCache.setDefault(c);
        return c;
    }
    @Override public CacheResponse get(URI uri, String method, Map<String, List<String>> headers) { return null; }
    @Override public CacheRequest put(URI uri, URLConnection c) { return null; }
    public long size() { return 0; }
    public long maxSize() { return most; }
    public void flush() { }
    public int getNetworkCount() { return 0; }
    public int getHitCount() { return 0; }
    public int getRequestCount() { return 0; }
    @Override public void close() { if (ResponseCache.getDefault() == this) ResponseCache.setDefault(null); }
    public void delete() { close(); }
}
