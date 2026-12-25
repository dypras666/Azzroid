package java.nio.channels;

import java.io.IOException;
import java.nio.channels.spi.AbstractInterruptibleChannel;
import java.nio.channels.spi.SelectorProvider;

/** A channel that a Selector can wait for. */
public abstract class SelectableChannel extends AbstractInterruptibleChannel implements Channel {
    protected SelectableChannel() { }
    public abstract SelectorProvider provider();
    public abstract int validOps();
    public abstract boolean isRegistered();
    public abstract SelectionKey keyFor(Selector s);
    public abstract SelectionKey register(Selector s, int ops, Object attachment) throws ClosedChannelException;
    public final SelectionKey register(Selector s, int ops) throws ClosedChannelException { return register(s, ops, null); }
    public abstract SelectableChannel configureBlocking(boolean on) throws IOException;
    public abstract boolean isBlocking();
    public abstract Object blockingLock();
}
