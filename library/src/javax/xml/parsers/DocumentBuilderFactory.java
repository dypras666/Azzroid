package javax.xml.parsers;

import javax.xml.validation.Schema;

public abstract class DocumentBuilderFactory {
    private boolean validating, namespaceAware, whitespace, expandEntityRef = true, ignoreComments, coalescing;

    protected DocumentBuilderFactory() {}
    public static DocumentBuilderFactory newDefaultNSInstance() { return aware(newDefaultInstance()); }
    public static DocumentBuilderFactory newNSInstance() { return aware(newInstance()); }
    public static DocumentBuilderFactory newNSInstance(String factoryClassName, ClassLoader classLoader) { return aware(newInstance(factoryClassName, classLoader)); }
    private static DocumentBuilderFactory aware(DocumentBuilderFactory f) { f.setNamespaceAware(true); return f; }
    public static DocumentBuilderFactory newDefaultInstance() { return new org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl(); }
    /** System properties and services are not asked, as on Android. */
    public static DocumentBuilderFactory newInstance() { return newDefaultInstance(); }
    public static DocumentBuilderFactory newInstance(String factoryClassName, ClassLoader classLoader) {
        try { return (DocumentBuilderFactory) azz.xml.Input.make(factoryClassName, classLoader); }
        catch (ReflectiveOperationException e) { throw new FactoryConfigurationError(e, "Provider " + factoryClassName + " not found"); }
    }
    public abstract DocumentBuilder newDocumentBuilder() throws ParserConfigurationException;
    public void setNamespaceAware(boolean awareness) { namespaceAware = awareness; }
    public void setValidating(boolean validating) { this.validating = validating; }
    public void setIgnoringElementContentWhitespace(boolean whitespace) { this.whitespace = whitespace; }
    public void setExpandEntityReferences(boolean expandEntityRef) { this.expandEntityRef = expandEntityRef; }
    public void setIgnoringComments(boolean ignoreComments) { this.ignoreComments = ignoreComments; }
    public void setCoalescing(boolean coalescing) { this.coalescing = coalescing; }
    public boolean isNamespaceAware() { return namespaceAware; }
    public boolean isValidating() { return validating; }
    public boolean isIgnoringElementContentWhitespace() { return whitespace; }
    public boolean isExpandEntityReferences() { return expandEntityRef; }
    public boolean isIgnoringComments() { return ignoreComments; }
    public boolean isCoalescing() { return coalescing; }
    public abstract void setAttribute(String name, Object value) throws IllegalArgumentException;
    public abstract Object getAttribute(String name) throws IllegalArgumentException;
    public abstract void setFeature(String name, boolean value) throws ParserConfigurationException;
    public abstract boolean getFeature(String name) throws ParserConfigurationException;
    private static UnsupportedOperationException unsupported() { return new UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\""); }
    public Schema getSchema() { throw unsupported(); }
    public void setSchema(Schema schema) { throw unsupported(); }
    public void setXIncludeAware(boolean state) { if (state) throw unsupported(); }
    public boolean isXIncludeAware() { throw unsupported(); }
}
