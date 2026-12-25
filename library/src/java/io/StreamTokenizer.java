package java.io;

import java.util.Arrays;
import java.util.Objects;

/** Splits text into words, numbers, quoted strings and single characters. */
public class StreamTokenizer {
    public static final int TT_EOF = -1, TT_EOL = '\n', TT_NUMBER = -2, TT_WORD = -3;
    /** What ttype is before the first token, and `ahead` when nothing has been read too far. */
    private static final int NONE = -4;

    public int ttype = NONE;
    public String sval;
    public double nval;

    private static final byte SPACE = 1, DIGIT = 2, LETTER = 4, QUOTE = 8, COMMENT = 16;
    /** What the characters below 256 mean. All others are letters. */
    private final byte[] kinds = new byte[256];
    private boolean eol, lower, slashStar, slashSlash;

    private final Reader reader;
    private final InputStream stream;
    private int ahead = NONE, line = 1;
    /** pushBack() was called; a line feed belongs to the carriage return before it. */
    private boolean again, afterCR;

    @Deprecated public StreamTokenizer(InputStream in) { this(null, Objects.requireNonNull(in)); }
    public StreamTokenizer(Reader in) { this(Objects.requireNonNull(in), null); }
    private StreamTokenizer(Reader reader, InputStream stream) {
        this.reader = reader;
        this.stream = stream;
        wordChars('a', 'z');
        wordChars('A', 'Z');
        wordChars(160, 255);
        whitespaceChars(0, ' ');
        commentChar('/');
        quoteChar('"');
        quoteChar('\'');
        parseNumbers();
    }

    public void resetSyntax() { Arrays.fill(kinds, (byte) 0); }
    private void set(int low, int high, int keep, int add) { for (int i = Math.max(low, 0); i <= Math.min(high, 255); i++) kinds[i] = (byte) (kinds[i] & keep | add); }
    public void wordChars(int low, int high) { set(low, high, -1, LETTER); }
    public void whitespaceChars(int low, int high) { set(low, high, 0, SPACE); }
    public void ordinaryChars(int low, int high) { set(low, high, 0, 0); }
    public void ordinaryChar(int c) { set(c, c, 0, 0); }
    public void commentChar(int c) { set(c, c, 0, COMMENT); }
    public void quoteChar(int c) { set(c, c, 0, QUOTE); }
    public void parseNumbers() {
        set('0', '9', -1, DIGIT);
        set('-', '.', -1, DIGIT);
    }
    public void eolIsSignificant(boolean on) { eol = on; }
    public void slashStarComments(boolean on) { slashStar = on; }
    public void slashSlashComments(boolean on) { slashSlash = on; }
    public void lowerCaseMode(boolean on) { lower = on; }

    private int read() throws IOException { return reader != null ? reader.read() : stream.read(); }
    private int kind(int c) { return c < 0 ? 0 : c < 256 ? kinds[c] : LETTER; }

    public int nextToken() throws IOException {
        if (again) again = false;
        else {
            sval = null;
            ttype = token();
        }
        return ttype;
    }
    private int token() throws IOException {
        int c = ahead;
        ahead = NONE;
        if (c < 0) c = read();
        if (afterCR) {
            afterCR = false;
            if (c == '\n') c = read();
        }
        while (c >= 0) {
            int k = kind(c);
            if ((k & SPACE) != 0) {
                boolean cr = c == '\r';
                if (cr || c == '\n') {
                    line++;
                    if (eol) {
                        // The next character may not be there yet, so it is looked at later.
                        afterCR = cr;
                        return TT_EOL;
                    }
                }
                c = read();
                if (cr && c == '\n') c = read();
            } else if ((k & DIGIT) != 0) return number(c);
            else if ((k & LETTER) != 0) return word(c);
            else if ((k & QUOTE) != 0) return quoted(c);
            else if (c == '/' && (slashStar || slashSlash)) {
                c = read();
                if (c == '*' && slashStar) c = comment();
                else if (c == '/' && slashSlash || (k & COMMENT) != 0) c = lineEnd();
                else {
                    ahead = c;
                    return '/';
                }
            } else if ((k & COMMENT) != 0) c = lineEnd();
            else return c;
        }
        return TT_EOF;
    }
    private int lineEnd() throws IOException {
        int c;
        do c = read(); while (c >= 0 && c != '\n' && c != '\r');
        return c;
    }
    /** The character after the comment. */
    private int comment() throws IOException {
        for (int before = 0;;) {
            int c = read();
            if (c == '/' && before == '*') return read();
            if (c == '\r' || c == '\n') {
                line++;
                boolean cr = c == '\r';
                c = read();
                if (cr && c == '\n') c = read();
            }
            if (c < 0) return c;
            before = c;
        }
    }
    private int number(int c) throws IOException {
        boolean minus = c == '-', dot = false;
        if (minus) {
            c = read();
            if (c != '.' && (c < '0' || c > '9')) {
                ahead = c;
                return '-';
            }
        }
        double v = 0, scale = 1;
        for (;; c = read()) {
            if (c == '.' && !dot) dot = true;
            else if (c >= '0' && c <= '9') {
                v = v * 10 + (c - '0');
                if (dot) scale *= 10;
            } else break;
        }
        ahead = c;
        nval = (minus ? -v : v) / scale;
        return TT_NUMBER;
    }
    private int word(int c) throws IOException {
        StringBuilder s = new StringBuilder();
        do {
            s.append((char) c);
            c = read();
        } while ((kind(c) & (LETTER | DIGIT)) != 0);
        ahead = c;
        sval = lower ? s.toString().toLowerCase() : s.toString();
        return TT_WORD;
    }
    /** A string ends at its quote, or at the end of the line. */
    private int quoted(int quote) throws IOException {
        StringBuilder s = new StringBuilder();
        int c = read();
        while (c >= 0 && c != quote && c != '\n' && c != '\r') {
            if (c != '\\') {
                s.append((char) c);
                c = read();
                continue;
            }
            c = read();
            if (c < '0' || c > '7') {
                int i = "abfnrtv".indexOf(c);
                s.append(i < 0 ? (char) c : "\7\b\f\n\r\t\13".charAt(i));
                c = read();
                continue;
            }
            // Up to three octal digits that make no more than 377.
            int v = 0, most = c <= '3' ? 3 : 2;
            for (int i = 0; i < most && c >= '0' && c <= '7'; i++, c = read()) v = v * 8 + c - '0';
            s.append((char) v);
        }
        ahead = c == quote ? NONE : c;
        sval = s.toString();
        return quote;
    }

    public void pushBack() { again = ttype != NONE; }
    public int lineno() { return line; }
    @Override public String toString() {
        String t = ttype == TT_EOF ? "EOF" : ttype == TT_EOL ? "EOL" : ttype == TT_WORD ? sval : ttype == TT_NUMBER ? "n=" + nval
            : ttype == NONE ? "NOTHING" : ttype < 256 && (kinds[ttype] & QUOTE) != 0 ? sval : "'" + (char) ttype + "'";
        return "Token[" + t + "], line " + line;
    }
}
