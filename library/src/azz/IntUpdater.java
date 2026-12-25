package azz;

import java.util.concurrent.atomic.AtomicIntegerFieldUpdater;

/** The updater that newUpdater() makes. The native methods are in src/rt/conc.rs; they know the fields by their places. */
public final class IntUpdater<T> extends AtomicIntegerFieldUpdater<T> {
    private final long at;
    public IntUpdater(Class<T> of, String name) { at = Fields.find(of, int.class, name, false); }

    public native boolean compareAndSet(T o, int expect, int update);
    public native boolean weakCompareAndSet(T o, int expect, int update);
    public native void set(T o, int v);
    public native void lazySet(T o, int v);
    public native int get(T o);
    public native int getAndSet(T o, int v);
    public native int getAndAdd(T o, int n);
    public native int getAndIncrement(T o);
    public native int getAndDecrement(T o);
    public native int addAndGet(T o, int n);
    public native int incrementAndGet(T o);
    public native int decrementAndGet(T o);
}
