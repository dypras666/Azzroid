package org.w3c.dom.ls;

import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

public interface LSParser {
    short ACTION_APPEND_AS_CHILDREN = 1, ACTION_REPLACE_CHILDREN = 2, ACTION_INSERT_BEFORE = 3, ACTION_INSERT_AFTER = 4, ACTION_REPLACE = 5;
    DOMConfiguration getDomConfig();
    LSParserFilter getFilter();
    void setFilter(LSParserFilter filter);
    boolean getAsync();
    boolean getBusy();
    Document parse(LSInput input) throws DOMException, LSException;
    Document parseURI(String uri) throws DOMException, LSException;
    Node parseWithContext(LSInput input, Node contextArg, short action) throws DOMException, LSException;
    void abort();
}
