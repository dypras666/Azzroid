package java.security.cert;

import java.security.GeneralSecurityException;

public class CertPathBuilderException extends GeneralSecurityException {
    public CertPathBuilderException() { }
    public CertPathBuilderException(String message) { super(message); }
    public CertPathBuilderException(String message, Throwable cause) { super(message, cause); }
    public CertPathBuilderException(Throwable cause) { super(cause); }
}
