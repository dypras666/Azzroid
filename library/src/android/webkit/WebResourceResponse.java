package android.webkit;

import java.io.InputStream;
import java.util.Map;

/** An answer that the app gives itself, or what is known about one of a server. */
public class WebResourceResponse {
    private String type, encoding, reason;
    private int status;
    private Map<String, String> headers;
    private InputStream data;

    public WebResourceResponse(String type, String encoding, InputStream data) { this.type = type; this.encoding = encoding; setData(data); }
    public WebResourceResponse(String type, String encoding, int status, String reason, Map<String, String> headers, InputStream data) {
        this(type, encoding, data);
        setStatusCodeAndReasonPhrase(status, reason);
        setResponseHeaders(headers);
    }
    /** From a server, which may say what it likes. */
    WebResourceResponse(int status, String reason, String type, String encoding, Map<String, String> headers) { this(type, encoding, null); this.status = status; this.reason = reason; this.headers = headers; }
    public void setMimeType(String s) { type = s; }
    public String getMimeType() { return type; }
    public void setEncoding(String s) { encoding = s; }
    public String getEncoding() { return encoding; }
    public void setStatusCodeAndReasonPhrase(int code, String phrase) {
        if (code < 100) throw new IllegalArgumentException("statusCode can't be less than 100.");
        if (code > 599) throw new IllegalArgumentException("statusCode can't be greater than 599.");
        if (code > 299 && code < 400) throw new IllegalArgumentException("statusCode can't be in the [300, 399] range.");
        if (phrase == null) throw new IllegalArgumentException("reasonPhrase can't be null.");
        if (phrase.trim().isEmpty()) throw new IllegalArgumentException("reasonPhrase can't be empty.");
        for (int i = 0; i < phrase.length(); i++) if (phrase.charAt(i) > 127) throw new IllegalArgumentException("reasonPhrase can't contain non-ASCII characters.");
        status = code;
        reason = phrase;
    }
    public int getStatusCode() { return status; }
    public String getReasonPhrase() { return reason; }
    public void setResponseHeaders(Map<String, String> h) { headers = h; }
    public Map<String, String> getResponseHeaders() { return headers; }
    public void setData(InputStream in) { data = in; }
    public InputStream getData() { return data; }
}
