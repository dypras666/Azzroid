package java.io;

import java.util.Locale;
import java.util.Objects;
import java.nio.charset.Charset;

/** Writes values as text. It never throws: checkError says whether something went wrong. */
public class PrintWriter extends Writer {
    /** Null when closed. */
    protected Writer out;
    private final boolean auto;
    private boolean trouble;
    /** The stream behind it all, which may know of trouble, too. */
    private PrintStream stream;

    public PrintWriter(Writer out) { this(out, false); }
    public PrintWriter(Writer out, boolean autoFlush) {
        super(out);
        this.out = out;
        auto = autoFlush;
    }
    public PrintWriter(OutputStream out) { this(out, false); }
    public PrintWriter(OutputStream out, boolean autoFlush) { this(out, autoFlush, Charset.defaultCharset()); }
    public PrintWriter(OutputStream out, boolean autoFlush, Charset charset) {
        this(new BufferedWriter(new OutputStreamWriter(out, charset)), autoFlush);
        if (out instanceof PrintStream) stream = (PrintStream) out;
    }
    public PrintWriter(String file) throws FileNotFoundException { this(Charset.defaultCharset(), new FileOutputStream(file)); }
    public PrintWriter(String file, String charset) throws FileNotFoundException, UnsupportedEncodingException { this(PrintStream.charset(charset), new FileOutputStream(file)); }
    public PrintWriter(String file, Charset charset) throws IOException { this(Objects.requireNonNull(charset, "charset"), new FileOutputStream(file)); }
    public PrintWriter(File file) throws FileNotFoundException { this(Charset.defaultCharset(), new FileOutputStream(file)); }
    public PrintWriter(File file, String charset) throws FileNotFoundException, UnsupportedEncodingException { this(PrintStream.charset(charset), new FileOutputStream(file)); }
    public PrintWriter(File file, Charset charset) throws IOException { this(Objects.requireNonNull(charset, "charset"), new FileOutputStream(file)); }
    /** With the charset first, so that a wrong one makes no file. */
    private PrintWriter(Charset charset, OutputStream out) { this(new BufferedWriter(new OutputStreamWriter(out, charset)), false); }

    private Writer open() throws IOException {
        Writer o = out;
        if (o == null) throw new IOException("Stream closed");
        return o;
    }
    private void failed(IOException e) { if (e instanceof InterruptedIOException) Thread.currentThread().interrupt(); else trouble = true; }

    @Override public void flush() { try { synchronized (lock) { open().flush(); } } catch (IOException e) { trouble = true; } }
    @Override public void close() {
        try {
            synchronized (lock) {
                Writer o = out;
                if (o == null) return;
                o.close();
                out = null;
            }
        } catch (IOException e) { trouble = true; }
    }
    public boolean checkError() {
        if (out != null) flush();
        if (out instanceof PrintWriter) return ((PrintWriter) out).checkError();
        return stream != null ? stream.checkError() : trouble;
    }
    protected void setError() { trouble = true; }
    protected void clearError() { trouble = false; }

    @Override public void write(int c) { try { synchronized (lock) { open().write(c); } } catch (IOException e) { failed(e); } }
    @Override public void write(char[] c, int off, int len) { try { synchronized (lock) { open().write(c, off, len); } } catch (IOException e) { failed(e); } }
    @Override public void write(char[] c) { write(c, 0, c.length); }
    @Override public void write(String s, int off, int len) { try { synchronized (lock) { open().write(s, off, len); } } catch (IOException e) { failed(e); } }
    @Override public void write(String s) { write(s, 0, s.length()); }

    public void print(boolean v) { write(String.valueOf(v)); }
    public void print(char v) { write(v); }
    public void print(int v) { write(String.valueOf(v)); }
    public void print(long v) { write(String.valueOf(v)); }
    public void print(float v) { write(String.valueOf(v)); }
    public void print(double v) { write(String.valueOf(v)); }
    public void print(char[] v) { write(v); }
    public void print(String v) { write(String.valueOf(v)); }
    public void print(Object v) { write(String.valueOf(v)); }
    /** The end of a line is what flushes, not a line feed in the text. */
    public void println() {
        try {
            synchronized (lock) {
                open().write("\n");
                if (auto) out.flush();
            }
        } catch (IOException e) { failed(e); }
    }
    public void println(boolean v) { synchronized (lock) { print(v); println(); } }
    public void println(char v) { synchronized (lock) { print(v); println(); } }
    public void println(int v) { synchronized (lock) { print(v); println(); } }
    public void println(long v) { synchronized (lock) { print(v); println(); } }
    public void println(float v) { synchronized (lock) { print(v); println(); } }
    public void println(double v) { synchronized (lock) { print(v); println(); } }
    public void println(char[] v) { synchronized (lock) { print(v); println(); } }
    public void println(String v) { synchronized (lock) { print(v); println(); } }
    public void println(Object v) {
        String s = String.valueOf(v);
        synchronized (lock) { print(s); println(); }
    }

    public PrintWriter printf(String format, Object... args) { return format(format, args); }
    public PrintWriter printf(Locale l, String format, Object... args) { return format(l, format, args); }
    public PrintWriter format(String format, Object... args) { return formatted(String.format(format, args)); }
    public PrintWriter format(Locale l, String format, Object... args) { return formatted(String.format(l, format, args)); }
    private PrintWriter formatted(String s) {
        synchronized (lock) {
            write(s);
            if (auto) try { open().flush(); } catch (IOException e) { trouble = true; }
        }
        return this;
    }
    @Override public PrintWriter append(CharSequence s) {
        write(String.valueOf(s));
        return this;
    }
    @Override public PrintWriter append(CharSequence s, int from, int to) { return append((s == null ? "null" : s).subSequence(from, to)); }
    @Override public PrintWriter append(char c) {
        write(c);
        return this;
    }
}
