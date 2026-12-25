package azz.http;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Bytes written as %41. */
public final class Escapes {
    public static void put(StringBuilder to, byte[] bytes) { for (byte b : bytes) to.append('%').append("0123456789ABCDEF".charAt(b >> 4 & 15)).append("0123456789ABCDEF".charAt(b & 15)); }
    /** The digit there, or -1. */
    static int hex(String s, int i) { return i < s.length() && s.charAt(i) < 128 ? Character.digit(s.charAt(i), 16) : -1; }
    /** Is this a % with two digits after it? */
    public static boolean at(String s, int i) { return s.charAt(i) == '%' && hex(s, i + 1) >= 0 && hex(s, i + 2) >= 0; }

    /** What is not an escape stays, whatever it is. */
    public static String decode(String s) { return s.indexOf('%') < 0 ? s : decode(s, StandardCharsets.UTF_8, false, false); }
    /** If `form`, + is a space. If `strict`, a % without its digits is a mistake. */
    public static String decode(String s, Charset set, boolean form, boolean strict) {
        StringBuilder b = null;
        byte[] x = null;
        for (int i = 0, n = s.length(); i < n; ) {
            char c = s.charAt(i);
            boolean escape = c == '%' && at(s, i);
            if (c == '%' && !escape && strict) throw new IllegalArgumentException(i + 2 >= n ? "URLDecoder: Incomplete trailing escape (%) pattern" : "URLDecoder: Illegal hex characters in escape (%) pattern : " + s.substring(i, i + 3));
            if (b == null && (escape || form && c == '+')) b = new StringBuilder(n).append(s, 0, i);
            if (!escape) { if (b != null) b.append(form && c == '+' ? ' ' : c); i++; continue; }
            if (x == null) x = new byte[(n - i) / 3];
            int k = 0;
            for (; i < n && at(s, i); i += 3) x[k++] = (byte) (hex(s, i + 1) << 4 | hex(s, i + 2));
            b.append(new String(x, 0, k, set));
        }
        return b == null ? s : b.toString();
    }
    /** What a server may get: visible ASCII, the rest as escapes of UTF-8. Escapes that are there stay, line ends go. */
    public static String encode(String s, String not) {
        StringBuilder b = null;
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (c > 32 && c < 127 && not.indexOf(c) < 0) { if (b != null) b.append(c); continue; }
            if (b == null) b = new StringBuilder(n + 16).append(s, 0, i);
            if (c == '\t' || c == '\n' || c == '\f' || c == '\r') continue;
            int from = i;
            while (c > 127 && i + 1 < n && s.charAt(i + 1) > 127) i++;
            put(b, s.substring(from, i + 1).getBytes(StandardCharsets.UTF_8));
        }
        return b == null ? s : b.toString();
    }
}
