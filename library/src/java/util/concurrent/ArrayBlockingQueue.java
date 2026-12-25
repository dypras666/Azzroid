package java.util.concurrent;

import java.util.Collection;

/** Those who wait always have their turn in order, so `fair` changes nothing. */
public class ArrayBlockingQueue<E> extends azz.Ring<E> implements BlockingQueue<E>, java.io.Serializable {
    public ArrayBlockingQueue(int capacity) { super(capacity); }
    public ArrayBlockingQueue(int capacity, boolean fair) { super(capacity); }
    public ArrayBlockingQueue(int capacity, boolean fair, Collection<? extends E> c) {
        super(capacity);
        for (E e : c) if (!offer(e)) throw new IllegalArgumentException();
    }
}
