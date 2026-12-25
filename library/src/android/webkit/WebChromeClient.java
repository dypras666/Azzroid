package android.webkit;

import android.graphics.Bitmap;

/** What a WebView tells the frame around it. The questions that only scripts lead to never come, so they are not here. */
public class WebChromeClient {
    public void onProgressChanged(WebView v, int percent) { }
    public void onReceivedTitle(WebView v, String title) { }
    public void onReceivedIcon(WebView v, Bitmap icon) { }
}
