package java.nio.charset;

/** A decoder or an encoder threw something that it must not. */
public class CoderMalfunctionError extends Error {
    public CoderMalfunctionError(Exception e) { super(e); }
}
