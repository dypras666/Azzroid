package android.webkit;

import android.graphics.Bitmap;
import android.net.http.SslError;
import android.os.Message;
import android.view.KeyEvent;

/** What a WebView tells the app and asks it. The newer methods call the older ones, which many apps have. */
public class WebViewClient {
    public static final int ERROR_UNKNOWN = -1, ERROR_HOST_LOOKUP = -2, ERROR_UNSUPPORTED_AUTH_SCHEME = -3, ERROR_AUTHENTICATION = -4, ERROR_PROXY_AUTHENTICATION = -5, ERROR_CONNECT = -6, ERROR_IO = -7, ERROR_TIMEOUT = -8, ERROR_REDIRECT_LOOP = -9, ERROR_UNSUPPORTED_SCHEME = -10,
        ERROR_FAILED_SSL_HANDSHAKE = -11, ERROR_BAD_URL = -12, ERROR_FILE = -13, ERROR_FILE_NOT_FOUND = -14, ERROR_TOO_MANY_REQUESTS = -15, ERROR_UNSAFE_RESOURCE = -16;

    public boolean shouldOverrideUrlLoading(WebView v, String url) { return false; }
    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return shouldOverrideUrlLoading(v, r.getUrl().toString()); }
    public WebResourceResponse shouldInterceptRequest(WebView v, String url) { return null; }
    /** Called in the thread that fetches. */
    public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return shouldInterceptRequest(v, r.getUrl().toString()); }
    public void onPageStarted(WebView v, String url, Bitmap icon) { }
    public void onPageCommitVisible(WebView v, String url) { }
    public void onPageFinished(WebView v, String url) { }
    public void onLoadResource(WebView v, String url) { }
    public void doUpdateVisitedHistory(WebView v, String url, boolean again) { }
    public void onReceivedError(WebView v, int code, String text, String url) { }
    public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) onReceivedError(v, e.getErrorCode(), e.getDescription().toString(), r.getUrl().toString()); }
    public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse answer) { }
    public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) { h.cancel(); }
    public void onReceivedHttpAuthRequest(WebView v, HttpAuthHandler h, String host, String realm) { h.cancel(); }
    public void onFormResubmission(WebView v, Message stay, Message again) { stay.sendToTarget(); }
    public boolean shouldOverrideKeyEvent(WebView v, KeyEvent e) { return false; }
    public void onUnhandledKeyEvent(WebView v, KeyEvent e) { }
    public void onScaleChanged(WebView v, float from, float to) { }
}
