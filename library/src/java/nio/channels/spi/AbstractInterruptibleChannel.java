package java.nio.channels.spi;

import java.io.IOException;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.Channel;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.InterruptibleChannel;

/** A channel that is closed once, whoever does it, and also when a thread is interrupted that waits in it. */
public abstract class AbstractInterruptibleChannel implements Channel, InterruptibleChannel {
    private final Object lock = new Object();
    private volatile boolean closed;

    protected AbstractInterruptibleChannel() { }
    @Override public final void close() throws IOException { synchronized (lock) { if (closed) return; closed = true; implCloseChannel(); } }
    protected abstract void implCloseChannel() throws IOException;
    @Override public final boolean isOpen() { return !closed; }

    /** Goes before something that may wait, and `end` after it. */
    protected final void begin() { interrupted(); }
    protected final void end(boolean completed) throws AsynchronousCloseException {
        if (interrupted()) throw new ClosedByInterruptException();
        if (!completed && closed) throw new AsynchronousCloseException();
    }
    private boolean interrupted() {
        if (!Thread.currentThread().isInterrupted()) return false;
        try { close(); } catch (IOException e) { }
        return true;
    }
}
