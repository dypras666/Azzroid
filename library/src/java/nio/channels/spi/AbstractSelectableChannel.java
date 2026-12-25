package java.nio.channels.spi;

import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.util.ArrayList;
import java.util.List;

/** Keeps its own keys, one for each selector. */
public abstract class AbstractSelectableChannel extends SelectableChannel {
    private final SelectorProvider provider;
    private final Object mode = new Object();
    private final List<SelectionKey> keys = new ArrayList<>(1);
    private volatile boolean blocking = true;

    protected AbstractSelectableChannel(SelectorProvider p) { provider = p; }
    @Override public final SelectorProvider provider() { return provider; }
    @Override public final boolean isRegistered() { synchronized (keys) { return !keys.isEmpty(); } }
    @Override public final SelectionKey keyFor(Selector s) { for (SelectionKey k : keys$()) if (k.selector() == s) return k; return null; }
    /** All of its keys, for our own channels. */
    protected final SelectionKey[] keys$() { synchronized (keys) { return keys.toArray(new SelectionKey[0]); } }
    /** The selector has forgotten about it. */
    void remove(SelectionKey k) { synchronized (keys) { keys.remove(k); } }

    @Override public final SelectionKey register(Selector s, int ops, Object attachment) throws ClosedChannelException {
        if ((ops & ~validOps()) != 0) throw new IllegalArgumentException();
        if (!isOpen()) throw new ClosedChannelException();
        synchronized (mode) {
            if (blocking) throw new IllegalBlockingModeException();
            synchronized (keys) {
                // It may have been closed while this was waiting; then nobody would cancel the new key.
                if (!isOpen()) throw new ClosedChannelException();
                SelectionKey k = keyFor(s);
                if (k == null) { k = ((AbstractSelector) s).register(this, ops, attachment); keys.add(k); }
                else { k.attach(attachment); k.interestOps(ops); }
                return k;
            }
        }
    }

    @Override protected final void implCloseChannel() throws IOException { try { implCloseSelectableChannel(); } finally { for (SelectionKey k : keys$()) k.cancel(); } }
    protected abstract void implCloseSelectableChannel() throws IOException;

    @Override public final boolean isBlocking() { return blocking; }
    @Override public final Object blockingLock() { return mode; }
    @Override public final SelectableChannel configureBlocking(boolean on) throws IOException {
        synchronized (mode) {
            if (!isOpen()) throw new ClosedChannelException();
            if (on == blocking) return this;
            if (on) for (SelectionKey k : keys$()) if (k.isValid()) throw new IllegalBlockingModeException();
            implConfigureBlocking(on);
            blocking = on;
        }
        return this;
    }
    protected abstract void implConfigureBlocking(boolean on) throws IOException;
}
