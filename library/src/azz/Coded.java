package azz;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;

/** The charsets that src/rt/charset.rs knows. */
public final class Coded extends Charset {
    private static final int UTF_16 = 7, UTF_16LE = 9, UTF_32 = 10, UTF_32LE = 12;
    /** Its number there. The natives of String read it, too. */
    public final int code;

    public Coded(int code, String name, String[] aliases) { super(name, aliases); this.code = code; }

    /** Whether a byte below 128 always is the character with this number. */
    public boolean ascii() { return code < UTF_16; }
    @Override public boolean contains(Charset c) { return c instanceof Coded && (code == 0 || code >= UTF_16 || c == this || ((Coded) c).code == 1); }
    @Override public CharsetDecoder newDecoder() { return new In(this); }
    @Override public CharsetEncoder newEncoder() { return new Out(this); }

    /** What the natives say, for others. */
    static CoderResult result(int r) {
        if (r == Text.USED) return CoderResult.UNDERFLOW;
        if (r == Text.FULL) return CoderResult.OVERFLOW;
        return (r & 3) == Text.BAD ? CoderResult.malformedForLength(r >> 2) : CoderResult.unmappableForLength(r >> 2);
    }

    static final class In extends CharsetDecoder {
        private final int[] s = new int[3];

        In(Coded c) { super(c, c.code < UTF_16 ? 1 : c.code < UTF_32 ? 0.5f : 0.25f, 1); implReset(); }

        @Override protected void implReset() { s[2] = ((Coded) charset()).code; }
        @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
            for (;;) {
                int n = in.remaining(), room = out.remaining();
                byte[] b;
                // A buffer that hides its array is read in parts.
                if (in.hasArray()) { b = in.array(); s[0] = in.arrayOffset() + in.position(); } else { b = new byte[n = Math.min(n, 8192)]; in.duplicate().get(b); s[0] = 0; }
                char[] c;
                if (out.hasArray()) { c = out.array(); s[1] = out.arrayOffset() + out.position(); } else { c = new char[room = Math.min(room, 8192)]; s[1] = 0; }
                int from = s[0], to = s[1];
                int r = Text.decode(s, b, from + n, c, to + room, false);
                in.position(in.position() + s[0] - from);
                if (out.hasArray()) out.position(out.position() + s[1] - to); else out.put(c, 0, s[1]);
                if (r > Text.FULL || (r == Text.USED ? in.remaining() == n - (s[0] - from) : out.remaining() < 2) || s[0] == from) return result(r);
            }
        }
    }

    static final class Out extends CharsetEncoder {
        private final int[] s = new int[3];

        Out(Coded c) { super(c, c.code == 0 ? 1.1f : c.code < UTF_16 ? 1 : c.code < UTF_32 ? 2 : 4, c.code == 0 ? 3 : c.code < UTF_16 ? 1 : c.code == UTF_16 || c.code >= UTF_32 ? 4 : 2, substitute(c.code)); implReset(); }

        private static byte[] substitute(int code) {
            if (code < UTF_16) return new byte[] {'?'};
            if (code < UTF_32) return code == UTF_16LE ? new byte[] {-3, -1} : new byte[] {-1, -3};
            return code == UTF_32LE ? new byte[] {-3, -1, 0, 0} : new byte[] {0, 0, -1, -3};
        }
        @Override protected void implReset() { s[2] = ((Coded) charset()).code; }
        @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
            for (;;) {
                int n = in.remaining(), room = out.remaining();
                char[] c;
                if (in.hasArray()) { c = in.array(); s[0] = in.arrayOffset() + in.position(); } else { c = new char[n = Math.min(n, 8192)]; in.duplicate().get(c); s[0] = 0; }
                byte[] b;
                if (out.hasArray()) { b = out.array(); s[1] = out.arrayOffset() + out.position(); } else { b = new byte[room = Math.min(room, 8192)]; s[1] = 0; }
                int from = s[0], to = s[1];
                int r = Text.encode(s, c, from + n, b, to + room, false);
                in.position(in.position() + s[0] - from);
                if (out.hasArray()) out.position(out.position() + s[1] - to); else out.put(b, 0, s[1]);
                if (r > Text.FULL || (r == Text.USED ? in.remaining() == n - (s[0] - from) : out.remaining() < 4) || s[0] == from) return result(r);
            }
        }
    }
}
