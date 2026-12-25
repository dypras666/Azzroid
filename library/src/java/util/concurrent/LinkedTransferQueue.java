package java.util.concurrent;

import azz.Line;
import java.util.AbstractQueue;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;

/** A queue without limit where one can wait until somebody has taken what one brings. "At once" is explained in azz.Line. */
public class LinkedTransferQueue<E> extends AbstractQueue<E> implements TransferQueue<E>, java.io.Serializable {
    /** An element that nobody has taken yet, or one who waits for an element; never both kinds together. */
    private static final class Node { Object e; final boolean wants; boolean in, met; Node before, after; int $ticks; Node(Object e, boolean wants) { this.e = e; this.wants = wants; } }
    private Node first, last;

    public LinkedTransferQueue() { }
    public LinkedTransferQueue(Collection<? extends E> c) { addAll(c); }

    // At once, both.
    private boolean remove(Node n) {
        if (!n.in) return false;
        n.in = false;
        if (n.before == null) first = n.after; else n.before.after = n.after;
        if (n.after == null) last = n.before; else n.after.before = n.before;
        return true;
    }
    /** Meet the first one, if he wants something (or if he does not and is an element). `e` is what he gets. */
    private Node meet(Object e, boolean wants) {
        Node n = first;
        if (n == null || n.wants != wants) return null;
        n.in = false;
        first = n.after;
        if (first == null) last = null; else first.before = null;
        if (n.wants) n.e = e;
        n.met = true;
        n.$ticks++;
        return n;
    }

    private static final long NO = -2, EVER = -1;
    /** Bring something. `nanos`: how long to wait until somebody takes it. If nobody does, it is taken back, or stays if `stay`. */
    private boolean bring(E e, long nanos, boolean stay) throws InterruptedException {
        if (e == null) throw new NullPointerException();
        Node mine = new Node(e, false);
        if (nanos != NO) Line.check();
        Node n = meet(e, true);
        if (n != null) { Line.tell(n); return true; }
        if (nanos == NO && !stay) return false;
        // At once since meet(): nobody has come who wants something.
        mine.in = true;
        mine.before = last;
        if (last == null) first = mine; else last.after = mine;
        last = mine;
        return stay || await(mine, nanos);
    }
    @SuppressWarnings("unchecked")
    private E fetch(long nanos) throws InterruptedException {
        Node mine = nanos == NO ? null : new Node(null, true);
        if (nanos != NO) Line.check();
        Node n = meet(null, false);
        if (n != null) { Line.tell(n); return (E) n.e; }
        if (nanos == NO) return null;
        // At once since meet(): nobody has brought anything.
        mine.in = true;
        mine.before = last;
        if (last == null) first = mine; else last.after = mine;
        last = mine;
        return await(mine, nanos) ? (E) mine.e : null;
    }
    private boolean await(Node n, long nanos) throws InterruptedException {
        long end = nanos >= 0 ? System.nanoTime() + nanos : 0;
        for (;;) {
            int t = n.$ticks;
            if (n.met) return true;
            long left = nanos >= 0 ? end - System.nanoTime() : -1;
            if (nanos >= 0 && left <= 0) { if (remove(n)) return false; continue; }
            try { Line.await(n, t, left); }
            catch (InterruptedException e) { if (remove(n)) throw e; if (!n.met) throw e; Thread.currentThread().interrupt(); }
        }
    }
    private static <T> T never(InterruptedException e) { throw new AssertionError(e); }

    public boolean offer(E e) { try { return bring(e, NO, true); } catch (InterruptedException x) { return never(x); } }
    public void put(E e) { offer(e); }
    public boolean offer(E e, long time, TimeUnit unit) { return offer(e); }
    public boolean tryTransfer(E e) { try { return bring(e, NO, false); } catch (InterruptedException x) { return never(x); } }
    public void transfer(E e) throws InterruptedException { bring(e, EVER, false); }
    public boolean tryTransfer(E e, long time, TimeUnit unit) throws InterruptedException { return bring(e, Math.max(unit.toNanos(time), 0), false); }
    public E poll() { try { return fetch(NO); } catch (InterruptedException x) { return never(x); } }
    public E take() throws InterruptedException { return fetch(EVER); }
    public E poll(long time, TimeUnit unit) throws InterruptedException { return fetch(Math.max(unit.toNanos(time), 0)); }

    @SuppressWarnings("unchecked")
    public E peek() { Node n = first; return n == null || n.wants ? null : (E) n.e; }
    private ArrayList<Node> nodes(boolean wants) { ArrayList<Node> l = new ArrayList<>(); for (Node n = first; n != null; n = n.after) if (n.wants == wants && n.in) l.add(n); return l; }
    public boolean hasWaitingConsumer() { return first != null && first.wants; }
    public int getWaitingConsumerCount() { return nodes(true).size(); }
    public int size() { return nodes(false).size(); }
    public boolean isEmpty() { return peek() == null; }
    public int remainingCapacity() { return Integer.MAX_VALUE; }
    /** Whoever waits for it to be taken goes on. */
    private boolean cut(Node n) { if (!remove(n)) return false; n.met = true; n.$ticks++; Line.tell(n); return true; }
    public boolean remove(Object o) { if (o != null) for (Node n : nodes(false)) if (o.equals(n.e) && cut(n)) return true; return false; }
    public boolean contains(Object o) { if (o != null) for (Node n : nodes(false)) if (o.equals(n.e)) return true; return false; }
    public Iterator<E> iterator() {
        ArrayList<Node> l = nodes(false);
        return new Iterator<E>() {
            private int next;
            private boolean may;
            public boolean hasNext() { return next < l.size(); }
            @SuppressWarnings("unchecked")
            public E next() { if (next >= l.size()) throw new java.util.NoSuchElementException(); may = true; return (E) l.get(next++).e; }
            public void remove() { if (!may) throw new IllegalStateException(); may = false; cut(l.get(next - 1)); }
        };
    }
    public int drainTo(Collection<? super E> c) { return azz.Ring.drain(this, c, Integer.MAX_VALUE); }
    public int drainTo(Collection<? super E> c, int max) { return azz.Ring.drain(this, c, max); }
}
