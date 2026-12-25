package java.nio.charset;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;

/** Makes text of bytes that come in pieces. */
public abstract class CharsetDecoder {
    private static final int RESET = 0, CODING = 1, END = 2, FLUSHED = 3;

    private final Charset charset;
    private final float average, max;
    private String replacement = "\uFFFD";
    private CodingErrorAction malformed = CodingErrorAction.REPORT, unmappable = CodingErrorAction.REPORT;
    private int state = RESET;

    protected CharsetDecoder(Charset cs, float averageCharsPerByte, float maxCharsPerByte) {
        if (averageCharsPerByte <= 0) throw new IllegalArgumentException("Non-positive averageCharsPerByte");
        if (maxCharsPerByte <= 0) throw new IllegalArgumentException("Non-positive maxCharsPerByte");
        if (averageCharsPerByte > maxCharsPerByte) throw new IllegalArgumentException("averageCharsPerByte exceeds maxCharsPerByte");
        charset = cs;
        average = averageCharsPerByte;
        max = maxCharsPerByte;
    }

    /** What an object that is in the state `from` says when it is asked for the state `to` too early or too late. */
    static IllegalStateException wrongTime(int from, int to) {
        String[] names = {"RESET", "CODING", "CODING_END", "FLUSHED"};
        return new IllegalStateException("Current state = " + names[from] + ", new state = " + names[to]);
    }

    public final Charset charset() { return charset; }
    public final float averageCharsPerByte() { return average; }
    public final float maxCharsPerByte() { return max; }

    public final String replacement() { return replacement; }
    public final CharsetDecoder replaceWith(String s) {
        if (s == null) throw new IllegalArgumentException("Null replacement");
        if (s.isEmpty()) throw new IllegalArgumentException("Empty replacement");
        if (s.length() > max) throw new IllegalArgumentException("Replacement too long");
        replacement = s;
        implReplaceWith(s);
        return this;
    }
    protected void implReplaceWith(String s) {}

    public CodingErrorAction malformedInputAction() { return malformed; }
    public final CharsetDecoder onMalformedInput(CodingErrorAction a) {
        if (a == null) throw new IllegalArgumentException("Null action");
        malformed = a;
        implOnMalformedInput(a);
        return this;
    }
    protected void implOnMalformedInput(CodingErrorAction a) {}
    public CodingErrorAction unmappableCharacterAction() { return unmappable; }
    public final CharsetDecoder onUnmappableCharacter(CodingErrorAction a) {
        if (a == null) throw new IllegalArgumentException("Null action");
        unmappable = a;
        implOnUnmappableCharacter(a);
        return this;
    }
    protected void implOnUnmappableCharacter(CodingErrorAction a) {}

    public final CharsetDecoder reset() {
        implReset();
        state = RESET;
        return this;
    }
    protected void implReset() {}

    public final CoderResult decode(ByteBuffer in, CharBuffer out, boolean endOfInput) {
        int next = endOfInput ? END : CODING;
        if (state == FLUSHED || state == END && !endOfInput) throw wrongTime(state, next);
        state = next;
        for (;;) {
            CoderResult r;
            try { r = decodeLoop(in, out); } catch (RuntimeException e) { throw new CoderMalfunctionError(e); }
            if (r.isOverflow()) return r;
            if (r.isUnderflow()) {
                if (!endOfInput || !in.hasRemaining()) return r;
                // The rest is the beginning of a character that never ends.
                r = CoderResult.malformedForLength(in.remaining());
            }
            CodingErrorAction a = r.isMalformed() ? malformed : unmappable;
            if (a == CodingErrorAction.REPORT) return r;
            if (a == CodingErrorAction.REPLACE) {
                if (out.remaining() < replacement.length()) return CoderResult.OVERFLOW;
                out.put(replacement);
            }
            in.position(in.position() + r.length());
        }
    }
    protected abstract CoderResult decodeLoop(ByteBuffer in, CharBuffer out);

    public final CoderResult flush(CharBuffer out) {
        if (state == FLUSHED) return CoderResult.UNDERFLOW;
        if (state != END) throw wrongTime(state, FLUSHED);
        CoderResult r = implFlush(out);
        if (r.isUnderflow()) state = FLUSHED;
        return r;
    }
    protected CoderResult implFlush(CharBuffer out) { return CoderResult.UNDERFLOW; }

    /** All of it at once. */
    public final CharBuffer decode(ByteBuffer in) throws CharacterCodingException {
        CharBuffer out = CharBuffer.allocate((int) (in.remaining() * average));
        if (!in.hasRemaining()) return out;
        reset();
        for (;;) {
            CoderResult r = in.hasRemaining() ? decode(in, out, true) : CoderResult.UNDERFLOW;
            if (r.isUnderflow()) r = flush(out);
            if (r.isUnderflow()) break;
            if (!r.isOverflow()) r.throwException();
            CharBuffer more = CharBuffer.allocate(out.capacity() * 2 + 1);
            out.flip();
            more.put(out.array(), out.arrayOffset(), out.limit());
            out = more;
        }
        out.flip();
        return out;
    }

    public boolean isAutoDetecting() { return false; }
    public boolean isCharsetDetected() { throw new UnsupportedOperationException(); }
    public Charset detectedCharset() { throw new UnsupportedOperationException(); }
}
