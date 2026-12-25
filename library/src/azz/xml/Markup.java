package azz.xml;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import org.xml.sax.Attributes;
import org.xml.sax.SAXException;
import org.xml.sax.ext.DefaultHandler2;

/** Writes what it is told as a document, with the output properties of a transformer. */
final class Markup extends DefaultHandler2 {
    private static final Set<String> VOID = new HashSet<>(Arrays.asList("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"));
    private final Writer out;
    private final StringBuilder b = new StringBuilder();
    private final boolean words, html, indent, bare;
    private final int by;
    private final CharsetEncoder encoder;
    private final Properties p;
    private final Set<String> asSections = new HashSet<>();
    private boolean started, open, inSection, inType, typed, closed;
    private int depth;
    /** Something other than text stands before, and for each open element whether it has text. */
    private boolean text, first = true;
    private final ArrayList<Boolean> mixed = new ArrayList<>();
    private final ArrayList<String> names = new ArrayList<>(), declared = new ArrayList<>();

    Markup(Writer out, Properties p) {
        this.out = out; this.p = p;
        String method = p.getProperty("method", "xml");
        words = method.equals("text"); html = method.equals("html");
        indent = "yes".equals(p.getProperty("indent"));
        bare = words || html || "yes".equals(p.getProperty("omit-xml-declaration"));
        String n = p.getProperty("{http://xml.apache.org/xslt}indent-amount", p.getProperty("{http://xml.apache.org/xalan}indent-amount", "0"));
        int k = 0;
        try { k = Math.min(Math.max(0, Integer.parseInt(n.trim())), 1000); } catch (NumberFormatException e) { }
        by = k;
        String e = p.getProperty("encoding", "UTF-8");
        encoder = e.regionMatches(true, 0, "UTF", 0, 3) ? null : Charset.forName(e).newEncoder();
        for (String s : p.getProperty("cdata-section-elements", "").trim().split("\\s+")) if (!s.isEmpty()) asSections.add(s);
    }

    private void send(boolean all) throws SAXException { if (all || b.length() > 8192) try { out.append(b); b.setLength(0); if (all) out.flush(); } catch (IOException e) { throw new SAXException(e); } }
    private void line(int depth) { b.append('\n'); for (int i = depth * by; i > 0; i--) b.append(' '); }
    /** Something begins that is not text. */
    private void begin() {
        if (open) { b.append('>'); open = false; }
        if (indent && !text && !first) line(depth);
        first = false;
    }
    private void mix() { if (!mixed.isEmpty()) mixed.set(mixed.size() - 1, true); }

    /** The declaration and nothing else, once. */
    void head(String version, Boolean standalone) {
        if (started) return;
        started = true;
        if (bare) return;
        b.append("<?xml version=\"").append(p.getProperty("version", version == null ? "1.0" : version)).append("\" encoding=\"").append(p.getProperty("encoding", "UTF-8")).append('"');
        String s = p.getProperty("standalone");
        if (s != null || standalone != null) b.append(" standalone=\"").append(s != null ? s : standalone ? "yes" : "no").append('"');
        b.append("?>");
        first = false;
    }
    @Override public void startDocument() { head(null, null); }
    @Override public void endDocument() throws SAXException { if (indent && !words && !closed) b.append('\n'); closed = true; send(true); }

    /** Characters as they may stand in a text, or in a value. */
    private void escaped(char[] c, int from, int to, boolean value) {
        for (int i = from; i < to; i++) {
            char x = c[i];
            if (x == '&') b.append("&amp;");
            else if (x == '<') b.append("&lt;");
            else if (x == '>') b.append("&gt;");
            else if (x == '"' && value) b.append("&quot;");
            else if (x < 32 && (value || x != '\n' && x != '\t') || x == 0x7f || x == 0x85 || x == 0x2028) b.append("&#").append((int) x).append(';');
            else if (x < 128 || encoder == null) b.append(x);
            else if (Character.isHighSurrogate(x) && i + 1 < to && Character.isLowSurrogate(c[i + 1])) {
                if (encoder.canEncode(new String(c, i, 2))) b.append(x).append(c[i + 1]); else b.append("&#").append(Character.toCodePoint(x, c[i + 1])).append(';');
                i++;
            } else if (encoder.canEncode(x)) b.append(x); else b.append("&#").append((int) x).append(';');
        }
    }
    @Override public void startPrefixMapping(String prefix, String ns) { declared.add(prefix.isEmpty() ? "xmlns" : "xmlns:" + prefix); declared.add(ns); }
    @Override public void startElement(String ns, String local, String full, Attributes a) throws SAXException {
        head(null, null);
        if (words) return;
        if (depth == 0 && !typed && p.getProperty("doctype-system") != null) doctype(full, p.getProperty("doctype-public"), p.getProperty("doctype-system"));
        begin();
        b.append('<').append(full);
        for (int i = 0; i < declared.size(); i += 2) if (a.getIndex(declared.get(i)) < 0) value(declared.get(i), declared.get(i + 1));
        declared.clear();
        for (int i = 0; i < a.getLength(); i++) value(a.getQName(i), a.getValue(i));
        open = true;
        text = false;
        depth++;
        mixed.add(false);
        names.add(full);
        send(false);
    }
    private void value(String name, String v) { b.append(' ').append(name).append("=\""); char[] c = v.toCharArray(); escaped(c, 0, c.length, true); b.append('"'); }
    @Override public void endElement(String ns, String local, String full) throws SAXException {
        if (words) return;
        depth--;
        boolean mix = mixed.remove(mixed.size() - 1);
        names.remove(names.size() - 1);
        if (open && html) { b.append('>'); if (!VOID.contains(full.toLowerCase(java.util.Locale.ROOT))) b.append("</").append(full).append('>'); }
        else if (open) b.append("/>");
        else { if (indent && !mix && !text) line(depth); b.append("</").append(full).append('>'); }
        open = false;
        text = false;
        // Where a parent has text, everything in it stays on its line.
        if (!mixed.isEmpty() && mixed.get(mixed.size() - 1)) text = true;
        send(false);
    }
    @Override public void characters(char[] c, int from, int n) throws SAXException {
        if (n == 0) return;
        head(null, null);
        if (words) { b.append(c, from, n); send(false); return; }
        // Between the elements of a document there is no text.
        if (depth == 0) return;
        if (open) { b.append('>'); open = false; }
        text = true;
        mix();
        if (inSection || asSections.contains(names.get(names.size() - 1))) section(new String(c, from, n)); else escaped(c, from, from + n, false);
        send(false);
    }
    private void section(String s) { if (!inSection) b.append("<![CDATA["); b.append(s.replace("]]>", "]]]]><![CDATA[>")); if (!inSection) b.append("]]>"); }
    @Override public void startCDATA() { if (words || depth == 0) return; if (open) { b.append('>'); open = false; } text = true; mix(); b.append("<![CDATA["); inSection = true; }
    @Override public void endCDATA() { if (!inSection) return; inSection = false; b.append("]]>"); }
    @Override public void ignorableWhitespace(char[] c, int from, int n) throws SAXException { characters(c, from, n); }
    @Override public void comment(char[] c, int from, int n) throws SAXException { if (words || inType) return; head(null, null); begin(); b.append("<!--").append(c, from, n).append("-->"); text = !mixed.isEmpty() && mixed.get(mixed.size() - 1); send(false); }
    @Override public void processingInstruction(String target, String data) throws SAXException { if (words || inType) return; head(null, null); begin(); b.append("<?").append(target); if (data != null && !data.isEmpty()) b.append(' ').append(data); b.append(html ? ">" : "?>"); text = !mixed.isEmpty() && mixed.get(mixed.size() - 1); send(false); }
    @Override public void skippedEntity(String name) { if (words || depth == 0 || name.startsWith("%") || name.equals("[dtd]")) return; if (open) { b.append('>'); open = false; } b.append('&').append(name).append(';'); text = true; mix(); }

    private void doctype(String name, String publicId, String systemId) {
        typed = true;
        if (!first) b.append('\n');
        b.append("<!DOCTYPE ").append(name);
        if (publicId != null) b.append(" PUBLIC \"").append(publicId).append('"'); else b.append(" SYSTEM");
        b.append(" \"").append(systemId).append("\">");
        if (!indent) b.append('\n');
        first = false;
    }
    @Override public void startDTD(String name, String publicId, String systemId) {
        inType = true;
        head(null, null);
        // The type of the source is only written if it says where the rest of it is.
        if (!words && !typed && p.getProperty("doctype-system") == null && systemId != null) doctype(name, publicId, systemId);
    }
    @Override public void endDTD() { inType = false; }
}
