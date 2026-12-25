package java.util.concurrent;

import java.util.Collection;

public class LinkedBlockingQueue<E> extends azz.Ring<E> implements BlockingQueue<E>, java.io.Serializable {
    public LinkedBlockingQueue() { super(Integer.MAX_VALUE); }
    public LinkedBlockingQueue(int capacity) { super(capacity); }
    public LinkedBlockingQueue(Collection<? extends E> c) { this(); for (E e : c) add(e); }
}
