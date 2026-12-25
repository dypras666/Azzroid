package azz.tls;

import azz.X509;
import java.io.ByteArrayOutputStream;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.Key;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.SignatureSpi;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Signs, and checks signatures. */
final class Signer extends SignatureSpi {
    private static final String[] DIGESTS = {"MD5", "SHA1", "SHA224", "SHA256", "SHA384", "SHA512"};
    private static final String[] RSA = {"4", "5", "14", "11", "12", "13"}, EC = {null, "1", "3.1", "3.2", "3.3", "3.4"};
    /** The names of all ways of signing: the usual one comes first. */
    static final List<String[]> ALL = new ArrayList<>();
    static {
        for (int i = 0; i < 6; i++) {
            String d = DIGESTS[i];
            ALL.add(new String[] {d + "withRSA", d + "withRSAEncryption", d + "/RSA", "1.2.840.113549.1.1." + RSA[i]});
            if (i > 0) ALL.add(new String[] {d + "withRSA/PSS", d + "withRSAandMGF1"});
            if (i > 0) ALL.add(i == 1 ? new String[] {d + "withECDSA", "ECDSA", "ECDSAwithSHA1", "1.2.840.10045.4.1"} : new String[] {d + "withECDSA", "ECDSAwith" + d, "1.2.840.10045.4." + EC[i]});
        }
        ALL.add(new String[] {"RSASSA-PSS", "1.2.840.113549.1.1.10"});
        ALL.add(new String[] {"NONEwithRSA", "RSA"});
        ALL.add(new String[] {"NONEwithECDSA"});
        ALL.add(new String[] {"Ed25519", "EdDSA", "1.3.101.112"});
    }
    /** How the algorithm with this number is called. */
    static String name(String oid) { for (String[] n : ALL) if (n[n.length - 1].equals(oid)) return n[0]; return oid; }

    private final int how;
    private final String kind;
    private int digest = -1, mask, salt;
    private final ByteArrayOutputStream data = new ByteArrayOutputStream();
    private byte[] key;

    Signer(String name) {
        for (int i = 0; i < 6; i++) if (name.startsWith(DIGESTS[i])) digest = i;
        how = name.contains("PSS") ? X509.PSS : name.contains("RSA") ? X509.PKCS1 : name.contains("ECDSA") ? X509.ECDSA : X509.ED25519;
        kind = how == X509.ECDSA ? "EC" : how == X509.ED25519 ? "Ed25519" : "RSA";
        if (how == X509.PSS && digest < 0) digest = 1;
        mask = digest; salt = digest < 0 ? 0 : new int[] {16, 20, 28, 32, 48, 64}[digest];
    }
    private void start(Key k) throws InvalidKeyException {
        if (k == null) throw new InvalidKeyException("key == null");
        byte[] b = k.getEncoded();
        if (b == null) throw new InvalidKeyException("Key does not support encoding");
        if (!k.getAlgorithm().equalsIgnoreCase(kind) && !(kind.equals("EC") && k.getAlgorithm().equals("ECDSA")) && !(kind.equals("Ed25519") && k.getAlgorithm().equals("EdDSA"))) throw new InvalidKeyException("Must be " + kind + " " + (k instanceof PublicKey ? "public" : "private") + " key");
        key = b;
        data.reset();
    }
    @Override protected void engineInitVerify(PublicKey k) throws InvalidKeyException { start(k); }
    @Override protected void engineInitSign(PrivateKey k) throws InvalidKeyException { start(k); }
    @Override protected void engineUpdate(byte b) { data.write(b); }
    @Override protected void engineUpdate(byte[] b, int from, int n) { data.write(b, from, n); }
    @Override protected byte[] engineSign() throws SignatureException {
        byte[] m = data.toByteArray();
        data.reset();
        byte[] s = X509.sign(key, how, digest, mask, salt, m);
        if (s == null) throw new SignatureException("this key cannot sign like this");
        return s;
    }
    @Override protected boolean engineVerify(byte[] s) throws SignatureException {
        byte[] m = data.toByteArray();
        data.reset();
        int r = X509.verify(key, how, digest, mask, salt, m, s);
        if (r < 0) throw new SignatureException("a signature like this cannot be checked with this key");
        return r == 1;
    }
    private static int digest(String name) throws InvalidAlgorithmParameterException {
        String n = name.toUpperCase(Locale.ENGLISH).replace("-", "");
        for (int i = 0; i < 6; i++) if (n.equals(DIGESTS[i])) return i;
        throw new InvalidAlgorithmParameterException("unknown digest: " + name);
    }
    @Override protected void engineSetParameter(AlgorithmParameterSpec p) throws InvalidAlgorithmParameterException {
        if (how != X509.PSS || !(p instanceof PSSParameterSpec)) { if (p == null) return; throw new InvalidAlgorithmParameterException("Only PSSParameterSpec supported"); }
        PSSParameterSpec s = (PSSParameterSpec) p;
        if (!(s.getMGFParameters() instanceof MGF1ParameterSpec) || s.getTrailerField() != 1) throw new InvalidAlgorithmParameterException("Only MGF1 and trailer 1 supported");
        digest = digest(s.getDigestAlgorithm()); mask = digest(((MGF1ParameterSpec) s.getMGFParameters()).getDigestAlgorithm()); salt = s.getSaltLength();
    }
    @Override protected void engineSetParameter(String name, Object value) { throw new InvalidParameterException("no such parameter: " + name); }
    @Override protected Object engineGetParameter(String name) { throw new InvalidParameterException("no such parameter: " + name); }
}
