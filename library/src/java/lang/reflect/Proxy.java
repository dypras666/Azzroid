package java.lang.reflect;

import azz.Mirror;
import java.util.HashSet;
import java.util.Set;

/** The classes of proxies have no code: the machine turns each call into one of azz.reflect.Calls. */
public class Proxy implements java.io.Serializable {
    protected InvocationHandler h;

    protected Proxy(InvocationHandler h) {
        if (h == null) throw new NullPointerException();
        this.h = h;
    }

    public static Object newProxyInstance(ClassLoader loader, Class<?>[] interfaces, InvocationHandler h) {
        if (h == null) throw new NullPointerException();
        Proxy p = (Proxy) Mirror.allocate(getProxyClass(loader, interfaces));
        p.h = h;
        return p;
    }

    public static Class<?> getProxyClass(ClassLoader loader, Class<?>... interfaces) {
        Class<?>[] all = interfaces.clone();
        if (all.length > 65535) throw new IllegalArgumentException("interface limit exceeded: " + all.length);
        Set<Class<?>> seen = new HashSet<>();
        String hidden = null;
        for (Class<?> c : all) {
            if (!c.isInterface()) throw new IllegalArgumentException(c.getName() + " is not an interface");
            if (!seen.add(c)) throw new IllegalArgumentException("repeated interface: " + c.getName());
            if (Modifier.isPublic(c.getModifiers())) continue;
            if (hidden != null && !hidden.equals(c.getPackageName())) throw new IllegalArgumentException("non-public interfaces from different packages");
            hidden = c.getPackageName();
        }
        return Mirror.proxy(all);
    }

    public static boolean isProxyClass(Class<?> c) { return Mirror.isProxy(c); }

    public static InvocationHandler getInvocationHandler(Object proxy) {
        if (!isProxyClass(proxy.getClass())) throw new IllegalArgumentException("not a proxy instance");
        return ((Proxy) proxy).h;
    }
}
