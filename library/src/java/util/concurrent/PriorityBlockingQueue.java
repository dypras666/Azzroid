package java.util.concurrent;

import azz.Line;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.PriorityQueue;
import java.util.SortedSet;

/** A queue without limit that gives the smallest element first. Comparing them can be the app's code, so there is a lock. */
public class PriorityBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, java.io.Serializable {
    private final PriorityQueue<E> q;
    private int $ticks;

    public PriorityBlockingQueue() { this(11, null); }
    public PriorityBlockingQueue(int capacity) { this(capacity, null); }
    public PriorityBlockingQueue(int capacity, Comparator<? super E> c) { if (capacity < 1) throw new IllegalArgumentException(); q = new PriorityQueue<>(capacity, c); }
    @SuppressWarnings("unchecked")
    public PriorityBlockingQueue(Collection<? extends E> c) {
        this(11, c instanceof SortedSet ? ((SortedSet<E>) c).comparator() : c instanceof PriorityBlockingQueue ? ((PriorityBlockingQueue<E>) c).comparator() : c instanceof PriorityQueue ? ((PriorityQueue<E>) c).comparator() : null);
        for (E e : c) add(e);
    }

    public boolean offer(E e) {
        if (e == null) throw new NullPointerException();
        synchronized (q) { q.add(e); $ticks++; }
        Line.tell(this);
        return true;
    }
    public void put(E e) { offer(e); }
    public boolean offer(E e, long time, TimeUnit unit) { return offer(e); }
    public E poll() { synchronized (q) { return q.poll(); } }
    public E take() throws InterruptedException { return poll(false, 0); }
    public E poll(long time, TimeUnit unit) throws InterruptedException { return poll(true, unit.toNanos(time)); }
    private E poll(boolean timed, long nanos) throws InterruptedException {
        Line.check();
        long end = timed ? System.nanoTime() + nanos : 0;
        for (;;) {
            int t;
            synchronized (q) { E e = q.poll(); if (e != null) return e; t = $ticks; }
            long left = timed ? end - System.nanoTime() : -1;
            if (timed && left <= 0) return null;
            Line.await(this, t, left);
        }
    }
    public E peek() { synchronized (q) { return q.peek(); } }
    public Comparator<? super E> comparator() { return q.comparator(); }
    public int size() { return q.size(); }
    public boolean isEmpty() { return q.isEmpty(); }
    public int remainingCapacity() { return Integer.MAX_VALUE; }
    public void clear() { synchronized (q) { q.clear(); } }
    public boolean contains(Object o) { synchronized (q) { return o != null && q.contains(o); } }
    public boolean remove(Object o) { synchronized (q) { return o != null && q.remove(o); } }
    /** Remove this very element. */
    boolean cut(Object o) { synchronized (q) { for (Iterator<E> i = q.iterator(); i.hasNext(); ) if (i.next() == o) { i.remove(); return true; } } return false; }
    public Object[] toArray() { synchronized (q) { return q.toArray(); } }
    public <T> T[] toArray(T[] a) { synchronized (q) { return q.toArray(a); } }
    public String toString() { synchronized (q) { return q.toString(); } }
    /** Over what is there now. */
    public Iterator<E> iterator() { return new Walk<>(toArray(), o -> cut(o)); }
    public int drainTo(Collection<? super E> c) { return azz.Ring.drain(this, c, Integer.MAX_VALUE); }
    public int drainTo(Collection<? super E> c, int max) { return azz.Ring.drain(this, c, max); }

    static final class Walk<E> implements Iterator<E> {
        private final Object[] all;
        private final java.util.function.Consumer<Object> cut;
        private int next;
        private boolean may;
        Walk(Object[] all, java.util.function.Consumer<Object> cut) { this.all = all; this.cut = cut; }
        public boolean hasNext() { return next < all.length; }
        @SuppressWarnings("unchecked")
        public E next() { if (next >= all.length) throw new java.util.NoSuchElementException(); may = true; return (E) all[next++]; }
        public void remove() { if (!may) throw new IllegalStateException(); may = false; cut.accept(all[next - 1]); }
    }
}
