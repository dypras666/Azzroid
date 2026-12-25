package same;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Result;
import javax.xml.transform.Source;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.sax.SAXResult;
import javax.xml.transform.sax.SAXSource;
import javax.xml.transform.sax.SAXTransformerFactory;
import javax.xml.transform.sax.TransformerHandler;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.AttributesImpl;

/** Documents written out again, without a stylesheet. */
public class Transforms {
    static Transformer maker(String... properties) throws Exception {
        Transformer t = TransformerFactory.newInstance().newTransformer();
        for (int i = 0; i < properties.length; i += 2) t.setOutputProperty(properties[i], properties[i + 1]);
        return t;
    }
    private static final Pattern TAG = Pattern.compile("<([^\\s<>/!?]+)((?:\\s+[^\\s=<>]+=\"[^\"<>]*\")+)(/?>)"), ATTRIBUTE = Pattern.compile("[^\\s=]+=\"[^\"]*\"");
    /** The JDK sorts attributes, leaves out declarations of namespaces that hold already, adds to the declaration, and writes some rare characters as numbers in one place and not in another. */
    static String tidy(String s) {
        Matcher m = TAG.matcher(s.replace(" standalone=\"no\"", "").replace("&#128512;", "\ud83d\ude00").replace("&#133;", "\u0085").replace("&#8232;", "\u2028"));
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            TreeSet<String> all = new TreeSet<>();
            for (Matcher a = ATTRIBUTE.matcher(m.group(2)); a.find(); ) if (!a.group().startsWith("xmlns")) all.add(a.group());
            m.appendReplacement(b, Matcher.quoteReplacement("<" + m.group(1) + (all.isEmpty() ? "" : " ") + String.join(" ", all) + m.group(3)));
        }
        return m.appendTail(b).toString();
    }
    /** Without the declarations of namespaces. */
    static String bare(String s) { return s.replaceAll(" xmlns(:\\S+)?='[^']*' [{]http://www.w3.org/2000/xmlns/[}]\\S*?(true|false)(true|false)(true|false)", ""); }
    static String write(Source s, String... properties) throws Exception {
        StringWriter w = new StringWriter();
        Transformer t = maker(properties);
        // Otherwise the JDK takes the encoding of the source.
        if (t.getOutputProperty(OutputKeys.ENCODING) == null || !Arrays.asList(properties).contains(OutputKeys.ENCODING)) t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        t.transform(s, new StreamResult(w));
        return tidy(w.toString());
    }
    static Document parse(String s) throws Exception { return Dom.parse(s); }
    /** CDATA sections are text here, for the JDK does not keep them everywhere. */
    static Document merged(String s) throws Exception { return Dom.builder(true, true, true).parse(new InputSource(new StringReader(s))); }
    static DOMSource tree(String s) throws Exception { return new DOMSource(parse(s)); }

    static void run(Out o) throws Exception {
        for (int seed = 0; seed < 900; seed++) {
            RandomXml g = new RandomXml(seed);
            String s = g.doc().replaceFirst("^(<[?]xml [^>]*) encoding=['\"][^'\"]*['\"]", "$1"); // the JDK writes in the encoding of the source
            // Document types are written differently; without one, everything is.
            if (g.dtd || !g.ns) continue;
            o.t("tree " + seed, () -> { try { return write(new DOMSource(merged(s))); } catch (SAXException e) { return "refused"; } });
            o.t("read again " + seed, () -> { try { StringWriter w = new StringWriter(); maker().transform(new DOMSource(merged(s)), new StreamResult(w)); return bare(Dom.show(merged(w.toString()))); } catch (SAXException e) { return "refused"; } });
            o.t("again " + seed, () -> { try { DOMResult r = new DOMResult(); maker().transform(new DOMSource(merged(s)), r); return bare(Dom.show(r.getNode())); } catch (SAXException e) { return "refused"; } });
            o.t("sax " + seed, () -> { try { Sax.Log l = new Sax.Log(); SAXResult r = new SAXResult(new org.xml.sax.ext.DefaultHandler2() {
                @Override public void startElement(String uri, String local, String name, org.xml.sax.Attributes a) { l.startElement(uri, local, name, new org.xml.sax.ext.Attributes2Impl(a)); }
                @Override public void endElement(String uri, String local, String name) { l.endElement(uri, local, name); }
                @Override public void characters(char[] c, int from, int n) { l.characters(c, from, n); }
                @Override public void processingInstruction(String target, String data) { l.processingInstruction(target, data); }
            }); maker().transform(new DOMSource(merged(s)), r); return l.toString().replaceAll("[{]http://www.w3.org/2000/xmlns/[}]\\S* xmlns[^,\\]]*(, )?", "").replace(", ]", "]"); } catch (SAXException e) { return "refused"; } });
        }
        String text = "<a b='1 &amp; &lt; &gt; &quot; &apos; &#10;&#9;'>x &amp; &lt; &gt; \" ' ]]&gt; \u00e9 \u20ac \ud83d\ude00<c/><!--note--><?go now?><![CDATA[<raw>&]]><d></d>\n</a>";
        o.t("from text", () -> write(new StreamSource(new StringReader(text))));
        o.t("from bytes", () -> write(new StreamSource(new ByteArrayInputStream(text.getBytes("UTF-8")))));
        o.t("from sax", () -> write(new SAXSource(Sax.reader(true, false), new InputSource(new StringReader(text)))));
        o.t("from a tree", () -> write(tree(text)));
        o.t("no declaration", () -> write(tree(text), OutputKeys.OMIT_XML_DECLARATION, "yes"));
        o.t("text only", () -> write(tree(text), OutputKeys.METHOD, "text"));
        for (String e : new String[] { "UTF-8", "ISO-8859-1", "US-ASCII", "UTF-16" }) o.t("bytes in " + e, () -> { ByteArrayOutputStream b = new ByteArrayOutputStream(); maker(OutputKeys.ENCODING, e).transform(tree(text), new StreamResult(b)); return tidy(b.toString(e)); });
        o.t("sections", () -> write(tree("<a><b>1&lt;2</b><c>3&lt;4</c><b>]]&gt;</b></a>"), OutputKeys.CDATA_SECTION_ELEMENTS, "b"));
        o.t("an address of the type", () -> write(tree("<a/>"), OutputKeys.DOCTYPE_SYSTEM, "http://h/a.dtd", OutputKeys.DOCTYPE_PUBLIC, "-//A//B").replace("\n", ""));
        o.t("on its own", () -> { StringWriter w = new StringWriter(); maker(OutputKeys.STANDALONE, "yes").transform(new StreamSource(new StringReader("<a/>")), new StreamResult(w)); return w.toString().trim(); });
        o.t("indented", () -> write(tree("<a><b><c>text</c><d/></b><e x='1'/></a>"), OutputKeys.INDENT, "yes", OutputKeys.OMIT_XML_DECLARATION, "yes", "{http://xml.apache.org/xslt}indent-amount", "2").trim());
        o.t("indented with text between", () -> write(tree("<a>one<b/>two</a>"), OutputKeys.INDENT, "yes", OutputKeys.OMIT_XML_DECLARATION, "yes", "{http://xml.apache.org/xslt}indent-amount", "4").replaceAll("\\s+", " ").trim().replace("> ", ">").replace(" <", "<"));
        o.t("a part of a tree", () -> { Document d = parse("<a xmlns:p='u' xmlns='v'><p:b p:c='1'><d/></p:b></a>"); return write(new DOMSource(d.getDocumentElement().getFirstChild()), OutputKeys.OMIT_XML_DECLARATION, "yes").replaceAll(" xmlns(:p)?=\"[uv]\"", ""); });
        o.t("into a tree", () -> { Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument(); Element root = d.createElement("root"); d.appendChild(root); maker().transform(new StreamSource(new StringReader("<x y='1'>z</x>")), new DOMResult(root)); return Dom.show(d).replace("{null}null:x", "").replace("{null}null:y", "{null}null:null"); });
        o.t("a document made by hand", () -> { Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument(); Element r = d.createElement("r"); d.appendChild(r); r.setAttribute("q", "\"<\n"); Element n = d.createElementNS("urn:n", "n:k"); n.setAttributeNS("http://www.w3.org/2000/xmlns/", "xmlns:n", "urn:n"); r.appendChild(n); r.appendChild(d.createTextNode("t\r\n")); return write(new DOMSource(d)); });
        o.t("into a file", () -> { File f = File.createTempFile("transform", ".xml"); try { maker().transform(tree("<a>\u00e9</a>"), new StreamResult(f)); return write(new StreamSource(f)); } finally { f.delete(); } });
        o.t("an empty source", () -> { DOMResult r = new DOMResult(); maker().transform(new DOMSource(), r); return Dom.show(r.getNode()); });
        o.t("a broken source", () -> { try { return write(new StreamSource(new StringReader("<a><b></a>"))); } catch (TransformerException e) { return "refused"; } });
        o.t("a handler", () -> {
            SAXTransformerFactory f = (SAXTransformerFactory) TransformerFactory.newInstance();
            TransformerHandler h = f.newTransformerHandler();
            StringWriter w = new StringWriter();
            h.getTransformer().setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            h.setResult(new StreamResult(w));
            h.startDocument();
            AttributesImpl a = new AttributesImpl();
            a.addAttribute("", "k", "k", "CDATA", "v&");
            h.startElement("", "a", "a", a);
            h.characters("<x>".toCharArray(), 0, 3);
            h.startElement("", "b", "b", new AttributesImpl());
            h.endElement("", "b", "b");
            h.endElement("", "a", "a");
            h.endDocument();
            return w;
        });
        o.t("properties", () -> { Transformer t = maker(OutputKeys.INDENT, "yes"); Properties p = t.getOutputProperties(); return p.getProperty("indent") + p.getProperty("method") + p.getProperty("encoding") + t.getOutputProperty("version") + t.getOutputProperty("omit-xml-declaration"); });
        o.e("no such property", () -> maker("nonsense", "1"));
        o.t("parameters", () -> { Transformer t = maker(); t.setParameter("p", 1); Object v = t.getParameter("p"); t.clearParameters(); return v + " " + t.getParameter("p"); });
        o.t("features", () -> { TransformerFactory f = TransformerFactory.newInstance(); return "" + f.getFeature(DOMSource.FEATURE) + f.getFeature(DOMResult.FEATURE) + f.getFeature(SAXSource.FEATURE) + f.getFeature(SAXResult.FEATURE) + f.getFeature(StreamSource.FEATURE) + f.getFeature(StreamResult.FEATURE) + f.getFeature(SAXTransformerFactory.FEATURE) + f.getFeature("http://example.com/none"); });
        o.t("results", () -> { Result r = new StreamResult(new File("/a b/c.xml")); Source s = new StreamSource(new File("/a b/c.xml")); return r.getSystemId() + " " + s.getSystemId(); });
    }
}
