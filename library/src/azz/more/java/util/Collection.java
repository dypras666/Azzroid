package azz.more.java.util;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class Collection {
    private Collection() { }
    static Stream stream(java.util.Collection c) { return StreamSupport.stream(c.spliterator(), false); }
    static Stream parallelStream(java.util.Collection c) { return StreamSupport.stream(c.spliterator(), true); }
    static boolean removeIf(java.util.Collection c, Predicate p) {
        Objects.requireNonNull(p);
        boolean any = false;
        for (java.util.Iterator i = c.iterator(); i.hasNext(); ) if (p.test(i.next())) { i.remove(); any = true; }
        return any;
    }
}
