package java.net;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Is asked for cookies before each request, and gets those of each answer. */
public abstract class CookieHandler {
    private static CookieHandler current;
    public static synchronized CookieHandler getDefault() { return current; }
    public static synchronized void setDefault(CookieHandler h) { current = h; }

    public abstract Map<String, List<String>> get(URI uri, Map<String, List<String>> request) throws IOException;
    public abstract void put(URI uri, Map<String, List<String>> response) throws IOException;
}
