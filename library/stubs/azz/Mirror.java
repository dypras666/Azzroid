package azz;

import java.lang.reflect.*;

/** What the machine knows about classes and objects: src/rt/reflect.rs. */
public final class Mirror {
    /** The bounds of a type variable that something declares, out of its signature. */
    public static native Type[] bounds(GenericDeclaration of, String signature);
    /** The class of proxies for these interfaces. */
    public static native Class<?> proxy(Class<?>[] interfaces);
    public static native boolean isProxy(Class<?> c);
    /** What a proxy returns for the handler's result: an object, or the bits of a number. */
    public static native Object object(Method m, Object result);
    public static native long bits(Method m, Object result);
    /** Call exactly this method, even if the object's class has its own. What it throws arrives as it is. */
    public static native Object special(Method m, Object receiver, Object[] args) throws Throwable;
    /** The class whose code called the one that asks. */
    public static native Class<?> caller();

    /** An object that no constructor has seen. */
    public static native Object allocate(Class<?> c);
    /** Where fields and elements are, for sun.misc.Unsafe. */
    public static native long offset(Field f);
    public static native int size(Class<?> array);
    /** A number of so many bytes. In an array it may also start in the middle of an element or be longer than one. */
    public static native long get(Object o, long at, int width);
    public static native void put(Object o, long at, int width, long v);
    public static native boolean swap(Object o, long at, int width, long from, long to);
    public static native Object getObject(Object o, long at);
    public static native void putObject(Object o, long at, Object v);
    public static native boolean swapObject(Object o, long at, Object from, Object to);
}
