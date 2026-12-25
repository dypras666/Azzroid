package azz;

import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.concurrent.TimeUnit;

/**
 * What the queues of java.util.concurrent without an order of their own are made of; carried out by src/rt/conc.rs. Whoever
 * takes something out of an empty one or puts something into a full one can wait. Iterators go on whatever happens meanwhile.
 */
public abstract class Ring<E> extends AbstractQueue<E> implements java.io.Serializable {
    /** How many elements there is room for. The machine knows this by its place. */
    private final int most;
    protected Ring(int most) { if (most <= 0) throw new IllegalArgumentException(); this.most = most; }

    public native boolean offer(E e);
    public native void put(E e) throws InterruptedException;
    public native boolean offer(E e, long time, TimeUnit unit) throws InterruptedException;
    public native E poll();
    public native E take() throws InterruptedException;
    public native E poll(long time, TimeUnit unit) throws InterruptedException;
    public native E peek();
    public native int size();
    public native boolean isEmpty();
    public native int remainingCapacity();
    public native void clear();
    public native boolean contains(Object o);
    public native boolean remove(Object o);
    public native Iterator<E> iterator();

    public int drainTo(Collection<? super E> c) { return drainTo(c, Integer.MAX_VALUE); }
    public int drainTo(Collection<? super E> c, int max) { return drain(this, c, max); }
    /** Add all, or nothing if there is a null among them or not enough room. */
    protected final boolean addWhole(Collection<? extends E> c) {
        if (c == this) throw new IllegalArgumentException();
        Object[] a = c.toArray();
        for (Object e : a) if (e == null) throw new NullPointerException();
        return super.addAll(c);
    }
    /** The same for every other queue. */
    public static <E> int drain(AbstractQueue<E> from, Collection<? super E> c, int max) {
        if (c == null) throw new NullPointerException();
        if (c == from) throw new IllegalArgumentException();
        int n = 0;
        for (E e; n < max && (e = from.poll()) != null; n++) c.add(e);
        return n;
    }
}
