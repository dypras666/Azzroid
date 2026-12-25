package azz.reflect;

import azz.Mirror;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.reflect.UndeclaredThrowableException;

/** Every method of a proxy runs as one of these, depending on how the caller takes the result. */
public final class Calls {
    private static Object ask(Object proxy, Method m, Object[] args) throws Throwable {
        try {
            return Proxy.getInvocationHandler(proxy).invoke(proxy, m, args);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            for (Class<?> c : m.getExceptionTypes()) if (c.isInstance(t)) throw t;
            throw new UndeclaredThrowableException(t);
        }
    }
    public static void nothing(Object proxy, Method m, Object[] args) throws Throwable { ask(proxy, m, args); }
    public static Object object(Object proxy, Method m, Object[] args) throws Throwable { return Mirror.object(m, ask(proxy, m, args)); }
    /** int and all that is no longer, float included: what counts are the bits. */
    public static int narrow(Object proxy, Method m, Object[] args) throws Throwable { return (int) Mirror.bits(m, ask(proxy, m, args)); }
    public static long wide(Object proxy, Method m, Object[] args) throws Throwable { return Mirror.bits(m, ask(proxy, m, args)); }
}
