package java.lang.reflect;

/** A proxy's handler threw something that the interface's method does not declare. */
public class UndeclaredThrowableException extends RuntimeException {
    public UndeclaredThrowableException(Throwable t) { this(t, null); }
    public UndeclaredThrowableException(Throwable t, String message) { super(message, t); }
    public Throwable getUndeclaredThrowable() { return getCause(); }
}
