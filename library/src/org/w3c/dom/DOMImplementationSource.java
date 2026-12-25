package org.w3c.dom;

public interface DOMImplementationSource {
    DOMImplementation getDOMImplementation(String features);
    DOMImplementationList getDOMImplementationList(String features);
}
