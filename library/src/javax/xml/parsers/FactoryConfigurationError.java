package javax.xml.parsers;

public class FactoryConfigurationError extends Error {
    private Exception exception;

    public FactoryConfigurationError() {}
    public FactoryConfigurationError(String msg) { super(msg); }
    public FactoryConfigurationError(Exception e) { super(e.toString()); exception = e; }
    public FactoryConfigurationError(Exception e, String msg) { super(msg); exception = e; }
    @Override public String getMessage() { String m = super.getMessage(); return m == null && exception != null ? exception.getMessage() : m; }
    public Exception getException() { return exception; }
    @Override public Throwable getCause() { return exception; }
}
