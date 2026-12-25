package same;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.MessageDigestSpi;
import java.security.Provider;
import java.security.Security;
import java.util.Arrays;

/** Digests by the system and by a provider of the app's own. */
class Digests {
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16)); return s.toString(); }

    static void run(Out o) throws Exception {
        byte[] big = new byte[10000];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i * 31 + i / 256);
        for (String n : new String[] {"MD5", "SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "SHA", "SHA1", "sha-256", "1.3.14.3.2.26"}) {
            MessageDigest d = MessageDigest.getInstance(n);
            o.p(n, d.getAlgorithm() + " " + d.getDigestLength() + " " + hex(d.digest()));
            o.p(n + " abc", hex(d.digest("abc".getBytes("UTF-8"))));
            d.update(big);
            o.p(n + " big", hex(d.digest()));
            for (int i = 0; i < 200; i++) d.update(big, i * 40, i % 41);
            d.update((byte) 7);
            MessageDigest c = (MessageDigest) d.clone();
            c.update((byte) 8);
            o.p(n + " pieces", hex(d.digest()));
            o.p(n + " clone", hex(c.digest()));
            d.update(big, 0, 100);
            d.reset();
            o.p(n + " after reset", hex(d.digest()));
            ByteBuffer b = ByteBuffer.wrap(big, 100, 300);
            d.update(b);
            o.p(n + " buffer", b.position() + " " + hex(d.digest()));
            ByteBuffer ro = ByteBuffer.wrap(big, 100, 9000).asReadOnlyBuffer();
            d.update(ro);
            o.p(n + " read-only buffer", ro.position() + " " + hex(d.digest()));
        }
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        byte[] out = new byte[40];
        d.update((byte) 1);
        o.p("into", d.digest(out, 4, 36) + " " + hex(out));
        o.t("no buffer", () -> d.digest(null, 0, 32));
        o.t("small buffer", () -> d.digest(new byte[10], 0, 32));
        o.t("null update", () -> { d.update(null, 0, 1); return 0; });
        o.t("short update", () -> { d.update(new byte[3], 2, 2); return 0; });
        o.p("null buffer", Base64s.nulls(() -> d.update((ByteBuffer) null)));
        o.t("unknown", () -> MessageDigest.getInstance("SHA-3000"));
        o.t("null name", () -> MessageDigest.getInstance(null));
        o.t("no provider", () -> MessageDigest.getInstance("MD5", "Nobody"));
        o.t("empty provider", () -> MessageDigest.getInstance("MD5", ""));
        o.t("null provider", () -> MessageDigest.getInstance("MD5", (Provider) null));
        o.p("equal", MessageDigest.isEqual(new byte[] {1, 2}, new byte[] {1, 2}) + " " + MessageDigest.isEqual(new byte[] {1, 2}, new byte[] {1, 3}) + " " + MessageDigest.isEqual(new byte[] {1, 2}, new byte[] {1}) + " " + MessageDigest.isEqual(null, new byte[0]) + " " + MessageDigest.isEqual(null, null));

        DigestInputStream in = new DigestInputStream(new ByteArrayInputStream(big), MessageDigest.getInstance("SHA-1"));
        int n = in.read();
        byte[] part = new byte[777];
        for (int k; (k = in.read(part)) > 0; ) n += k;
        o.p("read through", n + " " + hex(in.getMessageDigest().digest()));
        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        DigestOutputStream to = new DigestOutputStream(sink, MessageDigest.getInstance("MD5"));
        to.write(big, 10, 500);
        to.on(false);
        to.write(1);
        to.on(true);
        to.write(2);
        o.p("written through", sink.size() + " " + hex(to.getMessageDigest().digest()));

        o.p("hex by BigInteger", new BigInteger(1, MessageDigest.getInstance("MD5").digest("x".getBytes())).toString(16));
        o.p("hex by format", String.format("%032x", new BigInteger(1, MessageDigest.getInstance("MD5").digest("jk8ssl".getBytes()))));

        // A provider of the app's own, listed the old way.
        Provider p = new Mine();
        o.p("place", Security.addProvider(p) > 0);
        o.p("again", Security.addProvider(p));
        o.p("found", Security.getProvider("Mine") == p);
        for (String s : new String[] {"XOR", "xor", "Zor"}) { MessageDigest x = MessageDigest.getInstance(s); x.update(new byte[] {1, 2, 4}); o.p(s, x.getProvider().getName() + " " + x.getAlgorithm() + " " + x.getDigestLength() + " " + Arrays.toString(x.digest())); }
        o.t("by name", () -> MessageDigest.getInstance("XOR", "Mine").getAlgorithm());
        o.t("not from it", () -> MessageDigest.getInstance("MD5", p));
        o.t("no clone", () -> MessageDigest.getInstance("XOR").clone());
        o.t("bad class", () -> MessageDigest.getInstance("BAD", p));
        o.p("service", p.getService("MessageDigest", "ZOR").getAlgorithm() + " " + p.getService("MessageDigest", "ZOR").getClassName() + " " + p.getService("messagedigest", "nope"));
        o.p("attribute", p.getService("MessageDigest", "XOR").getAttribute("ImplementedIn"));
        o.p("filter", Security.getProviders("MessageDigest.XOR").length + " " + Security.getProviders("MessageDigest.Nothing"));
        o.p("algorithms", Security.getAlgorithms("MessageDigest").contains("XOR"));
        Security.removeProvider("Mine");
        o.t("removed", () -> MessageDigest.getInstance("XOR"));
        o.p("version", p + " " + p.getVersion() + " " + p.getInfo());
    }

    public static class Mine extends Provider {
        public Mine() {
            super("Mine", 1.5, "For the test");
            put("MessageDigest.XOR", "same.Digests$Xor");
            put("Alg.Alias.MessageDigest.ZOR", "XOR");
            put("MessageDigest.XOR ImplementedIn", "Software");
            put("MessageDigest.BAD", "same.Nowhere");
        }
    }
    public static class Xor extends MessageDigestSpi {
        private byte v;
        @Override protected void engineUpdate(byte input) { v ^= input; }
        @Override protected void engineUpdate(byte[] input, int offset, int len) { for (int i = 0; i < len; i++) v ^= input[offset + i]; }
        @Override protected byte[] engineDigest() { byte[] r = {v}; v = 0; return r; }
        @Override protected void engineReset() { v = 0; }
        @Override protected int engineGetDigestLength() { return 1; }
    }
}
