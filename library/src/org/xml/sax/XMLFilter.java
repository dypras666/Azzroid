package org.xml.sax;

public interface XMLFilter extends XMLReader {
    void setParent(XMLReader parent);
    XMLReader getParent();
}
