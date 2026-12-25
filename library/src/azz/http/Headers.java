package azz.http;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Names and values in the order in which they came. Upper and lower case make no difference in names. */
public final class Headers {
    private static final Comparator<String> ORDER = (a, b) -> a == null || b == null ? (a == b ? 0 : a == null ? -1 : 1) : a.compareToIgnoreCase(b);
    private final ArrayList<String> names = new ArrayList<>(), values = new ArrayList<>();

    public int size() { return names.size(); }
    public String name(int i) { return i < 0 || i >= names.size() ? null : names.get(i); }
    public String value(int i) { return i < 0 || i >= names.size() ? null : values.get(i); }
    public void add(String name, String value) { names.add(name); values.add(value); }
    public void set(String name, String value) { remove(name); add(name, value); }
    public void remove(String name) { for (int i = names.size() - 1; i >= 0; i--) if (name.equalsIgnoreCase(names.get(i))) { names.remove(i); values.remove(i); } }
    /** The last one of this name, as Android does it. */
    public String get(String name) {
        for (int i = names.size() - 1; i >= 0; i--) if (name.equalsIgnoreCase(names.get(i))) return values.get(i);
        return null;
    }
    public Headers copy() { Headers h = new Headers(); h.names.addAll(names); h.values.addAll(values); return h; }
    /** All values by name; `first`, if it is not null, stands under null. Whoever gets it may ask in upper or lower case, but not change it. */
    public Map<String, List<String>> map(String first) {
        TreeMap<String, List<String>> m = new TreeMap<>(ORDER);
        for (int i = 0; i < names.size(); i++) {
            List<String> of = m.get(names.get(i));
            if (of == null) m.put(names.get(i), of = new ArrayList<>(1));
            of.add(values.get(i));
        }
        for (Map.Entry<String, List<String>> e : m.entrySet()) e.setValue(Collections.unmodifiableList(e.getValue()));
        if (first != null) m.put(null, Collections.singletonList(first));
        return Collections.unmodifiableMap(m);
    }

    /** What an app wants to send. Nothing may get in that ends the line, or it could smuggle in a request of its own. */
    static void check(String name, String value) {
        if (name.isEmpty()) throw new IllegalArgumentException("name is empty");
        for (int i = 0; i < name.length(); i++) if (name.charAt(i) <= 31 || name.charAt(i) >= 127) throw new IllegalArgumentException(String.format("Unexpected char %#04x at %d in header name: %s", (int) name.charAt(i), i, name));
        int bad = bad(value);
        if (bad >= 0) throw new IllegalArgumentException(String.format("Unexpected char %#04x at %d in header value: %s", (int) value.charAt(bad), bad, value));
    }
    /** Where the first character is that may not be in a value, or -1. Android sends the others as UTF-8. */
    static int bad(String value) {
        for (int i = 0; i < value.length(); i++) { char c = value.charAt(i); if (c <= 31 && c != '\t' || c == 127) return i; }
        return -1;
    }
}
