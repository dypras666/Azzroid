package org.xml.sax.helpers;

import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

@Deprecated
public final class XMLReaderFactory {
    private XMLReaderFactory() {}
    public static XMLReader createXMLReader() throws SAXException {
        String name = System.getProperty("org.xml.sax.driver");
        return name != null ? createXMLReader(name) : new azz.xml.SaxReader();
    }
    public static XMLReader createXMLReader(String className) throws SAXException {
        try { return (XMLReader) load(className).newInstance(); }
        catch (ClassNotFoundException e) { throw new SAXException("SAX2 driver class " + className + " not found", e); }
        catch (IllegalAccessException e) { throw new SAXException("SAX2 driver class " + className + " found but cannot be loaded", e); }
        catch (InstantiationException e) { throw new SAXException("SAX2 driver class " + className + " loaded but cannot be instantiated (no empty public constructor?)", e); }
        catch (ClassCastException e) { throw new SAXException("SAX2 driver class " + className + " does not implement XMLReader", e); }
    }
    /** A class of the app if its loader knows it. */
    static Class<?> load(String name) throws ClassNotFoundException {
        ClassLoader l = Thread.currentThread().getContextClassLoader();
        return l == null ? Class.forName(name) : l.loadClass(name);
    }
}
