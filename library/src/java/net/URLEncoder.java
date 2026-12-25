package java.net;

import azz.http.Escapes;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;

/** Text as forms send it. */
public class URLEncoder {
    private URLEncoder() { }
    @Deprecated public static String encode(String s) { return encode(s, StandardCharsets.UTF_8); }
    public static String encode(String s, String charset) throws UnsupportedEncodingException { return encode(s, charset(charset)); }
    static Charset charset(String name) throws UnsupportedEncodingException {
        if (name == null) throw new NullPointerException("charsetName");
        try { return Charset.forName(name); } catch (IllegalCharsetNameException | UnsupportedCharsetException e) { throw new UnsupportedEncodingException(name); }
    }
    private static boolean plain(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '_' || c == '.' || c == '*'; }
    public static String encode(String s, Charset charset) {
        if (charset == null) throw new NullPointerException("charset");
        StringBuilder b = null;
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (plain(c)) { if (b != null) b.append(c); continue; }
            if (b == null) b = new StringBuilder(n + n / 2 + 8).append(s, 0, i);
            if (c == ' ') { b.append('+'); continue; }
            int from = i;
            while (i + 1 < n && s.charAt(i + 1) != ' ' && !plain(s.charAt(i + 1))) i++;
            Escapes.put(b, s.substring(from, i + 1).getBytes(charset));
        }
        return b == null ? s : b.toString();
    }
}
