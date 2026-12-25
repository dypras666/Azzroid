package java.lang;

import java.util.Map;
import java.util.WeakHashMap;

/** One value for every class, made when it is first asked for. */
public abstract class ClassValue<T> {
    private final Map<Class<?>, Object[]> all = new WeakHashMap<>();
    protected ClassValue() { }
    protected abstract T computeValue(Class<?> type);
    @SuppressWarnings("unchecked") public T get(Class<?> type) {
        synchronized (all) { Object[] v = all.get(type); if (v != null) return (T) v[0]; }
        Object[] v = {computeValue(type)};
        synchronized (all) { Object[] old = all.get(type); if (old != null) return (T) old[0]; all.put(type, v); }
        return (T) v[0];
    }
    public void remove(Class<?> type) { synchronized (all) { all.remove(type); } }
}
