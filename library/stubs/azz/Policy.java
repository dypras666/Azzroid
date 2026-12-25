package azz;

/** What the app has declared about its connections; carried out by src/net/policy.rs. */
public final class Policy {
    /** May the app send to this host without encryption? Null asks about hosts of which nothing special is said. */
    public static native boolean cleartext(String host);
    /** Whom to trust when talking to this host: see X509.trust. */
    public static native Object trust(String host);
    /** Is something special said about some hosts? */
    public static native boolean differs();
    /** Does the same count for both hosts? */
    public static native boolean same(String one, String other);
}
