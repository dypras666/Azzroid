package java.util;

import azz.Text;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormatSymbols;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Takes text apart: into tokens with delimiters between them, into lines, or by patterns. It reads until it can be sure, and no further. */
public final class Scanner implements Iterator<String>, Closeable {
    private static final Pattern SPACES = Pattern.compile("\\p{javaWhitespace}+");

    private final Readable source;
    private IOException problem;
    private boolean closed;
    /** What has been read and is not used up is buf[pos .. end). When there is no room, it moves to the front. */
    private char[] buf = new char[1024];
    private int pos, end;
    /** Nothing more can be read. */
    private boolean ended;
    /** The next token is buf[start .. stop) if it is known already. */
    private int start, stop;
    private boolean known;
    /** The number that hasNextInt() or the like found in buf[from .. until), and what kind it is. The nextInt() behind it takes it, even if the delimiters changed. */
    private Object held;
    private int as, from, until;
    /** After a match buf[first .. last), and its groups if it was made with a pattern. */
    private int first, last;
    private int[] groups;
    private boolean matched;

    private Pattern named;
    private Pattern delimiter;
    /** The delimiter is \A, \z or \Z: what is left is one token. */
    private boolean whole;
    /** It is \Z, which also matches before a line end that is the last thing. */
    private boolean atEnd;
    private Locale locale;
    private int radix = 10;
    private char point, group;

    public Scanner(Readable source) {
        this.source = Objects.requireNonNull(source, "source");
        useDelimiter(SPACES);
        useLocale(Locale.getDefault());
    }
    public Scanner(InputStream source) { this(new InputStreamReader(source)); }
    public Scanner(InputStream source, String charset) { this(source, charset(charset)); }
    public Scanner(InputStream source, Charset charset) { this(new InputStreamReader(Objects.requireNonNull(source, "source"), charset)); }
    public Scanner(File source) throws FileNotFoundException { this(new FileInputStream(source)); }
    public Scanner(File source, String charset) throws FileNotFoundException { this(Objects.requireNonNull(source), charset(charset), null); }
    public Scanner(File source, Charset charset) throws IOException { this(source, Objects.requireNonNull(charset, "charset"), null); }
    private Scanner(File source, Charset charset, Void other) throws FileNotFoundException { this(new FileInputStream(source), charset); }
    public Scanner(Path source) throws IOException { this(Files.newInputStream(source)); }
    public Scanner(Path source, String charset) throws IOException { this(Objects.requireNonNull(source), charset(charset)); }
    public Scanner(Path source, Charset charset) throws IOException { this(Files.newInputStream(source), charset); }
    public Scanner(String source) { this(new StringReader(source)); }
    public Scanner(ReadableByteChannel source) { this(Channels.newInputStream(source)); }
    public Scanner(ReadableByteChannel source, String charset) { this(source, charset(charset)); }
    public Scanner(ReadableByteChannel source, Charset charset) { this(Channels.newInputStream(source), charset); }

    private static Charset charset(String name) {
        try { return Charset.forName(Objects.requireNonNull(name, "charsetName")); } catch (IllegalCharsetNameException | UnsupportedCharsetException e) { throw new IllegalArgumentException(e); }
    }

    /** Begin something new: the last match is forgotten. */
    private void open() {
        if (closed) throw new IllegalStateException("Scanner closed");
        matched = false;
        groups = null;
    }
    @Override public void close() {
        if (closed) return;
        closed = ended = true;
        if (source instanceof Closeable) try { ((Closeable) source).close(); } catch (IOException e) { problem = e; }
    }
    /** What went wrong when it read last. Scanning just ends there. */
    public IOException ioException() { return problem; }

    /** Read once, whatever comes. */
    private void more() {
        if (end == buf.length) {
            if (pos > 0) {
                System.arraycopy(buf, pos, buf, 0, end -= pos);
                start -= pos;
                stop -= pos;
                from -= pos;
                until -= pos;
                pos = 0;
            } else buf = Arrays.copyOf(buf, end * 2);
        }
        CharBuffer b = CharBuffer.wrap(buf, end, buf.length - end);
        try { ended = source.read(b) < 0; } catch (IOException e) { problem = e; ended = true; }
        end = b.position();
    }

    /** Look for the next token without using anything up. */
    private boolean token() {
        open();
        while (!known) {
            known = look();
            if (!known) {
                if (ended) return false;
                more();
            }
        }
        return true;
    }
    /** Whether a token begins in the buffer, at `start`. If nothing more comes and there is none, that is the end. */
    private boolean begun() {
        start = pos;
        if (delimiter == SPACES) start = Text.scan(Text.WORD, buf, pos, end);
        else if (!whole) {
            int[] m = Text.find(delimiter, buf, pos, end, ended ? Text.HERE : Text.HERE | Text.MORE);
            // These are the delimiters before the token. They could go on.
            if (m != null && m.length == 0) return false;
            if (m != null) start = m[1];
        }
        return start < end;
    }
    /** Whether the next token is in the buffer, all of it. */
    private boolean look() {
        if (!begun()) return false;
        stop = end;
        if (delimiter == SPACES) {
            stop = Text.scan(Text.SPACE, buf, start, end);
            return stop < end || ended;
        }
        if (whole) {
            if (!ended) return false;
            // \Z also matches in front of a line end that is the last thing.
            if (atEnd) {
                if (Text.scan(Text.ANY_LINE, buf, end - 1, end) < end) stop--;
                if (stop < end && buf[stop] == '\n' && stop > start && buf[stop - 1] == '\r') stop--;
                if (stop == start) stop = end;
            }
            return true;
        }
        int[] m = Text.find(delimiter, buf, start, end, Text.SURE);
        // One without a length right here does not end the token.
        if (m != null && m[1] == start) m = Text.find(delimiter, buf, start + 1, end, Text.SURE);
        if (m == null || m[2] != 0 && !ended) return ended;
        stop = m[0];
        return true;
    }
    /** The token is used up. */
    private void take() {
        matched = true;
        first = start;
        last = pos = stop;
        forget();
    }
    private void forget() { known = false; held = null; }
    /** Why there is no fitting token. What is before it is used up all the same. */
    private NoSuchElementException none(String why) {
        boolean some = known;
        pos = start;
        forget();
        return some ? new InputMismatchException(why) : new NoSuchElementException();
    }

    /** It does not wait for the end of the token. */
    @Override public boolean hasNext() {
        open();
        while (!known && !begun()) {
            if (ended) return false;
            more();
        }
        return true;
    }
    @Override public String next() {
        if (!token()) throw none(null);
        take();
        return new String(buf, first, last - first);
    }
    @Override public void remove() { throw new UnsupportedOperationException(); }

    /** The last pattern that came as text is kept: they are used again and again. */
    private Pattern pattern(String s) {
        if (named == null || !named.pattern().equals(s)) named = Pattern.compile(Objects.requireNonNull(s));
        return named;
    }
    public boolean hasNext(String pattern) { return hasNext(pattern(pattern)); }
    public String next(String pattern) { return next(pattern(pattern)); }
    public boolean hasNext(Pattern p) {
        Objects.requireNonNull(p);
        if (!token()) return false;
        groups = Text.find(p, buf, first = start, last = stop, Text.ALL | Text.GROUPS);
        return matched = groups != null;
    }
    public String next(Pattern p) {
        if (!hasNext(p)) throw none(null);
        take();
        return new String(buf, first, last - first);
    }

    /** Look for the end of the line. It is at `stop`, and the next line begins at `start`; the known token is lost. */
    private boolean line() {
        open();
        forget();
        for (int n = 0;;) {
            stop = Text.scan(Text.ANY_LINE, buf, pos + n, end);
            // Half of "\r\n" is not enough.
            if (stop < end && (buf[stop] != '\r' || stop + 1 < end || ended)) {
                start = stop + (buf[stop] == '\r' && stop + 1 < end && buf[stop + 1] == '\n' ? 2 : 1);
                break;
            }
            if (ended) {
                start = stop;
                break;
            }
            n = stop - pos;
            more();
        }
        return matched = start > pos;
    }
    public boolean hasNextLine() {
        if (!line()) return false;
        first = pos;
        last = start;
        groups = new int[] {pos, start, stop < start ? stop : -1, stop < start ? start : -1};
        return true;
    }
    public String nextLine() {
        if (!line()) throw new NoSuchElementException("No line found");
        String s = new String(buf, pos, stop - pos);
        groups = new int[] {pos, start, stop < start ? stop : -1, stop < start ? start : -1};
        first = pos;
        last = pos = start;
        return s;
    }

    public String findInLine(String pattern) { return findInLine(pattern(pattern)); }
    public String findInLine(Pattern p) {
        Objects.requireNonNull(p);
        line();
        return stop == pos ? null : findWithinHorizon(p, stop - pos);
    }
    public String findWithinHorizon(String pattern, int horizon) { return findWithinHorizon(pattern(pattern), horizon); }
    public String findWithinHorizon(Pattern p, int horizon) {
        open();
        Objects.requireNonNull(p);
        if (horizon < 0) throw new IllegalArgumentException("horizon < 0");
        forget();
        for (;;) {
            boolean all = ended || horizon > 0 && horizon <= end - pos;
            if (found(p, horizon > 0 && horizon <= end - pos ? pos + horizon : end, all)) {
                pos = last;
                return new String(buf, first, last - first);
            }
            if (all) return null;
            more();
        }
    }
    public Scanner skip(String pattern) { return skip(pattern(pattern)); }
    public Scanner skip(Pattern p) {
        open();
        Objects.requireNonNull(p);
        forget();
        while (!found(p, end, ended) || first > pos) {
            matched = false;
            if (ended) throw new NoSuchElementException();
            more();
        }
        pos = last;
        return this;
    }
    /** Look for p in buf[pos .. to). Unless that is all, a match must be sure to stay. */
    private boolean found(Pattern p, int to, boolean all) {
        groups = Text.find(p, buf, pos, to, all ? Text.GROUPS : Text.GROUPS | Text.MORE);
        if (groups == null || groups.length == 0) return false;
        first = groups[0];
        last = groups[1];
        return matched = true;
    }
    public Stream<String> tokens() {
        List<String> all = new ArrayList<>();
        while (hasNext()) all.add(next());
        return all.stream();
    }
    public Stream<MatchResult> findAll(String pattern) { return findAll(pattern(pattern)); }
    public Stream<MatchResult> findAll(Pattern p) {
        List<MatchResult> all = new ArrayList<>();
        while (findWithinHorizon(p, 0) != null) {
            all.add(match());
            // Nothing was found here: go on behind the next character.
            if (first == last) {
                while (pos == end && !ended) more();
                if (pos++ == end) {
                    pos = end;
                    break;
                }
            }
        }
        return all.stream();
    }

    /** The next token as a number in Java's form. */
    private String number(int kind, int radix) {
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX) throw new IllegalArgumentException("radix:" + radix);
        return token() ? Text.number(kind, buf, start, stop, radix, point, group) : null;
    }
    private static Object value(char type, String s, int radix) {
        switch (type) {
            case 'B': return Byte.parseByte(s, radix);
            case 'S': return Short.parseShort(s, radix);
            case 'I': return Integer.parseInt(s, radix);
            case 'J': return Long.parseLong(s, radix);
            case 'F': return Float.parseFloat(s);
            case 'D': return Double.parseDouble(s);
            case 'i': return new BigInteger(s, radix);
            default: return new BigDecimal(s);
        }
    }
    private static int kind(char type) { return type == 'F' || type == 'D' ? Text.FLOAT : type == 'd' ? Text.DECIMAL : Text.INTEGER; }
    private boolean has(char type, int radix) {
        String s = number(kind(type), radix);
        if (s == null) return false;
        try { held = value(type, s, radix); } catch (NumberFormatException e) { return false; }
        as = type * 64 + radix;
        first = from = start;
        last = until = stop;
        return matched = true;
    }
    private Object get(char type, int radix) {
        Object v = held;
        if (v != null && as == type * 64 + radix) {
            open();
            start = from;
            stop = until;
        } else {
            String s = number(kind(type), radix);
            if (s == null) throw none(null);
            try { v = value(type, s, radix); } catch (NumberFormatException e) { throw none(e.getMessage()); }
        }
        take();
        return v;
    }
    public boolean hasNextByte() { return has('B', radix); }
    public boolean hasNextByte(int radix) { return has('B', radix); }
    public byte nextByte() { return (Byte) get('B', radix); }
    public byte nextByte(int radix) { return (Byte) get('B', radix); }
    public boolean hasNextShort() { return has('S', radix); }
    public boolean hasNextShort(int radix) { return has('S', radix); }
    public short nextShort() { return (Short) get('S', radix); }
    public short nextShort(int radix) { return (Short) get('S', radix); }
    public boolean hasNextInt() { return has('I', radix); }
    public boolean hasNextInt(int radix) { return has('I', radix); }
    public int nextInt() { return (Integer) get('I', radix); }
    public int nextInt(int radix) { return (Integer) get('I', radix); }
    public boolean hasNextLong() { return has('J', radix); }
    public boolean hasNextLong(int radix) { return has('J', radix); }
    public long nextLong() { return (Long) get('J', radix); }
    public long nextLong(int radix) { return (Long) get('J', radix); }
    public boolean hasNextFloat() { return has('F', 10); }
    public float nextFloat() { return (Float) get('F', 10); }
    public boolean hasNextDouble() { return has('D', 10); }
    public double nextDouble() { return (Double) get('D', 10); }
    public boolean hasNextBigInteger() { return has('i', radix); }
    public boolean hasNextBigInteger(int radix) { return has('i', radix); }
    public BigInteger nextBigInteger() { return (BigInteger) get('i', radix); }
    public BigInteger nextBigInteger(int radix) { return (BigInteger) get('i', radix); }
    public boolean hasNextBigDecimal() { return has('d', 10); }
    public BigDecimal nextBigDecimal() { return (BigDecimal) get('d', 10); }

    /** 1 for true, 0 for false, -1 for neither. */
    private int truth() {
        if (!token()) return -1;
        String s = new String(buf, start, stop - start);
        return s.equalsIgnoreCase("true") ? 1 : s.equalsIgnoreCase("false") ? 0 : -1;
    }
    public boolean hasNextBoolean() {
        if (truth() < 0) return false;
        first = start;
        last = stop;
        return matched = true;
    }
    public boolean nextBoolean() {
        int v = truth();
        if (v < 0) throw none(null);
        take();
        return v > 0;
    }

    public Pattern delimiter() { return delimiter; }
    public Scanner useDelimiter(String pattern) { return useDelimiter(Pattern.compile(pattern)); }
    public Scanner useDelimiter(Pattern p) {
        String s = p.pattern();
        delimiter = p;
        whole = s.equals("\\A") || s.equals("\\Z") || s.equals("\\z");
        atEnd = s.equals("\\Z");
        known = false;
        return this;
    }
    public Locale locale() { return locale; }
    public Scanner useLocale(Locale l) {
        DecimalFormatSymbols s = DecimalFormatSymbols.getInstance(Objects.requireNonNull(l));
        locale = l;
        point = s.getDecimalSeparator();
        group = s.getGroupingSeparator();
        return this;
    }
    public int radix() { return radix; }
    public Scanner useRadix(int radix) {
        if (radix < Character.MIN_RADIX || radix > Character.MAX_RADIX) throw new IllegalArgumentException("radix:" + radix);
        this.radix = radix;
        return this;
    }
    public Scanner reset() { return useDelimiter(SPACES).useLocale(Locale.getDefault()).useRadix(10); }

    /** The groups of the last match. */
    public MatchResult match() {
        if (!matched) throw new IllegalStateException("No match result available");
        return new Found(new String(buf, first, last - first), first, groups == null ? new int[] {first, last} : groups);
    }
    private static final class Found implements MatchResult {
        private final String text;
        private final int base;
        private final int[] at;

        Found(String text, int base, int[] at) { this.text = text; this.base = base; this.at = at; }

        private int place(int g, int side) {
            if (g < 0 || g > groupCount()) throw new IndexOutOfBoundsException("No group " + g);
            return at[g * 2 + side];
        }
        @Override public int start() { return at[0]; }
        @Override public int start(int g) { return place(g, 0); }
        @Override public int end() { return at[1]; }
        @Override public int end(int g) { return place(g, 1); }
        @Override public String group() { return text; }
        @Override public String group(int g) { return place(g, 0) < 0 ? null : text.substring(at[g * 2] - base, at[g * 2 + 1] - base); }
        @Override public int groupCount() { return at.length / 2 - 1; }
    }

    @Override public String toString() {
        return "java.util.Scanner[delimiters=" + delimiter + "][position=" + pos + "][match valid=" + matched + "][source closed=" + ended + "][group separator=" + group + "][decimal separator=" + point + "]";
    }
}
