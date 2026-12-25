package java.io;

import azz.Coded;
import azz.Text;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Objects;

/** Writes characters as bytes to a stream, which gets them when the buffer is full or on flush(). */
public class OutputStreamWriter extends Writer {
    /** Null when closed. */
    private OutputStream out;
    private final Charset charset;
    private final byte[] buf = new byte[8192];
    private int count;
    /** The first half of a pair of which the second has not come yet, or -1. */
    private int half = -1;
    /** Nearly always the natives do the work alone, on this state. Else an encoder does it, which may be the caller's. */
    private int[] state;
    private CharsetEncoder encoder;

    public OutputStreamWriter(OutputStream out) { this(out, Charset.defaultCharset()); }
    public OutputStreamWriter(OutputStream out, String charset) throws UnsupportedEncodingException { this(out, named(charset)); }
    public OutputStreamWriter(OutputStream out, Charset charset) {
        super(out);
        this.out = out;
        this.charset = Objects.requireNonNull(charset, "charset");
        if (charset instanceof Coded) state = new int[] {0, 0, ((Coded) charset).code};
        else encoder = charset.newEncoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
    }
    public OutputStreamWriter(OutputStream out, CharsetEncoder encoder) {
        super(out);
        this.out = out;
        this.encoder = Objects.requireNonNull(encoder, "charset encoder");
        charset = encoder.charset();
    }
    private static Charset named(String name) throws UnsupportedEncodingException {
        Objects.requireNonNull(name, "charsetName");
        try { return Charset.forName(name); } catch (IllegalCharsetNameException | UnsupportedCharsetException e) { throw new UnsupportedEncodingException(name); }
    }

    /** Null when closed. */
    public String getEncoding() { return out == null ? null : charset.name(); }

    private OutputStream open() throws IOException {
        OutputStream o = out;
        if (o == null) throw new IOException("Stream closed");
        return o;
    }
    private void empty() throws IOException {
        int n = count;
        // First of all: what fails is not written twice.
        count = 0;
        if (n > 0) open().write(buf, 0, n);
    }
    /** text[from .. to), a char[] or a String. */
    private void encode(Object text, int from, int to) throws IOException {
        if (state == null) {
            CharBuffer in = text instanceof char[] ? CharBuffer.wrap((char[]) text, from, to - from) : CharBuffer.wrap((String) text, from, to);
            for (;;) {
                ByteBuffer b = ByteBuffer.wrap(buf, count, buf.length - count);
                CoderResult r = encoder.encode(in, b, false);
                count = b.position();
                if (r.isError()) r.throwException();
                if (r.isUnderflow()) break;
                if (count == 0) throw new IOException("The encoder needs more than " + buf.length + " bytes");
                empty();
            }
            from = in.position();
        } else {
            int[] s = state;
            for (s[0] = from;;) {
                s[1] = count;
                int r = Text.encode(s, text, to, buf, buf.length, true);
                count = s[1];
                if (r != Text.FULL) break;
                empty();
            }
            from = s[0];
        }
        if (from < to) half = text instanceof char[] ? ((char[]) text)[from] : ((String) text).charAt(from);
    }
    private void put(Object text, int from, int to) throws IOException {
        open();
        if (from < to && half >= 0) {
            // Of two first halves only the later one can still find its second.
            char[] c = {(char) half, text instanceof char[] ? ((char[]) text)[from++] : ((String) text).charAt(from++)};
            half = -1;
            encode(c, 0, 2);
        }
        if (from < to) encode(text, from, to);
    }

    @Override public void write(int c) throws IOException {
        synchronized (this) {
            if (state != null && c > 0 && c < 128 && half < 0 && state[2] < 7 && count < buf.length && out != null) buf[count++] = (byte) c;
            else put(new char[] {(char) c}, 0, 1);
        }
    }
    @Override public void write(char[] c, int off, int len) throws IOException {
        synchronized (this) {
            open();
            if (off < 0 || len < 0 || len > c.length - off) Objects.checkFromIndexSize(off, len, c.length);
            put(c, off, off + len);
        }
    }
    @Override public void write(String s, int off, int len) throws IOException {
        if (len < 0) throw new IndexOutOfBoundsException();
        synchronized (this) {
            if (off < 0 || len > s.length() - off) throw new StringIndexOutOfBoundsException("begin " + off + ", end " + (off + len) + ", length " + s.length());
            put(s, off, off + len);
        }
    }
    @Override public Writer append(CharSequence s) throws IOException {
        write(String.valueOf(s));
        return this;
    }
    @Override public Writer append(CharSequence s, int from, int to) throws IOException { return append((s == null ? "null" : s).subSequence(from, to)); }

    /** For PrintStream: the bytes go to the stream, which is not flushed. */
    void flushBuffer() throws IOException {
        synchronized (this) {
            open();
            empty();
        }
    }
    @Override public void flush() throws IOException {
        synchronized (this) {
            open();
            empty();
            open().flush();
        }
    }
    @Override public void close() throws IOException {
        synchronized (this) {
            OutputStream o = out;
            if (o == null) return;
            // An error on the way is what counts, but the stream is closed all the same.
            try (OutputStream x = o) {
                try {
                    if (state == null) finish();
                    else if (half >= 0) {
                        // A half pair at the end cannot be written.
                        half = -1;
                        encode("\uDC00", 0, 1);
                    }
                    empty();
                    o.flush();
                } finally { out = null; }
            }
        }
    }
    /** What the encoder still has. */
    private void finish() throws IOException {
        CharBuffer in = CharBuffer.wrap(half < 0 ? new char[0] : new char[] {(char) half});
        half = -1;
        for (boolean flushing = false;;) {
            ByteBuffer b = ByteBuffer.wrap(buf, count, buf.length - count);
            CoderResult r = flushing ? encoder.flush(b) : encoder.encode(in, b, true);
            count = b.position();
            if (r.isError()) r.throwException();
            if (r.isUnderflow()) { if (flushing) break; flushing = true; continue; }
            if (count == 0) throw new IOException("The encoder needs more than " + buf.length + " bytes");
            empty();
        }
        encoder.reset();
    }
}
