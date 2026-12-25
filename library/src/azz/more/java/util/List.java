package azz.more.java.util;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.UnaryOperator;

final class List {
    private List() { }
    static void replaceAll(java.util.List l, UnaryOperator f) { Objects.requireNonNull(f); for (java.util.ListIterator i = l.listIterator(); i.hasNext(); ) i.set(f.apply(i.next())); }
    // Both ends of a list, as newer versions of Android have them.
    private static int some(java.util.List l) { int n = l.size(); if (n == 0) throw new NoSuchElementException(); return n; }
    static Object getFirst(java.util.List l) { some(l); return l.get(0); }
    static Object getLast(java.util.List l) { return l.get(some(l) - 1); }
    static Object removeFirst(java.util.List l) { some(l); return l.remove(0); }
    static Object removeLast(java.util.List l) { return l.remove(some(l) - 1); }
    static void addFirst(java.util.List l, Object o) { l.add(0, o); }
    static void addLast(java.util.List l, Object o) { l.add(o); }
}
