package java.security.cert;

import java.security.GeneralSecurityException;

public class CertStoreException extends GeneralSecurityException {
    public CertStoreException() { }
    public CertStoreException(String message) { super(message); }
    public CertStoreException(String message, Throwable cause) { super(message, cause); }
    public CertStoreException(Throwable cause) { super(cause); }
}
