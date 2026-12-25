package java.util.concurrent.atomic;

/** A boolean that threads change without a lock. The native methods are in src/rt/conc.rs. */
public class AtomicBoolean implements java.io.Serializable {
    private volatile boolean value;
    public AtomicBoolean() { }
    public AtomicBoolean(boolean v) { value = v; }

    public final native boolean get();
    public final native void set(boolean v);
    public final native void lazySet(boolean v);
    public final native boolean getAndSet(boolean v);
    public final native boolean compareAndSet(boolean expect, boolean update);
    public native boolean weakCompareAndSet(boolean expect, boolean update);
    public final native boolean compareAndExchange(boolean expect, boolean update);

    public final boolean getPlain() { return value; }
    public final boolean getOpaque() { return value; }
    public final boolean getAcquire() { return value; }
    public final void setPlain(boolean v) { value = v; }
    public final void setOpaque(boolean v) { value = v; }
    public final void setRelease(boolean v) { value = v; }
    public boolean weakCompareAndSetPlain(boolean expect, boolean update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetAcquire(boolean expect, boolean update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetRelease(boolean expect, boolean update) { return compareAndSet(expect, update); }
    public final boolean weakCompareAndSetVolatile(boolean expect, boolean update) { return compareAndSet(expect, update); }
    public final boolean compareAndExchangeAcquire(boolean expect, boolean update) { return compareAndExchange(expect, update); }
    public final boolean compareAndExchangeRelease(boolean expect, boolean update) { return compareAndExchange(expect, update); }

    public String toString() { return String.valueOf(value); }
}
