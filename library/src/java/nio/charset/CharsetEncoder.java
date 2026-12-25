package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Makes bytes of text that comes in pieces. */
public abstract class CharsetEncoder {
    private static final int RESET = 0, CODING = 1, END = 2, FLUSHED = 3;

    private final Charset charset;
    private final float average, max;
    private byte[] replacement;
    private CodingErrorAction malformed = CodingErrorAction.REPORT, unmappable = CodingErrorAction.REPORT;
    private int state = RESET;

    protected CharsetEncoder(Charset cs, float averageBytesPerChar, float maxBytesPerChar) { this(cs, averageBytesPerChar, maxBytesPerChar, new byte[] {'?'}); }
    protected CharsetEncoder(Charset cs, float averageBytesPerChar, float maxBytesPerChar, byte[] replacement) {
        if (averageBytesPerChar <= 0) throw new IllegalArgumentException("Non-positive averageBytesPerChar");
        if (maxBytesPerChar <= 0) throw new IllegalArgumentException("Non-positive maxBytesPerChar");
        if (averageBytesPerChar > maxBytesPerChar) throw new IllegalArgumentException("averageBytesPerChar exceeds maxBytesPerChar");
        charset = cs;
        average = averageBytesPerChar;
        max = maxBytesPerChar;
        // The ones of azz.Coded are right, and asking a decoder for each would take long.
        if (cs instanceof azz.Coded) this.replacement = replacement; else replaceWith(replacement);
    }

    public final Charset charset() { return charset; }
    public final float averageBytesPerChar() { return average; }
    public final float maxBytesPerChar() { return max; }

    public final byte[] replacement() { return replacement.clone(); }
    public final CharsetEncoder replaceWith(byte[] b) {
        if (b == null) throw new IllegalArgumentException("Null replacement");
        if (b.length == 0) throw new IllegalArgumentException("Empty replacement");
        if (b.length > max) throw new IllegalArgumentException("Replacement too long");
        if (!isLegalReplacement(b)) throw new IllegalArgumentException("Illegal replacement");
        replacement = b.clone();
        implReplaceWith(replacement);
        return this;
    }
    protected void implReplaceWith(byte[] b) {}
    /** Whether the charset can read it itself. */
    public boolean isLegalReplacement(byte[] b) {
        CharBuffer out = CharBuffer.allocate((int) Math.ceil(b.length * charset.newDecoder().maxCharsPerByte()));
        return !charset.newDecoder().decode(ByteBuffer.wrap(b), out, true).isError();
    }

    public CodingErrorAction malformedInputAction() { return malformed; }
    public final CharsetEncoder onMalformedInput(CodingErrorAction a) {
        if (a == null) throw new IllegalArgumentException("Null action");
        malformed = a;
        implOnMalformedInput(a);
        return this;
    }
    protected void implOnMalformedInput(CodingErrorAction a) {}
    public CodingErrorAction unmappableCharacterAction() { return unmappable; }
    public final CharsetEncoder onUnmappableCharacter(CodingErrorAction a) {
        if (a == null) throw new IllegalArgumentException("Null action");
        unmappable = a;
        implOnUnmappableCharacter(a);
        return this;
    }
    protected void implOnUnmappableCharacter(CodingErrorAction a) {}

    public final CharsetEncoder reset() {
        implReset();
        state = RESET;
        return this;
    }
    protected void implReset() {}

    public final CoderResult encode(CharBuffer in, ByteBuffer out, boolean endOfInput) {
        int next = endOfInput ? END : CODING;
        if (state == FLUSHED || state == END && !endOfInput) throw CharsetDecoder.wrongTime(state, next);
        state = next;
        for (;;) {
            CoderResult r;
            try { r = encodeLoop(in, out); } catch (RuntimeException e) { throw new CoderMalfunctionError(e); }
            if (r.isOverflow()) return r;
            if (r.isUnderflow()) {
                if (!endOfInput || !in.hasRemaining()) return r;
                r = CoderResult.malformedForLength(in.remaining());
            }
            CodingErrorAction a = r.isMalformed() ? malformed : unmappable;
            if (a == CodingErrorAction.REPORT) return r;
            if (a == CodingErrorAction.REPLACE) {
                if (out.remaining() < replacement.length) return CoderResult.OVERFLOW;
                out.put(replacement);
            }
            in.position(in.position() + r.length());
        }
    }
    protected abstract CoderResult encodeLoop(CharBuffer in, ByteBuffer out);

    public final CoderResult flush(ByteBuffer out) {
        if (state == FLUSHED) return CoderResult.UNDERFLOW;
        if (state != END) throw CharsetDecoder.wrongTime(state, FLUSHED);
        CoderResult r = implFlush(out);
        if (r.isUnderflow()) state = FLUSHED;
        return r;
    }
    protected CoderResult implFlush(ByteBuffer out) { return CoderResult.UNDERFLOW; }

    /** All of it at once. */
    public final ByteBuffer encode(CharBuffer in) throws CharacterCodingException {
        ByteBuffer out = ByteBuffer.allocate((int) (in.remaining() * average));
        if (!in.hasRemaining()) return out;
        reset();
        for (;;) {
            CoderResult r = in.hasRemaining() ? encode(in, out, true) : CoderResult.UNDERFLOW;
            if (r.isUnderflow()) r = flush(out);
            if (r.isUnderflow()) break;
            if (!r.isOverflow()) r.throwException();
            ByteBuffer more = ByteBuffer.allocate(out.capacity() * 2 + 1);
            out.flip();
            more.put(out.array(), out.arrayOffset(), out.limit());
            out = more;
        }
        out.flip();
        return out;
    }

    public boolean canEncode(char c) { return canEncode(String.valueOf(c)); }
    public boolean canEncode(CharSequence s) {
        if (state == FLUSHED) reset(); else if (state != RESET) throw CharsetDecoder.wrongTime(state, CODING);
        CodingErrorAction m = malformed, u = unmappable;
        try {
            onMalformedInput(CodingErrorAction.REPORT);
            onUnmappableCharacter(CodingErrorAction.REPORT);
            encode(CharBuffer.wrap(s));
            return true;
        } catch (CharacterCodingException e) { return false; } finally {
            onMalformedInput(m);
            onUnmappableCharacter(u);
            reset();
        }
    }
}
