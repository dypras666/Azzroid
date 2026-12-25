package org.w3c.dom;

public interface DOMStringList {
    String item(int index);
    int getLength();
    boolean contains(String str);
}
