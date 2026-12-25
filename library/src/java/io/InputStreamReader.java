package java.io;

import azz.Coded;
import azz.Text;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.util.Objects;

/** Reads the characters that the bytes of a stream mean. It takes no more from the stream than its buffer holds, and waits only while it has no character. */
public class InputStreamReader extends Reader {
    private InputStream in;
    private final Charset charset;
    /** Bytes that no character has been made of yet. */
    private final byte[] buf = new byte[8192];
    private int pos, count;
    /** The second half of a pair of which read() has given the first, or -1. */
    private int half = -1;
    private final char[] pair = new char[2];
    /** Nearly always the natives do the work alone, on this state. Else a decoder does it, which may be the caller's. */
    private int[] state;
    private CharsetDecoder decoder;
    /** Whether a byte below 128 is the character with this number. */
    private boolean ascii;

    public InputStreamReader(InputStream in) { this(in, Charset.defaultCharset()); }
    public InputStreamReader(InputStream in, String charset) throws UnsupportedEncodingException { this(in, named(charset)); }
    public InputStreamReader(InputStream in, Charset charset) {
        super(in);
        this.in = in;
        this.charset = Objects.requireNonNull(charset, "charset");
        if (charset instanceof Coded) {
            state = new int[] {0, 0, ((Coded) charset).code};
            ascii = ((Coded) charset).ascii();
        } else decoder = charset.newDecoder().onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE);
    }
    public InputStreamReader(InputStream in, CharsetDecoder decoder) {
        super(in);
        this.in = in;
        this.decoder = Objects.requireNonNull(decoder, "charset decoder");
        charset = decoder.charset();
    }
    private static Charset named(String name) throws UnsupportedEncodingException {
        Objects.requireNonNull(name, "charsetName");
        try { return Charset.forName(name); } catch (IllegalCharsetNameException | UnsupportedCharsetException e) { throw new UnsupportedEncodingException(name); }
    }

    /** Null when closed. */
    public String getEncoding() { return in == null ? null : charset.name(); }

    private void open() throws IOException { if (in == null) throw new IOException("Stream closed"); }
    /** Whether the stream has more right now. */
    private boolean more() { try { return in != null && in.available() > 0; } catch (IOException e) { return false; } }
    /** One read of the stream. False at its end. */
    private boolean fill() throws IOException {
        if (pos > 0) {
            System.arraycopy(buf, pos, buf, 0, count - pos);
            count -= pos;
            pos = 0;
        }
        InputStream s = in;
        if (s == null) throw new IOException("Stream closed");
        int n = s.read(buf, count, buf.length - count);
        if (n == 0) throw new IOException("Underlying input stream returned zero bytes");
        if (n > 0) count += n;
        return n > 0;
    }

    /** Characters for c[from .. to), which has room for two: at least one, or -1 at the end. */
    private int some(char[] c, int from, int to) throws IOException {
        CharBuffer out = state == null ? CharBuffer.wrap(c, from, to - from) : null;
        int at = from;
        for (boolean end = false;;) {
            boolean full;
            if (out == null) {
                int[] s = state;
                s[0] = pos;
                s[1] = at;
                full = Text.decode(s, buf, count, c, to, true) == Text.FULL;
                pos = s[0];
                at = s[1];
                // What is left at the end is the beginning of a character.
                if (end && !full && pos < count && at < to) { c[at++] = '\uFFFD'; pos = count; }
            } else {
                ByteBuffer b = ByteBuffer.wrap(buf, pos, count - pos);
                CoderResult r = decoder.decode(b, out, end);
                pos = b.position();
                at = out.position();
                if (r.isError()) r.throwException();
                full = r.isOverflow();
            }
            if (end) {
                if (state == null) decoder.reset(); else state[2] = ((Coded) charset).code;
                return at == from ? -1 : at - from;
            }
            if (full || at == to || at > from && !more()) return at - from;
            end = !fill();
        }
    }

    @Override public int read() throws IOException {
        // No lock here: threads change only at calls and loops.
        if (ascii && pos < count && half < 0 && buf[pos] >= 0 && in != null) return buf[pos++];
        synchronized (this) {
            open();
            return one();
        }
    }
    private int one() throws IOException {
        int c = half;
        half = -1;
        if (c >= 0) return c;
        int n = some(pair, 0, 2);
        if (n == 2) half = pair[1];
        return n <= 0 ? -1 : pair[0];
    }
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (this) {
            open();
            if (off < 0 || len < 0 || len > c.length - off) throw new IndexOutOfBoundsException();
            if (len == 0) return 0;
            int n = 0;
            if (half >= 0) {
                c[off] = (char) half;
                half = -1;
                n = 1;
                if (len == 1 || pos == count && !more()) return 1;
            }
            int k;
            // A pair may come, so one character alone goes another way.
            if (len - n == 1) { k = one(); if (k >= 0) { c[off + n] = (char) k; k = 1; } } else k = some(c, off + n, off + len);
            return k < 0 ? n == 0 ? -1 : n : n + k;
        }
    }
    @Override public boolean ready() throws IOException {
        synchronized (this) {
            open();
            return half >= 0 || pos < count || more();
        }
    }
    /** Without the lock, so that it can end a read that waits. */
    @Override public void close() throws IOException {
        InputStream s = in;
        in = null;
        if (s != null) s.close();
    }
}
