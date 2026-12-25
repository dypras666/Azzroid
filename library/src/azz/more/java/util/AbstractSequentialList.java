package azz.more.java.util;

import java.util.Collection;
import java.util.ListIterator;
import java.util.NoSuchElementException;

/** Everything goes by its iterator, the one thing that the app writes. */
final class AbstractSequentialList {
    private AbstractSequentialList() { }
    static Object get(java.util.AbstractSequentialList l, int i) { try { return l.listIterator(i).next(); } catch (NoSuchElementException e) { throw new IndexOutOfBoundsException("Index: " + i); } }
    static Object set(java.util.AbstractSequentialList l, int i, Object o) { try { ListIterator it = l.listIterator(i); Object old = it.next(); it.set(o); return old; } catch (NoSuchElementException e) { throw new IndexOutOfBoundsException("Index: " + i); } }
    static void add(java.util.AbstractSequentialList l, int i, Object o) { l.listIterator(i).add(o); }
    static Object remove(java.util.AbstractSequentialList l, int i) { try { ListIterator it = l.listIterator(i); Object old = it.next(); it.remove(); return old; } catch (NoSuchElementException e) { throw new IndexOutOfBoundsException("Index: " + i); } }
    static boolean addAll(java.util.AbstractSequentialList l, int i, Collection c) { ListIterator it = l.listIterator(i); for (Object o : c) it.add(o); return !c.isEmpty(); }
    static java.util.Iterator iterator(java.util.AbstractSequentialList l) { return l.listIterator(0); }
}
