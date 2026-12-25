package same;

import java.io.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.security.cert.Certificate;
import java.security.interfaces.*;
import java.security.spec.*;
import java.util.*;
import javax.security.auth.x500.X500Principal;

/** Certificates, names, keys, signatures and key stores. */
class Certs {
    static X509Certificate[] read(String pem) throws Exception {
        List<X509Certificate> l = new ArrayList<>();
        for (Certificate c : CertificateFactory.getInstance("X.509").generateCertificates(new ByteArrayInputStream(pem.getBytes("US-ASCII")))) l.add((X509Certificate) c);
        return l.toArray(new X509Certificate[0]);
    }
    static PrivateKey key(String b) throws Exception { return KeyFactory.getInstance(b.length() > 400 ? "RSA" : "EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(b))); }
    static String hex(byte[] b) { if (b == null) return "null"; StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    static String hash(byte[] b) throws Exception { return hex(MessageDigest.getInstance("SHA-256").digest(b)).substring(0, 16); }

    static void run(Out o) throws Exception {
        String[] all = {Pems.CA, Pems.MIDDLE, Pems.SERVER, Pems.RSA, Pems.OTHER, Pems.EXPIRED, Pems.CLIENT, Pems.OWN};
        for (int n = 0; n < all.length; n++) for (X509Certificate c : read(all[n])) one(o, n + " ", c);
        factory(o);
        names(o);
        keys(o);
        signatures(o);
        stores(o);
    }
    static void one(Out o, String n, X509Certificate c) throws Exception {
        o.p(n + "type", c.getType() + " " + c.getVersion());
        o.p(n + "serial", c.getSerialNumber());
        o.p(n + "subject", c.getSubjectX500Principal().getName() + " | " + c.getSubjectX500Principal() + " | " + c.getSubjectX500Principal().getName("CANONICAL") + " | " + c.getSubjectX500Principal().getName("RFC1779"));
        o.p(n + "issuer", c.getIssuerX500Principal().getName());
        o.p(n + "dates", c.getNotBefore().getTime() + " " + c.getNotAfter().getTime());
        o.p(n + "algorithm", c.getSigAlgName() + " " + c.getSigAlgOID() + " " + hex(c.getSigAlgParams()));
        o.p(n + "signature", hash(c.getSignature()) + " " + hash(c.getTBSCertificate()) + " " + hash(c.getEncoded()));
        o.p(n + "usage", c.getKeyUsage());
        o.p(n + "purposes", c.getExtendedKeyUsage());
        o.p(n + "constraints", c.getBasicConstraints());
        o.p(n + "names", c.getSubjectAlternativeNames());
        o.p(n + "issuer names", c.getIssuerAlternativeNames());
        o.p(n + "critical", c.getCriticalExtensionOIDs() == null ? null : new TreeSet<>(c.getCriticalExtensionOIDs()));
        o.p(n + "others", c.getNonCriticalExtensionOIDs() == null ? null : new TreeSet<>(c.getNonCriticalExtensionOIDs()));
        o.p(n + "unsupported", c.hasUnsupportedCriticalExtension());
        for (String e : new String[] {"2.5.29.15", "2.5.29.17", "2.5.29.19", "2.5.29.14", "1.2.3"}) o.p(n + e, hex(c.getExtensionValue(e)));
        PublicKey k = c.getPublicKey();
        o.p(n + "key", k.getAlgorithm() + " " + k.getFormat() + " " + hash(k.getEncoded()));
        if (k instanceof RSAPublicKey) o.p(n + "rsa", ((RSAPublicKey) k).getModulus() + " " + ((RSAPublicKey) k).getPublicExponent());
        if (k instanceof ECPublicKey) { ECPublicKey e = (ECPublicKey) k; o.p(n + "ec", e.getW().getAffineX() + " " + e.getW().getAffineY() + " " + e.getParams().getOrder() + " " + e.getParams().getCofactor() + " " + e.getParams().getCurve().getField().getFieldSize()); }
        o.e(n + "valid", () -> { c.checkValidity(); return "yes"; });
        o.e(n + "valid in 1999", () -> { c.checkValidity(new Date(930000000000L)); return "yes"; });
        o.e(n + "valid in 2222", () -> { c.checkValidity(new Date(7955000000000L)); return "yes"; });
        for (String by : new String[] {Pems.CA, Pems.MIDDLE, Pems.OWN, Pems.RSA}) o.e(n + "verify", () -> { c.verify(read(by)[0].getPublicKey()); return "yes"; });
        o.p(n + "equal", c.equals(read(Pems.CA)[0]) + " " + c.equals(CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(c.getEncoded()))) + " " + c.equals(null));
    }
    static void factory(Out o) throws Exception {
        CertificateFactory f = CertificateFactory.getInstance("X.509");
        o.p("factory", f.getType());
        o.e("none", () -> f.generateCertificates(new ByteArrayInputStream(new byte[0])).size());
        o.e("one of none", () -> f.generateCertificate(new ByteArrayInputStream(new byte[0])));
        o.e("garbage", () -> f.generateCertificate(new ByteArrayInputStream("garbage\n".getBytes())));
        o.e("null", () -> f.generateCertificate(null));
        o.e("cut", () -> f.generateCertificate(new ByteArrayInputStream(Pems.CA.substring(0, 300).getBytes())));
        o.e("text around", () -> f.generateCertificates(new ByteArrayInputStream(("subject: something\n" + Pems.SERVER + "\n\nmore\n" + Pems.CA).getBytes())).size());
        o.e("windows lines", () -> f.generateCertificates(new ByteArrayInputStream(Pems.SERVER.replace("\n", "\r\n").getBytes())).size());
        byte[] a = read(Pems.CA)[0].getEncoded(), b = read(Pems.OWN)[0].getEncoded(), both = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, both, a.length, b.length);
        o.e("two in binary", () -> f.generateCertificates(new ByteArrayInputStream(both)).size());
        InputStream in = new ByteArrayInputStream(both);
        o.e("the first", () -> ((X509Certificate) f.generateCertificate(in)).getSubjectX500Principal());
        o.e("the second", () -> ((X509Certificate) f.generateCertificate(in)).getSubjectX500Principal());
        o.e("unknown factory", () -> CertificateFactory.getInstance("nothing"));
        CertPath p = f.generateCertPath(Arrays.asList(read(Pems.SERVER)));
        o.p("path", p.getType() + " " + p.getCertificates().size() + " " + p.equals(f.generateCertPath(Arrays.asList(read(Pems.SERVER)))) + " " + p.equals(f.generateCertPath(Arrays.asList(read(Pems.CA)))));
    }
    static void names(Out o) throws Exception {
        for (String s : new String[] {"CN=Steve Kille,O=Isode Limited,C=GB", "CN=a, OU=b ,  O = c", "cn=x+ou=y,dc=example,dc=com", "CN=\"Sue, Grabbit and Runn\",C=GB", "CN=a\\,b\\\\c\\\"d", "CN=\\C4\\8Desk", "O=\\ space\\ ,C=ID", "1.3.6.1.4.1.1466.0=#04024869,O=Test,C=GB",
            "EMAILADDRESS=a@b.org,ST=Lampung,L=Bandar Lampung,STREET=x,UID=u", "", "CN=", "CN=a;O=b", "T=Dr,SERIALNUMBER=5", "CN=\u00e9t\u00e9"}) {
            o.e("name " + s, () -> { X500Principal x = new X500Principal(s); return x + " | " + x.getName() + " | " + x.getName("RFC1779") + " | " + (s.contains("\u00e9") || s.contains("C4") ? "" : x.getName("CANONICAL")) + " | " + hex(x.getEncoded()); });
        }
        for (String s : new String[] {"nothing", "CN", "=a", "CN=a,", "XY=a", "CN=a\\", "CN=\"a", ",CN=a"}) o.e("bad name " + s, () -> new X500Principal(s));
        o.p("equal", new X500Principal("CN=A  b,O=c").equals(new X500Principal("cn=a B, o=C")) + " " + new X500Principal("CN=a,O=b").equals(new X500Principal("O=b,CN=a")) + " " + (new X500Principal("CN=A  b").hashCode() == new X500Principal("cn=a B").hashCode()));
        o.p("words", new X500Principal("Mail=x@y,CN=z", Collections.singletonMap("MAIL", "1.2.840.113549.1.9.1")).getName("RFC2253", Collections.singletonMap("1.2.840.113549.1.9.1", "post")));
    }
    static void keys(Out o) throws Exception {
        for (String[] k : new String[][] {{"RSA", Pems.RSA_KEY, Pems.RSA}, {"EC", Pems.SERVER_KEY, Pems.SERVER}}) {
            KeyFactory f = KeyFactory.getInstance(k[0]);
            PrivateKey p = key(k[1]);
            PublicKey q = read(k[2])[0].getPublicKey();
            o.p(k[0], f.getAlgorithm() + " " + p.getAlgorithm() + " " + p.getFormat() + " " + hash(p.getEncoded()));
            o.p(k[0] + " again", f.generatePublic(new X509EncodedKeySpec(q.getEncoded())).equals(q) + " " + f.generatePublic(new X509EncodedKeySpec(q.getEncoded())).hashCode() * 0);
            o.e(k[0] + " bad private", () -> f.generatePrivate(new PKCS8EncodedKeySpec(new byte[20])));
            o.e(k[0] + " bad public", () -> f.generatePublic(new X509EncodedKeySpec(new byte[20])));
            o.e(k[0] + " the wrong one", () -> f.generatePublic(new X509EncodedKeySpec(read(k[0].equals("EC") ? Pems.RSA : Pems.CA)[0].getPublicKey().getEncoded())));
            o.p(k[0] + " spec", hash(f.getKeySpec(q, X509EncodedKeySpec.class).getEncoded()) + " " + hash(f.getKeySpec(p, PKCS8EncodedKeySpec.class).getEncoded()));
        }
        RSAPrivateCrtKey r = (RSAPrivateCrtKey) key(Pems.RSA_KEY);
        o.p("rsa parts", hash(r.getModulus().toByteArray()) + hash(r.getPrivateExponent().toByteArray()) + hash(r.getPrimeP().toByteArray()) + hash(r.getPrimeQ().toByteArray()) + hash(r.getPrimeExponentP().toByteArray()) + hash(r.getPrimeExponentQ().toByteArray()) + hash(r.getCrtCoefficient().toByteArray()));
        KeyFactory f = KeyFactory.getInstance("RSA");
        PublicKey q = f.generatePublic(new RSAPublicKeySpec(r.getModulus(), r.getPublicExponent()));
        o.p("rsa by numbers", q.equals(read(Pems.RSA)[0].getPublicKey()) + " " + f.getKeySpec(q, RSAPublicKeySpec.class).getModulus().equals(r.getModulus()));
        o.p("rsa private by numbers", f.generatePrivate(new RSAPrivateCrtKeySpec(r.getModulus(), r.getPublicExponent(), r.getPrivateExponent(), r.getPrimeP(), r.getPrimeQ(), r.getPrimeExponentP(), r.getPrimeExponentQ(), r.getCrtCoefficient())).equals(r));
        ECPrivateKey e = (ECPrivateKey) key(Pems.SERVER_KEY);
        ECPublicKey w = (ECPublicKey) read(Pems.SERVER)[0].getPublicKey();
        o.p("ec secret", e.getS());
        o.p("ec by numbers", KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(w.getW(), w.getParams())).equals(w));
        for (String c : new String[] {"secp256r1", "secp384r1", "secp521r1"}) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec(c));
            KeyPair k = g.generateKeyPair();
            o.p(c, k.getPublic().getEncoded().length + " " + ((ECPublicKey) k.getPublic()).getParams().getOrder());
            for (String a : new String[] {"SHA1withECDSA", "SHA256withECDSA", "SHA384withECDSA", "SHA512withECDSA"}) o.p(c + " " + a, round(a, k.getPrivate(), k.getPublic(), null));
        }
        o.e("unknown curve", () -> { KeyPairGenerator g = KeyPairGenerator.getInstance("EC"); g.initialize(new ECGenParameterSpec("nothing")); return g; });
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(1024);
        KeyPair k = g.generateKeyPair();
        o.p("rsa made", ((RSAPublicKey) k.getPublic()).getModulus().bitLength() + " " + ((RSAPublicKey) k.getPublic()).getPublicExponent() + " " + round("SHA256withRSA", k.getPrivate(), k.getPublic(), null));
        o.e("unknown", () -> KeyFactory.getInstance("nothing"));
    }
    static String round(String a, PrivateKey k, PublicKey q, AlgorithmParameterSpec p) throws Exception {
        Signature s = Signature.getInstance(a);
        if (p != null) s.setParameter(p);
        s.initSign(k);
        s.update("mes".getBytes()); s.update((byte) 's'); s.update("xagex".getBytes(), 1, 3);
        byte[] b = s.sign();
        s.initVerify(q);
        s.update("message".getBytes());
        boolean good = s.verify(b);
        s.update("massage".getBytes());
        boolean bad = s.verify(b);
        b[b.length - 1] ^= 1;
        s.update("message".getBytes());
        boolean changed; try { changed = s.verify(b); } catch (SignatureException e) { changed = false; }
        return good + " " + bad + " " + changed;
    }
    static void signatures(Out o) throws Exception {
        PrivateKey r = key(Pems.RSA_KEY);
        PublicKey q = read(Pems.RSA)[0].getPublicKey();
        for (String a : new String[] {"MD5withRSA", "SHA1withRSA", "SHA224withRSA", "SHA256withRSA", "SHA384withRSA", "SHA512withRSA", "NONEwithRSA"}) {
            Signature s = Signature.getInstance(a);
            s.initSign(r);
            s.update("message".getBytes());
            o.p(a, hash(s.sign()) + " " + round(a, r, q, null));
        }
        o.p("algorithm", Signature.getInstance("SHA256withRSA").getAlgorithm());
        o.p("NONEwithECDSA", round("NONEwithECDSA", key(Pems.SERVER_KEY), read(Pems.SERVER)[0].getPublicKey(), null).startsWith("true"));
        o.e("not begun", () -> { Signature s = Signature.getInstance("SHA256withRSA"); s.update((byte) 1); return s; });
        o.e("signing with a public key", () -> { Signature s = Signature.getInstance("SHA256withRSA"); s.initVerify(q); return s.sign(); });
        o.e("wrong kind of key", () -> { Signature s = Signature.getInstance("SHA256withRSA"); s.initSign(key(Pems.SERVER_KEY)); return s; });
        o.e("certificate for signing", () -> { Signature s = Signature.getInstance("SHA256withECDSA"); s.initVerify(read(Pems.SERVER)[0]); return "good"; });
        o.e("certificate of an authority", () -> { Signature s = Signature.getInstance("SHA256withECDSA"); s.initVerify(read(Pems.CA)[0]); return "good"; });
        o.e("unknown", () -> Signature.getInstance("nothing"));
    }
    static void stores(Out o) throws Exception {
        KeyStore k = KeyStore.getInstance("PKCS12");
        o.e("not loaded", () -> k.size());
        k.load(null, null);
        o.p("empty", k.size() + " " + k.aliases().hasMoreElements() + " " + k.getCertificate("x") + " " + k.containsAlias("x"));
        k.setCertificateEntry("ca", read(Pems.CA)[0]);
        k.setKeyEntry("server", key(Pems.SERVER_KEY), "secret".toCharArray(), read(Pems.SERVER));
        o.p("kinds", k.size() + " " + k.isCertificateEntry("ca") + k.isKeyEntry("ca") + k.isCertificateEntry("server") + k.isKeyEntry("server") + k.isKeyEntry("x"));
        o.p("aliases", new TreeSet<>(Collections.list(k.aliases())));
        o.p("chain", k.getCertificateChain("server").length + " " + k.getCertificateChain("ca") + " " + k.getCertificate("server").equals(read(Pems.SERVER)[0]) + " " + k.getCertificateAlias(read(Pems.CA)[0]) + " " + k.getCertificateAlias(read(Pems.OWN)[0]));
        o.p("key", k.getKey("server", "secret".toCharArray()).equals(key(Pems.SERVER_KEY)) + " " + k.getKey("ca", null));
        o.e("wrong password", () -> k.getKey("server", "wrong".toCharArray()));
        k.deleteEntry("ca");
        o.p("deleted", k.size() + " " + k.containsAlias("ca"));
        o.e("unknown", () -> KeyStore.getInstance("nothing"));
    }
}
