package java.util.concurrent;

import java.util.*;
import java.util.function.*;

/** A list whose every change makes a new array, so that its iterators go on over what was there when they began. */
public class CopyOnWriteArrayList<E> implements List<E>, RandomAccess, Cloneable, java.io.Serializable {
    private static final Object[] NONE = {};
    private volatile Object[] a = NONE;

    public CopyOnWriteArrayList() { }
    public CopyOnWriteArrayList(Collection<? extends E> c) { a = c.toArray(); if (a.getClass() != Object[].class) a = Arrays.copyOf(a, a.length, Object[].class); }
    public CopyOnWriteArrayList(E[] c) { a = Arrays.copyOf(c, c.length, Object[].class); }

    private static int in(int i, int n) { if (i < 0 || i >= n) throw new ArrayIndexOutOfBoundsException("Index " + i + " out of bounds for length " + n); return i; }
    private static int find(Object o, Object[] a, int from, int to) { for (int i = from; i < to; i++) if (Objects.equals(o, a[i])) return i; return -1; }
    private static Object[] without(Object[] a, int i) { Object[] n = new Object[a.length - 1]; System.arraycopy(a, 0, n, 0, i); System.arraycopy(a, i + 1, n, i, n.length - i); return n; }
    @Override public int size() { return a.length; }
    @Override public boolean isEmpty() { return a.length == 0; }
    @Override public boolean contains(Object o) { return indexOf(o) >= 0; }
    @Override public int indexOf(Object o) { Object[] a = this.a; return find(o, a, 0, a.length); }
    public int indexOf(E o, int from) { Object[] a = this.a; return find(o, a, from, a.length); }
    @Override public int lastIndexOf(Object o) { return lastIndexOf0(o, a.length - 1); }
    public int lastIndexOf(E o, int from) { return lastIndexOf0(o, from); }
    private int lastIndexOf0(Object o, int from) { Object[] a = this.a; for (int i = Math.min(from, a.length - 1); i >= 0; i--) if (Objects.equals(o, a[i])) return i; return -1; }
    @SuppressWarnings("unchecked") @Override public E get(int i) { Object[] a = this.a; return (E) a[in(i, a.length)]; }
    @Override public Object[] toArray() { return a.clone(); }
    @SuppressWarnings("unchecked") @Override public <T> T[] toArray(T[] t) {
        Object[] a = this.a;
        if (t.length < a.length) return (T[]) Arrays.copyOf(a, a.length, t.getClass());
        System.arraycopy(a, 0, t, 0, a.length);
        if (t.length > a.length) t[a.length] = null;
        return t;
    }
    @SuppressWarnings("unchecked") @Override public synchronized E set(int i, E e) { Object old = a[in(i, a.length)]; Object[] n = a.clone(); n[i] = e; a = n; return (E) old; }
    @Override public synchronized boolean add(E e) { Object[] n = Arrays.copyOf(a, a.length + 1); n[a.length] = e; a = n; return true; }
    @Override public synchronized void add(int i, E e) { place(i, new Object[]{e}); }
    private void place(int i, Object[] more) {
        if (i < 0 || i > a.length) throw new IndexOutOfBoundsException("Index: " + i + ", Size: " + a.length);
        Object[] n = new Object[a.length + more.length];
        System.arraycopy(a, 0, n, 0, i); System.arraycopy(more, 0, n, i, more.length); System.arraycopy(a, i, n, i + more.length, a.length - i);
        a = n;
    }
    @SuppressWarnings("unchecked") @Override public synchronized E remove(int i) { Object old = a[in(i, a.length)]; a = without(a, i); return (E) old; }
    @Override public synchronized boolean remove(Object o) { int i = indexOf(o); if (i < 0) return false; a = without(a, i); return true; }
    public synchronized boolean addIfAbsent(E e) { return !contains(e) && add(e); }
    public synchronized int addAllAbsent(Collection<? extends E> c) { int n = 0; for (E e : c) if (addIfAbsent(e)) n++; return n; }
    @Override public boolean containsAll(Collection<?> c) { for (Object o : c) if (!contains(o)) return false; return true; }
    @Override public boolean addAll(Collection<? extends E> c) { Object[] more = c.toArray(); synchronized (this) { place(a.length, more); } return more.length > 0; }
    @Override public boolean addAll(int i, Collection<? extends E> c) { Object[] more = c.toArray(); synchronized (this) { place(i, more); } return more.length > 0; }
    @Override public boolean removeAll(Collection<?> c) { Objects.requireNonNull(c); return removeIf(c::contains); }
    @Override public boolean retainAll(Collection<?> c) { Objects.requireNonNull(c); return removeIf(o -> !c.contains(o)); }
    @SuppressWarnings("unchecked") @Override public synchronized boolean removeIf(Predicate<? super E> p) {
        Objects.requireNonNull(p);
        Object[] n = new Object[a.length];
        int k = 0;
        for (Object o : a) if (!p.test((E) o)) n[k++] = o;
        if (k == a.length) return false;
        a = Arrays.copyOf(n, k);
        return true;
    }
    @SuppressWarnings("unchecked") @Override public synchronized void replaceAll(UnaryOperator<E> f) { Object[] n = a.clone(); for (int i = 0; i < n.length; i++) n[i] = f.apply((E) n[i]); a = n; }
    @SuppressWarnings("unchecked") @Override public synchronized void sort(Comparator<? super E> c) { Object[] n = a.clone(); Arrays.sort(n, (Comparator<Object>) c); a = n; }
    @Override public synchronized void clear() { a = NONE; }
    @SuppressWarnings("unchecked") @Override public void forEach(Consumer<? super E> f) { Objects.requireNonNull(f); for (Object o : a) f.accept((E) o); }
    @Override public Object clone() { return new CopyOnWriteArrayList<>(this); }
    @Override public String toString() { return Arrays.toString(a); }
    @Override public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof List)) return false;
        Iterator<?> i = ((List<?>) o).iterator();
        for (Object x : a) if (!i.hasNext() || !Objects.equals(x, i.next())) return false;
        return !i.hasNext();
    }
    @Override public int hashCode() { return Arrays.hashCode(a); }
    @Override public Iterator<E> iterator() { return new Walk<>(a, 0); }
    @Override public ListIterator<E> listIterator() { return new Walk<>(a, 0); }
    @Override public ListIterator<E> listIterator(int i) { Object[] a = this.a; if (i < 0 || i > a.length) throw new IndexOutOfBoundsException("Index: " + i + ", Size: " + a.length); return new Walk<>(a, i); }
    @Override public Spliterator<E> spliterator() { return Spliterators.spliterator(a, Spliterator.IMMUTABLE | Spliterator.ORDERED); }
    @Override public List<E> subList(int from, int to) { return new Part(from, to); }

    private static class Walk<E> implements ListIterator<E> {
        private final Object[] a;
        private int at;
        Walk(Object[] a, int at) { this.a = a; this.at = at; }
        @Override public boolean hasNext() { return at < a.length; }
        @Override public boolean hasPrevious() { return at > 0; }
        @SuppressWarnings("unchecked") @Override public E next() { if (at >= a.length) throw new NoSuchElementException(); return (E) a[at++]; }
        @SuppressWarnings("unchecked") @Override public E previous() { if (at <= 0) throw new NoSuchElementException(); return (E) a[--at]; }
        @Override public int nextIndex() { return at; }
        @Override public int previousIndex() { return at - 1; }
        @Override public void remove() { throw new UnsupportedOperationException(); }
        @Override public void set(E e) { throw new UnsupportedOperationException(); }
        @Override public void add(E e) { throw new UnsupportedOperationException(); }
    }
    /** A part of the list; it stops working when the list is changed other than through it. */
    private class Part extends AbstractList<E> {
        private final int from;
        private int size;
        private Object[] seen;
        Part(int from, int to) { synchronized (CopyOnWriteArrayList.this) { seen = a; if (from < 0 || to > seen.length || from > to) throw new IndexOutOfBoundsException("fromIndex: " + from + ", toIndex: " + to + ", size: " + seen.length); this.from = from; size = to - from; } }
        private void check() { if (a != seen) throw new ConcurrentModificationException(); }
        @Override public int size() { synchronized (CopyOnWriteArrayList.this) { check(); return size; } }
        @Override public E get(int i) { synchronized (CopyOnWriteArrayList.this) { in(i, size); check(); return CopyOnWriteArrayList.this.get(from + i); } }
        @Override public E set(int i, E e) { synchronized (CopyOnWriteArrayList.this) { in(i, size); check(); E old = CopyOnWriteArrayList.this.set(from + i, e); seen = a; return old; } }
        @Override public void add(int i, E e) { synchronized (CopyOnWriteArrayList.this) { check(); if (i < 0 || i > size) throw new IndexOutOfBoundsException("Index: " + i + ", Size: " + size); CopyOnWriteArrayList.this.add(from + i, e); seen = a; size++; } }
        @Override public E remove(int i) { synchronized (CopyOnWriteArrayList.this) { in(i, size); check(); E old = CopyOnWriteArrayList.this.remove(from + i); seen = a; size--; return old; } }
    }
}
