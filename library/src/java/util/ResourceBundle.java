package java.util;

import java.io.IOException;
import java.io.InputStream;

/** Texts by name, for several languages. */
public abstract class ResourceBundle {
    protected ResourceBundle parent;
    private String name;
    private Locale locale;

    public ResourceBundle() { }
    protected abstract Object handleGetObject(String key);
    public abstract Enumeration<String> getKeys();
    public String getBaseBundleName() { return name; }
    public Locale getLocale() { return locale; }
    protected void setParent(ResourceBundle b) { parent = b; }
    public final Object getObject(String key) {
        for (ResourceBundle b = this; b != null; b = b.parent) { Object o = b.handleGetObject(Objects.requireNonNull(key)); if (o != null) return o; }
        throw new MissingResourceException("Can't find resource for bundle " + getClass().getName() + ", key " + key, getClass().getName(), key);
    }
    public final String getString(String key) { return (String) getObject(key); }
    public final String[] getStringArray(String key) { return (String[]) getObject(key); }
    protected Set<String> handleKeySet() { Set<String> s = new HashSet<>(); for (Enumeration<String> e = getKeys(); e.hasMoreElements(); ) { String k = e.nextElement(); if (handleGetObject(k) != null) s.add(k); } return s; }
    public Set<String> keySet() { Set<String> s = new HashSet<>(handleKeySet()); if (parent != null) s.addAll(parent.keySet()); return s; }
    public boolean containsKey(String key) { for (ResourceBundle b = this; b != null; b = b.parent) if (b.handleKeySet().contains(Objects.requireNonNull(key))) return true; return false; }
    public static final void clearCache() { }
    public static final void clearCache(ClassLoader l) { }

    public static final ResourceBundle getBundle(String name) { return getBundle(name, Locale.getDefault(), null); }
    public static final ResourceBundle getBundle(String name, Locale l) { return getBundle(name, l, null); }
    public static ResourceBundle getBundle(String name, Locale l, ClassLoader loader) {
        if (loader == null) loader = Thread.currentThread().getContextClassLoader();
        ResourceBundle b = chain(name, l, loader);
        if (b == null || b.locale.getLanguage().isEmpty() && !l.getLanguage().isEmpty()) { ResourceBundle d = chain(name, Locale.getDefault(), loader); if (d != null) b = d; }
        if (b == null) throw new MissingResourceException("Can't find bundle for base name " + name + ", locale " + l, name + "_" + l, "");
        return b;
    }
    private static ResourceBundle chain(String name, Locale l, ClassLoader loader) {
        ResourceBundle b = one(name, name, new Locale("", ""), loader, null);
        if (l.getLanguage().isEmpty()) return b;
        b = one(name, name + "_" + l.getLanguage(), new Locale(l.getLanguage()), loader, b);
        return l.getCountry().isEmpty() ? b : one(name, name + "_" + l.getLanguage() + "_" + l.getCountry(), new Locale(l.getLanguage(), l.getCountry()), loader, b);
    }
    private static ResourceBundle one(String base, String name, Locale l, ClassLoader loader, ResourceBundle parent) {
        ResourceBundle b = null;
        try {
            Class<?> c = Class.forName(name, true, loader);
            if (ResourceBundle.class.isAssignableFrom(c)) b = (ResourceBundle) c.newInstance();
        } catch (ClassNotFoundException e) { /* A file, then. */ } catch (ReflectiveOperationException e) { throw new MissingResourceException(e.toString(), name, ""); }
        if (b == null) {
            InputStream in = loader.getResourceAsStream(name.replace('.', '/') + ".properties");
            if (in == null) return parent;
            try { b = new PropertyResourceBundle(in); in.close(); } catch (IOException e) { throw new MissingResourceException(e.toString(), name, ""); }
        }
        b.setParent(parent);
        b.name = base;
        b.locale = l;
        return b;
    }
}
