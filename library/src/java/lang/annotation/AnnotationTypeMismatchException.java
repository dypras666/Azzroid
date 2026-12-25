package java.lang.annotation;

import java.lang.reflect.Method;

public class AnnotationTypeMismatchException extends RuntimeException {
    private final transient Method element;
    private final String found;
    public AnnotationTypeMismatchException(Method element, String found) { super("Incorrectly typed data found for annotation element " + element + " (Found data of type " + found + ")"); this.element = element; this.found = found; }
    public Method element() { return element; }
    public String foundType() { return found; }
}
