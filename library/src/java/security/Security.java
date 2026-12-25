package java.security;

import azz.tls.Own;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The providers of algorithms, in the order in which they are asked. */
public final class Security {
    private static final Map<String, String> properties = new HashMap<>();
    /** Replaced, never changed, so that nobody has to wait for reading it. */
    private static volatile Provider[] all = Own.all();
    static {
        properties.put("keystore.type", "BKS");
        properties.put("ssl.TrustManagerFactory.algorithm", "PKIX");
        properties.put("ssl.KeyManagerFactory.algorithm", "PKIX");
        properties.put("ssl.disablePeerCertificateChainVerification", "false");
        properties.put("securerandom.source", "file:/dev/urandom");
    }
    private Security() { }

    public static synchronized int insertProviderAt(Provider provider, int position) {
        if (getProvider(provider.getName()) != null) return -1;
        List<Provider> l = new ArrayList<>(Arrays.asList(all));
        int at = position < 1 || position > l.size() ? l.size() : position - 1;
        l.add(at, provider);
        all = l.toArray(new Provider[0]);
        return at + 1;
    }
    public static int addProvider(Provider provider) { return insertProviderAt(provider, 0); }
    public static synchronized void removeProvider(String name) {
        List<Provider> l = new ArrayList<>();
        for (Provider p : all) if (!p.getName().equals(name)) l.add(p);
        all = l.toArray(new Provider[0]);
    }
    public static Provider[] getProviders() { return all.clone(); }
    public static Provider getProvider(String name) {
        if (name == null) return null;
        for (Provider p : all) if (p.getName().equals(name)) return p;
        return null;
    }
    /** Those that have an algorithm, written "Type.Name"; an attribute after a colon is not looked at. */
    public static Provider[] getProviders(String filter) {
        int c = filter.indexOf(':');
        String f = c < 0 ? filter : filter.substring(0, c);
        int dot = f.indexOf('.'), space = f.indexOf(' ');
        if (dot < 1 || dot == f.length() - 1 && space < 0) throw new InvalidParameterException("Invalid filter");
        String name = space > dot ? f.substring(dot + 1, space) : f.substring(dot + 1);
        List<Provider> l = new ArrayList<>();
        for (Provider p : all) if (p.getService(f.substring(0, dot), name) != null) l.add(p);
        return l.isEmpty() ? null : l.toArray(new Provider[0]);
    }
    public static String getProperty(String key) { synchronized (properties) { String v = properties.get(key); return v == null ? null : v.trim(); } }
    public static void setProperty(String key, String value) { synchronized (properties) { properties.put(key, value); } }
    public static Set<String> getAlgorithms(String type) {
        Set<String> s = new LinkedHashSet<>();
        if (type != null && !type.isEmpty() && !type.endsWith(".")) for (Provider p : all) for (Provider.Service v : p.getServices()) if (v.getType().equalsIgnoreCase(type)) s.add(v.getAlgorithm().toUpperCase(Locale.ENGLISH));
        return s;
    }
}
