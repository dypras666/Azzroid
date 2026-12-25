package javax.xml.parsers;

import javax.xml.validation.Schema;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

public abstract class SAXParserFactory {
    private boolean validating, namespaceAware;

    protected SAXParserFactory() {}
    public static SAXParserFactory newDefaultNSInstance() { return aware(newDefaultInstance()); }
    public static SAXParserFactory newNSInstance() { return aware(newInstance()); }
    public static SAXParserFactory newNSInstance(String factoryClassName, ClassLoader classLoader) { return aware(newInstance(factoryClassName, classLoader)); }
    private static SAXParserFactory aware(SAXParserFactory f) { f.setNamespaceAware(true); return f; }
    public static SAXParserFactory newDefaultInstance() { return new org.apache.harmony.xml.parsers.SAXParserFactoryImpl(); }
    /** System properties and services are not asked, as on Android. */
    public static SAXParserFactory newInstance() { return newDefaultInstance(); }
    public static SAXParserFactory newInstance(String factoryClassName, ClassLoader classLoader) {
        try { return (SAXParserFactory) azz.xml.Input.make(factoryClassName, classLoader); }
        catch (ReflectiveOperationException e) { throw new FactoryConfigurationError(e, "Provider " + factoryClassName + " not found"); }
    }
    public abstract SAXParser newSAXParser() throws ParserConfigurationException, SAXException;
    public void setNamespaceAware(boolean awareness) { namespaceAware = awareness; }
    public void setValidating(boolean validating) { this.validating = validating; }
    public boolean isNamespaceAware() { return namespaceAware; }
    public boolean isValidating() { return validating; }
    public abstract void setFeature(String name, boolean value) throws ParserConfigurationException, SAXNotRecognizedException, SAXNotSupportedException;
    public abstract boolean getFeature(String name) throws ParserConfigurationException, SAXNotRecognizedException, SAXNotSupportedException;
    private static UnsupportedOperationException unsupported() { return new UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\""); }
    public Schema getSchema() { throw unsupported(); }
    public void setSchema(Schema schema) { throw unsupported(); }
    public void setXIncludeAware(boolean state) { if (state) throw unsupported(); }
    public boolean isXIncludeAware() { throw unsupported(); }
}
