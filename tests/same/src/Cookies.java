package same;

import java.net.*;
import java.util.*;

/** java.net.HttpCookie, CookieManager and its store. Left out, because Android differs: a cookie for "foo.com" that evilfoo.com would get from the JDK, one for "/a" that "/ab" would get, one for a path outside its own address, and dates in the form of C. */
class Cookies {
    static String show(HttpCookie c) { return c + " | " + c.getName() + " | " + c.getValue() + " | " + c.getVersion() + " | " + c.getDomain() + " | " + c.getPath() + " | " + (c.getMaxAge() > 100000 ? c.getMaxAge() / 100000 * 100000 : c.getMaxAge()) + " | " + c.getSecure() + c.isHttpOnly() + c.getDiscard() + c.hasExpired() + " | " + c.getPortlist() + " | " + c.getComment() + " | " + c.getCommentURL(); }
    static String all(List<HttpCookie> l) { StringBuilder b = new StringBuilder(); for (HttpCookie c : l) b.append(b.length() == 0 ? "" : " ## ").append(show(c)); return b.toString(); }
    static Map<String, List<String>> set(String... v) { Map<String, List<String>> m = new LinkedHashMap<>(); m.put(null, Arrays.asList("HTTP/1.1 200 OK")); m.put("Content-Type", Arrays.asList("x")); m.put("Set-Cookie", Arrays.asList(v)); return m; }
    static String get(CookieHandler m, String u) throws Exception { List<String> l = m.get(new URI(u), new HashMap<>()).get("Cookie"); return l == null ? "[]" : l.toString(); }

    static void run(Out o) throws Exception {
        String[] texts = {
            "a=b", "a=b; path=/x; domain=.example.com; secure; HttpOnly", "Set-Cookie: a=b;Path=/", "set-cookie:a=b", "Set-Cookie2: a=b;Version=1;Max-Age=5, c=\"d,e\";Version=1", "a=\"b c\"; Version=1; Path=\"/q\"; Port=\"80,81\"; Comment=\"hi\"; CommentURL=\"http://c\"; Discard; Domain=X.COM", "a='b'", "a=\"\"", "a=\"b", "a=", "a=b=c=d", " a = b ; path = /z ", "a=b;;;secure", "a=b; max-age=100", "a=b; max-age=0", "a=b; max-age=-1", "a=b; max-age=-5", "a=b; max-age=x", "a=b; max-age", "a=b; Max-Age=10; Max-Age=20",
            "a=b; expires=Sun, 06 Nov 1994 08:49:37 GMT", "a=b; expires=Wed, 01-Jan-2098 00:00:00 GMT", "a=b; expires=Wed, 01 Jan 2098 00:00:00 GMT", "a=b; expires=Tue, 01-Jan-69 00:00:00 GMT", "a=b; expires=Thu, 01-Jan-70 00:00:00 GMT", "a=b; expires=nonsense", "a=b; expires=Sun, 06 Nov 1994 08:49:37 GMT; max-age=50", "a=b; max-age=50; expires=Sun, 06 Nov 1994 08:49:37 GMT", "a=b,c=d", "a=b; version=1, c=d; version=1", "a=b; SameSite=Lax; Partitioned; Priority=High", "a=b; domain=.A.b.C; domain=x.y", "a=b; path=/1; path=/2", "a=b; port", "a=b; Version=0; path=/", "a=b; secure=no; httponly=0",
            "", "=b", "a", ";", "a b=c", "a,b=c", "$a=b", "a\u00fc=b", "a\t=b", "Set-Cookie:", "=", "a=b\u0001",
        };
        for (String s : texts) o.t("parse " + Out.text(s), () -> { try { return all(HttpCookie.parse(s)); } catch (IllegalArgumentException e) { return "refused: " + e.getMessage(); } });
        o.t("parse null", () -> { try { return HttpCookie.parse(null); } catch (NullPointerException e) { return "refused"; } });
        for (String s : new String[] {"a", "$a", "", " ", "a b", "a;", "a,", "a=", "version", "Path", "a\n"}) o.t("name " + Out.text(s), () -> { try { return show(new HttpCookie(s, "v")); } catch (IllegalArgumentException e) { return e.getMessage(); } });
        o.t("version", () -> { new HttpCookie("a", "b").setVersion(2); return 1; }); o.p("null value", new HttpCookie("a", null));

        String[] domains = {".foo.com", "foo.com", ".local", "local", "x.local", ".foo.com.", "foo", ".foo", "", ".", ".a.foo.com", "1.2.3.4"}, hosts = {"foo.com", "a.foo.com", "a.b.foo.com", "FOO.com", "foo", "x", "x.local", "", "1.2.3.4", "o.com"};
        for (String d : domains) { StringBuilder b = new StringBuilder(); for (String h : hosts) b.append(HttpCookie.domainMatches(d, h) ? '1' : '0'); o.p("matches " + d, b); } o.p("matches null", HttpCookie.domainMatches(null, "a") + " " + HttpCookie.domainMatches("a.b", null));

        HttpCookie a = new HttpCookie("n", "1"), b = new HttpCookie("N", "2"); o.p("equal", a.equals(b) + " " + (a.hashCode() == b.hashCode())); b.setPath("/"); o.p("equal path", a.equals(b)); a.setPath("/"); a.setDomain("X.y"); b.setDomain("x.Y"); o.p("equal domain", a.equals(b) + " " + (a.hashCode() == b.hashCode())); a.setPath("/A"); b.setPath("/a"); o.p("equal path case", a.equals(b)); o.p("equal other", a.equals("x"));
        HttpCookie k = (HttpCookie) a.clone(); k.setValue("9"); o.p("clone", a.getValue() + k.getValue()); a.setMaxAge(-7); o.p("age", a.getMaxAge() + " " + a.hasExpired());

        CookieManager m = new CookieManager();
        URI u = new URI("http://www.example.com/a/b/c?q");
        o.p("empty", get(m, u.toString()));
        m.put(u, set("s=1; path=/", "d=2; domain=.example.com; path=/a", "w=3; domain=other.com", "sec=4; secure; path=/", "long=5", "gone=6; max-age=0", "bad;", "deep=7; domain=.com", "$x=8"));
        o.p("kept", all(sorted(m.getCookieStore().getCookies()))); o.p("uris", m.getCookieStore().getURIs());
        for (String s : new String[] {"http://www.example.com/", "http://www.example.com/a", "http://www.example.com/a/", "http://www.example.com/a/b/", "http://www.example.com/a/b/c/d", "https://www.example.com/a/b/", "http://example.com/a", "http://x.example.com/a", "http://a.x.example.com/a", "http://other.com/", "http://WWW.example.com/", "http://www.example.com:81/", "ftp://www.example.com/"}) o.p("get " + s, get(m, s));
        m.put(u, set("s=changed; path=/")); o.p("changed", get(m, "http://www.example.com/")); m.put(u, set("s=; path=/; max-age=0")); o.p("deleted", get(m, "http://www.example.com/"));

        CookieManager v = new CookieManager(); Map<String, List<String>> two = new HashMap<>(); two.put("Set-Cookie2", Arrays.asList("p=1; Version=1; Path=/; Port=\"80,8080\"; Domain=.local", "q=2; Version=1; Port; Path=/", "r=3;Version=1;Port=\"9\";Path=/")); v.put(new URI("http://box/x"), two);
        for (String s : new String[] {"http://box/", "http://box:8080/", "http://box:81/", "http://other/", "http://a.b/", "https://box/"}) o.p("version 1 " + s, get(v, s));

        for (CookiePolicy p : new CookiePolicy[] {CookiePolicy.ACCEPT_ALL, CookiePolicy.ACCEPT_NONE, CookiePolicy.ACCEPT_ORIGINAL_SERVER, null, (x, c) -> c.getName().equals("w")}) { CookieManager n = new CookieManager(null, p); n.put(u, set("s=1; path=/", "w=3; domain=other.com; path=/")); o.p("policy", sorted(n.getCookieStore().getCookies())); }
        CookieManager late = new CookieManager(); late.setCookiePolicy(CookiePolicy.ACCEPT_NONE); late.setCookiePolicy(null); late.put(u, set("a=1; path=/")); o.p("policy none", late.getCookieStore().getCookies());
        for (String h : new String[] {"http://localhost:8080/x/y", "http://127.0.0.1:99/", "http://[::1]/", "http://h/"}) { CookieManager n = new CookieManager(); n.put(new URI(h), set("a=1", "b=2; path=/")); o.p("host " + h, get(n, h) + all(sorted(n.getCookieStore().getCookies()))); }
        CookieManager sort = new CookieManager(); sort.put(u, set("one=1; path=/", "two=2; path=/a/b", "three=3; path=/a", "four=4; path=/a/b/")); o.p("order", get(sort, "http://www.example.com/a/b/c"));

        for (Out.Part p : new Out.Part[] {() -> m.get(null, new HashMap<>()), () -> m.get(u, null), () -> { m.put(null, set("a=b")); return 1; }, () -> { m.put(u, null); return 1; }}) o.t("null", p);
        CookieStore st = new CookieManager().getCookieStore(); HttpCookie c = new HttpCookie("a", "b"); c.setDomain("www.example.com"); c.setPath("/");
        st.add(u, c); st.add(null, new HttpCookie("free", "1")); o.p("store", st.get(u) + " " + st.getCookies().size() + " " + st.getURIs()); o.p("remove other", st.remove(u, new HttpCookie("zz", "b"))); o.p("remove", st.remove(u, c) + " " + st.remove(u, c)); o.p("removeAll", st.removeAll() + " " + st.removeAll() + " " + st.getCookies());
        o.t("store null", () -> { try { return st.get(null); } catch (NullPointerException e) { return "refused"; } }); o.t("store null 2", () -> { try { st.add(u, null); return 1; } catch (NullPointerException e) { return "refused"; } }); o.t("read only", () -> { st.add(u, c); return st.getCookies().remove(0); });

        CookieHandler old = CookieHandler.getDefault(); CookieHandler.setDefault(m); o.p("default", CookieHandler.getDefault() == m); CookieHandler.setDefault(old);
        HttpCookie soon = new HttpCookie("a", "b"); soon.setMaxAge(1); o.p("soon", soon.hasExpired()); Thread.sleep(2100); o.p("later", soon.hasExpired());
    }
    static List<HttpCookie> sorted(List<HttpCookie> l) { List<HttpCookie> s = new ArrayList<>(l); s.sort(Comparator.comparing(HttpCookie::getName)); return s; }
}
