package same;

import java.io.*;
import java.net.*;
import java.util.*;

/** java.net.URL and the connections that apps write themselves. Left out: what Android does differently on purpose (backslashes, "?query" next to an address, "." and ".." in whole addresses, addresses with an empty host, a file without /). */
class Urls {
    static String parts(URL u) { return u + " | " + u.getProtocol() + " | " + u.getAuthority() + " | " + u.getUserInfo() + " | " + u.getHost() + " | " + u.getPort() + " | " + u.getDefaultPort() + " | " + u.getPath() + " | " + u.getQuery() + " | " + u.getFile() + " | " + u.getRef(); }
    static String parse(URL context, String s) { try { return parts(new URL(context, s)); } catch (MalformedURLException e) { return e.toString(); } }

    /** A protocol of the app: it answers with what it was asked for. */
    static class Echo extends URLStreamHandler {
        @Override protected int getDefaultPort() { return 7; }
        @Override protected URLConnection openConnection(URL u) { return new EchoConnection(u); }
    }
    static class EchoConnection extends HttpURLConnection {
        final Map<String, String> h = new LinkedHashMap<>();
        EchoConnection(URL u) { super(u); h.put("Content-Type", "text/plain; charset=x"); h.put("Content-Length", "12"); h.put("Date", "Sun, 06 Nov 1994 08:49:37 GMT"); h.put("Big", "123456789012"); h.put("Bad", "x"); }
        @Override public void connect() { connected = true; }
        @Override public void disconnect() { }
        @Override public boolean usingProxy() { return false; }
        @Override public InputStream getInputStream() throws IOException { connect(); return new ByteArrayInputStream(("echo " + url.getFile()).getBytes("UTF-8")); }
        @Override public String getHeaderField(int n) { if (n == 0) return url.getHost().equals("none") ? null : "HTTP/1.1 " + url.getHost(); return n <= h.size() ? new ArrayList<>(h.values()).get(n - 1) : null; }
        @Override public String getHeaderFieldKey(int n) { return n > 0 && n <= h.size() ? new ArrayList<>(h.keySet()).get(n - 1) : null; }
        @Override public String getHeaderField(String s) { for (String k : h.keySet()) if (k.equalsIgnoreCase(s)) return h.get(k); return null; }
    }
    static String all(InputStream s) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[100]; int n; while ((n = s.read(x)) >= 0) b.write(x, 0, n); s.close(); return b.toString("UTF-8"); }

    static void run(Out o) throws Exception {
        String[] all = {
            "http://example.com", "http://example.com/", "http://user:pw@example.com:8080/a/b;p?x=1&y=/z?#frag#x", "HTTP://Example.COM/A", "https://a/b", "http://a?q", "http://a?", "http://a#f", "http://a/#", "http://a/?#", "http://a:80", "http://a:80?x", "http://a:/x", "http://u@a/", "http://:p@a/", "http://u:@a:1/", "http://@a/",
            "http://[::1]/", "http://[::1]:8080/x", "http://u@[2001:db8::1]:1/", "http://a/b c", "http://a/%20%", "http://a/\u00fc?\u00fc", "  http://a/ x  ", "url:http://a/b", "URL:https://a", "http:a", "http:/a", "http:a/b", "http:", "http://a//b//c", "file:/a/b", "file:a", "http://a/;x?y/../z", "http://a/b?c?d", "http://a.b.c.d.e/f",
            "x", "", " ", "/a", "//a/b", "a/b:c", "nosuch:x", "nosuch://a", "1http://a", "ht tp://a", ":x", "#x", "?x", "http//a", "http\u00fc://a", "http+x://a", "://a", "javascript:void(0)", "about:blank", "content://a/b", "data:text/plain,x", null,
        };
        for (String s : all) if (s != null) o.p("parse " + Out.text(s), parse(null, s));
        o.t("null", () -> { try { return new URL(null); } catch (MalformedURLException e) { return "refused"; } });
        o.t("bad port", () -> { try { return new URL("http://a:-5/"); } catch (MalformedURLException e) { return "refused"; } }); o.t("bad port 2", () -> { try { return new URL("http://a:x/"); } catch (MalformedURLException e) { return "refused"; } }); o.t("bad ipv6", () -> { try { return new URL("http://[::1/"); } catch (MalformedURLException e) { return "refused"; } }); o.t("bad ipv6 2", () -> { try { return new URL("http://[x]/"); } catch (MalformedURLException e) { return "refused"; } });

        URL base = new URL("http://u:p@a:81/b/c/d;p?q#f");
        for (String s : new String[] {"g", "./g", "g/", "/g", "//g", "//g/h", "//g:9?x", "g?y", "#s", "g#s", "g?y#s", ";x", "g;x", ".", "./", "..", "../", "../g", "../..", "../../", "../../g", "g.", ".g", "..g", "./../g", "./g/.", "g/./h", "g/../h", "g;x=1/../y", "", "http:g", "HTTP:g", "http:/g", "http://h", "http:", "https://h/x", "nosuch:x", "a:b", "g:", "x/y/../../z"}) o.p("next to base " + s, parse(base, s));
        for (String b : new String[] {"http://a", "http://a/", "http://a/b", "http://a/b/", "file:/x/y", "http://a?q"}) for (String s : new String[] {"c", "/c", "c/d?e#f", "//h/i", "", "#r", "../c"}) if (!(s.equals("../c") && !b.endsWith("b/"))) o.p("next to " + b + " " + s, parse(new URL(b), s));

        o.t("3", () -> parts(new URL("http", "h", "/x?y#z"))); o.t("4", () -> parts(new URL("http", "h", 8, "/x"))); o.t("4 -1", () -> parts(new URL("http", "h", -1, ""))); o.t("4 ipv6", () -> parts(new URL("http", "::1", 8, "/"))); o.t("4 ipv6 []", () -> parts(new URL("http", "[::1]", -1, "/"))); o.t("4 port", () -> new URL("http", "h", -2, "/")); o.t("4 protocol", () -> new URL("nosuch", "h", 1, "/")); o.t("3 upper", () -> parts(new URL("HTTP", "H", "/")));
        o.t("3 ?", () -> parts(new URL("http", "h", "/a?b?c"))); o.t("3 #", () -> parts(new URL("http", "h", "/a#b?c")));

        String[] same = {"http://a/b", "http://A/b", "http://a:80/b", "http://a/b#x", "http://a/B", "https://a/b", "https://a:443/b", "http://a/b?q", "http://a", "http://a/", "HTTP://a/b", "http://a:81/b", "file:/a", "file:/b"};
        for (String a : same) { StringBuilder b = new StringBuilder(); for (String c : same) { URL x = new URL(a), y = new URL(c); if (x.equals(y) && x.hashCode() != y.hashCode()) b.append('H'); b.append(x.equals(y) ? '=' : x.sameFile(y) ? '~' : '.'); } o.p("same " + a, b); }
        o.p("equals", base.equals(null) + " " + base.equals("x") + " " + new HashSet<>(Arrays.asList(new URL("http://a/b"), new URL("http://A:80/b"))).size());
        o.t("toURI", () -> base.toURI()); o.t("toURI bad", () -> new URL("http://a/b c").toURI()); o.p("external", base.toExternalForm());

        // Protocols of the app.
        Echo echo = new Echo();
        URL e = new URL(null, "echo://200/w/x y?z#r", echo);
        o.p("echo", parts(e)); o.p("echo stream", all(e.openStream())); o.p("echo next", parts(new URL(e, "./z"))); o.p("echo next stream", all(new URL(e, "z").openStream()));
        o.p("echo 5", parts(new URL("echo", "h", 5, "/f", echo))); o.t("proxy", () -> e.openConnection(Proxy.NO_PROXY)); o.t("proxy null", () -> e.openConnection(null));
        EchoConnection c = (EchoConnection) e.openConnection();
        o.p("type", c.getContentType()); o.p("length", c.getContentLength() + " " + c.getContentLengthLong()); o.p("date", c.getDate() + " " + c.getExpiration() + " " + c.getLastModified() + " " + c.getHeaderFieldDate("bad", 5) + " " + c.getHeaderFieldDate("none", 6)); o.p("int", c.getHeaderFieldInt("big", 1) + " " + c.getHeaderFieldLong("big", 1) + " " + c.getHeaderFieldInt("bad", 2) + " " + c.getHeaderFieldInt("none", 3) + " " + c.getHeaderFieldInt("content-length", 3)); o.p("encoding", c.getContentEncoding()); o.p("fields", c.getHeaderFields());
        o.p("state", c.getDoInput() + " " + c.getDoOutput() + " " + c.getUseCaches() + " " + c.getAllowUserInteraction() + " " + c.getIfModifiedSince() + " " + c.getConnectTimeout() + " " + c.getReadTimeout() + " " + c.getRequestMethod() + " " + c.getInstanceFollowRedirects() + " " + c.getURL() + " " + c.getErrorStream());
        c.setRequestProperty("A", "1"); c.addRequestProperty("a", "2"); c.setRequestProperty("B", null); o.p("asked", c.getRequestProperty("A") + " " + c.getRequestProperty("a") + " " + c.getRequestProperty("b") + " " + c.getRequestProperty("c")); o.t("asked null", () -> { c.setRequestProperty(null, "x"); return 1; });
        o.t("method", () -> { c.setRequestMethod("nosuch"); return 1; }); o.t("method small", () -> { c.setRequestMethod("get"); return 1; }); c.setRequestMethod("PUT"); o.p("method", c.getRequestMethod()); o.t("timeout", () -> { c.setReadTimeout(-1); return 1; }); o.t("timeout 2", () -> { c.setConnectTimeout(-1); return 1; });
        o.t("fixed", () -> { c.setFixedLengthStreamingMode(-1); return 1; }); c.setFixedLengthStreamingMode(5); o.t("chunked", () -> { c.setChunkedStreamingMode(1); return 1; });
        o.p("code", c.getResponseCode() + " " + c.getResponseMessage());
        for (Out.Part p : new Out.Part[] {() -> { c.setDoInput(true); return 1; }, () -> { c.setDoOutput(true); return 1; }, () -> { c.setUseCaches(true); return 1; }, () -> { c.setIfModifiedSince(1); return 1; }, () -> { c.setRequestProperty("a", "b"); return 1; }, () -> { c.addRequestProperty("a", "b"); return 1; }, () -> c.getRequestProperties(), () -> { c.setRequestMethod("GET"); return 1; }, () -> { c.setFixedLengthStreamingMode(1L); return 1; }, () -> { c.setChunkedStreamingMode(1); return 1; }, () -> { c.setAllowUserInteraction(true); return 1; }}) o.t("too late", () -> { try { return p.get(); } catch (IllegalStateException x) { return "late"; } });
        for (String s : new String[] {"echo://404 Not Found/", "echo://301/", "echo://none/", "echo://abc/"}) o.t("code " + s, () -> { HttpURLConnection h = (HttpURLConnection) new URL(null, s, echo).openConnection(); return h.getResponseCode() + " " + h.getResponseMessage(); });
        o.p("content", c.getContent() instanceof InputStream); o.p("content types", c.getContent(new Class<?>[] {String.class, InputStream.class}) instanceof InputStream); o.p("content none", c.getContent(new Class<?>[] {String.class}));
        o.t("no input", () -> new URLConnection(e) { @Override public void connect() { } }.getInputStream()); o.t("no output", () -> new URLConnection(e) { @Override public void connect() { } }.getOutputStream());

        o.p("guess name", URLConnection.guessContentTypeFromName("a/b.HTML") + " " + URLConnection.guessContentTypeFromName("x.png#y") + " " + URLConnection.guessContentTypeFromName("x.txt") + " " + URLConnection.guessContentTypeFromName("x.nosuch") + " " + URLConnection.guessContentTypeFromName("x"));
        byte[][] magic = {{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, {'G', 'I', 'F', '8', '9', 'a'}, "<html>".getBytes(), "<!DOCTYPE html>".getBytes(), {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 16, 'J', 'F', 'I', 'F', 0}, "<?xml version".getBytes(), "hello".getBytes(), {}};
        for (byte[] m : magic) { ByteArrayInputStream s = new ByteArrayInputStream(m); o.p("guess " + m.length, URLConnection.guessContentTypeFromStream(s) + " " + s.available()); }
        o.p("guess unmarked", URLConnection.guessContentTypeFromStream(new InputStream() { @Override public int read() { return '<'; } }));

        // Files.
        File dir = File.createTempFile("urls", ""); dir.delete(); dir.mkdir(); File f = new File(dir, "a b%.txt"); try (FileOutputStream w = new FileOutputStream(f)) { w.write("one two".getBytes()); }
        URLConnection fc = new URI("file", null, f.getPath(), null).toURL().openConnection();
        o.p("file", all(fc.getInputStream()) + " " + fc.getContentLength() + " " + fc.getContentType() + " " + (fc.getLastModified() / 1000 == f.lastModified() / 1000)); o.p("directory", all(new URL("file:" + dir).openStream()));
        o.t("no file", () -> { try { return new URL("file:" + dir + "/none").openStream(); } catch (FileNotFoundException x) { return "not found"; } });
        f.delete(); dir.delete();

        URLStreamHandlerFactory none = p -> p.equals("mine") ? new Echo() : null;
        URL.setURLStreamHandlerFactory(none); o.p("factory", parts(new URL("mine://200/x")) + all(new URL("mine://200/x").openStream())); o.p("factory http", parts(new URL("http://a/b"))); o.t("factory unknown", () -> new URL("other:x")); o.t("factory twice", () -> { URL.setURLStreamHandlerFactory(none); return 1; });
    }
}
