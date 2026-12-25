package android.webkit;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import azz.App;
import azz.http.HttpHandler;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Web pages without a browser engine. They are fetched as a browser does it, with cookies, redirects, a history and all the calls to the app's clients, and shown as their text, links and pictures, one below the other.
 * There are no scripts and there is no layout. Methods that an app may override are never called from in here.
 */
public class WebView extends ScrollView {
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WebViewClient NOBODY = new WebViewClient();
    private static final int PLACES = 50;

    private final WebSettings settings = new WebSettings(this);
    private final FrameLayout all = new FrameLayout(getContext());
    private final LinearLayout body = new LinearLayout(getContext());
    /** A link in a text wants to start an activity. This is where it learns that it is in a page. */
    private final Context links = new ContextWrapper(getContext()) { @Override public void startActivity(Intent i) { tapped(i.getDataString()); } };
    private final ArrayList<WebHistoryItem> past = new ArrayList<>();
    private int at = -1, percent = 100, paper = Color.WHITE, refreshes;
    private WebViewClient client;
    private WebChromeClient chrome;
    private DownloadListener downloads;
    private Load load;
    private Pictures pictures;
    /** What is shown: a page, where its links start from, or a picture. */
    private String html, base = "about:blank", /** Where the page really came from, whatever it says in <base>. */ place = base;
    private Bitmap picture;
    private boolean dead;
    {
        int d = px(8);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(d, d, d, d);
        all.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        all.setBackgroundColor(paper);
        super.addView(all, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setFillViewport(true);
    }

    public WebView(Context c) { super(c); }
    public WebView(Context c, AttributeSet a) { super(c, a); }
    public WebView(Context c, AttributeSet a, int style) { super(c, a, style); }
    public WebView(Context c, AttributeSet a, int style, int resource) { super(c, a, style, resource); }
    public WebView(Context c, AttributeSet a, int style, boolean secret) { super(c, a, style); }
    private int px(float dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }

    // Views that the app puts on the page.

    @Override public void addView(View v) { all.addView(v); }
    @Override public void addView(View v, int i) { all.addView(v); }
    @Override public void addView(View v, int width, int height) { all.addView(v, width, height); }
    @Override public void addView(View v, ViewGroup.LayoutParams p) { all.addView(v, p); }
    @Override public void addView(View v, int i, ViewGroup.LayoutParams p) { all.addView(v, p); }
    @Override public void removeView(View v) { if (v != body) all.removeView(v); }
    @Override public void removeAllViews() { while (all.getChildCount() > 1) all.removeViewAt(1); }

    // Addresses.

    /** Where a scheme like "http:" ends, or -1. In "example.com:80" there is none. */
    private static int scheme(String s) {
        int i = 0;
        while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) && s.charAt(i) < 128 || i > 0 && "+-.".indexOf(s.charAt(i)) >= 0)) i++;
        if (i == 0 || i >= s.length() || s.charAt(i) != ':' || !Character.isLetter(s.charAt(0))) return -1;
        boolean host = s.lastIndexOf('.', i) >= 0 || s.startsWith("localhost"), port = i + 1 < s.length() && Character.isDigit(s.charAt(i + 1));
        return host && port ? -1 : i;
    }
    /** What an address in a page or from a server means, as browsers write it; null if it means nothing. */
    static String absolute(String from, String s) {
        s = s.trim().replace("\n", "").replace("\r", "").replace("\t", "");
        int i = scheme(s);
        String way = i < 0 ? "" : s.substring(0, i).toLowerCase(Locale.ROOT);
        if (i >= 0 && !way.equals("http") && !way.equals("https") && !way.equals("file")) return s;
        try {
            URL u = i < 0 ? new URL(new URL(from), s) : new URL(s);
            return u.getProtocol().equals("file") ? "file://" + u.getFile() + (u.getRef() == null ? "" : "#" + u.getRef()) : HttpHandler.address(u);
        } catch (IOException e) { return null; }
    }
    private static final List<String> OUTSIDE = Arrays.asList("http", "https", "ftp", "ftps", "about", "javascript", "data");
    /** Whether this is something in the app or in its files. */
    static boolean inside(String url) { int i = scheme(url); String s = i < 0 ? "" : url.substring(0, i).toLowerCase(Locale.ROOT); return s.equals("file") || s.equals("content"); }
    /** A page from elsewhere may not lead to those, nor show them. The kinds of addresses that count as elsewhere are those that Android names in loadDataWithBaseURL. */
    private static boolean allowed(String page, String to) { int i = scheme(page); return !inside(to) || i >= 0 && !OUTSIDE.contains(page.substring(0, i).toLowerCase(Locale.ROOT)); }
    private static boolean script(String url) { return url.regionMatches(true, 0, "javascript:", 0, 11); }
    private static String title(String url) { return URLUtil.isNetworkUrl(url) ? url.substring(url.indexOf("://") + 3) : url; }

    // What the app wants.

    public void loadUrl(String url) { open(url, Collections.emptyMap()); }
    public void loadUrl(String url, Map<String, String> headers) { open(url, headers); }
    private void open(String url, Map<String, String> headers) {
        if (url == null) return;
        url = url.trim();
        if (script(url)) { App.report("scripts in web pages"); return; }
        if (scheme(url) < 0) url = (url.startsWith("/") ? "file://" : "http://") + url;
        String to = absolute(url, url);
        Load l = to(to == null ? url : to);
        if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) if (h.getKey() != null && h.getValue() != null) l.more.put(h.getKey(), h.getValue());
        begin(l);
    }
    private Load to(String url) { return new Load(this, new WebHistoryItem(url), url); }
    public void postUrl(String url, byte[] data) {
        if (!URLUtil.isNetworkUrl(url)) { open(url, null); return; }
        String to = absolute(url, url);
        Load l = to(to == null ? url : to);
        l.post = data == null ? new byte[0] : data.clone();
        begin(l);
    }
    public void loadData(String data, String type, String encoding) {
        boolean base64 = "base64".equals(encoding);
        if (type == null || type.isEmpty()) type = "text/html";
        if (data == null) data = "";
        data("data:" + type + (base64 ? ";base64," : ",") + data, null, type, data, base64, true);
    }
    public void loadDataWithBaseURL(String base, String data, String type, String encoding, String history) {
        data(history == null ? "about:blank" : history, base == null || base.isEmpty() ? "about:blank" : base, type == null || type.isEmpty() ? "text/html" : type, data == null ? "" : data, "base64".equals(encoding), false);
    }
    private void data(String url, String base, String type, String data, boolean base64, boolean escaped) {
        WebHistoryItem i = new WebHistoryItem(url);
        i.base = base == null ? url : base;
        i.type = base64 || type.contains("charset=") ? type : type + "; charset=utf-8";
        try { i.data = base64 || escaped ? Load.bytes(data, base64) : data.getBytes(StandardCharsets.UTF_8); } catch (IOException e) { i.data = new byte[0]; }
        begin(new Load(this, i, i.base));
    }
    public void reload() { WebHistoryItem i = load != null ? load.item : current(); if (i != null) again(i, true); }
    private void again(WebHistoryItem i, boolean reload) {
        Load l = new Load(this, i, i.data == null ? i.url : i.base);
        l.again = reload;
        begin(l);
    }
    public void stopLoading() {
        Load l = load;
        if (l == null) return;
        end();
        progress(100);
        MAIN.post(() -> client().onPageFinished(this, l.url));
    }
    /** Nothing works any more, and nobody is told anything. */
    public void destroy() {
        end();
        if (pictures != null) pictures.over = true;
        dead = true;
        client = null;
        chrome = null;
        downloads = null;
        html = null;
        picture = null;
        past.clear();
        at = -1;
        body.removeAllViews();
    }

    // Where it has been.

    private WebHistoryItem current() { return at < 0 ? null : past.get(at); }
    /** The place that is shown, or will be. */
    private int place() { int i = load == null ? -1 : past.indexOf(load.item); return i < 0 ? at : i; }
    private boolean can(int steps) { int i = place() + steps; return i >= 0 && i < past.size(); }
    private void go(int steps) { if (steps != 0 && can(steps)) again(past.get(place() + steps), false); }
    public boolean canGoBack() { return can(-1); }
    public void goBack() { go(-1); }
    public boolean canGoForward() { return can(1); }
    public void goForward() { go(1); }
    public boolean canGoBackOrForward(int steps) { return can(steps); }
    public void goBackOrForward(int steps) { go(steps); }
    public void clearHistory() {
        WebHistoryItem i = current();
        past.clear();
        if (i != null) past.add(i);
        at = past.size() - 1;
    }
    public WebBackForwardList copyBackForwardList() { return new WebBackForwardList(past, at); }
    /** The address that is shown, or that the app has asked for. */
    public String getUrl() { return load != null && !load.gesture && !past.contains(load.item) ? load.item.url : at < 0 ? null : current().url; }
    public String getOriginalUrl() { return at < 0 ? null : current().original; }
    public String getTitle() { return at < 0 ? null : current().title; }
    public int getProgress() { return percent; }
    public WebBackForwardList saveState(Bundle b) {
        if (past.isEmpty()) return null;
        ArrayList<String> s = new ArrayList<>();
        for (WebHistoryItem i : past) { s.add(i.url); s.add(i.original); s.add(i.title); s.add(i.data == null ? null : new String(i.data, StandardCharsets.ISO_8859_1)); s.add(i.type); s.add(i.base); }
        b.putStringArrayList("azz.web.pages", s);
        b.putInt("azz.web.at", at);
        return copyBackForwardList();
    }
    public WebBackForwardList restoreState(Bundle b) {
        ArrayList<String> s = b == null ? null : b.getStringArrayList("azz.web.pages");
        if (s == null) return null;
        past.clear();
        for (int k = 0; k + 5 < s.size(); k += 6) {
            WebHistoryItem i = new WebHistoryItem(s.get(k));
            i.original = s.get(k + 1);
            i.title = s.get(k + 2);
            i.data = s.get(k + 3) == null ? null : s.get(k + 3).getBytes(StandardCharsets.ISO_8859_1);
            i.type = s.get(k + 4);
            i.base = s.get(k + 5);
            past.add(i);
        }
        at = Math.min(b.getInt("azz.web.at"), past.size() - 1);
        if (at >= 0) again(current(), false);
        return copyBackForwardList();
    }

    // How a page comes. All of this runs in the main thread; the app may do anything in its methods, also begin another page.

    private void begin(Load l) {
        if (dead) return;
        if (!l.redirect) refreshes = 0;
        end();
        load = l;
        percent = 0;
        progress(10);
        if (load == l) l.start();
    }
    private void end() { Load l = load; load = null; if (l != null) l.stop(); }
    void progress(int p) {
        if (p == percent) return;
        percent = p;
        if (chrome != null) chrome.onProgressChanged(this, p);
    }
    WebViewClient client() { WebViewClient c = client; return c == null ? NOBODY : c; }
    void redirected(Load l) {
        // The app may want it for itself: many log in on a page that leads back to them in the end.
        if (client != null && client.shouldOverrideUrlLoading(this, l)) { if (load == l) { end(); progress(100); } return; }
        if (load == l) l.start();
    }
    /** The answer is there. From now on this is the place where we are. */
    void started(Load l) {
        WebHistoryItem now = current(), i = l.item;
        if (now != null) now.scroll = getScrollY();
        if (i.data == null) i.url = l.url;
        int k = past.indexOf(i);
        if (k >= 0) at = k;
        else if (now != null && now.url.equals(i.url) && i.data == null) past.set(at, i);
        else {
            while (past.size() > at + 1) past.remove(past.size() - 1);
            past.add(i);
            if (past.size() > PLACES) past.remove(0);
            at = past.size() - 1;
        }
        client().onPageStarted(this, l.url, null);
        if (load == l) client().doUpdateVisitedHistory(this, l.url, l.again);
    }
    void arrived(Load l, String page, Bitmap p) {
        App.report("web pages are shown as text and pictures, without layout and scripts");
        html = page;
        picture = p;
        base = place = l.url;
        String[] head = render();
        int scroll = l.item.scroll;
        scrollTo(0, 0);
        if (scroll > 0) MAIN.postDelayed(() -> { if (current() == l.item) scrollTo(0, scroll); }, 50);
        l.item.title = TextUtils.isEmpty(head[0]) ? title(l.item.url) : head[0];
        if (chrome != null) chrome.onReceivedTitle(this, l.item.title);
        if (load == l) client().onPageCommitVisible(this, l.url);
        finished(l);
        if (head[1] != null && load == null && at >= 0 && current() == l.item) refresh(l.item, head[1]);
    }
    void finished(Load l) {
        if (load == l) progress(100);
        if (load != l) return;
        load = null;
        l.over = true;
        client().onPageFinished(this, l.url);
    }
    void failed(Load l, Load.Failure f) {
        started(l);
        if (load != l) return;
        String s = App.word("This web page cannot be opened.");
        html = "<h3>" + s + "</h3><p>" + TextUtils.htmlEncode(l.url.length() > 500 ? l.url.substring(0, 500) : l.url) + "</p><p><small>" + f.getMessage() + "</small></p>";
        picture = null;
        base = place = l.url;
        render();
        l.item.title = s;
        client().onReceivedError(this, l, new WebResourceError() {
            @Override public int getErrorCode() { return f.code; }
            @Override public CharSequence getDescription() { return f.getMessage(); }
        });
        if (load == l && chrome != null) chrome.onReceivedTitle(this, s);
        finished(l);
    }
    /** It is not a page but something to keep. */
    void saved(Load l, String disposition, String type, long length) {
        end();
        progress(100);
        if (downloads != null) downloads.onDownloadStart(l.url, settings.getUserAgentString(), disposition, type, length);
    }
    /** "5; url=next.html" in the head of a page. */
    private void refresh(WebHistoryItem i, String s) {
        int semi = s.indexOf(';'), eq = s.indexOf('=', semi);
        String to = semi < 0 || eq < 0 ? base : absolute(base, s.substring(eq + 1).trim().replaceAll("^['\"]|['\"]$", ""));
        float seconds;
        try { seconds = Float.parseFloat((semi < 0 ? s : s.substring(0, semi)).trim()); } catch (NumberFormatException e) { return; }
        if (to == null || script(to) || !allowed(place, to) || i.data != null && to.equals(base) || !(seconds >= 0 && seconds < 100_000)) return;
        MAIN.postDelayed(() -> {
            if (dead || load != null || at < 0 || current() != i || ++refreshes > 20) return;
            Load l = to(to);
            l.redirect = true;
            begin(l);
            if (load == l && client != null && client.shouldOverrideUrlLoading(this, l)) end();
        }, (long) (Math.max(to.equals(base) ? 1 : 0, seconds) * 1000));
    }
    private void tapped(String link) {
        String to = dead || link == null ? null : absolute(base, link);
        if (to == null) return;
        if (script(to)) { App.report("scripts in web pages"); return; }
        int hash = to.indexOf('#');
        // Within the page. Where the names in it are, nobody knows here.
        if (hash >= 0 && to.substring(0, hash).equals(URLUtil.stripAnchor(base))) { if (to.length() == hash + 1 || to.endsWith("#top")) scrollTo(0, 0); return; }
        Load l = to(to);
        l.gesture = true;
        if (URLUtil.isNetworkUrl(base) && (URLUtil.isHttpsUrl(to) || URLUtil.isHttpUrl(base))) l.referer = Load.same(base, to) ? URLUtil.stripAnchor(base) : base.substring(0, base.indexOf('/', 8) + 1);
        // Without a client links belong to the browser, as on Android.
        if (client == null) try { getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(to))); return; } catch (ActivityNotFoundException e) { return; }
        if (client.shouldOverrideUrlLoading(this, l)) return;
        if (allowed(place, to)) begin(l);
    }

    // How a page looks.

    private static boolean light(int c) { return Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c) > 1275; }
    /** Black on white, or what the app's own texts have if the page lets its background through. */
    private int ink() { return Color.alpha(paper) < 128 ? 0xff000000 | new TextView(getContext()).getCurrentTextColor() : light(paper) ? 0xff000000 : 0xffffffff; }
    /** Other sizes or colours. */
    void looks() { if (html != null) render(); }
    /** Returns the title and where the page leads by itself. */
    private String[] render() {
        if (pictures != null) pictures.over = true;
        pictures = null;
        body.removeAllViews();
        if (picture != null) { ImageView v = image(); show(v, picture, 0); return new String[2]; }
        int ink = ink();
        Object[] p = App.page(html == null ? "" : html, light(ink));
        if (p[1] != null) { String b = absolute(base, (String) p[1]); if (b != null) base = b; }
        Pictures wanted = new Pictures();
        boolean shown = settings.getLoadsImagesAutomatically() && !settings.getBlockNetworkImage();
        for (int i = 3; i < p.length; i++) {
            if (p[i] instanceof CharSequence) { write((CharSequence) p[i], ink); continue; }
            String[] s = (String[]) p[i];
            String src = shown ? absolute(base, s[0]) : null;
            if (src == null || !allowed(place, src)) { if (!s[2].isEmpty()) write(s[2], ink); continue; }
            ImageView v = image();
            if (!s[2].isEmpty()) v.setContentDescription(s[2]);
            if (s[3] != null) v.setOnClickListener(x -> tapped(s[3]));
            wanted.views.add(v);
            wanted.from.add(src);
            wanted.widths.add(Integer.parseInt(s[1]));
        }
        if (!wanted.views.isEmpty()) { pictures = wanted; new Thread(wanted, "WebView").start(); }
        return new String[] {(String) p[0], (String) p[2]};
    }
    private void write(CharSequence s, int ink) {
        TextView t = new TextView(links);
        t.setTextColor(ink);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, settings.size());
        t.setLineSpacing(0, 1.2f);
        t.setMovementMethod(LinkMovementMethod.getInstance());
        t.setText(s);
        body.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
    private ImageView image() {
        ImageView v = new ImageView(getContext());
        v.setAdjustViewBounds(true);
        body.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }
    /** As wide as the page wants it, or as it is, but not wider than the page. */
    private void show(ImageView v, Bitmap b, int width) {
        int w = px(width > 0 ? width : b.getWidth()), most = getWidth() - body.getPaddingLeft() - body.getPaddingRight();
        if (getWidth() == 0) most = getResources().getDisplayMetrics().widthPixels;
        ViewGroup.LayoutParams p = v.getLayoutParams();
        p.width = w >= most ? ViewGroup.LayoutParams.MATCH_PARENT : w;
        p.height = Math.max(1, (int) ((long) Math.min(w, most) * b.getHeight() / b.getWidth()));
        v.setLayoutParams(p);
        v.setImageBitmap(b);
    }
    /** The pictures of a page, fetched one after the other. */
    private final class Pictures implements Runnable {
        final ArrayList<ImageView> views = new ArrayList<>();
        final ArrayList<String> from = new ArrayList<>();
        final ArrayList<Integer> widths = new ArrayList<>();
        final String page = base;
        volatile boolean over;
        @Override public void run() {
            for (int i = 0; i < views.size() && !over; i++) {
                Load l = new Load(WebView.this, null, from.get(i));
                if (URLUtil.isNetworkUrl(page)) l.referer = Load.same(page, l.url) ? URLUtil.stripAnchor(page) : page.substring(0, page.indexOf('/', 8) + 1);
                Bitmap b = l.picture();
                int k = i;
                if (b != null) MAIN.post(() -> { if (!over) show(views.get(k), b, widths.get(k)); });
            }
        }
    }
    /** The colour behind the page. */
    @Override public void setBackgroundColor(int c) { if (all == null || c == paper) return; paper = c; all.setBackgroundColor(c); looks(); }

    // The rest of what apps ask for.

    public WebSettings getSettings() { return settings; }
    public void setWebViewClient(WebViewClient c) { client = c; }
    public WebViewClient getWebViewClient() { return client(); }
    public void setWebChromeClient(WebChromeClient c) { chrome = c; }
    public WebChromeClient getWebChromeClient() { return chrome; }
    public void setDownloadListener(DownloadListener l) { downloads = l; }
    public void setHttpAuthUsernamePassword(String host, String realm, String user, String password) { WebViewDatabase.getInstance(null).setHttpAuthUsernamePassword(host, realm, user, password); }
    public String[] getHttpAuthUsernamePassword(String host, String realm) { return WebViewDatabase.getInstance(null).getHttpAuthUsernamePassword(host, realm); }
    /** The answer is null, as from a script that does nothing. */
    public void evaluateJavascript(String script, ValueCallback<String> to) { App.report("scripts in web pages"); if (to != null) MAIN.post(() -> to.onReceiveValue("null")); }
    public void addJavascriptInterface(Object o, String name) { }
    public void removeJavascriptInterface(String name) { }
    public int getContentHeight() { return html == null && picture == null ? 0 : Math.round(all.getHeight() / getResources().getDisplayMetrics().density); }
    public float getScale() { return getResources().getDisplayMetrics().density; }
    public boolean pageUp(boolean top) { boolean can = canScrollVertically(-1); scrollTo(0, top ? 0 : Math.max(0, getScrollY() - getHeight() * 4 / 5)); return can; }
    public boolean pageDown(boolean bottom) { boolean can = canScrollVertically(1); scrollTo(0, bottom ? all.getHeight() : getScrollY() + getHeight() * 4 / 5); return can; }
    public void flingScroll(int x, int y) { fling(y); }
    public boolean canZoomIn() { return settings.getTextZoom() < 400; }
    public boolean canZoomOut() { return settings.getTextZoom() > 25; }
    public boolean zoomIn() { return zoom(1.25f); }
    public boolean zoomOut() { return zoom(0.8f); }
    public void zoomBy(float f) { if (f < 0.01f || f > 100) throw new IllegalArgumentException("zoomFactor must be between 0.01 and 100."); zoom(f); }
    private boolean zoom(float f) { int old = settings.getTextZoom(); settings.setTextZoom(Math.max(25, Math.min(400, Math.round(old * f)))); return settings.getTextZoom() != old; }
    public void postVisualStateCallback(long id, VisualStateCallback c) { MAIN.post(() -> c.onComplete(id)); }
    public void documentHasImages(Message m) { m.arg1 = picture != null || pictures != null ? 1 : 0; m.sendToTarget(); }
    public void clearView() { open("about:blank", null); }
    public HitTestResult getHitTestResult() { return new HitTestResult(); }
    public boolean isPrivateBrowsingEnabled() { return false; }
    public Looper getWebViewLooper() { return Looper.getMainLooper(); }
    /** There are no timers, caches, saved forms or places for a zoom to begin with. */
    public void onPause() { }
    public void onResume() { }
    public void pauseTimers() { }
    public void resumeTimers() { }
    public void freeMemory() { }
    public void clearCache(boolean files) { }
    public void clearFormData() { }
    public void clearSslPreferences() { }
    public void setInitialScale(int percent) { }
    public void setNetworkAvailable(boolean on) { }

    public static void setWebContentsDebuggingEnabled(boolean on) { }
    public static void setDataDirectorySuffix(String s) { }
    public static void enableSlowWholeDocumentDraw() { }
    public static ClassLoader getWebViewClassLoader() { return ((Context) App.context()).getClassLoader(); }
    public static PackageInfo getCurrentWebViewPackage() {
        PackageInfo p = new PackageInfo();
        p.packageName = "com.google.android.webview";
        p.versionName = "131.0.6778.135";
        p.versionCode = 677813533;
        return p;
    }

    /** What is under a finger. */
    public static class HitTestResult {
        public static final int UNKNOWN_TYPE = 0, PHONE_TYPE = 2, GEO_TYPE = 3, EMAIL_TYPE = 4, IMAGE_TYPE = 5, SRC_ANCHOR_TYPE = 7, SRC_IMAGE_ANCHOR_TYPE = 8, EDIT_TEXT_TYPE = 9;
        public int getType() { return UNKNOWN_TYPE; }
        public String getExtra() { return null; }
    }
    public abstract static class VisualStateCallback { public abstract void onComplete(long id); }
    public interface FindListener { void onFindResultReceived(int now, int all, boolean done); }
    public interface PictureListener { void onNewPicture(WebView v, android.graphics.Picture p); }
}
