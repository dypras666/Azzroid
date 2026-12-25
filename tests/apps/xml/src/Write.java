package id.azzura.test.xml;

import android.util.Xml;
import java.io.ByteArrayOutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import org.kxml2.io.KXmlSerializer;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import org.xmlpull.v1.XmlSerializer;
import same.RandomXml;

/** The writer of XML. */
class Write {
    static String config(XmlSerializer s) throws Exception {
        StringWriter w = new StringWriter();
        s.setOutput(w);
        s.startDocument("UTF-8", true);
        s.setFeature("http://xmlpull.org/v1/doc/features.html#indent-output", true);
        s.startTag(null, "config");
        s.attribute(null, "version", "1");
        s.startTag(null, "name").text("a < b & c > \"d\"").endTag(null, "name");
        s.startTag(null, "empty").endTag(null, "empty");
        s.startTag("http://n", "in").attribute("http://n", "x", "'\"&<\n").endTag("http://n", "in");
        s.comment(" note ");
        s.endTag(null, "config");
        s.endDocument();
        return w.toString();
    }
    static String empty(XmlSerializer s) throws Exception {
        StringWriter w = new StringWriter();
        s.setOutput(w);
        s.startTag("", "a").attribute("", "b", "1").startTag("u", "c").attribute("u", "d", "2").startTag("", "e").endTag("", "e").endTag("u", "c");
        s.setPrefix("", "v");
        s.startTag("v", "f").startTag("", "g").endTag("", "g").endTag("v", "f").endTag("", "a").endDocument();
        return w.toString();
    }
    static void run(Checks c) {
        c.part("simple", () -> {
            XmlSerializer s = Xml.newSerializer();
            StringWriter w = new StringWriter();
            s.setOutput(w);
            s.startDocument("UTF-8", null);
            s.startTag("", "a");
            s.attribute("", "b", "1");
            s.startTag("", "c");
            s.text("t\u00e9");
            s.endTag("", "c");
            s.startTag("", "d");
            s.endTag("", "d");
            s.cdsect("<raw>");
            s.entityRef("amp");
            s.processingInstruction("p q");
            c.eq("inside", "2 a", s.getDepth() + 1 + " " + s.getName());
            s.endTag("", "a");
            s.endDocument();
            c.eq("simple", "<?xml version='1.0' encoding='UTF-8' ?><a b=\"1\"><c>t\u00e9</c><d /><![CDATA[<raw>]]>&amp;<?p q?></a>", w.toString());
        });
        c.part("bytes", () -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            XmlSerializer s = Xml.newSerializer();
            s.setOutput(o, "ISO-8859-1");
            s.startDocument("ISO-8859-1", null);
            s.startTag(null, "a").text("\u00e9\u20ac").endTag(null, "a").endDocument();
            c.eq("latin 1", "<?xml version='1.0' encoding='ISO-8859-1' ?><a>&#233;&#8364;</a>", o.toString("ISO-8859-1"));
        });
        c.part("namespaces", () -> {
            StringWriter w = new StringWriter();
            XmlSerializer s = XmlPullParserFactory.newInstance().newSerializer();
            s.setOutput(w);
            s.setPrefix("p", "http://p");
            s.startTag("http://p", "a").startTag("http://q", "b").attribute("http://q", "c", "1").endTag("http://q", "b").endTag("http://p", "a").endDocument();
            XmlPullParser p = Pull.of(w.toString());
            p.next();
            c.eq("first", "p a http://p", p.getPrefix() + " " + p.getName() + " " + p.getNamespace());
            p.next();
            c.eq("second", "b http://q 1", p.getName() + " " + p.getNamespace() + " " + p.getAttributeValue("http://q", "c"));
        });
        c.part("mistakes", () -> {
            c.refuses("the wrong end", "IllegalArgumentException", () -> { XmlSerializer s = Xml.newSerializer(); s.setOutput(new StringWriter()); s.startTag(null, "a").endTag(null, "b"); return 0; });
            c.refuses("a character that XML has not", "IllegalArgumentException", () -> { XmlSerializer s = Xml.newSerializer(); s.setOutput(new StringWriter()); s.startTag(null, "a").text("\u0001"); return 0; });
            c.refuses("an attribute after the text", "IllegalStateException", () -> { XmlSerializer s = Xml.newSerializer(); s.setOutput(new StringWriter()); s.startTag(null, "a").text("x").attribute(null, "b", "c"); return 0; });
        });
        c.part("like kXML", () -> {
            String want = config(new KXmlSerializer()), got = config(Xml.newSerializer());
            c.eq("the same content", Pull.all(Pull.of(want), false), Pull.all(Pull.of(got), false));
            c.eq("the same text", want, got);
            c.eq("empty namespaces", empty(new KXmlSerializer()), empty(Xml.newSerializer()));
        });
        c.part("there and back", () -> {
            for (int seed = 0; seed < 300; seed++) {
                RandomXml g = new RandomXml(seed);
                // A \r in a text is written as it is, and read again as a \n; Android does the same.
                String s = g.doc().replace("&#13;", "");
                if (g.dtd || !g.ns) continue;
                StringWriter w = new StringWriter();
                XmlSerializer out = Xml.newSerializer();
                out.setOutput(w);
                XmlPullParser p = Pull.of(s);
                for (int t = p.next(); t != XmlPullParser.END_DOCUMENT; t = p.next()) switch (t) {
                    case XmlPullParser.START_TAG:
                        for (int i = p.getNamespaceCount(p.getDepth() - 1); i < p.getNamespaceCount(p.getDepth()); i++) out.setPrefix(p.getNamespacePrefix(i) == null ? "" : p.getNamespacePrefix(i), p.getNamespaceUri(i));
                        out.startTag(p.getNamespace(), p.getName());
                        for (int i = 0; i < p.getAttributeCount(); i++) out.attribute(p.getAttributeNamespace(i), p.getAttributeName(i), p.getAttributeValue(i));
                        break;
                    case XmlPullParser.END_TAG: out.endTag(p.getNamespace(), p.getName()); break;
                    case XmlPullParser.TEXT: out.text(p.getText()); break;
                    default:
                }
                out.endDocument();
                String want = plain(s), got = plain(w.toString());
                if (!want.equals(got)) c.eq("document " + seed + " " + s + " -> " + w, want, got);
            }
        });
    }
    /** Without prefixes, which the writer may choose. */
    private static String plain(String s) throws Exception {
        XmlPullParser p = Pull.of(s);
        StringBuilder b = new StringBuilder();
        for (int t = p.next(); t != XmlPullParser.END_DOCUMENT; t = p.next()) {
            b.append(t).append(t == XmlPullParser.TEXT ? p.getText() : p.getName() + "{" + p.getNamespace() + "}");
            if (t == XmlPullParser.START_TAG) for (int i = 0; i < p.getAttributeCount(); i++) b.append(' ').append(p.getAttributeNamespace(i)).append(p.getAttributeName(i)).append('=').append(p.getAttributeValue(i));
            b.append('\n');
        }
        return b.toString();
    }
}
