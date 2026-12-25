package java.util.concurrent;

import java.util.Collection;

public class ConcurrentLinkedDeque<E> extends azz.Deque<E> {
    public ConcurrentLinkedDeque() { super(Integer.MAX_VALUE); }
    public ConcurrentLinkedDeque(Collection<? extends E> c) { this(); for (E e : c) add(e); }
    public boolean remove(Object o) { if (o == null) throw new NullPointerException(); return super.remove(o); }
    public boolean removeLastOccurrence(Object o) { if (o == null) throw new NullPointerException(); return super.removeLastOccurrence(o); }
}
