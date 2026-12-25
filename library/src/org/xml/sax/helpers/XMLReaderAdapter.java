package org.xml.sax.helpers;

import java.io.IOException;
import java.util.Locale;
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
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;

/** Makes a reader of SAX 2 look like a parser of SAX 1. */
@Deprecated
public class XMLReaderAdapter implements Parser, ContentHandler {
    /** Attributes with only their full names. */
    private static final class Names implements AttributeList {
        Attributes a;
        @Override public int getLength() { return a.getLength(); }
        @Override public String getName(int i) { return a.getQName(i); }
        @Override public String getType(int i) { return a.getType(i); }
        @Override public String getValue(int i) { return a.getValue(i); }
        @Override public String getType(String name) { return a.getType(name); }
        @Override public String getValue(String name) { return a.getValue(name); }
    }
    private final XMLReader reader;
    private final Names names = new Names();
    private DocumentHandler handler;

    public XMLReaderAdapter() throws SAXException { this(XMLReaderFactory.createXMLReader()); }
    public XMLReaderAdapter(XMLReader reader) { if (reader == null) throw new NullPointerException("XMLReader must not be null"); this.reader = reader; }
    @Override public void setLocale(Locale locale) throws SAXException { throw new SAXNotSupportedException("setLocale not supported"); }
    @Override public void setEntityResolver(EntityResolver resolver) { reader.setEntityResolver(resolver); }
    @Override public void setDTDHandler(DTDHandler handler) { reader.setDTDHandler(handler); }
    @Override public void setDocumentHandler(DocumentHandler handler) { this.handler = handler; }
    @Override public void setErrorHandler(ErrorHandler handler) { reader.setErrorHandler(handler); }
    @Override public void parse(String systemId) throws IOException, SAXException { parse(new InputSource(systemId)); }
    @Override public void parse(InputSource input) throws IOException, SAXException {
        reader.setFeature("http://xml.org/sax/features/namespace-prefixes", true);
        try { reader.setFeature("http://xml.org/sax/features/namespaces", false); } catch (SAXException ignored) { /* then there is more than SAX 1 needs */ }
        reader.setContentHandler(this);
        reader.parse(input);
    }
    @Override public void setDocumentLocator(Locator locator) { if (handler != null) handler.setDocumentLocator(locator); }
    @Override public void startDocument() throws SAXException { if (handler != null) handler.startDocument(); }
    @Override public void endDocument() throws SAXException { if (handler != null) handler.endDocument(); }
    @Override public void startPrefixMapping(String prefix, String uri) {}
    @Override public void endPrefixMapping(String prefix) {}
    @Override public void startElement(String uri, String localName, String qName, Attributes atts) throws SAXException { if (handler != null) { names.a = atts; handler.startElement(qName, names); } }
    @Override public void endElement(String uri, String localName, String qName) throws SAXException { if (handler != null) handler.endElement(qName); }
    @Override public void characters(char[] ch, int start, int length) throws SAXException { if (handler != null) handler.characters(ch, start, length); }
    @Override public void ignorableWhitespace(char[] ch, int start, int length) throws SAXException { if (handler != null) handler.ignorableWhitespace(ch, start, length); }
    @Override public void processingInstruction(String target, String data) throws SAXException { if (handler != null) handler.processingInstruction(target, data); }
    @Override public void skippedEntity(String name) throws SAXException {}
}
