package java.util.logging;

import java.util.ResourceBundle;

/** One message on its way to the handlers. */
public class LogRecord implements java.io.Serializable {
    private static long next;
    private Level level;
    private long number, millis = System.currentTimeMillis();
    private String className, methodName, message, loggerName, bundleName;
    private int thread = (int) Thread.currentThread().getId();
    private Throwable thrown;
    private Object[] parameters;
    private ResourceBundle bundle;

    public LogRecord(Level level, String message) {
        if (level == null) throw new NullPointerException();
        this.level = level;
        this.message = message;
        synchronized (LogRecord.class) { number = next++; }
    }
    public String getLoggerName() { return loggerName; }
    public void setLoggerName(String s) { loggerName = s; }
    public ResourceBundle getResourceBundle() { return bundle; }
    public void setResourceBundle(ResourceBundle b) { bundle = b; }
    public String getResourceBundleName() { return bundleName; }
    public void setResourceBundleName(String s) { bundleName = s; }
    public Level getLevel() { return level; }
    public void setLevel(Level l) { if (l == null) throw new NullPointerException(); level = l; }
    public long getSequenceNumber() { return number; }
    public void setSequenceNumber(long n) { number = n; }
    public String getSourceClassName() { return className; }
    public void setSourceClassName(String s) { className = s; }
    public String getSourceMethodName() { return methodName; }
    public void setSourceMethodName(String s) { methodName = s; }
    public String getMessage() { return message; }
    public void setMessage(String s) { message = s; }
    public Object[] getParameters() { return parameters; }
    public void setParameters(Object[] a) { parameters = a; }
    public int getThreadID() { return thread; }
    public void setThreadID(int n) { thread = n; }
    public long getMillis() { return millis; }
    public void setMillis(long ms) { millis = ms; }
    public java.time.Instant getInstant() { return java.time.Instant.ofEpochMilli(millis); }
    public void setInstant(java.time.Instant t) { millis = t.toEpochMilli(); }
    public Throwable getThrown() { return thrown; }
    public void setThrown(Throwable t) { thrown = t; }
}
