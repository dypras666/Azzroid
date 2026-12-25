package azz.more.java.util;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/** What every map can do with get, put, remove and entrySet. */
final class Map {
    private Map() { }
    static void forEach(java.util.Map m, BiConsumer f) { Objects.requireNonNull(f); for (Object x : m.entrySet()) { java.util.Map.Entry e = (java.util.Map.Entry) x; f.accept(e.getKey(), e.getValue()); } }
    static Object putIfAbsent(java.util.Map m, Object k, Object v) { Object old = m.get(k); return old == null ? m.put(k, v) : old; }
    static boolean remove(java.util.Map m, Object k, Object v) { if (!Objects.equals(m.get(k), v) || v == null && !m.containsKey(k)) return false; m.remove(k); return true; }
    static Object replace(java.util.Map m, Object k, Object v) { return m.get(k) != null || m.containsKey(k) ? m.put(k, v) : null; }
    static boolean replace(java.util.Map m, Object k, Object old, Object v) { if (!Objects.equals(m.get(k), old) || old == null && !m.containsKey(k)) return false; m.put(k, v); return true; }
    static void replaceAll(java.util.Map m, BiFunction f) { Objects.requireNonNull(f); for (Object x : m.entrySet()) { java.util.Map.Entry e = (java.util.Map.Entry) x; e.setValue(f.apply(e.getKey(), e.getValue())); } }
    static Object computeIfAbsent(java.util.Map m, Object k, Function f) {
        Objects.requireNonNull(f);
        Object v = m.get(k);
        if (v == null && (v = f.apply(k)) != null) m.put(k, v);
        return v;
    }
    static Object computeIfPresent(java.util.Map m, Object k, BiFunction f) { Objects.requireNonNull(f); Object old = m.get(k); return old == null ? null : put(m, k, f.apply(k, old)); }
    static Object compute(java.util.Map m, Object k, BiFunction f) {
        Object old = m.get(k), v = f.apply(k, old);
        if (v != null) m.put(k, v); else if (old != null || m.containsKey(k)) m.remove(k);
        return v;
    }
    static Object merge(java.util.Map m, Object k, Object v, BiFunction f) { Objects.requireNonNull(f); Objects.requireNonNull(v); Object old = m.get(k); return put(m, k, old == null ? v : f.apply(old, v)); }
    private static Object put(java.util.Map m, Object k, Object v) { if (v == null) m.remove(k); else m.put(k, v); return v; }
    static java.util.Map copyOf(java.util.Map m) {
        java.util.Map c = new java.util.LinkedHashMap();
        for (Object x : m.entrySet()) { java.util.Map.Entry e = (java.util.Map.Entry) x; c.put(Objects.requireNonNull(e.getKey()), Objects.requireNonNull(e.getValue())); }
        return java.util.Collections.unmodifiableMap(c);
    }
}
