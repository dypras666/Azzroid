package java.nio.channels.spi;

import java.io.IOException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.util.HashSet;
import java.util.Set;

public abstract class AbstractSelector extends Selector {
    private final SelectorProvider provider;
    private final Set<SelectionKey> cancelled = new HashSet<>();
    private volatile boolean closed;

    protected AbstractSelector(SelectorProvider p) { provider = p; }
    void cancel(SelectionKey k) { synchronized (cancelled) { cancelled.add(k); } }
    @Override public final void close() throws IOException { synchronized (cancelled) { if (closed) return; closed = true; } implCloseSelector(); }
    protected abstract void implCloseSelector() throws IOException;
    @Override public final boolean isOpen() { return !closed; }
    @Override public final SelectorProvider provider() { return provider; }
    protected final Set<SelectionKey> cancelledKeys() { return cancelled; }
    protected abstract SelectionKey register(AbstractSelectableChannel c, int ops, Object attachment);
    protected final void deregister(AbstractSelectionKey k) { ((AbstractSelectableChannel) k.channel()).remove(k); k.invalidate(); }
    /** Goes before something that may wait: with an interrupted thread it must not. */
    protected final void begin() { if (Thread.currentThread().isInterrupted()) wakeup(); }
    protected final void end() { }
}
