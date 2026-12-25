package azz.util;

import java.util.*;

/** The keys of a sorted map, as a set that stays bound to it. */
public class Keys<E> extends AbstractSet<E> implements NavigableSet<E> {
    protected NavigableMap<E, Object> m;

    @SuppressWarnings("unchecked") public Keys(NavigableMap<E, ?> m) { this.m = (NavigableMap<E, Object>) m; }
    protected NavigableSet<E> over(NavigableMap<E, Object> m) { return new Keys<>(m); }
    @Override public int size() { return m.size(); }
    @Override public boolean isEmpty() { return m.isEmpty(); }
    @Override public boolean contains(Object o) { return m.containsKey(o); }
    @Override public boolean remove(Object o) { if (!m.containsKey(o)) return false; m.remove(o); return true; }
    @Override public void clear() { m.clear(); }
    @Override public Comparator<? super E> comparator() { return m.comparator(); }
    @Override public Iterator<E> iterator() {
        Iterator<Map.Entry<E, Object>> i = m.entrySet().iterator();
        return new Iterator<E>() {
            @Override public boolean hasNext() { return i.hasNext(); }
            @Override public E next() { return i.next().getKey(); }
            @Override public void remove() { i.remove(); }
        };
    }
    @Override public Iterator<E> descendingIterator() { return descendingSet().iterator(); }
    @Override public E first() { return m.firstKey(); }
    @Override public E last() { return m.lastKey(); }
    @Override public E lower(E e) { return m.lowerKey(e); }
    @Override public E floor(E e) { return m.floorKey(e); }
    @Override public E ceiling(E e) { return m.ceilingKey(e); }
    @Override public E higher(E e) { return m.higherKey(e); }
    @Override public E pollFirst() { Map.Entry<E, ?> e = m.pollFirstEntry(); return e == null ? null : e.getKey(); }
    @Override public E pollLast() { Map.Entry<E, ?> e = m.pollLastEntry(); return e == null ? null : e.getKey(); }
    @Override public NavigableSet<E> descendingSet() { return over(m.descendingMap()); }
    @Override public NavigableSet<E> subSet(E lo, boolean loIn, E hi, boolean hiIn) { return over(m.subMap(lo, loIn, hi, hiIn)); }
    @Override public NavigableSet<E> headSet(E hi, boolean in) { return over(m.headMap(hi, in)); }
    @Override public NavigableSet<E> tailSet(E lo, boolean in) { return over(m.tailMap(lo, in)); }
    @Override public SortedSet<E> subSet(E lo, E hi) { return subSet(lo, true, hi, false); }
    @Override public SortedSet<E> headSet(E hi) { return headSet(hi, false); }
    @Override public SortedSet<E> tailSet(E lo) { return tailSet(lo, true); }
}
