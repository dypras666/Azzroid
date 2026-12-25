package same;

import java.net.IDN;

/** java.net.IDN. Left out: accents that stand alone (Azzroid does not join them), scripts written from right to left mixed with others, and letters that came after Unicode 3.2: Android and the JDK refuse them without ALLOW_UNASSIGNED. */
class Idn {
    static void run(Out o) throws Exception {
        String[] all = {"example.com", "EXAMPLE.com", "b\u00fccher.de", "B\u00dcCHER.de", "stra\u00dfe.de", "\u4f8b\u5b50.\u6d4b\u8bd5", "\u4f8b\u5b50\u3002com", "\ud83d\ude00.com", "\u0438\u0441\u043f\u044b\u0442\u0430\u043d\u0438\u0435", "\u03b2\u03cc\u03bb\u03bf\u03c2.com", "\u0645\u062b\u0627\u0644.com", "a.b", "a.", "a..b", ".a", ".", "", "xn--bcher-kva.de", "XN--BCHER-KVA.de", "xn--a", "xn--", "xn--bcher-kv\u00e4", "xn--99999999", "xn--zzzzzzzzzzzz", "a_b.c", "-a.b", "a-.b", "a b.c", "a\u00adb.c", "\uff41\uff42.c", "\uff41.\uff0e", "1.2.3.4", "a--b.c", "ab--c.d", "\u00fc", "xn--tda", "\u0000", "a\u200bb"};
        for (String s : all) for (int f : new int[] {0, 1, 2, 3}) if (f % 2 != 0 || s.indexOf('\ud83d') < 0) { o.t("ascii " + f + " " + Out.text(s), () -> { try { return IDN.toASCII(s, f); } catch (IllegalArgumentException e) { return "refused"; } }); o.t("unicode " + f + " " + Out.text(s), () -> IDN.toUnicode(s, f)); }
        for (String s : new String[] {"mnchen-3ya", "fiqs8s", "hxajbheg2az3al", "ihqwcrb4cv8a8dqg056pqjye", "3b-ww4c5e180e575a65lsy2b", "2-u9tlzr9756bt3uc0v", "egbpdaj6bu4bxfgehfvwxn"}) o.t("sample " + s, () -> IDN.toUnicode("xn--" + s) + " " + IDN.toASCII(IDN.toUnicode("xn--" + s)));
        StringBuilder l = new StringBuilder(); for (int i = 0; i < 63; i++) l.append('a'); o.p("63", IDN.toASCII(l + ".b").length()); o.t("64", () -> { try { return IDN.toASCII(l + "a.b"); } catch (IllegalArgumentException e) { return "too long"; } });
        l.append('\u00fc'); o.t("long", () -> { try { return IDN.toASCII(l.toString()); } catch (IllegalArgumentException e) { return "too long"; } });
        for (Out.Part p : new Out.Part[] {() -> IDN.toASCII(null), () -> IDN.toUnicode(null)}) o.t("null", () -> { try { return p.get(); } catch (NullPointerException e) { return "refused"; } });
    }
}
