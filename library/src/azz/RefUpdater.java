package azz;

import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;

/** The updater that newUpdater() makes. The native methods are in src/rt/conc.rs; they know the fields by their places. */
public final class RefUpdater<T, V> extends AtomicReferenceFieldUpdater<T, V> {
    private final long at;
    private final Class<V> type;
    public RefUpdater(Class<T> of, Class<V> type, String name) { at = Fields.find(of, type, name, true); this.type = type; }

    public native boolean compareAndSet(T o, V expect, V update);
    public native boolean weakCompareAndSet(T o, V expect, V update);
    public native void set(T o, V v);
    public native void lazySet(T o, V v);
    public native V get(T o);
    public native V getAndSet(T o, V v);
}
