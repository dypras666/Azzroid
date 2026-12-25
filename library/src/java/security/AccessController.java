package java.security;

/** Runs actions as they are: like Android, Azzroid has no permissions of this kind. */
public final class AccessController {
    private AccessController() {}

    public static <T> T doPrivileged(PrivilegedAction<T> action) { return action.run(); }
    public static <T> T doPrivileged(PrivilegedAction<T> action, AccessControlContext context) { return action.run(); }
    public static <T> T doPrivilegedWithCombiner(PrivilegedAction<T> action) { return action.run(); }
    public static <T> T doPrivileged(PrivilegedExceptionAction<T> action) throws PrivilegedActionException {
        try { return action.run(); }
        catch (RuntimeException e) { throw e; }
        catch (Exception e) { throw new PrivilegedActionException(e); }
    }
    public static <T> T doPrivileged(PrivilegedExceptionAction<T> action, AccessControlContext context) throws PrivilegedActionException { return doPrivileged(action); }
    public static <T> T doPrivilegedWithCombiner(PrivilegedExceptionAction<T> action) throws PrivilegedActionException { return doPrivileged(action); }
    public static AccessControlContext getContext() { return new AccessControlContext(); }
}
