package java.util.logging;

import java.util.*;

/** Knows all loggers by name. */
public class LogManager {
    private static final LogManager ONE = new LogManager();
    private final Map<String, Logger> all = new TreeMap<>();
    private final Properties settings = new Properties();

    protected LogManager() {
        Logger root = new Logger("", null);
        root.setLevel(Level.INFO);
        root.addHandler(new ConsoleHandler());
        all.put("", root);
    }
    public static LogManager getLogManager() { return ONE; }
    public synchronized boolean addLogger(Logger l) {
        if (l.getName() == null) throw new NullPointerException();
        if (all.containsKey(l.getName())) return false;
        all.put(l.getName(), l);
        l.setParent(above(l.getName()));
        String under = l.getName() + ".";
        for (Logger x : all.values()) if (x.getName().startsWith(under) && x.getParent().getName().length() < l.getName().length()) x.setParent(l);
        return true;
    }
    private Logger above(String name) {
        for (int i = name.lastIndexOf('.'); i > 0; i = name.lastIndexOf('.', i - 1)) { Logger l = all.get(name.substring(0, i)); if (l != null) return l; }
        return all.get("");
    }
    synchronized Logger demand(String name, String bundle) { Logger l = all.get(name); if (l == null) addLogger(l = new Logger(name, bundle)); return l; }
    public synchronized Logger getLogger(String name) { return all.get(name); }
    public synchronized Enumeration<String> getLoggerNames() { return Collections.enumeration(new ArrayList<>(all.keySet())); }
    public synchronized void reset() throws SecurityException {
        for (Logger l : all.values()) { for (Handler h : l.getHandlers()) { l.removeHandler(h); h.close(); } l.setLevel(l.getName().isEmpty() ? Level.INFO : null); }
    }
    public String getProperty(String name) { return settings.getProperty(name); }
    public void readConfiguration() { }
    public void readConfiguration(java.io.InputStream in) throws java.io.IOException, SecurityException {
        settings.clear();
        settings.load(in);
        reset();
        for (String k : settings.stringPropertyNames()) if (k.endsWith(".level")) demand(k.substring(0, k.length() - 6), null).setLevel(Level.parse(settings.getProperty(k).trim()));
    }
    public void checkAccess() { }
}
