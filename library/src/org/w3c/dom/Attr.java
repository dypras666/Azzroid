package org.w3c.dom;

public interface Attr extends Node {
    String getName();
    /** Whether it stands in the document, and is not a default of the DTD. */
    boolean getSpecified();
    String getValue();
    void setValue(String value) throws DOMException;
    Element getOwnerElement();
    TypeInfo getSchemaTypeInfo();
    boolean isId();
}
