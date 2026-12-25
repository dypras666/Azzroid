package azz.xml;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.SAXException;
import org.xml.sax.ext.DeclHandler;
import org.xml.sax.ext.LexicalHandler;
import org.xmlpull.v1.XmlPullParserException;

/** What the DOCTYPE of a document says. Only what stands in the document itself is read: nothing is ever fetched. */
final class Dtd {
    static final class Entity {
        String name, publicId, systemId, notation;
        /** Null if it stands elsewhere. */
        char[] text;
        /** Its text is being read just now. */
        boolean open;
    }
    static final class Notation { String name, publicId, systemId; }
    /** An attribute that is declared. Its type is as SAX has it, "(a|b)" if it is a choice. */
    static final class Declared { String name, type, mode, value; }

    String name, publicId, systemId, subset;
    /** There are declarations that were not read. */
    boolean unread;
    final HashMap<String, Entity> general = new HashMap<>(), parameter = new HashMap<>();
    final LinkedHashMap<String, Notation> notations = new LinkedHashMap<>();
    /** By element and attribute; null as long as there are none. */
    HashMap<String, LinkedHashMap<String, Declared>> attributes;
    /** Those who want to know; any of them may be null. */
    DeclHandler decl;
    DTDHandler handler;
    LexicalHandler lexical;
    ContentHandler tell;
    private PullParser p;
    private PullParser.Frame base;

    /** Reads from behind <!DOCTYPE to the >. */
    void read(PullParser parser) throws IOException, XmlPullParserException {
        p = parser;
        base = p.frame;
        space();
        name = p.word(false);
        boolean space = blank();
        int c = p.at(0);
        if (c == 'S' || c == 'P') { if (!space) throw wrong("white space is missing"); String[] id = external(false); publicId = id[0]; systemId = id[1]; blank(); }
        try {
            if (lexical != null) lexical.startDTD(name, publicId, systemId);
            if (p.need() == '[') {
                p.pos++;
                StringBuilder outer = p.keep;
                if (outer == null) p.keep();
                int from = outer == null ? 0 : outer.length();
                subset();
                if (outer == null) { subset = p.kept(); subset = subset.substring(0, subset.length() - 1); }
                blank();
            }
            if (systemId != null) unread = true;
            p.expect('>');
            if (lexical != null) lexical.endDTD();
        } catch (SAXException e) { throw new XmlPullParserException(null, null, e); }
    }

    private XmlPullParserException wrong(String message) { return p.error(PullParser.TOKEN, message); }
    /** Goes over white space; whether there was any. */
    private boolean blank() throws IOException, XmlPullParserException { boolean any = false; while (p.isSpace(p.at(0))) { p.pos++; any = true; } return any; }
    private void space() throws IOException, XmlPullParserException { if (!blank()) { p.need(); throw wrong("white space is missing"); } }
    private boolean takes(char c) throws IOException, XmlPullParserException { if (p.at(0) != c) return false; p.pos++; return true; }

    private void subset() throws IOException, XmlPullParserException, SAXException {
        for (;;) {
            blank();
            int c = p.at(0);
            if (c < 0) { if (p.frame == base) throw p.eof(); p.leave(); continue; }
            if (c == ']' && p.frame == base) { p.pos++; return; }
            if (c == '%') { reference(); continue; }
            if (c != '<') throw wrong("Unexpected token");
            PullParser.Frame f = p.frame;
            c = p.at(1);
            if (c == '?') { String data = p.instruction(); if (tell != null) tell.processingInstruction(p.name, data); continue; }
            if (c != '!') throw wrong("Unexpected token");
            switch (p.at(2)) {
                case '-': comment(); break;
                case 'E': if (p.at(3) == 'L') element(); else entity(); break;
                case 'A': attlist(); break;
                case 'N': notation(); break;
                default: throw wrong("Unexpected <!");
            }
            if (p.frame != f) throw wrong("a declaration ends in another entity than it starts in");
        }
    }
    private void comment() throws IOException, XmlPullParserException, SAXException {
        String s = p.comment(true);
        if (lexical != null) lexical.comment(s.toCharArray(), 0, s.length());
    }
    /** %name; between declarations. */
    private void reference() throws IOException, XmlPullParserException, SAXException {
        p.pos++;
        String n = p.plain();
        p.expect(';');
        Entity e = parameter.get(n);
        if (e == null || e.text == null) { unread = true; if (e == null && tell != null) tell.skippedEntity("%" + n); return; }
        p.enter(e);
    }

    private void element() throws IOException, XmlPullParserException, SAXException {
        p.expect("<!ELEMENT");
        space();
        String n = p.word(false);
        space();
        StringBuilder model = new StringBuilder();
        if (p.at(0) == '(') model(model);
        else { String s = p.word(false); if (!s.equals("EMPTY") && !s.equals("ANY")) throw wrong("a content model is expected"); model.append(s); }
        blank();
        p.expect('>');
        if (decl != null) decl.elementDecl(n, model.toString());
    }
    /** ((a|b)*,c?)+ and so on. The kind of each open group is kept in a text, so that nesting costs no Java stack. */
    private void model(StringBuilder out) throws IOException, XmlPullParserException {
        p.pos++;
        out.append('(');
        blank();
        if (takes('#')) {
            if (!p.word(false).equals("PCDATA")) throw wrong("#PCDATA is expected");
            out.append("#PCDATA");
            boolean names = false;
            for (;;) {
                blank();
                if (takes(')')) break;
                if (!takes('|')) throw wrong("| is expected");
                blank();
                out.append('|').append(p.word(false));
                names = true;
            }
            out.append(')');
            if (takes('*')) out.append('*'); else if (names) throw wrong("mixed content with names has to end with )*");
            return;
        }
        StringBuilder open = new StringBuilder("(");
        for (;;) {
            blank();
            if (takes('(')) { out.append('('); open.append('('); continue; }
            out.append(p.word(false));
            // Behind a name or a closed group.
            for (;;) {
                int c = p.at(0);
                if (c == '?' || c == '*' || c == '+') { out.append((char) c); p.pos++; }
                if (open.length() == 0) return;
                blank();
                if (takes(')')) { out.append(')'); open.setLength(open.length() - 1); continue; }
                c = p.need();
                int last = open.length() - 1;
                if (c != ',' && c != '|' || open.charAt(last) != '(' && open.charAt(last) != c) throw wrong("the content model is wrong");
                open.setCharAt(last, (char) c);
                out.append((char) c);
                p.pos++;
                break;
            }
        }
    }

    private void attlist() throws IOException, XmlPullParserException, SAXException {
        p.expect("<!ATTLIST");
        space();
        String element = p.word(false);
        for (;;) {
            boolean space = blank();
            if (takes('>')) return;
            if (!space) { p.need(); throw wrong("white space is missing"); }
            Declared a = new Declared();
            a.name = p.word(false);
            space();
            if (p.at(0) == '(') a.type = choice(true);
            else {
                a.type = p.word(false);
                switch (a.type) {
                    case "CDATA": case "ID": case "IDREF": case "IDREFS": case "ENTITY": case "ENTITIES": case "NMTOKEN": case "NMTOKENS": break;
                    case "NOTATION": space(); if (p.at(0) != '(') throw wrong("( is expected"); a.type = "NOTATION " + choice(false); break;
                    default: throw wrong("The attribute type is unknown: " + a.type);
                }
            }
            space();
            if (takes('#')) {
                a.mode = "#" + p.word(false);
                if (a.mode.equals("#FIXED")) { space(); a.value = value(); }
                else if (!a.mode.equals("#REQUIRED") && !a.mode.equals("#IMPLIED")) throw wrong("The default is unknown: " + a.mode);
            } else a.value = value();
            if (a.value != null && !a.type.equals("CDATA")) a.value = collapse(a.value);
            if (attributes == null) attributes = new HashMap<>();
            LinkedHashMap<String, Declared> of = attributes.get(element);
            if (of == null) attributes.put(element, of = new LinkedHashMap<>());
            // The first declaration counts.
            if (of.containsKey(a.name)) continue;
            of.put(a.name, a);
            if (decl != null) decl.attributeDecl(element, a.name, a.type, a.mode, a.value);
        }
    }
    private String value() throws IOException, XmlPullParserException { char q = quote(); return p.quoted(q); }
    private char quote() throws IOException, XmlPullParserException { char q = p.need(); if (q != '"' && q != '\'') throw wrong("a quote is expected"); p.pos++; return q; }
    /** (a | b) without its spaces. */
    private String choice(boolean tokens) throws IOException, XmlPullParserException {
        StringBuilder s = new StringBuilder("(");
        p.pos++;
        for (;;) {
            blank();
            s.append(p.word(tokens));
            blank();
            if (takes(')')) return s.append(')').toString();
            if (!takes('|')) { p.need(); throw wrong("| is expected"); }
            s.append('|');
        }
    }
    /** What is left of a value that is a list of names. */
    static String collapse(String s) {
        if (s.indexOf(' ') < 0) return s;
        StringBuilder o = new StringBuilder(s.length());
        for (int i = 0, n = s.length(); i < n; i++) { char c = s.charAt(i); if (c != ' ') o.append(c); else if (o.length() > 0 && o.charAt(o.length() - 1) != ' ') o.append(c); }
        if (o.length() > 0 && o.charAt(o.length() - 1) == ' ') o.setLength(o.length() - 1);
        return o.toString();
    }

    private void entity() throws IOException, XmlPullParserException, SAXException {
        p.expect("<!ENTITY");
        space();
        boolean par = takes('%');
        if (par) space();
        Entity e = new Entity();
        e.name = p.plain();
        space();
        int c = p.need();
        if (c == '"' || c == '\'') e.text = text(quote());
        else {
            String[] id = external(false);
            e.publicId = id[0]; e.systemId = id[1];
            boolean space = blank();
            if (!par && p.at(0) == 'N') { if (!space) throw wrong("white space is missing"); p.expect("NDATA"); space(); e.notation = p.plain(); }
        }
        blank();
        p.expect('>');
        HashMap<String, Entity> all = par ? parameter : general;
        if (all.containsKey(e.name)) return;
        all.put(e.name, e);
        String n = par ? "%" + e.name : e.name;
        if (e.notation != null) { if (handler != null) handler.unparsedEntityDecl(e.name, e.publicId, e.systemId, e.notation); }
        else if (decl == null) return;
        else if (e.text != null) decl.internalEntityDecl(n, new String(e.text));
        else decl.externalEntityDecl(n, e.publicId, e.systemId);
    }
    /** The text of an entity: references to characters are resolved, those to entities stay. */
    private char[] text(char q) throws IOException, XmlPullParserException {
        StringBuilder s = new StringBuilder();
        for (;;) {
            int n = p.run(0, PullParser.low("\"'&%"), 0);
            if (n > 0) { s.append(azz.Scan.text(p.b, p.pos, p.pos + n)); p.pos += n; }
            char c = p.need();
            if (c == q) { p.pos++; char[] all = new char[s.length()]; s.getChars(0, all.length, all, 0); return all; }
            if (c == '%') throw wrong("a parameter entity cannot be used within a declaration of the internal subset");
            if (c == '&' && p.at(1) == '#') { s.append(p.reference(true)); continue; }
            p.pos++;
            s.append(c);
            if (c == '&') { s.append(p.plain()); p.expect(';'); s.append(';'); }
        }
    }
    private void notation() throws IOException, XmlPullParserException, SAXException {
        p.expect("<!NOTATION");
        space();
        Notation n = new Notation();
        n.name = p.plain();
        space();
        String[] id = external(true);
        n.publicId = id[0]; n.systemId = id[1];
        blank();
        p.expect('>');
        notations.putIfAbsent(n.name, n);
        if (handler != null) handler.notationDecl(n.name, n.publicId, n.systemId);
    }
    /** SYSTEM "address" or PUBLIC "name" "address"; of a notation the address can be missing. */
    private String[] external(boolean notation) throws IOException, XmlPullParserException {
        String[] id = new String[2], kind = { p.word(false) };
        if (kind[0].equals("PUBLIC")) {
            space();
            String s = literal();
            for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 'z' || "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 \r\n-'()+,./:=?;!*#@$_%".indexOf(s.charAt(i)) < 0) throw wrong("a public identifier cannot have the character '" + s.charAt(i) + "'");
            id[0] = collapse(s.replace('\n', ' ').replace('\r', ' '));
            boolean space = blank();
            int c = p.at(0);
            if (notation && c != '"' && c != '\'') return id;
            if (!space) throw wrong("white space is missing");
        } else if (kind[0].equals("SYSTEM")) space();
        else throw wrong("SYSTEM or PUBLIC is expected");
        id[1] = literal();
        return id;
    }
    private String literal() throws IOException, XmlPullParserException {
        char q = quote();
        int n = p.run(0, PullParser.low(String.valueOf(q)), 0);
        if (p.at(n) < 0) throw p.eof();
        String s = azz.Scan.text(p.b, p.pos, p.pos + n);
        p.pos += n + 1;
        return s;
    }

    /** Gives the attributes of an element their types, and adds those that have a default. */
    void complete(PullParser p, String element) throws XmlPullParserException {
        LinkedHashMap<String, Declared> of = attributes.get(element);
        if (of == null) return;
        HashSet<String> there = new HashSet<>();
        for (int i = 0; i < p.given * 6; i += 6) {
            Declared a = of.get(p.att[i + 4]);
            there.add(p.att[i + 4]);
            if (a == null || a.type.equals("CDATA")) continue;
            p.att[i + 3] = collapse(p.att[i + 3]);
            p.att[i + 5] = type(a);
        }
        for (Declared a : of.values()) if (a.value != null && !there.contains(a.name)) p.add(a.name, a.value, type(a));
    }
    private static String type(Declared a) { return a.type.charAt(0) == '(' ? "NMTOKEN" : a.type.startsWith("NOTATION") ? "NOTATION" : a.type; }
}
