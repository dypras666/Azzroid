package same;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;

/** java.nio.charset, and what String makes of bytes. */
public class Charsets {
    static final String[] ALL = {"UTF-8", "US-ASCII", "ISO-8859-1", "ISO-8859-15", "windows-1250", "windows-1251", "windows-1252", "UTF-16", "UTF-16BE", "UTF-16LE", "UTF-32", "UTF-32BE", "UTF-32LE"};
    static int seed;
    static int random(int n) { seed = seed * 1103515245 + 12345; return (seed >>> 16) % n; }
    static String npe(Out.Part p) throws Exception { try { p.get(); } catch (NullPointerException e) { return "npe"; } return "none"; }
    static byte[] bytes(String hex) { byte[] b = new byte[hex.length() / 2]; for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16); return b; }
    static String hex(byte[] b, int n) { StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) s.append(Integer.toHexString(b[i] & 255 | 256).substring(1)); return s.toString(); }
    static String hex(byte[] b) { return hex(b, b.length); }
    static String hex(ByteBuffer b) { byte[] c = new byte[b.remaining()]; b.get(c); return hex(c); }

    static void run(Out o) throws Exception { names(o); strings(o); tables(o); decoders(o); encoders(o); results(o); random(o); own(o); buffers(o); }

    static void names(Out o) {
        for (String n : new String[] {"UTF-8", "utf-8", "UTF8", "utf8", "Utf-8", "ascii", "US-ASCII", "us-ascii", "ASCII", "iso-ir-6", "646", "cp367", "latin1", "Latin1", "l1", "ISO-8859-1", "iso-8859-1", "ISO8859_1", "ISO8859-1", "iso_8859-1", "8859_1", "819", "cp819", "ISO-8859-15", "latin9", "L9", "8859_15", "windows-1252", "Cp1252", "cp1252", "windows-1251", "cp1251", "windows-1250", "cp1250", "UTF-16", "utf16", "UTF_16", "unicode", "UTF-16BE", "UTF_16BE", "UnicodeBigUnmarked", "UTF-16LE", "UTF_16LE", "UnicodeLittleUnmarked", "utf-32", "UTF32", "UTF-32BE", "UTF_32LE", "UTF-32LE"})
            o.t("name " + n, () -> Charset.forName(n) + " " + Charset.isSupported(n) + Charset.forName(n).equals(Charset.forName(n.toLowerCase())));
        for (String n : new String[] {"", " ", "a b", "nix", "-a", ".a", "a-", "a+b:c_d.e", "\u00e9", "a/b", "_a", "utf 8", "UTF-9", "9"}) {
            o.t("no name '" + n + "'", () -> Charset.forName(n));
            o.t("no name supported '" + n + "'", () -> Charset.isSupported(n));
            if (n.isEmpty()) continue;
            o.t("no name string '" + n + "'", () -> new String(new byte[1], n));
            o.t("no name bytes '" + n + "'", () -> "a".getBytes(n));
        }
        o.t("null name", () -> Charset.forName(null));
        o.t("null name supported", () -> Charset.isSupported(null));
        for (String n : ALL) o.t("about " + n, () -> { Charset c = Charset.forName(n); return c.name() + " " + c.displayName() + " " + c.displayName(Locale.ENGLISH) + " " + c.canEncode() + " " + c.isRegistered() + " " + (c.hashCode() == n.hashCode()) + " " + Integer.signum(c.compareTo(Charset.forName("utf-16"))) + " " + c.equals(null) + c.equals(n) + " " + Charset.availableCharsets().containsKey(n.toLowerCase()) + (Charset.availableCharsets().get(n) == c); });
        o.t("aliases", () -> Charset.forName("utf8").aliases().contains("UTF8") + " " + Charset.forName("ascii").aliases().contains("646"));
        o.t("contains", () -> { StringBuilder s = new StringBuilder(); for (String a : ALL) for (String b : ALL) s.append(a.startsWith("windows-125") || b.startsWith("windows-1250") || a.equals("ISO-8859-15") || b.equals("ISO-8859-15") || a.startsWith("UTF-32") || b.startsWith("UTF-32") ? "" : Charset.forName(a).contains(Charset.forName(b)) ? "1" : "0"); return s; });
        o.t("default", () -> Charset.defaultCharset());
        o.t("standard", () -> { boolean x = true; for (Charset c : new Charset[] {StandardCharsets.UTF_8, StandardCharsets.UTF_16, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE, StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1}) x &= Charset.forName(c.name()) == c; return x; });
        o.t("exceptions", () -> { IllegalCharsetNameException a = new IllegalCharsetNameException("x y"); UnsupportedCharsetException b = new UnsupportedCharsetException("nix"); return a + a.getCharsetName() + b + b.getCharsetName() + (a instanceof IllegalArgumentException) + (b instanceof IllegalArgumentException) + new MalformedInputException(3) + new MalformedInputException(3).getInputLength() + new UnmappableCharacterException(2) + new UnmappableCharacterException(2).getInputLength() + new CharacterCodingException() + (new CharacterCodingException() instanceof IOException) + new CoderMalfunctionError(new RuntimeException("why")); });
    }

    static final String TEXT = "a\u00e9\u20ac\u0416\u4e2d\ud83d\ude00\0\ufeffz";
    static void strings(Out o) {
        for (String n : ALL) {
            // One "?" for each half of a pair on Android, one for both in the JDK.
            String t = n.startsWith("U") && !n.startsWith("US") || n.startsWith("w") ? TEXT : "a\u00e9\u20ac\u0416\u4e2d\0\ufeffz";
            o.t("string " + n, () -> { byte[] b = t.getBytes(n), c = t.getBytes(Charset.forName(n)); return hex(b) + Arrays.equals(b, c) + new String(b, n) + new String(b, Charset.forName(n)).equals(new String(b, n)); });
            o.t("string part " + n, () -> { byte[] b = ("xx" + t).getBytes("UTF-16LE"); return new String(b, 4, 8, "UTF-16LE") + new String(b, 4, 8, Charset.forName("UTF-16LE")) + new String(b, 2, 0, n); });
            o.t("string broken " + n, () -> { StringBuilder s = new StringBuilder(); for (String x : new String[] {"\ud83d", "a\ude00", "\ud83dx", "\ude00\ud83d", "ab\ud83d\ud83d\ude00"}) s.append(hex(x.getBytes(n))).append(' '); return n.startsWith("ISO-8859-1") || n.startsWith("US") ? "" : s; });
        }
        o.t("default", () -> hex(TEXT.getBytes()) + new String(TEXT.getBytes()).equals(TEXT) + new String("xaby".getBytes(), 1, 2));
        o.t("high", () -> new String(new byte[] {1, 2, -3}, 4) + new String(new byte[] {1, 2, 3, 4}, 0x20, 1, 2));
        o.t("low", () -> { byte[] b = new byte[5]; "a\u00e9\u20acz".getBytes(1, 4, b, 1); return hex(b); });
        o.t("chars", () -> new String(new char[] {'a', 'b', 'c', 'd'}, 1, 2) + new String(new char[0]) + new String(new char[] {'x'}));
        o.t("points", () -> new String(new int[] {97, 0x20ac, 0x1f600, 0xd800, 98}, 0, 4));
        o.t("points bad", () -> { try { return new String(new int[] {0x110000}, 0, 1); } catch (IllegalArgumentException e) { return "bad"; } });
        o.t("points negative", () -> { try { return new String(new int[] {-1}, 0, 1); } catch (IllegalArgumentException e) { return "bad"; } });
        o.t("builders", () -> new String(new StringBuilder("ab")) + new String(new StringBuffer("cd")) + new String("ef") + new String());
        for (int[] x : new int[][] {{-1, 1}, {0, 5}, {3, 2}, {4, 0}, {5, 0}, {1, -1}, {Integer.MAX_VALUE, 1}, {1, Integer.MAX_VALUE}}) o.t("range " + x[0] + " " + x[1], () -> {
            String s = "";
            for (Out.Part p : new Out.Part[] {() -> new String(new char[4], x[0], x[1]), () -> new String(new byte[4], x[0], x[1]), () -> new String(new byte[4], x[0], x[1], "UTF-8"), () -> new String(new byte[4], x[0], x[1], StandardCharsets.UTF_8), () -> new String(new int[4], x[0], x[1]), () -> new String(new byte[4], 0, x[0], x[1])}) try { s += p.get().toString().length(); } catch (StringIndexOutOfBoundsException e) { s += "range "; }
            return s;
        });
        o.t("nulls", () -> npe(() -> new String((byte[]) null)) + npe(() -> new String((char[]) null)) + npe(() -> new String((String) null)) + npe(() -> new String((byte[]) null, "UTF-8")) + npe(() -> new String(new byte[1], (String) null)) + npe(() -> new String(new byte[1], (Charset) null)) + npe(() -> "a".getBytes((String) null)) + npe(() -> "a".getBytes((Charset) null)));
        o.t("get chars", () -> { char[] c = new char[5]; "abcdef".getChars(1, 4, c, 1); return new String(c); });
        for (int[] x : new int[][] {{-1, 2, 0}, {2, 1, 0}, {0, 7, 0}, {0, 3, 3}, {0, 3, -1}, {6, 6, 5}, {6, 6, 6}}) o.t("get chars range " + x[0] + " " + x[1] + " " + x[2], () -> { try { "abcdef".getChars(x[0], x[1], new char[5], x[2]); } catch (IndexOutOfBoundsException e) { return "range"; } return "ok"; });
        o.t("append", () -> { StringBuilder b = new StringBuilder(); b.append(new char[] {'a', 'b', 'c'}, 1, 2).append(new char[] {'d'}).append("efgh", 1, 3); char[] c = new char[4]; b.getChars(1, 4, c, 0); return b + new String(c); });
        o.t("append range", () -> { try { new StringBuilder().append(new char[3], 2, 2); } catch (IndexOutOfBoundsException e) { return "range"; } return ""; });
    }

    static long hash(String s) { long h = s.length(); for (int i = 0; i < s.length(); i++) h = h * 1000003 + s.charAt(i); return h; }
    /** Every character and every pair of bytes. */
    static void tables(Out o) {
        for (String n : ALL) {
            o.t("all characters " + n, () -> { StringBuilder s = new StringBuilder(); for (int c = 0; c < 0xd800; c++) if (!n.startsWith("w") || c < 0x80 || c >= 0xa0) s.append((char) c); for (int c = 0xe000; c < 0x10000; c++) s.append((char) c); byte[] b = s.toString().getBytes(n); long h = 0; for (byte x : b) h = h * 1000003 + x; return b.length + " " + h; });
            // The two halves of a pair are not where the JDK and ICU agree.
            o.t("all bytes " + n, () -> { byte[] b = new byte[n.startsWith("UTF-16") ? 0xd8 : 256]; for (int i = 0; i < b.length; i++) b[i] = (byte) i; String s = new String(b, n); if (n.startsWith("windows")) { StringBuilder t = new StringBuilder(); for (int i = 0; i < 256; i++) if (s.charAt(i) != '\ufffd' && !(s.charAt(i) >= 128 && s.charAt(i) < 160)) t.append(s.charAt(i)); return t; } return s; });
        }
        for (int first : new int[] {0xc0, 0xc1, 0xc2, 0xdf, 0xe0, 0xe1, 0xef, 0xf0, 0xf1, 0xf4, 0xf5, 0xff, 0x80, 0xbf, 0x41}) o.t("utf-8 after " + Integer.toHexString(first), () -> {
            StringBuilder s = new StringBuilder();
            for (int x = 0; x < 256; x++) for (int y : new int[] {0x41, 0x80, 0xbf, 0xc3, 0xf0}) { if (first == 0xed || x == 0xed) continue; s.append(new String(new byte[] {(byte) first, (byte) x, (byte) y, 0x42}, "UTF-8")).append(new String(new byte[] {(byte) first, (byte) x, (byte) y}, "UTF-8")); }
            return s.length() + " " + hash(s.toString());
        });
        for (String n : new String[] {"UTF-16", "UTF-16BE", "UTF-16LE", "UTF-32", "UTF-32BE", "UTF-32LE"}) for (String h : new String[] {"", "61", "0061", "006100", "00610062", "feff0061", "fffe6100", "fffe", "feff", "fffefffe", "0061fffe0062", "0061feff0062", "dc000061", "0000feff00000061", "fffe000061000000", "00000061", "0000006100", "00110000", "ffffffff", "0000fffe", "0001f600", "00000061000000", "d83dde000061", "3dd800de6100"})
            // The JDK drops a byte order mark here, ICU does not.
            if (!(n.equals("UTF-32BE") && h.startsWith("0000feff") || n.equals("UTF-32LE") && h.startsWith("fffe0000"))) o.t("bytes " + n + " " + h, () -> new String(bytes(h), n));
    }

    static String step(CoderResult r, Buffer in, Buffer out) { return r + "@" + in.position() + "," + out.position() + " "; }
    static void decoders(Out o) {
        for (String n : ALL) o.t("decoder " + n, () -> { CharsetDecoder d = Charset.forName(n).newDecoder(); return d.averageCharsPerByte() + " " + d.maxCharsPerByte() + " " + d.replacement() + d.malformedInputAction() + d.unmappableCharacterAction() + d.isAutoDetecting() + (d.charset() == Charset.forName(n)); });
        o.t("decode whole", () -> StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap("a\u20ac\ud83d\ude00".getBytes("UTF-8"))) + "|" + StandardCharsets.UTF_8.decode(ByteBuffer.wrap(bytes("61ff62"))) + "|" + StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.allocate(0)));
        for (String h : new String[] {"61ff62", "61e282", "80", "f09f98", "c328"}) for (String n : new String[] {"UTF-8", "US-ASCII", "UTF-16BE"}) o.t("decode strictly " + n + " " + h, () -> Charset.forName(n).newDecoder().decode(ByteBuffer.wrap(bytes(h))));
        o.t("steps", () -> { CharsetDecoder d = StandardCharsets.UTF_8.newDecoder(); ByteBuffer in = ByteBuffer.wrap("ab\u20ac\ud83d\ude00z".getBytes("UTF-8")); CharBuffer out = CharBuffer.allocate(2); StringBuilder s = new StringBuilder(); for (int i = 0; i < 9; i++) { CoderResult r = d.decode(in, out, true); s.append(step(r, in, out)); out.flip(); s.append(out).append(' '); out.clear(); if (r.isUnderflow()) break; } return s.append(d.flush(out)); });
        o.t("room for half a pair", () -> { CharsetDecoder d = StandardCharsets.UTF_8.newDecoder(); ByteBuffer in = ByteBuffer.wrap("\ud83d\ude00".getBytes("UTF-8")); CharBuffer out = CharBuffer.allocate(1); return step(d.decode(in, out, true), in, out); });
        o.t("incomplete", () -> { CharsetDecoder d = StandardCharsets.UTF_8.newDecoder(); CharBuffer out = CharBuffer.allocate(9); ByteBuffer in = ByteBuffer.wrap(bytes("61e282")); String s = step(d.decode(in, out, false), in, out); in = ByteBuffer.wrap(bytes("e282")); s += step(d.decode(in, out, true), in, out); return s; });
        o.t("replaced", () -> { CharsetDecoder d = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).replaceWith("<>"); return "" + d.replacement() + d.decode(ByteBuffer.wrap(bytes("61fff09f98e282ac62e2"))); });
        o.t("ignored", () -> StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.IGNORE).decode(ByteBuffer.wrap(bytes("61fff09f98e282ac62e2"))));
        o.t("states", () -> { CharsetDecoder d = StandardCharsets.UTF_8.newDecoder(); CharBuffer out = CharBuffer.allocate(9); StringBuilder s = new StringBuilder(); for (Out.Part p : new Out.Part[] {() -> d.flush(out), () -> d.reset() == d, () -> d.decode(ByteBuffer.allocate(1), out, false), () -> d.flush(out), () -> d.decode(ByteBuffer.allocate(1), out, true), () -> d.decode(ByteBuffer.allocate(1), out, true), () -> d.decode(ByteBuffer.allocate(1), out, false), () -> d.flush(out), () -> d.flush(out), () -> d.decode(ByteBuffer.allocate(1), out, true), () -> d.reset() == d, () -> d.flush(out)}) { Object v; try { v = p.get(); } catch (IllegalStateException e) { v = e.getMessage(); } s.append(v).append(" | "); } return s; });
        o.t("bad replacement", () -> StandardCharsets.UTF_8.newDecoder().replaceWith(""));
        o.t("long replacement", () -> StandardCharsets.UTF_8.newDecoder().replaceWith("abc"));
        o.t("null replacement", () -> { try { StandardCharsets.UTF_8.newDecoder().replaceWith(null); } catch (IllegalArgumentException e) { return e.getMessage(); } return ""; });
        o.t("null action", () -> { try { StandardCharsets.UTF_8.newDecoder().onMalformedInput(null); } catch (IllegalArgumentException e) { return e.getMessage(); } return ""; });
        o.t("detecting", () -> StandardCharsets.UTF_16.newDecoder().isCharsetDetected());
        o.t("detected", () -> StandardCharsets.UTF_8.newDecoder().detectedCharset());
        o.t("used twice", () -> { CharsetDecoder d = StandardCharsets.UTF_16.newDecoder(); return "" + d.decode(ByteBuffer.wrap(bytes("fffe6100"))) + d.decode(ByteBuffer.wrap(bytes("0062"))); });
        o.t("bom in pieces", () -> { CharsetDecoder d = StandardCharsets.UTF_16.newDecoder(); CharBuffer out = CharBuffer.allocate(9); ByteBuffer in = ByteBuffer.wrap(bytes("fffe6100fffe6200")); StringBuilder s = new StringBuilder(); for (int end = 1; end <= 8; end++) { in.limit(end); s.append(step(d.decode(in, out, false), in, out)); } out.flip(); return s.append(out); });
    }
    static void encoders(Out o) {
        for (String n : ALL) o.t("encoder " + n, () -> { CharsetEncoder e = Charset.forName(n).newEncoder(); return (n.equals("UTF-16") || n.equals("UTF-32") ? "" : e.averageBytesPerChar() + " " + e.maxBytesPerChar()) + " " + hex(e.replacement()) + e.malformedInputAction() + e.unmappableCharacterAction() + (e.charset() == Charset.forName(n)); });
        for (String n : ALL) o.t("can encode " + n, () -> { CharsetEncoder e = Charset.forName(n).newEncoder(); StringBuilder s = new StringBuilder(); for (char c : new char[] {'a', '\u00e9', '\u20ac', '\u0416', '\ud83d', '\ude00', '\uffff'}) s.append(e.canEncode(c) ? 1 : 0); for (String c : new String[] {"", "abc", "\u00e9", "\u20ac", "\ud83d\ude00", "\ud83d", "a\ude00"}) s.append(e.canEncode(c) ? 1 : 0); return s; });
        o.t("encode whole", () -> hex(StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap("a\u20ac\ud83d\ude00"))) + "|" + hex(StandardCharsets.UTF_8.encode("a\ud83db")) + "|" + hex(StandardCharsets.UTF_16.encode("a")) + "|" + hex(StandardCharsets.UTF_16.newEncoder().encode(CharBuffer.wrap(""))) + "|" + hex(StandardCharsets.ISO_8859_1.encode(CharBuffer.wrap("a\u20acb"))));
        for (String s : new String[] {"a\ud83db", "a\ude00b", "a\ud83d", "\u20ac", "\ud83d\ude00", "\u0416"}) for (String n : ALL) o.t("encode strictly " + n + " " + s, () -> hex(Charset.forName(n).newEncoder().encode(CharBuffer.wrap(s))));
        o.t("steps", () -> { CharsetEncoder e = StandardCharsets.UTF_8.newEncoder(); CharBuffer in = CharBuffer.wrap("ab\u20ac\ud83d\ude00z"); ByteBuffer out = ByteBuffer.allocate(4); StringBuilder s = new StringBuilder(); for (int i = 0; i < 9; i++) { CoderResult r = e.encode(in, out, true); s.append(step(r, in, out)); out.flip(); s.append(hex(out)).append(' '); out.clear(); if (r.isUnderflow()) break; } return s.append(e.flush(out)); });
        o.t("waits for the other half", () -> { CharsetEncoder e = StandardCharsets.UTF_8.newEncoder(); ByteBuffer out = ByteBuffer.allocate(9); CharBuffer in = CharBuffer.wrap("a\ud83d"); String s = step(e.encode(in, out, false), in, out); in = CharBuffer.wrap("\ud83d"); return s + step(e.encode(in, out, true), in, out); });
        o.t("replaced", () -> { CharsetEncoder e = StandardCharsets.US_ASCII.newEncoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE).replaceWith(new byte[] {'!'}); return hex(e.replacement()) + hex(e.encode(CharBuffer.wrap("a\u20acb\ud83dc\ud83d\ude00d\ud83d"))); });
        o.t("ignored", () -> hex(StandardCharsets.US_ASCII.newEncoder().onMalformedInput(CodingErrorAction.IGNORE).onUnmappableCharacter(CodingErrorAction.IGNORE).encode(CharBuffer.wrap("a\u20acb\ud83dc\ud83d\ude00d\ud83d"))));
        o.t("states", () -> { CharsetEncoder e = StandardCharsets.UTF_8.newEncoder(); ByteBuffer out = ByteBuffer.allocate(9); StringBuilder s = new StringBuilder(); for (Out.Part p : new Out.Part[] {() -> e.flush(out), () -> e.reset() == e, () -> e.encode(CharBuffer.wrap("a"), out, false), () -> e.flush(out), () -> e.encode(CharBuffer.wrap("a"), out, true), () -> e.encode(CharBuffer.wrap("a"), out, false), () -> e.flush(out), () -> e.flush(out), () -> e.encode(CharBuffer.wrap("a"), out, true), () -> e.reset() == e}) { Object v; try { v = p.get(); } catch (IllegalStateException x) { v = x.getMessage(); } s.append(v).append(" | "); } return s; });
        o.t("bad replacement", () -> StandardCharsets.UTF_8.newEncoder().replaceWith(new byte[0]));
        o.t("long replacement", () -> StandardCharsets.ISO_8859_1.newEncoder().replaceWith(new byte[2]));
        o.t("illegal replacement", () -> StandardCharsets.UTF_8.newEncoder().replaceWith(bytes("ff")));
        o.t("legal replacements", () -> { CharsetEncoder e = StandardCharsets.UTF_8.newEncoder(); return "" + e.isLegalReplacement(bytes("3f")) + e.isLegalReplacement(bytes("e282ac")) + e.isLegalReplacement(bytes("e282")) + StandardCharsets.US_ASCII.newEncoder().isLegalReplacement(bytes("80")); });
        o.t("null action", () -> { try { StandardCharsets.UTF_8.newEncoder().onUnmappableCharacter(null); } catch (IllegalArgumentException e) { return e.getMessage(); } return ""; });
        o.t("encoder used twice", () -> { CharsetEncoder e = StandardCharsets.UTF_16.newEncoder(); return hex(e.encode(CharBuffer.wrap("a"))) + hex(e.encode(CharBuffer.wrap("b"))); });
    }
    static void results(Out o) {
        o.t("results", () -> { StringBuilder s = new StringBuilder(); for (CoderResult r : new CoderResult[] {CoderResult.UNDERFLOW, CoderResult.OVERFLOW, CoderResult.malformedForLength(3), CoderResult.unmappableForLength(9)}) { s.append(r).append(r.isError()).append(r.isMalformed()).append(r.isUnmappable()).append(r.isUnderflow()).append(r.isOverflow()); try { s.append(r.length()); } catch (UnsupportedOperationException e) { s.append("no length"); } try { r.throwException(); } catch (Exception e) { s.append(e); } s.append('|'); } return s; });
        o.t("same results", () -> (CoderResult.malformedForLength(2) == CoderResult.malformedForLength(2)) + " " + (CoderResult.unmappableForLength(1) == CoderResult.unmappableForLength(1)));
        o.t("result of 0", () -> CoderResult.malformedForLength(0));
        o.t("result of -1", () -> CoderResult.unmappableForLength(-1));
        o.t("actions", () -> CodingErrorAction.IGNORE + " " + CodingErrorAction.REPLACE + " " + CodingErrorAction.REPORT);
    }
    /** Each step of long conversions through small buffers. */
    static void random(Out o) {
        for (int run = 0; run < 120; run++) {
            seed = run * 15485863 + 9;
            String n = ALL[run % ALL.length];
            byte[] b = new byte[60];
            boolean wide = n.startsWith("UTF-16");
            byte[] good = ((n.startsWith("U") && !n.startsWith("US") ? "\ud83d\ude00" : "") + "a\u00e9\u20acz\u4e2d\ufffe").getBytes(Charset.forName(n));
            // How long half a pair is that stands alone the JDK sees in its own way: only second halves do here.
            if (wide) for (int i = 0; i < b.length; i += 2) { char c = "a\u20ac\u4e2d\udc00\ufeffz".charAt(random(6)); b[i] = (byte) (n.endsWith("LE") ? c : c >> 8); b[i + 1] = (byte) (n.endsWith("LE") ? c >> 8 : c); }
            else for (int i = 0; i < b.length; i++) b[i] = random(6) == 0 ? (byte) random(128) : good[i % good.length];
            CodingErrorAction act = new CodingErrorAction[] {CodingErrorAction.REPORT, CodingErrorAction.REPLACE, CodingErrorAction.IGNORE}[random(3)];
            int in = 1 + random(9), out = 1 + random(5);
            o.t("decode steps " + n + " " + act + in + "/" + out, () -> {
                CharsetDecoder d = Charset.forName(n).newDecoder().onMalformedInput(act).onUnmappableCharacter(act);
                ByteBuffer x = ByteBuffer.wrap(b);
                StringBuilder s = new StringBuilder();
                for (int end = Math.min(in, 60), turn = 0; turn < 300; turn++) {
                    x.limit(end);
                    CharBuffer c = CharBuffer.allocate(out + 1);
                    CoderResult r = d.decode(x, c, end == 60);
                    c.flip();
                    s.append(r.toString().substring(0, 2)).append(r.isError() ? r.length() + "" : "").append('@').append(act == CodingErrorAction.IGNORE && !r.isUnderflow() ? "" : x.position() + "").append(c).append(' ');
                    if (r.isError()) { x.limit(60); x.position(Math.min(60, x.position() + r.length())); x.limit(end = Math.max(end, x.position())); }
                    else if (r.isUnderflow()) { if (end == 60) break; end = Math.min(60, end + in); }
                }
                return s;
            });
            StringBuilder t = new StringBuilder();
            for (int i = 0; i < 40; i++) t.append("ab\u00e9\u20ac\ud83d\ude00\ud83d\ude00\ude00\ud83d\u0416".charAt((i + random(2)) % 11));
            o.t("encode steps " + n + " " + act + in + "/" + out, () -> {
                CharsetEncoder e = Charset.forName(n).newEncoder().onMalformedInput(act).onUnmappableCharacter(act);
                CharBuffer x = CharBuffer.wrap(t);
                StringBuilder s = new StringBuilder();
                for (int end = Math.min(in, 40), turn = 0; turn < 300; turn++) {
                    x.limit(end);
                    ByteBuffer c = ByteBuffer.allocate(out + 4);
                    CoderResult r = e.encode(x, c, end == 40);
                    c.flip();
                    s.append(r.toString().substring(0, 2)).append(r.isError() ? r.length() + "" : "").append('@').append(x.position()).append(hex(c)).append(' ');
                    if (r.isError()) { x.limit(40); x.position(Math.min(40, x.position() + r.length())); x.limit(end = Math.max(end, x.position())); }
                    else if (r.isUnderflow()) { if (end == 40) break; end = Math.min(40, end + in); }
                }
                return s;
            });
        }
    }

    /** Characters as their numbers with a full stop behind each: "97.98." */
    static class Numbers extends Charset {
        Numbers() { super("x-numbers", new String[] {"numbers"}); }
        @Override public boolean contains(Charset c) { return false; }
        @Override public CharsetDecoder newDecoder() {
            return new CharsetDecoder(this, 0.5f, 1) {
                int n;
                @Override protected void implReset() { n = 0; }
                @Override protected CoderResult implFlush(CharBuffer out) { if (n == 0) return CoderResult.UNDERFLOW; if (!out.hasRemaining()) return CoderResult.OVERFLOW; out.put((char) n); n = 0; return CoderResult.UNDERFLOW; }
                @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
                    while (in.hasRemaining()) {
                        int b = in.get(in.position());
                        if (b == '.') { if (!out.hasRemaining()) return CoderResult.OVERFLOW; out.put((char) n); n = 0; } else if (b < '0' || b > '9') return CoderResult.malformedForLength(1); else n = n * 10 + b - '0';
                        in.get();
                    }
                    return CoderResult.UNDERFLOW;
                }
            };
        }
        @Override public CharsetEncoder newEncoder() {
            return new CharsetEncoder(this, 4, 6, new byte[] {'0', '.'}) {
                @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
                    while (in.hasRemaining()) {
                        char c = in.get(in.position());
                        if (c == '!') return CoderResult.unmappableForLength(1);
                        String s = (int) c + ".";
                        if (out.remaining() < s.length()) return CoderResult.OVERFLOW;
                        for (int i = 0; i < s.length(); i++) out.put((byte) s.charAt(i));
                        in.get();
                    }
                    return CoderResult.UNDERFLOW;
                }
            };
        }
    }
    static void own(Out o) {
        Charset c = new Numbers();
        o.t("own", () -> c + " " + c.aliases() + c.isRegistered() + c.canEncode() + c.equals(new Numbers()) + (c.compareTo(StandardCharsets.UTF_8) > 0));
        o.t("own encode", () -> hex(c.encode("ab")) + new String("ab!".getBytes(c), "UTF-8"));
        o.t("own decode", () -> new String("97.98.x99.".getBytes(), c) + c.decode(ByteBuffer.wrap("97.98".getBytes())));
        o.t("own reader", () -> { InputStreamReader r = new InputStreamReader(new ByteArrayInputStream("97.98.x99.8364".getBytes()), c); StringBuilder s = new StringBuilder(); for (int x; (x = r.read()) >= 0;) s.append((char) x); return s; });
        o.t("own writer", () -> { ByteArrayOutputStream a = new ByteArrayOutputStream(); OutputStreamWriter w = new OutputStreamWriter(a, c); w.write("ab"); w.write('!'); w.write("\u20ac"); w.close(); return a; });
        o.t("own strict", () -> c.newEncoder().encode(CharBuffer.wrap("a!")));
        o.t("own name", () -> new Charset("a b", null) { @Override public boolean contains(Charset c) { return false; } @Override public CharsetDecoder newDecoder() { return null; } @Override public CharsetEncoder newEncoder() { return null; } });
        o.t("own broken", () -> { CharsetDecoder d = new CharsetDecoder(c, 1, 1) { @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) { throw new BufferUnderflowException(); } }; try { return d.decode(ByteBuffer.wrap(new byte[2])); } catch (CoderMalfunctionError e) { return e; } });
        for (float[] f : new float[][] {{0, 1}, {1, 0}, {2, 1}, {-1, 1}}) o.t("own rates " + f[0] + " " + f[1], () -> new CharsetDecoder(c, f[0], f[1]) { @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) { return null; } }.averageCharsPerByte());
        o.t("own replacement", () -> new CharsetEncoder(c, 1, 1, new byte[2]) { @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) { return CoderResult.UNDERFLOW; } }.averageBytesPerChar());
    }
    static void buffers(Out o) {
        o.t("read only", () -> { ByteBuffer in = ByteBuffer.wrap(TEXT.getBytes("UTF-8")).asReadOnlyBuffer(); return StandardCharsets.UTF_8.decode(in) + " " + in.remaining(); });
        o.t("read only out", () -> { try { StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.allocate(1), CharBuffer.allocate(1).asReadOnlyBuffer(), true); } catch (ReadOnlyBufferException e) { return "read only"; } return ""; });
        o.t("direct", () -> { ByteBuffer d = ByteBuffer.allocateDirect(40); CharsetEncoder e = StandardCharsets.UTF_8.newEncoder(); CharBuffer in = CharBuffer.wrap(TEXT); String s = step(e.encode(in, d, true), in, d); d.flip(); return s + StandardCharsets.UTF_8.decode(d); });
        o.t("slices", () -> { ByteBuffer b = ByteBuffer.wrap("xxabcxx".getBytes()); b.position(2).limit(5); ByteBuffer c = b.slice(); c.get(); CharBuffer out = CharBuffer.wrap(new char[9], 3, 4); CoderResult r = StandardCharsets.UTF_8.newDecoder().decode(c, out, true); return step(r, c, out) + out.array()[3] + out.array()[4]; });
        o.t("large read only", () -> { StringBuilder s = new StringBuilder(); for (int i = 0; i < 30000; i++) s.append("\u20acx\ud83d\ude00".charAt(i % 4)); ByteBuffer in = ByteBuffer.wrap(s.toString().getBytes("UTF-8")).asReadOnlyBuffer(); return StandardCharsets.UTF_8.decode(in).toString().equals(s.toString()) + " " + in.remaining() + StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(s).asReadOnlyBuffer()).remaining(); });
    }
}
