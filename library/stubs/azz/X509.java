package azz;

/** Certificates, names and keys as they are written, and who vouches for whom; carried out by src/net/x509.rs. Null says that something cannot be read. */
public final class X509 {
    /** The parts of a certificate. What is written between tags comes with its tag, except for the number, the signature and the ids. */
    public static final int WHOLE = 0, SIGNED = 1, SERIAL = 2, ISSUER = 3, SUBJECT = 4, KEY = 5, SIGNATURE = 6, ISSUER_ID = 7, SUBJECT_ID = 8, PARAMETERS = 9;
    public static native Object read(byte[] der);
    /** Those in a file: DER, or PEM with any text around it. */
    public static native byte[][] split(byte[] file);
    public static native byte[] part(Object cert, int part);
    /** The version, the first moment and the last one, and how many authorities may come below this one: -1 if it is none, 2^31 - 1 for any number. */
    public static final int VERSION = 0, FROM = 1, UNTIL = 2, PATH = 3;
    public static native long number(Object cert, int what);
    /** The number of the algorithm of its signature. */
    public static native String algorithm(Object cert);
    public static native boolean[] usage(Object cert);
    public static native String[] purposes(Object cert);
    /** Kind and text (or bytes) of each other name, in turns. */
    public static native Object[] names(Object cert, boolean issuer);
    public static native String[] extensions(Object cert, boolean critical);
    public static native byte[] extension(Object cert, String oid);
    /** Has the owner of this key signed it? 1 yes, 0 no, -1 the algorithm is unknown, -2 the key is of another kind. */
    public static native int vouches(Object cert, byte[] key);

    /** How names are written. `words` are pairs: a number and the word that the app has for it, or the other way round for reading. */
    public static final int RFC2253 = 0, RFC1779 = 1, CANONICAL = 2, LONG = 3;
    public static native String name(byte[] der, int style, String[] words);
    public static native byte[] encode(String name, String[] words);

    /** The number of its algorithm, then {n, e}, {curve, x, y}, or the bytes of any other key. */
    public static native Object[] publicKey(byte[] der);
    /** The number of its algorithm, then the eight numbers of an RSA key, {curve, secret}, or nothing. */
    public static native Object[] privateKey(byte[] der);
    /** A key from its numbers: two make a public one, eight a private one. */
    public static native byte[] writeRsa(byte[][] numbers);
    /** The same: a point, or a secret. */
    public static native byte[] writeEc(String curve, byte[][] numbers);
    /** The public key that belongs to a private one. */
    public static native byte[] publicHalf(byte[] der);
    /** p, a, b, x, y and n of a curve. */
    public static native byte[][] curve(String oid);
    /** Number and name of all curves, in turns. */
    public static native String[] curves();

    /** Ways of signing. The digests are those of Crypt, or -1 for none; `mask` and `salt` are for PSS. */
    public static final int PKCS1 = 0, PSS = 1, ECDSA = 2, ED25519 = 3;
    /** 1 yes, 0 no, -1 a key like this cannot sign so. */
    public static native int verify(byte[] key, int how, int digest, int mask, int salt, byte[] message, byte[] signature);
    public static native byte[] sign(byte[] key, int how, int digest, int mask, int salt, byte[] message);

    /** Authorities: these ones, or those that Mozilla trusts. */
    public static native Object trust(byte[][] certs);
    public static native Object system();
    public static native byte[][] authorities(Object trust);
    /** The certificates from the first of the chain to an authority, as byte[][], or a String that says why there is no such way. */
    public static native Object path(Object trust, byte[][] chain, boolean server, long now);
}
