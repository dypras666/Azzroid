package azz.more.java.util;

import java.util.function.BiFunction;
import java.util.function.Function;

final class Hashtable {
    private Hashtable() { }
    static Object computeIfAbsent(java.util.Hashtable t, Object k, Function f) { synchronized (t) { return azz.more.java.util.Map.computeIfAbsent(t, k, f); } }
    static Object computeIfPresent(java.util.Hashtable t, Object k, BiFunction f) { synchronized (t) { return azz.more.java.util.Map.computeIfPresent(t, k, f); } }
    static Object compute(java.util.Hashtable t, Object k, BiFunction f) { synchronized (t) { return azz.more.java.util.Map.compute(t, k, f); } }
    static Object merge(java.util.Hashtable t, Object k, Object v, BiFunction f) { synchronized (t) { return azz.more.java.util.Map.merge(t, k, v, f); } }
}
