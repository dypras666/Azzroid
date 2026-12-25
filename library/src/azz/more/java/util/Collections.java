package azz.more.java.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.Random;
import java.util.TreeMap;
import azz.util.Fixed;
import azz.util.KeySet;
import azz.util.Locked;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.*;

final class Collections {
    private Collections() { }
    static Enumeration emptyEnumeration() { return java.util.Collections.enumeration(java.util.Collections.emptyList()); }
    static ListIterator emptyListIterator() { return java.util.Collections.emptyList().listIterator(); }
    static boolean disjoint(Collection a, Collection b) { for (Object x : a) if (b.contains(x)) return false; return true; }
    static void copy(List to, List from) { if (from.size() > to.size()) throw new IndexOutOfBoundsException("Source does not fit in dest"); for (int i = 0; i < from.size(); i++) to.set(i, from.get(i)); }
    static boolean replaceAll(List l, Object old, Object v) { boolean any = false; for (int i = 0; i < l.size(); i++) if (java.util.Objects.equals(l.get(i), old)) { l.set(i, v); any = true; } return any; }
    static void shuffle(List l) { java.util.Collections.shuffle(l, new Random()); }
    static void rotate(List l, int by) {
        int n = l.size();
        if (n == 0 || (by = Math.floorMod(by, n)) == 0) return;
        List old = new ArrayList(l);
        for (int i = 0; i < n; i++) l.set((i + by) % n, old.get(i));
    }
    static int indexOfSubList(List a, List b) { for (int i = 0; i + b.size() <= a.size(); i++) if (a.subList(i, i + b.size()).equals(b)) return i; return -1; }
    static int lastIndexOfSubList(List a, List b) { for (int i = a.size() - b.size(); i >= 0; i--) if (a.subList(i, i + b.size()).equals(b)) return i; return -1; }

    static final List EMPTY_LIST = new Fixed.NoList();
    static final Set EMPTY_SET = new Fixed.NoSet();
    static final Map EMPTY_MAP = new Fixed.NoMap();
    static List emptyList() { return EMPTY_LIST; }
    static Set emptySet() { return EMPTY_SET; }
    static Map emptyMap() { return EMPTY_MAP; }
    static NavigableSet emptyNavigableSet() { return new Fixed.OfSorted(new TreeSet()); }
    static SortedSet emptySortedSet() { return emptyNavigableSet(); }
    static NavigableMap emptyNavigableMap() { return new Fixed.OfSortedMap(new TreeMap()); }
    static SortedMap emptySortedMap() { return emptyNavigableMap(); }
    static Set singleton(Object o) { Set s = new HashSet(); s.add(o); return new Fixed.OfSet(s); }
    static Map singletonMap(Object k, Object v) { Map m = new HashMap(); m.put(k, v); return new Fixed.OfMap(m); }

    static Collection unmodifiableCollection(Collection c) { return c.getClass() == Fixed.Of.class ? c : new Fixed.Of(c); }
    static Set unmodifiableSet(Set s) { return s.getClass() == Fixed.OfSet.class ? s : new Fixed.OfSet(s); }
    static SortedSet unmodifiableSortedSet(SortedSet s) { return unmodifiableNavigableSet((NavigableSet) s); }
    static NavigableSet unmodifiableNavigableSet(NavigableSet s) { return new Fixed.OfSorted(s); }
    static Map unmodifiableMap(Map m) { return m.getClass() == Fixed.OfMap.class ? m : new Fixed.OfMap(m); }
    static SortedMap unmodifiableSortedMap(SortedMap m) { return unmodifiableNavigableMap((NavigableMap) m); }
    static NavigableMap unmodifiableNavigableMap(NavigableMap m) { return new Fixed.OfSortedMap(m); }

    static Collection synchronizedCollection(Collection c) { return new Locked.Of(c, null); }
    static List synchronizedList(List l) { return l instanceof RandomAccess ? new Locked.OfRandomList(l) : new Locked.OfList(l, null); }
    static Set synchronizedSet(Set s) { return new Locked.OfSet(s, null); }
    static SortedSet synchronizedSortedSet(SortedSet s) { return synchronizedNavigableSet((NavigableSet) s); }
    static NavigableSet synchronizedNavigableSet(NavigableSet s) { return new Locked.OfSorted(s, null); }
    static Map synchronizedMap(Map m) { return new Locked.OfMap(m, null); }
    static SortedMap synchronizedSortedMap(SortedMap m) { return synchronizedNavigableMap((NavigableMap) m); }
    static NavigableMap synchronizedNavigableMap(NavigableMap m) { return new Locked.OfSortedMap(m, null); }

    // These only find mistakes of the program: that something of a wrong class is put in.
    static Collection checkedCollection(Collection c, Class t) { return c; }
    static Queue checkedQueue(Queue c, Class t) { return c; }
    static List checkedList(List c, Class t) { return c; }
    static Set checkedSet(Set c, Class t) { return c; }
    static SortedSet checkedSortedSet(SortedSet c, Class t) { return c; }
    static NavigableSet checkedNavigableSet(NavigableSet c, Class t) { return c; }
    static Map checkedMap(Map m, Class k, Class v) { return m; }
    static SortedMap checkedSortedMap(SortedMap m, Class k, Class v) { return m; }
    static NavigableMap checkedNavigableMap(NavigableMap m, Class k, Class v) { return m; }

    static Set newSetFromMap(Map m) { return new KeySet(m); }
    static Queue asLifoQueue(Deque d) {
        return new AbstractQueue() {
            @Override public boolean offer(Object o) { return d.offerFirst(o); }
            @Override public boolean add(Object o) { d.addFirst(o); return true; }
            @Override public Object poll() { return d.poll(); }
            @Override public Object peek() { return d.peek(); }
            @Override public Iterator iterator() { return d.iterator(); }
            @Override public int size() { return d.size(); }
            @Override public String toString() { return d.toString(); }
        };
    }
    static void swap(List l, int i, int j) { l.set(i, l.set(j, l.get(i))); }
    static void reverse(List l) { for (int i = 0, j = l.size() - 1; i < j; i++, j--) swap(l, i, j); }
    static void shuffle(List l, Random r) { for (int i = l.size(); i > 1; i--) swap(l, i - 1, r.nextInt(i)); }
}
