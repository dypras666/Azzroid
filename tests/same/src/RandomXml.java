package same;

import java.util.*;

/** Random XML documents, and damage to them. The same number gives the same document everywhere. */
public class RandomXml {
    final Random r;
    final StringBuilder s = new StringBuilder();
    /** Whether it has a document type, and whether its prefixes are declared. */
    public boolean dtd, ns;
    List<String> entities = new ArrayList<>();
    public RandomXml(long seed) { r = new Random(seed); }
    static final String[] NAMES = { "a", "b", "item", "x-y", "_u", "n.1", "A", "\u00e9l\u00e8ve", "\u0416", "c", "\u65e5\u672c" };
    static final String[] PRE = { "p", "q", "xml", "r", "soap" };
    static final String[] URI = { "http://a", "http://b", "urn:x", "http://a" };
    static final String[] TEXT = { "hello", " ", "\n", "\t", "1 < 2".replace("<", "&lt;"), "&amp;", "&gt;", "&quot;", "&apos;", "&#65;", "&#x42;", "\u00e9", "\u20ac", "\ud83d\ude00", "&#x1F600;", "]]", "]", ">", "\"", "'", "text text", "\r\n", "\r", "&#10;", "&#13;", "&#9;", "=", "/", "x\u0085y", "\u2028", "&#32;", "?", "-", "--", "!" };
    String pick(String[] a) { return a[r.nextInt(a.length)]; }
    boolean one(int n) { return r.nextInt(n) == 0; }
    void sp() { s.append(one(6) ? pick(new String[] { "  ", "\n", "\t", " \r\n ", "\r" }) : " "); }
    void os() { if (one(6)) sp(); }
    String name() { return pick(NAMES); }
    public String doc() {
        dtd = one(3); ns = !one(3);
        if (one(2)) { s.append("<?xml version=").append(one(2) ? "'1.0'" : "\"1.0\""); if (one(2)) s.append(" encoding='").append(pick(new String[] { "UTF-8", "utf-8", "UTF-16", "ISO-8859-1" })).append('\''); if (one(3)) s.append(" standalone=").append(one(2) ? "'yes'" : "\"no\""); os(); s.append("?>"); }
        misc();
        if (dtd) { doctype(); misc(); }
        element(0, new ArrayList<>());
        misc();
        return s.toString();
    }
    void misc() { while (one(3)) if (one(3)) comment(); else if (one(2)) pi(); else s.append(pick(new String[] { " ", "\n", "\r\n", "\t" })); }
    void comment() { s.append("<!--").append(pick(new String[] { "", " c ", "a-b", "<x>&y;", "\n", "]]>", "\u00e9", "- ", "?>" })).append("-->"); }
    void pi() { s.append("<?").append(pick(new String[] { "p", "xml-stylesheet", "x", "target" })).append(pick(new String[] { "", " ", " data", "  a='b' ", " ?", " <&", "\n x" })).append("?>"); }
    void q(String v) { char c = one(2) ? '"' : '\''; s.append(c).append(v.replace(String.valueOf(c), "")).append(c); }
    void doctype() {
        s.append("<!DOCTYPE"); sp(); s.append(name());
        if (one(5)) { sp(); if (one(2)) { s.append("SYSTEM "); q("x.dtd"); } else { s.append("PUBLIC "); q("-//X//Y  Z//EN"); s.append(' '); q("y.dtd"); } }
        os();
        if (!one(6)) {
            s.append('['); os();
            int n = r.nextInt(7);
            for (int i = 0; i < n; i++) { decl(); os(); }
            s.append(']'); os();
        }
        s.append('>');
    }
    void decl() {
        switch (r.nextInt(9)) {
            case 0: comment(); break;
            case 1: pi(); break;
            case 2: s.append("<!ELEMENT"); sp(); s.append(name()); sp(); s.append(pick(new String[] { "EMPTY", "ANY", "(#PCDATA)", "(#PCDATA)*", "(#PCDATA|a|b)*", "( #PCDATA | a )*", "(a,b?,c*)", "(a|b)+", "((a|b)*,(c,a)?)", "( a , ( b | c ) )*", "(a)" })); os(); s.append('>'); break;
            case 3: case 4:
                s.append("<!ATTLIST"); sp(); s.append(name());
                for (int i = r.nextInt(4); i > 0; i--) {
                    sp(); s.append(one(6) && ns ? "p:" + name() : one(8) && ns ? "xmlns:" + pick(PRE).replace("xml", "z") : name()); sp();
                    s.append(pick(new String[] { "CDATA", "ID", "IDREF", "IDREFS", "ENTITY", "ENTITIES", "NMTOKEN", "NMTOKENS", "(a|b)", "( a | b1 | 2 )", "NOTATION (n)", "CDATA", "CDATA" })); sp();
                    switch (r.nextInt(5)) { case 0: s.append("#REQUIRED"); break; case 1: s.append("#IMPLIED"); break; case 2: s.append("#FIXED"); sp(); q(value()); break; default: q(value()); }
                }
                os(); s.append('>'); break;
            case 5: case 6: case 7:
                s.append("<!ENTITY"); sp();
                if (one(4)) { s.append("%"); sp(); String n = "pe" + r.nextInt(3); s.append(n); sp(); q(pick(new String[] { "", " ", "<!-- in pe -->", "<!ELEMENT z ANY>", "<?p i?>", "<!ENTITY e3 'v3'>" })); os(); s.append('>'); if (one(2)) { os(); s.append('%').append(n).append(';'); } break; }
                String n = "e" + r.nextInt(4);
                s.append(n); sp();
                if (one(8)) { s.append("SYSTEM 'ext.xml'"); if (one(3)) s.append(" NDATA n"); }
                else { StringBuilder v = new StringBuilder(); for (int i = r.nextInt(4); i > 0; i--) v.append(one(3) ? pick(new String[] { "<a/>", "<b>t</b>", "<![CDATA[c]]>", "<!--c-->", "&#38;lt;", "&#60;", "&e" + r.nextInt(4) + ";", "<a x='1'>&amp;</a>", "<p:a/>", "&#37;" }) : pick(TEXT)); q(v.toString()); }
                entities.add(n);
                os(); s.append('>'); break;
            default: s.append("<!NOTATION"); sp(); s.append(one(2) ? "n" : name()); sp(); s.append(pick(new String[] { "SYSTEM 's'", "PUBLIC 'p'", "PUBLIC 'p' 's'" })); os(); s.append('>');
        }
    }
    String value() { StringBuilder v = new StringBuilder(); for (int i = r.nextInt(4); i > 0; i--) { String t = pick(TEXT); v.append(t); } if (dtd && one(6)) v.append("&e").append(r.nextInt(4)).append(';'); return v.toString(); }
    void element(int depth, List<String> scope) {
        List<String> in = new ArrayList<>(scope);
        StringBuilder at = new StringBuilder();
        Set<String> used = new HashSet<>();
        for (int i = r.nextInt(4); i > 0; i--) {
            String n;
            if (ns && one(3)) { String p = pick(PRE); if (p.equals("xml")) continue; n = one(5) ? "xmlns" : "xmlns:" + p; if (!used.add(n)) continue; if (n.length() > 5) in.add(p); at.append(ws()).append(n).append(eq()).append('"').append(pick(URI)).append('"'); continue; }
            n = ns && one(4) && !in.isEmpty() ? in.get(r.nextInt(in.size())) + ":" + name() : one(12) ? "xml:lang" : name();
            if (!used.add(n)) continue;
            char c = one(2) ? '"' : '\'';
            at.append(ws()).append(n).append(eq()).append(c).append(value().replace(String.valueOf(c), "")).append(c);
        }
        String n = ns && one(3) && !in.isEmpty() ? in.get(r.nextInt(in.size())) + ":" + name() : name();
        s.append('<').append(n).append(at); os();
        if (one(4)) { s.append("/>"); return; }
        s.append('>');
        for (int i = r.nextInt(depth > 4 ? 2 : 6); i > 0; i--) switch (r.nextInt(10)) {
            case 0: case 1: case 2: element(depth + 1, in); break;
            case 3: comment(); break;
            case 4: pi(); break;
            case 5: s.append("<![CDATA[").append(pick(new String[] { "", "x", "<a>&b;", "]]", "]", "\r\n", "\u00e9", " " })).append("]]>"); break;
            case 6: if (dtd) { s.append("&e").append(r.nextInt(4)).append(';'); break; }
            default: for (int k = r.nextInt(4); k >= 0; k--) { String t = pick(TEXT); if (t.startsWith(">") && s.length() > 1 && s.charAt(s.length() - 1) == ']') continue; s.append(t); }
        }
        s.append("</").append(n); os(); s.append('>');
    }
    String ws() { return one(8) ? pick(new String[] { "  ", "\n", "\t", "\r\n" }) : " "; }
    String eq() { return one(10) ? " = " : one(20) ? "\n=" : "="; }

    static final String[] BITS = { "<", ">", "&", "/", "\"", "'", "=", ";", "!", "?", "-", "--", "]", "]]>", "[", " ", "\n", "x", ":", "#", "%", "&#0;", "&#x1;", "&#xD800;", "&#xFFFE;", "&nope;", "<!", "<?", "</a>", "<a>", "<a/>", "\u0001", "\ufffe", "\ud800", "\udc00", "0", "xmlns", "xmlns:p=\"\"", "xml", "<?xml version='1.0'?>", "<!DOCTYPE a>", "|", ",", "(", ")", "*", "\u00a0", "&", ";", "<![CDATA[", "<!--", "p:", "\u0000", "a b", "SYSTEM", "a=\"1\"", " a='1'" };
    public String damage(String d) {
        StringBuilder b = new StringBuilder(d);
        for (int k = 1 + r.nextInt(2); k > 0 && b.length() > 0; k--) {
            int i = r.nextInt(b.length()), j = Math.min(b.length(), i + 1 + r.nextInt(one(3) ? 12 : 2));
            switch (r.nextInt(6)) {
                case 0: b.delete(i, j); break;
                case 1: b.insert(i, pick(BITS)); break;
                case 2: b.replace(i, j, pick(BITS)); break;
                case 3: b.insert(r.nextInt(b.length() + 1), b.substring(i, j)); break;
                case 4: if (one(4)) b.setLength(i); else { char c = b.charAt(i); b.setCharAt(i, b.charAt(j - 1)); b.setCharAt(j - 1, c); } break;
                default: int m = b.indexOf(pick(new String[] { "<", ">", "&", "\"", "'", "/", "=", "]", "-", "?", ";", "xml", "ENT", "ATT", "!", ":" }), i); if (m >= 0) if (one(2)) b.deleteCharAt(m); else b.insert(m, b.charAt(m));
            }
        }
        return b.toString();
    }
}
