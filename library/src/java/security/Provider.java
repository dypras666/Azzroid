package java.security;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** Somebody who offers algorithms: as services, or as entries "Type.Algorithm" with the name of a class. */
public abstract class Provider extends Properties {
    private final String name, version, info;
    private final Map<String, Service> services = new LinkedHashMap<>();
    /** The entries as services; made when they are asked for, and again after a change. */
    private Map<String, Service> listed;

    protected Provider(String name, double version, String info) { this(name, Double.toString(version), info); }
    protected Provider(String name, String version, String info) { this.name = name; this.version = version; this.info = info; }
    public String getName() { return name; }
    public double getVersion() {
        // As much of it as is a number: 1.2.3 is 1.2.
        int dots = 0, n = 0;
        for (; n < version.length(); n++) { char c = version.charAt(n); if (c == '.' && ++dots > 1 || c != '.' && (c < '0' || c > '9')) break; }
        try { return Double.parseDouble(version.substring(0, n)); } catch (NumberFormatException e) { return 0; }
    }
    public String getVersionStr() { return version; }
    public String getInfo() { return info; }
    @Override public String toString() { return name + " version " + version; }

    @Override public synchronized Object put(Object key, Object value) { listed = null; return super.put(key, value); }
    @Override public synchronized Object setProperty(String key, String value) { return put(key, value); }
    @Override public synchronized Object remove(Object key) { listed = null; return super.remove(key); }
    @Override public synchronized void putAll(Map<?, ?> t) { for (Map.Entry<?, ?> e : t.entrySet()) put(e.getKey(), e.getValue()); }
    @Override public synchronized void clear() { listed = null; services.clear(); super.clear(); }

    private static String key(String type, String algorithm) { return (type + "." + algorithm).toUpperCase(Locale.ENGLISH); }
    private Map<String, Service> listed() {
        if (listed != null) return listed;
        Map<String, Service> m = new LinkedHashMap<>();
        List<String[]> aliases = new ArrayList<>(), attributes = new ArrayList<>();
        for (Map.Entry<Object, Object> e : entrySet()) {
            if (!(e.getKey() instanceof String) || !(e.getValue() instanceof String)) continue;
            String k = (String) e.getKey(), v = (String) e.getValue();
            if (k.toUpperCase(Locale.ENGLISH).startsWith("ALG.ALIAS.")) k = "\0" + k.substring(10);
            int dot = k.indexOf('.');
            if (dot < 1) continue;
            String type = k.substring(0, dot), alg = k.substring(dot + 1).trim();
            int space = alg.indexOf(' ');
            if (type.charAt(0) == 0) aliases.add(new String[] {type.substring(1), alg, v});
            else if (space > 0) attributes.add(new String[] {type, alg.substring(0, space), alg.substring(space + 1).trim(), v});
            else m.put(key(type, alg), new Service(this, type, alg, v, null, null));
        }
        for (String[] a : attributes) { Service s = m.get(key(a[0], a[1])); if (s != null) s.attributes.put(a[2].toUpperCase(Locale.ENGLISH), a[3]); }
        for (String[] a : aliases) { Service s = m.get(key(a[0], a[2])); if (s != null) { s.aliases.add(a[1]); String k = key(a[0], a[1]); if (!m.containsKey(k)) m.put(k, s); } }
        return listed = m;
    }
    public synchronized Service getService(String type, String algorithm) {
        String k = key(type, algorithm);
        Service s = services.get(k);
        return s != null ? s : listed().get(k);
    }
    public synchronized Set<Service> getServices() {
        Set<Service> all = new LinkedHashSet<>(services.values());
        all.addAll(listed().values());
        return Collections.unmodifiableSet(all);
    }
    protected synchronized void putService(Service s) {
        if (s == null) throw new NullPointerException();
        if (s.provider != this) throw new IllegalArgumentException("service.getProvider() must match this Provider object");
        services.put(key(s.type, s.algorithm), s);
        for (String a : s.aliases) services.put(key(s.type, a), s);
        super.put(s.type + "." + s.algorithm, s.className);
    }
    protected synchronized void removeService(Service s) {
        if (s == null) throw new NullPointerException();
        services.values().removeAll(Collections.singleton(s));
        super.remove(s.type + "." + s.algorithm);
        listed = null;
    }

    public static class Service {
        private final Provider provider;
        private final String type, algorithm, className;
        private final List<String> aliases;
        private final Map<String, String> attributes = new HashMap<>();

        public Service(Provider provider, String type, String algorithm, String className, List<String> aliases, Map<String, String> attributes) {
            if (provider == null || type == null || algorithm == null || className == null) throw new NullPointerException();
            this.provider = provider;
            this.type = type;
            this.algorithm = algorithm;
            this.className = className;
            this.aliases = aliases == null ? new ArrayList<>() : new ArrayList<>(aliases);
            if (attributes != null) for (Map.Entry<String, String> e : attributes.entrySet()) this.attributes.put(e.getKey().toUpperCase(Locale.ENGLISH), e.getValue());
        }
        public final String getType() { return type; }
        public final String getAlgorithm() { return algorithm; }
        public final Provider getProvider() { return provider; }
        public final String getClassName() { return className; }
        public final String getAttribute(String name) { if (name == null) throw new NullPointerException(); return attributes.get(name.toUpperCase(Locale.ENGLISH)); }
        public Object newInstance(Object parameter) throws NoSuchAlgorithmException {
            try { return Class.forName(className).getDeclaredConstructor().newInstance(); }
            catch (ClassNotFoundException e) { throw new NoSuchAlgorithmException("class configured for " + type + " (provider: " + provider.getName() + ") cannot be found.", e); }
            catch (Exception e) { throw new NoSuchAlgorithmException("Error constructing implementation (algorithm: " + algorithm + ", provider: " + provider.getName() + ", class: " + className + ")", e); }
        }
        public boolean supportsParameter(Object parameter) { return true; }
        @Override public String toString() { return provider.getName() + ": " + type + "." + algorithm + " -> " + className + (aliases.isEmpty() ? "" : "\r\n  aliases: " + aliases) + (attributes.isEmpty() ? "" : "\r\n  attributes: " + attributes) + "\r\n"; }
    }
}
