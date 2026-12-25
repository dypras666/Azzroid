package java.util.concurrent;

import java.util.Collection;

public class LinkedBlockingDeque<E> extends azz.Deque<E> implements BlockingDeque<E> {
    public LinkedBlockingDeque() { super(Integer.MAX_VALUE); }
    public LinkedBlockingDeque(int capacity) { super(capacity); }
    public LinkedBlockingDeque(Collection<? extends E> c) { this(); for (E e : c) add(e); }
}
