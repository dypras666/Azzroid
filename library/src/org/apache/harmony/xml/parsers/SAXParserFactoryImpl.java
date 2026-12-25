package org.apache.harmony.xml.parsers;

import azz.xml.SaxReader;
import java.util.HashMap;
import java.util.Map;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Parser;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.XMLReaderAdapter;

/** As on Android its readers tell local names even if nobody asked for namespaces. */
public class SAXParserFactoryImpl extends SAXParserFactory {
    private static final String FEATURES = "http://xml.org/sax/features/", NAMESPACES = FEATURES + "namespaces", VALIDATION = FEATURES + "validation";
    private final Map<String, Boolean> features = new HashMap<>();
    public SAXParserFactoryImpl() { }

    @Override public boolean getFeature(String name) throws SAXNotRecognizedException {
        if (name == null) throw new NullPointerException("name == null");
        if (!name.startsWith(FEATURES)) throw new SAXNotRecognizedException(name);
        return Boolean.TRUE.equals(features.get(name));
    }
    @Override public void setFeature(String name, boolean value) throws SAXNotRecognizedException { getFeature(name); features.put(name, value); }
    @Override public boolean isNamespaceAware() { return Boolean.TRUE.equals(features.get(NAMESPACES)); }
    @Override public boolean isValidating() { return Boolean.TRUE.equals(features.get(VALIDATION)); }
    @Override public void setNamespaceAware(boolean value) { features.put(NAMESPACES, value); }
    @Override public void setValidating(boolean value) { features.put(VALIDATION, value); }
    @Override public SAXParser newSAXParser() throws ParserConfigurationException {
        if (isValidating()) throw new ParserConfigurationException("No validating SAXParser implementation available");
        try { return new OneParser(new HashMap<>(features)); } catch (SAXException e) { throw new ParserConfigurationException(e.toString()); }
    }

    private static final class OneParser extends SAXParser {
        private final Map<String, Boolean> features;
        private XMLReader reader;
        private Parser parser;
        OneParser(Map<String, Boolean> features) throws SAXException { this.features = features; make(); }
        private void make() throws SAXException { reader = new SaxReader(); for (Map.Entry<String, Boolean> e : features.entrySet()) reader.setFeature(e.getKey(), e.getValue()); parser = null; }
        @Override public void reset() { try { make(); } catch (SAXException e) { throw new AssertionError(e); } }
        @Override public Parser getParser() { if (parser == null) parser = new XMLReaderAdapter(reader); return parser; }
        @Override public XMLReader getXMLReader() { return reader; }
        @Override public boolean isNamespaceAware() { try { return reader.getFeature(NAMESPACES); } catch (SAXException e) { return false; } }
        @Override public boolean isValidating() { return false; }
        @Override public void setProperty(String name, Object value) throws SAXNotRecognizedException, SAXNotSupportedException { reader.setProperty(name, value); }
        @Override public Object getProperty(String name) throws SAXNotRecognizedException, SAXNotSupportedException { return reader.getProperty(name); }
    }
}
