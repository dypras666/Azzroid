package azz.util;

import java.util.*;

/** A set made of a map: what is in the set are its keys. */
public final class KeySet<E> extends AbstractSet<E> implements java.io.Serializable {
    private final Map<E, Boolean> m;
    public KeySet(Map<E, Boolean> m) { if (!m.isEmpty()) throw new IllegalArgumentException("Map is non-empty"); this.m = m; }
    @Override public int size() { return m.size(); }
    @Override public boolean isEmpty() { return m.isEmpty(); }
    @Override public boolean contains(Object o) { return m.containsKey(o); }
    @Override public boolean remove(Object o) { return m.remove(o) != null; }
    @Override public boolean add(E e) { return m.put(e, Boolean.TRUE) == null; }
    @Override public void clear() { m.clear(); }
    @Override public Iterator<E> iterator() { return m.keySet().iterator(); }
    @Override public Object[] toArray() { return m.keySet().toArray(); }
    @Override public <T> T[] toArray(T[] a) { return m.keySet().toArray(a); }
    @Override public String toString() { return m.keySet().toString(); }
    @Override public int hashCode() { return m.keySet().hashCode(); }
    @Override public boolean equals(Object o) { return o == this || m.keySet().equals(o); }
}
