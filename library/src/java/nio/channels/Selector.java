package java.nio.channels;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.spi.SelectorProvider;
import java.util.Set;
import java.util.function.Consumer;

/** Waits for many channels at once. */
public abstract class Selector implements Closeable {
    protected Selector() { }
    public static Selector open() throws IOException { return SelectorProvider.provider().openSelector(); }
    public abstract boolean isOpen();
    public abstract SelectorProvider provider();
    public abstract Set<SelectionKey> keys();
    public abstract Set<SelectionKey> selectedKeys();
    public abstract int selectNow() throws IOException;
    public abstract int select(long timeout) throws IOException;
    public abstract int select() throws IOException;

    public int select(Consumer<SelectionKey> action, long timeout) throws IOException {
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout");
        return select(action, timeout, false);
    }
    public int select(Consumer<SelectionKey> action) throws IOException { return select(action, 0, false); }
    public int selectNow(Consumer<SelectionKey> action) throws IOException { return select(action, 0, true); }
    private int select(Consumer<SelectionKey> action, long timeout, boolean now) throws IOException {
        if (action == null) throw new NullPointerException();
        synchronized (this) {
            Set<SelectionKey> selected = selectedKeys();
            synchronized (selected) {
                selected.clear();
                int n = now ? selectNow() : select(timeout);
                // The action may select again, or cancel keys.
                SelectionKey[] all = selected.toArray(new SelectionKey[0]);
                selected.clear();
                for (SelectionKey k : all) {
                    action.accept(k);
                    if (!isOpen()) throw new ClosedSelectorException();
                }
                return n;
            }
        }
    }
    public abstract Selector wakeup();
    @Override public abstract void close() throws IOException;
}
