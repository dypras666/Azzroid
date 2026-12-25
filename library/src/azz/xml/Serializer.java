package azz.xml;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.Arrays;
import java.util.Locale;
import org.xmlpull.v1.XmlSerializer;

/** Writes XML the way Android's serializer does. What a call writes is with the Writer when it returns, for not all apps flush. */
public final class Serializer implements XmlSerializer {
    private static final String INDENT = "http://xmlpull.org/v1/doc/features.html#indent-output";
    private Writer out;
    private final StringBuilder b = new StringBuilder();
    private String encoding;
    /** The encoding has all characters, so none needs to be written as a number. */
    private boolean unicode;
    /** The > of the last start tag is not written yet. */
    private boolean pending;
    private int depth, auto;
    /** Of each open element its namespace, prefix and name; and at each depth whether children go on lines of their own. */
    private String[] stack = new String[24];
    private boolean[] indent = new boolean[9];
    /** Prefix and namespace of each declaration; ends[d] is the end of those for an element at depth d and all around it. */
    private String[] ns = new String[8];
    private int[] ends = new int[10];

    @Override public void setOutput(Writer writer) {
        out = writer;
        b.setLength(0);
        encoding = null; unicode = pending = false;
        depth = auto = 0;
        // No prefix for no namespace, and xml: for its own, need no declaration, so they are put below the first element.
        ns[0] = ns[1] = ""; ns[2] = "xml"; ns[3] = PullParser.XML; ends[0] = ends[1] = 2;
        indent[0] = false;
    }
    @Override public void setOutput(OutputStream os, String encoding) throws IOException {
        if (os == null) throw new IllegalArgumentException("os == null");
        setOutput(encoding == null ? new OutputStreamWriter(os) : new OutputStreamWriter(os, encoding));
        this.encoding = encoding;
        unicode = utf(encoding);
    }
    private static boolean utf(String encoding) { return encoding != null && encoding.toLowerCase(Locale.US).startsWith("utf"); }
    private Serializer done() throws IOException { out.write(b.toString()); b.setLength(0); return this; }

    @Override public void startDocument(String encoding, Boolean standalone) throws IOException {
        if (encoding != null) { this.encoding = encoding; if (utf(encoding)) unicode = true; }
        b.append("<?xml version='1.0' ");
        if (this.encoding != null) b.append("encoding='").append(this.encoding).append("' ");
        if (standalone != null) b.append("standalone='").append(standalone ? "yes" : "no").append("' ");
        b.append("?>");
        done();
    }
    @Override public void endDocument() throws IOException {
        while (depth > 0 || pending) { int e = (pending ? depth : depth - 1) * 3; endTag(stack[e], stack[e + 2]); }
        flush();
    }
    @Override public void flush() throws IOException { close(false); done(); out.flush(); }

    /** Ends the start tag, if that is still to be done: only now all its declarations are known. */
    private void close(boolean empty) {
        if (!pending) return;
        pending = false;
        for (int i = ends[depth]; i < ends[depth + 1]; i++) {
            b.append(" xmlns");
            String p = ns[i * 2];
            if (!p.isEmpty()) b.append(':').append(p);
            else if ("".equals(stack[depth * 3]) && !ns[i * 2 + 1].isEmpty()) throw new IllegalStateException("Cannot set default namespace for elements in no namespace");
            b.append("=\"");
            escape(ns[i * 2 + 1], '"');
            b.append('"');
        }
        depth++;
        if (depth == indent.length) { indent = Arrays.copyOf(indent, depth * 2); ends = Arrays.copyOf(ends, depth * 2 + 1); stack = Arrays.copyOf(stack, depth * 6); }
        indent[depth] = indent[depth - 1];
        ends[depth + 1] = ends[depth];
        b.append(empty ? " />" : ">");
    }
    private void line(int depth) { b.append("\r\n"); for (int i = 0; i < depth; i++) b.append("  "); }

    @Override public void setPrefix(String prefix, String namespace) throws IOException {
        close(false);
        declare(prefix == null ? "" : prefix, namespace == null ? "" : namespace);
        done();
    }
    private void declare(String prefix, String namespace) {
        if (prefix.equals(find(namespace, true))) return;
        int i = ends[depth + 1]++ * 2;
        if (i == ns.length) ns = Arrays.copyOf(ns, i * 2);
        ns[i] = prefix; ns[i + 1] = namespace;
    }
    /** The prefix that stands for a namespace here, or null. */
    private String find(String namespace, boolean unprefixed) {
        int n = ends[depth + 1];
        for (int i = n - 1; i >= 0; i--) {
            String p = ns[i * 2];
            if (!ns[i * 2 + 1].equals(namespace) || p.isEmpty() && !unprefixed) continue;
            int j = i + 1;
            while (j < n && !ns[j * 2].equals(p)) j++;
            if (j == n) return p;
        }
        return null;
    }
    @Override public String getPrefix(String namespace, boolean generatePrefix) { return prefix(namespace, false, generatePrefix); }
    private String prefix(String namespace, boolean unprefixed, boolean make) {
        String p = find(namespace, unprefixed);
        if (p != null || !make) return p;
        p = "";
        if (!namespace.isEmpty()) {
            boolean taken = true;
            while (taken) { p = "n" + auto++; taken = false; for (int i = 0; i < ends[depth + 1]; i++) if (ns[i * 2].equals(p)) taken = true; }
        }
        declare(p, namespace);
        return p;
    }

    @Override public XmlSerializer startTag(String namespace, String name) throws IOException {
        close(false);
        if (indent[depth]) line(depth);
        String p = namespace == null ? "" : prefix(namespace, true, true);
        int e = depth * 3;
        stack[e] = namespace; stack[e + 1] = p; stack[e + 2] = name;
        b.append('<');
        if (!p.isEmpty()) b.append(p).append(':');
        b.append(name);
        pending = true;
        return done();
    }
    @Override public XmlSerializer attribute(String namespace, String name, String value) throws IOException {
        if (!pending) throw new IllegalStateException("illegal position for attribute");
        String p = namespace == null || namespace.isEmpty() ? "" : prefix(namespace, false, true);
        char q = value.indexOf('"') < 0 ? '"' : '\'';
        b.append(' ');
        if (!p.isEmpty()) b.append(p).append(':');
        b.append(name).append('=').append(q);
        escape(value, q);
        b.append(q);
        return done();
    }
    @Override public XmlSerializer endTag(String namespace, String name) throws IOException {
        int d = pending ? depth : depth - 1, e = d * 3;
        if (d < 0 || (namespace == null ? stack[e] != null : !namespace.equals(stack[e])) || !stack[e + 2].equals(name)) throw new IllegalArgumentException("</{" + namespace + "}" + name + "> does not match start");
        if (pending) close(true);
        else {
            if (indent[depth]) line(d);
            b.append("</");
            if (!stack[e + 1].isEmpty()) b.append(stack[e + 1]).append(':');
            b.append(name).append('>');
        }
        depth = d;
        ends[d + 1] = ends[d];
        return done();
    }

    @Override public XmlSerializer text(String text) throws IOException {
        int n = text.length();
        close(false);
        indent[depth] = false;
        if (n > 0) escape(text, (char) 0);
        return done();
    }
    @Override public XmlSerializer text(char[] buf, int start, int len) throws IOException { return text(new String(buf, start, len)); }
    @Override public void cdsect(String text) throws IOException {
        close(false);
        text = text.replace("]]>", "]]]]><![CDATA[>");
        b.append("<![CDATA[");
        for (int i = 0, n = text.length(), odd; i < n; i = odd) {
            odd = odd(text, i, false);
            b.append(text, i, odd);
            if (odd == n) break;
            char c = text.charAt(odd);
            if (c >= 0x7f && c < 0xd800 || c >= 0xe000 && c < 0xfffe) { b.append(c); odd++; continue; }
            // There are no references within CDATA.
            b.append("]]>");
            odd = number(text, odd);
            b.append("<![CDATA[");
        }
        b.append("]]>");
        done();
    }
    @Override public void entityRef(String text) throws IOException { put("&", text, ";"); }
    @Override public void processingInstruction(String text) throws IOException { put("<?", text, "?>"); }
    @Override public void comment(String text) throws IOException { put("<!--", text, "-->"); }
    @Override public void docdecl(String text) throws IOException { put("<!DOCTYPE", text, ">"); }
    @Override public void ignorableWhitespace(String text) throws IOException { text(text); }
    private void put(String before, String text, String after) throws IOException { close(false); b.append(before).append(text).append(after); done(); }

    /** The next character of s that cannot stand as it is: in CDATA (!markup) only those that XML does not have, or that are not ASCII. */
    private int odd(String s, int from, boolean markup) { return azz.Scan.find(s, from, s.length(), 0xffffd9ffL | (markup ? PullParser.low("&<>\"'") | 1L << '\n' | 1L << '\r' | 1L << '\t' : 0), 1L << 63, !unicode || !markup); }
    /** Writes text, or the value of an attribute between the quotes q. */
    private void escape(String s, char q) {
        for (int i = 0, n = s.length(); i < n; i++) {
            int odd = unicode ? surrogate(s, i, odd(s, i, true)) : odd(s, i, true);
            b.append(s, i, odd);
            if (odd == n) return;
            i = odd;
            char c = s.charAt(i);
            if (c == '&') b.append("&amp;");
            else if (c == '<') b.append("&lt;");
            else if (c == '>') b.append("&gt;");
            else if (c == '"' || c == '\'') { if (c != q) b.append(c); else b.append(c == '"' ? "&quot;" : "&apos;"); }
            else if ((c == '\n' || c == '\r' || c == '\t') && q == 0 || c == 0x7f && unicode) b.append(c);
            else i = number(s, i) - 1;
        }
    }
    /** The first half of a pair, or a character that is none, in s[from .. to), or `to`. */
    private static int surrogate(String s, int from, int to) {
        if (azz.Scan.find(s, from, to, 0, 0, true) == to) return to;
        for (int i = from; i < to; i++) { char c = s.charAt(i); if (c >= 0xd800 && (c < 0xe000 || c >= 0xfffe)) return i; }
        return to;
    }
    /** Writes the character at i as a number, and returns the index behind it. */
    private int number(String s, int i) {
        char c = s.charAt(i);
        int code = c;
        if (Character.isHighSurrogate(c) && i + 1 < s.length()) {
            char d = s.charAt(++i);
            if (!Character.isLowSurrogate(d)) throw new IllegalArgumentException("Bad surrogate pair (U+" + Integer.toHexString(c) + " U+" + Integer.toHexString(d) + ")");
            code = Character.toCodePoint(c, d);
        } else if (c < ' ' && c != '\n' && c != '\r' && c != '\t' || c >= 0xd800 && c < 0xe000 || c >= 0xfffe) throw new IllegalArgumentException("Illegal character (U+" + Integer.toHexString(c) + ")");
        b.append("&#").append(code).append(';');
        return i + 1;
    }

    @Override public int getDepth() { return pending ? depth + 1 : depth; }
    @Override public String getName() { return getDepth() == 0 ? null : stack[getDepth() * 3 - 1]; }
    @Override public String getNamespace() { return getDepth() == 0 ? null : stack[getDepth() * 3 - 3]; }
    @Override public boolean getFeature(String name) { return INDENT.equals(name) && indent[depth]; }
    @Override public void setFeature(String name, boolean state) { if (!INDENT.equals(name)) throw new RuntimeException("Unsupported Feature"); indent[depth] = state; }
    @Override public Object getProperty(String name) { return null; }
    @Override public void setProperty(String name, Object value) { throw new RuntimeException("Unsupported property"); }
}
