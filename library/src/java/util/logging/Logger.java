package java.util.logging;

import java.util.ResourceBundle;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/** Takes the messages of one part of a program. */
public class Logger {
    public static final String GLOBAL_LOGGER_NAME = "global";
    @Deprecated public static final Logger global = new Logger(GLOBAL_LOGGER_NAME, null);
    private final String name, bundleName;
    private final CopyOnWriteArrayList<Handler> handlers = new CopyOnWriteArrayList<>();
    private volatile Level level;
    private volatile Logger parent;
    private volatile Filter filter;
    private volatile boolean useParent = true;
    private ResourceBundle bundle;

    protected Logger(String name, String bundleName) { this.name = name; this.bundleName = bundleName; }
    public static final Logger getGlobal() { if (global.parent == null) LogManager.getLogManager().addLogger(global); return global; }
    public static Logger getLogger(String name) { return LogManager.getLogManager().demand(name, null); }
    public static Logger getLogger(String name, String bundle) { return LogManager.getLogManager().demand(name, bundle); }
    public static Logger getAnonymousLogger() { return getAnonymousLogger(null); }
    public static Logger getAnonymousLogger(String bundle) { Logger l = new Logger(null, bundle); l.parent = LogManager.getLogManager().getLogger(""); return l; }

    public String getName() { return name; }
    public String getResourceBundleName() { return bundleName; }
    public ResourceBundle getResourceBundle() { return bundle; }
    public void setResourceBundle(ResourceBundle b) { bundle = b; }
    public void setFilter(Filter f) throws SecurityException { filter = f; }
    public Filter getFilter() { return filter; }
    public void setLevel(Level l) throws SecurityException { level = l; }
    public Level getLevel() { return level; }
    public void addHandler(Handler h) throws SecurityException { if (h == null) throw new NullPointerException(); handlers.add(h); }
    public void removeHandler(Handler h) throws SecurityException { if (h != null) handlers.remove(h); }
    public Handler[] getHandlers() { return handlers.toArray(new Handler[0]); }
    public void setUseParentHandlers(boolean on) { useParent = on; }
    public boolean getUseParentHandlers() { return useParent; }
    public Logger getParent() { return parent; }
    public void setParent(Logger l) { if (l == null) throw new NullPointerException(); parent = l; }
    public boolean isLoggable(Level l) {
        for (Logger g = this; g != null; g = g.parent) if (g.level != null) return l.intValue() >= g.level.intValue() && g.level != Level.OFF;
        return l.intValue() >= Level.INFO.intValue();
    }

    public void log(LogRecord r) {
        if (!isLoggable(r.getLevel())) return;
        Filter f = filter;
        if (f != null && !f.isLoggable(r)) return;
        for (Logger g = this; g != null; g = g.parent) { for (Handler h : g.handlers) h.publish(r); if (!g.useParent) return; }
    }
    private void say(Level l, String c, String m, String s, Throwable t, Object... a) {
        LogRecord r = new LogRecord(l, s);
        r.setLoggerName(name);
        r.setSourceClassName(c);
        r.setSourceMethodName(m);
        r.setThrown(t);
        r.setParameters(a);
        r.setResourceBundle(bundle);
        r.setResourceBundleName(bundleName);
        log(r);
    }
    public void log(Level l, String s) { if (isLoggable(l)) say(l, null, null, s, null); }
    public void log(Level l, Supplier<String> s) { if (isLoggable(l)) say(l, null, null, s.get(), null); }
    public void log(Level l, String s, Object a) { if (isLoggable(l)) say(l, null, null, s, null, a); }
    public void log(Level l, String s, Object[] a) { if (isLoggable(l)) say(l, null, null, s, null, a); }
    public void log(Level l, String s, Throwable t) { if (isLoggable(l)) say(l, null, null, s, t); }
    public void log(Level l, Throwable t, Supplier<String> s) { if (isLoggable(l)) say(l, null, null, s.get(), t); }
    public void logp(Level l, String c, String m, String s) { if (isLoggable(l)) say(l, c, m, s, null); }
    public void logp(Level l, String c, String m, Supplier<String> s) { if (isLoggable(l)) say(l, c, m, s.get(), null); }
    public void logp(Level l, String c, String m, String s, Object a) { if (isLoggable(l)) say(l, c, m, s, null, a); }
    public void logp(Level l, String c, String m, String s, Object[] a) { if (isLoggable(l)) say(l, c, m, s, null, a); }
    public void logp(Level l, String c, String m, String s, Throwable t) { if (isLoggable(l)) say(l, c, m, s, t); }
    public void logp(Level l, String c, String m, Throwable t, Supplier<String> s) { if (isLoggable(l)) say(l, c, m, s.get(), t); }
    @Deprecated public void logrb(Level l, String c, String m, String b, String s) { logp(l, c, m, s); }
    @Deprecated public void logrb(Level l, String c, String m, String b, String s, Object a) { logp(l, c, m, s, a); }
    @Deprecated public void logrb(Level l, String c, String m, String b, String s, Object[] a) { logp(l, c, m, s, a); }
    @Deprecated public void logrb(Level l, String c, String m, String b, String s, Throwable t) { logp(l, c, m, s, t); }
    public void logrb(Level l, String c, String m, ResourceBundle b, String s, Object... a) { logp(l, c, m, s, a); }
    public void logrb(Level l, String c, String m, ResourceBundle b, String s, Throwable t) { logp(l, c, m, s, t); }
    public void logrb(Level l, ResourceBundle b, String s, Object... a) { log(l, s, a); }
    public void logrb(Level l, ResourceBundle b, String s, Throwable t) { log(l, s, t); }
    public void entering(String c, String m) { logp(Level.FINER, c, m, "ENTRY"); }
    public void entering(String c, String m, Object a) { logp(Level.FINER, c, m, "ENTRY {0}", a); }
    public void entering(String c, String m, Object[] a) { StringBuilder s = new StringBuilder("ENTRY"); for (int i = 0; a != null && i < a.length; i++) s.append(" {").append(i).append('}'); logp(Level.FINER, c, m, s.toString(), a); }
    public void exiting(String c, String m) { logp(Level.FINER, c, m, "RETURN"); }
    public void exiting(String c, String m, Object a) { logp(Level.FINER, c, m, "RETURN {0}", a); }
    public void throwing(String c, String m, Throwable t) { logp(Level.FINER, c, m, "THROW", t); }
    public void severe(String s) { log(Level.SEVERE, s); }
    public void warning(String s) { log(Level.WARNING, s); }
    public void info(String s) { log(Level.INFO, s); }
    public void config(String s) { log(Level.CONFIG, s); }
    public void fine(String s) { log(Level.FINE, s); }
    public void finer(String s) { log(Level.FINER, s); }
    public void finest(String s) { log(Level.FINEST, s); }
    public void severe(Supplier<String> s) { log(Level.SEVERE, s); }
    public void warning(Supplier<String> s) { log(Level.WARNING, s); }
    public void info(Supplier<String> s) { log(Level.INFO, s); }
    public void config(Supplier<String> s) { log(Level.CONFIG, s); }
    public void fine(Supplier<String> s) { log(Level.FINE, s); }
    public void finer(Supplier<String> s) { log(Level.FINER, s); }
    public void finest(Supplier<String> s) { log(Level.FINEST, s); }
}
