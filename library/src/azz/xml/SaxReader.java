package azz.xml;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DeclHandler;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.ext.Locator2;
import org.xml.sax.helpers.DefaultHandler;
import org.xmlpull.v1.XmlPullParserException;

/** Tells handlers what is in a document. It has the features and the words of Android's reader, and refuses what the specification calls not well formed. */
public final class SaxReader implements XMLReader {
    private static final String FEATURE = "http://xml.org/sax/features/", PROPERTY = "http://xml.org/sax/properties/";
    private static final DefaultHandler NOBODY = new DefaultHandler();
    private ContentHandler content;
    private DTDHandler dtd;
    private EntityResolver resolver;
    private ErrorHandler errors;
    private LexicalHandler lexical;
    private DeclHandler decl;
    private boolean namespaces = true, prefixes;

    @Override public boolean getFeature(String name) throws SAXNotRecognizedException {
        if (name.startsWith(FEATURE)) switch (name.substring(FEATURE.length())) {
            case "namespaces": return namespaces;
            case "namespace-prefixes": return prefixes;
            case "string-interning": return true;
            case "validation": case "external-general-entities": case "external-parameter-entities": return false;
            default:
        }
        throw new SAXNotRecognizedException(name);
    }
    @Override public void setFeature(String name, boolean value) throws SAXNotRecognizedException, SAXNotSupportedException {
        if (name.equals(FEATURE + "namespaces")) namespaces = value;
        else if (name.equals(FEATURE + "namespace-prefixes")) prefixes = value;
        else if (getFeature(name) != value) throw new SAXNotSupportedException((value ? "Cannot enable " : "Cannot disable ") + name);
    }
    @Override public Object getProperty(String name) throws SAXNotRecognizedException {
        if (name.equals(PROPERTY + "lexical-handler")) return lexical;
        if (name.equals(PROPERTY + "declaration-handler")) return decl;
        throw new SAXNotRecognizedException(name);
    }
    @Override public void setProperty(String name, Object value) throws SAXNotRecognizedException, SAXNotSupportedException {
        getProperty(name);
        boolean l = name.endsWith("lexical-handler");
        if (value != null && !(l ? value instanceof LexicalHandler : value instanceof DeclHandler)) throw new SAXNotSupportedException("value doesn't implement org.xml.sax.ext." + (l ? "LexicalHandler" : "DeclHandler"));
        if (l) lexical = (LexicalHandler) value; else decl = (DeclHandler) value;
    }
    @Override public void setEntityResolver(EntityResolver resolver) { this.resolver = resolver; }
    @Override public EntityResolver getEntityResolver() { return resolver; }
    @Override public void setDTDHandler(DTDHandler handler) { dtd = handler; }
    @Override public DTDHandler getDTDHandler() { return dtd; }
    @Override public void setContentHandler(ContentHandler handler) { content = handler; }
    @Override public ContentHandler getContentHandler() { return content; }
    @Override public void setErrorHandler(ErrorHandler handler) { errors = handler; }
    @Override public ErrorHandler getErrorHandler() { return errors; }

    /** Android's SAX refuses bytes that are not text, and its DocumentBuilder does not. */
    boolean exact = true;

    @Override public void parse(String systemId) throws IOException, SAXException { parse(new InputSource(systemId)); }
    @Override public void parse(InputSource input) throws IOException, SAXException {
        PullParser p = new PullParser();
        Place place = new Place(p, input.getPublicId(), input.getSystemId());
        p.strict = p.docdecl = true;
        p.exact = exact;
        p.namespaces = namespaces;
        p.keepDeclarations = prefixes;
        try {
            Input.open(p, input);
            run(p, place);
        } catch (XmlPullParserException e) {
            if (e.getDetail() instanceof SAXException) throw (SAXException) e.getDetail();
            if (e.getDetail() instanceof IOException) throw (IOException) e.getDetail();
            throw refuse(p, place, errors);
        } catch (CharacterCodingException e) {
            p.kind = PullParser.TOKEN;
            throw refuse(p, place, errors);
        } finally { p.close(); }
    }
    /** The exception for the mistake that the parser found; the app's handler hears of it first. */
    static SAXParseException refuse(PullParser p, Place place, ErrorHandler errors) throws SAXException {
        SAXParseException e = new SAXParseException("At line " + place.getLineNumber() + ", column " + (place.getColumnNumber() - 1) + ": " + PullParser.KINDS[p.kind], place);
        if (errors != null) errors.fatalError(e);
        return e;
    }

    private void run(PullParser p, Place place) throws IOException, SAXException, XmlPullParserException {
        ContentHandler c = content != null ? content : NOBODY;
        LexicalHandler l = lexical;
        c.setDocumentLocator(place);
        c.startDocument();
        Atts atts = new Atts(p);
        char[] text = new char[256];
        for (;;) {
            int t = p.step();
            switch (t) {
                case PullParser.START_TAG:
                    if (namespaces) for (int i = p.getNamespaceCount(p.depth - 1), n = p.getNamespaceCount(p.depth); i < n; i++) c.startPrefixMapping(prefix(p, i), p.getNamespaceUri(i));
                    if (namespaces) c.startElement(p.namespace, p.name, p.full(), atts); else c.startElement("", "", p.name, atts);
                    break;
                case PullParser.END_TAG:
                    if (namespaces) c.endElement(p.namespace, p.name, p.full()); else c.endElement("", "", p.name);
                    if (namespaces) for (int i = p.getNamespaceCount(p.depth - 1), n = p.getNamespaceCount(p.depth); i < n; i++) c.endPrefixMapping(prefix(p, i));
                    break;
                case PullParser.TEXT: case PullParser.CDSECT:
                    int left = 0;
                    if (t == PullParser.CDSECT) { left = p.cdata(); if (l != null) l.startCDATA(); }
                    while (true) {
                        int n = t == PullParser.CDSECT ? Math.min(left, 8192) : p.text(true);
                        if (n == 0) break;
                        // Some handlers do not look at the start, for it is always 0 on Android.
                        if (n > text.length) text = new char[Math.max(n, text.length * 2)];
                        System.arraycopy(p.b, p.pos, text, 0, n);
                        p.pos += n;
                        left -= n;
                        c.characters(text, 0, n);
                        if (t == PullParser.TEXT) break;
                    }
                    if (t == PullParser.CDSECT) { p.pos += 3; if (l != null) l.endCDATA(); }
                    break;
                case PullParser.ENTITY_REF:
                    PullParser.Frame outer = p.frame;
                    String s = p.reference(false);
                    if (s == null) {
                        Dtd.Entity e = p.dtd.general.get(p.name);
                        InputSource in = e == null || resolver == null ? null : resolver.resolveEntity(e.publicId, e.systemId);
                        if (in == null) { c.skippedEntity(p.name); break; }
                        Input.load(p, e, in);
                        p.enter(e);
                    }
                    if (p.frame != outer) { if (l != null) l.startEntity(p.name); }
                    else if (!s.isEmpty()) c.characters(s.toCharArray(), 0, s.length());
                    break;
                case PullParser.ENTITY_END:
                    String name = p.frame.entity.name;
                    p.leave();
                    if (l != null) l.endEntity(name);
                    break;
                case PullParser.COMMENT: if (l != null) l.comment(p.text.toCharArray(), 0, p.text.length()); break;
                case PullParser.PROCESSING_INSTRUCTION: c.processingInstruction(p.name, p.text); break;
                case PullParser.DOCDECL: p.doctype(l, decl, dtd, c); break;
                case PullParser.END_DOCUMENT: c.endDocument(); return;
                default:
            }
        }
    }
    private static String prefix(PullParser p, int i) { String s = p.getNamespacePrefix(i); return s == null ? "" : s; }

    static final class Place implements Locator2 {
        private final PullParser p;
        private final String publicId, systemId;
        Place(PullParser p, String publicId, String systemId) { this.p = p; this.publicId = publicId; this.systemId = systemId; }
        PullParser parser() { return p; }
        @Override public String getPublicId() { return publicId; }
        @Override public String getSystemId() { return systemId; }
        @Override public int getLineNumber() { return p.getLineNumber(); }
        @Override public int getColumnNumber() { return p.getColumnNumber(); }
        @Override public String getXMLVersion() { return p.version == null ? "1.0" : p.version; }
        @Override public String getEncoding() { return p.encoding; }
    }

    /** The attributes of the element that the parser is at. */
    private static final class Atts implements Attributes2 {
        private final PullParser p;
        Atts(PullParser p) { this.p = p; }
        private String get(int i, int what) { return i < 0 || i >= p.attributes ? null : p.att[i * 6 + what]; }
        @Override public int getLength() { return Math.max(0, p.attributes); }
        /** SAX gives the declarations of namespaces no name of their own, only a qualified one. */
        private String unlessDeclaration(int i, int what) { return PullParser.XMLNS.equals(get(i, 0)) ? "" : get(i, what); }
        @Override public String getURI(int i) { return unlessDeclaration(i, 0); }
        @Override public String getLocalName(int i) { return unlessDeclaration(i, 2); }
        @Override public String getQName(int i) { return get(i, 4); }
        @Override public String getValue(int i) { return get(i, 3); }
        @Override public String getType(int i) { String t = get(i, 5); return t != null || i < 0 || i >= p.attributes ? t : "CDATA"; }
        @Override public int getIndex(String uri, String local) {
            for (int i = 0; i < p.attributes * 6; i += 6) if (p.att[i + 2].equals(local) && p.att[i].equals(uri)) return i / 6;
            return -1;
        }
        @Override public int getIndex(String qName) {
            for (int i = 0; i < p.attributes * 6; i += 6) if (p.att[i + 4].equals(qName)) return i / 6;
            return -1;
        }
        @Override public String getType(String uri, String local) { return getType(getIndex(uri, local)); }
        @Override public String getType(String qName) { return getType(getIndex(qName)); }
        @Override public String getValue(String uri, String local) { return getValue(getIndex(uri, local)); }
        @Override public String getValue(String qName) { return getValue(getIndex(qName)); }
        private int there(int i) { if (i < 0 || i >= p.attributes) throw new ArrayIndexOutOfBoundsException(i); return i; }
        private int there(int i, String name) { if (i < 0) throw new IllegalArgumentException("No such attribute: " + name); return i; }
        @Override public boolean isDeclared(int i) { return p.att[there(i) * 6 + 5] != null; }
        @Override public boolean isDeclared(String qName) { return isDeclared(there(getIndex(qName), qName)); }
        @Override public boolean isDeclared(String uri, String local) { return isDeclared(there(getIndex(uri, local), local)); }
        @Override public boolean isSpecified(int i) { return there(i) < p.given; }
        @Override public boolean isSpecified(String qName) { return isSpecified(there(getIndex(qName), qName)); }
        @Override public boolean isSpecified(String uri, String local) { return isSpecified(there(getIndex(uri, local), local)); }
    }
}
