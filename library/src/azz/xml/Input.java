package azz.xml;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UnsupportedEncodingException;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.util.Arrays;
import org.xml.sax.InputSource;

/** The characters of a document, whose encoding is found out if nobody says it. */
public final class Input {
    final Reader reader;
    final String encoding;

    /** With `exact`, bytes that are not text in this encoding are a mistake; otherwise there is a sign in their place. */
    Input(InputStream in, String given, boolean exact) throws IOException {
        byte[] b = new byte[4];
        int n = fill(in, b, 0, 4), skip = 0;
        String found = null;
        int first = n < 4 ? 0 : b[0] << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255, two = n < 2 ? 0 : (b[0] & 255) << 8 | b[1] & 255;
        if (n >= 3 && two == 0xefbb && b[2] == (byte) 0xbf) { found = "UTF-8"; skip = 3; }
        else if (first == 0xfeff) { found = "UTF-32BE"; skip = 4; }
        else if (first == 0xfffe0000) { found = "UTF-32LE"; skip = 4; }
        else if (two == 0xfeff) { found = "UTF-16BE"; skip = 2; }
        else if (two == 0xfffe) { found = "UTF-16LE"; skip = 2; }
        else if (given != null) found = given;
        else if (first == 0x3c) found = "UTF-32BE";
        else if (first == 0x3c000000) found = "UTF-32LE";
        else if (first >>> 16 == 0x3c) found = "UTF-16BE";
        else if (first >>> 24 == 0x3c && (first >> 16 & 255) == 0) found = "UTF-16LE";
        else if (first == 0x3c3f786d) {
            // <?xm: the bytes up to the end of the declaration are ASCII.
            while (n < 2048 && !ends(b, n)) { if (n == b.length) b = Arrays.copyOf(b, n * 2); int k = in.read(b, n, b.length - n); if (k < 0) break; n += k; }
            found = declared(b, n);
        }
        encoding = found == null ? "UTF-8" : found;
        InputStream all = new Head(b, skip, n, in);
        reader = exact ? new InputStreamReader(all, charset(encoding).newDecoder().onMalformedInput(CodingErrorAction.REPORT)) : new InputStreamReader(all, encoding);
    }
    private static Charset charset(String name) throws UnsupportedEncodingException {
        try { return Charset.forName(name); } catch (IllegalArgumentException e) { throw new UnsupportedEncodingException(name); }
    }
    private static int fill(InputStream in, byte[] b, int n, int to) throws IOException { for (int k; n < to && (k = in.read(b, n, to - n)) >= 0; n += k); return n; }
    private static boolean ends(byte[] b, int n) { for (int i = 4; i < n; i++) if (b[i] == '>') return true; return false; }
    /** What encoding="..." says in the first line. */
    private static String declared(byte[] b, int n) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n && b[i] != '>'; i++) s.append((char) (b[i] & 255));
        int i = s.indexOf("encoding");
        if (i < 0) return null;
        for (i += 8; i < s.length() && (s.charAt(i) <= ' ' || s.charAt(i) == '='); i++);
        if (i == s.length() || s.charAt(i) != '"' && s.charAt(i) != '\'') return null;
        int to = s.indexOf(String.valueOf(s.charAt(i)), i + 1);
        if (to < 0) return null;
        String e = s.substring(i + 1, to);
        // It was readable as ASCII, so these are not true.
        return e.regionMatches(true, 0, "UTF-16", 0, 6) || e.regionMatches(true, 0, "UTF-32", 0, 6) ? null : e;
    }
    /** A stream whose first bytes were read already. */
    private static final class Head extends InputStream {
        private final byte[] b;
        private final InputStream rest;
        private int at;
        private final int n;
        Head(byte[] b, int at, int n, InputStream rest) { this.b = b; this.at = at; this.n = n; this.rest = rest; }
        @Override public int read() throws IOException { return at < n ? b[at++] & 255 : rest.read(); }
        @Override public int read(byte[] to, int off, int len) throws IOException {
            if (at == n) return rest.read(to, off, len);
            int k = Math.min(len, n - at);
            System.arraycopy(b, at, to, off, k);
            at += k;
            return k;
        }
        @Override public int available() throws IOException { return at < n ? n - at : rest.available(); }
        @Override public void close() throws IOException { rest.close(); }
    }

    /** Gives the parser what an InputSource names. */
    static void open(PullParser p, InputSource s) throws IOException, org.xmlpull.v1.XmlPullParserException {
        if (s.getCharacterStream() != null) p.setInput(s.getCharacterStream());
        else if (s.getByteStream() != null) p.setInput(s.getByteStream(), s.getEncoding());
        else if (s.getSystemId() != null) p.setInput(open(s.getSystemId()), s.getEncoding());
        else throw p.error("InputSource needs a stream, reader or URI");
    }
    /** Reads the text of an entity that the app gives for an address in the document. */
    static void load(PullParser p, Dtd.Entity e, InputSource s) throws IOException, org.xmlpull.v1.XmlPullParserException {
        if (s.getCharacterStream() == null && s.getByteStream() == null) { e.text = new char[0]; return; }
        try (PullParser q = new PullParser()) {
            // Its declaration has no version.
            q.strict = q.relaxed = true;
            q.exact = p.exact;
            open(q, s);
            q.declaration();
            while (q.fill()) if (q.end > 8_000_000) throw p.error(PullParser.TOO_MUCH, "Too much text from entities");
            e.text = Arrays.copyOfRange(q.b, q.pos, q.end);
        }
    }
    /** What the app itself names is opened, unlike what a document names. */
    static InputStream open(String address) throws IOException {
        String path = path(address);
        return path != null ? new FileInputStream(path) : new URL(address).openStream();
    }
    /** The path of a file: address; null for another one. */
    static String path(String address) {
        if (!address.regionMatches(true, 0, "file:", 0, 5)) return null;
        String s = address.substring(5);
        if (s.startsWith("//")) { int slash = s.indexOf('/', 2); s = slash < 0 ? "/" : s.substring(slash); }
        if (s.indexOf('%') < 0) return s;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int i = 0; i < b.length; i++) {
            int hi = b[i] == '%' && i + 2 < b.length ? Character.digit((char) b[i + 1], 16) : -1, lo = hi < 0 ? -1 : Character.digit((char) b[i + 2], 16);
            if (lo < 0) o.write(b[i]); else { o.write(hi << 4 | lo); i += 2; }
        }
        return new String(o.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }
    /** The address of a file. */
    public static String address(File f) {
        StringBuilder s = new StringBuilder("file:");
        for (byte b : f.getAbsolutePath().getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            if (b >= '0' && b <= '9' || b >= 'a' && b <= 'z' || b >= 'A' && b <= 'Z' || "/-_.!~*'()@&=+$,:".indexOf(b) >= 0 && b > 0) s.append((char) b);
            else s.append('%').append("0123456789ABCDEF".charAt(b >> 4 & 15)).append("0123456789ABCDEF".charAt(b & 15));
        }
        return s.toString();
    }
    /** An object of a class that the app names. */
    public static Object make(String name, ClassLoader loader) throws ReflectiveOperationException {
        if (loader == null) loader = Thread.currentThread().getContextClassLoader();
        return (loader == null ? Class.forName(name) : loader.loadClass(name)).newInstance();
    }
}
