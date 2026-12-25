package org.xml.sax;

/** An error in a document, with its place. */
public class SAXParseException extends SAXException {
    private final String publicId, systemId;
    private final int line, column;

    public SAXParseException(String message, Locator locator) { this(message, locator, null); }
    public SAXParseException(String message, Locator locator, Exception e) {
        this(message, locator == null ? null : locator.getPublicId(), locator == null ? null : locator.getSystemId(), locator == null ? -1 : locator.getLineNumber(), locator == null ? -1 : locator.getColumnNumber(), e);
    }
    public SAXParseException(String message, String publicId, String systemId, int lineNumber, int columnNumber) { this(message, publicId, systemId, lineNumber, columnNumber, null); }
    public SAXParseException(String message, String publicId, String systemId, int lineNumber, int columnNumber, Exception e) {
        super(message, e);
        this.publicId = publicId; this.systemId = systemId; line = lineNumber; column = columnNumber;
    }
    public String getPublicId() { return publicId; }
    public String getSystemId() { return systemId; }
    public int getLineNumber() { return line; }
    public int getColumnNumber() { return column; }
    @Override public String toString() {
        StringBuilder s = new StringBuilder(getClass().getName());
        if (publicId != null) s.append("publicId: ").append(publicId);
        if (systemId != null) s.append("; systemId: ").append(systemId);
        if (line != -1) s.append("; lineNumber: ").append(line);
        if (column != -1) s.append("; columnNumber: ").append(column);
        String m = getLocalizedMessage();
        return m == null ? s.toString() : s.append("; ").append(m).toString();
    }
}
