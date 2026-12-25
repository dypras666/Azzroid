package org.w3c.dom;

public interface NameList {
    String getName(int index);
    String getNamespaceURI(int index);
    int getLength();
    boolean contains(String str);
    boolean containsNS(String namespaceURI, String name);
}
