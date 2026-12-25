package azz;

import java.util.concurrent.atomic.AtomicLongFieldUpdater;

/** The updater that newUpdater() makes. The native methods are in src/rt/conc.rs; they know the fields by their places. */
public final class LongUpdater<T> extends AtomicLongFieldUpdater<T> {
    private final long at;
    public LongUpdater(Class<T> of, String name) { at = Fields.find(of, long.class, name, false); }

    public native boolean compareAndSet(T o, long expect, long update);
    public native boolean weakCompareAndSet(T o, long expect, long update);
    public native void set(T o, long v);
    public native void lazySet(T o, long v);
    public native long get(T o);
    public native long getAndSet(T o, long v);
    public native long getAndAdd(T o, long n);
    public native long getAndIncrement(T o);
    public native long getAndDecrement(T o);
    public native long addAndGet(T o, long n);
    public native long incrementAndGet(T o);
    public native long decrementAndGet(T o);
}
