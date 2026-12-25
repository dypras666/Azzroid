package java.lang;

import java.util.function.Supplier;

/** A variable of which every thread has its own. The machine keeps the values with the thread, and drops them with it. */
public class ThreadLocal<T> {
    /** The value in the current thread. Without one the answer is this ThreadLocal, which nobody keeps in itself. */
    private native Object value();
    private native void keep(Object v, boolean inherit);
    public native void remove();

    protected T initialValue() { return null; }
    /** What a new thread gets, for InheritableThreadLocal. */
    T forChild(T v) { return v; }

    @SuppressWarnings("unchecked")
    public T get() { Object v = value(); return v == this ? begin() : (T) v; }
    private T begin() { T v = initialValue(); set(v); return v; }
    public void set(T v) { keep(v, this instanceof InheritableThreadLocal); }

    public static <S> ThreadLocal<S> withInitial(Supplier<? extends S> s) { return new Supplied<>(s); }
    private static final class Supplied<T> extends ThreadLocal<T> {
        private final Supplier<? extends T> from;
        Supplied(Supplier<? extends T> s) { if (s == null) throw new NullPointerException(); from = s; }
        protected T initialValue() { return from.get(); }
    }

    /** What a thread that is being made inherits: key and value in turn. */
    @SuppressWarnings("unchecked")
    static Object[] legacy(Object[] all) {
        if (all != null) for (int i = 0; i < all.length; i += 2) all[i + 1] = ((ThreadLocal<Object>) all[i]).forChild(all[i + 1]);
        return all;
    }
    static void inherit(Object[] all) { for (int i = 0; i < all.length; i += 2) ((ThreadLocal<?>) all[i]).keep(all[i + 1], true); }
}
