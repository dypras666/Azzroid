package azz.more.java.util;

import java.util.ConcurrentModificationException;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Quicker than by an iterator, and closer to what Java does when the list changes meanwhile. */
final class ArrayList {
    private ArrayList() { }
    static void forEach(java.util.ArrayList l, Consumer f) {
        Objects.requireNonNull(f);
        int n = l.size();
        for (int i = 0; i < n && l.size() == n; i++) f.accept(l.get(i));
        if (l.size() != n) throw new ConcurrentModificationException();
    }
    static boolean removeIf(java.util.ArrayList l, Predicate p) {
        Objects.requireNonNull(p);
        int n = l.size(), k = 0;
        Object[] keep = new Object[n];
        for (int i = 0; i < n && l.size() == n; i++) { Object x = l.get(i); if (!p.test(x)) keep[k++] = x; }
        if (l.size() != n) throw new ConcurrentModificationException();
        if (k == n) return false;
        for (int i = 0; i < k; i++) l.set(i, keep[i]);
        l.subList(k, n).clear();
        return true;
    }
}
