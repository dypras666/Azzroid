package java.security;

/** Code to run by AccessController.doPrivileged. */
public interface PrivilegedAction<T> { T run(); }
