package java.util.concurrent;

import azz.Line;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.PriorityQueue;

/** A queue without limit whose elements can be taken when their time has come. Comparing them can be the app's code, so there is a lock. */
public class DelayQueue<E extends Delayed> extends AbstractQueue<E> implements BlockingQueue<E> {
    private final PriorityQueue<E> q = new PriorityQueue<>();
    private int $ticks;

    public DelayQueue() { }
    public DelayQueue(Collection<? extends E> c) { addAll(c); }

    public boolean add(E e) { return offer(e); }
    public E remove() { return super.remove(); }
    public boolean offer(E e) {
        if (e == null) throw new NullPointerException();
        boolean first;
        synchronized (q) { q.add(e); first = q.peek() == e; $ticks++; }
        // Who waits for the first one has to wait for this one now.
        if (first) Line.tell(this);
        return true;
    }
    public void put(E e) { offer(e); }
    public boolean offer(E e, long time, TimeUnit unit) { return offer(e); }
    public E poll() { synchronized (q) { E e = q.peek(); return e == null || e.getDelay(TimeUnit.NANOSECONDS) > 0 ? null : q.poll(); } }
    public E take() throws InterruptedException { return poll(false, 0); }
    public E poll(long time, TimeUnit unit) throws InterruptedException { return poll(true, unit.toNanos(time)); }
    private E poll(boolean timed, long nanos) throws InterruptedException {
        Line.check();
        long end = timed ? System.nanoTime() + nanos : 0;
        E got = null;
        for (;;) {
            int t;
            long wait = -1;
            boolean more = false;
            synchronized (q) {
                E e = q.peek();
                if (e != null && (wait = Math.max(e.getDelay(TimeUnit.NANOSECONDS), 0)) == 0) { got = q.poll(); more = !q.isEmpty(); }
                t = $ticks;
            }
            if (got != null) { if (more) Line.tell(this); return got; }
            if (timed) {
                long left = end - System.nanoTime();
                if (left <= 0) return null;
                wait = wait < 0 ? left : Math.min(wait, left);
            }
            Line.await(this, t, wait);
        }
    }
    public E peek() { synchronized (q) { return q.peek(); } }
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
    /** Over what is there now, whether its time has come or not. */
    public Iterator<E> iterator() { return new PriorityBlockingQueue.Walk<>(toArray(), o -> cut(o)); }
    public int drainTo(Collection<? super E> c) { return azz.Ring.drain(this, c, Integer.MAX_VALUE); }
    public int drainTo(Collection<? super E> c, int max) { return azz.Ring.drain(this, c, max); }
}
