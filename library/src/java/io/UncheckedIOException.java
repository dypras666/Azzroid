package java.io;

import java.util.Objects;

/** Carries an IOException through code that may not throw one. */
public class UncheckedIOException extends RuntimeException {
    public UncheckedIOException(String message, IOException cause) { super(message, Objects.requireNonNull(cause)); }
    public UncheckedIOException(IOException cause) { super(Objects.requireNonNull(cause)); }

    @Override public IOException getCause() { return (IOException) super.getCause(); }
}
