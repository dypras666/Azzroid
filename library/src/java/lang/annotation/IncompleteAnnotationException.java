package java.lang.annotation;

/** An annotation has no value for one of its members: its class had fewer when the app was compiled. */
public class IncompleteAnnotationException extends RuntimeException {
    private Class<? extends Annotation> type;
    private String name;
    public IncompleteAnnotationException(Class<? extends Annotation> type, String name) { super(type.getName() + " missing element " + name); this.type = type; this.name = name; }
    public Class<? extends Annotation> annotationType() { return type; }
    public String elementName() { return name; }
}
