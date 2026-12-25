package azz.xml;

import java.io.Closeable;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMResult;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.sax.*;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;
import org.w3c.dom.*;
import org.xml.sax.*;
import org.xml.sax.ext.DefaultHandler2;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.helpers.AttributesImpl;

/** Makes transformers that write what they read: trees as text, text as trees and so on. Style sheets are not supported. */
public final class Transformers extends SAXTransformerFactory {
    private URIResolver resolver;
    private ErrorListener errors = new Complaints();
    private final Map<String, Object> attributes = new HashMap<>();
    private boolean safe;

    private static TransformerConfigurationException styles() { azz.Files.report("XSLT style sheets"); return new TransformerConfigurationException("XSLT style sheets are not supported"); }
    @Override public Transformer newTransformer() { Same s = new Same(); s.resolver = resolver; s.errors = errors; return s; }
    @Override public Transformer newTransformer(Source s) throws TransformerConfigurationException { throw styles(); }
    @Override public Templates newTemplates(Source s) throws TransformerConfigurationException { throw styles(); }
    @Override public Source getAssociatedStylesheet(Source s, String media, String title, String charset) throws TransformerConfigurationException { throw styles(); }
    @Override public TransformerHandler newTransformerHandler() { return new Pipe((Same) newTransformer()); }
    @Override public TransformerHandler newTransformerHandler(Source s) throws TransformerConfigurationException { throw styles(); }
    @Override public TransformerHandler newTransformerHandler(Templates t) throws TransformerConfigurationException { throw styles(); }
    @Override public TemplatesHandler newTemplatesHandler() throws TransformerConfigurationException { throw styles(); }
    @Override public XMLFilter newXMLFilter(Source s) throws TransformerConfigurationException { throw styles(); }
    @Override public XMLFilter newXMLFilter(Templates t) throws TransformerConfigurationException { throw styles(); }
    @Override public void setURIResolver(URIResolver r) { resolver = r; }
    @Override public URIResolver getURIResolver() { return resolver; }
    @Override public void setFeature(String name, boolean value) throws TransformerConfigurationException {
        if (name == null) throw new NullPointerException("name");
        // Nothing outside is ever fetched, so that is always so.
        if (name.equals("http://javax.xml.XMLConstants/feature/secure-processing")) safe = value; else throw new TransformerConfigurationException("Cannot set the feature " + name);
    }
    @Override public boolean getFeature(String name) {
        if (name == null) throw new NullPointerException("name");
        if (name.equals("http://javax.xml.XMLConstants/feature/secure-processing")) return safe;
        return name.equals(DOMResult.FEATURE) || name.equals(DOMSource.FEATURE) || name.equals(SAXResult.FEATURE) || name.equals(SAXSource.FEATURE) || name.equals(StreamResult.FEATURE) || name.equals(StreamSource.FEATURE) || name.equals(SAXTransformerFactory.FEATURE);
    }
    @Override public void setAttribute(String name, Object value) {
        if (!name.equals("indent-number") && !name.endsWith("accessExternalDTD") && !name.endsWith("accessExternalStylesheet")) throw new IllegalArgumentException("Not supported: " + name);
        attributes.put(name, value);
    }
    @Override public Object getAttribute(String name) { if (!attributes.containsKey(name)) throw new IllegalArgumentException("Not supported: " + name); return attributes.get(name); }
    @Override public void setErrorListener(ErrorListener e) { if (e == null) throw new IllegalArgumentException("ErrorListener"); errors = e; }
    @Override public ErrorListener getErrorListener() { return errors; }

    private static final class Complaints implements ErrorListener {
        @Override public void warning(TransformerException e) { System.err.println(e.getMessageAndLocation()); }
        @Override public void error(TransformerException e) throws TransformerException { throw e; }
        @Override public void fatalError(TransformerException e) throws TransformerException { throw e; }
    }

    /** Where the parts of a document go. */
    private static final class Target {
        DefaultHandler2 all;
        ContentHandler content;
        LexicalHandler lexical;
        Closeable close;
        DOMResult tree;
        Tree.Any top;
    }

    private static final class Same extends Transformer {
        private static final String[] KNOWN = {"method", "version", "encoding", "omit-xml-declaration", "standalone", "doctype-public", "doctype-system", "cdata-section-elements", "indent", "media-type"};
        URIResolver resolver;
        ErrorListener errors = new Complaints();
        private Properties p = defaults();
        private final Map<String, Object> parameters = new HashMap<>();

        /** What holds where the app has set nothing. */
        private static Properties defaults() {
            Properties d = new Properties();
            for (String[] s : new String[][] {{"method", "xml"}, {"version", "1.0"}, {"encoding", "UTF-8"}, {"indent", "no"}, {"omit-xml-declaration", "no"}, {"media-type", "text/xml"}}) d.setProperty(s[0], s[1]);
            return new Properties(d);
        }
        private static void known(String name) {
            if (name.startsWith("{")) return;
            for (String k : KNOWN) if (k.equals(name)) return;
            throw new IllegalArgumentException("output property not recognized: " + name);
        }
        @Override public void reset() { p = defaults(); parameters.clear(); resolver = null; errors = new Complaints(); }
        @Override public void setParameter(String name, Object value) { if (value == null) throw new IllegalArgumentException("value == null"); parameters.put(name, value); }
        @Override public Object getParameter(String name) { return parameters.get(name); }
        @Override public void clearParameters() { parameters.clear(); }
        @Override public void setURIResolver(URIResolver r) { resolver = r; }
        @Override public URIResolver getURIResolver() { return resolver; }
        @Override public void setOutputProperties(Properties from) {
            p = defaults();
            if (from != null) for (String name : from.stringPropertyNames()) setOutputProperty(name, from.getProperty(name));
        }
        @Override public Properties getOutputProperties() { Properties c = new Properties(defaults()); for (Object k : p.keySet()) c.setProperty((String) k, p.getProperty((String) k)); return c; }
        @Override public void setOutputProperty(String name, String value) { known(name); if (value == null) p.remove(name); else p.setProperty(name, value); }
        @Override public String getOutputProperty(String name) { known(name); return p.getProperty(name); }
        @Override public void setErrorListener(ErrorListener e) { if (e == null) throw new IllegalArgumentException("ErrorListener"); errors = e; }
        @Override public ErrorListener getErrorListener() { return errors; }

        Target target(Result result) throws TransformerException {
            Target t = new Target();
            if (result instanceof SAXResult) {
                SAXResult s = (SAXResult) result;
                t.content = s.getHandler();
                t.lexical = s.getLexicalHandler() != null ? s.getLexicalHandler() : t.content instanceof LexicalHandler ? (LexicalHandler) t.content : null;
                if (t.content == null) throw new TransformerException("The SAXResult has no handler");
                return t;
            }
            if (result instanceof DOMResult) {
                t.tree = (DOMResult) result;
                Node n = t.tree.getNode();
                if (n != null && !(n instanceof Tree.Any)) throw new TransformerException("The node of the DOMResult is of another kind of tree");
                t.top = n == null ? new Tree.Doc() : (Tree.Any) n;
                t.all = new Builder(t.top, t.tree.getNextSibling());
            } else if (result instanceof StreamResult) {
                StreamResult s = (StreamResult) result;
                Writer w = s.getWriter();
                try {
                    if (w == null) {
                        OutputStream o = s.getOutputStream();
                        if (o == null) {
                            if (s.getSystemId() == null) throw new TransformerException("No output specified");
                            String path = Input.path(s.getSystemId());
                            t.close = o = new FileOutputStream(path == null ? s.getSystemId() : path);
                        }
                        w = new OutputStreamWriter(o, p.getProperty("encoding"));
                    }
                    t.all = new Markup(w, p);
                } catch (IOException | IllegalArgumentException e) { if (t.close != null) try { t.close.close(); } catch (IOException x) { e.addSuppressed(x); } throw new TransformerException(e); }
            } else throw new TransformerException("Can't transform to result of type " + (result == null ? null : result.getClass().getName()));
            t.content = t.all;
            t.lexical = t.all;
            return t;
        }
        @Override public void transform(Source source, Result result) throws TransformerException {
            Target t = target(result);
            try {
                try {
                    if (source instanceof DOMSource) { Node n = ((DOMSource) source).getNode(); new Walk(t).document(n == null ? new Tree.Doc() : n); }
                    else {
                        InputSource in = source instanceof SAXSource || source instanceof StreamSource ? SAXSource.sourceToInputSource(source) : null;
                        if (in == null) throw new TransformerException("Can't transform a Source of type " + (source == null ? null : source.getClass().getName()));
                        XMLReader r = source instanceof SAXSource ? ((SAXSource) source).getXMLReader() : null;
                        if (r == null) r = new SaxReader();
                        r.setContentHandler(t.content);
                        if (t.lexical != null) try { r.setProperty("http://xml.org/sax/properties/lexical-handler", t.lexical); } catch (SAXException e) { }
                        r.parse(in);
                    }
                    if (t.tree != null) t.tree.setNode(t.top);
                } finally { if (t.close != null) t.close.close(); }
            } catch (SAXException e) {
                TransformerException x = new TransformerException(e.getException() instanceof IOException ? e.getException() : e);
                errors.fatalError(x);
                throw x;
            } catch (IOException e) { throw new TransformerException(e); }
        }
    }

    /** Tells what is in a tree, as a reader tells what is in a text. */
    private static final class Walk {
        private final Target t;
        Walk(Target t) { this.t = t; }
        void document(Node n) throws SAXException {
            if (t.all instanceof Markup && n instanceof Document) ((Markup) t.all).head(((Document) n).getXmlVersion(), null);
            t.content.startDocument();
            node(n);
            t.content.endDocument();
        }
        private void kids(Node n) throws SAXException { for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) node(k); }
        private void node(Node n) throws SAXException {
            char[] c;
            switch (n.getNodeType()) {
                case Node.ELEMENT_NODE: element((Element) n); break;
                case Node.TEXT_NODE: c = n.getNodeValue().toCharArray(); t.content.characters(c, 0, c.length); break;
                case Node.CDATA_SECTION_NODE: c = n.getNodeValue().toCharArray(); if (t.lexical != null) t.lexical.startCDATA(); t.content.characters(c, 0, c.length); if (t.lexical != null) t.lexical.endCDATA(); break;
                case Node.COMMENT_NODE: c = n.getNodeValue().toCharArray(); if (t.lexical != null) t.lexical.comment(c, 0, c.length); break;
                case Node.PROCESSING_INSTRUCTION_NODE: t.content.processingInstruction(n.getNodeName(), n.getNodeValue()); break;
                case Node.ENTITY_REFERENCE_NODE: if (n.hasChildNodes()) kids(n); else t.content.skippedEntity(n.getNodeName()); break;
                case Node.DOCUMENT_TYPE_NODE: DocumentType d = (DocumentType) n; if (t.lexical != null) { t.lexical.startDTD(d.getName(), d.getPublicId(), d.getSystemId()); t.lexical.endDTD(); } break;
                case Node.DOCUMENT_NODE: case Node.DOCUMENT_FRAGMENT_NODE: kids(n); break;
                default: throw new SAXException("Cannot write a node of the type " + n.getNodeType());
            }
        }
        /** Prefixes and namespaces that hold, in turns; the last ones count. */
        private final java.util.ArrayList<String> bound = new java.util.ArrayList<>(java.util.Arrays.asList("", "", "xml", Tree.XML));
        private String bound(String prefix) { for (int i = bound.size() - 2; i >= 0; i -= 2) if (bound.get(i).equals(prefix)) return bound.get(i + 1); return null; }
        private void bind(String prefix, String ns, boolean say, AttributesImpl a) throws SAXException {
            bound.add(prefix); bound.add(ns);
            t.content.startPrefixMapping(prefix, ns);
            if (say) a.addAttribute(Tree.XMLNS, prefix.isEmpty() ? "xmlns" : prefix, prefix.isEmpty() ? "xmlns" : "xmlns:" + prefix, "CDATA", ns);
        }
        private void element(Element e) throws SAXException {
            int had = bound.size();
            AttributesImpl a = new AttributesImpl();
            NamedNodeMap m = e.getAttributes();
            for (int i = 0; i < m.getLength(); i++) {
                Attr x = (Attr) m.item(i);
                String q = x.getName();
                if (q.equals("xmlns") || q.startsWith("xmlns:")) bind(q.equals("xmlns") ? "" : q.substring(6), x.getValue(), true, a);
            }
            // Those that nobody has declared.
            if (e.getLocalName() != null) need(e.getPrefix(), e.getNamespaceURI(), a);
            for (int i = 0; i < m.getLength(); i++) {
                Attr x = (Attr) m.item(i);
                String q = x.getName();
                if (q.equals("xmlns") || q.startsWith("xmlns:")) continue;
                if (x.getNamespaceURI() != null && x.getPrefix() != null) need(x.getPrefix(), x.getNamespaceURI(), a);
                a.addAttribute(x.getNamespaceURI() == null ? "" : x.getNamespaceURI(), x.getLocalName() == null ? "" : x.getLocalName(), q, x.isId() ? "ID" : "CDATA", x.getValue());
            }
            String ns = e.getNamespaceURI() == null ? "" : e.getNamespaceURI(), local = e.getLocalName() == null ? "" : e.getLocalName();
            t.content.startElement(ns, local, e.getTagName(), a);
            kids(e);
            t.content.endElement(ns, local, e.getTagName());
            while (bound.size() > had) { bound.remove(bound.size() - 1); t.content.endPrefixMapping(bound.remove(bound.size() - 1)); }
        }
        private void need(String prefix, String ns, AttributesImpl a) throws SAXException {
            prefix = prefix == null ? "" : prefix;
            ns = ns == null ? "" : ns;
            if (ns.equals(bound(prefix)) || prefix.isEmpty() && a.getIndex("xmlns") >= 0) return;
            bind(prefix, ns, true, a);
        }
    }

    /** A transformer that is told its document. */
    private static final class Pipe extends DefaultHandler2 implements TransformerHandler {
        private final Same transformer;
        private Target t;
        private String address;
        Pipe(Same s) { transformer = s; }
        @Override public void setResult(Result r) { if (r == null) throw new IllegalArgumentException("result == null"); try { t = transformer.target(r); } catch (TransformerException e) { throw new IllegalArgumentException(e.getMessage(), e); } }
        @Override public void setSystemId(String s) { address = s; }
        @Override public String getSystemId() { return address; }
        @Override public Transformer getTransformer() { return transformer; }
        @Override public void setDocumentLocator(Locator l) { if (t != null) t.content.setDocumentLocator(l); }
        @Override public void startDocument() throws SAXException { if (t == null) throw new SAXException("there is no result"); t.content.startDocument(); }
        @Override public void endDocument() throws SAXException { t.content.endDocument(); if (t.tree != null) t.tree.setNode(t.top); if (t.close != null) try { t.close.close(); } catch (IOException e) { throw new SAXException(e); } }
        @Override public void startPrefixMapping(String p, String ns) throws SAXException { t.content.startPrefixMapping(p, ns); }
        @Override public void endPrefixMapping(String p) throws SAXException { t.content.endPrefixMapping(p); }
        @Override public void startElement(String ns, String local, String full, Attributes a) throws SAXException { t.content.startElement(ns, local, full, a); }
        @Override public void endElement(String ns, String local, String full) throws SAXException { t.content.endElement(ns, local, full); }
        @Override public void characters(char[] c, int from, int n) throws SAXException { t.content.characters(c, from, n); }
        @Override public void ignorableWhitespace(char[] c, int from, int n) throws SAXException { t.content.ignorableWhitespace(c, from, n); }
        @Override public void processingInstruction(String target, String data) throws SAXException { t.content.processingInstruction(target, data); }
        @Override public void skippedEntity(String name) throws SAXException { t.content.skippedEntity(name); }
        @Override public void comment(char[] c, int from, int n) throws SAXException { if (t.lexical != null) t.lexical.comment(c, from, n); }
        @Override public void startCDATA() throws SAXException { if (t.lexical != null) t.lexical.startCDATA(); }
        @Override public void endCDATA() throws SAXException { if (t.lexical != null) t.lexical.endCDATA(); }
        @Override public void startDTD(String name, String publicId, String systemId) throws SAXException { if (t.lexical != null) t.lexical.startDTD(name, publicId, systemId); }
        @Override public void endDTD() throws SAXException { if (t.lexical != null) t.lexical.endDTD(); }
    }
}
