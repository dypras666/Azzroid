package azz.xml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.w3c.dom.*;

/** Documents as trees of nodes. */
public final class Tree {
    private Tree() { }
    static final String XML = PullParser.XML, XMLNS = PullParser.XMLNS;

    static DOMException bad(short code, String why) { return new DOMException(code, why); }
    static DOMException place(String why) { return bad(DOMException.HIERARCHY_REQUEST_ERR, why); }

    // ---- what all nodes have ------------------------------------------------------------------

    abstract static class Any implements Node {
        /** The document that it belongs to; a document belongs to itself. */
        Doc doc;
        Any parent;
        /** Its place among the children of the parent. */
        int index;
        private ArrayList<Any> kids;
        private HashMap<String, Object[]> data;

        Any(Doc doc) { this.doc = doc; }
        final List<Any> kids() { return kids == null ? Collections.<Any>emptyList() : kids; }
        boolean holds() { return false; }
        /** The same without the children, for a document. */
        abstract Any copy(Doc to);
        void changed() { if (doc != null) doc.version++; }

        @Override public String getNodeValue() { return null; }
        @Override public void setNodeValue(String value) { }
        @Override public Node getParentNode() { return parent; }
        @Override public NodeList getChildNodes() {
            return new NodeList() {
                @Override public Node item(int i) { return i < 0 || i >= kids().size() ? null : kids().get(i); }
                @Override public int getLength() { return kids().size(); }
            };
        }
        @Override public Node getFirstChild() { return kids().isEmpty() ? null : kids().get(0); }
        @Override public Node getLastChild() { return kids().isEmpty() ? null : kids().get(kids().size() - 1); }
        private Node beside(int by) { return parent == null || index + by < 0 || index + by >= parent.kids().size() ? null : parent.kids().get(index + by); }
        @Override public Node getPreviousSibling() { return beside(-1); }
        @Override public Node getNextSibling() { return beside(1); }
        @Override public NamedNodeMap getAttributes() { return null; }
        @Override public boolean hasAttributes() { return false; }
        @Override public Document getOwnerDocument() { return doc; }
        @Override public boolean hasChildNodes() { return !kids().isEmpty(); }

        /** Whether c may become a child; `old` is the one that it takes the place of. */
        void check(Any c, Any old) {
            if (!holds()) throw place("a " + getNodeName() + " has no children");
            if (c.doc != doc && !(c instanceof Type && c.doc == null)) throw bad(DOMException.WRONG_DOCUMENT_ERR, "the node belongs to another document");
            if (c instanceof Doc || c instanceof Att || c instanceof Other || c instanceof Type && !(this instanceof Doc)) throw place(c.getNodeName() + " cannot be a child of " + getNodeName());
            for (Any p = this; p != null; p = c.kids == null ? null : p.parent) if (p == c) throw place("a node cannot be put into itself");
        }
        final void put(Any c, int at) {
            if (kids == null) kids = new ArrayList<>(4);
            kids.add(at, c);
            c.parent = this;
            c.doc = doc;
            for (int i = at; i < kids.size(); i++) kids.get(i).index = i;
            changed();
        }
        final void drop(Any c) {
            kids.remove(c.index);
            for (int i = c.index; i < kids.size(); i++) kids.get(i).index = i;
            c.parent = null;
            c.index = 0;
            changed();
        }
        private Any child(Node n) { if (n == null || n.getParentNode() != this) throw bad(DOMException.NOT_FOUND_ERR, "the node is not a child of this one"); return (Any) n; }
        private static Any ours(Node n) { if (n == null) throw new NullPointerException("node == null"); if (n instanceof Any) return (Any) n; throw bad(DOMException.WRONG_DOCUMENT_ERR, "the node belongs to another document"); }

        private Node insert(Any c, int at, Any old) {
            if (c instanceof Fragment) {
                if (!holds()) throw place("a " + getNodeName() + " has no children");
                List<Any> all = new ArrayList<>(c.kids());
                for (Any x : all) check(x, old);
                if (this instanceof Doc) { int n = 0; for (Any x : all) if (x instanceof Elem) n++; if (n > 1) throw place("a document has one element"); }
                for (Any x : all) { c.drop(x); put(x, at++); }
                return c;
            }
            check(c, old);
            if (c.parent != null) { if (c.parent == this && c.index < at) at--; c.parent.drop(c); }
            put(c, at);
            return c;
        }
        @Override public Node insertBefore(Node child, Node ref) {
            Any c = ours(child);
            int at = ref == null ? kids().size() : child(ref).index;
            return c == ref ? c : insert(c, at, null);
        }
        @Override public Node appendChild(Node child) { return insertBefore(child, null); }
        @Override public Node replaceChild(Node child, Node old) {
            Any c = ours(child), o = child(old);
            if (c == o) return o;
            int at = o.index;
            insert(c, at, o);
            drop(o);
            return o;
        }
        @Override public Node removeChild(Node old) { Any c = child(old); drop(c); return c; }

        /** With all that is in it. */
        final Any whole(Doc to, short why) {
            Any c = copy(to);
            tell(why, c);
            for (Any k : kids()) c.put(k.whole(to, why), c.kids().size());
            return c;
        }
        @Override public Node cloneNode(boolean deep) {
            if (deep) return whole(doc, UserDataHandler.NODE_CLONED);
            Any c = copy(doc);
            tell(UserDataHandler.NODE_CLONED, c);
            return c;
        }
        @Override public void normalize() {
            for (int i = 0; i < kids().size(); ) {
                Any k = kids().get(i);
                if (k.getNodeType() == TEXT_NODE) {
                    Any before = i == 0 ? null : kids().get(i - 1);
                    if (((Chars) k).text.isEmpty()) { drop(k); continue; }
                    if (before != null && before.getNodeType() == TEXT_NODE) { ((Chars) before).text += ((Chars) k).text; drop(k); continue; }
                } else k.normalize();
                i++;
            }
        }
        @Override public boolean isSupported(String feature, String version) { return Maker.ONE.hasFeature(feature, version); }
        @Override public Object getFeature(String feature, String version) { return isSupported(feature, version) ? this : null; }
        @Override public String getNamespaceURI() { return null; }
        @Override public String getPrefix() { return null; }
        @Override public void setPrefix(String prefix) { throw bad(DOMException.NAMESPACE_ERR, getNodeName() + " cannot have a prefix"); }
        @Override public String getLocalName() { return null; }
        @Override public String getBaseURI() { return doc == null ? null : doc.address; }
        @Override public String getTextContent() { StringBuilder b = new StringBuilder(); text(b); return b.toString(); }
        final void text(StringBuilder b) { for (Any k : kids()) if (k instanceof Chars) { if (!(k instanceof Note)) b.append(((Chars) k).text); } else k.text(b); }
        @Override public void setTextContent(String s) {
            while (!kids().isEmpty()) drop(kids.get(kids.size() - 1));
            if (s != null && !s.isEmpty()) put(new Words(doc, s), 0);
        }

        @Override public boolean isSameNode(Node other) { return this == other; }
        /** Everything above it, the outermost first, and then the node itself. */
        private static List<Any> path(Any n) { List<Any> l = new ArrayList<>(); for (; n != null; n = n instanceof Att ? ((Att) n).owner : n.parent) l.add(n); Collections.reverse(l); return l; }
        @Override public short compareDocumentPosition(Node other) {
            if (other == this) return 0;
            if (!(other instanceof Any)) throw bad(DOMException.NOT_SUPPORTED_ERR, "the node is of another kind of tree");
            List<Any> a = path(this), b = path((Any) other);
            if (a.get(0) != b.get(0)) return DOCUMENT_POSITION_DISCONNECTED | DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC | DOCUMENT_POSITION_PRECEDING;
            int i = 0;
            while (i < a.size() && i < b.size() && a.get(i) == b.get(i)) i++;
            if (i == a.size()) return DOCUMENT_POSITION_CONTAINED_BY | DOCUMENT_POSITION_FOLLOWING;
            if (i == b.size()) return DOCUMENT_POSITION_CONTAINS | DOCUMENT_POSITION_PRECEDING;
            Any x = a.get(i), y = b.get(i);
            // Attributes stand in front of the children.
            if (x instanceof Att && y instanceof Att) { List<Att> l = ((Att) x).owner.atts; return (short) (DOCUMENT_POSITION_IMPLEMENTATION_SPECIFIC | (l.indexOf(y) < l.indexOf(x) ? DOCUMENT_POSITION_PRECEDING : DOCUMENT_POSITION_FOLLOWING)); }
            if (x instanceof Att != y instanceof Att) return y instanceof Att ? DOCUMENT_POSITION_PRECEDING : DOCUMENT_POSITION_FOLLOWING;
            return y.index < x.index ? DOCUMENT_POSITION_PRECEDING : DOCUMENT_POSITION_FOLLOWING;
        }
        /** The element whose declarations hold here. */
        private Elem around() { for (Any n = this instanceof Doc ? (Any) ((Doc) this).getDocumentElement() : this instanceof Att ? ((Att) this).owner : this; n != null; n = n.parent) if (n instanceof Elem) return (Elem) n; return null; }
        private static Elem above(Elem e) { for (Any n = e.parent; n != null; n = n.parent) if (n instanceof Elem) return (Elem) n; return null; }
        private static String look(Elem from, String prefix) {
            for (Elem e = from; e != null; e = above(e)) {
                if (e.ns != null && Objects.equals(e.prefix, prefix)) return e.ns;
                Att a = e.at(XMLNS, prefix == null ? "xmlns" : prefix);
                if (a != null) return a.value.isEmpty() ? null : a.value;
            }
            return null;
        }
        @Override public String lookupNamespaceURI(String prefix) { return look(around(), prefix); }
        @Override public boolean isDefaultNamespace(String ns) {
            for (Elem e = around(); e != null; e = above(e)) {
                if (e.prefix == null) return Objects.equals(ns, e.ns);
                Att a = e.at(XMLNS, "xmlns");
                if (a != null) return a.value.equals(ns);
            }
            return false;
        }
        @Override public String lookupPrefix(String ns) {
            if (ns == null) return null;
            Elem from = around();
            for (Elem e = from; e != null; e = above(e)) {
                if (ns.equals(e.ns) && e.prefix != null && ns.equals(look(from, e.prefix))) return e.prefix;
                for (Att a : e.atts) if ("xmlns".equals(a.prefix) && a.value.equals(ns) && ns.equals(look(from, a.local))) return a.local;
            }
            return null;
        }
        @Override public boolean isEqualNode(Node o) {
            if (o == this) return true;
            if (o == null || o.getNodeType() != getNodeType() || !Objects.equals(getNodeName(), o.getNodeName()) || !Objects.equals(getLocalName(), o.getLocalName()) || !Objects.equals(getNamespaceURI(), o.getNamespaceURI())
                    || !Objects.equals(getPrefix(), o.getPrefix()) || !Objects.equals(getNodeValue(), o.getNodeValue())) return false;
            NamedNodeMap a = getAttributes(), b = o.getAttributes();
            if (a != null) {
                if (b == null || a.getLength() != b.getLength()) return false;
                for (int i = 0; i < a.getLength(); i++) { Node x = a.item(i), y = x.getLocalName() == null ? b.getNamedItem(x.getNodeName()) : b.getNamedItemNS(x.getNamespaceURI(), x.getLocalName()); if (y == null || !x.isEqualNode(y)) return false; }
            }
            NodeList l = o.getChildNodes();
            if (l.getLength() != kids().size()) return false;
            for (int i = 0; i < l.getLength(); i++) if (!kids().get(i).isEqualNode(l.item(i))) return false;
            return true;
        }
        @Override public Object setUserData(String key, Object value, UserDataHandler handler) {
            if (data == null) data = new HashMap<>();
            Object[] old = value == null ? data.remove(key) : data.put(key, new Object[] {value, handler});
            return old == null ? null : old[0];
        }
        @Override public Object getUserData(String key) { Object[] x = data == null ? null : data.get(key); return x == null ? null : x[0]; }
        final void tell(short what, Node to) { if (data != null) for (Map.Entry<String, Object[]> e : new ArrayList<>(data.entrySet())) if (e.getValue()[1] != null) ((UserDataHandler) e.getValue()[1]).handle(what, e.getKey(), e.getValue()[0], this, to); }
        @Override public String toString() { return "[" + getNodeName() + ": " + getNodeValue() + "]"; }
    }

    // ---- elements and attributes --------------------------------------------------------------

    static boolean name(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0, c; i < s.length(); i += Character.charCount(c)) {
            c = s.codePointAt(i);
            boolean first = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == ':' || c >= 0xc0 && c < 0xd800 && c != 0xd7 && c != 0xf7 && c != 0x37e && !(c >= 0x300 && c < 0x370) && !(c >= 0x2000 && c < 0x2070 && c != 0x200c && c != 0x200d) && !(c >= 0x2190 && c < 0x2c00) && !(c >= 0x2ff0 && c < 0x3001) || c >= 0xf900 && c < 0xfffe || c >= 0x10000 && c < 0xf0000;
            if (!first && (i == 0 || !(c >= '0' && c <= '9' || c == '-' || c == '.' || c == 0xb7 || c >= 0x300 && c < 0x370 || c == 0x203f || c == 0x2040))) return false;
        }
        return true;
    }

    abstract static class Named extends Any {
        String ns, prefix, local, full;
        Named(Doc doc) { super(doc); }
        /** By a method without namespaces. */
        final void name(String name) { if (!Tree.name(name)) throw bad(DOMException.INVALID_CHARACTER_ERR, name); ns = prefix = local = null; full = name; }
        final void name(String space, String name) {
            if (!Tree.name(name)) throw bad(DOMException.INVALID_CHARACTER_ERR, String.valueOf(name));
            int c = name.indexOf(':');
            check(space, c < 0 ? null : name.substring(0, c), name.substring(c + 1), name);
        }
        private void check(String space, String p, String l, String name) {
            boolean none = space == null;
            if (!none && space.isEmpty()) space = null;
            boolean declares = "xmlns".equals(p) || name.equals("xmlns");
            if (p != null && (p.isEmpty() || none || p.equals("xml") && !XML.equals(space)) || !Tree.name(l) || l.indexOf(':') >= 0 || declares != XMLNS.equals(space)) throw bad(DOMException.NAMESPACE_ERR, name);
            ns = space; prefix = p; local = l; full = name;
        }
        final void as(Named o) { ns = o.ns; prefix = o.prefix; local = o.local; full = o.full; }
        final boolean is(String space, String name) { return Objects.equals(ns, space == null || space.isEmpty() ? null : space) && (local == null ? full : local).equals(name); }
        @Override public final String getNodeName() { return full; }
        @Override public final String getNamespaceURI() { return ns; }
        @Override public final String getPrefix() { return prefix; }
        @Override public final String getLocalName() { return local; }
        @Override public final void setPrefix(String p) {
            if (p != null && p.isEmpty()) p = null;
            if (local == null || p != null && !Tree.name(p)) throw bad(local == null ? DOMException.NAMESPACE_ERR : DOMException.INVALID_CHARACTER_ERR, String.valueOf(p));
            check(ns, p, local, p == null ? local : p + ":" + local);
            changed();
        }
    }

    static final class Att extends Named implements Attr {
        Elem owner;
        String value = "";
        boolean given = true, id;
        Att(Doc doc) { super(doc); }
        @Override Any copy(Doc to) { Att a = new Att(to); a.as(this); a.value = value; a.id = id; return a; }
        @Override public short getNodeType() { return ATTRIBUTE_NODE; }
        @Override public String getName() { return full; }
        @Override public String getValue() { return value; }
        @Override public void setValue(String v) { value = v == null ? "" : v; given = true; }
        @Override public String getNodeValue() { return value; }
        @Override public void setNodeValue(String v) { setValue(v); }
        @Override public String getTextContent() { return value; }
        @Override public void setTextContent(String v) { setValue(v); }
        @Override public Node getParentNode() { return null; }
        @Override public boolean getSpecified() { return given; }
        @Override public Element getOwnerElement() { return owner; }
        @Override public TypeInfo getSchemaTypeInfo() { return UNKNOWN; }
        @Override public boolean isId() { return id; }
        @Override public String toString() { return full + "=\"" + value + "\""; }
    }
    private static final TypeInfo UNKNOWN = new TypeInfo() {
        @Override public String getTypeName() { return null; }
        @Override public String getTypeNamespace() { return null; }
        @Override public boolean isDerivedFrom(String ns, String name, int how) { return false; }
    };

    static final class Elem extends Named implements Element {
        final ArrayList<Att> atts = new ArrayList<>(2);
        Elem(Doc doc) { super(doc); }
        @Override boolean holds() { return true; }
        @Override Any copy(Doc to) { Elem e = new Elem(to); e.as(this); for (Att a : atts) { Att b = (Att) a.copy(to); b.given = a.given; b.owner = e; e.atts.add(b); } return e; }
        Att at(String name) { for (Att a : atts) if (a.full.equals(name)) return a; return null; }
        Att at(String ns, String name) { for (Att a : atts) if (a.is(ns, name)) return a; return null; }
        private Att add(Att a) { a.owner = this; atts.add(a); return a; }
        Att set(Attr n, boolean spaces) {
            if (!(n instanceof Att) || ((Att) n).doc != doc) throw bad(DOMException.WRONG_DOCUMENT_ERR, "the attribute belongs to another document");
            Att a = (Att) n;
            if (a.owner == this) return a;
            if (a.owner != null) throw bad(DOMException.INUSE_ATTRIBUTE_ERR, "the attribute belongs to an element");
            Att old = spaces && a.local != null ? at(a.ns, a.local) : at(a.full);
            if (old == null) add(a); else { atts.set(atts.indexOf(old), a); a.owner = this; old.owner = null; }
            return old;
        }
        Att remove(Att a) { if (a == null || a.owner != this) throw bad(DOMException.NOT_FOUND_ERR, "there is no such attribute"); atts.remove(a); a.owner = null; return a; }
        @Override public short getNodeType() { return ELEMENT_NODE; }
        @Override public String getTagName() { return full; }
        @Override public NamedNodeMap getAttributes() { return new Atts(this); }
        @Override public boolean hasAttributes() { return !atts.isEmpty(); }
        @Override public String getAttribute(String name) { Att a = at(name); return a == null ? "" : a.value; }
        @Override public String getAttributeNS(String ns, String name) { Att a = at(ns, name); return a == null ? "" : a.value; }
        @Override public void setAttribute(String name, String value) { Att a = at(name); if (a == null) { a = new Att(doc); a.name(name); add(a); } a.setValue(value); }
        @Override public void setAttributeNS(String ns, String name, String value) {
            Att a = new Att(doc);
            a.name(ns, name);
            Att old = at(ns, a.local);
            if (old != null) old.as(a); else old = add(a);
            old.setValue(value);
        }
        @Override public void removeAttribute(String name) { Att a = at(name); if (a != null) remove(a); }
        @Override public void removeAttributeNS(String ns, String name) { Att a = at(ns, name); if (a != null) remove(a); }
        @Override public Attr getAttributeNode(String name) { return at(name); }
        @Override public Attr getAttributeNodeNS(String ns, String name) { return at(ns, name); }
        @Override public Attr setAttributeNode(Attr a) { return set(a, false); }
        @Override public Attr setAttributeNodeNS(Attr a) { return set(a, true); }
        @Override public Attr removeAttributeNode(Attr a) { return remove(a instanceof Att ? (Att) a : null); }
        @Override public boolean hasAttribute(String name) { return at(name) != null; }
        @Override public boolean hasAttributeNS(String ns, String name) { return at(ns, name) != null; }
        @Override public NodeList getElementsByTagName(String name) { return new Found(this, null, name, false); }
        @Override public NodeList getElementsByTagNameNS(String ns, String name) { return new Found(this, ns, name, true); }
        @Override public TypeInfo getSchemaTypeInfo() { return UNKNOWN; }
        private static void id(Att a, boolean is) { if (a == null) throw bad(DOMException.NOT_FOUND_ERR, "there is no such attribute"); a.id = is; }
        @Override public void setIdAttribute(String name, boolean is) { id(at(name), is); }
        @Override public void setIdAttributeNS(String ns, String name, boolean is) { id(at(ns, name), is); }
        @Override public void setIdAttributeNode(Attr a, boolean is) { id(a instanceof Att && ((Att) a).owner == this ? (Att) a : null, is); }
    }

    private static final class Atts implements NamedNodeMap {
        private final Elem e;
        Atts(Elem e) { this.e = e; }
        private static Attr attribute(Node n) { if (n instanceof Attr) return (Attr) n; throw place("only attributes belong here"); }
        @Override public Node getNamedItem(String name) { return e.at(name); }
        @Override public Node setNamedItem(Node n) { return e.set(attribute(n), false); }
        @Override public Node removeNamedItem(String name) { return e.remove(e.at(name)); }
        @Override public Node item(int i) { return i < 0 || i >= e.atts.size() ? null : e.atts.get(i); }
        @Override public int getLength() { return e.atts.size(); }
        @Override public Node getNamedItemNS(String ns, String name) { return e.at(ns, name); }
        @Override public Node setNamedItemNS(Node n) { return e.set(attribute(n), true); }
        @Override public Node removeNamedItemNS(String ns, String name) { return e.remove(e.at(ns, name)); }
    }

    /** All elements of a name below a node, always as they are now. They are only looked for again when the document has changed. */
    private static final class Found implements NodeList {
        private final Any root;
        private final String ns, name;
        private final boolean spaces;
        private long version = -1;
        private final ArrayList<Node> all = new ArrayList<>();
        Found(Any root, String ns, String name, boolean spaces) { this.root = root; this.ns = ns != null && ns.isEmpty() ? null : ns; this.name = name; this.spaces = spaces; }
        private boolean fits(Elem e) {
            if (!spaces) return name.equals("*") || e.full.equals(name);
            return ("*".equals(ns) || Objects.equals(ns, e.ns)) && (name.equals("*") || name.equals(e.local));
        }
        private ArrayList<Node> all() {
            if (version == root.doc.version) return all;
            all.clear();
            version = root.doc.version;
            for (Any n = root; ; ) {
                if (!n.kids().isEmpty()) n = n.kids().get(0);
                else { while (n != root && n.index + 1 >= n.parent.kids().size()) n = n.parent; if (n == root) return all; n = n.parent.kids().get(n.index + 1); }
                if (n instanceof Elem && fits((Elem) n)) all.add(n);
            }
        }
        @Override public Node item(int i) { ArrayList<Node> l = all(); return i < 0 || i >= l.size() ? null : l.get(i); }
        @Override public int getLength() { return all().size(); }
    }

    // ---- text and the like --------------------------------------------------------------------

    abstract static class Chars extends Any implements CharacterData {
        String text;
        Chars(Doc doc, String text) { super(doc); this.text = text == null ? "" : text; }
        @Override public String getNodeValue() { return text; }
        @Override public void setNodeValue(String s) { setData(s); }
        @Override public String getTextContent() { return text; }
        @Override public void setTextContent(String s) { setData(s); }
        @Override public String getData() { return text; }
        @Override public void setData(String s) { text = s == null ? "" : s; }
        @Override public int getLength() { return text.length(); }
        final int end(int from, int n) { if (from < 0 || from > text.length() || n < 0) throw bad(DOMException.INDEX_SIZE_ERR, from + ", " + n + " of " + text.length()); return Math.min(text.length(), n > text.length() - from ? text.length() : from + n); }
        @Override public String substringData(int from, int n) { return text.substring(from, end(from, n)); }
        @Override public void appendData(String s) { text += s; }
        @Override public void insertData(int at, String s) { replaceData(at, 0, s); }
        @Override public void deleteData(int from, int n) { replaceData(from, n, ""); }
        @Override public void replaceData(int from, int n, String s) { int to = end(from, n); text = text.substring(0, from) + s + text.substring(to); }
    }
    static class Words extends Chars implements Text {
        Words(Doc doc, String text) { super(doc, text); }
        @Override Any copy(Doc to) { return new Words(to, text); }
        @Override public short getNodeType() { return TEXT_NODE; }
        @Override public String getNodeName() { return "#text"; }
        @Override public Text splitText(int at) {
            // Text also if this is a CDATA section.
            Words rest = new Words(doc, text.substring(at, end(at, text.length())));
            text = text.substring(0, at);
            if (parent != null) parent.put(rest, index + 1);
            return rest;
        }
        @Override public boolean isElementContentWhitespace() { return false; }
        /** The first of the texts that nothing stands between. */
        private Any first() { Any n = this; while (n.index > 0 && n.parent != null && n.parent.kids().get(n.index - 1) instanceof Words) n = n.parent.kids().get(n.index - 1); return n; }
        @Override public String getWholeText() { StringBuilder b = new StringBuilder(); for (Node n = first(); n instanceof Words; n = n.getNextSibling()) b.append(((Words) n).text); return b.toString(); }
        @Override public Text replaceWholeText(String s) {
            for (Node n = first(), next; n instanceof Words; n = next) { next = n.getNextSibling(); if (n != this || s == null || s.isEmpty()) { if (((Any) n).parent != null) ((Any) n).parent.drop((Any) n); } }
            if (s == null || s.isEmpty()) return null;
            text = s;
            return this;
        }
    }
    static final class Section extends Words implements CDATASection {
        Section(Doc doc, String text) { super(doc, text); }
        @Override Any copy(Doc to) { return new Section(to, text); }
        @Override public short getNodeType() { return CDATA_SECTION_NODE; }
        @Override public String getNodeName() { return "#cdata-section"; }
    }
    static final class Note extends Chars implements Comment {
        Note(Doc doc, String text) { super(doc, text); }
        @Override Any copy(Doc to) { return new Note(to, text); }
        @Override public short getNodeType() { return COMMENT_NODE; }
        @Override public String getNodeName() { return "#comment"; }
    }
    static final class Order extends Any implements ProcessingInstruction {
        private final String target;
        private String data;
        Order(Doc doc, String target, String data) { super(doc); this.target = target; this.data = data == null ? "" : data; }
        @Override Any copy(Doc to) { return new Order(to, target, data); }
        @Override public short getNodeType() { return PROCESSING_INSTRUCTION_NODE; }
        @Override public String getNodeName() { return target; }
        @Override public String getNodeValue() { return data; }
        @Override public void setNodeValue(String s) { setData(s); }
        @Override public String getTextContent() { return data; }
        @Override public void setTextContent(String s) { setData(s); }
        @Override public String getTarget() { return target; }
        @Override public String getData() { return data; }
        @Override public void setData(String s) { data = s == null ? "" : s; }
    }
    static final class Reference extends Any implements EntityReference {
        private final String name;
        Reference(Doc doc, String name) { super(doc); this.name = name; }
        @Override boolean holds() { return true; }
        @Override Any copy(Doc to) { return new Reference(to, name); }
        @Override public short getNodeType() { return ENTITY_REFERENCE_NODE; }
        @Override public String getNodeName() { return name; }
    }
    static final class Fragment extends Any implements DocumentFragment {
        Fragment(Doc doc) { super(doc); }
        @Override boolean holds() { return true; }
        @Override Any copy(Doc to) { return new Fragment(to); }
        @Override public short getNodeType() { return DOCUMENT_FRAGMENT_NODE; }
        @Override public String getNodeName() { return "#document-fragment"; }
    }

    // ---- the document type --------------------------------------------------------------------

    /** An entity or a notation of the document type. */
    static final class Other extends Any implements Entity, Notation {
        private final String name, publicId, systemId, notation;
        private final boolean entity;
        Other(Doc doc, boolean entity, String name, String publicId, String systemId, String notation) { super(doc); this.entity = entity; this.name = name; this.publicId = publicId; this.systemId = systemId; this.notation = notation; }
        @Override Any copy(Doc to) { return new Other(to, entity, name, publicId, systemId, notation); }
        @Override public short getNodeType() { return entity ? ENTITY_NODE : NOTATION_NODE; }
        @Override public String getNodeName() { return name; }
        @Override public String getPublicId() { return publicId; }
        @Override public String getSystemId() { return systemId; }
        @Override public String getNotationName() { return notation; }
        @Override public String getInputEncoding() { return null; }
        @Override public String getXmlEncoding() { return null; }
        @Override public String getXmlVersion() { return null; }
    }
    private static final class Fixed implements NamedNodeMap {
        private final List<Other> all;
        Fixed(List<Other> all) { this.all = all; }
        private static DOMException no() { return bad(DOMException.NO_MODIFICATION_ALLOWED_ERR, "the document type cannot be changed"); }
        @Override public Node getNamedItem(String name) { for (Other o : all) if (o.name.equals(name)) return o; return null; }
        @Override public Node item(int i) { return i < 0 || i >= all.size() ? null : all.get(i); }
        @Override public int getLength() { return all.size(); }
        @Override public Node getNamedItemNS(String ns, String name) { return null; }
        @Override public Node setNamedItem(Node n) { throw no(); }
        @Override public Node setNamedItemNS(Node n) { throw no(); }
        @Override public Node removeNamedItem(String name) { throw no(); }
        @Override public Node removeNamedItemNS(String ns, String name) { throw no(); }
    }
    static final class Type extends Any implements DocumentType {
        final String name, publicId, systemId;
        String subset;
        List<Other> entities = new ArrayList<>(), notations = new ArrayList<>();
        Type(Doc doc, String name, String publicId, String systemId) { super(doc); this.name = name; this.publicId = publicId; this.systemId = systemId; }
        @Override Any copy(Doc to) { Type t = new Type(to, name, publicId, systemId); t.subset = subset; for (Other o : entities) t.entities.add((Other) o.copy(to)); for (Other o : notations) t.notations.add((Other) o.copy(to)); return t; }
        @Override public short getNodeType() { return DOCUMENT_TYPE_NODE; }
        @Override public String getNodeName() { return name; }
        @Override public String getName() { return name; }
        @Override public String getPublicId() { return publicId; }
        @Override public String getSystemId() { return systemId; }
        @Override public String getInternalSubset() { return subset; }
        @Override public NamedNodeMap getEntities() { return new Fixed(entities); }
        @Override public NamedNodeMap getNotations() { return new Fixed(notations); }
        @Override public String getTextContent() { return null; }
        @Override public void setTextContent(String s) { }
    }

    // ---- the document -------------------------------------------------------------------------

    static final class Doc extends Any implements Document {
        /** Goes up with every change, for lists that were made before. */
        long version;
        String address, input, declared, xml = "1.0";
        boolean standalone, strict = true;
        Doc() { super(null); doc = this; }
        @Override boolean holds() { return true; }
        @Override Any copy(Doc to) { Doc d = new Doc(); d.address = address; d.input = input; d.declared = declared; d.xml = xml; d.standalone = standalone; d.strict = strict; return d; }
        @Override public Node cloneNode(boolean deep) {
            Doc d = (Doc) copy(null);
            tell(UserDataHandler.NODE_CLONED, d);
            if (deep) for (Any k : kids()) d.put(k.whole(d, UserDataHandler.NODE_CLONED), d.kids().size());
            return d;
        }
        @Override void check(Any c, Any old) {
            if (c instanceof Words || c instanceof Reference) throw place(c.getNodeName() + " cannot be a child of the document");
            super.check(c, old);
            for (Any k : kids()) if (k != old && (k instanceof Elem && c instanceof Elem || k instanceof Type && c instanceof Type)) throw place("a document has only one " + (c instanceof Elem ? "element" : "type"));
        }
        @Override public short getNodeType() { return DOCUMENT_NODE; }
        @Override public String getNodeName() { return "#document"; }
        @Override public Document getOwnerDocument() { return null; }
        @Override public String getTextContent() { return null; }
        @Override public void setTextContent(String s) { }
        @Override public DocumentType getDoctype() { for (Any k : kids()) if (k instanceof Type) return (Type) k; return null; }
        @Override public Element getDocumentElement() { for (Any k : kids()) if (k instanceof Elem) return (Elem) k; return null; }
        @Override public DOMImplementation getImplementation() { return Maker.ONE; }

        @Override public Element createElement(String name) { Elem e = new Elem(this); e.name(name); return e; }
        @Override public Element createElementNS(String ns, String name) { Elem e = new Elem(this); e.name(ns, name); return e; }
        @Override public Attr createAttribute(String name) { Att a = new Att(this); a.name(name); return a; }
        @Override public Attr createAttributeNS(String ns, String name) { Att a = new Att(this); a.name(ns, name); return a; }
        @Override public DocumentFragment createDocumentFragment() { return new Fragment(this); }
        @Override public Text createTextNode(String s) { return new Words(this, s); }
        @Override public Comment createComment(String s) { return new Note(this, s); }
        @Override public CDATASection createCDATASection(String s) { return new Section(this, s); }
        @Override public ProcessingInstruction createProcessingInstruction(String target, String data) { if (!Tree.name(target)) throw bad(DOMException.INVALID_CHARACTER_ERR, String.valueOf(target)); return new Order(this, target, data); }
        @Override public EntityReference createEntityReference(String name) { if (!Tree.name(name)) throw bad(DOMException.INVALID_CHARACTER_ERR, String.valueOf(name)); return new Reference(this, name); }
        @Override public NodeList getElementsByTagName(String name) { return new Found(this, null, name, false); }
        @Override public NodeList getElementsByTagNameNS(String ns, String name) { return new Found(this, ns, name, true); }
        @Override public Element getElementById(String id) {
            NodeList l = getElementsByTagName("*");
            for (int i = 0; i < l.getLength(); i++) for (Att a : ((Elem) l.item(i)).atts) if (a.id && a.value.equals(id)) return a.owner;
            return null;
        }

        @Override public Node importNode(Node n, boolean deep) {
            if (n instanceof Doc || n instanceof Type || n instanceof Other && !((Other) n).entity) throw bad(DOMException.NOT_SUPPORTED_ERR, "a document or its type cannot be imported");
            if (!(n instanceof Any)) return foreign(n, deep);
            Any x = (Any) n;
            if (deep) return x.whole(this, UserDataHandler.NODE_IMPORTED);
            Any c = x.copy(this);
            x.tell(UserDataHandler.NODE_IMPORTED, c);
            return c;
        }
        /** A copy of a node that the app itself or a library has made. */
        private Node foreign(Node n, boolean deep) {
            Node c;
            switch (n.getNodeType()) {
                case ELEMENT_NODE:
                    c = n.getLocalName() == null ? createElement(n.getNodeName()) : createElementNS(n.getNamespaceURI(), n.getNodeName());
                    for (int i = 0; i < n.getAttributes().getLength(); i++) ((Elem) c).set((Attr) foreign(n.getAttributes().item(i), true), true);
                    break;
                case ATTRIBUTE_NODE: c = n.getLocalName() == null ? createAttribute(n.getNodeName()) : createAttributeNS(n.getNamespaceURI(), n.getNodeName()); c.setNodeValue(n.getNodeValue()); return c;
                case TEXT_NODE: return createTextNode(n.getNodeValue());
                case CDATA_SECTION_NODE: return createCDATASection(n.getNodeValue());
                case COMMENT_NODE: return createComment(n.getNodeValue());
                case PROCESSING_INSTRUCTION_NODE: return createProcessingInstruction(n.getNodeName(), n.getNodeValue());
                case ENTITY_REFERENCE_NODE: c = createEntityReference(n.getNodeName()); break;
                case DOCUMENT_FRAGMENT_NODE: c = createDocumentFragment(); break;
                default: throw bad(DOMException.NOT_SUPPORTED_ERR, "the node cannot be imported");
            }
            if (deep) for (Node k = n.getFirstChild(); k != null; k = k.getNextSibling()) c.appendChild(foreign(k, true));
            return c;
        }
        private void move(Any n) { n.doc = this; if (n instanceof Elem) for (Att a : ((Elem) n).atts) a.doc = this; for (Any k : n.kids()) move(k); }
        @Override public Node adoptNode(Node n) {
            if (!(n instanceof Any)) return null;
            if (n instanceof Doc || n instanceof Type || n instanceof Other) throw bad(DOMException.NOT_SUPPORTED_ERR, "a document or its type cannot be adopted");
            Any x = (Any) n;
            if (x instanceof Att) { if (((Att) x).owner != null) ((Att) x).owner.remove((Att) x); } else if (x.parent != null) x.parent.drop(x);
            move(x);
            x.tell(UserDataHandler.NODE_ADOPTED, null);
            return x;
        }
        @Override public Node renameNode(Node n, String ns, String name) {
            if (!(n instanceof Named)) throw bad(DOMException.NOT_SUPPORTED_ERR, "only elements and attributes have names that can be changed");
            if (((Named) n).doc != this) throw bad(DOMException.WRONG_DOCUMENT_ERR, "the node belongs to another document");
            ((Named) n).name(ns, name);
            version++;
            ((Named) n).tell(UserDataHandler.NODE_RENAMED, null);
            return n;
        }
        @Override public void normalizeDocument() { normalize(); }
        @Override public DOMConfiguration getDomConfig() { throw new UnsupportedOperationException("the options of normalizeDocument"); }

        @Override public String getInputEncoding() { return input; }
        @Override public String getXmlEncoding() { return declared; }
        @Override public boolean getXmlStandalone() { return standalone; }
        @Override public void setXmlStandalone(boolean b) { standalone = b; }
        @Override public String getXmlVersion() { return xml; }
        @Override public void setXmlVersion(String v) { if (!"1.0".equals(v) && !"1.1".equals(v)) throw bad(DOMException.NOT_SUPPORTED_ERR, "version " + v); xml = v; }
        @Override public boolean getStrictErrorChecking() { return strict; }
        @Override public void setStrictErrorChecking(boolean b) { strict = b; }
        @Override public String getDocumentURI() { return address; }
        @Override public void setDocumentURI(String s) { address = s; }
    }

    static final class Maker implements DOMImplementation {
        static final Maker ONE = new Maker();
        @Override public boolean hasFeature(String feature, String version) {
            if (feature == null) return false;
            String f = feature.startsWith("+") ? feature.substring(1) : feature;
            if (f.equalsIgnoreCase("XML")) return version == null || version.isEmpty() || version.equals("1.0") || version.equals("2.0") || version.equals("3.0");
            return f.equalsIgnoreCase("Core") && (version == null || version.isEmpty() || version.equals("2.0") || version.equals("3.0"));
        }
        @Override public Object getFeature(String feature, String version) { return hasFeature(feature, version) ? this : null; }
        @Override public DocumentType createDocumentType(String name, String publicId, String systemId) { if (!name(name)) throw bad(DOMException.INVALID_CHARACTER_ERR, String.valueOf(name)); return new Type(null, name, publicId, systemId); }
        @Override public Document createDocument(String ns, String name, DocumentType type) {
            if (name == null && ns != null) throw bad(DOMException.NAMESPACE_ERR, "a namespace without a name");
            Doc d = new Doc();
            if (type != null) { if (!(type instanceof Type) || ((Type) type).doc != null) throw bad(DOMException.WRONG_DOCUMENT_ERR, "the type belongs to another document"); d.appendChild(type); }
            if (name != null) d.appendChild(d.createElementNS(ns, name));
            return d;
        }
    }
}
