package same;

import java.nio.ByteBuffer;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Authentication codes, keys that are bytes, and random numbers. */
class Macs {
    static void run(Out o) throws Exception {
        byte[] text = "what do ya want for nothing?".getBytes("UTF-8");
        for (String n : new String[] {"HmacMD5", "HmacSHA1", "HmacSHA224", "HmacSHA256", "HmacSHA384", "HmacSHA512", "hmacsha256"}) {
            Mac m = Mac.getInstance(n);
            o.p(n, m.getAlgorithm() + " " + m.getMacLength());
            o.t(n + " too early", () -> { m.update((byte) 1); return 0; });
            for (int len : new int[] {1, 63, 64, 65, 127, 128, 129, 300}) {
                byte[] k = new byte[len];
                Arrays.fill(k, (byte) (len * 3));
                m.init(new SecretKeySpec(k, n));
                m.update(text, 3, 10);
                m.update((byte) 65);
                m.update(ByteBuffer.wrap(text));
                Mac c = (Mac) m.clone();
                c.update(text);
                o.p(n + " " + len, Digests.hex(m.doFinal()) + " " + Digests.hex(m.doFinal(text)) + " " + Digests.hex(c.doFinal()));
            }
            m.update(text);
            m.reset();
            o.p(n + " after reset", Digests.hex(m.doFinal()));
            byte[] out = new byte[80];
            m.doFinal(out, 5);
            o.p(n + " into", Digests.hex(out));
            o.t(n + " small", () -> { m.doFinal(new byte[5], 0); return 0; });
        }
        Mac m = Mac.getInstance("HmacSHA256");
        o.t("unknown", () -> Mac.getInstance("HmacSHA3000"));
        o.t("null", () -> Mac.getInstance(null));
        o.t("not secret", () -> { try { m.init(new Key() { public String getAlgorithm() { return "x"; } public String getFormat() { return "RAW"; } public byte[] getEncoded() { return new byte[1]; } }); } catch (InvalidKeyException e) { return "invalid"; } return 0; });
        o.t("without bytes", () -> { try { m.init(new SecretKey() { public String getAlgorithm() { return "x"; } public String getFormat() { return null; } public byte[] getEncoded() { return null; } }); } catch (InvalidKeyException e) { return "invalid"; } return 0; });
        o.t("bad part", () -> { Mac n = Mac.getInstance("HmacSHA256"); n.init(new SecretKeySpec(new byte[1], "x")); n.update(text, 20, 20); return 0; });

        SecretKeySpec k = new SecretKeySpec(new byte[] {1, 2, 3, 4}, "AES"), l = new SecretKeySpec(new byte[] {0, 1, 2, 3, 4, 5}, 1, 4, "aes");
        o.p("keys", k.equals(l) + " " + (k.hashCode() == l.hashCode()) + " " + k.hashCode() + " " + k.getAlgorithm() + " " + k.getFormat() + " " + Arrays.toString(l.getEncoded()) + " " + k.equals(new SecretKeySpec(new byte[] {1}, "AES")));
        o.t("empty key", () -> new SecretKeySpec(new byte[0], "AES"));
        o.t("no key", () -> new SecretKeySpec(null, "AES"));
        o.t("no name", () -> new SecretKeySpec(new byte[1], null));
        o.t("bad range", () -> new SecretKeySpec(new byte[4], 3, 2, "AES"));

        SecureRandom r = new SecureRandom();
        Set<Object> seen = new HashSet<>();
        int[] many = new int[6];
        double sum = 0;
        boolean fits = true;
        for (int i = 0; i < 2000; i++) { seen.add(r.nextLong()); many[r.nextInt(6)]++; double x = r.nextDouble(); sum += x; float f = r.nextFloat(); fits &= x >= 0 && x < 1 && f >= 0 && f < 1; }
        o.p("random", seen.size() + " " + (many[0] > 200 && many[5] > 200) + " " + (sum > 900 && sum < 1100) + " " + fits);
        byte[] a = new byte[33], b = new byte[33];
        new SecureRandom(new byte[] {1}).nextBytes(a);
        new SecureRandom(new byte[] {1}).nextBytes(b);
        o.p("the seed does not decide", !Arrays.equals(a, b) && a[32] + b[32] + a[31] + b[31] + a[30] + b[30] != 0);
        o.p("seeds", r.generateSeed(20).length + " " + SecureRandom.getSeed(3).length + " " + (SecureRandom.getInstance("SHA1PRNG").nextInt(10) < 10));
        o.t("bound", () -> r.nextInt(0));
        o.p("one of one", r.nextInt(1));
        double g = 0;
        for (int i = 0; i < 1000; i++) g += r.nextGaussian();
        o.p("bell", Math.abs(g) < 200);
        o.p("subclass", new SecureRandom() { @Override public void nextBytes(byte[] x) { Arrays.fill(x, (byte) 1); } }.nextInt());
    }
}
