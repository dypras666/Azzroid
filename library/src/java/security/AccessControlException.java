package java.security;

/** Never thrown here: nothing checks permissions of this kind. */
public class AccessControlException extends SecurityException {
    private static final long serialVersionUID = 5138225684096988535L;

    public AccessControlException(String message) { super(message); }
}
