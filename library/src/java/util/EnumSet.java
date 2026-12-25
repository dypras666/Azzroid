package java.util;

/** Constants of one enum, in their order there. */
public abstract class EnumSet<E extends Enum<E>> extends AbstractSet<E> implements Cloneable, java.io.Serializable {
    // Java has a class for small and one for large enums, and code that asks for the class sees that EnumSet itself is abstract.
    private static final class Of<E extends Enum<E>> extends EnumSet<E> { Of(Class<E> type) { super(type); } }

    private final Class<E> type;
    private final E[] all;
    private boolean[] in;
    private int size;

    EnumSet(Class<E> type) {
        this.type = type;
        all = type.getEnumConstants();
        if (all == null) throw new ClassCastException(type + " not an enum");
        in = new boolean[all.length];
    }
    public static <E extends Enum<E>> EnumSet<E> noneOf(Class<E> type) { return new Of<>(type); }
    public static <E extends Enum<E>> EnumSet<E> allOf(Class<E> type) { EnumSet<E> s = noneOf(type); Arrays.fill(s.in, true); s.size = s.in.length; return s; }
    public static <E extends Enum<E>> EnumSet<E> copyOf(EnumSet<E> s) { return s.clone(); }
    public static <E extends Enum<E>> EnumSet<E> copyOf(Collection<E> c) {
        if (c instanceof EnumSet) return ((EnumSet<E>) c).clone();
        if (c.isEmpty()) throw new IllegalArgumentException("Collection is empty");
        EnumSet<E> s = null;
        for (E e : c) { if (s == null) s = noneOf(e.getDeclaringClass()); s.add(e); }
        return s;
    }
    public static <E extends Enum<E>> EnumSet<E> complementOf(EnumSet<E> o) { EnumSet<E> s = noneOf(o.type); for (int i = 0; i < s.in.length; i++) s.in[i] = !o.in[i]; s.size = s.in.length - o.size; return s; }
    public static <E extends Enum<E>> EnumSet<E> of(E a) { EnumSet<E> s = noneOf(a.getDeclaringClass()); s.add(a); return s; }
    public static <E extends Enum<E>> EnumSet<E> of(E a, E b) { EnumSet<E> s = of(a); s.add(b); return s; }
    public static <E extends Enum<E>> EnumSet<E> of(E a, E b, E c) { EnumSet<E> s = of(a, b); s.add(c); return s; }
    public static <E extends Enum<E>> EnumSet<E> of(E a, E b, E c, E d) { EnumSet<E> s = of(a, b, c); s.add(d); return s; }
    public static <E extends Enum<E>> EnumSet<E> of(E a, E b, E c, E d, E e) { EnumSet<E> s = of(a, b, c, d); s.add(e); return s; }
    @SafeVarargs public static <E extends Enum<E>> EnumSet<E> of(E a, E... more) { EnumSet<E> s = of(a); for (E e : more) s.add(e); return s; }
    public static <E extends Enum<E>> EnumSet<E> range(E a, E b) {
        if (a.compareTo(b) > 0) throw new IllegalArgumentException(a + " > " + b);
        EnumSet<E> s = noneOf(a.getDeclaringClass());
        for (int i = a.ordinal(); i <= b.ordinal(); i++) s.in[i] = true;
        s.size = b.ordinal() - a.ordinal() + 1;
        return s;
    }

    private boolean ours(Object o) { return o != null && (o.getClass() == type || ((Object) o.getClass().getSuperclass()) == type); }
    @Override public int size() { return size; }
    @Override public boolean isEmpty() { return size == 0; }
    @Override public boolean contains(Object o) { return ours(o) && in[((Enum<?>) o).ordinal()]; }
    @Override public boolean add(E e) {
        if (!ours(e)) { if (e == null) throw new NullPointerException(); throw new ClassCastException(e.getClass() + " != " + type); }
        int i = e.ordinal();
        if (in[i]) return false;
        in[i] = true;
        size++;
        return true;
    }
    @Override public boolean remove(Object o) {
        if (!contains(o)) return false;
        in[((Enum<?>) o).ordinal()] = false;
        size--;
        return true;
    }
    @Override public void clear() { Arrays.fill(in, false); size = 0; }
    @Override public Iterator<E> iterator() {
        return new Iterator<E>() {
            private int next = after(0), last = -1;
            private int after(int i) { while (i < in.length && !in[i]) i++; return i; }
            @Override public boolean hasNext() { return next < in.length; }
            @Override public E next() { if (next >= in.length) throw new NoSuchElementException(); last = next; next = after(next + 1); return all[last]; }
            @Override public void remove() { if (last < 0) throw new IllegalStateException(); if (in[last]) { in[last] = false; size--; } last = -1; }
        };
    }
    @SuppressWarnings("unchecked") @Override public EnumSet<E> clone() { try { EnumSet<E> s = (EnumSet<E>) super.clone(); s.in = in.clone(); return s; } catch (CloneNotSupportedException e) { throw new InternalError(e); } }
}
