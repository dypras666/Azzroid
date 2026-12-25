package java.lang.annotation;

/** What every annotation implements. The machine makes their objects: see src/rt/reflect.rs. */
public interface Annotation {
    boolean equals(Object o);
    int hashCode();
    String toString();
    Class<? extends Annotation> annotationType();
}
