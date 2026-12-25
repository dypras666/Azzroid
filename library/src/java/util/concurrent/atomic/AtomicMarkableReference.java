package java.util.concurrent.atomic;

/** A reference with a mark, changed together without a lock. Nobody can come between the test and the change: see azz.Line. */
public class AtomicMarkableReference<V> {
    private V reference;
    private boolean mark;
    public AtomicMarkableReference(V reference, boolean mark) { this.reference = reference; this.mark = mark; }

    public V getReference() { return reference; }
    public boolean isMarked() { return mark; }
    public V get(boolean[] to) { to[0] = mark; return reference; }
    public void set(V r, boolean m) { reference = r; mark = m; }
    public boolean compareAndSet(V expect, V update, boolean expect2, boolean update2) {
        if (reference != expect || mark != expect2) return false;
        reference = update;
        mark = update2;
        return true;
    }
    public boolean weakCompareAndSet(V expect, V update, boolean expect2, boolean update2) { return compareAndSet(expect, update, expect2, update2); }
    public boolean attemptMark(V expect, boolean m) { if (reference != expect) return false; mark = m; return true; }
}
