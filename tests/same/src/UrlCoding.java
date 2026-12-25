package same;

import java.net.*;
import java.nio.charset.*;

/** java.net.URLEncoder and URLDecoder. Left out: Android refuses "%+1", which the JDK reads as a number. */
class UrlCoding {
    static void run(Out o) throws Exception {
        String[] all = {"", "abc", "a b", " ", "+", "%", "a+b%20c", "\u00fc\u20ac\ud83d\ude00", "\ud83d", "\ude00x", "a\ud83db", "~!@#$%^&*()_+-=[]{}|;':\",./<>?`\\", "\n\r\t\0", "\u007f\u0080", "a\u00fc b\u00fc", "k=v&x=y z"};
        for (String s : all) for (String c : new String[] {"UTF-8", "ISO-8859-1", "US-ASCII", "utf-8"}) { if (s.contains("\ud83d") && !c.equalsIgnoreCase("utf-8")) continue; /* Android writes two "?" for a pair. */ String e = URLEncoder.encode(s, c); o.p("encode " + c + " " + Out.text(s), e); o.p("back", URLDecoder.decode(e, c)); }
        o.p("same object", URLEncoder.encode("abc", "UTF-8") == "abc"); o.p("charset", URLEncoder.encode("a \u00fc", StandardCharsets.UTF_8) + URLDecoder.decode("a+%C3%BC", StandardCharsets.UTF_8));
        for (String s : new String[] {"%41", "%4", "%", "a%", "%zz", "%4g", "%g4", "%-1", "% 1", "%C3%BC", "%C3", "%C3x", "%FF%FE", "%c3%bc", "%C3%BC+%41%", "%%41", "a%20b%2", "%E2%82", "%E2%82%AC%", "+%2B+"}) o.t("decode " + s, () -> { try { return URLDecoder.decode(s, "UTF-8"); } catch (IllegalArgumentException e) { return "refused"; } });
        o.t("decode bare", () -> URLDecoder.decode("%", "UTF-8")); o.t("decode short", () -> URLDecoder.decode("ab%4", "UTF-8"));
        o.t("no charset", () -> URLEncoder.encode("a b", "nosuch")); o.t("no charset 2", () -> URLDecoder.decode("a%20b", "nosuch")); o.t("empty charset", () -> URLDecoder.decode("a", "")); o.t("odd charset", () -> URLEncoder.encode("a b", "a b"));
        for (Out.Part p : new Out.Part[] {() -> URLEncoder.encode(null, "UTF-8"), () -> URLEncoder.encode("a", (String) null), () -> URLDecoder.decode(null, "UTF-8"), () -> URLDecoder.decode("a", (Charset) null)}) o.t("null", () -> { try { return p.get(); } catch (NullPointerException e) { return "refused"; } });
        o.p("old", URLEncoder.encode("a b") + URLDecoder.decode("a+b"));
        StringBuilder b = new StringBuilder(); for (char c = 0; c < 0x250; c++) b.append(c); o.p("many", URLEncoder.encode(b.toString(), "UTF-8")); o.p("many back", URLDecoder.decode(URLEncoder.encode(b.toString(), "UTF-8"), "UTF-8").equals(b.toString()));
    }
}
