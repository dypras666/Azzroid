package azz;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.concurrent.TimeUnit;

/** A Ring that is used from both ends. */
public abstract class Deque<E> extends Ring<E> implements java.util.Deque<E> {
    protected Deque(int most) { super(most); }

    public native boolean offerFirst(E e);
    public native boolean offerLast(E e);
    public native void put(E e) throws InterruptedException;
    public native E take() throws InterruptedException;
    public native void putFirst(E e) throws InterruptedException;
    public native void putLast(E e) throws InterruptedException;
    public native boolean offerFirst(E e, long time, TimeUnit unit) throws InterruptedException;
    public native boolean offerLast(E e, long time, TimeUnit unit) throws InterruptedException;
    public native E pollFirst();
    public native E pollLast();
    public native E takeFirst() throws InterruptedException;
    public native E takeLast() throws InterruptedException;
    public native E pollFirst(long time, TimeUnit unit) throws InterruptedException;
    public native E pollLast(long time, TimeUnit unit) throws InterruptedException;
    public native E peekFirst();
    public native E peekLast();
    public native boolean removeLastOccurrence(Object o);
    public native Iterator<E> descendingIterator();

    private static <E> E some(E e) { if (e == null) throw new NoSuchElementException(); return e; }
    public void addFirst(E e) { if (!offerFirst(e)) throw new IllegalStateException("Deque full"); }
    public void addLast(E e) { if (!offerLast(e)) throw new IllegalStateException("Deque full"); }
    public boolean add(E e) { addLast(e); return true; }
    public boolean addAll(java.util.Collection<? extends E> c) { return addWhole(c); }
    public E removeFirst() { return some(pollFirst()); }
    public E removeLast() { return some(pollLast()); }
    public E getFirst() { return some(peekFirst()); }
    public E getLast() { return some(peekLast()); }
    public boolean removeFirstOccurrence(Object o) { return remove(o); }
    public void push(E e) { addFirst(e); }
    public E pop() { return removeFirst(); }
}
