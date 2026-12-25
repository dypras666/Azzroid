package java.util.concurrent;

import java.util.*;

/** A sorted set for several threads: the keys of a map of that kind. */
public class ConcurrentSkipListSet<E> extends azz.util.Keys<E> implements Cloneable, java.io.Serializable {
    ConcurrentSkipListSet(NavigableMap<E, Object> m) { super(m); }
    public ConcurrentSkipListSet() { this(new ConcurrentSkipListMap<E, Object>()); }
    public ConcurrentSkipListSet(Comparator<? super E> c) { this(new ConcurrentSkipListMap<E, Object>(c)); }
    public ConcurrentSkipListSet(Collection<? extends E> c) { this(); addAll(c); }
    public ConcurrentSkipListSet(SortedSet<E> s) { this(s.comparator()); addAll(s); }
    @Override protected NavigableSet<E> over(NavigableMap<E, Object> m) { return new ConcurrentSkipListSet<>(m); }
    @Override public boolean add(E e) { return m.putIfAbsent(e, Boolean.TRUE) == null; }
    @SuppressWarnings("unchecked") @Override public ConcurrentSkipListSet<E> clone() { try { ConcurrentSkipListSet<E> s = (ConcurrentSkipListSet<E>) super.clone(); s.m = new ConcurrentSkipListMap<>((SortedMap<E, Object>) m); return s; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
}
