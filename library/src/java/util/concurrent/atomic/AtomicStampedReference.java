package java.util.concurrent.atomic;

/** A reference with a number, changed together without a lock. Nobody can come between the test and the change: see azz.Line. */
public class AtomicStampedReference<V> {
    private V reference;
    private int stamp;
    public AtomicStampedReference(V reference, int stamp) { this.reference = reference; this.stamp = stamp; }

    public V getReference() { return reference; }
    public int getStamp() { return stamp; }
    public V get(int[] to) { to[0] = stamp; return reference; }
    public void set(V r, int m) { reference = r; stamp = m; }
    public boolean compareAndSet(V expect, V update, int expect2, int update2) {
        if (reference != expect || stamp != expect2) return false;
        reference = update;
        stamp = update2;
        return true;
    }
    public boolean weakCompareAndSet(V expect, V update, int expect2, int update2) { return compareAndSet(expect, update, expect2, update2); }
    public boolean attemptStamp(V expect, int m) { if (reference != expect) return false; stamp = m; return true; }
}
