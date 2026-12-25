package javax.xml.transform;

import java.io.PrintStream;
import java.io.PrintWriter;

public class TransformerException extends Exception {
    private SourceLocator locator;
    private Throwable cause;

    public TransformerException(String message) { this(message, null, null); }
    public TransformerException(Throwable e) { this(e.toString(), null, e); }
    public TransformerException(String message, Throwable e) { this(message == null || message.isEmpty() ? e.toString() : message, null, e); }
    public TransformerException(String message, SourceLocator locator) { this(message, locator, null); }
    public TransformerException(String message, SourceLocator locator, Throwable e) { super(message); this.locator = locator; cause = e; }
    public SourceLocator getLocator() { return locator; }
    public void setLocator(SourceLocator location) { locator = location; }
    public Throwable getException() { return cause; }
    @Override public Throwable getCause() { return cause == this ? null : cause; }
    @Override public synchronized Throwable initCause(Throwable cause) {
        if (this.cause != null) throw new IllegalStateException("Can't overwrite cause");
        if (cause == this) throw new IllegalArgumentException("Self-causation not permitted");
        this.cause = cause;
        return this;
    }
    public String getMessageAndLocation() { String m = getMessage(), l = getLocationAsString(); return (m == null ? "" : m) + (l == null ? "" : l); }
    public String getLocationAsString() {
        if (locator == null) return null;
        StringBuilder s = new StringBuilder();
        if (locator.getSystemId() != null) s.append("; SystemID: ").append(locator.getSystemId());
        if (locator.getLineNumber() != 0) s.append("; Line#: ").append(locator.getLineNumber());
        if (locator.getColumnNumber() != 0) s.append("; Column#: ").append(locator.getColumnNumber());
        return s.toString();
    }
    @Override public void printStackTrace() { printStackTrace(System.err); }
    @Override public void printStackTrace(PrintStream s) { String l = getLocationAsString(); if (l != null) s.println(l); super.printStackTrace(s); }
    @Override public void printStackTrace(PrintWriter s) { String l = getLocationAsString(); if (l != null) s.println(l); super.printStackTrace(s); }
}
