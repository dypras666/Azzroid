package java.util.jar;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Names and values, as a manifest has them. */
public class Attributes implements Map<Object, Object>, Cloneable {
    protected Map<Object, Object> map;

    public Attributes() { this(11); }
    public Attributes(int size) { map = new LinkedHashMap<>(size); }
    public Attributes(Attributes a) { map = new LinkedHashMap<>(a); }

    @Override public Object get(Object name) { return map.get(name); }
    public String getValue(String name) { return (String) get(new Name(name)); }
    public String getValue(Name name) { return (String) get(name); }
    @Override public Object put(Object name, Object value) { return map.put((Name) name, (String) value); }
    public String putValue(String name, String value) { return (String) put(new Name(name), value); }
    @Override public Object remove(Object name) { return map.remove(name); }
    @Override public boolean containsValue(Object value) { return map.containsValue(value); }
    @Override public boolean containsKey(Object name) { return map.containsKey(name); }
    @Override public void putAll(Map<?, ?> all) {
        if (!(all instanceof Attributes)) throw new ClassCastException();
        for (Entry<?, ?> e : all.entrySet()) put(e.getKey(), e.getValue());
    }
    @Override public void clear() { map.clear(); }
    @Override public int size() { return map.size(); }
    @Override public boolean isEmpty() { return map.isEmpty(); }
    @Override public Set<Object> keySet() { return map.keySet(); }
    @Override public Collection<Object> values() { return map.values(); }
    @Override public Set<Entry<Object, Object>> entrySet() { return map.entrySet(); }
    @Override public boolean equals(Object o) { return o instanceof Attributes ? map.equals(((Attributes) o).map) : map.equals(o); }
    @Override public int hashCode() { return map.hashCode(); }
    @Override public Object clone() { return new Attributes(this); }

    /** Large and small letters are the same in it. */
    public static class Name {
        public static final Name MANIFEST_VERSION = new Name("Manifest-Version"), SIGNATURE_VERSION = new Name("Signature-Version"), CONTENT_TYPE = new Name("Content-Type"),
            CLASS_PATH = new Name("Class-Path"), MAIN_CLASS = new Name("Main-Class"), SEALED = new Name("Sealed"), EXTENSION_LIST = new Name("Extension-List"),
            EXTENSION_NAME = new Name("Extension-Name"), EXTENSION_INSTALLATION = new Name("Extension-Installation"), IMPLEMENTATION_TITLE = new Name("Implementation-Title"),
            IMPLEMENTATION_VERSION = new Name("Implementation-Version"), IMPLEMENTATION_VENDOR = new Name("Implementation-Vendor"), IMPLEMENTATION_VENDOR_ID = new Name("Implementation-Vendor-Id"),
            IMPLEMENTATION_URL = new Name("Implementation-URL"), SPECIFICATION_TITLE = new Name("Specification-Title"), SPECIFICATION_VERSION = new Name("Specification-Version"),
            SPECIFICATION_VENDOR = new Name("Specification-Vendor"), MULTI_RELEASE = new Name("Multi-Release");
        private final String name;

        public Name(String name) {
            boolean good = !name.isEmpty() && name.length() <= 70;
            for (int i = 0; good && i < name.length(); i++) { char c = name.charAt(i); good = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '_' || c == '-'; }
            if (!good) throw new IllegalArgumentException(name);
            this.name = name;
        }
        @Override public boolean equals(Object o) { return o instanceof Name && ((Name) o).name.equalsIgnoreCase(name); }
        @Override public int hashCode() { return name.toLowerCase(Locale.ROOT).hashCode(); }
        @Override public String toString() { return name; }
    }
}
