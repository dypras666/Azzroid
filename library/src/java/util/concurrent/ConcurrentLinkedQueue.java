package java.util.concurrent;

import java.util.Collection;
import java.util.Queue;

public class ConcurrentLinkedQueue<E> extends azz.Ring<E> implements Queue<E>, java.io.Serializable {
    public ConcurrentLinkedQueue() { super(Integer.MAX_VALUE); }
    public ConcurrentLinkedQueue(Collection<? extends E> c) { this(); for (E e : c) add(e); }
    public boolean addAll(Collection<? extends E> c) { return addWhole(c); }
}
