package java.util.concurrent;

import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;

/** A queue without room: whoever brings something meets one who wants it. The native methods are in src/rt/conc.rs. */
public class SynchronousQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, java.io.Serializable {
    /** Whether those who wait have their turn in order. Otherwise the last one is the first. */
    private final boolean fair;
    public SynchronousQueue() { this(false); }
    public SynchronousQueue(boolean fair) { this.fair = fair; }

    public native boolean offer(E e);
    public native void put(E e) throws InterruptedException;
    public native boolean offer(E e, long time, TimeUnit unit) throws InterruptedException;
    public native E poll();
    public native E take() throws InterruptedException;
    public native E poll(long time, TimeUnit unit) throws InterruptedException;

    public E peek() { return null; }
    public boolean isEmpty() { return true; }
    public int size() { return 0; }
    public int remainingCapacity() { return 0; }
    public void clear() { }
    public boolean contains(Object o) { return false; }
    public boolean remove(Object o) { return false; }
    public boolean containsAll(Collection<?> c) { return c.isEmpty(); }
    public boolean removeAll(Collection<?> c) { return false; }
    public boolean retainAll(Collection<?> c) { return false; }
    public Iterator<E> iterator() { return Collections.emptyIterator(); }
    public Object[] toArray() { return new Object[0]; }
    public <T> T[] toArray(T[] a) { if (a.length > 0) a[0] = null; return a; }
    public String toString() { return "[]"; }
    public int drainTo(Collection<? super E> c) { return azz.Ring.drain(this, c, Integer.MAX_VALUE); }
    public int drainTo(Collection<? super E> c, int max) { return azz.Ring.drain(this, c, max); }
}
