package javax.net.ssl;

public class SSLHandshakeException extends SSLException {
    public SSLHandshakeException(String message) { super(message); }
    public SSLHandshakeException(String message, Throwable cause) { super(message, cause); }
}
