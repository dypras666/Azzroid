package azz.util;

import java.util.*;

/** Part of a sorted map, or all of it, up or down, that stays bound to it. */
public final class Range<K, V> extends AbstractMap<K, V> implements NavigableMap<K, V> {
    private final NavigableMap<K, V> m;
    /** Each end of the part: whether there is one, where it is, and whether it belongs to the part. */
    private final boolean from, to, fromIn, toIn, down;
    private final K lo, hi;

    public Range(NavigableMap<K, V> m, boolean from, K lo, boolean fromIn, boolean to, K hi, boolean toIn, boolean down) {
        this.m = m; this.from = from; this.lo = lo; this.fromIn = fromIn; this.to = to; this.hi = hi; this.toIn = toIn; this.down = down;
        if (from && to && compare(lo, hi) > 0) throw new IllegalArgumentException("fromKey > toKey");
        if (from) compare(lo, lo);
        if (to) compare(hi, hi);
    }
    @SuppressWarnings("unchecked") private int compare(Object a, Object b) { Comparator<? super K> c = m.comparator(); return c == null ? ((Comparable<Object>) a).compareTo(b) : c.compare((K) a, (K) b); }
    private boolean low(Object k) { if (!from) return false; int c = compare(k, lo); return c < 0 || c == 0 && !fromIn; }
    private boolean high(Object k) { if (!to) return false; int c = compare(k, hi); return c > 0 || c == 0 && !toIn; }
    private boolean in(Object k) { return !low(k) && !high(k); }
    private Map.Entry<K, V> check(Map.Entry<K, V> e) { return e == null || !in(e.getKey()) ? null : e; }
    private static <K> K key(Map.Entry<K, ?> e) { return e == null ? null : e.getKey(); }
    private Map.Entry<K, V> least() { return check(!from ? m.firstEntry() : fromIn ? m.ceilingEntry(lo) : m.higherEntry(lo)); }
    private Map.Entry<K, V> most() { return check(!to ? m.lastEntry() : toIn ? m.floorEntry(hi) : m.lowerEntry(hi)); }
    /** The next one above `k`, or below it. */
    private Map.Entry<K, V> above(K k, boolean self) { return low(k) ? least() : check(self ? m.ceilingEntry(k) : m.higherEntry(k)); }
    private Map.Entry<K, V> below(K k, boolean self) { return high(k) ? most() : check(self ? m.floorEntry(k) : m.lowerEntry(k)); }

    @Override public int size() { if (!from && !to) return m.size(); int n = 0; for (Map.Entry<K, V> e = least(); e != null; e = above(e.getKey(), false)) n++; return n; }
    @Override public boolean isEmpty() { return least() == null; }
    @Override public boolean containsKey(Object k) { return in(k) && m.containsKey(k); }
    @Override public V get(Object k) { return in(k) ? m.get(k) : null; }
    @Override public V put(K k, V v) { if (!in(k)) throw new IllegalArgumentException("key out of range"); return m.put(k, v); }
    @Override public V remove(Object k) { return in(k) ? m.remove(k) : null; }
    @Override public void clear() { for (Map.Entry<K, V> e = least(); e != null; e = above(e.getKey(), false)) m.remove(e.getKey()); }
    @Override public Comparator<? super K> comparator() { return down ? Collections.reverseOrder(m.comparator()) : m.comparator(); }
    @Override public Map.Entry<K, V> firstEntry() { return down ? most() : least(); }
    @Override public Map.Entry<K, V> lastEntry() { return down ? least() : most(); }
    @Override public Map.Entry<K, V> lowerEntry(K k) { return down ? above(k, false) : below(k, false); }
    @Override public Map.Entry<K, V> floorEntry(K k) { return down ? above(k, true) : below(k, true); }
    @Override public Map.Entry<K, V> ceilingEntry(K k) { return down ? below(k, true) : above(k, true); }
    @Override public Map.Entry<K, V> higherEntry(K k) { return down ? below(k, false) : above(k, false); }
    @Override public K firstKey() { Map.Entry<K, V> e = firstEntry(); if (e == null) throw new NoSuchElementException(); return e.getKey(); }
    @Override public K lastKey() { Map.Entry<K, V> e = lastEntry(); if (e == null) throw new NoSuchElementException(); return e.getKey(); }
    @Override public K lowerKey(K k) { return key(lowerEntry(k)); }
    @Override public K floorKey(K k) { return key(floorEntry(k)); }
    @Override public K ceilingKey(K k) { return key(ceilingEntry(k)); }
    @Override public K higherKey(K k) { return key(higherEntry(k)); }
    @Override public Map.Entry<K, V> pollFirstEntry() { return poll(firstEntry()); }
    @Override public Map.Entry<K, V> pollLastEntry() { return poll(lastEntry()); }
    private Map.Entry<K, V> poll(Map.Entry<K, V> e) { if (e != null) m.remove(e.getKey()); return e; }
    @Override public NavigableMap<K, V> descendingMap() { return new Range<>(m, from, lo, fromIn, to, hi, toIn, !down); }
    @Override public NavigableSet<K> navigableKeySet() { return new Keys<>(this); }
    @Override public Set<K> keySet() { return navigableKeySet(); }
    @Override public NavigableSet<K> descendingKeySet() { return new Keys<>(descendingMap()); }
    /** A part of this part. An end that is not given stays where it is. */
    private NavigableMap<K, V> part(boolean a, K first, boolean firstIn, boolean b, K last, boolean lastIn) {
        if (down) { boolean x = a; a = b; b = x; K k = first; first = last; last = k; x = firstIn; firstIn = lastIn; lastIn = x; }
        if (a && !inside(first, firstIn)) throw new IllegalArgumentException("fromKey out of range");
        if (b && !inside(last, lastIn)) throw new IllegalArgumentException("toKey out of range");
        return new Range<>(m, a || from, a ? first : lo, a ? firstIn : fromIn, b || to, b ? last : hi, b ? lastIn : toIn, down);
    }
    private boolean inside(K k, boolean belongs) { return belongs ? in(k) : (!from || compare(k, lo) >= 0) && (!to || compare(k, hi) <= 0); }
    @Override public NavigableMap<K, V> subMap(K a, boolean aIn, K b, boolean bIn) { return part(true, a, aIn, true, b, bIn); }
    @Override public NavigableMap<K, V> headMap(K b, boolean in) { return part(false, null, false, true, b, in); }
    @Override public NavigableMap<K, V> tailMap(K a, boolean in) { return part(true, a, in, false, null, false); }
    @Override public SortedMap<K, V> subMap(K a, K b) { return subMap(a, true, b, false); }
    @Override public SortedMap<K, V> headMap(K b) { return headMap(b, false); }
    @Override public SortedMap<K, V> tailMap(K a) { return tailMap(a, true); }
    @Override public Set<Map.Entry<K, V>> entrySet() {
        return new AbstractSet<Map.Entry<K, V>>() {
            @Override public int size() { return Range.this.size(); }
            @Override public boolean isEmpty() { return Range.this.isEmpty(); }
            @Override public void clear() { Range.this.clear(); }
            @Override public Iterator<Map.Entry<K, V>> iterator() {
                return new Iterator<Map.Entry<K, V>>() {
                    private Map.Entry<K, V> next = firstEntry(), last;
                    @Override public boolean hasNext() { return next != null; }
                    @Override public Map.Entry<K, V> next() { if (next == null) throw new NoSuchElementException(); last = next; next = higherEntry(last.getKey()); return last; }
                    @Override public void remove() { if (last == null) throw new IllegalStateException(); m.remove(last.getKey()); last = null; }
                };
            }
        };
    }
}
