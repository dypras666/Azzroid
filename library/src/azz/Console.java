package azz;

import java.io.OutputStream;
import java.util.Objects;

/** The error output of this program, where System.out and System.err go. */
public final class Console extends OutputStream {
    @Override public void write(int b) { Text.console(new byte[] {(byte) b}, 0, 1); }
    @Override public void write(byte[] b, int off, int len) {
        Objects.requireNonNull(b);
        Text.console(b, off, len);
    }
}
