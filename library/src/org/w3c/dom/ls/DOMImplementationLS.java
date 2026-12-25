package org.w3c.dom.ls;

import org.w3c.dom.DOMException;

/** What a DOMImplementation is as well: loading and saving. */
public interface DOMImplementationLS {
    short MODE_SYNCHRONOUS = 1, MODE_ASYNCHRONOUS = 2;
    LSParser createLSParser(short mode, String schemaType) throws DOMException;
    LSSerializer createLSSerializer();
    LSInput createLSInput();
    LSOutput createLSOutput();
}
