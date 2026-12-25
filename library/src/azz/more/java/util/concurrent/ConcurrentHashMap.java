package azz.more.java.util.concurrent;

import azz.util.Busy;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Function;

/** What works out a value: only one thread at a time does so for a key, and what others put there meanwhile counts. */
final class ConcurrentHashMap {
    private ConcurrentHashMap() { }
    static Object computeIfAbsent(java.util.concurrent.ConcurrentHashMap m, Object k, Function f) {
        Objects.requireNonNull(f);
        Object v = m.get(k);
        if (v != null) return v;
        Busy b = Busy.enter(m, k);
        try {
            if ((v = m.get(k)) != null || (v = f.apply(k)) == null) return v;
            Object old = m.putIfAbsent(k, v);
            return old == null ? v : old;
        } finally { b.leave(); }
    }
    static Object computeIfPresent(java.util.concurrent.ConcurrentHashMap m, Object k, BiFunction f) { Objects.requireNonNull(f); return m.get(k) == null ? null : work(m, k, null, f, 1); }
    static Object compute(java.util.concurrent.ConcurrentHashMap m, Object k, BiFunction f) { Objects.requireNonNull(f); return work(m, k, null, f, 0); }
    static Object merge(java.util.concurrent.ConcurrentHashMap m, Object k, Object v, BiFunction f) { Objects.requireNonNull(f); return work(m, k, Objects.requireNonNull(v), f, 2); }
    private static Object work(java.util.concurrent.ConcurrentHashMap m, Object k, Object with, BiFunction f, int kind) {
        Busy b = Busy.enter(m, Objects.requireNonNull(k));
        try {
            for (;;) {
                Object old = m.get(k), v;
                if (kind == 0) v = f.apply(k, old); else if (kind == 1) { if (old == null) return null; v = f.apply(k, old); } else v = old == null ? with : f.apply(old, with);
                if (old == null ? v == null || m.putIfAbsent(k, v) == null : v == null ? m.remove(k, old) : m.replace(k, old, v)) return v;
            }
        } finally { b.leave(); }
    }
}
