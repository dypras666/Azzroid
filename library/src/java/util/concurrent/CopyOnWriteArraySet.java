package java.util.concurrent;

import java.util.*;
import java.util.function.*;

/** A small set on top of a CopyOnWriteArrayList, in the order in which things came. */
public class CopyOnWriteArraySet<E> extends AbstractSet<E> implements java.io.Serializable {
    private final CopyOnWriteArrayList<E> l = new CopyOnWriteArrayList<>();

    public CopyOnWriteArraySet() { }
    public CopyOnWriteArraySet(Collection<? extends E> c) { l.addAllAbsent(c); }
    @Override public int size() { return l.size(); }
    @Override public boolean isEmpty() { return l.isEmpty(); }
    @Override public boolean contains(Object o) { return l.contains(o); }
    @Override public Object[] toArray() { return l.toArray(); }
    @Override public <T> T[] toArray(T[] t) { return l.toArray(t); }
    @Override public void clear() { l.clear(); }
    @Override public boolean remove(Object o) { return l.remove(o); }
    @Override public boolean add(E e) { return l.addIfAbsent(e); }
    @Override public boolean containsAll(Collection<?> c) { return l.containsAll(c); }
    @Override public boolean addAll(Collection<? extends E> c) { return l.addAllAbsent(c) > 0; }
    @Override public boolean removeAll(Collection<?> c) { return l.removeAll(c); }
    @Override public boolean retainAll(Collection<?> c) { return l.retainAll(c); }
    @Override public boolean removeIf(Predicate<? super E> p) { return l.removeIf(p); }
    @Override public void forEach(Consumer<? super E> f) { l.forEach(f); }
    @Override public Iterator<E> iterator() { return l.iterator(); }
    @Override public Spliterator<E> spliterator() { return l.spliterator(); }
}
