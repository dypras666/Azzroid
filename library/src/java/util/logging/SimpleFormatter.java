package java.util.logging;

public class SimpleFormatter extends Formatter {
    @Override public String format(LogRecord r) {
        StringBuilder b = new StringBuilder(new java.text.SimpleDateFormat("MMM d, yyyy h:mm:ss a", java.util.Locale.US).format(new java.util.Date(r.getMillis())));
        b.append(' ').append(r.getSourceClassName() != null ? r.getSourceClassName() : r.getLoggerName());
        if (r.getSourceMethodName() != null) b.append(' ').append(r.getSourceMethodName());
        b.append('\n').append(r.getLevel().getLocalizedName()).append(": ").append(formatMessage(r)).append('\n');
        if (r.getThrown() != null) { java.io.StringWriter w = new java.io.StringWriter(); r.getThrown().printStackTrace(new java.io.PrintWriter(w, true)); b.append(w); }
        return b.toString();
    }
}
