package org.xml.sax;

/** The attributes of one element, valid only while startElement runs. */
public interface Attributes {
    int getLength();
    String getURI(int index);
    String getLocalName(int index);
    String getQName(int index);
    String getType(int index);
    String getValue(int index);
    int getIndex(String uri, String localName);
    int getIndex(String qName);
    String getType(String uri, String localName);
    String getType(String qName);
    String getValue(String uri, String localName);
    String getValue(String qName);
}
