package azz.reflect;

import java.lang.annotation.Annotation;
import java.lang.annotation.AnnotationFormatError;
import java.lang.annotation.Inherited;
import java.lang.annotation.Repeatable;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

/** Annotations that can be there more than once: then the compiler has put them into another one. */
public final class Repeats {
    /** Those of a kind among some annotations, and in the one that holds several of the kind. */
    @SuppressWarnings("unchecked")
    public static <T extends Annotation> T[] of(Annotation[] all, Class<T> type) {
        Repeatable r = type.getDeclaredAnnotation(Repeatable.class);
        List<Object> hits = new ArrayList<>();
        for (Annotation a : all) {
            if (a.annotationType() == type) hits.add(a);
            else if (r != null && a.annotationType() == r.value()) for (Object x : inside(a)) hits.add(x);
        }
        T[] v = (T[]) Array.newInstance(type, hits.size());
        for (int i = 0; i < v.length; i++) v[i] = (T) hits.get(i);
        return v;
    }
    private static Object[] inside(Annotation a) {
        try { return (Object[]) a.annotationType().getMethod("value").invoke(a); } catch (ReflectiveOperationException e) { throw new AnnotationFormatError(e); }
    }
    /** A class also has those of the class above it, if it has none itself and they are of that kind. */
    public static <T extends Annotation> T[] all(AnnotatedElement e, Class<T> type) {
        T[] v = e.getDeclaredAnnotationsByType(type);
        if (v.length > 0 || !(e instanceof Class) || !type.isAnnotationPresent(Inherited.class)) return v;
        Class<?> up = ((Class<?>) e).getSuperclass();
        return up == null ? v : up.getAnnotationsByType(type);
    }
}
