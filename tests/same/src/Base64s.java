package same;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/** java.util.Base64, above all what it refuses. */
class Base64s {
    static String s(byte[] b) { return new String(b, StandardCharsets.ISO_8859_1); }

    /** What is said about a null differs. */
    static boolean nulls(Runnable r) { try { r.run(); return false; } catch (NullPointerException e) { return true; } }

    static void run(Out o) throws Exception {
        byte[] b = new byte[200];
        for (int i = 0; i < b.length; i++) b[i] = (byte) (i * 151 + 250);
        Base64.Encoder[] e = {Base64.getEncoder(), Base64.getUrlEncoder(), Base64.getMimeEncoder(), Base64.getEncoder().withoutPadding(), Base64.getUrlEncoder().withoutPadding(), Base64.getMimeEncoder().withoutPadding(), Base64.getMimeEncoder(10, new byte[] {'-', ' '}), Base64.getMimeEncoder(3, new byte[] {'\n'}), Base64.getMimeEncoder(-1, new byte[0])};
        for (int k = 0; k < e.length; k++) for (int n : new int[] {0, 1, 2, 3, 4, 7, 8, 9, 56, 57, 58, 114, 200}) o.p("encoder " + k + " " + n, e[k].encodeToString(Arrays.copyOf(b, n)));
        Base64.Decoder[] d = {Base64.getDecoder(), Base64.getUrlDecoder(), Base64.getMimeDecoder()};
        String[] in = {"", "A", "=", "==", "AA", "AA=", "AA==", "AA===", "AAA", "AAA=", "AAA==", "AAAA", "AAAA=", "AAAAA", "AAAA====", "AA=A", "AA==A", "AA==AA==", "AA== ", "AA==\n", " AAAA", "AA AA", "AA\nAA", "+/+/", "-_-_", "A+-A", "AAA\u00e9", "AAA\u20ac", "A\r\nA=\r\n=", "A\r\nA=\r\n=x", "AB==", "AAB=", "!", "!!", "!!!!", "A!", "\u00e9\u00e9", "AAAAAAAA!", "AAAAAAA!", "AA=!", "AA=\n=", "A=", "A==", "A===", "AAAAA=", "AAAA\0"};
        for (int k = 0; k < d.length; k++) for (String s : in) { Base64.Decoder x = d[k]; o.t("decoder " + k + " " + Out.text(s), () -> x.decode(s)); }
        for (int k = 0; k < 3; k++) for (int n = 0; n < b.length; n += 7) o.p("back " + k + " " + n, Arrays.equals(Arrays.copyOf(b, n), d[k].decode(e[k].encode(Arrays.copyOf(b, n)))));
        o.t("into", () -> { byte[] out = new byte[10]; return Base64.getEncoder().encode(new byte[] {1, 2, 3, 4}, out) + " " + s(out).trim(); });
        o.t("too small", () -> Base64.getEncoder().encode(new byte[4], new byte[7]));
        o.t("too small to decode", () -> Base64.getDecoder().decode("AAAA".getBytes(), new byte[2]));
        o.t("decode into", () -> Base64.getDecoder().decode("AQID".getBytes(), new byte[4]));
        ByteBuffer buf = ByteBuffer.wrap("xxAQIDBA==".getBytes(), 2, 8);
        ByteBuffer got = Base64.getDecoder().decode(buf);
        o.p("buffer", buf.position() + " " + got.remaining() + " " + got.get(3));
        ByteBuffer bad = ByteBuffer.wrap("AQI!".getBytes());
        o.t("bad buffer", () -> Base64.getDecoder().decode(bad));
        o.p("its place", bad.position());
        o.p("encoded buffer", s(Base64.getEncoder().encode(ByteBuffer.wrap(new byte[] {9, 8, 7, 6}, 1, 2)).array()));
        o.t("separator", () -> Base64.getMimeEncoder(8, new byte[] {'A'}));
        o.t("nulls", () -> nulls(() -> Base64.getMimeEncoder(8, null)) + " " + nulls(() -> Base64.getDecoder().decode((String) null)) + " " + nulls(() -> Base64.getEncoder().encode((byte[]) null)));
    }
}
