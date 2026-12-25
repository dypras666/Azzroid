package java.lang.reflect;

public class Modifier {
    public static final int PUBLIC = 1, PRIVATE = 2, PROTECTED = 4, STATIC = 8, FINAL = 16, SYNCHRONIZED = 32, VOLATILE = 64, TRANSIENT = 128, NATIVE = 256, INTERFACE = 512, ABSTRACT = 1024, STRICT = 2048;
    private static final int ACCESS = PUBLIC | PROTECTED | PRIVATE;

    public Modifier() {}
    public static boolean isPublic(int m) { return (m & PUBLIC) != 0; }
    public static boolean isPrivate(int m) { return (m & PRIVATE) != 0; }
    public static boolean isProtected(int m) { return (m & PROTECTED) != 0; }
    public static boolean isStatic(int m) { return (m & STATIC) != 0; }
    public static boolean isFinal(int m) { return (m & FINAL) != 0; }
    public static boolean isSynchronized(int m) { return (m & SYNCHRONIZED) != 0; }
    public static boolean isVolatile(int m) { return (m & VOLATILE) != 0; }
    public static boolean isTransient(int m) { return (m & TRANSIENT) != 0; }
    public static boolean isNative(int m) { return (m & NATIVE) != 0; }
    public static boolean isInterface(int m) { return (m & INTERFACE) != 0; }
    public static boolean isAbstract(int m) { return (m & ABSTRACT) != 0; }
    public static boolean isStrict(int m) { return (m & STRICT) != 0; }
    /** What each kind of thing can have. */
    public static int classModifiers() { return ACCESS | ABSTRACT | STATIC | FINAL | STRICT; }
    public static int interfaceModifiers() { return ACCESS | ABSTRACT | STATIC | STRICT; }
    public static int constructorModifiers() { return ACCESS; }
    public static int methodModifiers() { return ACCESS | ABSTRACT | STATIC | FINAL | SYNCHRONIZED | NATIVE | STRICT; }
    public static int fieldModifiers() { return ACCESS | STATIC | FINAL | TRANSIENT | VOLATILE; }
    public static int parameterModifiers() { return FINAL; }

    public static String toString(int m) {
        StringBuilder b = new StringBuilder();
        // In the order in which one writes them.
        if (isPublic(m)) b.append("public ");
        if (isProtected(m)) b.append("protected ");
        if (isPrivate(m)) b.append("private ");
        if (isAbstract(m)) b.append("abstract ");
        if (isStatic(m)) b.append("static ");
        if (isFinal(m)) b.append("final ");
        if (isTransient(m)) b.append("transient ");
        if (isVolatile(m)) b.append("volatile ");
        if (isSynchronized(m)) b.append("synchronized ");
        if (isNative(m)) b.append("native ");
        if (isStrict(m)) b.append("strictfp ");
        if (isInterface(m)) b.append("interface ");
        return b.toString().trim();
    }
}
