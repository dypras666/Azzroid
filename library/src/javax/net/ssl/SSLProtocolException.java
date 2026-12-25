package javax.net.ssl;

public class SSLProtocolException extends SSLException {
    public SSLProtocolException(String message) { super(message); }
    public SSLProtocolException(String message, Throwable cause) { super(message, cause); }
}
