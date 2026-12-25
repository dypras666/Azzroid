package java.net;

import azz.http.Dates;
import azz.http.Headers;
import azz.http.Types;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** One request for what a URL points at, and the answer. What a protocol does not have is null, 0 or -1. */
public abstract class URLConnection {
    private static volatile FileNameMap names = Types::ofFile;
    private static ContentHandlerFactory factory;
    private static boolean defaultInteraction, defaultCaches = true;
    private static final java.util.HashMap<String, Boolean> caches = new java.util.HashMap<>();

    protected URL url;
    protected boolean doInput = true, doOutput, allowUserInteraction = defaultInteraction, useCaches, connected;
    protected long ifModifiedSince;
    private int connectTimeout, readTimeout;
    private Headers asked;

    protected URLConnection(URL url) { this.url = url; useCaches = url == null ? defaultCaches : getDefaultUseCaches(url.getProtocol()); }
    public abstract void connect() throws IOException;
    private void open() { if (connected) throw new IllegalStateException("Already connected"); }

    public URL getURL() { return url; }
    public InputStream getInputStream() throws IOException { throw new UnknownServiceException("protocol doesn't support input"); }
    public OutputStream getOutputStream() throws IOException { throw new UnknownServiceException("protocol doesn't support output"); }
    @Override public String toString() { return getClass().getName() + ":" + url; }

    public void setConnectTimeout(int ms) { if (ms < 0) throw new IllegalArgumentException("timeout can not be negative"); connectTimeout = ms; }
    public int getConnectTimeout() { return connectTimeout; }
    public void setReadTimeout(int ms) { if (ms < 0) throw new IllegalArgumentException("timeout can not be negative"); readTimeout = ms; }
    public int getReadTimeout() { return readTimeout; }

    public void setDoInput(boolean on) { open(); doInput = on; }
    public boolean getDoInput() { return doInput; }
    public void setDoOutput(boolean on) { open(); doOutput = on; }
    public boolean getDoOutput() { return doOutput; }
    public void setAllowUserInteraction(boolean on) { open(); allowUserInteraction = on; }
    public boolean getAllowUserInteraction() { return allowUserInteraction; }
    public static void setDefaultAllowUserInteraction(boolean on) { defaultInteraction = on; }
    public static boolean getDefaultAllowUserInteraction() { return defaultInteraction; }
    public void setUseCaches(boolean on) { open(); useCaches = on; }
    public boolean getUseCaches() { return useCaches; }
    public void setDefaultUseCaches(boolean on) { defaultCaches = on; }
    public boolean getDefaultUseCaches() { return defaultCaches; }
    public static void setDefaultUseCaches(String protocol, boolean on) { synchronized (caches) { caches.put(protocol.toLowerCase(java.util.Locale.US), on); } }
    public static boolean getDefaultUseCaches(String protocol) { synchronized (caches) { Boolean b = caches.get(protocol.toLowerCase(java.util.Locale.US)); return b == null ? defaultCaches : b; } }
    public void setIfModifiedSince(long ms) { open(); ifModifiedSince = ms; }
    public long getIfModifiedSince() { return ifModifiedSince; }

    private Headers asked(String name) {
        open();
        if (name == null) throw new NullPointerException("key is null");
        return asked == null ? asked = new Headers() : asked;
    }
    public void setRequestProperty(String name, String value) { asked(name).set(name, value); }
    public void addRequestProperty(String name, String value) { asked(name).add(name, value); }
    public String getRequestProperty(String name) { open(); return asked == null || name == null ? null : asked.get(name); }
    public Map<String, List<String>> getRequestProperties() { open(); return asked == null ? Collections.emptyMap() : asked.map(null); }
    @Deprecated public static void setDefaultRequestProperty(String name, String value) { }
    @Deprecated public static String getDefaultRequestProperty(String name) { return null; }

    public String getHeaderField(String name) { return null; }
    public String getHeaderField(int n) { return null; }
    public String getHeaderFieldKey(int n) { return null; }
    public Map<String, List<String>> getHeaderFields() { return Collections.emptyMap(); }
    public int getHeaderFieldInt(String name, int otherwise) { try { return Integer.parseInt(getHeaderField(name)); } catch (NumberFormatException e) { return otherwise; } }
    public long getHeaderFieldLong(String name, long otherwise) { try { return Long.parseLong(getHeaderField(name)); } catch (NumberFormatException e) { return otherwise; } }
    public long getHeaderFieldDate(String name, long otherwise) { String s = getHeaderField(name); long t = s == null ? Dates.NONE : Dates.parse(s); return t == Dates.NONE ? otherwise : t; }
    public String getContentType() { return getHeaderField("content-type"); }
    public String getContentEncoding() { return getHeaderField("content-encoding"); }
    public int getContentLength() { long n = getContentLengthLong(); return n > Integer.MAX_VALUE ? -1 : (int) n; }
    public long getContentLengthLong() { return getHeaderFieldLong("content-length", -1); }
    public long getExpiration() { return getHeaderFieldDate("expires", 0); }
    public long getDate() { return getHeaderFieldDate("date", 0); }
    public long getLastModified() { return getHeaderFieldDate("last-modified", 0); }

    /** The stream, unless the app has said that it knows better what to make of this type. */
    public Object getContent() throws IOException { InputStream s = getInputStream(); ContentHandler h = handler(); return h == null ? s : h.getContent(this); }
    public Object getContent(Class<?>[] types) throws IOException {
        InputStream s = getInputStream();
        ContentHandler h = handler();
        if (h != null) return h.getContent(this, types);
        for (Class<?> t : types) if (t.isInstance(s)) return s;
        return null;
    }
    private ContentHandler handler() {
        ContentHandlerFactory f;
        synchronized (URLConnection.class) { f = factory; }
        String type = getContentType();
        if (f == null || type == null) return null;
        int end = type.indexOf(';');
        return f.createContentHandler((end < 0 ? type : type.substring(0, end)).trim().toLowerCase(java.util.Locale.ROOT));
    }
    public static synchronized void setContentHandlerFactory(ContentHandlerFactory f) { if (factory != null) throw new Error("factory already defined"); factory = f; }

    public static FileNameMap getFileNameMap() { return names; }
    public static void setFileNameMap(FileNameMap map) { names = map; }
    public static String guessContentTypeFromName(String name) { return names.getContentTypeFor(name); }
    /** From the first bytes, which are still there afterwards. */
    public static String guessContentTypeFromStream(InputStream s) throws IOException {
        if (!s.markSupported()) return null;
        byte[] b = new byte[16];
        int n = 0;
        s.mark(b.length);
        while (n < b.length) { int k = s.read(b, n, b.length - n); if (k < 0) break; n += k; }
        s.reset();
        return Types.ofBytes(b, n);
    }
}
