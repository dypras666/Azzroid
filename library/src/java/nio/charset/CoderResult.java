package java.nio.charset;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;

/** Why a decoder or an encoder stopped. */
public class CoderResult {
    public static final CoderResult UNDERFLOW = new CoderResult("UNDERFLOW", 0);
    public static final CoderResult OVERFLOW = new CoderResult("OVERFLOW", 0);
    /** The short ones, which are the usual ones: there is only one of each. */
    private static final CoderResult[] malformed = new CoderResult[4], unmappable = new CoderResult[4];

    private final String kind;
    private final int length;
    private CoderResult(String kind, int length) { this.kind = kind; this.length = length; }

    private static CoderResult of(CoderResult[] seen, String kind, int length) {
        if (length <= 0) throw new IllegalArgumentException("Non-positive length");
        if (length > seen.length) return new CoderResult(kind, length);
        CoderResult r = seen[length - 1];
        if (r == null) seen[length - 1] = r = new CoderResult(kind, length);
        return r;
    }
    public static CoderResult malformedForLength(int length) { return of(malformed, "MALFORMED", length); }
    public static CoderResult unmappableForLength(int length) { return of(unmappable, "UNMAPPABLE", length); }

    public boolean isUnderflow() { return this == UNDERFLOW; }
    public boolean isOverflow() { return this == OVERFLOW; }
    public boolean isError() { return length > 0; }
    public boolean isMalformed() { return kind == "MALFORMED"; }
    public boolean isUnmappable() { return kind == "UNMAPPABLE"; }
    public int length() {
        if (length == 0) throw new UnsupportedOperationException();
        return length;
    }
    public void throwException() throws CharacterCodingException {
        if (isUnderflow()) throw new BufferUnderflowException();
        if (isOverflow()) throw new BufferOverflowException();
        if (isMalformed()) throw new MalformedInputException(length);
        throw new UnmappableCharacterException(length);
    }
    @Override public String toString() { return length > 0 ? kind + "[" + length + "]" : kind; }
}
