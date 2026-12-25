package org.w3c.dom.ls;

import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.Node;

public interface LSSerializer {
    DOMConfiguration getDomConfig();
    String getNewLine();
    void setNewLine(String newLine);
    LSSerializerFilter getFilter();
    void setFilter(LSSerializerFilter filter);
    boolean write(Node nodeArg, LSOutput destination) throws LSException;
    boolean writeToURI(Node nodeArg, String uri) throws LSException;
    String writeToString(Node nodeArg) throws DOMException, LSException;
}
