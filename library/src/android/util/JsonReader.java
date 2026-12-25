package android.util;

import azz.Scan;
import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;

/** Reads JSON piece by piece, for data that is too large or too slow to be read at once. */
public final class JsonReader implements Closeable {
    /** What surrounds the next piece: nothing read yet, all read, an array or object where nothing, a name or a value came last. */
    private static final int START = 0, DONE = 1, EMPTY_ARRAY = 2, ARRAY = 3, EMPTY_OBJECT = 4, NAMED = 5, OBJECT = 6, CLOSED = 7;
    /** Bits for the characters 0 to 63 and 64 to 127: what ends a string, what ends something without quotes, and what is not white space. */
    private static final long LOW_DOUBLE = 1L << '"', LOW_SINGLE = 1L << '\'', HIGH_STRING = 1L << '\\' - 64, INK = ~(1L << ' ' | 1L << '\t' | 1L << '\n' | 1L << '\r');
    private static final long LOW_WORD = 1L << '/' | 1L << ';' | 1L << '#' | 1L << '=' | 1L << ':' | 1L << ',' | 1L << ' ' | 1L << '\t' | 1L << '\f' | 1L << '\r' | 1L << '\n', HIGH_WORD = 1L << '\\' - 64 | 1L << '{' - 64 | 1L << '}' - 64 | 1L << '[' - 64 | 1L << ']' - 64;

    private final Reader in;
    private boolean lenient, skipping;
    private char[] b = new char[1024];
    private int pos, end;
    /** Line and column, from 1, of b[0]. */
    private int line = 1, column = 1;
    private int[] around = new int[16];
    private int depth = 1;

    private JsonToken token;
    private String name, value;

    public JsonReader(Reader in) { if (in == null) throw new NullPointerException("in == null"); this.in = in; }
    public void setLenient(boolean lenient) { this.lenient = lenient; }
    public boolean isLenient() { return lenient; }

    // ---- what apps ask for ----

    public void beginArray() throws IOException { expect(JsonToken.BEGIN_ARRAY); }
    public void endArray() throws IOException { expect(JsonToken.END_ARRAY); }
    public void beginObject() throws IOException { expect(JsonToken.BEGIN_OBJECT); }
    public void endObject() throws IOException { expect(JsonToken.END_OBJECT); }
    private void expect(JsonToken t) throws IOException { peek(); if (token != t) throw wrong(t.toString()); advance(); }
    private IllegalStateException wrong(String wanted) { return new IllegalStateException("Expected " + wanted + " but was " + token); }
    public boolean hasNext() throws IOException { peek(); return token != JsonToken.END_OBJECT && token != JsonToken.END_ARRAY; }

    public JsonToken peek() throws IOException {
        if (token != null) return token;
        switch (around[depth - 1]) {
            case START:
                around[depth - 1] = DONE;
                JsonToken first = next();
                if (!lenient && token != JsonToken.BEGIN_ARRAY && token != JsonToken.BEGIN_OBJECT) throw new IOException("Expected JSON document to start with '[' or '{' but was " + token);
                return first;
            case EMPTY_ARRAY: return element(true);
            case ARRAY: return element(false);
            case EMPTY_OBJECT: return member(true);
            case NAMED: return named();
            case OBJECT: return member(false);
            case DONE:
                int c = ink();
                if (c < 0) return token = JsonToken.END_DOCUMENT;
                pos--;
                if (!lenient) throw bad("Expected EOF");
                return next();
            default: throw new IllegalStateException("JsonReader is closed");
        }
    }
    private JsonToken advance() throws IOException {
        peek();
        JsonToken t = token;
        token = null; value = name = null;
        return t;
    }
    public String nextName() throws IOException { peek(); if (token != JsonToken.NAME) throw new IllegalStateException("Expected a name but was " + peek()); String s = name; advance(); return s; }
    public String nextString() throws IOException { peek(); if (token != JsonToken.STRING && token != JsonToken.NUMBER) throw new IllegalStateException("Expected a string but was " + peek()); String s = value; advance(); return s; }
    public boolean nextBoolean() throws IOException { peek(); if (token != JsonToken.BOOLEAN) throw new IllegalStateException("Expected a boolean but was " + token); boolean v = value.equalsIgnoreCase("true"); advance(); return v; }
    public void nextNull() throws IOException { peek(); if (token != JsonToken.NULL) throw new IllegalStateException("Expected null but was " + token); advance(); }
    public double nextDouble() throws IOException { peek(); if (token != JsonToken.STRING && token != JsonToken.NUMBER) throw new IllegalStateException("Expected a double but was " + token); double v = Double.parseDouble(value); advance(); return v; }
    public long nextLong() throws IOException {
        peek();
        if (token != JsonToken.STRING && token != JsonToken.NUMBER) throw new IllegalStateException("Expected a long but was " + token);
        long v;
        try { v = Long.parseLong(value); } catch (NumberFormatException e) { double d = Double.parseDouble(value); v = (long) d; if (v != d) throw new NumberFormatException(value); }
        advance();
        return v;
    }
    public int nextInt() throws IOException {
        peek();
        if (token != JsonToken.STRING && token != JsonToken.NUMBER) throw new IllegalStateException("Expected an int but was " + token);
        int v;
        try { v = Integer.parseInt(value); } catch (NumberFormatException e) { double d = Double.parseDouble(value); v = (int) d; if (v != d) throw new NumberFormatException(value); }
        advance();
        return v;
    }
    @Override public void close() throws IOException { value = name = null; token = null; around[0] = CLOSED; depth = 1; in.close(); }
    /** Go over the next value with all that is in it. */
    public void skipValue() throws IOException {
        skipping = true;
        try {
            if (!hasNext() || peek() == JsonToken.END_DOCUMENT) throw new IllegalStateException("No element left to skip");
            int count = 0;
            do {
                JsonToken t = advance();
                if (t == JsonToken.BEGIN_ARRAY || t == JsonToken.BEGIN_OBJECT) count++; else if (t == JsonToken.END_ARRAY || t == JsonToken.END_OBJECT) count--;
            } while (count != 0);
        } finally { skipping = false; }
    }
    @Override public String toString() { return getClass().getSimpleName() + " near " + near(); }

    // ---- structure ----

    private void push(int what) { if (depth == around.length) around = Arrays.copyOf(around, depth * 2); around[depth++] = what; }
    private JsonToken element(boolean first) throws IOException {
        if (first) around[depth - 1] = ARRAY;
        else switch (solid()) {
            case ']': depth--; return token = JsonToken.END_ARRAY;
            case ';': lax(); break;
            case ',': break;
            default: throw bad("Unterminated array");
        }
        switch (solid()) {
            case ']': if (first) { depth--; return token = JsonToken.END_ARRAY; } // falls through
            case ';': case ',':
                // Two separators with nothing between them.
                lax();
                pos--;
                value = "null";
                return token = JsonToken.NULL;
            default: pos--; return next();
        }
    }
    private JsonToken member(boolean first) throws IOException {
        if (first) { if (solid() == '}') { depth--; return token = JsonToken.END_OBJECT; } pos--; }
        else switch (solid()) {
            case '}': depth--; return token = JsonToken.END_OBJECT;
            case ';': case ',': break;
            default: throw bad("Unterminated object");
        }
        int c = solid();
        if (c == '\'') lax();
        if (c == '\'' || c == '"') name = quoted((char) c); else { lax(); pos--; name = word(); if (name.isEmpty()) throw bad("Expected name"); }
        around[depth - 1] = NAMED;
        return token = JsonToken.NAME;
    }
    private JsonToken named() throws IOException {
        switch (solid()) {
            case ':': break;
            case '=': lax(); if ((pos < end || fill(1)) && b[pos] == '>') pos++; break;
            default: throw bad("Expected ':'");
        }
        around[depth - 1] = OBJECT;
        return next();
    }
    private JsonToken next() throws IOException {
        int c = solid();
        switch (c) {
            case '{': push(EMPTY_OBJECT); return token = JsonToken.BEGIN_OBJECT;
            case '[': push(EMPTY_ARRAY); return token = JsonToken.BEGIN_ARRAY;
            case '\'': lax(); // falls through
            case '"': value = quoted((char) c); return token = JsonToken.STRING;
            default: pos--;
        }
        value = word();
        if (value.isEmpty()) throw bad("Expected literal value");
        token = kind(value);
        if (token == JsonToken.STRING) lax();
        return token;
    }

    // ---- characters ----

    private void lax() throws IOException { if (!lenient) throw bad("Use JsonReader.setLenient(true) to accept malformed JSON"); }
    /** At least so many characters behind pos, or false at the end. */
    private boolean fill(int least) throws IOException {
        long at = Scan.lines(b, 0, pos);
        if (at >>> 32 > 0) { line += (int) (at >>> 32); column = (int) at + 1; } else column += pos;
        end -= pos;
        System.arraycopy(b, pos, b, 0, end);
        pos = 0;
        if (least > b.length) b = Arrays.copyOf(b, Math.max(least, b.length * 2));
        while (end < least) {
            int n = in.read(b, end, b.length - end);
            if (n < 0) return false;
            // A mark at the beginning is no part of the text.
            if (line == 1 && column == 1 && end == 0 && n > 0 && b[0] == '\ufeff') { pos++; column--; least++; }
            end += n;
        }
        return true;
    }
    private int solid() throws IOException { int c = ink(); if (c < 0) throw new EOFException("End of input"); return c; }
    /** The next character that is not white space or in a comment, or -1. */
    private int ink() throws IOException {
        for (;;) {
            pos = Scan.find(b, pos, end, INK, -1, true);
            if (pos == end) { if (!fill(1)) return -1; continue; }
            int c = b[pos++];
            if (c == '/') {
                if (pos == end && !fill(1)) return c;
                lax();
                if (b[pos] == '*') { pos++; if (!over("*/")) throw bad("Unterminated comment"); } else if (b[pos] == '/') { pos++; line(); } else return c;
            } else if (c == '#') { lax(); line(); } else return c;
        }
    }
    private boolean over(String s) throws IOException {
        for (; pos + s.length() <= end || fill(s.length()); pos++) if (Scan.starts(b, pos, end, s)) { pos += s.length(); return true; }
        return false;
    }
    private void line() throws IOException { while (pos < end || fill(1)) { char c = b[pos++]; if (c == '\r' || c == '\n') break; } }

    /** The rest of a string. Null if nobody wants to know it. */
    private String quoted(char quote) throws IOException {
        StringBuilder s = null;
        for (;;) {
            int to = Scan.find(b, pos, end, quote == '"' ? LOW_DOUBLE : LOW_SINGLE, HIGH_STRING, false);
            if (to < end && b[to] == quote && s == null) { String r = skipping ? "skipped!" : Scan.text(b, pos, to); pos = to + 1; return r; }
            if (s == null) s = new StringBuilder(Math.max(16, (to - pos) * 2));
            s.append(b, pos, to - pos);
            pos = to;
            if (to == end) { if (!fill(1)) throw bad("Unterminated string"); continue; }
            pos++;
            if (b[to] == quote) return s.toString();
            s.append(escape());
        }
    }
    private char escape() throws IOException {
        if (pos == end && !fill(1)) throw bad("Unterminated escape sequence");
        char c = b[pos++];
        switch (c) {
            case 'u':
                if (pos + 4 > end && !fill(4)) throw bad("Unterminated escape sequence");
                int v = 0;
                for (int i = pos; i < pos + 4; i++) { int d = b[i] < 128 ? Character.digit(b[i], 16) : -1; if (d < 0) throw new NumberFormatException("\\u" + new String(b, pos, 4)); v = v << 4 | d; }
                pos += 4;
                return (char) v;
            case 't': return '\t';
            case 'b': return '\b';
            case 'n': return '\n';
            case 'r': return '\r';
            case 'f': return '\f';
            default: return c;
        }
    }
    /** Something without quotes, up to the next character that means something. */
    private String word() throws IOException {
        StringBuilder s = null;
        for (;;) {
            int to = Scan.find(b, pos, end, LOW_WORD, HIGH_WORD, false);
            if (to < end) {
                char c = b[to];
                if (c == '/' || c == '\\' || c == ';' || c == '#' || c == '=') lax();
                String r = Scan.text(b, pos, to);
                pos = to;
                return s == null ? r : s.append(r).toString();
            }
            if (s == null) s = new StringBuilder();
            s.append(b, pos, end - pos);
            pos = end;
            if (!fill(1)) return s.toString();
        }
    }
    private static JsonToken kind(String s) {
        if (s.equalsIgnoreCase("null")) return JsonToken.NULL;
        if (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("false")) return JsonToken.BOOLEAN;
        // A number as JSON has it: an integer without a leading zero, a fraction, an exponent.
        int i = 0, n = s.length(), from;
        if (i < n && s.charAt(i) == '-') i++;
        from = i;
        i = digits(s, i);
        if (i == from || s.charAt(from) == '0' && i > from + 1) return JsonToken.STRING;
        if (i < n && s.charAt(i) == '.') i = digits(s, i + 1);
        if (i < n && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
            i++;
            if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
            from = i;
            i = digits(s, i);
            if (i == from) return JsonToken.STRING;
        }
        return i == n ? JsonToken.NUMBER : JsonToken.STRING;
    }
    private static int digits(String s, int i) { while (i < s.length() && s.charAt(i) >= '0' && s.charAt(i) <= '9') i++; return i; }

    private IOException bad(String message) {
        long at = Scan.lines(b, 0, pos);
        int row = line + (int) (at >>> 32), col = at >>> 32 > 0 ? (int) at + 1 : column + pos;
        return new MalformedJsonException(message + " at line " + row + " column " + col);
    }
    private CharSequence near() { int from = Math.max(0, pos - 20); return new String(b, from, pos - from) + new String(b, pos, Math.min(20, end - pos)); }
}
