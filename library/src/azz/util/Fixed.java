package azz.util;

import java.util.*;
import java.util.function.*;
import java.util.stream.Stream;

/** Collections that show another one, as it is at that time, and refuse to change it. */
public final class Fixed {
    private Fixed() { }
    private static UnsupportedOperationException no() { return new UnsupportedOperationException(); }

    // What is always empty lets itself be cleared: nothing changes by that.
    public static final class NoList<E> extends AbstractList<E> implements RandomAccess, java.io.Serializable {
        @Override public int size() { return 0; }
        @Override public E get(int i) { throw new IndexOutOfBoundsException("Index: " + i); }
    }
    public static final class NoSet<E> extends AbstractSet<E> implements java.io.Serializable {
        @Override public int size() { return 0; }
        @Override public Iterator<E> iterator() { return Collections.emptyIterator(); }
    }
    public static final class NoMap<K, V> extends AbstractMap<K, V> implements java.io.Serializable { @Override public Set<Entry<K, V>> entrySet() { return Collections.emptySet(); } }

    public static class Of<E> implements Collection<E>, java.io.Serializable {
        final Collection<? extends E> c;
        public Of(Collection<? extends E> c) { this.c = Objects.requireNonNull(c); }
        @Override public int size() { return c.size(); }
        @Override public boolean isEmpty() { return c.isEmpty(); }
        @Override public boolean contains(Object o) { return c.contains(o); }
        @Override public boolean containsAll(Collection<?> o) { return c.containsAll(o); }
        @Override public Object[] toArray() { return c.toArray(); }
        @Override public <T> T[] toArray(T[] a) { return c.toArray(a); }
        @Override public String toString() { return c.toString(); }
        @SuppressWarnings("unchecked") @Override public void forEach(Consumer<? super E> f) { ((Collection<E>) c).forEach(f); }
        @SuppressWarnings("unchecked") @Override public Stream<E> stream() { return ((Collection<E>) c).stream(); }
        @Override public Iterator<E> iterator() { return new Walk<>(c.iterator()); }
        @Override public boolean add(E e) { throw no(); }
        @Override public boolean addAll(Collection<? extends E> o) { throw no(); }
        @Override public boolean remove(Object o) { throw no(); }
        @Override public boolean removeAll(Collection<?> o) { throw no(); }
        @Override public boolean retainAll(Collection<?> o) { throw no(); }
        @Override public boolean removeIf(Predicate<? super E> p) { throw no(); }
        @Override public void clear() { throw no(); }
    }
    private static final class Walk<E> implements Iterator<E> {
        private final Iterator<? extends E> i;
        Walk(Iterator<? extends E> i) { this.i = i; }
        @Override public boolean hasNext() { return i.hasNext(); }
        @Override public E next() { return i.next(); }
        @Override public void remove() { throw no(); }
    }
    public static class OfSet<E> extends Of<E> implements Set<E> {
        public OfSet(Set<? extends E> s) { super(s); }
        @Override public boolean equals(Object o) { return o == this || c.equals(o); }
        @Override public int hashCode() { return c.hashCode(); }
    }
    public static final class OfSorted<E> extends OfSet<E> implements NavigableSet<E> {
        private final NavigableSet<E> s;
        public OfSorted(NavigableSet<E> s) { super(s); this.s = s; }
        private static <E> NavigableSet<E> of(NavigableSet<E> s) { return new OfSorted<>(s); }
        @Override public Comparator<? super E> comparator() { return s.comparator(); }
        @Override public E first() { return s.first(); }
        @Override public E last() { return s.last(); }
        @Override public E lower(E e) { return s.lower(e); }
        @Override public E floor(E e) { return s.floor(e); }
        @Override public E ceiling(E e) { return s.ceiling(e); }
        @Override public E higher(E e) { return s.higher(e); }
        @Override public E pollFirst() { throw no(); }
        @Override public E pollLast() { throw no(); }
        @Override public NavigableSet<E> descendingSet() { return of(s.descendingSet()); }
        @Override public Iterator<E> descendingIterator() { return descendingSet().iterator(); }
        @Override public NavigableSet<E> subSet(E a, boolean aIn, E b, boolean bIn) { return of(s.subSet(a, aIn, b, bIn)); }
        @Override public NavigableSet<E> headSet(E b, boolean in) { return of(s.headSet(b, in)); }
        @Override public NavigableSet<E> tailSet(E a, boolean in) { return of(s.tailSet(a, in)); }
        @Override public SortedSet<E> subSet(E a, E b) { return subSet(a, true, b, false); }
        @Override public SortedSet<E> headSet(E b) { return headSet(b, false); }
        @Override public SortedSet<E> tailSet(E a) { return tailSet(a, true); }
    }
    public static class OfMap<K, V> implements Map<K, V>, java.io.Serializable {
        private final Map<? extends K, ? extends V> m;
        public OfMap(Map<? extends K, ? extends V> m) { this.m = Objects.requireNonNull(m); }
        @Override public int size() { return m.size(); }
        @Override public boolean isEmpty() { return m.isEmpty(); }
        @Override public boolean containsKey(Object k) { return m.containsKey(k); }
        @Override public boolean containsValue(Object v) { return m.containsValue(v); }
        @Override public V get(Object k) { return m.get(k); }
        @SuppressWarnings("unchecked") @Override public V getOrDefault(Object k, V v) { return ((Map<K, V>) m).getOrDefault(k, v); }
        @SuppressWarnings("unchecked") @Override public void forEach(BiConsumer<? super K, ? super V> f) { ((Map<K, V>) m).forEach(f); }
        @Override public boolean equals(Object o) { return o == this || m.equals(o); }
        @Override public int hashCode() { return m.hashCode(); }
        @Override public String toString() { return m.toString(); }
        @Override public Set<K> keySet() { return new OfSet<>(m.keySet()); }
        @Override public Collection<V> values() { return new Of<>(m.values()); }
        @SuppressWarnings("unchecked") @Override public Set<Entry<K, V>> entrySet() {
            Set<Entry<K, V>> s = ((Map<K, V>) m).entrySet();
            return new OfSet<Entry<K, V>>(s) {
                @Override public Iterator<Entry<K, V>> iterator() {
                    Iterator<Entry<K, V>> i = s.iterator();
                    return new Iterator<Entry<K, V>>() {
                        @Override public boolean hasNext() { return i.hasNext(); }
                        @Override public Entry<K, V> next() { return new OfEntry<>(i.next()); }
                    };
                }
                @Override public void forEach(Consumer<? super Entry<K, V>> f) { for (Entry<K, V> e : this) f.accept(e); }
                @Override public Stream<Entry<K, V>> stream() { return new ArrayList<>(this).stream(); }
                @Override public Object[] toArray() { Object[] a = s.toArray(); for (int i = 0; i < a.length; i++) a[i] = new OfEntry<>((Entry<K, V>) a[i]); return a; }
                @Override public <T> T[] toArray(T[] a) { T[] b = s.toArray(a); for (int i = 0, n = s.size(); i < n; i++) ((Object[]) b)[i] = new OfEntry<>((Entry<K, V>) b[i]); return b; }
            };
        }
        @Override public V put(K k, V v) { throw no(); }
        @Override public V remove(Object k) { throw no(); }
        @Override public void putAll(Map<? extends K, ? extends V> m) { throw no(); }
        @Override public void clear() { throw no(); }
        @Override public V putIfAbsent(K k, V v) { throw no(); }
        @Override public boolean remove(Object k, Object v) { throw no(); }
        @Override public boolean replace(K k, V old, V v) { throw no(); }
        @Override public V replace(K k, V v) { throw no(); }
        @Override public void replaceAll(BiFunction<? super K, ? super V, ? extends V> f) { throw no(); }
        @Override public V computeIfAbsent(K k, Function<? super K, ? extends V> f) { throw no(); }
        @Override public V computeIfPresent(K k, BiFunction<? super K, ? super V, ? extends V> f) { throw no(); }
        @Override public V compute(K k, BiFunction<? super K, ? super V, ? extends V> f) { throw no(); }
        @Override public V merge(K k, V v, BiFunction<? super V, ? super V, ? extends V> f) { throw no(); }
    }
    private static final class OfEntry<K, V> implements Map.Entry<K, V> {
        private final Map.Entry<? extends K, ? extends V> e;
        OfEntry(Map.Entry<? extends K, ? extends V> e) { this.e = e; }
        @Override public K getKey() { return e.getKey(); }
        @Override public V getValue() { return e.getValue(); }
        @Override public V setValue(V v) { throw no(); }
        @Override public boolean equals(Object o) { return o == this || o instanceof Map.Entry && Objects.equals(getKey(), ((Map.Entry<?, ?>) o).getKey()) && Objects.equals(getValue(), ((Map.Entry<?, ?>) o).getValue()); }
        @Override public int hashCode() { return e.hashCode(); }
        @Override public String toString() { return e.toString(); }
    }
    public static final class OfSortedMap<K, V> extends OfMap<K, V> implements NavigableMap<K, V> {
        private final NavigableMap<K, V> m;
        public OfSortedMap(NavigableMap<K, V> m) { super(m); this.m = m; }
        private static <K, V> NavigableMap<K, V> of(NavigableMap<K, V> m) { return new OfSortedMap<>(m); }
        private static <K, V> Entry<K, V> of(Entry<K, V> e) { return e == null ? null : new OfEntry<>(e); }
        @Override public Comparator<? super K> comparator() { return m.comparator(); }
        @Override public K firstKey() { return m.firstKey(); }
        @Override public K lastKey() { return m.lastKey(); }
        @Override public K lowerKey(K k) { return m.lowerKey(k); }
        @Override public K floorKey(K k) { return m.floorKey(k); }
        @Override public K ceilingKey(K k) { return m.ceilingKey(k); }
        @Override public K higherKey(K k) { return m.higherKey(k); }
        @Override public Entry<K, V> firstEntry() { return of(m.firstEntry()); }
        @Override public Entry<K, V> lastEntry() { return of(m.lastEntry()); }
        @Override public Entry<K, V> lowerEntry(K k) { return of(m.lowerEntry(k)); }
        @Override public Entry<K, V> floorEntry(K k) { return of(m.floorEntry(k)); }
        @Override public Entry<K, V> ceilingEntry(K k) { return of(m.ceilingEntry(k)); }
        @Override public Entry<K, V> higherEntry(K k) { return of(m.higherEntry(k)); }
        @Override public Entry<K, V> pollFirstEntry() { throw no(); }
        @Override public Entry<K, V> pollLastEntry() { throw no(); }
        @Override public NavigableMap<K, V> descendingMap() { return of(m.descendingMap()); }
        @Override public NavigableSet<K> navigableKeySet() { return new OfSorted<>(m.navigableKeySet()); }
        @Override public NavigableSet<K> descendingKeySet() { return new OfSorted<>(m.descendingKeySet()); }
        @Override public NavigableMap<K, V> subMap(K a, boolean aIn, K b, boolean bIn) { return of(m.subMap(a, aIn, b, bIn)); }
        @Override public NavigableMap<K, V> headMap(K b, boolean in) { return of(m.headMap(b, in)); }
        @Override public NavigableMap<K, V> tailMap(K a, boolean in) { return of(m.tailMap(a, in)); }
        @Override public SortedMap<K, V> subMap(K a, K b) { return subMap(a, true, b, false); }
        @Override public SortedMap<K, V> headMap(K b) { return headMap(b, false); }
        @Override public SortedMap<K, V> tailMap(K a) { return tailMap(a, true); }
    }
}
