package android.system;

import azz.Net;
import java.io.IOException;
import java.net.SocketException;

/** What the system says when a call fails. */
public final class ErrnoException extends Exception {
    // Set by the machine.
    private final String functionName;
    public final int errno;

    public ErrnoException(String functionName, int errno) { this.functionName = functionName; this.errno = errno; }
    public ErrnoException(String functionName, int errno, Throwable cause) { super(cause); this.functionName = functionName; this.errno = errno; }

    @Override public String getMessage() { return functionName + " failed: " + Net.error(errno, true) + " (" + Net.error(errno, false) + ")"; }
    public IOException rethrowAsIOException() throws IOException { throw new IOException(getMessage(), this); }
    public SocketException rethrowAsSocketException() throws SocketException { SocketException e = new SocketException(getMessage()); e.initCause(this); throw e; }
}
