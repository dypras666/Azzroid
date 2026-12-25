package azz.util;

import java.util.*;
import java.util.function.*;
import java.util.stream.Stream;

/** Collections that let one thread at a time at another one. Whoever goes through one with an iterator holds its lock meanwhile. */
public final class Locked {
    private Locked() { }

    public static class Of<E> implements Collection<E>, java.io.Serializable {
        final Collection<E> c;
        final Object lock;
        public Of(Collection<E> c, Object lock) { this.c = Objects.requireNonNull(c); this.lock = lock == null ? this : lock; }
        @Override public int size() { synchronized (lock) { return c.size(); } }
        @Override public boolean isEmpty() { synchronized (lock) { return c.isEmpty(); } }
        @Override public boolean contains(Object o) { synchronized (lock) { return c.contains(o); } }
        @Override public boolean containsAll(Collection<?> o) { synchronized (lock) { return c.containsAll(o); } }
        @Override public Object[] toArray() { synchronized (lock) { return c.toArray(); } }
        @Override public <T> T[] toArray(T[] a) { synchronized (lock) { return c.toArray(a); } }
        @Override public String toString() { synchronized (lock) { return c.toString(); } }
        @Override public Iterator<E> iterator() { return c.iterator(); }
        @Override public Spliterator<E> spliterator() { return c.spliterator(); }
        @Override public Stream<E> stream() { return c.stream(); }
        @Override public Stream<E> parallelStream() { return c.parallelStream(); }
        @Override public boolean add(E e) { synchronized (lock) { return c.add(e); } }
        @Override public boolean addAll(Collection<? extends E> o) { synchronized (lock) { return c.addAll(o); } }
        @Override public boolean remove(Object o) { synchronized (lock) { return c.remove(o); } }
        @Override public boolean removeAll(Collection<?> o) { synchronized (lock) { return c.removeAll(o); } }
        @Override public boolean retainAll(Collection<?> o) { synchronized (lock) { return c.retainAll(o); } }
        @Override public boolean removeIf(Predicate<? super E> p) { synchronized (lock) { return c.removeIf(p); } }
        @Override public void forEach(Consumer<? super E> f) { synchronized (lock) { c.forEach(f); } }
        @Override public void clear() { synchronized (lock) { c.clear(); } }
    }
    public static class OfList<E> extends Of<E> implements List<E> {
        private final List<E> l;
        public OfList(List<E> l, Object lock) { super(l, lock); this.l = l; }
        @Override public boolean equals(Object o) { if (o == this) return true; synchronized (lock) { return l.equals(o); } }
        @Override public int hashCode() { synchronized (lock) { return l.hashCode(); } }
        @Override public E get(int i) { synchronized (lock) { return l.get(i); } }
        @Override public E set(int i, E e) { synchronized (lock) { return l.set(i, e); } }
        @Override public void add(int i, E e) { synchronized (lock) { l.add(i, e); } }
        @Override public E remove(int i) { synchronized (lock) { return l.remove(i); } }
        @Override public int indexOf(Object o) { synchronized (lock) { return l.indexOf(o); } }
        @Override public int lastIndexOf(Object o) { synchronized (lock) { return l.lastIndexOf(o); } }
        @Override public boolean addAll(int i, Collection<? extends E> o) { synchronized (lock) { return l.addAll(i, o); } }
        @Override public ListIterator<E> listIterator() { return l.listIterator(); }
        @Override public ListIterator<E> listIterator(int i) { return l.listIterator(i); }
        @Override public List<E> subList(int from, int to) { synchronized (lock) { return new OfList<>(l.subList(from, to), lock); } }
        @Override public void replaceAll(UnaryOperator<E> f) { synchronized (lock) { l.replaceAll(f); } }
        @Override public void sort(Comparator<? super E> c) { synchronized (lock) { l.sort(c); } }
    }
    public static class OfRandomList<E> extends OfList<E> implements RandomAccess { public OfRandomList(List<E> l) { super(l, null); } }
    public static class OfSet<E> extends Of<E> implements Set<E> {
        public OfSet(Set<E> s, Object lock) { super(s, lock); }
        @Override public boolean equals(Object o) { if (o == this) return true; synchronized (lock) { return c.equals(o); } }
        @Override public int hashCode() { synchronized (lock) { return c.hashCode(); } }
    }
    public static final class OfSorted<E> extends OfSet<E> implements NavigableSet<E> {
        private final NavigableSet<E> s;
        public OfSorted(NavigableSet<E> s, Object lock) { super(s, lock); this.s = s; }
        private NavigableSet<E> of(NavigableSet<E> s) { return new OfSorted<>(s, lock); }
        @Override public Comparator<? super E> comparator() { return s.comparator(); }
        @Override public E first() { synchronized (lock) { return s.first(); } }
        @Override public E last() { synchronized (lock) { return s.last(); } }
        @Override public E lower(E e) { synchronized (lock) { return s.lower(e); } }
        @Override public E floor(E e) { synchronized (lock) { return s.floor(e); } }
        @Override public E ceiling(E e) { synchronized (lock) { return s.ceiling(e); } }
        @Override public E higher(E e) { synchronized (lock) { return s.higher(e); } }
        @Override public E pollFirst() { synchronized (lock) { return s.pollFirst(); } }
        @Override public E pollLast() { synchronized (lock) { return s.pollLast(); } }
        @Override public NavigableSet<E> descendingSet() { synchronized (lock) { return of(s.descendingSet()); } }
        @Override public Iterator<E> descendingIterator() { return s.descendingIterator(); }
        @Override public NavigableSet<E> subSet(E a, boolean aIn, E b, boolean bIn) { synchronized (lock) { return of(s.subSet(a, aIn, b, bIn)); } }
        @Override public NavigableSet<E> headSet(E b, boolean in) { synchronized (lock) { return of(s.headSet(b, in)); } }
        @Override public NavigableSet<E> tailSet(E a, boolean in) { synchronized (lock) { return of(s.tailSet(a, in)); } }
        @Override public SortedSet<E> subSet(E a, E b) { return subSet(a, true, b, false); }
        @Override public SortedSet<E> headSet(E b) { return headSet(b, false); }
        @Override public SortedSet<E> tailSet(E a) { return tailSet(a, true); }
    }
    public static class OfMap<K, V> implements Map<K, V>, java.io.Serializable {
        private final Map<K, V> m;
        final Object lock;
        public OfMap(Map<K, V> m, Object lock) { this.m = Objects.requireNonNull(m); this.lock = lock == null ? this : lock; }
        @Override public int size() { synchronized (lock) { return m.size(); } }
        @Override public boolean isEmpty() { synchronized (lock) { return m.isEmpty(); } }
        @Override public boolean containsKey(Object k) { synchronized (lock) { return m.containsKey(k); } }
        @Override public boolean containsValue(Object v) { synchronized (lock) { return m.containsValue(v); } }
        @Override public V get(Object k) { synchronized (lock) { return m.get(k); } }
        @Override public V getOrDefault(Object k, V v) { synchronized (lock) { return m.getOrDefault(k, v); } }
        @Override public V put(K k, V v) { synchronized (lock) { return m.put(k, v); } }
        @Override public V remove(Object k) { synchronized (lock) { return m.remove(k); } }
        @Override public void putAll(Map<? extends K, ? extends V> o) { synchronized (lock) { m.putAll(o); } }
        @Override public void clear() { synchronized (lock) { m.clear(); } }
        @Override public Set<K> keySet() { synchronized (lock) { return new OfSet<>(m.keySet(), lock); } }
        @Override public Collection<V> values() { synchronized (lock) { return new Of<>(m.values(), lock); } }
        @Override public Set<Entry<K, V>> entrySet() { synchronized (lock) { return new OfSet<>(m.entrySet(), lock); } }
        @Override public boolean equals(Object o) { if (o == this) return true; synchronized (lock) { return m.equals(o); } }
        @Override public int hashCode() { synchronized (lock) { return m.hashCode(); } }
        @Override public String toString() { synchronized (lock) { return m.toString(); } }
        @Override public void forEach(BiConsumer<? super K, ? super V> f) { synchronized (lock) { m.forEach(f); } }
        @Override public void replaceAll(BiFunction<? super K, ? super V, ? extends V> f) { synchronized (lock) { m.replaceAll(f); } }
        @Override public V putIfAbsent(K k, V v) { synchronized (lock) { return m.putIfAbsent(k, v); } }
        @Override public boolean remove(Object k, Object v) { synchronized (lock) { return m.remove(k, v); } }
        @Override public boolean replace(K k, V old, V v) { synchronized (lock) { return m.replace(k, old, v); } }
        @Override public V replace(K k, V v) { synchronized (lock) { return m.replace(k, v); } }
        @Override public V computeIfAbsent(K k, Function<? super K, ? extends V> f) { synchronized (lock) { return m.computeIfAbsent(k, f); } }
        @Override public V computeIfPresent(K k, BiFunction<? super K, ? super V, ? extends V> f) { synchronized (lock) { return m.computeIfPresent(k, f); } }
        @Override public V compute(K k, BiFunction<? super K, ? super V, ? extends V> f) { synchronized (lock) { return m.compute(k, f); } }
        @Override public V merge(K k, V v, BiFunction<? super V, ? super V, ? extends V> f) { synchronized (lock) { return m.merge(k, v, f); } }
    }
    public static final class OfSortedMap<K, V> extends OfMap<K, V> implements NavigableMap<K, V> {
        private final NavigableMap<K, V> m;
        public OfSortedMap(NavigableMap<K, V> m, Object lock) { super(m, lock); this.m = m; }
        private NavigableMap<K, V> of(NavigableMap<K, V> m) { return new OfSortedMap<>(m, lock); }
        private NavigableSet<K> of(NavigableSet<K> s) { return new OfSorted<>(s, lock); }
        @Override public Comparator<? super K> comparator() { return m.comparator(); }
        @Override public K firstKey() { synchronized (lock) { return m.firstKey(); } }
        @Override public K lastKey() { synchronized (lock) { return m.lastKey(); } }
        @Override public K lowerKey(K k) { synchronized (lock) { return m.lowerKey(k); } }
        @Override public K floorKey(K k) { synchronized (lock) { return m.floorKey(k); } }
        @Override public K ceilingKey(K k) { synchronized (lock) { return m.ceilingKey(k); } }
        @Override public K higherKey(K k) { synchronized (lock) { return m.higherKey(k); } }
        @Override public Entry<K, V> firstEntry() { synchronized (lock) { return m.firstEntry(); } }
        @Override public Entry<K, V> lastEntry() { synchronized (lock) { return m.lastEntry(); } }
        @Override public Entry<K, V> lowerEntry(K k) { synchronized (lock) { return m.lowerEntry(k); } }
        @Override public Entry<K, V> floorEntry(K k) { synchronized (lock) { return m.floorEntry(k); } }
        @Override public Entry<K, V> ceilingEntry(K k) { synchronized (lock) { return m.ceilingEntry(k); } }
        @Override public Entry<K, V> higherEntry(K k) { synchronized (lock) { return m.higherEntry(k); } }
        @Override public Entry<K, V> pollFirstEntry() { synchronized (lock) { return m.pollFirstEntry(); } }
        @Override public Entry<K, V> pollLastEntry() { synchronized (lock) { return m.pollLastEntry(); } }
        @Override public NavigableMap<K, V> descendingMap() { synchronized (lock) { return of(m.descendingMap()); } }
        @Override public NavigableSet<K> navigableKeySet() { synchronized (lock) { return of(m.navigableKeySet()); } }
        @Override public NavigableSet<K> descendingKeySet() { synchronized (lock) { return of(m.descendingKeySet()); } }
        @Override public NavigableMap<K, V> subMap(K a, boolean aIn, K b, boolean bIn) { synchronized (lock) { return of(m.subMap(a, aIn, b, bIn)); } }
        @Override public NavigableMap<K, V> headMap(K b, boolean in) { synchronized (lock) { return of(m.headMap(b, in)); } }
        @Override public NavigableMap<K, V> tailMap(K a, boolean in) { synchronized (lock) { return of(m.tailMap(a, in)); } }
        @Override public SortedMap<K, V> subMap(K a, K b) { return subMap(a, true, b, false); }
        @Override public SortedMap<K, V> headMap(K b) { return headMap(b, false); }
        @Override public SortedMap<K, V> tailMap(K a) { return tailMap(a, true); }
    }
}
