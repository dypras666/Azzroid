package android.security;

import azz.Policy;

public class NetworkSecurityPolicy {
    private static final NetworkSecurityPolicy INSTANCE = new NetworkSecurityPolicy();
    private NetworkSecurityPolicy() { }
    public static NetworkSecurityPolicy getInstance() { return INSTANCE; }
    public boolean isCleartextTrafficPermitted() { return Policy.cleartext(null); }
    public boolean isCleartextTrafficPermitted(String hostname) { return Policy.cleartext(hostname); }
    public boolean isCertificateTransparencyVerificationRequired(String hostname) { return false; }
}
