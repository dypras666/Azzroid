package java.net;

import java.io.IOException;
import java.io.InputStream;

/** A request with the methods and answers of HTTP. What URL.openConnection() returns is azz.http.HttpConnection. */
public abstract class HttpURLConnection extends URLConnection {
    public static final int HTTP_OK = 200, HTTP_CREATED = 201, HTTP_ACCEPTED = 202, HTTP_NOT_AUTHORITATIVE = 203, HTTP_NO_CONTENT = 204, HTTP_RESET = 205, HTTP_PARTIAL = 206;
    public static final int HTTP_MULT_CHOICE = 300, HTTP_MOVED_PERM = 301, HTTP_MOVED_TEMP = 302, HTTP_SEE_OTHER = 303, HTTP_NOT_MODIFIED = 304, HTTP_USE_PROXY = 305;
    public static final int HTTP_BAD_REQUEST = 400, HTTP_UNAUTHORIZED = 401, HTTP_PAYMENT_REQUIRED = 402, HTTP_FORBIDDEN = 403, HTTP_NOT_FOUND = 404, HTTP_BAD_METHOD = 405, HTTP_NOT_ACCEPTABLE = 406, HTTP_PROXY_AUTH = 407, HTTP_CLIENT_TIMEOUT = 408, HTTP_CONFLICT = 409, HTTP_GONE = 410, HTTP_LENGTH_REQUIRED = 411, HTTP_PRECON_FAILED = 412, HTTP_ENTITY_TOO_LARGE = 413, HTTP_REQ_TOO_LONG = 414, HTTP_UNSUPPORTED_TYPE = 415;
    public static final int HTTP_SERVER_ERROR = 500, HTTP_INTERNAL_ERROR = 500, HTTP_NOT_IMPLEMENTED = 501, HTTP_BAD_GATEWAY = 502, HTTP_UNAVAILABLE = 503, HTTP_GATEWAY_TIMEOUT = 504, HTTP_VERSION = 505;
    private static final java.util.List<String> METHODS = java.util.Arrays.asList("GET", "POST", "HEAD", "OPTIONS", "PUT", "DELETE", "TRACE", "PATCH");
    private static boolean follow = true;

    protected String method = "GET", responseMessage;
    protected int chunkLength = -1, fixedContentLength = -1, responseCode = -1;
    protected long fixedContentLengthLong = -1;
    protected boolean instanceFollowRedirects = follow;

    protected HttpURLConnection(URL u) { super(u); }
    public abstract void disconnect();
    public abstract boolean usingProxy();

    public static void setFollowRedirects(boolean on) { follow = on; }
    public static boolean getFollowRedirects() { return follow; }
    public void setInstanceFollowRedirects(boolean on) { instanceFollowRedirects = on; }
    public boolean getInstanceFollowRedirects() { return instanceFollowRedirects; }
    public void setAuthenticator(Authenticator a) { throw new UnsupportedOperationException("Supplying an authenticator is not supported by " + getClass()); }

    public void setRequestMethod(String m) throws ProtocolException {
        if (connected) throw new ProtocolException("Can't reset method: already connected");
        if (!METHODS.contains(m)) throw new ProtocolException("Invalid HTTP method: " + m);
        method = m;
    }
    public String getRequestMethod() { return method; }

    private void mode(boolean chunked) {
        if (connected) throw new IllegalStateException(chunked ? "Can't set streaming mode: already connected" : "Already connected");
        if (chunked ? fixedContentLengthLong != -1 || fixedContentLength != -1 : chunkLength != -1) throw new IllegalStateException(chunked ? "Fixed length streaming mode set" : "Chunked encoding streaming mode set");
    }
    /** The body has exactly so many bytes, which go out as they are written. */
    public void setFixedLengthStreamingMode(int n) { setFixedLengthStreamingMode((long) n); }
    public void setFixedLengthStreamingMode(long n) {
        mode(false);
        if (n < 0) throw new IllegalArgumentException("invalid content length");
        fixedContentLengthLong = n;
        fixedContentLength = (int) Math.min(n, Integer.MAX_VALUE);
    }
    /** The body goes out in pieces, and nobody knows how many there will be. */
    public void setChunkedStreamingMode(int n) { mode(true); chunkLength = n <= 0 ? 1024 : n; }

    /** For connections that apps make: from the status line, which is header 0. */
    public int getResponseCode() throws IOException {
        if (responseCode != -1) return responseCode;
        Exception wrong = null;
        try { getInputStream(); } catch (IOException | RuntimeException e) { wrong = e; }
        String line = getHeaderField(0);
        if (line == null && wrong instanceof IOException) throw (IOException) wrong;
        if (line == null && wrong != null) throw (RuntimeException) wrong;
        if (line == null || !line.startsWith("HTTP/1.")) return -1;
        int at = line.indexOf(' '), end = at < 0 ? -1 : line.indexOf(' ', at + 1);
        if (at < 0) return -1;
        if (end > 0) responseMessage = line.substring(end + 1);
        try { responseCode = Integer.parseInt(line.substring(at + 1, end < 0 ? line.length() : end)); } catch (NumberFormatException e) { }
        return responseCode;
    }
    public String getResponseMessage() throws IOException { getResponseCode(); return responseMessage; }
    public InputStream getErrorStream() { return null; }
}
