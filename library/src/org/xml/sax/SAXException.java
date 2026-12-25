package org.xml.sax;

public class SAXException extends Exception {
    private Exception exception;

    public SAXException() {}
    public SAXException(String message) { super(message); }
    public SAXException(Exception e) { exception = e; }
    public SAXException(String message, Exception e) { super(message); exception = e; }
    @Override public String getMessage() { String m = super.getMessage(); return m == null && exception != null ? exception.getMessage() : m; }
    public Exception getException() { return exception; }
    @Override public Throwable getCause() { return exception; }
    @Override public String toString() { return exception != null ? super.toString() + "\n" + exception : super.toString(); }
}
