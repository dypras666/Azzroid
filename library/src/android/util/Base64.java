package android.util;

import azz.Crypt;
import java.nio.charset.StandardCharsets;

/** Bytes as letters and digits, as Android has had it from the start. */
public class Base64 {
    public static final int DEFAULT = 0, NO_PADDING = 1, NO_WRAP = 2, CRLF = 4, URL_SAFE = 8, NO_CLOSE = 16;
    private static final byte[] LF = {'\n'}, CR_LF = {'\r', '\n'};
    private Base64() { }

    public static byte[] decode(String str, int flags) { return decode(str.getBytes(StandardCharsets.UTF_8), flags); }
    public static byte[] decode(byte[] input, int flags) { return decode(input, 0, input.length, flags); }
    public static byte[] decode(byte[] input, int offset, int len, int flags) { return Crypt.skim64(input, offset, len, (flags & URL_SAFE) != 0); }
    public static String encodeToString(byte[] input, int flags) { return new String(encode(input, flags), StandardCharsets.US_ASCII); }
    public static String encodeToString(byte[] input, int offset, int len, int flags) { return new String(encode(input, offset, len, flags), StandardCharsets.US_ASCII); }
    public static byte[] encode(byte[] input, int flags) { return encode(input, 0, input.length, flags); }
    public static byte[] encode(byte[] input, int offset, int len, int flags) {
        int how = ((flags & NO_PADDING) != 0 ? 1 : 0) | ((flags & URL_SAFE) != 0 ? 2 : 0);
        if ((flags & NO_WRAP) != 0) return Crypt.encode64(input, offset, len, how, 0, null);
        // The last line ends like the others.
        byte[] end = (flags & CRLF) != 0 ? CR_LF : LF, b = Crypt.encode64(input, offset, len, how, 76, end);
        if (b.length == 0) return b;
        byte[] all = java.util.Arrays.copyOf(b, b.length + end.length);
        System.arraycopy(end, 0, all, b.length, end.length);
        return all;
    }
}
