package azz.xml;

import azz.Scan;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.ext.DeclHandler;
import org.xml.sax.ext.LexicalHandler;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/**
 * Reads XML piece by piece. By itself it is Android's pull parser; SaxReader and TreeBuilder take its tokens with `strict`, and then it refuses all that the
 * specification calls not well formed. Without `strict` it lets pass what Android's parser lets pass: characters that XML does not have, an attribute that
 * is there twice or without a space in front of it, and a text without any element.
 */
public class PullParser implements XmlPullParser, Closeable {
    /** One more token, for insiders: the end of an entity's text. */
    static final int ENTITY_END = 11;
    /** Deeper than this nobody nests elements, but somebody may want to use up the memory. */
    private static final int DEPTH = 100_000;
    static final String XML = "http://www.w3.org/XML/1998/namespace", XMLNS = "http://www.w3.org/2000/xmlns/";
    private static final String RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed", PROPERTY = "http://xmlpull.org/v1/doc/properties.html#";

    static long low(String s) { long m = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) < 64) m |= 1L << s.charAt(i); return m; }
    static long high(String s) { long m = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 64) m |= 1L << s.charAt(i) - 64; return m; }
    private static final String NAME = "-.0123456789:ABCDEFGHIJKLMNOPQRSTUVWXYZ_abcdefghijklmnopqrstuvwxyz";
    /** Sets for Scan.find: what ends a name, a text, a value, white space. */
    static final long NAME_LO = ~low(NAME), NAME_HI = ~high(NAME), TEXT_LO = low("<&"), TEXT_HI = high("]"), INK = ~low(" \t\n\r");
    private static final long DOUBLE = low("\"<&\t\n\r"), SINGLE = low("'<&\t\n\r"), BARE = low(" >&\t\n\r");

    /** Kinds of mistakes, in the words that Android's SAX has for them. */
    static final String[] KINDS = { "not well-formed (invalid token)", "no element found", "unclosed token", "mismatched tag", "duplicate attribute", "junk after document element", "undefined entity",
        "recursive entity reference", "asynchronous entity", "reference to invalid character number", "reference to binary entity", "reference to external entity in attribute", "unclosed CDATA section",
        "unbound prefix", "limit on input amplification factor (from DTD and entities) breached", "XML or text declaration not at start of entity", "unknown encoding", "reserved prefix (xml) must not be undeclared or bound to another namespace name", "nested too deeply" };
    static final int TOKEN = 0, NO_ELEMENT = 1, UNCLOSED = 2, MISMATCH = 3, DUPLICATE = 4, JUNK = 5, UNDEFINED = 6, RECURSIVE = 7, ASYNC = 8, BAD_CHAR = 9, BINARY = 10, EXTERNAL = 11, CDATA = 12, UNBOUND = 13, TOO_MUCH = 14, MISPLACED = 15, ENCODING = 16, RESERVED = 17, TOO_DEEP = 18;
    /** The kind of the mistake that was thrown last. */
    int kind;

    /** An entity whose text is being read, and what is to be read afterwards. */
    static final class Frame {
        final Frame below; final Dtd.Entity entity; final char[] b; final int pos, end, depth;
        Frame(PullParser p, Dtd.Entity e) { below = p.frame; entity = e; b = p.b; pos = p.pos; end = p.end; depth = p.depth; }
    }

    boolean strict, namespaces, relaxed, docdecl;
    /** Declarations of namespaces stay in the list of attributes. */
    boolean keepDeclarations;

    /** What is read next: b[pos .. end), and then what `in` gives. */
    char[] b = new char[8192];
    int pos, end;
    Reader in;
    Frame frame;
    /** A \r was the last character, so that a \n at the start of the next piece belongs to it. A character that XML does not have stands at `end`. */
    private boolean cr, bad;
    /** Bytes that are not text in the encoding are a mistake; see Input. */
    boolean exact;
    /** The first half of a character whose second half did not come yet. */
    private char half;
    /** Characters read so far, and what the texts of entities have cost. */
    private long read, spent;
    /** Line and column of b[seen], from 0. */
    private int line, column, seen;
    /** What came by while a DOCTYPE is read, if its text is wanted; from `kept` on it still stands in b. */
    StringBuilder keep;
    private int kept;

    private Object source, location;
    String encoding, version, declared;
    Boolean standalone;
    Dtd dtd;
    private HashMap<String, String> defined;

    int type, depth;
    private boolean started, ended;
    /** There has been an element. */
    boolean rooted;
    private boolean empty, unresolved;
    String text, name, prefix, namespace;
    /** The mistake that relaxed parsing goes over; nextToken() tells it as a comment. */
    private String note;
    /** Of each open element its full name, prefix, local name and namespace. */
    private String[] stack = new String[32];
    /** Of each attribute its namespace, prefix, name, value, full name and type; those from `given` on are defaults. */
    String[] att = new String[48];
    int attributes = -1, given;
    /** Prefix, namespace and what the prefix was before, for each declaration; and how many there are at each depth. */
    private String[] ns = new String[12];
    private int[] nsCount = new int[8];
    private final HashMap<String, String> bound = new HashMap<>();
    /** Names that were read before, with their parts, so that they need not be taken apart and checked again. */
    private final String[] names = new String[512], prefixes = new String[512], locals = new String[512];
    private int learned;
    private boolean replaced;

    // ---- input ----

    @Override public void setInput(Reader reader) throws XmlPullParserException {
        in = reader; source = reader; frame = null; keep = null; dtd = null; defined = null;
        pos = end = seen = line = column = 0;
        read = spent = 0;
        cr = bad = started = ended = rooted = empty = unresolved = false;
        half = 0;
        type = START_DOCUMENT; depth = 0; attributes = -1;
        text = name = prefix = namespace = note = encoding = version = declared = null;
        standalone = null;
        nsCount[0] = 0;
        bound.clear();
    }
    @Override public void setInput(InputStream inputStream, String inputEncoding) throws XmlPullParserException {
        if (inputStream == null) throw new IllegalArgumentException("is == null");
        setInput((Reader) null);
        try {
            Input i = new Input(inputStream, inputEncoding, exact);
            setInput(i.reader);
            encoding = i.encoding;
        } catch (IOException e) { kind = ENCODING; throw new XmlPullParserException("Invalid stream or encoding: " + e, this, e); }
    }
    @Override public String getInputEncoding() { return encoding; }
    @Override public void close() throws IOException { if (source instanceof Closeable) ((Closeable) source).close(); }

    /** Reads more behind what is there. What stands in front of pos may go; pos moves with its character. False at the end of the input or of an entity's text. */
    final boolean fill() throws IOException, XmlPullParserException {
        if (frame != null) return false;
        if (bad) throw error(TOKEN, "An invalid XML character (Unicode: 0x" + Integer.toHexString(b[end]) + ") was found");
        if (in == null) return false;
        if (pos == end || pos > b.length >> 1) {
            if (keep != null) { keep.append(b, kept, pos - kept); kept = 0; }
            if (seen < pos) count();
            System.arraycopy(b, pos, b, 0, end - pos);
            seen -= pos; end -= pos; pos = 0;
        }
        if (end + 1 >= b.length) b = Arrays.copyOf(b, end * 2);
        for (;;) {
            int from = end, to = end;
            if (half != 0) b[to++] = half;
            int n = in.read(b, to, b.length - to);
            if (n > 0) { read += n; to += n; half = 0; } else if (n < 0) { in = null; half = 0; if (to == from) return false; } else continue;
            if (cr && b[from] == '\n') { to--; System.arraycopy(b, from + 1, b, from, to - from); }
            cr = false;
            if (in != null && to > from && Character.isHighSurrogate(b[to - 1])) half = b[--to];
            if (to == from) continue;
            cr = b[to - 1] == '\r';
            to = Scan.settle(b, from, to, strict);
            if (to < 0) { bad = true; to = ~to; }
            end = to;
            if (end > from) return true;
            return fill();
        }
    }
    /** Brings line and column up to pos. */
    private void count() {
        long n = Scan.lines(b, seen, pos);
        if (n >> 32 > 0) { line += n >> 32; column = (int) n; } else column += (int) n;
        seen = pos;
    }
    @Override public int getLineNumber() { place(); return line + 1; }
    @Override public int getColumnNumber() { place(); return column + 1; }
    /** Within an entity the place is that of the reference to it. */
    private void place() {
        if (frame == null) { if (seen < pos) count(); return; }
        Frame f = frame;
        while (f.below != null) f = f.below;
        char[] b0 = b; int pos0 = pos;
        b = f.b; pos = f.pos;
        if (seen < pos) count();
        b = b0; pos = pos0;
    }

    /** The character n places behind pos; -1 at the end. */
    final int at(int n) throws IOException, XmlPullParserException { while (pos + n >= end) if (!fill()) return -1; return b[pos + n]; }
    /** The character at pos, which has to be there. */
    final char need() throws IOException, XmlPullParserException { if (pos == end && !fill()) throw eof(); return b[pos]; }
    /** Goes over white space, and gives the character behind it. */
    final char skip() throws IOException, XmlPullParserException {
        do pos = Scan.find(b, pos, end, INK, -1L, true); while (pos == end && fill());
        return need();
    }
    final boolean isSpace(int c) { return c == ' ' || c == '\n' || c == '\t' || c == '\r'; }
    /** The number of characters from pos on that are not in the set; of the first n that is known. */
    final int run(int n, long lo, long hi) throws IOException, XmlPullParserException {
        for (;;) {
            n = Scan.find(b, pos + n, end, lo, hi, false) - pos;
            if (pos + n < end || !fill()) return n;
        }
    }
    final void expect(char c) throws IOException, XmlPullParserException {
        int is = at(0);
        if (is == c) { pos++; return; }
        if (is < 0) { mistake(UNCLOSED, "Unexpected EOF"); return; }
        mistake(TOKEN, "expected: '" + c + "' actual: '" + (char) is + "'");
    }
    final void expect(String s) throws IOException, XmlPullParserException { for (int i = 0; i < s.length(); i++) if (at(i) != s.charAt(i)) throw at(i) < 0 ? eof() : error(TOKEN, "expected: \"" + s + "\""); pos += s.length(); }
    /** The number of characters from pos + n to the next `close`; pos stays. */
    private int until(int n, String close) throws IOException, XmlPullParserException {
        int length = close.length();
        long lo = low(close.substring(0, 1)), hi = high(close.substring(0, 1));
        for (;; n++) {
            n = run(n, lo, hi);
            int i = 0;
            while (i < length && at(n + i) == close.charAt(i)) i++;
            if (i == length) return n;
            if (at(n) < 0) return -1;
        }
    }

    final XmlPullParserException error(String message) { return new XmlPullParserException(message, this, null); }
    final XmlPullParserException error(int kind, String message) { this.kind = kind; return error(message); }
    final XmlPullParserException eof() { return error(frame != null ? ASYNC : UNCLOSED, "Unexpected EOF"); }
    /** A mistake that relaxed parsing goes over. */
    final void mistake(int kind, String message) throws XmlPullParserException { if (!relaxed) throw error(kind, message); if (note == null) note = "Error: " + message; }

    // ---- names ----

    /** Letters outside of ASCII as the fifth edition of XML 1.0 has them. */
    static boolean letter(int c) {
        return c >= 0xc0 && c <= 0x2ff && c != 0xd7 && c != 0xf7 || c >= 0x370 && c <= 0x1fff && c != 0x37e || c == 0x200c || c == 0x200d || c >= 0x2070 && c <= 0x218f || c >= 0x2c00 && c <= 0x2fef
            || c >= 0x3001 && c <= 0xd7ff || c >= 0xf900 && c <= 0xfdcf || c >= 0xfdf0 && c <= 0xfffd || c >= 0x10000 && c <= 0xeffff;
    }
    static boolean starts(int c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == ':' || letter(c); }
    static boolean continues(int c) { return starts(c) || c >= '0' && c <= '9' || c == '-' || c == '.' || c == 0xb7 || c >= 0x300 && c <= 0x36f || c == 0x203f || c == 0x2040; }
    /** Whether s is a name; an Nmtoken may start with any of its characters. */
    static boolean isName(String s, boolean token) {
        if (s.isEmpty()) return false;
        for (int i = 0, c; i < s.length(); i += Character.charCount(c)) { c = s.codePointAt(i); if (i == 0 && !token ? !starts(c) : !continues(c)) return false; }
        return true;
    }
    /** The length of the name at pos. */
    private int length() throws IOException, XmlPullParserException {
        int n = Scan.find(b, pos, end, NAME_LO, NAME_HI, false) - pos;
        if (pos + n == end) n = run(n, NAME_LO, NAME_HI);
        if (n == 0) throw at(0) < 0 ? eof() : error(TOKEN, "name expected");
        return n;
    }
    /** Reads a name and gives its slot in the table. */
    private int name() throws IOException, XmlPullParserException {
        int n = length(), k = Scan.name(b, pos, pos + n, names);
        if (k < 0) learn(k = ~k);
        pos += n;
        return k;
    }
    private void learn(int k) throws XmlPullParserException {
        String s = names[k];
        if (locals[k] != null || prefixes[k] != null) { replaced = true; prefixes[k] = locals[k] = null; }
        if (!isName(s, false) && !relaxed) { names[k] = null; throw error(TOKEN, "name expected"); }
        int colon = s.indexOf(':');
        String l = s.substring(colon + 1);
        // Without a local name it cannot be used where namespaces count.
        if (colon == 0 || l.isEmpty() || strict && colon > 0 && (l.indexOf(':') >= 0 || !isName(l, false))) l = null;
        // The string pool never forgets, so it gets only as many names as an honest document has.
        boolean pool = ++learned < 5000;
        if (pool) names[k] = s.intern();
        if (l != null) locals[k] = pool ? l.intern() : l;
        if (colon >= 0) prefixes[k] = pool ? s.substring(0, colon).intern() : s.substring(0, colon);
    }
    /** Reads a name where namespaces do not matter, or an Nmtoken. */
    final String word(boolean token) throws IOException, XmlPullParserException {
        if (!token) return names[name()];
        int n = length();
        String s = Scan.text(b, pos, pos + n);
        if (!isName(s, true)) throw error(TOKEN, "name expected");
        pos += n;
        return s;
    }
    /** Reads a name of the DTD that cannot have a colon if there are namespaces. */
    final String plain() throws IOException, XmlPullParserException {
        String s = word(false);
        if (strict && namespaces && s.indexOf(':') >= 0) throw error(TOKEN, "A colon is not allowed in the name '" + s + "' when namespaces are enabled.");
        return s;
    }

    // ---- tokens ----

    /** The type of what comes next, which is not read yet. */
    final int peek() throws IOException, XmlPullParserException {
        if (pos == end && !fill()) return frame != null ? ENTITY_END : END_DOCUMENT;
        char c = b[pos];
        if (c == '&') return ENTITY_REF;
        if (c != '<') return TEXT;
        int d = at(1);
        switch (d) {
            case '/': return END_TAG;
            case '?': return PROCESSING_INSTRUCTION;
            case '!': switch (at(2)) {
                case '-': return COMMENT;
                case '[': return CDSECT;
                case 'D': return DOCDECL;
                default: if (relaxed) return TEXT; throw error(TOKEN, "Unexpected <!");
            }
            case -1: if (relaxed) return TEXT; throw error(UNCLOSED, "Dangling <");
            default: return relaxed && !continues(d) && !Character.isSurrogate((char) d) ? TEXT : START_TAG;
        }
    }
    /** Whether a token of this type can stand here. */
    final void check(int t) throws XmlPullParserException {
        if (t == START_TAG) { if (depth == 0 && rooted && !relaxed) throw error(JUNK, "Unexpected token"); }
        else if (t == DOCDECL) { if (depth > 0 || rooted || dtd != null) mistake(TOKEN, "Unexpected token"); }
        else if (t == CDSECT || t == ENTITY_REF) { if (depth == 0) mistake(rooted ? JUNK : TOKEN, "Unexpected token"); }
        else if (t == END_DOCUMENT && (depth > 0 || strict && !rooted) && !ended) { ended = true; mistake(NO_ELEMENT, "Unexpected EOF"); }
    }

    /** A few lines can be made to stand for gigabytes. */
    private void spend(int n) throws XmlPullParserException {
        spent += n;
        if (spent > 8_000_000 + 10 * read) throw error(TOO_MUCH, "Too much text from entities");
    }
    /** Starts to read the text of an entity. */
    final void enter(Dtd.Entity e) throws XmlPullParserException {
        if (e.open) throw error(RECURSIVE, "recursive entity reference: " + e.name);
        spend(e.text.length + 64);
        frame = new Frame(this, e);
        e.open = true;
        b = e.text; pos = 0; end = b.length;
    }
    /** Goes back to where the reference to the entity was. */
    final void leave() throws XmlPullParserException {
        if (depth != frame.depth && !relaxed) throw error(ASYNC, "The entity " + frame.entity.name + " ends within an element");
        drop();
    }
    private void drop() { Frame f = frame; f.entity.open = false; frame = f.below; b = f.b; pos = f.pos; end = f.end; }
    /** After a mistake the next call must not find the same one again: some apps just go on. */
    private void recover(long was) { keep = null; if (frame == null && read - (end - pos) == was && pos < end) pos++; while (frame != null) drop(); }

    /** The length of the text at pos, up to < or & or the end of the input. With `some` it can be a piece of a long text. */
    final int text(boolean some) throws IOException, XmlPullParserException {
        int n = relaxed && (b[pos] == '<' || b[pos] == '&') ? 1 : 0;
        for (;; n++) {
            do n = Scan.find(b, pos + n, end, TEXT_LO, TEXT_HI, false) - pos; while (pos + n == end && !(some && n > 4000) && fill());
            if (pos + n == end || b[pos + n] != ']') return n;
            if (at(n + 1) == ']' && at(n + 2) == '>') { pos += n; mistake(TOKEN, "Illegal: \"]]>\" outside CDATA section"); pos -= n; }
        }
    }
    private static boolean valid(int c) { return c >= ' ' && c < 0xd800 || c == '\t' || c == '\n' || c == '\r' || c >= 0xe000 && c <= 0xfffd || c >= 0x10000 && c <= 0x10ffff; }
    /**
     * Reads a reference. For a character it gives that; the text of an entity is read next, or given if no declarations are wanted. Null if nothing is
     * known of it. `name` is set.
     */
    final String reference(boolean attribute) throws IOException, XmlPullParserException {
        unresolved = false;
        if (at(1) == '#') {
            int radix = at(2) == 'x' ? 16 : 10, i = radix == 16 ? 3 : 2, first = i, v = 0;
            for (int d; (d = Character.digit((char) at(i), radix)) >= 0 && at(i) < 128; i++) if (v < 0x110000) v = v * radix + d;
            if (at(i) != ';' || i == first) { if (relaxed) return amp(); throw at(i) < 0 ? eof() : error(TOKEN, i == first || at(i) > ' ' ? "Invalid character reference: &" + Scan.text(b, pos + 1, pos + i) : "unterminated entity ref"); }
            name = Scan.text(b, pos + 1, pos + i);
            if (v > 0x10ffff || strict && !valid(v)) throw error(BAD_CHAR, "Invalid character reference: &" + name);
            pos += i + 1;
            return v < 0x10000 ? String.valueOf((char) v) : new String(Character.toChars(v));
        }
        pos++;
        int n = run(0, NAME_LO, NAME_HI), c = at(n);
        if (c != ';' || n == 0) {
            pos--;
            if (relaxed) return amp();
            pos += n + 1;
            throw c < 0 ? eof() : error(TOKEN, n == 0 ? "Entity reference name expected" : "unterminated entity ref");
        }
        name = plain();
        pos++;
        switch (name) { case "lt": return "<"; case "gt": return ">"; case "amp": return "&"; case "quot": return "\""; case "apos": return "'"; default: }
        String s = defined == null ? null : defined.get(name);
        if (s != null) return s;
        Dtd.Entity e = dtd == null || !docdecl ? null : dtd.general.get(name);
        if (e == null) {
            // It may be declared where we do not look; then nobody can say that it is a mistake.
            if (dtd != null && (strict ? dtd.unread && !Boolean.TRUE.equals(standalone) : dtd.systemId != null)) { if (attribute || !strict) return ""; } else if (strict) throw error(UNDEFINED, "unresolved: &" + name + ";");
            unresolved = true;
            return null;
        }
        if (e.notation != null) throw error(BINARY, "reference to unparsed entity: " + name);
        if (e.text == null) { if (attribute) throw error(EXTERNAL, "reference to external entity in attribute: " + name); if (!strict) return ""; unresolved = true; return null; }
        enter(e);
        return "";
    }
    /** Relaxed: this & does not start a reference. */
    private String amp() { pos++; name = null; return "&"; }

    /** Reads what stands between quotes, with its references resolved and its white space as XML wants it. The first quote is read already. */
    final String quoted(char q) throws IOException, XmlPullParserException {
        int i = Scan.find(b, pos, end, q == '"' ? DOUBLE : q == '\'' ? SINGLE : BARE, 0, false);
        if (i < end && b[i] == q) { String s = Scan.text(b, pos, i); pos = i + 1; return s; }
        StringBuilder s = new StringBuilder();
        Frame outer = frame;
        String was = name;
        long set = q == '"' ? DOUBLE : q == '\'' ? SINGLE : BARE;
        for (;;) {
            if (pos == end && !fill()) {
                if (frame == outer) { if (!relaxed) throw eof(); break; }
                leave();
                continue;
            }
            int n = run(0, set, 0);
            if (n > 0) { s.append(Scan.text(b, pos, pos + n)); pos += n; continue; }
            char c = b[pos];
            if (q == ' ' ? isSpace(c) || c == '>' : c == q && frame == outer) { if (q != ' ') pos++; break; }
            if (c == '&') {
                String r = reference(true);
                if (unresolved) { if (!relaxed) throw error(UNDEFINED, "unresolved: &" + name + ";"); r = "&" + name + ";"; }
                s.append(r);
                continue;
            }
            if (c == '<') mistake(TOKEN, "Illegal: \"<\" inside attribute value");
            s.append(isSpace(c) ? ' ' : c);
            pos++;
        }
        name = was;
        return s.toString();
    }

    private void startTag() throws IOException, XmlPullParserException {
        pos++;
        attributes = given = 0;
        empty = false;
        name = prefix = null;
        namespace = NO_NAMESPACE;
        replaced = false;
        int k = name(), special = 0;
        String full = names[k], pre = null, local = full;
        if (namespaces) { pre = prefixes[k]; local = locals[k]; if (local == null) throw error(TOKEN, "illegal tag name: " + full); }
        name = local;
        for (int i = 0;; i += 6) {
            boolean space = false;
            char c = pos < end ? b[pos] : relaxed && at(0) < 0 ? '>' : need();
            if (c <= ' ' && isSpace(c)) { space = true; c = ++pos < end && b[pos] > ' ' ? b[pos] : relaxed && blank() ? '>' : skip(); }
            if (c == '>') { if (pos < end) pos++; break; }
            if (c == '/') {
                pos++;
                if (!strict && isSpace(at(0))) skip();
                if (relaxed && at(0) != '>') { i -= 6; continue; }
                expect('>');
                empty = true;
                break;
            }
            if (!space && strict) throw error(TOKEN, "white space is missing in front of an attribute");
            if (relaxed && !continues(c) && !Character.isSurrogate(c)) { mistake(TOKEN, "name expected"); pos++; i -= 6; continue; }
            int a = name();
            String s = names[a], q = namespaces ? prefixes[a] : null;
            if (q != null && locals[a] == null) throw error(TOKEN, "illegal attribute name: " + s);
            put(q, q == null ? s : locals[a], null, s, null);
            if (q != null || s.length() == 5 && s.equals("xmlns")) special++;
            if (relaxed && (at(0) < 0 || blank())) { att[i + 3] = s; continue; }
            c = pos < end ? b[pos] : need();
            if (c <= ' ') c = skip();
            if (c != '=') { mistake(TOKEN, "Attr.value missing f. " + s); att[i + 3] = s; continue; }
            pos++;
            c = pos < end ? b[pos] : relaxed && at(0) < 0 ? ' ' : need();
            if (c <= ' ' && at(0) >= 0) c = relaxed && blank() ? ' ' : skip();
            if (c == '"' || c == '\'') pos++;
            else if (relaxed) c = ' ';
            else throw error(TOKEN, "attr value delimiter missing!");
            att[i + 3] = quoted(c);
        }
        given = attributes;
        if (dtd != null && dtd.attributes != null && docdecl) { dtd.complete(this, full); special += attributes - given; }
        if (strict && given > 1) twice(4);
        if (depth == DEPTH) throw error(TOO_DEEP, "Elements are nested too deeply");
        rooted = true;
        depth++;
        if (depth >= nsCount.length) nsCount = Arrays.copyOf(nsCount, depth * 2);
        nsCount[depth] = nsCount[depth - 1];
        if (special > 0 && namespaces) bind();
        if (namespaces) {
            prefix = pre;
            namespace = bound.get(pre == null ? "" : pre);
            if (pre != null && namespace == null) {
                if (pre.equals("xml")) namespace = XML; else if (pre.equals("xmlns") && strict) throw error(UNBOUND, "Element \"" + full + "\" cannot have \"xmlns\" as its prefix."); else mistake(UNBOUND, "undefined prefix: " + pre);
            }
            if (namespace == null) namespace = NO_NAMESPACE;
        }
        int e = (depth - 1) * 4;
        if (e == stack.length) stack = Arrays.copyOf(stack, e * 2);
        stack[e] = full; stack[e + 1] = pre; stack[e + 2] = local; stack[e + 3] = namespace;
    }
    private void put(String prefix, String local, String value, String full, String type) {
        int i = attributes++ * 6;
        if (i == att.length) att = Arrays.copyOf(att, i * 2);
        att[i] = NO_NAMESPACE; att[i + 1] = prefix; att[i + 2] = local; att[i + 3] = value; att[i + 4] = full; att[i + 5] = type;
    }
    /** One more attribute, which the DTD has a default for. */
    final void add(String name, String value, String type) throws XmlPullParserException {
        // They cost memory without being written in the document, like entities.
        spend(name.length() + value.length() + 16);
        int colon = namespaces ? name.indexOf(':') : -1;
        put(colon < 0 ? null : name.substring(0, colon), name.substring(colon + 1), value, name, type);
    }
    /** Relaxed: whether there is only white space left. */
    private boolean blank() throws IOException, XmlPullParserException { while (isSpace(at(0))) pos++; return at(0) < 0; }

    /** Refuses an attribute that is there twice: by its full name (what = 4), or by its local name and namespace (2). */
    private void twice(int what) throws XmlPullParserException {
        int n = attributes * 6;
        // Names out of the table are the same object, if none was replaced.
        if (n <= 48 && !replaced) {
            for (int i = 6; i < n; i += 6) for (int j = 0; j < i; j += 6)
                if (what == 4 ? att[i + 4] == att[j + 4] : att[i + 2].equals(att[j + 2]) && att[i].equals(att[j]) && !att[i].isEmpty()) throw error(DUPLICATE, "duplicate attribute: " + att[i + 4]);
            return;
        }
        HashSet<String> there = new HashSet<>();
        for (int i = 0; i < n; i += 6) if ((what == 4 || !att[i].isEmpty()) && !there.add(what == 4 ? att[i + 4] : att[i + 2] + " " + att[i])) throw error(DUPLICATE, "duplicate attribute: " + att[i + 4]);
    }
    /** Whether an attribute declares a namespace. */
    private boolean declares(int i) { return att[i + 1] == null ? att[i + 2].equals("xmlns") : att[i + 1].equals("xmlns"); }
    /** Takes the declarations of namespaces out of the attributes and gives the others their namespaces. */
    private void bind() throws XmlPullParserException {
        int n = attributes * 6, to = 0;
        for (int i = 0; i < n; i += 6) {
            if (!declares(i)) continue;
            String p = att[i + 1] == null ? "" : att[i + 2], uri = att[i + 3];
            if (!p.isEmpty() && uri.isEmpty()) mistake(TOKEN, "illegal empty namespace");
            if (strict && (p.equals("xmlns") || uri.equals(XMLNS) || p.equals("xml") != uri.equals(XML))) throw error(RESERVED, "illegal declaration of a namespace: " + att[i + 4] + "=\"" + uri + "\"");
            int k = nsCount[depth]++ * 3;
            if (k == ns.length) ns = Arrays.copyOf(ns, k * 2);
            ns[k] = p; ns[k + 1] = uri; ns[k + 2] = bound.put(p, uri);
        }
        boolean prefixed = false;
        for (int i = 0, first = given * 6; i < n; i += 6) {
            boolean declares = declares(i);
            if (declares && !keepDeclarations) { attributes--; if (i < first) given--; continue; }
            if (to < i) for (int j = 0; j < 6; j++) att[to + j] = att[i + j];
            String p = att[i + 1];
            if (declares) att[to] = XMLNS;
            else if (p != null) {
                String uri = p.equals("xml") ? XML : bound.get(p);
                if (uri == null || uri.isEmpty()) mistake(UNBOUND, "undefined prefix: " + p); else att[to] = uri;
                prefixed = true;
            }
            to += 6;
        }
        if (strict && prefixed && attributes > 1) twice(2);
    }

    /** Reads an end tag. False if it ends nothing and relaxed parsing goes over that. */
    private boolean endTag() throws IOException, XmlPullParserException {
        int e = depth * 4 - 4;
        if (depth > (frame == null ? 0 : frame.depth)) {
            String full = stack[e];
            int to = pos + 2 + full.length();
            if (to < end && b[to] == '>' && Scan.starts(b, pos + 2, end, full)) { pos = to + 1; top(e); return true; }
        } else if (frame != null && !relaxed) throw error(ASYNC, "The entity " + frame.entity.name + " ends an element that started outside of it");
        prefix = null; namespace = NO_NAMESPACE; name = null;
        if (relaxed) return looseEnd(e);
        pos += 2;
        name = word(false);
        if (isSpace(at(0))) skip();
        if (depth == 0) throw error(rooted ? JUNK : TOKEN, "read end tag " + name + " with no tags open");
        if (!name.equals(stack[e])) throw error(MISMATCH, "expected: /" + stack[e] + " read: " + name);
        expect('>');
        top(e);
        return true;
    }
    /** Relaxed: what is not closed is closed by the end of what it stands in, and what was never open cannot end. */
    private boolean looseEnd(int e) throws IOException, XmlPullParserException {
        int n = until(2, ">"), last = n < 0 ? end - pos : n, i = 2, open = e;
        while (i < last && !isSpace(b[pos + i])) i++;
        name = Scan.text(b, pos + 2, pos + i);
        while (open >= 0 && !name.equals(stack[open])) open -= 4;
        if (open < e) mistake(MISMATCH, depth == 0 ? "read end tag " + name + " with no tags open" : "expected: /" + stack[e] + " read: " + name);
        // The end of an outer element is read again until it is its turn.
        if (open == e || open < 0) pos = n < 0 ? end : pos + n + 1;
        if (open < 0) return false;
        top(e);
        return true;
    }
    /** The name of the element that the event is about, with its prefix. */
    final String full() { return stack[depth * 4 - 4]; }
    /** The names of an open element are those of this event. */
    private void top(int e) { prefix = stack[e + 1]; name = stack[e + 2]; namespace = stack[e + 3]; }

    final String comment(boolean want) throws IOException, XmlPullParserException {
        if (at(3) != '-') { mistake(TOKEN, "Unexpected <!"); }
        int n = until(4, relaxed ? "-->" : "--");
        if (n < 0) { if (!relaxed) throw eof(); n = end - pos; }
        String s = want ? Scan.text(b, pos + 4, Math.max(pos + 4, pos + n)) : null;
        pos += n;
        if (relaxed) { pos = Math.min(end, pos + 3); return s; }
        pos += 2;
        if (need() != '>') throw error(TOKEN, "Comments may not contain --");
        pos++;
        return s;
    }
    /** Goes to the text of a CDATA section and gives its length; behind it come three characters more. */
    final int cdata() throws IOException, XmlPullParserException {
        if (!relaxed) expect("<![CDATA["); else pos = Math.min(end, pos + (at(8) == '[' ? 9 : 3));
        int n = until(0, "]]>");
        if (n < 0) { if (!relaxed) throw error(CDATA, "Unexpected EOF"); n = end - pos; }
        return n;
    }
    /** Reads a processing instruction: its target is `name` then, its data comes back. */
    final String instruction() throws IOException, XmlPullParserException {
        pos += 2;
        name = word(false);
        if (name.equalsIgnoreCase("xml")) throw error(MISPLACED, "processing instructions must not start with xml");
        int c = at(0);
        if (c < 0) throw eof();
        if (c != '?' || at(1) != '>') { if (!isSpace(c)) throw error(TOKEN, "white space is required behind the target of a processing instruction"); skip(); }
        int n = until(0, "?>");
        if (n < 0) throw eof();
        String s = Scan.text(b, pos, pos + n);
        pos += n + 2;
        return s;
    }
    /** The same as Android's parser gives it: target and data in one, and not looked at. */
    private String instruction(boolean want) throws IOException, XmlPullParserException {
        if (at(2) == 'x' && at(3) == 'm' && at(4) == 'l' && isSpace(at(5))) { type = -1; mistake(MISPLACED, "processing instructions must not start with xml"); }
        else if (!relaxed) { pos += 2; int c = at(0); if (c < 0) throw eof(); if (!starts(c) && !Character.isSurrogate((char) c)) throw error(TOKEN, "name expected"); pos -= 2; }
        int n = until(2, "?>");
        if (n < 0) { if (!relaxed) throw eof(); n = end - pos; }
        String s = want ? Scan.text(b, Math.min(end, pos + 2), pos + n) : null;
        pos = Math.min(end, pos + n + 2);
        return s;
    }

    private static boolean consists(String s, int from, String of) { for (int i = from; i < s.length(); i++) if (of.indexOf(s.charAt(i)) < 0) return false; return s.length() > from; }
    /** Reads <?xml ... ?> if the document starts with it. */
    final void declaration() throws IOException, XmlPullParserException {
        started = true;
        if (at(0) == '\ufeff') pos++;
        if (at(0) != '<' || at(1) != '?' || at(2) != 'x' || at(3) != 'm' || at(4) != 'l' || !isSpace(at(5))) return;
        type = -1;
        pos += 5;
        String[] found = new String[3], order = { "version", "encoding", "standalone" };
        for (int k = 0;;) {
            boolean space = isSpace(at(0));
            if (space) skip();
            if (at(0) == '?') break;
            if (!space) mistake(TOKEN, "white space is missing in the XML declaration");
            String s = word(false);
            while (k < 3 && !order[k].equals(s) && k > 0) k++;
            if (k == 3 || !order[k].equals(s)) { mistake(TOKEN, k == 0 ? "version expected" : "unexpected attributes in XML declaration"); k = 2; }
            if (isSpace(at(0))) skip();
            expect('=');
            if (isSpace(at(0))) skip();
            char q = need();
            if (q != '"' && q != '\'') throw error(TOKEN, "attr value delimiter missing!");
            pos++;
            int n = until(0, String.valueOf(q));
            if (n < 0) throw eof();
            found[k++] = Scan.text(b, pos, pos + n);
            pos += n + 1;
        }
        expect("?>");
        version = found[0];
        if (version == null) mistake(TOKEN, "version expected");
        else if (strict && !(version.startsWith("1.") && consists(version, 2, "0123456789"))) throw error(TOKEN, "XML version \"" + version + "\" is not supported, only XML 1.0 is supported.");
        if (found[1] != null) {
            if (strict && !(consists(found[1], 0, NAME) && Character.isLetter(found[1].charAt(0)) && found[1].indexOf(':') < 0)) throw error(ENCODING, "Invalid encoding name \"" + found[1] + "\".");
            encoding = declared = found[1];
        }
        if (found[2] != null) {
            if (found[2].equals("yes")) standalone = true; else if (found[2].equals("no")) standalone = false;
            else mistake(TOKEN, "illegal standalone value: " + found[2]);
        }
    }
    private void doctype(boolean want) throws IOException, XmlPullParserException {
        if (want) { at(9); keep = new StringBuilder(); kept = pos + 9; }
        doctype(null, null, null, null);
        text = want ? kept() : null;
        if (want) text = text.substring(0, text.length() - 1);
    }
    final void doctype(LexicalHandler lexical, DeclHandler decl, DTDHandler handler, ContentHandler tell) throws IOException, XmlPullParserException {
        expect("<!DOCTYPE");
        dtd = new Dtd();
        dtd.lexical = lexical; dtd.decl = decl; dtd.handler = handler; dtd.tell = tell;
        dtd.read(this);
    }
    /** What was read since `keep` was set; it is not kept any more. */
    final String kept() { String s = keep.append(Scan.text(b, kept, pos)).toString(); keep = null; return s; }
    final void keep() { keep = new StringBuilder(); kept = pos; }

    // ---- the drivers: next() and nextToken() here, SaxReader and TreeBuilder with step() ----

    /** What the last event leaves to be done. True if the end of an empty element is the next event. */
    private boolean proceed() throws IOException, XmlPullParserException {
        if (source == null) throw new XmlPullParserException("setInput() must be called first.", this, null);
        if (type == END_TAG) pop();
        if (empty) { empty = false; attributes = -1; type = END_TAG; return true; }
        attributes = -1;
        text = name = prefix = namespace = null;
        unresolved = false;
        if (!started) declaration();
        return false;
    }
    private void pop() {
        depth--;
        for (int i = nsCount[depth + 1] - 1, to = nsCount[depth]; i >= to; i--) { String was = ns[i * 3 + 2]; if (was == null) bound.remove(ns[i * 3]); else bound.put(ns[i * 3], was); }
    }
    /**
     * For insiders: reads the next token and gives its type. Of a text there is only its length, see text(boolean), of a CDATA section, see cdata(), nothing is
     * read; of a reference only the name, see reference(); an instruction leaves its data in `text`.
     */
    final int step() throws IOException, XmlPullParserException {
        if (proceed()) return type;
        int t = peek();
        while (t == TEXT && depth == 0) {
            if (!isSpace(b[pos])) throw error(rooted ? JUNK : TOKEN, "Unexpected token");
            pos = Scan.find(b, pos, end, INK, -1L, true);
            t = peek();
        }
        type = t;
        check(t);
        switch (t) {
            case START_TAG: startTag(); break;
            case END_TAG: endTag(); break;
            case COMMENT: text = comment(true); break;
            case PROCESSING_INSTRUCTION: text = instruction(); break;
            default:
        }
        return t;
    }

    @Override public int next() throws XmlPullParserException, IOException {
        long was = read - (end - pos);
        try { return advance(); } catch (XmlPullParserException e) { recover(was); throw e; }
    }
    private int advance() throws XmlPullParserException, IOException {
        if (proceed()) return type;
        note = null;
        String first = null;
        StringBuilder all = null;
        for (;;) {
            int t = peek();
            String s = null;
            if (t <= END_TAG && first != null) { text = all != null ? all.toString() : first; name = null; return type = TEXT; }
            type = t;
            check(t);
            switch (t) {
                case START_TAG: startTag(); return t;
                case END_TAG: if (endTag()) return t; break;
                case END_DOCUMENT: if (depth == 0 || !relaxed) return t; top(depth * 4 - 4); return type = END_TAG;
                case ENTITY_END: leave(); break;
                case TEXT:
                    int n = text(false);
                    if (depth > 0) s = Scan.text(b, pos, pos + n);
                    else if (Scan.find(b, pos, pos + n, INK, -1L, true) < pos + n) { mistake(rooted ? JUNK : TOKEN, "Unexpected token"); s = Scan.text(b, pos, pos + n); }
                    pos += n;
                    break;
                case CDSECT: n = cdata(); s = Scan.text(b, pos, pos + n); pos = Math.min(end, pos + n + 3); break;
                case ENTITY_REF:
                    text = first;
                    s = reference(false);
                    if (unresolved) { if (!relaxed) throw error(UNDEFINED, "unresolved: &" + name + ";"); s = "&" + name + ";"; }
                    break;
                case COMMENT: comment(false); break;
                case PROCESSING_INSTRUCTION: instruction(false); break;
                case DOCDECL: doctype(false); break;
                default:
            }
            if (s == null || s.isEmpty()) continue;
            if (first == null) first = s;
            else { if (all == null) all = new StringBuilder(first); all.append(s); }
        }
    }
    @Override public int nextToken() throws XmlPullParserException, IOException {
        long was = read - (end - pos);
        try { return advanceToken(); } catch (XmlPullParserException e) { recover(was); throw e; }
    }
    private int advanceToken() throws XmlPullParserException, IOException {
        if (proceed()) return type;
        if (note != null) { text = note; note = null; return type = COMMENT; }
        for (;;) {
            int t = peek();
            type = t;
            check(t);
            switch (t) {
                case START_TAG: startTag(); break;
                case END_TAG: if (!endTag()) continue; break;
                case END_DOCUMENT: if (depth > 0 && relaxed) { top(depth * 4 - 4); type = END_TAG; } break;
                case ENTITY_END: leave(); continue;
                case TEXT:
                    int n = text(false);
                    if (n == 0) continue;
                    text = Scan.text(b, pos, pos + n);
                    if (depth == 0) { if (Scan.find(b, pos, pos + n, INK, -1L, true) == pos + n) type = IGNORABLE_WHITESPACE; else mistake(rooted ? JUNK : TOKEN, "Unexpected token"); }
                    pos += n;
                    break;
                case CDSECT: n = cdata(); text = Scan.text(b, pos, pos + n); pos = Math.min(end, pos + n + 3); break;
                case ENTITY_REF: text = reference(false); break;
                case COMMENT: text = comment(true); break;
                case PROCESSING_INSTRUCTION: text = instruction(true); break;
                case DOCDECL: doctype(true); break;
                default:
            }
            return type;
        }
    }

    @Override public int nextTag() throws XmlPullParserException, IOException {
        next();
        if (type == TEXT && isWhitespace()) next();
        if (type != END_TAG && type != START_TAG) throw new XmlPullParserException("unexpected type", this, null);
        return type;
    }
    @Override public String nextText() throws XmlPullParserException, IOException {
        if (type != START_TAG) throw new XmlPullParserException("precondition: START_TAG", this, null);
        next();
        String s = "";
        if (type == TEXT) { s = text; next(); }
        if (type != END_TAG) throw new XmlPullParserException("END_TAG expected", this, null);
        return s;
    }
    @Override public void require(int type, String namespace, String name) throws XmlPullParserException, IOException {
        if (type != this.type || namespace != null && !namespace.equals(getNamespace()) || name != null && !name.equals(getName())) throw new XmlPullParserException("expected: " + TYPES[type] + " {" + namespace + "}" + name, this, null);
    }

    // ---- what there is to know ----

    @Override public int getEventType() { return type; }
    @Override public int getDepth() { return depth; }
    @Override public String getName() { return name; }
    @Override public String getPrefix() { return prefix; }
    @Override public String getNamespace() { return namespace; }
    @Override public String getText() { return type < TEXT || type == ENTITY_REF && unresolved ? null : text == null ? "" : text; }
    @Override public char[] getTextCharacters(int[] holder) {
        String s = getText();
        holder[0] = s == null ? -1 : 0;
        holder[1] = s == null ? -1 : s.length();
        return s == null ? null : s.toCharArray();
    }
    @Override public boolean isWhitespace() throws XmlPullParserException {
        if (type != TEXT && type != IGNORABLE_WHITESPACE && type != CDSECT) throw new XmlPullParserException("Wrong event type", this, null);
        return blank(text);
    }
    static boolean blank(String s) { return Scan.find(s, 0, s.length(), ~0x1ffffffffL, -1L, true) == s.length(); }
    @Override public boolean isEmptyElementTag() throws XmlPullParserException { if (type != START_TAG) throw new XmlPullParserException("Wrong event type", this, null); return empty; }

    @Override public int getAttributeCount() { return attributes; }
    private int index(int i) { if (i < 0 || i >= attributes) throw new IndexOutOfBoundsException(); return i * 6; }
    @Override public String getAttributeNamespace(int index) { return att[index(index)]; }
    @Override public String getAttributePrefix(int index) { return att[index(index) + 1]; }
    @Override public String getAttributeName(int index) { return att[index(index) + 2]; }
    @Override public String getAttributeValue(int index) { return att[index(index) + 3]; }
    @Override public String getAttributeType(int index) { index(index); return "CDATA"; }
    @Override public boolean isAttributeDefault(int index) { index(index); return index >= given; }
    @Override public String getAttributeValue(String namespace, String name) {
        for (int i = attributes * 6 - 6; i >= 0; i -= 6) if (att[i + 2].equals(name) && (namespace == null || att[i].equals(namespace))) return att[i + 3];
        return null;
    }

    @Override public int getNamespaceCount(int depth) { if (depth > this.depth) throw new IndexOutOfBoundsException(); return nsCount[depth]; }
    private int declared(int pos) { if (pos < 0 || pos >= nsCount[depth]) throw new IndexOutOfBoundsException(); return pos * 3; }
    @Override public String getNamespacePrefix(int pos) { String p = ns[declared(pos)]; return p.isEmpty() ? null : p; }
    @Override public String getNamespaceUri(int pos) { return ns[declared(pos) + 1]; }
    @Override public String getNamespace(String prefix) { return "xml".equals(prefix) ? XML : "xmlns".equals(prefix) ? XMLNS : bound.get(prefix == null ? "" : prefix); }

    @Override public String getPositionDescription() {
        StringBuilder s = new StringBuilder(type >= 0 && type < TYPES.length ? TYPES[type] : "unknown").append(' ');
        if (type == START_TAG || type == END_TAG) {
            if (empty) s.append("(empty) ");
            s.append(type == END_TAG ? "</" : "<");
            if (prefix != null) s.append('{').append(namespace).append('}').append(prefix).append(':');
            s.append(name);
            for (int i = 0; i < attributes * 6; i += 6) {
                s.append(' ');
                if (att[i + 1] != null) s.append('{').append(att[i]).append('}').append(att[i + 1]).append(':');
                s.append(att[i + 2]).append("='").append(att[i + 3]).append('\'');
            }
            s.append('>');
        } else if (type == TEXT) {
            String t = getText();
            s.append(blank(t) ? "(whitespace)" : t.length() > 16 ? t.substring(0, 16) + "..." : t);
        } else if (type != IGNORABLE_WHITESPACE) s.append(type < 0 ? "" : getText());
        s.append('@').append(getLineNumber()).append(':').append(getColumnNumber());
        Object from = location != null ? location : source;
        return from == null ? s.toString() : s.append(" in ").append(from).toString();
    }

    @Override public void setFeature(String name, boolean value) throws XmlPullParserException {
        if (FEATURE_PROCESS_NAMESPACES.equals(name)) namespaces = value;
        else if (FEATURE_PROCESS_DOCDECL.equals(name)) docdecl = value;
        else if (RELAXED.equals(name)) relaxed = value;
        else throw new XmlPullParserException("unsupported feature: " + name, this, null);
    }
    @Override public boolean getFeature(String name) {
        if (name == null) throw new IllegalArgumentException("Feature name == null");
        return name.equals(FEATURE_PROCESS_NAMESPACES) ? namespaces : name.equals(FEATURE_PROCESS_DOCDECL) ? docdecl : name.equals(RELAXED) && relaxed;
    }
    @Override public void setProperty(String name, Object value) throws XmlPullParserException {
        if ((PROPERTY + "location").equals(name)) location = String.valueOf(value); else throw new XmlPullParserException("unsupported property: " + name);
    }
    @Override public Object getProperty(String name) {
        if (name == null) throw new IllegalArgumentException("Property name == null");
        return name.equals(PROPERTY + "xmldecl-version") ? version : name.equals(PROPERTY + "xmldecl-standalone") ? standalone : name.equals(PROPERTY + "location") ? (location != null ? location : source == null ? null : source.toString()) : null;
    }
    @Override public void defineEntityReplacementText(String entityName, String replacementText) throws XmlPullParserException {
        if (docdecl) throw new IllegalStateException("Entity replacement text may not be defined with DOCTYPE processing enabled.");
        if (source == null) throw new IllegalStateException("Entity replacement text must be defined after setInput()");
        if (defined == null) defined = new HashMap<>();
        defined.put(entityName, replacementText);
    }
}
