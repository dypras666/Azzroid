package java.util.logging;

/** Where messages go. */
public abstract class Handler {
    private volatile Formatter formatter;
    private volatile Filter filter;
    private volatile Level level = Level.ALL;
    private volatile String encoding;
    private volatile ErrorManager errors = new ErrorManager();

    protected Handler() { }
    public abstract void publish(LogRecord r);
    public abstract void flush();
    public abstract void close() throws SecurityException;
    public void setFormatter(Formatter f) throws SecurityException { if (f == null) throw new NullPointerException(); formatter = f; }
    public Formatter getFormatter() { return formatter; }
    public void setEncoding(String s) throws SecurityException, java.io.UnsupportedEncodingException {
        if (s != null && !java.nio.charset.Charset.isSupported(s)) throw new java.io.UnsupportedEncodingException(s);
        encoding = s;
    }
    public String getEncoding() { return encoding; }
    public void setFilter(Filter f) throws SecurityException { filter = f; }
    public Filter getFilter() { return filter; }
    public void setErrorManager(ErrorManager m) { if (m == null) throw new NullPointerException(); errors = m; }
    public ErrorManager getErrorManager() { return errors; }
    protected void reportError(String message, Exception e, int code) { errors.error(message, e, code); }
    public void setLevel(Level l) throws SecurityException { if (l == null) throw new NullPointerException(); level = l; }
    public Level getLevel() { return level; }
    public boolean isLoggable(LogRecord r) {
        if (r == null || r.getLevel().intValue() < level.intValue() || level == Level.OFF) return false;
        Filter f = filter;
        return f == null || f.isLoggable(r);
    }
}
