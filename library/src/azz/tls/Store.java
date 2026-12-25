package azz.tls;

import azz.X509;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.Key;
import java.security.KeyStoreException;
import java.security.KeyStoreSpi;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Keys and certificates in memory. Certificates can be read from files of Bouncy Castle, where only the keys are secret. */
final class Store extends KeyStoreSpi {
    private static final class Entry { Key key; char[] password; Certificate[] chain; Certificate cert; Date made = new Date(); String missing; }
    private final String kind;
    private final Map<String, Entry> all = new LinkedHashMap<>();

    Store(String kind) { this.kind = kind; }
    /** Files of the kind PKCS #12 do not tell large letters from small ones. */
    private String name(String alias) { if (alias == null) throw new NullPointerException("alias == null"); return kind.equals("PKCS12") ? alias.toLowerCase(java.util.Locale.US) : alias; }
    private Entry get(String alias) { return all.get(name(alias)); }
    private void writable() throws KeyStoreException { if (kind.equals("AndroidCAStore")) throw new UnsupportedOperationException(); }

    @Override public Key engineGetKey(String alias, char[] password) throws UnrecoverableKeyException {
        Entry e = get(alias);
        if (e == null) return null;
        if (e.missing != null) throw new UnrecoverableKeyException(e.missing);
        if (e.key != null && e.password != null && !Arrays.equals(e.password, password)) throw new UnrecoverableKeyException("Cannot recover key");
        return e.key;
    }
    @Override public Certificate[] engineGetCertificateChain(String alias) { Entry e = get(alias); return e == null || e.chain == null ? null : e.chain.clone(); }
    @Override public Certificate engineGetCertificate(String alias) { Entry e = get(alias); return e == null ? null : e.cert != null ? e.cert : e.chain != null && e.chain.length > 0 ? e.chain[0] : null; }
    @Override public Date engineGetCreationDate(String alias) { Entry e = get(alias); return e == null ? null : e.made; }
    @Override public void engineSetKeyEntry(String alias, Key key, char[] password, Certificate[] chain) throws KeyStoreException {
        writable();
        Entry e = new Entry();
        e.key = key; e.password = password == null ? null : password.clone(); e.chain = chain == null ? null : chain.clone();
        all.put(name(alias), e);
    }
    @Override public void engineSetKeyEntry(String alias, byte[] key, Certificate[] chain) throws KeyStoreException { throw new KeyStoreException("Operation not supported"); }
    @Override public void engineSetCertificateEntry(String alias, Certificate c) throws KeyStoreException {
        writable();
        if (engineIsKeyEntry(alias)) throw new KeyStoreException("There is a key entry with the name " + alias + ".");
        Entry e = new Entry(); e.cert = c; all.put(name(alias), e);
    }
    @Override public void engineDeleteEntry(String alias) throws KeyStoreException { writable(); all.remove(name(alias)); }
    @Override public Enumeration<String> engineAliases() { return Collections.enumeration(new java.util.ArrayList<>(all.keySet())); }
    @Override public boolean engineContainsAlias(String alias) { return get(alias) != null; }
    @Override public int engineSize() { return all.size(); }
    @Override public boolean engineIsKeyEntry(String alias) { Entry e = get(alias); return e != null && e.cert == null; }
    @Override public boolean engineIsCertificateEntry(String alias) { Entry e = get(alias); return e != null && e.cert != null; }
    @Override public String engineGetCertificateAlias(Certificate c) { for (String s : all.keySet()) if (c.equals(engineGetCertificate(s))) return s; return null; }
    @Override public void engineStore(OutputStream out, char[] password) throws IOException { throw new IOException("writing a file of the kind " + kind + " is not supported"); }

    @Override public void engineLoad(InputStream in, char[] password) throws IOException, NoSuchAlgorithmException, CertificateException {
        all.clear();
        if (kind.equals("AndroidCAStore")) { for (byte[] b : X509.authorities(X509.system())) { Entry e = new Entry(); e.cert = new azz.tls.Certificate(b); all.put("system:" + hash(b) + ".0", e); } return; }
        if (in == null) return;
        byte[] file = in.readAllBytes();
        if (!kind.equals("BKS")) throw new IOException("reading a file of the kind " + kind + " is not supported");
        DataInputStream d = new DataInputStream(new ByteArrayInputStream(file));
        int version = d.readInt();
        if (version < 0 || version > 2) throw new IOException("Wrong version of key store.");
        byte[] salt = some(d, d.readInt());
        int rounds = d.readInt();
        if (salt.length == 0 || rounds <= 0 || rounds > 10_000_000) throw new IOException("Invalid salt or iteration count found");
        int start = file.length - d.available();
        for (int tag; (tag = d.readUnsignedByte()) != 0; ) {
            String alias = d.readUTF();
            Entry e = new Entry();
            e.made = new Date(d.readLong());
            Certificate[] chain = new Certificate[count(d)];
            for (int i = 0; i < chain.length; i++) chain[i] = certificate(d);
            if (chain.length > 0) e.chain = chain;
            if (tag == 1) e.cert = certificate(d);
            else if (tag == 2 || tag == 3 || tag == 4) {
                if (tag == 2) { d.readUnsignedByte(); d.readUTF(); d.readUTF(); }
                some(d, d.readInt());
                e.missing = "keys in a file of the kind BKS cannot be read";
            } else throw new IOException("Unknown object type in store.");
            all.put(alias, e);
        }
        // Whoever knows the password has written it, and nobody has changed it since.
        if (password == null) return;
        int end = file.length - d.available();
        byte[] sum = d.readAllBytes();
        try {
            Mac m = Mac.getInstance("HmacSHA1");
            m.init(new SecretKeySpec(derive(password, salt, rounds, version == 2 ? 20 : 2), "HmacSHA1"));
            m.update(file, start, end - start);
            if (!MessageDigest.isEqual(m.doFinal(), sum)) { all.clear(); throw new IOException("KeyStore integrity check failed."); }
        } catch (java.security.InvalidKeyException e) { throw new IOException(e); }
    }
    private static int count(DataInputStream d) throws IOException { int n = d.readInt(); if (n < 0 || n > d.available()) throw new IOException("bad length"); return n; }
    private static byte[] some(DataInputStream d, int n) throws IOException { if (n < 0 || n > d.available()) throw new IOException("bad length"); byte[] b = new byte[n]; d.readFully(b); return b; }
    private static Certificate certificate(DataInputStream d) throws IOException, CertificateException { d.readUTF(); return new azz.tls.Certificate(some(d, d.readInt())); }
    /** The key for the sum, from the password: PKCS #12, appendix B, with SHA-1 and purpose 3. */
    private static byte[] derive(char[] password, byte[] salt, int rounds, int n) throws NoSuchAlgorithmException {
        byte[] p = new byte[password.length == 0 ? 0 : password.length * 2 + 2];
        for (int i = 0; i < password.length; i++) { p[2 * i] = (byte) (password[i] >> 8); p[2 * i + 1] = (byte) password[i]; }
        int s = (salt.length + 63) / 64 * 64, k = (p.length + 63) / 64 * 64;
        byte[] b = new byte[64 + s + k];
        Arrays.fill(b, 0, 64, (byte) 3);
        for (int i = 0; i < s; i++) b[64 + i] = salt[i % salt.length];
        for (int i = 0; i < k; i++) b[64 + s + i] = p[i % p.length];
        MessageDigest h = MessageDigest.getInstance("SHA-1");
        byte[] a = h.digest(b);
        for (int i = 1; i < rounds; i++) a = h.digest(a);
        return Arrays.copyOf(a, n);
    }
    private static String hash(byte[] der) throws NoSuchAlgorithmException { StringBuilder s = new StringBuilder(); byte[] h = MessageDigest.getInstance("SHA-1").digest(der); for (int i = 0; i < 4; i++) s.append(String.format("%02x", h[i])); return s.toString(); }
}
