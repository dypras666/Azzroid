package java.io;

import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Locale;
import java.util.Objects;

/** Writes values as text. It never throws: checkError says whether something went wrong. */
public class PrintStream extends FilterOutputStream implements Appendable, Closeable {
    private final boolean auto;
    private final Charset charset;
    /** Turns text into bytes for write() of this object, which a subclass may have changed. */
    private OutputStreamWriter text;
    private boolean trouble, closing;

    private PrintStream(boolean auto, OutputStream out, Charset charset) {
        super(out);
        this.auto = auto;
        this.charset = charset;
        text = new OutputStreamWriter(this, charset);
    }
    public PrintStream(OutputStream out) { this(out, false); }
    public PrintStream(OutputStream out, boolean autoFlush) { this(autoFlush, Objects.requireNonNull(out, "Null output stream"), Charset.defaultCharset()); }
    public PrintStream(OutputStream out, boolean autoFlush, String charset) throws UnsupportedEncodingException { this(autoFlush, Objects.requireNonNull(out, "Null output stream"), charset(charset)); }
    public PrintStream(OutputStream out, boolean autoFlush, Charset charset) { this(autoFlush, out, charset); }
    public PrintStream(String file) throws FileNotFoundException { this(false, new FileOutputStream(file), Charset.defaultCharset()); }
    public PrintStream(String file, String charset) throws FileNotFoundException, UnsupportedEncodingException { this(charset(charset), new FileOutputStream(file)); }
    public PrintStream(String file, Charset charset) throws IOException { this(Objects.requireNonNull(charset, "charset"), new FileOutputStream(file)); }
    public PrintStream(File file) throws FileNotFoundException { this(false, new FileOutputStream(file), Charset.defaultCharset()); }
    public PrintStream(File file, String charset) throws FileNotFoundException, UnsupportedEncodingException { this(charset(charset), new FileOutputStream(file)); }
    public PrintStream(File file, Charset charset) throws IOException { this(Objects.requireNonNull(charset, "charset"), new FileOutputStream(file)); }
    /** With the charset first, so that a wrong one makes no file. */
    private PrintStream(Charset charset, OutputStream out) { this(false, out, charset); }

    static Charset charset(String name) throws UnsupportedEncodingException {
        Objects.requireNonNull(name, "charsetName");
        try { return Charset.forName(name); } catch (IllegalCharsetNameException | UnsupportedCharsetException e) { throw new UnsupportedEncodingException(name); }
    }
    public Charset charset() { return charset; }

    private void open() throws IOException { if (out == null) throw new IOException("Stream closed"); }
    private void failed(IOException e) { if (e instanceof InterruptedIOException) Thread.currentThread().interrupt(); else trouble = true; }

    @Override public void flush() {
        synchronized (this) { try { open(); out.flush(); } catch (IOException e) { trouble = true; } }
    }
    @Override public void close() {
        synchronized (this) {
            if (closing) return;
            closing = true;
            // The writer closes this stream, which does nothing more, after giving out what it still has.
            try { text.close(); out.close(); } catch (IOException e) { trouble = true; }
            text = null;
            out = null;
        }
    }
    public boolean checkError() {
        if (out != null) flush();
        return out instanceof PrintStream ? ((PrintStream) out).checkError() : trouble;
    }
    protected void setError() { trouble = true; }
    protected void clearError() { trouble = false; }

    @Override public void write(int b) {
        try {
            synchronized (this) {
                open();
                out.write(b);
                if (b == '\n' && auto) out.flush();
            }
        } catch (IOException e) { failed(e); }
    }
    @Override public void write(byte[] b, int off, int len) {
        try {
            synchronized (this) {
                open();
                out.write(b, off, len);
                if (auto) out.flush();
            }
        } catch (IOException e) { failed(e); }
    }
    @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); }
    public void writeBytes(byte[] b) { write(b, 0, b.length); }

    private void put(String s) {
        try {
            synchronized (this) {
                open();
                text.write(s);
                text.flushBuffer();
                if (auto && s.indexOf('\n') >= 0) out.flush();
            }
        } catch (IOException e) { failed(e); }
    }
    public void print(boolean v) { put(String.valueOf(v)); }
    public void print(char v) { put(String.valueOf(v)); }
    public void print(int v) { put(String.valueOf(v)); }
    public void print(long v) { put(String.valueOf(v)); }
    public void print(float v) { put(String.valueOf(v)); }
    public void print(double v) { put(String.valueOf(v)); }
    public void print(char[] v) { put(String.valueOf(v)); }
    public void print(String v) { put(String.valueOf(v)); }
    public void print(Object v) { put(String.valueOf(v)); }
    // A subclass may want to see the parts of a line; else it goes out in one piece.
    public void println() { put("\n"); }
    public void println(boolean v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(char v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(int v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(long v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(float v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(double v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(char[] v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(String v) { if (getClass() == PrintStream.class) put(String.valueOf(v) + "\n"); else synchronized (this) { print(v); put("\n"); } }
    public void println(Object v) { String s = String.valueOf(v); if (getClass() == PrintStream.class) put(s + "\n"); else synchronized (this) { print(s); put("\n"); } }

    public PrintStream printf(String format, Object... args) { return format(format, args); }
    public PrintStream printf(Locale l, String format, Object... args) { return format(l, format, args); }
    public PrintStream format(String format, Object... args) {
        print(String.format(format, args));
        return this;
    }
    public PrintStream format(Locale l, String format, Object... args) {
        print(String.format(l, format, args));
        return this;
    }
    @Override public PrintStream append(CharSequence s) { print(String.valueOf(s)); return this; }
    @Override public PrintStream append(CharSequence s, int from, int to) { return append((s == null ? "null" : s).subSequence(from, to)); }
    @Override public PrintStream append(char c) { print(c); return this; }
}
