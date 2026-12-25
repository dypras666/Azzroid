package android.webkit;

/** Is told of things that a WebView cannot show. */
public interface DownloadListener {
    void onDownloadStart(String url, String userAgent, String contentDisposition, String mimetype, long contentLength);
}
