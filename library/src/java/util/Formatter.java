package java.util;

import java.io.*;

/** Writes formatted text somewhere. String.format does the work. */
public final class Formatter implements Closeable, Flushable {
    private Appendable out;
    private final Locale locale;
    private IOException trouble;

    public Formatter() { this(new StringBuilder(), Locale.getDefault()); }
    public Formatter(Appendable a) { this(a, Locale.getDefault()); }
    public Formatter(Locale l) { this(new StringBuilder(), l); }
    public Formatter(Appendable a, Locale l) { out = a == null ? new StringBuilder() : a; locale = l; }
    public Formatter(String file) throws FileNotFoundException { this(new File(file)); }
    public Formatter(File f) throws FileNotFoundException { this(new FileOutputStream(f)); }
    public Formatter(PrintStream s) { this((Appendable) Objects.requireNonNull(s), Locale.getDefault()); }
    public Formatter(OutputStream s) { this(new BufferedWriter(new OutputStreamWriter(s)), Locale.getDefault()); }
    private Appendable open() { if (out == null) throw new FormatterClosedException(); return out; }
    public Locale locale() { open(); return locale; }
    public Appendable out() { return open(); }
    @Override public String toString() { return open().toString(); }
    @Override public void flush() { if (open() instanceof Flushable) try { ((Flushable) out).flush(); } catch (IOException e) { trouble = e; } }
    @Override public void close() { if (out instanceof Closeable) try { ((Closeable) out).close(); } catch (IOException e) { trouble = e; } out = null; }
    public IOException ioException() { return trouble; }
    public Formatter format(String f, Object... a) { return format(locale, f, a); }
    public Formatter format(Locale l, String f, Object... a) { try { open().append(String.format(l, f, a)); } catch (IOException e) { trouble = e; } return this; }
}
