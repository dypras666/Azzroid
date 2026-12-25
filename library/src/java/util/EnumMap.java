package java.util;

/** A map from the constants of one enum, in their order there. */
public class EnumMap<K extends Enum<K>, V> extends AbstractMap<K, V> implements java.io.Serializable, Cloneable {
    private static final Object NULL = new Object();
    private Class<K> type;
    private K[] all;
    private Object[] values;
    private int size;

    public EnumMap(Class<K> type) { start(type); }
    public EnumMap(EnumMap<K, ? extends V> m) { start(m.type); putAll(m); }
    public EnumMap(Map<K, ? extends V> m) {
        if (m instanceof EnumMap) start(((EnumMap<K, ?>) m).type);
        else if (m.isEmpty()) throw new IllegalArgumentException("Specified map is empty");
        else start(m.keySet().iterator().next().getDeclaringClass());
        putAll(m);
    }
    private void start(Class<K> t) { type = t; all = t.getEnumConstants(); values = new Object[all.length]; }
    private boolean ours(Object o) { return o != null && (o.getClass() == type || ((Object) o.getClass().getSuperclass()) == type); }
    @SuppressWarnings("unchecked") private V plain(Object v) { return v == NULL ? null : (V) v; }
    @Override public int size() { return size; }
    @Override public boolean isEmpty() { return size == 0; }
    @Override public boolean containsKey(Object k) { return ours(k) && values[((Enum<?>) k).ordinal()] != null; }
    @Override public boolean containsValue(Object v) { Object x = v == null ? NULL : v; for (Object o : values) if (x.equals(o)) return true; return false; }
    @Override public V get(Object k) { return ours(k) ? plain(values[((Enum<?>) k).ordinal()]) : null; }
    @Override public V put(K k, V v) {
        if (!ours(k)) { if (k == null) throw new NullPointerException(); throw new ClassCastException(k.getClass() + " != " + type); }
        int i = k.ordinal();
        Object old = values[i];
        values[i] = v == null ? NULL : v;
        if (old == null) size++;
        return plain(old);
    }
    @Override public V remove(Object k) {
        if (!ours(k)) return null;
        int i = ((Enum<?>) k).ordinal();
        Object old = values[i];
        values[i] = null;
        if (old != null) size--;
        return plain(old);
    }
    @Override public void clear() { Arrays.fill(values, null); size = 0; }
    private abstract class Walk<T> implements Iterator<T> {
        private int next = after(0), last = -1;
        private int after(int i) { while (i < values.length && values[i] == null) i++; return i; }
        abstract T of(int i);
        @Override public boolean hasNext() { return next < values.length; }
        @Override public T next() { if (next >= values.length) throw new NoSuchElementException(); last = next; next = after(next + 1); return of(last); }
        @Override public void remove() { if (last < 0) throw new IllegalStateException(); if (values[last] != null) { values[last] = null; size--; } last = -1; }
    }
    @Override public Set<K> keySet() {
        return new AbstractSet<K>() {
            @Override public int size() { return size; }
            @Override public boolean contains(Object k) { return containsKey(k); }
            @Override public boolean remove(Object k) { boolean had = containsKey(k); EnumMap.this.remove(k); return had; }
            @Override public void clear() { EnumMap.this.clear(); }
            @Override public Iterator<K> iterator() { return new Walk<K>() { @Override K of(int i) { return all[i]; } }; }
        };
    }
    @Override public Collection<V> values() {
        return new AbstractCollection<V>() {
            @Override public int size() { return size; }
            @Override public void clear() { EnumMap.this.clear(); }
            @Override public Iterator<V> iterator() { return new Walk<V>() { @Override V of(int i) { return plain(values[i]); } }; }
        };
    }
    @Override public Set<Map.Entry<K, V>> entrySet() {
        return new AbstractSet<Map.Entry<K, V>>() {
            @Override public int size() { return size; }
            @Override public void clear() { EnumMap.this.clear(); }
            @Override public Iterator<Map.Entry<K, V>> iterator() {
                return new Walk<Map.Entry<K, V>>() {
                    @Override Map.Entry<K, V> of(int i) { return new AbstractMap.SimpleEntry<K, V>(all[i], plain(values[i])) { @Override public V setValue(V v) { put(all[i], v); return super.setValue(v); } }; }
                };
            }
        };
    }
    @SuppressWarnings("unchecked") @Override public EnumMap<K, V> clone() { try { EnumMap<K, V> m = (EnumMap<K, V>) super.clone(); m.values = values.clone(); return m; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
}
