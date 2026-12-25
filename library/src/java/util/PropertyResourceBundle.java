package java.util;

import java.io.*;

public class PropertyResourceBundle extends ResourceBundle {
    private final Properties texts = new Properties();
    public PropertyResourceBundle(InputStream in) throws IOException { texts.load(new InputStreamReader(in, "UTF-8")); }
    public PropertyResourceBundle(Reader in) throws IOException { texts.load(in); }
    @Override public Object handleGetObject(String key) { return texts.getProperty(Objects.requireNonNull(key)); }
    @Override public Enumeration<String> getKeys() { Set<String> s = new LinkedHashSet<>(texts.stringPropertyNames()); if (parent != null) s.addAll(parent.keySet()); return Collections.enumeration(s); }
    @Override protected Set<String> handleKeySet() { return texts.stringPropertyNames(); }
}
