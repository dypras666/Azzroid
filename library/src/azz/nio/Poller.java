package azz.nio;

import azz.Net;
import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.IllegalSelectorException;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.AbstractSelectionKey;
import java.nio.channels.spi.AbstractSelector;
import java.nio.channels.spi.SelectorProvider;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** A selector. Everything it waits for goes to the system in one piece. */
final class Poller extends AbstractSelector {
    // `Net.select` takes these six by their names. In the first three, each key has its place: its file, what is wanted of it, and itself.
    private FileDescriptor[] files = new FileDescriptor[8];
    private int[] wanted = new int[8];
    private Key[] all = new Key[8];
    private int count;
    /** Places and what is new there. */
    private int[] ready = new int[16];
    /** Set by `wakeup`: do not wait, or stop waiting. */
    private boolean wake;

    /** For the places: other threads may register while one selects, but only selecting takes keys out. */
    private final Object places = new Object();
    private final Selected selected = new Selected();
    private final Set<SelectionKey> keys = new AbstractSet<SelectionKey>() {
        @Override public int size() { return count; }
        @Override public boolean contains(Object o) { return o instanceof Key && ((Key) o).at() == Poller.this && ((Key) o).registered(); }
        /** Over those that there are now. */
        @Override public Iterator<SelectionKey> iterator() {
            Key[] now;
            synchronized (places) { now = Arrays.copyOf(all, count); }
            return new Iterator<SelectionKey>() {
                private int i;
                @Override public boolean hasNext() { return i < now.length; }
                @Override public SelectionKey next() { if (i == now.length) throw new java.util.NoSuchElementException(); return now[i++]; }
                @Override public void remove() { throw new UnsupportedOperationException(); }
            };
        }
        @Override public void clear() { throw new UnsupportedOperationException(); }
        @Override public boolean remove(Object o) { throw new UnsupportedOperationException(); }
        @Override public boolean removeAll(Collection<?> c) { throw new UnsupportedOperationException(); }
    };

    /** What an app sees of the selected keys: it can take some out, but not put any in. */
    private static final class Selected extends HashSet<SelectionKey> {
        boolean put(Key k) { return super.add(k); }
        @Override public boolean add(SelectionKey k) { throw new UnsupportedOperationException(); }
        @Override public boolean addAll(Collection<? extends SelectionKey> c) { throw new UnsupportedOperationException(); }
    }

    static final class Key extends AbstractSelectionKey {
        private final Poller at;
        private final AbstractSelectableChannel channel;
        private int place = -1, interest, ready;

        Key(Poller at, AbstractSelectableChannel c) { this.at = at; channel = c; }
        private Poller at() { return at; }
        private boolean registered() { return place >= 0; }
        private void check() { if (!isValid()) throw new CancelledKeyException(); }
        @Override public SelectableChannel channel() { return channel; }
        @Override public Selector selector() { return at; }
        @Override public int interestOps() { check(); return interest; }
        @Override public SelectionKey interestOps(int ops) {
            check();
            if ((ops & ~channel.validOps()) != 0) throw new IllegalArgumentException();
            interest = ops;
            at.want(this);
            return this;
        }
        @Override public int readyOps() { check(); return ready; }
        /** The channel has something else to wait for than before. */
        void changed() { at.want(this); Net.poke(at); }
        @Override public String toString() { return "channel=" + channel + ", selector=" + at + (isValid() ? ", interestOps=" + interest + ", readyOps=" + ready : ", invalid"); }
    }

    Poller(SelectorProvider p) { super(p); }

    @Override protected SelectionKey register(AbstractSelectableChannel c, int ops, Object attachment) {
        if (!(c instanceof Polled)) throw new IllegalSelectorException();
        Key k = new Key(this, c);
        k.attach(attachment);
        k.interest = ops;
        synchronized (places) {
            if (!isOpen()) throw new ClosedSelectorException();
            if (count == all.length) { files = Arrays.copyOf(files, 2 * count); wanted = Arrays.copyOf(wanted, 2 * count); all = Arrays.copyOf(all, 2 * count); }
            files[count] = ((Polled) c).file();
            wanted[count] = ((Polled) c).events(ops);
            all[count] = k;
            k.place = count++;
        }
        return k;
    }
    private void want(Key k) { synchronized (places) { if (k.place >= 0) wanted[k.place] = ((Polled) k.channel).events(k.interest); } }
    private void forget(Key k) {
        synchronized (places) {
            if (k.place < 0) return;
            Key last = all[--count];
            files[k.place] = files[count];
            wanted[k.place] = wanted[count];
            all[k.place] = last;
            last.place = k.place;
            k.place = -1;
            files[count] = null;
            all[count] = null;
        }
        selected.remove(k);
        deregister(k);
    }
    private void forgetCancelled() {
        Set<SelectionKey> cancelled = cancelledKeys();
        SelectionKey[] gone;
        synchronized (cancelled) {
            if (cancelled.isEmpty()) return;
            gone = cancelled.toArray(new SelectionKey[0]);
            cancelled.clear();
        }
        for (SelectionKey k : gone) forget((Key) k);
    }

    @Override public int select() throws IOException { return go(0); }
    @Override public int select(long timeout) throws IOException { if (timeout < 0) throw new IllegalArgumentException("Negative timeout"); return go(timeout); }
    @Override public int selectNow() throws IOException { return go(-1); }
    private int go(long ms) throws IOException {
        synchronized (this) {
            check();
            synchronized (selected) {
                forgetCancelled();
                if (ready.length < 2 * all.length) ready = new int[2 * all.length];
                int news = 0;
                try { for (int i = 0, n = Net.select(this, ms); i < n; i++) if (isNew(all[ready[2 * i]], ready[2 * i + 1])) news++; } finally { wake = false; }
                forgetCancelled();
                return news;
            }
        }
    }
    private boolean isNew(Key k, int events) {
        // With an error everything is ready, so that whatever the app does next will tell it.
        int ops = k.isValid() ? ((events & ~(Flow.IN | Flow.OUT)) != 0 ? ~0 : ((Polled) k.channel).ready(events)) & k.interest : 0;
        if (ops == 0) return false;
        if (selected.contains(k)) { int old = k.ready; k.ready |= ops; return k.ready != old; }
        k.ready = ops;
        return selected.put(k);
    }

    private void check() { if (!isOpen()) throw new ClosedSelectorException(); }
    @Override public Set<SelectionKey> keys() { check(); return keys; }
    @Override public Set<SelectionKey> selectedKeys() { check(); return selected; }
    @Override public Selector wakeup() { wake = true; Net.poke(this); return this; }
    @Override protected void implCloseSelector() throws IOException {
        wakeup();
        synchronized (this) {
            synchronized (selected) {
                while (count > 0) forget(all[count - 1]);
                selected.clear();
            }
        }
    }
}
