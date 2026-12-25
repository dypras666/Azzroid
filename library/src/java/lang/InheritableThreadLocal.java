package java.lang;

/** A ThreadLocal whose value a new thread gets from the one that makes it. */
public class InheritableThreadLocal<T> extends ThreadLocal<T> {
    protected T childValue(T parentValue) { return parentValue; }
    T forChild(T v) { return childValue(v); }
}
