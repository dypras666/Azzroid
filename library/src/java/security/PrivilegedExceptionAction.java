package java.security;

/** Code that may fail with a checked exception, to run by AccessController.doPrivileged. */
public interface PrivilegedExceptionAction<T> { T run() throws Exception; }
