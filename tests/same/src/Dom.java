package same;

import java.io.ByteArrayInputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.CharacterData;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.Text;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/** Documents as trees. */
public class Dom {
    static final ErrorHandler QUIET = new ErrorHandler() {
        @Override public void warning(SAXParseException e) {}
        @Override public void error(SAXParseException e) {}
        @Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
    };
    static DocumentBuilder builder(boolean ns, boolean comments, boolean coalescing) throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(ns);
        f.setIgnoringComments(!comments);
        f.setCoalescing(coalescing);
        try { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false); } catch (Exception e) { /* only the JDK knows it */ }
        DocumentBuilder b = f.newDocumentBuilder();
        b.setErrorHandler(QUIET);
        b.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
        return b;
    }
    static Document parse(String s) throws Exception { return builder(true, true, false).parse(new InputSource(new StringReader(s))); }

    /** Everything that a node says about itself, and its children. */
    static void show(Node n, StringBuilder b) {
        b.append('(').append(n.getNodeType()).append(' ').append(n.getNodeName());
        if (n.getNodeValue() != null) b.append(" '").append(n.getNodeValue()).append('\'');
        if (n.getLocalName() != null) b.append(" {").append(n.getNamespaceURI()).append('}').append(n.getPrefix()).append(':').append(n.getLocalName());
        NamedNodeMap a = n.getAttributes();
        if (a != null) {
            List<String> all = new ArrayList<>();
            for (int i = 0; i < a.getLength(); i++) {
                Attr x = (Attr) a.item(i);
                all.add(" " + x.getName() + "='" + (x.getSpecified() ? x.getValue() : x.getValue().trim()) + "' {" + x.getNamespaceURI() + "}" + x.getPrefix() + ":" + x.getLocalName() + x.getSpecified() + (x.getOwnerElement() == n) + x.isId());
            }
            Collections.sort(all);
            for (String s : all) b.append(s);
        }
        if (n instanceof DocumentType) {
            DocumentType t = (DocumentType) n;
            b.append(' ').append(t.getName()).append(' ').append(t.getPublicId()).append(' ').append(Sax.last(t.getSystemId())).append(' ').append(t.getNotations().getLength());
        } else for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) {
            // An entity that nobody declared leaves nothing behind in the JDK.
            if (k.getNodeType() != Node.ENTITY_REFERENCE_NODE) show(k, b);
            if (k.getParentNode() != n || k.getNextSibling() != null && k.getNextSibling().getPreviousSibling() != k) b.append(" WRONG LINK");
        }
        b.append(')');
    }
    static String show(Node n) { StringBuilder b = new StringBuilder(); show(n, b); return b.toString(); }
    static String code(DOMException e) { return "code " + e.code; }

    static void all(Node n, List<Node> to) { to.add(n); for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) all(k, to); }

    /** One change somewhere, and what came of it. */
    static String change(Random r, Document d, Document other, List<Node> loose) {
        List<Node> in = new ArrayList<>();
        all(d, in);
        in.removeIf(n -> n instanceof DocumentType);
        in.addAll(loose);
        Node a = in.get(r.nextInt(in.size())), b = in.get(r.nextInt(in.size()));
        String name = new String[] { "a", "b", "p:c", "1x", "xml:d", "xmlns:q", "xmlns", "q:" }[r.nextInt(8)], uri = new String[] { "u", "v", null, "", "http://www.w3.org/2000/xmlns/", "http://www.w3.org/XML/1998/namespace" }[r.nextInt(6)];
        int kind = r.nextInt(24);
        String s = kind + " ";
        // The JDK never comes back from putting a fragment into itself.
        if (kind < 4 && b instanceof DocumentFragment) for (Node up = a; up != null; up = up.getParentNode()) if (up == b) return s;
        try {
            switch (kind) {
                case 0: case 1: a.appendChild(b); return s + "done";
                case 2: if (b == a.getFirstChild()) return s; a.insertBefore(b, a.getFirstChild()); return s + "done";
                case 3: if (a instanceof Document) return s; Node old = a.getLastChild(); if (old == null) return s; Node gone = a.replaceChild(b, old); loose.add(gone); return s + (gone == old);
                case 4: if (b.getParentNode() == null) return s; loose.add(b.getParentNode().removeChild(b)); return s + "done";
                case 5: case 6: Node c = b.cloneNode(kind == 5); if (!(c instanceof Document)) loose.add(c); return s + show(c);
                case 7: Element e = d.createElementNS(uri, name); loose.add(e); return s + show(e);
                case 8: loose.add(d.createElement(name)); return s + "done";
                case 9: loose.add(r.nextBoolean() ? d.createTextNode(name) : d.createComment(name)); return s;
                case 10: loose.add(d.createCDATASection(name)); return s;
                case 11: DocumentFragment f = d.createDocumentFragment(); f.appendChild(d.createTextNode(name)); f.appendChild(d.createElement("in")); loose.add(f); return s;
                case 12: case 13: if (a instanceof Element) ((Element) a).setAttributeNS(uri, name, "" + r.nextInt(9)); return s + "done";
                case 14: if (a instanceof Element) ((Element) a).setAttribute(name, "" + r.nextInt(9)); return s + "done";
                case 15: if (a instanceof Element) { ((Element) a).removeAttribute(name); ((Element) a).removeAttributeNS(uri, "c"); } return s + "done";
                case 16: a.normalize(); return s + "done";
                case 17: if (a.getNodeType() == Node.DOCUMENT_NODE) return s; a.setTextContent(name); return s + a.getTextContent();
                case 18: return s + a.getTextContent() + "|" + a.isEqualNode(b) + a.isSameNode(b) + a.hasChildNodes() + a.hasAttributes();
                case 19: if (a instanceof Text) { int n = r.nextInt(4); Text t = ((Text) a).splitText(n); return s + t.getData() + "|" + ((Text) a).getData(); } return s;
                case 20: if (a instanceof CharacterData) { CharacterData t = (CharacterData) a; t.insertData(r.nextInt(3), "x"); t.replaceData(r.nextInt(3), r.nextInt(3), "yz"); t.deleteData(r.nextInt(5), 1); return s + t.getData() + t.getLength() + t.substringData(0, 100); } return s;
                case 21: return s + a.lookupNamespaceURI(new String[] { null, "p", "xml", "q", "soap" }[r.nextInt(5)]) + a.lookupPrefix(uri) + (a.getParentNode() == null || a.compareDocumentPosition(a.getParentNode()) == (Node.DOCUMENT_POSITION_CONTAINS | Node.DOCUMENT_POSITION_PRECEDING));
                case 22: Node got = other.importNode(b, r.nextBoolean()); return s + show(got) + (got.getOwnerDocument() == other);
                default: if (a instanceof Element) { Element x = (Element) a; NodeList l = x.getElementsByTagName(r.nextBoolean() ? "*" : "a"), m = x.getElementsByTagNameNS("*", "a"); return s + l.getLength() + " " + m.getLength() + " " + (l.getLength() == 0 ? null : l.item(l.getLength() - 1).getNodeName()); } return s;
            }
        } catch (DOMException e) { return s + code(e); } catch (RuntimeException e) { return s + e; }
    }

    static void run(Out o) throws Exception {
        for (int seed = 0; seed < 1200; seed++) {
            String s = new RandomXml(seed).doc();
            boolean ns = seed % 4 != 0, comments = seed % 5 != 0, coalescing = seed % 3 == 0;
            o.t("random " + seed, () -> { try { Document d = builder(ns, comments, coalescing).parse(new InputSource(new StringReader(s))); return show(d) + d.getXmlVersion() + d.getXmlStandalone(); } catch (SAXException e) { return "refused"; } });
        }
        for (int seed = 0; seed < 250; seed++) {
            Random r = new Random(seed);
            Document d = parse("<!--0--><p:a xmlns:p='u' x='1' p:y='2'>one<b>two<a/></b><![CDATA[three]]><c xmlns='v'><a>four</a></c><?five six?>seven</p:a>"), other = parse("<other/>");
            List<Node> loose = new ArrayList<>();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 40; i++) b.append(change(r, d, other, loose)).append("; ");
            o.p("changes " + seed, b);
            o.p("after " + seed, show(d));
        }

        String feed = "<?xml version='1.0' encoding='UTF-8'?>\n<!DOCTYPE rss [<!ENTITY who 'me'><!ATTLIST item id ID #IMPLIED kind CDATA 'plain'>]>\n<rss version='2.0'>\n  <channel>\n    <title>News &amp; more by &who;</title>\n    <item id='i1'><title><![CDATA[<b>One</b>]]></title></item>\n    <item id='i2' kind='odd'><title>Two</title></item>\n  </channel>\n</rss>\n";
        Document d = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new ByteArrayInputStream(feed.getBytes("UTF-8")));
        o.t("titles", () -> { StringBuilder b = new StringBuilder(); NodeList l = d.getElementsByTagName("title"); for (int i = 0; i < l.getLength(); i++) b.append(l.item(i).getTextContent()).append('|'); return b; });
        o.t("by id", () -> d.getElementById("i2").getAttribute("kind") + d.getElementById("i1").getAttribute("kind") + d.getElementById("none"));
        o.t("missing", () -> "[" + d.getDocumentElement().getAttribute("nothing") + "]" + d.getDocumentElement().getAttributeNode("nothing") + d.getElementsByTagName("nothing").getLength() + d.getElementsByTagName("title").item(9));
        o.t("the document", () -> d.getXmlEncoding() + d.getInputEncoding() + d.getXmlVersion() + d.getXmlStandalone() + d.getDocumentElement().getTagName() + d.getDoctype().getName() + d.getOwnerDocument() + d.getDocumentURI() + d.getParentNode());
        o.t("words", () -> d + " " + d.getDocumentElement() + " " + d.getDocumentElement().getAttributeNode("version") + " " + d.getElementsByTagName("title").item(2).getFirstChild());
        o.t("a list that lives", () -> { NodeList l = d.getElementsByTagName("item"), k = d.getDocumentElement().getChildNodes(); int n = l.getLength(), m = k.getLength(); d.getDocumentElement().appendChild(d.createElement("item")); return n + " " + l.getLength() + " " + m + " " + k.getLength(); });
        o.t("a new document", () -> {
            Document n = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            Element root = n.createElement("root");
            n.appendChild(root);
            root.setAttribute("b", "2");
            root.setAttribute("a", "<&>");
            root.appendChild(n.createTextNode("text")).setNodeValue("other");
            root.appendChild(n.createProcessingInstruction("p", "i"));
            Attr a = n.createAttribute("c");
            a.setValue("3");
            return show(n) + root.setAttributeNode(a) + root.getAttributeNode("c").getOwnerElement().getTagName() + root.removeAttributeNode(a).getValue() + a.getOwnerElement();
        });
        o.t("two roots", () -> { try { Document n = parse("<a/>"); n.getDocumentElement(); n.appendChild(n.createElement("b")); return "went"; } catch (DOMException e) { return code(e); } });
        o.t("of another document", () -> { try { parse("<a/>").getDocumentElement().appendChild(parse("<b/>").getDocumentElement()); return "went"; } catch (DOMException e) { return code(e); } });
        o.t("adopted", () -> { Document x = parse("<a><b c='1'/></a>"), y = parse("<z/>"); Node b = x.getElementsByTagName("b").item(0); y.getDocumentElement().appendChild(y.adoptNode(b)); return show(x) + show(y) + (b.getOwnerDocument() == y); });
        o.t("renamed", () -> { Document x = parse("<a><b c='1'/></a>"); Node b = x.renameNode(x.getElementsByTagName("b").item(0), "u", "p:d"); x.renameNode(b.getAttributes().item(0), "v", "q:e"); return show(x); });
        o.t("an attribute in use", () -> { try { Document x = parse("<a c='1'><b/></a>"); ((Element) x.getDocumentElement().getFirstChild()).setAttributeNode(x.getDocumentElement().getAttributeNode("c")); return "went"; } catch (DOMException e) { return code(e); } });
        o.t("order", () -> { Document x = parse("<a><b/><c><d/></c></a>"); Node b = x.getElementsByTagName("b").item(0), n = x.getElementsByTagName("d").item(0); return b.compareDocumentPosition(n) + " " + n.compareDocumentPosition(b) + " " + n.compareDocumentPosition(x) + " " + x.compareDocumentPosition(n) + " " + n.compareDocumentPosition(n); });
        o.t("the maker", () -> {
            DOMImplementation i = builder(true, true, false).getDOMImplementation();
            Document n = i.createDocument("u", "p:r", i.createDocumentType("p:r", "P", "S"));
            return show(n) + i.hasFeature("XML", "1.0") + i.hasFeature("Core", "2.0") + i.hasFeature("Nothing", "1.0") + show(i.createDocument(null, null, null));
        });
        o.t("whole text", () -> { Document x = parse("<a>1<![CDATA[2]]>3<b/>4</a>"); Text t = (Text) x.getDocumentElement().getFirstChild(); return t.getWholeText() + t.isElementContentWhitespace() + ((CDATASection) t.getNextSibling()).getData(); });
        o.t("data of the app", () -> { Document x = parse("<a/>"); Node n = x.getDocumentElement(); return "" + n.setUserData("k", "v", null) + n.getUserData("k") + n.setUserData("k", null, null) + n.getUserData("k"); });
        o.t("refused", () -> { try { builder(true, true, false).parse(new InputSource(new StringReader("<a>\n<b></a>"))); return "went"; } catch (SAXParseException e) { return e.getLineNumber() + " " + e.getSystemId(); } });
        o.e("nothing to read", () -> builder(true, true, false).parse((java.io.InputStream) null));
        o.e("no such file", () -> builder(true, true, false).parse(new java.io.File("/nowhere/at/all.xml")));
        o.e("no such feature", () -> { DocumentBuilderFactory.newInstance().setFeature("http://example.com/none", true); return 0; });
        o.t("the factory", () -> { DocumentBuilderFactory f = DocumentBuilderFactory.newInstance(); return "" + f.isNamespaceAware() + f.isValidating() + f.isCoalescing() + f.isIgnoringComments() + f.isExpandEntityReferences() + f.isIgnoringElementContentWhitespace() + f.newDocumentBuilder().isNamespaceAware(); });
    }
}
