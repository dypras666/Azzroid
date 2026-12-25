package android.webkit;

import android.net.Uri;
import java.util.Map;

/** Something that a page needs, or the page itself. */
public interface WebResourceRequest {
    Uri getUrl();
    boolean isForMainFrame();
    boolean isRedirect();
    boolean hasGesture();
    String getMethod();
    Map<String, String> getRequestHeaders();
}
