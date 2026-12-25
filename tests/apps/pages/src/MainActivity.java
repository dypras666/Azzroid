package id.azzura.test.pages;

import android.app.Activity;
import android.net.http.SslError;
import android.os.Bundle;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.*;
import java.net.URLEncoder;
import java.util.*;
import javax.net.ssl.SSLContext;

/** Checks that a page in a WebView gets no further than it may: not to the app's own files, and not past the certificate that the app has accepted. */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;
    private WebView web;
    /** What has happened since the last visit, how many pages have come to their end, and what was to be loaded. */
    private final List<String> events = Collections.synchronizedList(new ArrayList<>()), loads = Collections.synchronizedList(new ArrayList<>());
    private volatile int finished;
    private boolean accept = true;

    private synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    private void nap(int ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new RuntimeException(e); } }
    /** In the main thread, and wait until it is done. */
    private void ui(Runnable r) throws InterruptedException { Object o = new Object(); synchronized (o) { runOnUiThread(() -> { r.run(); synchronized (o) { o.notify(); } }); o.wait(5000); } }
    private String title() throws InterruptedException { String[] s = new String[1]; ui(() -> s[0] = web.getTitle()); return s[0]; }
    /** Do something that leads to a page, and wait for the end of it. */
    private String after(Runnable r) throws InterruptedException {
        events.clear(); loads.clear();
        int n = finished;
        ui(r);
        for (int i = 0; i < 400 && finished == n; i++) nap(10);
        return title();
    }
    private String visit(String url) throws InterruptedException { return after(() -> web.loadUrl(url)); }
    private static String html(String s) { try { return "/html?" + URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { throw new RuntimeException(e); } }
    /** Tap on the first link. */
    private boolean tap(View v) {
        if (v instanceof TextView && ((TextView) v).getText() instanceof Spanned) {
            Spanned s = (Spanned) ((TextView) v).getText();
            for (ClickableSpan c : s.getSpans(0, s.length(), ClickableSpan.class)) { c.onClick(v); return true; }
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (tap(((ViewGroup) v).getChildAt(i))) return true;
        return false;
    }

    private void files(Server a) throws Exception {
        String file = new File(getFilesDir(), "secret.html").getPath(), secret = "file://" + file;
        try (Writer w = new FileWriter(file)) { w.write("<title>secret</title><p>text"); }
        boolean[] may = new boolean[1];
        ui(() -> may[0] = web.getSettings().getAllowFileAccess());
        eq("files are closed at first", false, may[0]);
        visit(secret); eq("closed", "[net::ERR_FILE_NOT_FOUND]", events.toString());
        ui(() -> web.getSettings().setAllowFileAccess(true));
        eq("the app itself may open one", "secret", visit(secret));

        String base = "<base href='file://" + getFilesDir() + "/'>";
        for (String to : new String[] {secret, "FILE://" + file, "content://id.azzura.test.pages/x", "data:text/html,<title>data</title>"}) {
            String t = visit(a.at("127.0.0.1", "/to?" + URLEncoder.encode(to, "UTF-8"))); eq("sent to " + to, "[net::ERR_UNSAFE_REDIRECT]", events.toString()); eq("title after " + to, false, t.equals("secret") || t.equals("data"));
        }
        for (String how : new String[] {"<meta http-equiv=refresh content='0;url=" + secret + "'>", base + "<meta http-equiv=refresh content='0;url=secret.html'>"}) {
            eq("before " + how, "page", visit(a.at("127.0.0.1", html("<title>page</title>" + how + "<p>text")))); nap(150); eq("after " + how, "page", title());
        }
        for (String how : new String[] {"<a href='" + secret + "'>link</a>", base + "<a href='secret.html'>link</a>"}) {
            eq("before a tap", "page", visit(a.at("127.0.0.1", html("<title>page</title>" + how))));
            boolean[] was = new boolean[1]; ui(() -> was[0] = tap(web)); eq("there is a link", true, was[0]); nap(100); eq("after a tap on " + how, "page", title());
        }
        visit(a.at("127.0.0.1", html("<title>page</title>" + base + "<img src='secret.png'><img src='" + secret + "'><img src='" + a.at("127.0.0.1", "/picture") + "'>"))); for (int i = 0; i < 200 && loads.size() < 2; i++) nap(10);
        eq("pictures", "[/html, /picture]", loads.toString());
        // Pages of the app may.
        try (Writer w = new FileWriter(new File(getFilesDir(), "index.html"))) { w.write("<title>index</title><a href='secret.html'>link</a>"); }
        eq("index", "index", visit("file://" + getFilesDir() + "/index.html")); eq("from file to file", "secret", after(() -> tap(web)));
        eq("own text", "own", after(() -> web.loadDataWithBaseURL("file://" + getFilesDir() + "/", "<title>own</title><a href='secret.html'>link</a>", "text/html", "utf-8", null))); eq("from it", "secret", after(() -> tap(web)));
    }

    private void headers(Server a, Server b) throws Exception {
        Map<String, String> h = new HashMap<>(); h.put("Authorization", "Bearer x"); h.put("X-Token", "y");
        after(() -> web.loadUrl(a.at("127.0.0.1", "/to?" + a.at("127.0.0.1", "/same")), h)); String s = a.asked.get(a.asked.size() - 1);
        eq("the same server", true, s.startsWith("GET /same ") && s.contains("Bearer x") && s.contains("X-Token: y"));
        for (String to : new String[] {b.at("127.0.0.1", "/other"), b.at("localhost", "/other")}) {
            after(() -> web.loadUrl(a.at("127.0.0.1", "/to?" + to), h)); s = b.asked.get(b.asked.size() - 1);
            eq("another server", true, s.startsWith("GET /other ")); eq("gets nothing", false, s.contains("Bearer") || s.contains("X-Token"));
        }
    }

    private void certificates(SSLContext one, SSLContext two) throws Exception {
        Server a = new Server(one), b = new Server(one);
        String start = a.at("127.0.0.1", "/a"), other = b.at("127.0.0.1", "/b");
        eq("accepted", "/a", visit(start)); eq("asked once", "[ssl " + start + " localhost]", events.toString());
        String via = a.at("127.0.0.1", "/to?" + other);
        eq("the other", "/b", visit(via)); eq("asked for each", "[ssl " + via + " localhost, ssl " + other + " localhost]", events.toString());
        accept = false; visit(start); eq("refused", "[ssl " + start + " localhost, net::ERR_SSL_PROTOCOL_ERROR]", events.toString()); accept = true;
        // The server shows another certificate than the one that the app was asked about.
        Server c = new Server(one); String odd = c.at("127.0.0.1", "/c"); change = () -> c.tls = two;
        visit(odd); eq("asked again", "[ssl " + odd + " localhost, ssl " + odd + " localhost]", events.toString()); eq("one request", 1, c.asked.size());
    }
    private volatile Runnable change;

    private void cookies() {
        CookieManager m = CookieManager.getInstance();
        String[][] all = {{"http://a.co.id/", "co.id", "http://b.co.id/", null}, {"http://a.github.io/", "github.io", "http://b.github.io/", null}, {"http://a.com/", "com", "http://b.com/", null}, {"http://a.com/", "com.", "http://b.com/", null}, {"http://a.shop.co.id/", "shop.co.id", "http://b.shop.co.id/", "k=v"}, {"http://github.io/", "github.io", "http://github.io/", "k=v"}, {"http://github.io/", "github.io", "http://x.github.io/", null}};
        for (String[] s : all) { m.setCookie(s[0], "k=v; Domain=" + s[1]); eq("a cookie for " + s[1] + " from " + s[0] + " at " + s[2], s[3], m.getCookie(s[2])); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        TextView text = new TextView(this);
        text.setText("Working");
        all.addView(text);
        web = new WebView(this);
        all.addView(web, new LinearLayout.LayoutParams(-1, -1));
        setContentView(all);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { finished++; }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { events.add(e.getDescription().toString()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { loads.add(r.getUrl().getScheme().equals("http") ? r.getUrl().getPath() : r.getUrl().toString()); return null; }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                events.add("ssl " + e.getUrl() + " " + e.getCertificate().getIssuedTo().getCName());
                Runnable r = change; change = null; if (r != null) r.run();
                if (accept) h.proceed(); else h.cancel();
            }
        });
        new Thread(() -> {
            try {
                Server a = new Server(null), b = new Server(null);
                SSLContext one = Server.with(getAssets().open("own.pem"), getAssets().open("own.key.der")), two = Server.with(getAssets().open("server.pem"), getAssets().open("server.key.der"));
                files(a); headers(a, b); certificates(one, two); cookies();
            } catch (Throwable e) { e.printStackTrace(); eq("stopped", null, e); }
            String s = wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : "NOT ALL CHECKS\n" + wrong;
            System.out.println(s);
            runOnUiThread(() -> text.setText(s));
        }).start();
    }
}
