package same;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.helpers.AttributesImpl;
import org.xml.sax.helpers.DefaultHandler;
import org.xml.sax.helpers.NamespaceSupport;
import org.xml.sax.helpers.XMLFilterImpl;

/** The reader of XML that calls the app back. */
public class Sax {
    /** Writes down what it is told. Inside of the document type the two may tell more or less. */
    static class Log extends DefaultHandler2 {
        final StringBuilder all = new StringBuilder(), text = new StringBuilder();
        boolean inType;
        void flush() { if (text.length() > 0) { all.append(" T(").append(text).append(')'); text.setLength(0); } }
        void add(String s) { if (inType) return; flush(); all.append(' ').append(s); }
        @Override public void startDocument() { add("start"); }
        @Override public void endDocument() { add("end"); }
        @Override public void startPrefixMapping(String prefix, String uri) { add("map " + prefix + "=" + uri); }
        @Override public void endPrefixMapping(String prefix) { add("unmap " + prefix); }
        @Override public void startElement(String uri, String local, String name, Attributes a) {
            List<String> list = new ArrayList<>();
            for (int i = 0; i < a.getLength(); i++) {
                boolean given = ((Attributes2) a).isSpecified(i);
                // The JDK leaves a blank at the end of some values that come from the document type.
                list.add("{" + a.getURI(i) + "}" + a.getLocalName(i) + " " + a.getQName(i) + ":" + a.getType(i) + "=" + (given ? a.getValue(i) : a.getValue(i).trim() + "!"));
            }
            Collections.sort(list);
            add("<{" + uri + "}" + local + " " + name + list + ">");
        }
        @Override public void endElement(String uri, String local, String name) { add("</{" + uri + "}" + local + " " + name + ">"); }
        @Override public void characters(char[] c, int from, int n) { text.append(c, from, n); }
        @Override public void ignorableWhitespace(char[] c, int from, int n) { text.append(c, from, n); }
        @Override public void processingInstruction(String target, String data) { add("?" + target + "[" + data + "]"); }
        @Override public void skippedEntity(String name) { add("skipped " + name); }
        @Override public void comment(char[] c, int from, int n) { add("#" + new String(c, from, n) + "#"); }
        @Override public void startCDATA() { add("[["); }
        @Override public void endCDATA() { add("]]"); }
        @Override public void startDTD(String name, String publicId, String systemId) { add("type " + name + " " + publicId + " " + last(systemId)); inType = true; }
        @Override public void endDTD() { inType = false; add("/type"); }
        @Override public void notationDecl(String name, String publicId, String systemId) { all.append(" notation " + name + " " + publicId + " " + last(systemId)); }
        @Override public void unparsedEntityDecl(String name, String publicId, String systemId, String notation) { if (!all.toString().contains(" entity " + name + "=")) all.append(" unparsed " + name + " " + publicId + " " + last(systemId) + " " + notation); }
        @Override public void internalEntityDecl(String name, String value) { all.append(" entity " + name + "=" + value.replaceAll("[\\x{10000}-\\x{10ffff}]", "")); } // the JDK loses some of these
        @Override public void externalEntityDecl(String name, String publicId, String systemId) { all.append(" entity " + name + " " + publicId + " " + last(systemId)); }
        @Override public void fatalError(SAXParseException e) { flush(); all.append(" fatal"); }
        @Override public String toString() { flush(); return all.toString(); }
    }
    static String last(String s) { return s == null ? null : s.substring(s.lastIndexOf('/') + 1); }

    /** Gives a few characters at a time. */
    static class Slow extends Reader {
        private final String s;
        private final Random r;
        private int at;
        Slow(String s, long seed) { this.s = s; r = new Random(seed); }
        @Override public int read(char[] b, int from, int n) {
            if (at == s.length()) return -1;
            n = Math.min(Math.min(n, s.length() - at), 1 + r.nextInt(5));
            s.getChars(at, at + n, b, from);
            at += n;
            return n;
        }
        @Override public void close() {}
    }

    /** Android knows namespaces also if nobody asks for them, so say it. */
    static SAXParser parser(boolean namespaces) throws Exception {
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(namespaces);
        return f.newSAXParser();
    }
    static XMLReader reader(boolean ns, boolean pre) throws Exception {
        SAXParserFactory f = SAXParserFactory.newInstance();
        f.setNamespaceAware(ns);
        try { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false); } catch (Exception e) { /* only the JDK knows it */ }
        f.setFeature("http://xml.org/sax/features/external-general-entities", false);
        f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        XMLReader r = f.newSAXParser().getXMLReader();
        if (pre) r.setFeature("http://xml.org/sax/features/namespace-prefixes", true);
        return r;
    }
    static String read(XMLReader r, InputSource in) throws Exception {
        Log l = new Log();
        r.setContentHandler(l);
        r.setDTDHandler(l);
        r.setErrorHandler(l);
        r.setProperty("http://xml.org/sax/properties/lexical-handler", l);
        r.setProperty("http://xml.org/sax/properties/declaration-handler", l);
        in.setSystemId("file:///d/doc.xml");
        try { r.parse(in); } catch (SAXException e) { return "refused"; }
        return l.toString();
    }
    static String read(String s) throws Exception { return read(reader(true, false), new InputSource(new StringReader(s))); }
    static String bytes(byte[] b, String encoding) throws Exception { InputSource in = new InputSource(new ByteArrayInputStream(b)); in.setEncoding(encoding); return read(reader(true, false), in); }

    /** The JDK does not look at the name of an encoding when it is given characters; Android does. */
    static boolean oddEncoding(String s) {
        if (!s.startsWith("<?xml")) return false;
        int end = s.indexOf('>'), i = s.indexOf("encoding");
        return i >= 0 && i < end && !s.substring(i, end).matches("(?s)encoding\\s*=\\s*(\"[A-Za-z][A-Za-z0-9._-]*\"|'[A-Za-z][A-Za-z0-9._-]*').*");
    }

    static void run(Out o) throws Exception {
        for (int seed = 0; seed < 3000; seed++) {
            RandomXml g = new RandomXml(seed);
            String made = g.doc(), s = seed % 3 != 0 ? g.damage(made) : made;
            if (oddEncoding(s) || s.contains(" :")) continue; // the JDK accepts names like :a
            Reader in = seed % 2 == 0 ? new StringReader(s) : new Slow(s, seed);
            boolean ns = seed % 4 != 0, pre = seed % 5 == 0;
            o.t("random " + seed, () -> read(reader(ns, pre), new InputSource(in)));
        }
        String[] odd = {
            "", " ", "<", "<a", "<a>", "</a>", "<a/><b/>", "<a></b>", "a", "<a/>x", " <?xml version='1.0'?><a/>", "<?xml version='1.0'?>", "<?xml?><a/>", "<?xml encoding='UTF-8'?><a/>",
            "<?xml version='1.0' standalone='maybe'?><a/>", "<?xml version='1.0' standalone='yes' encoding='UTF-8'?><a/>", "<?XML version='1.0'?><a/>", "<a b='1' b='2'/>", "<a b=1/>", "<a b/>", "<a b='<'/>", "<a b='1'c='2'/>",
            "<a>&</a>", "<a>&x;</a>", "<a>&#x110000;</a>", "<a>&#0;</a>", "<a>&#x;</a>", "<a>&#X41;</a>", "<a>&#65</a>", "<a>]]></a>", "<a>]] ></a>", "<!-- -- --><a/>", "<!----><a/>", "<!---><a/>", "<a><!-- </a>",
            "<a xmlns:p='u'><p:b p:c='1' c='2'/></a>", "<p:a/>", "<a p:b='1'/>", "<a xmlns:p='u' xmlns:q='u' p:b='1' q:b='2'/>", "<a xmlns:p=''/>", "<a xmlns='u'><b xmlns=''/></a>", "<a xmlns:xml='u'/>", "<a xmlns:xmlns='u'/>", "<a:b:c xmlns:a='u'/>", "<xml:a/>",
            "<!DOCTYPE a [<!ENTITY x '&x;'>]><a>&x;</a>", "<!DOCTYPE a [<!ENTITY x '&y;'><!ENTITY y '&x;'>]><a b='&x;'/>", "<!DOCTYPE a [<!ENTITY x '<b>'>]><a>&x;</b></a>", "<!DOCTYPE a [<!ENTITY x '<b/>t'>]><a>&x;&x;</a>", "<!DOCTYPE a [<!ENTITY x '&#60;b>'>]><a>&x;</a>",
            "<!DOCTYPE a [<!ENTITY lt '&#38;#60;'>]><a>&lt;</a>", "<!DOCTYPE a [<!ENTITY x '1'><!ENTITY x '2'>]><a>&x;</a>", "<!DOCTYPE a [<!ATTLIST a b CDATA 'x' c NMTOKENS ' p  q '>]><a/>", "<!DOCTYPE a [<!ATTLIST a c NMTOKENS #IMPLIED>]><a c=' p  q '/>",
            "<!DOCTYPE a SYSTEM 'x.dtd'><a>&y;</a>", "<!DOCTYPE a><!DOCTYPE a><a/>", "<a/><!DOCTYPE a>", "<!doctype a><a/>", "<a>\r\n\r\t\n</a>", "<a b='\r\n\r\t\n '/>", "<a b='&#13;&#10;&#9;'/>", "<a\u00a0b='1'/>", "<a>\ufffe</a>", "<a>\u0085\u2028</a>", "<a>\ud83d\ude00</a>",
        };
        for (String s : odd) o.t("odd " + s, () -> read(s));

        String text = "<a b='\u00e9'>\u00e9\u20ac</a>", latin = "<a b='\u00e9'>\u00e9</a>";
        o.t("utf-8", () -> bytes(text.getBytes("UTF-8"), null));
        o.t("utf-8 with a mark", () -> bytes(("\ufeff" + text).getBytes("UTF-8"), null));
        o.t("utf-16 with a mark", () -> bytes(("\ufeff" + text).getBytes("UTF-16BE"), null));
        o.t("utf-16le with a mark", () -> bytes(("\ufeff" + text).getBytes("UTF-16LE"), null));
        o.t("utf-16be without a mark", () -> bytes(("<?xml version='1.0' encoding='UTF-16BE'?>" + text).getBytes("UTF-16BE"), null));
        o.t("utf-16le without a mark", () -> bytes(("<?xml version='1.0' encoding='UTF-16LE'?>" + text).getBytes("UTF-16LE"), null));
        o.t("latin 1", () -> bytes(("<?xml version='1.0' encoding='ISO-8859-1'?>" + latin).getBytes("ISO-8859-1"), null));
        o.t("windows-1252", () -> bytes(("<?xml version=\"1.0\" encoding=\"windows-1252\"?>" + text).getBytes("windows-1252"), null));
        o.t("latin 1 that nobody says", () -> { try { return bytes(latin.getBytes("ISO-8859-1"), null); } catch (IOException e) { return "refused"; } });
        o.t("the caller says latin 1", () -> bytes(latin.getBytes("ISO-8859-1"), "ISO-8859-1"));
        o.t("the caller knows better", () -> bytes(("<?xml version='1.0' encoding='UTF-8'?>" + latin).getBytes("ISO-8859-1"), "ISO-8859-1"));

        // What people do: a handler of their own, that also asks where it is.
        String feed = "<?xml version='1.0' encoding='UTF-8'?>\n<rss version='2.0'>\n  <channel>\n    <title>News &amp; more</title>\n    <item id='1'><title><![CDATA[<b>One</b>]]></title></item>\n    <item id='2'><title>Two</title></item>\n  </channel>\n</rss>\n";
        o.t("titles", () -> {
            StringBuilder b = new StringBuilder();
            SAXParser p = parser(false);
            p.parse(new ByteArrayInputStream(feed.getBytes("UTF-8")), new DefaultHandler() {
                Locator at;
                final StringBuilder t = new StringBuilder();
                @Override public void setDocumentLocator(Locator l) { at = l; }
                @Override public void startElement(String uri, String local, String name, Attributes a) { t.setLength(0); if (a.getValue("id") != null) b.append(a.getValue("id")).append(" in line ").append(at.getLineNumber()).append('\n'); }
                @Override public void characters(char[] c, int from, int n) { t.append(c, from, n); }
                @Override public void endElement(String uri, String local, String name) { if (name.equals("title")) b.append(t).append('\n'); }
            });
            return b + " " + p.isNamespaceAware() + p.isValidating();
        });
        o.t("the handler stops it", () -> {
            try {
                parser(false).parse(new InputSource(new StringReader(feed)), new DefaultHandler() {
                    @Override public void startElement(String uri, String local, String name, Attributes a) throws SAXException { if (name.equals("item")) throw new SAXException("enough", new IllegalStateException("inside")); }
                });
                return "went on";
            } catch (SAXException e) { return e.getMessage() + " " + e.getException() + " " + e.getCause(); }
        });
        o.t("where the mistake is", () -> { try { parser(false).parse(new InputSource(new StringReader("<a>\n<b>\n</c></a>")), new DefaultHandler()); return "went on"; } catch (SAXParseException e) { return e.getLineNumber() + " " + e.getSystemId() + " " + e.getPublicId(); } });
        o.t("an entity from the app", () -> {
            XMLReader r = parser(true).getXMLReader();
            Log l = new Log();
            r.setContentHandler(l);
            r.setErrorHandler(l);
            r.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader(systemId.endsWith(".dtd") ? "<!ENTITY y 'from the type'>" : "<?xml encoding='UTF-8'?><b>" + publicId + last(systemId) + "</b>")));
            r.parse(new InputSource(new StringReader("<!DOCTYPE a [<!ENTITY x PUBLIC 'P' 'http://h/x.xml'>]><a>&x;</a>")));
            return l;
        });
        o.t("a filter", () -> {
            XMLFilterImpl f = new XMLFilterImpl(reader(true, false)) {
                @Override public void startElement(String uri, String local, String name, Attributes a) throws SAXException { AttributesImpl b = new AttributesImpl(a); b.addAttribute("", "n", "n", "CDATA", "" + a.getLength()); super.startElement(uri, local.toUpperCase(), name.toUpperCase(), new org.xml.sax.ext.Attributes2Impl(b)); }
            };
            Log l = new Log();
            f.setContentHandler(l);
            f.parse(new InputSource(new StringReader("<a x='1'><b/></a>")));
            return l;
        });
        o.t("a list of attributes", () -> {
            AttributesImpl a = new AttributesImpl();
            a.addAttribute("u", "l", "p:l", "ID", "v");
            a.addAttribute("", "m", "m", "CDATA", "w");
            a.setValue(1, "x");
            String s = a.getIndex("u", "l") + a.getIndex("p:l") + a.getIndex("q") + a.getValue("m") + a.getType("u", "l") + a.getValue(7) + a.getLength();
            a.removeAttribute(0);
            return s + a.getQName(0) + a.getLength();
        });
        o.e("no such attribute", () -> { new AttributesImpl().setValue(3, "x"); return 0; });
        o.t("names and prefixes", () -> {
            NamespaceSupport n = new NamespaceSupport();
            n.pushContext();
            n.declarePrefix("", "u");
            n.declarePrefix("p", "v");
            String[] a = n.processName("p:x", new String[3], false), b = n.processName("x", new String[3], false), c = n.processName("x", new String[3], true);
            n.popContext();
            return Out.text(a) + Out.text(b) + Out.text(c) + Out.text(n.processName("p:x", new String[3], false)) + n.getURI("xml");
        });
        o.e("no such feature", () -> { reader(true, false).setFeature("http://example.com/none", true); return 0; });
        o.e("no such property", () -> reader(true, false).getProperty("http://example.com/none"));
        o.t("features", () -> { XMLReader r = reader(true, false); return r.getFeature("http://xml.org/sax/features/namespaces") + " " + r.getFeature("http://xml.org/sax/features/namespace-prefixes") + " " + r.getFeature("http://xml.org/sax/features/validation"); });
    }
}
