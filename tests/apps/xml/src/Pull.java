package id.azzura.test.xml;

import android.util.AttributeSet;
import android.util.Xml;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.kxml2.io.KXmlParser;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.DefaultHandler;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlPullParserFactory;
import same.RandomXml;

/** The parser that apps ask for the next piece. */
class Pull {
    static final String FEED = "<?xml version='1.0' encoding='UTF-8'?>\n<rss version=\"2.0\" xmlns:m=\"http://m\">\n  <channel>\n    <title>News &amp; more</title>\n    <item id='1'><title><![CDATA[<b>One</b>]]></title><m:image m:url='a.png' wide='3'/></item>\n    <!-- between -->\n    <item id='2'><title>Two &#169; &lt;3</title></item>\n  </channel>\n</rss>\n";

    static XmlPullParser of(String s) throws Exception { XmlPullParser p = Xml.newPullParser(); p.setInput(new StringReader(s)); return p; }

    /** Everything that a parser says from here to the end. */
    static String all(XmlPullParser p, boolean tokens) {
        StringBuilder b = new StringBuilder();
        try {
            for (int t = p.getEventType(); ; t = tokens ? p.nextToken() : p.next()) {
                b.append(t).append(' ').append(p.getDepth()).append(' ');
                if (t == XmlPullParser.START_TAG || t == XmlPullParser.END_TAG) b.append(p.getPrefix()).append(':').append(p.getName()).append('{').append(p.getNamespace()).append('}');
                else if (t != XmlPullParser.START_DOCUMENT && t != XmlPullParser.END_DOCUMENT) b.append(p.getText()).append('|');
                if (t == XmlPullParser.TEXT) b.append(p.isWhitespace());
                if (t == XmlPullParser.START_TAG) {
                    b.append(p.isEmptyElementTag());
                    for (int i = 0; i < p.getAttributeCount(); i++) b.append(' ').append(p.getAttributePrefix(i)).append(':').append(p.getAttributeName(i)).append('{').append(p.getAttributeNamespace(i)).append("}=").append(p.getAttributeValue(i));
                    for (int i = p.getNamespaceCount(p.getDepth() - 1); i < p.getNamespaceCount(p.getDepth()); i++) b.append(" ns ").append(p.getNamespacePrefix(i)).append('=').append(p.getNamespaceUri(i));
                }
                b.append('\n');
                if (t == XmlPullParser.END_DOCUMENT) return b.toString();
            }
        } catch (XmlPullParserException e) { return "refused"; } catch (IOException e) { return e.getClass().getSimpleName(); }
    }

    static void run(Checks c) {
        c.part("kinds", () -> {
            XmlPullParser p = of(FEED);
            StringBuilder b = new StringBuilder();
            for (int t = p.getEventType(); t != XmlPullParser.END_DOCUMENT; t = p.next()) {
                if (t == XmlPullParser.START_TAG && p.getName().equals("item")) b.append(p.getAttributeValue(null, "id")).append('=');
                if (t == XmlPullParser.START_TAG && p.getName().equals("title")) b.append(p.nextText()).append(';');
                if (t == XmlPullParser.START_TAG && p.getName().equals("image")) b.append(p.getAttributeValue("http://m", "url")).append(p.getAttributeValue(null, "wide")).append(p.getAttributeValue(null, "none")).append(p.getPrefix()).append(p.getNamespace("m")).append(';');
            }
            c.eq("a feed", "News & more;1=<b>One</b>;a.png3nullmhttp://m;2=Two \u00a9 <3;", b.toString());
        });
        c.part("the way of the guide", () -> {
            // As developer.android.com shows it.
            XmlPullParser p = Xml.newPullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
            p.setInput(new ByteArrayInputStream(FEED.getBytes("UTF-8")), null);
            p.nextTag();
            p.require(XmlPullParser.START_TAG, null, "rss");
            c.eq("attribute", "2.0", p.getAttributeValue(null, "version"));
            c.eq("encoding", "UTF-8", p.getInputEncoding());
            p.nextTag();
            p.require(XmlPullParser.START_TAG, null, "channel");
            List<String> titles = new ArrayList<>();
            while (p.next() != XmlPullParser.END_TAG) {
                if (p.getEventType() != XmlPullParser.START_TAG) continue;
                if (p.getName().equals("item")) {
                    while (p.next() != XmlPullParser.END_TAG) {
                        if (p.getEventType() != XmlPullParser.START_TAG) continue;
                        if (p.getName().equals("title")) { titles.add(p.nextText()); p.require(XmlPullParser.END_TAG, null, "title"); } else skip(p);
                    }
                } else skip(p);
            }
            c.eq("titles", "[<b>One</b>, Two \u00a9 <3]", titles.toString());
            c.eq("without namespaces", "m:image", name(FEED));
        });
        c.part("state", () -> {
            XmlPullParser p = of("<a x='1'>\n <b/>text</a>");
            c.eq("at the start", "0 0 null null -1 null", p.getEventType() + " " + p.getDepth() + " " + p.getName() + " " + p.getText() + " " + p.getAttributeCount() + " " + p.getNamespace());
            p.next();
            c.eq("first", "2 1 a 1 1", p.getEventType() + " " + p.getDepth() + " " + p.getName() + " " + p.getAttributeCount() + " " + p.getLineNumber());
            c.eq("type", "CDATA false", p.getAttributeType(0) + " " + p.isAttributeDefault(0));
            p.nextTag();
            c.eq("second", "b true 2 2", p.getName() + " " + p.isEmptyElementTag() + " " + p.getDepth() + " " + p.getLineNumber());
            c.eq("end of it", XmlPullParser.END_TAG, p.next());
            p.next();
            int[] at = new int[2];
            char[] chars = p.getTextCharacters(at);
            c.eq("text", "text false", new String(chars, at[0], at[1]) + " " + p.isWhitespace());
            c.eq("last", XmlPullParser.END_TAG, p.next());
            c.eq("over", XmlPullParser.END_DOCUMENT, p.next());
            c.eq("still over", XmlPullParser.END_DOCUMENT, p.next());
        });
        c.part("mistakes", () -> {
            c.refuses("no such attribute", "IndexOutOfBoundsException", () -> { XmlPullParser p = of("<a/>"); p.next(); return p.getAttributeValue(0); });
            c.refuses("require", "XmlPullParserException", () -> { XmlPullParser p = of("<a/>"); p.require(XmlPullParser.START_TAG, null, "a"); return 0; });
            c.refuses("nextText in the wrong place", "XmlPullParserException", () -> of("<a/>").nextText());
            c.refuses("nextText with a tag inside", "XmlPullParserException", () -> { XmlPullParser p = of("<a><b/></a>"); p.next(); return p.nextText(); });
            c.refuses("nextTag at text", "XmlPullParserException", () -> { XmlPullParser p = of("<a>x</a>"); p.next(); return p.nextTag(); });
            c.refuses("nothing to read", "XmlPullParserException", () -> Xml.newPullParser().next());
            c.eq("wrong end", "refused", all(of("<a><b></a>"), false));
            c.eq("no end", "refused", all(of("<a>"), false));
            c.eq("no quotes", "refused", all(of("<a b=c/>"), false));
            c.eq("unknown entity", "refused", all(of("<a>&nope;</a>"), false));
            c.eq("line", 3, line("<a>\n<b>\n</c></a>"));
        });
        c.part("entities", () -> {
            XmlPullParser p = XmlPullParserFactory.newInstance().newPullParser();
            p.setInput(new StringReader("<a>x&mine;y</a>"));
            p.next();
            p.defineEntityReplacementText("mine", "*");
            c.eq("defined by the app", "x*y", p.nextText());
            c.refuses("not where documents define them", "IllegalStateException", () -> { of("<a/>").defineEntityReplacementText("mine", "*"); return 0; });
            c.eq("defined by the document", "one two", text("<!DOCTYPE a [<!ENTITY e 'one'>]><a>&e; two</a>"));
            c.eq("numbers", "A\u20ac\ud83d\ude00", text("<a>&#65;&#x20ac;&#128512;</a>"));
            // A small text must not become a huge one.
            StringBuilder s = new StringBuilder("<!DOCTYPE a [<!ENTITY e0 'lolololololololololololololololololololol'>");
            for (int i = 1; i < 12; i++) { s.append("<!ENTITY e").append(i).append(" '"); for (int k = 0; k < 10; k++) s.append("&e").append(i - 1).append(';'); s.append("'>"); }
            c.eq("a bomb", "refused", all(of(s + "]><a>&e11;</a>"), false));
        });
        c.part("tokens", () -> {
            XmlPullParser p = of("<?xml version='1.0' standalone='yes'?><!DOCTYPE a><!--c--><a><![CDATA[d]]>e&amp;&#65;<?f g?> </a>");
            StringBuilder b = new StringBuilder();
            for (int t = p.nextToken(); t != XmlPullParser.END_DOCUMENT; t = p.nextToken()) b.append(XmlPullParser.TYPES[t]).append(t == XmlPullParser.START_TAG || t == XmlPullParser.END_TAG ? "" : "(" + p.getText() + (t == XmlPullParser.ENTITY_REF ? "," + p.getName() : "") + ")").append(' ');
            c.eq("tokens", "DOCDECL( a) COMMENT(c) START_TAG CDSECT(d) TEXT(e) ENTITY_REF(&,amp) ENTITY_REF(A,#65) PROCESSING_INSTRUCTION(f g) TEXT( ) END_TAG ", b.toString());
            c.eq("declaration", "1.0 true", p.getProperty("http://xmlpull.org/v1/doc/properties.html#xmldecl-version") + " " + p.getProperty("http://xmlpull.org/v1/doc/properties.html#xmldecl-standalone"));
        });
        c.part("the factory", () -> {
            XmlPullParserFactory f = XmlPullParserFactory.newInstance();
            f.setNamespaceAware(true);
            XmlPullParser p = f.newPullParser();
            p.setInput(new StringReader("<p:a xmlns:p='u'/>"));
            p.next();
            c.eq("aware", "a u true", p.getName() + " " + p.getNamespace() + " " + p.getFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES));
            XmlPullParser q = XmlPullParserFactory.newInstance(System.getProperty(XmlPullParserFactory.PROPERTY_NAME), null).newPullParser();
            q.setInput(new StringReader("<p:a xmlns:p='u'/>"));
            q.next();
            c.eq("not aware", "p:a  false", q.getName() + " " + q.getNamespace() + " " + q.getFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES));
        });
        c.part("attributes for views", () -> {
            XmlPullParser p = of("<v n='5' h='0x1f' b='true' f='1.5' s='text' o='two' style='x'/>");
            p.next();
            AttributeSet a = Xml.asAttributeSet(p);
            c.eq("values", "7 5 31 true 1.5 text 1 9 false", a.getAttributeCount() + " " + a.getAttributeIntValue(null, "n", 0) + " " + a.getAttributeIntValue(null, "h", 0) + " " + a.getAttributeBooleanValue(null, "b", false) + " " + a.getAttributeFloatValue(null, "f", 0) + " " + a.getAttributeValue(null, "s") + " " + a.getAttributeListValue(null, "o", new String[] {"one", "two"}, 7) + " " + a.getAttributeIntValue(null, "none", 9) + " " + a.getAttributeBooleanValue(null, "none", false));
        });
        c.part("called back", () -> {
            StringBuilder b = new StringBuilder();
            Xml.parse(FEED, new DefaultHandler() {
                @Override public void startElement(String uri, String local, String name, Attributes a) { b.append(local).append(a.getLength()).append(uri).append(' '); }
            });
            c.eq("sax", "rss1 channel0 title0 item1 title0 image2http://m item1 title0 ", b.toString());
        });
        c.part("like kXML", () -> {
            int compared = 0;
            for (int seed = 0; seed < 1500; seed++) {
                RandomXml g = new RandomXml(seed);
                String s = g.doc();
                // kXML knows no document types, and cuts characters beyond the first 65536 that are written as numbers.
                if (g.dtd || !g.ns) continue;
                s = s.replace("&#x1F600;", "\ud83d\ude00").replace("<![CDATA[]]>", "") .replace("\t", " "); // it also tells of texts without a character, and leaves tabs in attributes
                XmlPullParser k = new KXmlParser();
                k.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
                k.setInput(new StringReader(s));
                XmlPullParser p = of(s);
                String want = all(k, false), got = all(p, false);
                compared++;
                // A blank that is written as a number or in a CDATA section is not a blank for it.
                if (s.contains("&#") || s.contains("CDATA")) { want = want.replace("|true", "|false"); got = got.replace("|true", "|false"); }
                if (!want.equals(got)) { c.eq("document " + seed + " " + s, want, got); if (c.wrong.length() > 20000) break; }
            }
            c.eq("compared", true, compared > 500);
        });
        c.part("a large one", () -> {
            StringBuilder s = new StringBuilder("<list>");
            Random r = new Random(1);
            for (int i = 0; s.length() < 1_000_000; i++) s.append("\n  <entry id=\"").append(i).append("\" kind='k").append(r.nextInt(9)).append("'><name>Name of ").append(i).append("</name><value>").append(r.nextInt()).append(" &amp; more</value></entry>");
            s.append("</list>");
            long start = System.nanoTime();
            XmlPullParser p = of(s.toString());
            int n = 0;
            for (int t = p.next(); t != XmlPullParser.END_DOCUMENT; t = p.next()) if (t == XmlPullParser.START_TAG && p.getName().equals("entry") && p.getAttributeValue(null, "id") != null) n++;
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.println("read " + s.length() + " characters of XML in " + ms + " ms");
            c.eq("entries", true, n > 5000);
        });
    }
    private static int line(String s) throws Exception { XmlPullParser p = of(s); try { while (p.next() != XmlPullParser.END_DOCUMENT); } catch (XmlPullParserException e) { return e.getLineNumber(); } return 0; }
    private static String text(String s) throws Exception { XmlPullParser p = of(s); while (p.next() != XmlPullParser.START_TAG); return p.nextText(); }
    private static String name(String s) throws Exception { XmlPullParser p = Xml.newPullParser(); p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); p.setInput(new StringReader(s)); while (true) if (p.next() == XmlPullParser.START_TAG && p.getAttributeCount() == 2 && p.getDepth() == 4) return p.getName(); }
    private static void skip(XmlPullParser p) throws Exception { for (int depth = 1; depth > 0; ) switch (p.next()) { case XmlPullParser.END_TAG: depth--; break; case XmlPullParser.START_TAG: depth++; break; default: } }
}
