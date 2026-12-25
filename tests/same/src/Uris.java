package same;

import java.net.*;
import java.util.*;

/** java.net.URI. Left out: what Android does differently on purpose (_ in host names, resolving "?query", "" and ".." above the root). */
class Uris {
    static String parts(URI u) {
        return u + " | " + u.getScheme() + " | " + u.getRawSchemeSpecificPart() + " | " + u.getSchemeSpecificPart() + " | " + u.getRawAuthority() + " | " + u.getAuthority() + " | " + u.getRawUserInfo() + " | " + u.getUserInfo() + " | " + u.getHost() + " | " + u.getPort() + " | " + u.getRawPath() + " | " + u.getPath() + " | " + u.getRawQuery() + " | " + u.getQuery() + " | " + u.getRawFragment() + " | " + u.getFragment() + " | " + u.isAbsolute() + u.isOpaque();
    }
    static String parse(String s) { try { return parts(new URI(s)); } catch (URISyntaxException e) { return e.getMessage() + " [" + e.getReason() + "," + e.getIndex() + "," + e.getInput() + "]"; } }
    static String show(String s) { StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) { if (c < 32 || c > 126) b.append(String.format("\\u%04x", (int) c)); else b.append(c); } return b.toString(); }

    static void run(Out o) throws Exception {
        String[] all = {
            "http://user:pa%20ss@www.example.com:8080/a/b;p=1/c%2Fd?q=a%26b&c=d#frag%20ment", "http://example.com", "http://example.com/", "http://example.com?x", "http://example.com#x", "HTTP://Example.COM/A", "mailto:a@b.com", "news:comp.lang.java", "urn:isbn:096139210x", "tel:+62-812", "a:b#c",
            "file:///etc/hosts", "file:/etc/hosts", "file:etc", "//host/path", "/path", "path", "path/x:y", "./x:y", "", "#", "#f", "?", "?q", "?#", ".", "..", "a?b?c#d", "http:///x", "http://?q", "http://#f", "http://", "http:", ":", ":a", "1a:b", "a b", " a", "a+b.c-d:x", "a_b:x", "ht%41p:x", "http://a b/", "http://a/ b", "http://a/?a b", "http://a/#a b", "a:b c",
            "http://1.2.3.4/", "http://1.2.3.4:80/", "http://1.2.3/", "http://1.2.3.256/", "http://01.002.003.4/", "http://1.2.3.4x/", "http://1.2.3.4.5/", "http://1.2.3.4./", "http://a.1/", "http://a.b1/", "http://1a/", "http://1.a/", "http://a./", "http://a../", "http://.a/", "http://-a/", "http://a-/", "http://a-.b/", "http://a-b.c-d/", "http://a--b/", "http://1/", "http://0001/",
            "http://[::1]/", "http://[::1]:80/", "http://[::1", "http://[]/", "http://[1:2:3:4:5:6:7:8]/x", "http://[1::8]:9", "http://[::ffff:1.2.3.4]/", "http://[::1]x/", "http://[fe80::1%eth0]/", "http://[g::1]/", "http://u@[::1]/", "http://[1.2.3.4]/", "http://a[b]/",
            "http://a:/", "http://a:b/", "http://a:-1/", "http://a:99999999999/", "http://a:80:81/", "http://a:080/", "http://:80/", "http://@a/", "http://u@/", "http://u:p@a@b/", "http://u%20v@a/", "http://a,b/", "http://a$b/x", "http://a%20b/", "http://%zz/", "http://a/%", "http://a/%4", "http://a/%4g", "http://a/%41%C3%BC%ff", "http://a/?%zz", "http://a/#%", "a:%", "http://a/[x]", "http://a/?[x]", "http://a/#[x]", "http://a/\\", "http://a/|", "http://a/^`{}<>\"", "http://a#b#c", "http://a/;:@&=+$,-_.!~*'()",
            "http://h\u00e4user.de/", "http://a/\u00fc?\u00fc#\u00fc", "a:\u00fc", "http://a/\u00a0", "http://a/\u0085", "http://a/\ud83d\ude00", "\u00fc:x", "http://a/\u007f", "http://a/\n", "http://\u00fc:80/", "http://\u00fc@a/",
            "x://a/b/../c", "x:/..", "////a", "///a", "x:////a", "/a//b", "http://a//b",
        };
        for (String s : all) o.p("parse " + show(s), show(parse(s)));
        o.t("create", () -> URI.create("a b"));

        o.t("7", () -> parts(new URI("http", "us er:p%@", "example.com", 80, "/a b%20/\u00fc?x#", "a=b c&d=#%", "f g")));
        o.t("7 ipv6", () -> parts(new URI("http", null, "::1", 80, "/", null, null))); o.t("7 ipv6 []", () -> parts(new URI("http", null, "[::1]", -1, null, null, null))); o.t("7 bad host", () -> new URI("http", null, "a,b", -1, "/", null, null)); o.t("7 relative", () -> new URI("http", null, "a", -1, "x", null, null)); o.t("7 nothing", () -> parts(new URI(null, null, null, -1, null, null, null))); o.t("7 no scheme", () -> parts(new URI(null, null, null, -1, "a b", "q", null))); o.t("7 port only", () -> parts(new URI("http", null, null, 80, "/x", null, null))); o.t("7 user only", () -> parts(new URI("http", "u", null, -1, "/x", null, null))); o.t("7 host only", () -> parts(new URI(null, null, "h", -1, "", null, null)));
        o.t("5", () -> parts(new URI("http", "a,b", "/x y", "q\u0001", null))); o.t("5 server", () -> parts(new URI("http", "u@h:80", "/x", null, ""))); o.t("5 ipv6", () -> parts(new URI("http", "[::1]:80", "/x", null, null))); o.t("5 space", () -> parts(new URI("http", "a b", "/x", null, null)));
        o.t("4", () -> parts(new URI("http", "h", "/x", "f"))); o.t("4 null", () -> parts(new URI(null, null, null, "f")));
        o.t("3", () -> parts(new URI("mailto", "a b@c", "f f"))); o.t("3 ssp", () -> parts(new URI("http", "//h/p?q", null))); o.t("3 ipv6", () -> parts(new URI("http", "//[::1]:80/a b", null))); o.t("3 empty", () -> parts(new URI("http", "", null))); o.t("3 percent", () -> parts(new URI("a", "b%20c", "%"))); o.t("3 null", () -> parts(new URI(null, "a/b", null))); o.t("3 nothing", () -> parts(new URI(null, null, null)));
        o.t("bad scheme", () -> new URI("a b", "x", null)); o.t("bad scheme 7", () -> new URI("1", null, "h", -1, "/", null, null));

        String[] paths = {"", "/", ".", "..", "./", "../", "/.", "/..", "/./", "/../", "a", "a/", "a/.", "a/..", "a/./", "a/../", "a/b/..", "a/b/../", "a/../b", "a/../../b", "../a", "../../a", "../a/..", "../a/../..", "./a", "./a:b", "a/../b:c", "./a:b/..", "a/./b", "a//b", "//a", "/a//b", "/a/../../b", "/a/./b/../c/", "a/b/../../..", "...", "a/...", "a/.b", "a/..b", ".a", "a/b/c/../../d/./e", "/a/b/c/./../../g", "a///", "/////", "a/.//", "/a/..//b"};
        for (String s : paths) { o.t("normalize " + s, () -> { URI u = new URI(null, null, s, null).normalize(); return u + " | " + u.getPath(); }); o.t("normalize http " + s, () -> new URI("http://h/x/" + s).normalize()); }
        o.t("normalize opaque", () -> URI.create("a:b/../c").normalize());

        URI base = new URI("http://a/b/c/d;p?q#f");
        for (String s : new String[] {"g:h", "g", "./g", "g/", "/g", "//g", "g?y", "#s", "g#s", "g?y#s", ";x", "g;x", "g;x?y#s", ".", "./", "..", "../", "../g", "../..", "../../", "../../g", "g.", ".g", "g..", "..g", "./../g", "./g/.", "g/./h", "g/../h", "g;x=1/./y", "g;x=1/../y", "g?y/./x", "g?y/../x", "g#s/./x", "http:g", "http://x", "//x?y", "a:b", "http://u@h:9/z", "#f"}) o.t("resolve " + s, () -> parts(base.resolve(s)));
        for (String b : new String[] {"http://h", "a/b", "a", "/a/b", "a:b", "http://h/", "file:///x/y", "//h/x/y", "http://a,b/c/d"}) for (String s : new String[] {"x", "x/y", "/z", "http://h/x", "../x"}) if (!(s.startsWith("..") && !b.contains("x/y"))) o.t("resolve " + b + " " + s, () -> { URI u = URI.create(b).resolve(s); return u + " | " + u.getAuthority() + " | " + u.getHost() + " | " + u.getPath(); });
        String[] rel = {"http://a/b/c", "http://a/b/c/", "http://a/b/", "http://a/b/c/d?q#f", "http://a", "http://a/", "http://A/b/c", "HTTP://a/b/c/x", "http://b/b/c", "https://a/b/c", "a:b", "b/c", "b/c/d", "/b/c", "http://a/b/x/../c/y", "http://a/bc", "//a/b/c/z"};
        for (String a : rel) for (String b : rel) o.t("relativize " + a + " " + b, () -> { URI u = URI.create(a).relativize(URI.create(b)); return u + " | " + u.getScheme() + " | " + u.getHost() + " | " + u.getPath() + " | " + u.getQuery(); });
        for (Out.Part p : new Out.Part[] {() -> new URI(null), () -> URI.create(null), () -> base.resolve((URI) null), () -> base.relativize(null), () -> new URISyntaxException(null, "x"), () -> new URISyntaxException("x", null)}) o.t("null", () -> { try { return p.get(); } catch (NullPointerException e) { return "refused"; } });

        String[] cmp = {"http://a/b", "HTTP://A/b", "http://a/B", "http://a:80/b", "http://a/%2f", "http://a/%2F", "http://a/%41", "http://a/A", "http://a/b?q", "http://a/b#f", "http://a/b#%2f", "http://a/b#%2F", "mailto:a", "MAILTO:a", "mailto:A", "a", "b", "/a", "", "http://a,b/", "http://a,c/", "http://A,b/", "http://u@a/b", "http://U@a/b", "x:y#z", "x:y"};
        for (String a : cmp) { StringBuilder b = new StringBuilder(); for (String c : cmp) { URI x = new URI(a), y = new URI(c); int k = x.compareTo(y); b.append(x.equals(y) ? '=' : '!').append(k < 0 ? '<' : k > 0 ? '>' : '0'); if (x.equals(y) && x.hashCode() != y.hashCode()) b.append("hash"); } o.p("compare " + a, b); }
        o.p("equals other", base.equals(null) + " " + base.equals("http://a/b/c/d;p?q#f"));

        for (String s : new String[] {"http://a/\u00fc\u20ac?\ud83d\ude00#x", "a:\u00fc%20", "http://h\u00e4user.de/", "plain"}) o.p("ascii " + show(s), new URI(s).toASCIIString());
        o.t("toURL", () -> new URI("http://a/b?c#d").toURL()); o.t("toURL relative", () -> new URI("b").toURL()); o.t("toURL unknown", () -> { try { return new URI("nosuch:b").toURL().getProtocol(); } catch (MalformedURLException e) { return "malformed"; } }); 
        o.t("server authority", () -> new URI("http://a:80/").parseServerAuthority()); o.t("no server authority", () -> new URI("http://a,b/").parseServerAuthority()); o.t("bad port", () -> new URI("http://a:x/").parseServerAuthority()); o.t("no authority", () -> new URI("a:b").parseServerAuthority());
        o.t("syntax", () -> { throw new URISyntaxException("in", "why"); }); o.t("syntax index", () -> { throw new URISyntaxException("in", "why", 3); }); o.t("syntax -2", () -> new URISyntaxException("a", "x", -2));

        // Texts put together from pieces that matter.
        String[] bits = {"a", "b", "1", ":", "/", "//", "?", "#", "@", "[", "]", "::1", ".", "..", "%", "%20", "%4", "-", "+", " ", "\u00fc", "http", "http://", "1.2.3.4", ",", "\\", "80"};
        long seed = 1; StringBuilder sum = new StringBuilder(); int good = 0;
        for (int i = 0; i < 6000; i++) {
            StringBuilder b = new StringBuilder(); int n; seed = seed * 6364136223846793005L + 1442695040888963407L; n = (int) (seed >>> 40) % 7 + 1; n = Math.abs(n);
            for (int k = 0; k < n; k++) { seed = seed * 6364136223846793005L + 1442695040888963407L; b.append(bits[(int) ((seed >>> 33) % bits.length)]); }
            String s = b.toString(), r = show(parse(s)); if (!r.contains(" at index ")) good++;
            if (i % 20 == 0 || i < 400) o.p("mix " + show(s), r); else { sum.append(r.hashCode()).append(' '); if (i % 20 == 19) { o.p("mix " + i, sum); sum.setLength(0); } }
        }
        o.p("mix good", good);
    }
}
