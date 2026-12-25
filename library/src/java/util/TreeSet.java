package java.util;

/** A sorted set: the keys of a sorted map. */
public class TreeSet<E> extends azz.util.Keys<E> implements Cloneable, java.io.Serializable {
    TreeSet(NavigableMap<E, Object> m) { super(m); }
    public TreeSet() { this(new TreeMap<E, Object>()); }
    public TreeSet(Comparator<? super E> c) { this(new TreeMap<E, Object>(c)); }
    public TreeSet(Collection<? extends E> c) { this(); addAll(c); }
    public TreeSet(SortedSet<E> s) { this(s.comparator()); addAll(s); }
    @Override protected NavigableSet<E> over(NavigableMap<E, Object> m) { return new TreeSet<>(m); }
    @Override public boolean add(E e) { return m.put(e, Boolean.TRUE) == null; }
    @SuppressWarnings("unchecked") @Override public Object clone() { try { TreeSet<E> s = (TreeSet<E>) super.clone(); s.m = new TreeMap<>((SortedMap<E, Object>) m); return s; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
}
