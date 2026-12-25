package java.lang.reflect;

import azz.Mirror;

public interface InvocationHandler {
    Object invoke(Object proxy, Method method, Object[] args) throws Throwable;

    /** Run the body that an interface of the proxy has for a method. */
    static Object invokeDefault(Object proxy, Method method, Object... args) throws Throwable {
        if (!Proxy.isProxyClass(proxy.getClass())) throw new IllegalArgumentException("'proxy' is not a proxy instance");
        if (!method.isDefault()) throw new IllegalArgumentException("\"" + method + "\" is not a default method");
        if (!method.getDeclaringClass().isInstance(proxy)) throw new IllegalArgumentException("\"" + method.getDeclaringClass() + "\" is not a proxy interface");
        return Mirror.special(method, proxy, args);
    }
}
