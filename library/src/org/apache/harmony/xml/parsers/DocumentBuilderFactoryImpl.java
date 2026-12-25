package org.apache.harmony.xml.parsers;

import azz.xml.Documents;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

public class DocumentBuilderFactoryImpl extends DocumentBuilderFactory {
    private static final String NAMESPACES = "http://xml.org/sax/features/namespaces", VALIDATION = "http://xml.org/sax/features/validation";
    public DocumentBuilderFactoryImpl() { }
    @Override public DocumentBuilder newDocumentBuilder() throws ParserConfigurationException {
        if (isValidating()) throw new ParserConfigurationException("No validating DocumentBuilder implementation available");
        return new Documents(this);
    }
    private static void known(String name) throws ParserConfigurationException {
        if (name == null) throw new NullPointerException("name == null");
        if (!name.equals(NAMESPACES) && !name.equals(VALIDATION)) throw new ParserConfigurationException(name);
    }
    @Override public boolean getFeature(String name) throws ParserConfigurationException { known(name); return name.equals(NAMESPACES) ? isNamespaceAware() : isValidating(); }
    @Override public void setFeature(String name, boolean value) throws ParserConfigurationException { known(name); if (name.equals(NAMESPACES)) setNamespaceAware(value); else setValidating(value); }
    @Override public Object getAttribute(String name) { throw new IllegalArgumentException(name); }
    @Override public void setAttribute(String name, Object value) { throw new IllegalArgumentException(name); }
}
