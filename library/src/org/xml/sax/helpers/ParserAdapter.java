package org.xml.sax.helpers;

import java.io.IOException;
import java.util.Enumeration;
import org.xml.sax.AttributeList;
import org.xml.sax.Attributes;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.DocumentHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.Locator;
import org.xml.sax.Parser;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;

/** Makes a parser of SAX 1 look like one of SAX 2, namespaces included. */
@Deprecated
public class ParserAdapter implements XMLReader, DocumentHandler {
    private static final String FEATURES = "http://xml.org/sax/features/";
    private final Parser parser;
    private final NamespaceSupport ns = new NamespaceSupport();
    private final String[] parts = new String[3];
    private boolean namespaces = true, prefixes, uris, parsing;
    private Locator locator;
    private EntityResolver resolver;
    private DTDHandler dtd;
    private ContentHandler content;
    private ErrorHandler errors;

    public ParserAdapter() throws SAXException {
        try { parser = ParserFactory.makeParser(); }
        catch (ReflectiveOperationException e) { throw new SAXException("Cannot make the parser of the system property org.xml.sax.parser", e); }
        catch (NullPointerException e) { throw new SAXException("System property org.xml.sax.parser not specified"); }
    }
    public ParserAdapter(Parser parser) { if (parser == null) throw new NullPointerException("Parser argument must not be null"); this.parser = parser; }

    @Override public void setFeature(String name, boolean value) throws SAXNotRecognizedException, SAXNotSupportedException {
        if (name.equals(FEATURES + "namespaces")) { check("feature", name); namespaces = value; if (!namespaces && !prefixes) prefixes = true; }
        else if (name.equals(FEATURES + "namespace-prefixes")) { check("feature", name); prefixes = value; if (!prefixes && !namespaces) namespaces = true; }
        else if (name.equals(FEATURES + "xmlns-uris")) { check("feature", name); uris = value; }
        else throw new SAXNotRecognizedException("Feature: " + name);
    }
    @Override public boolean getFeature(String name) throws SAXNotRecognizedException, SAXNotSupportedException {
        if (name.equals(FEATURES + "namespaces")) return namespaces;
        if (name.equals(FEATURES + "namespace-prefixes")) return prefixes;
        if (name.equals(FEATURES + "xmlns-uris")) return uris;
        throw new SAXNotRecognizedException("Feature: " + name);
    }
    private void check(String what, String name) throws SAXNotSupportedException { if (parsing) throw new SAXNotSupportedException("Cannot change " + what + " " + name + " while parsing"); }
    @Override public void setProperty(String name, Object value) throws SAXNotRecognizedException, SAXNotSupportedException { throw new SAXNotRecognizedException("Property: " + name); }
    @Override public Object getProperty(String name) throws SAXNotRecognizedException, SAXNotSupportedException { throw new SAXNotRecognizedException("Property: " + name); }
    @Override public void setEntityResolver(EntityResolver resolver) { this.resolver = resolver; }
    @Override public EntityResolver getEntityResolver() { return resolver; }
    @Override public void setDTDHandler(DTDHandler handler) { dtd = handler; }
    @Override public DTDHandler getDTDHandler() { return dtd; }
    @Override public void setContentHandler(ContentHandler handler) { content = handler; }
    @Override public ContentHandler getContentHandler() { return content; }
    @Override public void setErrorHandler(ErrorHandler handler) { errors = handler; }
    @Override public ErrorHandler getErrorHandler() { return errors; }
    @Override public void parse(String systemId) throws IOException, SAXException { parse(new InputSource(systemId)); }
    @Override public void parse(InputSource input) throws IOException, SAXException {
        if (parsing) throw new SAXException("Parser is already in use");
        ns.reset();
        if (uris) ns.setNamespaceDeclUris(true);
        if (resolver != null) parser.setEntityResolver(resolver);
        if (dtd != null) parser.setDTDHandler(dtd);
        if (errors != null) parser.setErrorHandler(errors);
        parser.setDocumentHandler(this);
        locator = null;
        parsing = true;
        try { parser.parse(input); } finally { parsing = false; }
    }

    @Override public void setDocumentLocator(Locator locator) { this.locator = locator; if (content != null) content.setDocumentLocator(locator); }
    @Override public void startDocument() throws SAXException { if (content != null) content.startDocument(); }
    @Override public void endDocument() throws SAXException { if (content != null) content.endDocument(); }
    @Override public void characters(char[] ch, int start, int length) throws SAXException { if (content != null) content.characters(ch, start, length); }
    @Override public void ignorableWhitespace(char[] ch, int start, int length) throws SAXException { if (content != null) content.ignorableWhitespace(ch, start, length); }
    @Override public void processingInstruction(String target, String data) throws SAXException { if (content != null) content.processingInstruction(target, data); }
    @Override public void startElement(String qName, AttributeList list) throws SAXException {
        AttributesImpl atts = new AttributesImpl();
        int n = list.getLength();
        if (!namespaces) {
            for (int i = 0; i < n; i++) atts.addAttribute("", "", list.getName(i), list.getType(i), list.getValue(i));
            if (content != null) content.startElement("", "", qName, atts);
            return;
        }
        ns.pushContext();
        for (int i = 0; i < n; i++) {
            String name = list.getName(i), uri = list.getValue(i);
            if (!name.startsWith("xmlns") || name.length() > 5 && name.charAt(5) != ':') continue;
            String prefix = name.length() > 5 ? name.substring(6) : "";
            if (!ns.declarePrefix(prefix, uri)) report("Illegal Namespace prefix: " + prefix); else if (content != null) content.startPrefixMapping(prefix, uri);
        }
        for (int i = 0; i < n; i++) {
            String name = list.getName(i);
            boolean decl = name.equals("xmlns") || name.startsWith("xmlns:");
            if (decl && !prefixes) continue;
            if (decl && !uris) { atts.addAttribute("", "", name, list.getType(i), list.getValue(i)); continue; }
            String[] p = name(name, true);
            atts.addAttribute(p[0], p[1], p[2], list.getType(i), list.getValue(i));
        }
        String[] p = name(qName, false);
        if (content != null) content.startElement(p[0], p[1], p[2], atts);
    }
    @Override public void endElement(String qName) throws SAXException {
        if (!namespaces) { if (content != null) content.endElement("", "", qName); return; }
        String[] p = name(qName, false);
        if (content != null) {
            content.endElement(p[0], p[1], p[2]);
            for (Enumeration<String> e = ns.getDeclaredPrefixes(); e.hasMoreElements();) content.endPrefixMapping(e.nextElement());
        }
        ns.popContext();
    }
    private String[] name(String qName, boolean attribute) throws SAXException {
        String[] p = ns.processName(qName, parts, attribute);
        if (p != null) return p;
        report("Undeclared prefix: " + qName);
        return new String[] { "", "", qName.intern() };
    }
    private void report(String message) throws SAXException { if (errors != null) errors.error(new SAXParseException(message, locator)); }
}
