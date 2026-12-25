package java.security;

/** Holds the checked exception of a PrivilegedExceptionAction. */
public class PrivilegedActionException extends Exception {
    private static final long serialVersionUID = 4724086851538908602L;

    public PrivilegedActionException(Exception exception) { super(null, exception); }
    public Exception getException() { return (Exception) getCause(); }
    @Override public String toString() { return getClass().getName() + (getCause() == null ? "" : ": " + getCause()); }
}
