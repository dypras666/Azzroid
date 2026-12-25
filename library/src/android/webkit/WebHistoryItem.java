package android.webkit;

import android.graphics.Bitmap;

/** A page that a WebView has shown. */
public class WebHistoryItem implements Cloneable {
    String url, original, title = "";
    /** For a page that cannot be fetched again: what is in it, its type, and the address that its links start from. */
    byte[] data;
    String type, base;
    int scroll;

    WebHistoryItem(String url) { this.url = original = url; }
    public String getUrl() { return url; }
    public String getOriginalUrl() { return original; }
    public String getTitle() { return title; }
    public Bitmap getFavicon() { return null; }
    @Override protected WebHistoryItem clone() { try { return (WebHistoryItem) super.clone(); } catch (CloneNotSupportedException e) { throw new AssertionError(e); } }
}
