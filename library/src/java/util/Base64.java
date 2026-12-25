package java.util;

import azz.Crypt;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Bytes as letters and digits. */
public class Base64 {
    private static final byte[] CRLF = {'\r', '\n'};
    private static final Encoder BASIC = new Encoder(0, 0, null), URL = new Encoder(2, 0, null), MIME = new Encoder(0, 76, CRLF);
    private static final Decoder FROM_BASIC = new Decoder(0), FROM_URL = new Decoder(1), FROM_MIME = new Decoder(2);
    private Base64() { }

    public static Encoder getEncoder() { return BASIC; }
    public static Encoder getUrlEncoder() { return URL; }
    public static Encoder getMimeEncoder() { return MIME; }
    public static Encoder getMimeEncoder(int lineLength, byte[] lineSeparator) {
        if (lineSeparator == null) throw new NullPointerException();
        for (byte b : lineSeparator) if (b >= 'A' && b <= 'Z' || b >= 'a' && b <= 'z' || b >= '0' && b <= '9' || b == '+' || b == '/' || b == '=') throw new IllegalArgumentException("Illegal base64 line separator character 0x" + Integer.toString(b, 16));
        return lineLength < 4 ? BASIC : new Encoder(0, lineLength & ~3, lineSeparator);
    }
    public static Decoder getDecoder() { return FROM_BASIC; }
    public static Decoder getUrlDecoder() { return FROM_URL; }
    public static Decoder getMimeDecoder() { return FROM_MIME; }

    public static class Encoder {
        private final int how, line;
        private final byte[] separator;
        private Encoder(int how, int line, byte[] separator) { this.how = how; this.line = line; this.separator = separator; }

        public byte[] encode(byte[] src) { return Crypt.encode64(src, 0, src.length, how, line, separator); }
        public int encode(byte[] src, byte[] dst) {
            byte[] b = encode(src);
            if (dst.length < b.length) throw new IllegalArgumentException("Output byte array is too small for encoding all input bytes");
            System.arraycopy(b, 0, dst, 0, b.length);
            return b.length;
        }
        public String encodeToString(byte[] src) { return new String(encode(src), StandardCharsets.ISO_8859_1); }
        public ByteBuffer encode(ByteBuffer buffer) { byte[] b = new byte[buffer.remaining()]; buffer.get(b); return ByteBuffer.wrap(encode(b)); }
        public Encoder withoutPadding() { return (how & 1) != 0 ? this : new Encoder(how | 1, line, separator); }
    }
    public static class Decoder {
        private final int how;
        private Decoder(int how) { this.how = how; }

        public byte[] decode(byte[] src) { return Crypt.decode64(src, 0, src.length, how); }
        public byte[] decode(String src) { return decode(src.getBytes(StandardCharsets.ISO_8859_1)); }
        public int decode(byte[] src, byte[] dst) {
            byte[] b = decode(src);
            if (dst.length < b.length) throw new IllegalArgumentException("Output byte array is too small for decoding all input bytes");
            System.arraycopy(b, 0, dst, 0, b.length);
            return b.length;
        }
        public ByteBuffer decode(ByteBuffer buffer) {
            int at = buffer.position();
            byte[] b = new byte[buffer.remaining()];
            buffer.get(b);
            try { return ByteBuffer.wrap(decode(b)); } catch (IllegalArgumentException e) { buffer.position(at); throw e; }
        }
    }
}
