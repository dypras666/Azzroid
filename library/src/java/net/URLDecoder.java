package java.net;

import azz.http.Escapes;
import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Text from what forms send. */
public class URLDecoder {
    @Deprecated public static String decode(String s) { return decode(s, StandardCharsets.UTF_8); }
    public static String decode(String s, String charset) throws UnsupportedEncodingException {
        if (charset.isEmpty()) throw new UnsupportedEncodingException("URLDecoder: empty string enc parameter");
        return decode(s, URLEncoder.charset(charset));
    }
    public static String decode(String s, Charset charset) {
        if (charset == null) throw new NullPointerException("Charset");
        return Escapes.decode(s, charset, true, true);
    }
}
