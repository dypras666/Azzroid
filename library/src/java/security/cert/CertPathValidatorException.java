package java.security.cert;

import java.io.Serializable;
import java.security.GeneralSecurityException;

public class CertPathValidatorException extends GeneralSecurityException {
    public interface Reason extends Serializable { }
    public enum BasicReason implements Reason { UNSPECIFIED, EXPIRED, NOT_YET_VALID, REVOKED, UNDETERMINED_REVOCATION_STATUS, INVALID_SIGNATURE, ALGORITHM_CONSTRAINED }

    private final int index;
    private final transient CertPath path;
    private final Reason reason;

    public CertPathValidatorException() { this(null, null); }
    public CertPathValidatorException(String msg) { this(msg, null); }
    public CertPathValidatorException(Throwable cause) { this(cause == null ? null : cause.toString(), cause); }
    public CertPathValidatorException(String msg, Throwable cause) { this(msg, cause, null, -1); }
    public CertPathValidatorException(String msg, Throwable cause, CertPath certPath, int index) { this(msg, cause, certPath, index, BasicReason.UNSPECIFIED); }
    public CertPathValidatorException(String msg, Throwable cause, CertPath certPath, int index, Reason reason) {
        super(msg, cause);
        if (certPath == null && index != -1) throw new IllegalArgumentException();
        if (index < -1 || certPath != null && index >= certPath.getCertificates().size()) throw new IndexOutOfBoundsException();
        if (reason == null) throw new NullPointerException("reason can't be null");
        path = certPath; this.index = index; this.reason = reason;
    }
    public CertPath getCertPath() { return path; }
    public int getIndex() { return index; }
    public Reason getReason() { return reason; }
}
