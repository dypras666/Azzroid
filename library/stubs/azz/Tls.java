package azz;

import javax.net.ssl.SSLException;

/**
 * TLS without sockets, carried out by src/net/tls.rs: what has come is fed to a connection, and what it wants to send is taken from it.
 * As soon as the other side has shown its certificates, a connection asks: until somebody approves of them, nothing made after that leaves it, and nothing can be read or written.
 */
public final class Tls {
    /** Bits of `versions`. */
    public static final int V12 = 1, V13 = 2;
    /** Bits of the state: the handshake goes on, somebody has to look at the certificates, the other side has said that nothing more comes, an error or a refusal has ended it, something waits to be taken. */
    public static final int HANDSHAKING = 1, ASKS = 2, ENDED = 4, DEAD = 8, OUTPUT = 16;
    /** Alerts for a refusal. */
    public static final int BAD_CERTIFICATE = 42, CERTIFICATE_UNKNOWN = 46;

    /** The cipher suites that there are, the best ones first. */
    public static native String[] suites();
    /** What many connections have in common, also the sessions that they can resume. Protocols are bytes, written as characters; the chain and the key may be null. */
    public static native Object client(int versions, String[] suites, String[] protocols, byte[][] chain, byte[] key) throws SSLException;
    /** `want`: 0 no certificate from clients, 1 if they have one, 2 always. */
    public static native Object server(int versions, String[] suites, String[] protocols, byte[][] chain, byte[] key, int want) throws SSLException;
    public static native Object connect(Object settings, String host, boolean say) throws SSLException;
    public static native Object accept(Object settings) throws SSLException;

    /** How much was taken in. The rest has to wait until what can be read has been read, or until the other side is approved. */
    public static native int feed(Object c, byte[] b, int from, int n) throws SSLException;
    /** What has to be sent: how many bytes `b` got, 0 if there is nothing. */
    public static native int take(Object c, byte[] b, int from, int n);
    /** Data: -1 at the end, 0 if more has to be fed first. */
    public static native int read(Object c, byte[] b, int from, int n);
    /** How much was accepted. It has to be taken before there is room for more. */
    public static native int write(Object c, byte[] b, int from, int n);
    public static native int state(Object c);
    public static native int available(Object c);
    public static native void approve(Object c);
    /** Nothing goes out any more but this alert. */
    public static native void refuse(Object c, int alert);
    /** Say that nothing more comes from here. */
    public static native void close(Object c);

    /** The other side's certificates, or null. */
    public static native byte[][] peers(Object c);
    public static native String protocol(Object c);
    public static native String suite(Object c);
    public static native String alpn(Object c);
    /** Which host a client wants. */
    public static native String asked(Object c);
    public static native boolean resumed(Object c);
}
