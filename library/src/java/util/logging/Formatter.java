package java.util.logging;

/** Makes text of a message. */
public abstract class Formatter {
    protected Formatter() { }
    public abstract String format(LogRecord r);
    public String getHead(Handler h) { return ""; }
    public String getTail(Handler h) { return ""; }
    public String formatMessage(LogRecord r) {
        String s = r.getMessage();
        if (r.getResourceBundle() != null && s != null) try { s = r.getResourceBundle().getString(s); } catch (java.util.MissingResourceException e) { /* The key is the text. */ }
        Object[] a = r.getParameters();
        if (s == null || a == null || a.length == 0) return s;
        for (int i = s.indexOf('{'); i >= 0 && i + 1 < s.length(); i = s.indexOf('{', i + 1)) {
            char c = s.charAt(i + 1);
            if (c >= '0' && c <= '9') try { return java.text.MessageFormat.format(s, a); } catch (RuntimeException e) { return s; }
        }
        return s;
    }
}
