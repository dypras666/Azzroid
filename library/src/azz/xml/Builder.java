package azz.xml;

import java.util.ArrayList;
import org.w3c.dom.Node;
import org.xml.sax.Attributes;
import org.xml.sax.Locator;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.ext.DefaultHandler2;

/** Makes a tree of what a reader tells: in a document, or inside of a node in front of one of its children. */
final class Builder extends DefaultHandler2 {
    private final Tree.Doc doc;
    private Tree.Any at;
    private final Tree.Any top;
    private final Node before;
    boolean comments = true, sections = true, references;
    private final StringBuilder text = new StringBuilder();
    private Tree.Type type;
    private boolean inType, inSection;
    private Locator place;
    /** Prefixes and namespaces that were declared for the next element. */
    private final ArrayList<String> declared = new ArrayList<>();

    Builder(Tree.Any top, Node before) { doc = top.doc; this.top = at = top; this.before = before; }

    private void add(Tree.Any n) { if (at == top && before != null) at.insertBefore(n, before); else if (at == top) at.appendChild(n); else at.put(n, at.kids().size()); }
    /** Text comes in pieces. */
    private void flush() {
        if (text.length() == 0) return;
        String s = text.toString();
        text.setLength(0);
        // Whatever a document has between its elements is no part of the tree.
        if (at != doc) add(inSection && sections ? new Tree.Section(doc, s) : new Tree.Words(doc, s));
    }
    @Override public void setDocumentLocator(Locator l) { place = l; }
    @Override public void endDocument() {
        flush();
        if (at != doc || !(place instanceof SaxReader.Place)) return;
        PullParser p = ((SaxReader.Place) place).parser();
        if (p.version != null) doc.xml = p.version;
        doc.standalone = p.standalone != null && p.standalone;
        doc.input = p.encoding;
        doc.declared = p.declared;
        doc.address = place.getSystemId();
    }
    @Override public void startPrefixMapping(String prefix, String ns) { declared.add(prefix); declared.add(ns); }
    @Override public void startElement(String ns, String local, String full, Attributes a) {
        flush();
        boolean aware = local != null && !local.isEmpty();
        Tree.Elem e = new Tree.Elem(doc);
        named(e, aware, ns, local, full);
        for (int i = 0, n = a.getLength(); i < n; i++) {
            Tree.Att x = new Tree.Att(doc);
            String q = a.getQName(i), l = a.getLocalName(i);
            boolean declares = q.equals("xmlns") || q.startsWith("xmlns:");
            named(x, aware, declares ? Tree.XMLNS : a.getURI(i), declares ? q.substring(q.indexOf(':') + 1) : l, q);
            x.value = a.getValue(i);
            x.id = "ID".equals(a.getType(i));
            x.given = !(a instanceof Attributes2) || ((Attributes2) a).isSpecified(i);
            x.owner = e;
            e.atts.add(x);
        }
        for (int i = 0; i < declared.size(); i += 2) {
            String q = declared.get(i).isEmpty() ? "xmlns" : "xmlns:" + declared.get(i);
            if (e.at(q) == null) e.setAttributeNS(Tree.XMLNS, q, declared.get(i + 1));
        }
        declared.clear();
        add(e);
        at = e;
    }
    private static void named(Tree.Named n, boolean aware, String ns, String local, String full) {
        int c = aware ? full.indexOf(':') : -1;
        n.full = full;
        if (!aware) return;
        n.ns = ns == null || ns.isEmpty() ? null : ns;
        n.prefix = c < 0 ? null : full.substring(0, c);
        n.local = local == null || local.isEmpty() ? full.substring(c + 1) : local;
    }
    @Override public void endElement(String ns, String local, String full) { flush(); at = at.parent; }
    @Override public void characters(char[] c, int from, int n) { text.append(c, from, n); }
    @Override public void ignorableWhitespace(char[] c, int from, int n) { characters(c, from, n); }
    @Override public void processingInstruction(String target, String data) { if (inType) return; flush(); add(new Tree.Order(doc, target, data)); }
    @Override public void comment(char[] c, int from, int n) { if (inType || !comments) return; flush(); add(new Tree.Note(doc, new String(c, from, n))); }
    @Override public void startCDATA() { if (sections) flush(); inSection = true; }
    @Override public void endCDATA() { if (sections) { if (text.length() == 0 && at != doc) add(new Tree.Section(doc, "")); flush(); } inSection = false; }

    private static boolean outside(String name) { return name.equals("[dtd]") || name.startsWith("%"); }
    @Override public void startEntity(String name) { if (inType || !references || outside(name)) return; flush(); Tree.Reference r = new Tree.Reference(doc, name); add(r); at = r; }
    @Override public void endEntity(String name) { if (inType || !references || outside(name)) return; flush(); at = at.parent; }
    @Override public void skippedEntity(String name) { if (inType || outside(name)) return; flush(); if (at != doc) add(new Tree.Reference(doc, name)); }

    @Override public void startDTD(String name, String publicId, String systemId) { inType = true; type = new Tree.Type(doc, name, publicId, systemId); if (at == doc && doc.getDoctype() == null) add(type); }
    @Override public void endDTD() { inType = false; }
    private void entity(String name, String publicId, String systemId, String notation) { if (type != null && !name.startsWith("%")) type.entities.add(new Tree.Other(doc, true, name, publicId, systemId, notation)); }
    @Override public void internalEntityDecl(String name, String value) { entity(name, null, null, null); }
    @Override public void externalEntityDecl(String name, String publicId, String systemId) { entity(name, publicId, systemId, null); }
    @Override public void unparsedEntityDecl(String name, String publicId, String systemId, String notation) { entity(name, publicId, systemId, notation); }
    @Override public void notationDecl(String name, String publicId, String systemId) { if (type != null && type.getNotations().getNamedItem(name) == null) type.notations.add(new Tree.Other(doc, false, name, publicId, systemId, null)); }
}
