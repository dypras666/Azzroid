package org.xml.sax.helpers;

import org.xml.sax.Locator;

/** A place that stays what it was: a copy of a Locator. */
public class LocatorImpl implements Locator {
    private String publicId, systemId;
    private int line, column;

    public LocatorImpl() {}
    public LocatorImpl(Locator locator) { publicId = locator.getPublicId(); systemId = locator.getSystemId(); line = locator.getLineNumber(); column = locator.getColumnNumber(); }
    @Override public String getPublicId() { return publicId; }
    @Override public String getSystemId() { return systemId; }
    @Override public int getLineNumber() { return line; }
    @Override public int getColumnNumber() { return column; }
    public void setPublicId(String publicId) { this.publicId = publicId; }
    public void setSystemId(String systemId) { this.systemId = systemId; }
    public void setLineNumber(int lineNumber) { line = lineNumber; }
    public void setColumnNumber(int columnNumber) { column = columnNumber; }
}
