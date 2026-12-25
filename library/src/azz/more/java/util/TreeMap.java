package azz.more.java.util;

import azz.util.Keys;
import azz.util.Range;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.SortedMap;

/** The views of a tree map. */
final class TreeMap {
    private TreeMap() { }
    static NavigableMap subMap(java.util.TreeMap m, Object a, boolean aIn, Object b, boolean bIn) { return new Range(m, true, a, aIn, true, b, bIn, false); }
    static NavigableMap headMap(java.util.TreeMap m, Object b, boolean in) { return new Range(m, false, null, false, true, b, in, false); }
    static NavigableMap tailMap(java.util.TreeMap m, Object a, boolean in) { return new Range(m, true, a, in, false, null, false, false); }
    static SortedMap subMap(java.util.TreeMap m, Object a, Object b) { return subMap(m, a, true, b, false); }
    static SortedMap headMap(java.util.TreeMap m, Object b) { return headMap(m, b, false); }
    static SortedMap tailMap(java.util.TreeMap m, Object a) { return tailMap(m, a, true); }
    static NavigableMap descendingMap(java.util.TreeMap m) { return new Range(m, false, null, false, false, null, false, true); }
    static NavigableSet navigableKeySet(java.util.TreeMap m) { return new Keys(m); }
    static NavigableSet descendingKeySet(java.util.TreeMap m) { return new Keys(descendingMap(m)); }
}
