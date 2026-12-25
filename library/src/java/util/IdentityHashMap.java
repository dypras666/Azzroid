package java.util;

/** A map that takes two keys for the same only if they are one object. */
public class IdentityHashMap<K, V> extends AbstractMap<K, V> implements java.io.Serializable, Cloneable {
    private static final Object NULL = new Object();
    // Keys at even places, each with its value behind it. A free place holds null, and there is always one.
    private Object[] t;
    private int size;

    public IdentityHashMap() { this(32); }
    public IdentityHashMap(int expected) { if (expected < 0) throw new IllegalArgumentException("expectedMaxSize is negative: " + expected); int n = 8; while (n < expected * 3 && n < 1 << 29) n <<= 1; t = new Object[n]; }
    public IdentityHashMap(Map<? extends K, ? extends V> m) { this(m.size()); putAll(m); }
    private static int start(Object k, int n) { int h = System.identityHashCode(k); h ^= h >>> 16; return (h << 1) & (n - 1); }
    /** Where the key is, or the free place for it. */
    private static int find(Object[] t, Object k) { int i = start(k, t.length); while (t[i] != null && t[i] != k) i = (i + 2) & (t.length - 1); return i; }
    private static Object in(Object k) { return k == null ? NULL : k; }
    @Override public int size() { return size; }
    @Override public boolean isEmpty() { return size == 0; }
    @Override public boolean containsKey(Object k) { return t[find(t, in(k))] != null; }
    @Override public boolean containsValue(Object v) { for (int i = 0; i < t.length; i += 2) if (t[i] != null && t[i + 1] == v) return true; return false; }
    @SuppressWarnings("unchecked") @Override public V get(Object k) { return (V) t[find(t, in(k)) + 1]; }
    @SuppressWarnings("unchecked") @Override public V put(K k, V v) {
        int i = find(t, in(k));
        if (t[i] == null) {
            if ((size + 1) * 3 > t.length) {
                Object[] n = new Object[t.length * 2];
                for (int j = 0; j < t.length; j += 2) if (t[j] != null) { int p = find(n, t[j]); n[p] = t[j]; n[p + 1] = t[j + 1]; }
                t = n;
                i = find(t, in(k));
            }
            t[i] = in(k);
            size++;
        }
        Object old = t[i + 1];
        t[i + 1] = v;
        return (V) old;
    }
    @Override public V remove(Object k) { int i = find(t, in(k)); return t[i] == null ? null : take(i); }
    @SuppressWarnings("unchecked") private V take(int i) {
        Object old = t[i + 1];
        t[i] = t[i + 1] = null;
        size--;
        // Those behind it may have been kept from their own place by it.
        for (int j = (i + 2) & (t.length - 1); t[j] != null; j = (j + 2) & (t.length - 1)) {
            Object k = t[j], v = t[j + 1];
            t[j] = t[j + 1] = null;
            int p = find(t, k);
            t[p] = k;
            t[p + 1] = v;
        }
        return (V) old;
    }
    @Override public void clear() { Arrays.fill(t, null); size = 0; }
    private abstract class Walk<T> implements Iterator<T> {
        // The keys as they were: taking one out moves others.
        private final Object[] keys = new Object[size];
        private int next;
        Walk() { int n = 0; for (int i = 0; i < t.length; i += 2) if (t[i] != null) keys[n++] = t[i]; }
        abstract T of(K k);
        @Override public boolean hasNext() { return next < keys.length; }
        @SuppressWarnings("unchecked") @Override public T next() { if (next >= keys.length) throw new NoSuchElementException(); Object k = keys[next++]; return of(k == NULL ? null : (K) k); }
        @Override public void remove() { if (next == 0 || keys[next - 1] == null) throw new IllegalStateException(); IdentityHashMap.this.remove(keys[next - 1] == NULL ? null : keys[next - 1]); keys[next - 1] = null; }
    }
    @Override public Set<K> keySet() {
        return new AbstractSet<K>() {
            @Override public int size() { return size; }
            @Override public boolean contains(Object k) { return containsKey(k); }
            @Override public boolean remove(Object k) { int n = size; IdentityHashMap.this.remove(k); return size != n; }
            @Override public void clear() { IdentityHashMap.this.clear(); }
            @Override public Iterator<K> iterator() { return new Walk<K>() { @Override K of(K k) { return k; } }; }
            @Override public int hashCode() { int h = 0; for (Object k : this) h += System.identityHashCode(k); return h; }
        };
    }
    @Override public Collection<V> values() {
        return new AbstractCollection<V>() {
            @Override public int size() { return size; }
            @Override public boolean contains(Object v) { return containsValue(v); }
            @Override public void clear() { IdentityHashMap.this.clear(); }
            @Override public Iterator<V> iterator() { return new Walk<V>() { @Override V of(K k) { return get(k); } }; }
        };
    }
    private class One extends SimpleEntry<K, V> {
        One(K k) { super(k, IdentityHashMap.this.get(k)); }
        @Override public V setValue(V v) { IdentityHashMap.this.put(getKey(), v); return super.setValue(v); }
        @Override public boolean equals(Object o) { return o instanceof Map.Entry && ((Map.Entry<?, ?>) o).getKey() == getKey() && ((Map.Entry<?, ?>) o).getValue() == getValue(); }
        @Override public int hashCode() { return System.identityHashCode(getKey()) ^ System.identityHashCode(getValue()); }
    }
    @Override public Set<Map.Entry<K, V>> entrySet() {
        return new AbstractSet<Map.Entry<K, V>>() {
            @Override public int size() { return size; }
            @Override public boolean contains(Object o) { return o instanceof Map.Entry && containsKey(((Map.Entry<?, ?>) o).getKey()) && get(((Map.Entry<?, ?>) o).getKey()) == ((Map.Entry<?, ?>) o).getValue(); }
            @Override public boolean remove(Object o) { if (!contains(o)) return false; IdentityHashMap.this.remove(((Map.Entry<?, ?>) o).getKey()); return true; }
            @Override public void clear() { IdentityHashMap.this.clear(); }
            @Override public Iterator<Map.Entry<K, V>> iterator() { return new Walk<Map.Entry<K, V>>() { @Override Map.Entry<K, V> of(K k) { return new One(k); } }; }
        };
    }
    @Override public boolean equals(Object o) { return o == this || o instanceof IdentityHashMap && entrySet().equals(((IdentityHashMap<?, ?>) o).entrySet()) || o instanceof Map && !(o instanceof IdentityHashMap) && entrySet().equals(((Map<?, ?>) o).entrySet()); }
    @Override public int hashCode() { int h = 0; for (Map.Entry<K, V> e : entrySet()) h += e.hashCode(); return h; }
    @SuppressWarnings("unchecked") @Override public Object clone() { try { IdentityHashMap<K, V> m = (IdentityHashMap<K, V>) super.clone(); m.t = t.clone(); return m; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
}
