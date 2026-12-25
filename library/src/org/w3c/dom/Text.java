package org.w3c.dom;

public interface Text extends CharacterData {
    Text splitText(int offset) throws DOMException;
    boolean isElementContentWhitespace();
    /** The text of this node and of the text nodes beside it. */
    String getWholeText();
    Text replaceWholeText(String content) throws DOMException;
}
