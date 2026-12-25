package azz.more.java.util;

import java.util.Collection;

final class AbstractList {
    private AbstractList() { }
    static boolean addAll(java.util.AbstractList l, int at, Collection c) {
        if (at < 0 || at > l.size()) throw new IndexOutOfBoundsException("Index: " + at + ", Size: " + l.size());
        for (Object o : c) l.add(at++, o);
        return !c.isEmpty();
    }
    static void removeRange(java.util.AbstractList l, int from, int to) { java.util.ListIterator i = l.listIterator(from); for (int n = to - from; n > 0; n--) { i.next(); i.remove(); } }
}
