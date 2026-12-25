package java.net;

import java.io.IOException;

/** Makes an object of what a connection brings. */
public abstract class ContentHandler {
    public abstract Object getContent(URLConnection c) throws IOException;
    @SuppressWarnings("rawtypes")
    public Object getContent(URLConnection c, Class[] types) throws IOException {
        Object o = getContent(c);
        for (Class<?> t : types) if (t.isInstance(o)) return o;
        return null;
    }
}
