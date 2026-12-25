package javax.xml.transform;

public class TransformerFactoryConfigurationError extends Error {
    private Exception exception;

    public TransformerFactoryConfigurationError() {}
    public TransformerFactoryConfigurationError(String msg) { super(msg); }
    public TransformerFactoryConfigurationError(Exception e) { super(e.toString()); exception = e; }
    public TransformerFactoryConfigurationError(Exception e, String msg) { super(msg); exception = e; }
    @Override public String getMessage() { String m = super.getMessage(); return m == null && exception != null ? exception.getMessage() : m; }
    public Exception getException() { return exception; }
    @Override public Throwable getCause() { return exception; }
}
