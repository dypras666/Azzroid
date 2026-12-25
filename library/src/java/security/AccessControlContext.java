package java.security;

/** What code may do. As on Android everything is allowed, so there is nothing in it. */
public final class AccessControlContext {
    AccessControlContext() {}
    @Override public boolean equals(Object o) { return o instanceof AccessControlContext; }
    @Override public int hashCode() { return 0; }
}
