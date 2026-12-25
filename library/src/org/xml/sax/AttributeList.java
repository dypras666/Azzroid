package org.xml.sax;

/** The attributes of SAX 1, known only by their full names. */
@Deprecated
public interface AttributeList {
    int getLength();
    String getName(int i);
    String getType(int i);
    String getValue(int i);
    String getType(String name);
    String getValue(String name);
}
