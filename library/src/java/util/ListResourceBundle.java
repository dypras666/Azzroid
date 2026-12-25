package java.util;

public abstract class ListResourceBundle extends ResourceBundle {
    private Map<String, Object> all;
    public ListResourceBundle() { }
    protected abstract Object[][] getContents();
    private synchronized Map<String, Object> all() { if (all == null) { all = new LinkedHashMap<>(); for (Object[] e : getContents()) all.put((String) Objects.requireNonNull(e[0]), Objects.requireNonNull(e[1])); } return all; }
    @Override public final Object handleGetObject(String key) { return all().get(Objects.requireNonNull(key)); }
    @Override public Enumeration<String> getKeys() { Set<String> s = new LinkedHashSet<>(all().keySet()); if (parent != null) s.addAll(parent.keySet()); return Collections.enumeration(s); }
    @Override protected Set<String> handleKeySet() { return all().keySet(); }
}
