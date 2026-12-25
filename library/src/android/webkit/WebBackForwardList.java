package android.webkit;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** A copy of where a WebView has been. */
public class WebBackForwardList implements Cloneable, Serializable {
    private final ArrayList<WebHistoryItem> items = new ArrayList<>();
    private final int at;

    WebBackForwardList(List<WebHistoryItem> all, int at) { for (WebHistoryItem i : all) items.add(i.clone()); this.at = at; }
    public WebHistoryItem getCurrentItem() { return getItemAtIndex(at); }
    public int getCurrentIndex() { return at; }
    public WebHistoryItem getItemAtIndex(int i) { return i < 0 || i >= items.size() ? null : items.get(i); }
    public int getSize() { return items.size(); }
    @Override protected WebBackForwardList clone() { return new WebBackForwardList(items, at); }
}
