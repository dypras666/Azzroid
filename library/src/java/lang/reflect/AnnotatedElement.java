package java.lang.reflect;

import azz.reflect.Repeats;
import java.lang.annotation.Annotation;

public interface AnnotatedElement {
    default boolean isAnnotationPresent(Class<? extends Annotation> type) { return getAnnotation(type) != null; }
    <T extends Annotation> T getAnnotation(Class<T> type);
    Annotation[] getAnnotations();
    default <T extends Annotation> T[] getAnnotationsByType(Class<T> type) { return Repeats.all(this, type); }
    @SuppressWarnings("unchecked")
    default <T extends Annotation> T getDeclaredAnnotation(Class<T> type) {
        if (type == null) throw new NullPointerException();
        for (Annotation a : getDeclaredAnnotations()) if (a.annotationType() == type) return (T) a;
        return null;
    }
    default <T extends Annotation> T[] getDeclaredAnnotationsByType(Class<T> type) { return Repeats.of(getDeclaredAnnotations(), type); }
    Annotation[] getDeclaredAnnotations();
}
