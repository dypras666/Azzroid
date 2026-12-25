package org.xml.sax.helpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;

/** Keeps which prefix stands for which namespace while a document is read. */
public class NamespaceSupport {
    public static final String XMLNS = "http://www.w3.org/XML/1998/namespace";
    public static final String NSDECL = "http://www.w3.org/xmlns/2000/";
    /** Prefix and address in turn, and where in it each context starts. */
    private final ArrayList<String> maps = new ArrayList<>();
    private final ArrayList<Integer> starts = new ArrayList<>();
    private boolean declUris, sealed;

    public NamespaceSupport() { reset(); }
    public void reset() { maps.clear(); starts.clear(); maps.add("xml"); maps.add(XMLNS); starts.add(0); declUris = sealed = false; }
    public void pushContext() { starts.add(maps.size()); sealed = false; }
    public void popContext() {
        if (starts.size() == 1) throw new java.util.EmptyStackException();
        maps.subList(starts.remove(starts.size() - 1), maps.size()).clear();
        sealed = false;
    }
    private int start() { return starts.get(starts.size() - 1); }
    public boolean declarePrefix(String prefix, String uri) {
        if (prefix.equals("xml") || prefix.equals("xmlns")) return false;
        if (sealed) throw new IllegalStateException("can't declare any more prefixes in this context");
        for (int i = start(); i < maps.size(); i += 2) if (maps.get(i).equals(prefix)) { maps.set(i + 1, uri); return true; }
        maps.add(prefix); maps.add(uri);
        return true;
    }
    private String find(String prefix) { for (int i = maps.size() - 2; i >= 0; i -= 2) if (maps.get(i).equals(prefix)) return maps.get(i + 1); return null; }
    /** Fills in address, local name and full name; null if the prefix is not declared. */
    public String[] processName(String qName, String[] parts, boolean isAttribute) {
        sealed = true;
        int colon = qName.indexOf(':');
        String uri = "", local = qName;
        if (colon < 0) {
            if (isAttribute) { if (declUris && qName.equals("xmlns")) uri = NSDECL; } else { String u = find(""); if (u != null) uri = u; }
        } else {
            String prefix = qName.substring(0, colon);
            local = qName.substring(colon + 1);
            uri = declUris && isAttribute && prefix.equals("xmlns") ? NSDECL : prefix.isEmpty() ? null : find(prefix);
            if (uri == null || uri.isEmpty() || !isAttribute && prefix.equals("xmlns")) return null;
        }
        parts[0] = uri; parts[1] = local.intern(); parts[2] = qName.intern();
        return parts;
    }
    public String getURI(String prefix) { String u = find(prefix); return u != null && u.isEmpty() ? null : u; }
    /** The prefixes that count now, without the empty one; those for one address if there is one. */
    private ArrayList<String> prefixes(int from, String uri, boolean empty) {
        ArrayList<String> out = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        for (int i = maps.size() - 2; i >= from; i -= 2) { String p = maps.get(i); if (seen.add(p) && (empty || !p.isEmpty()) && (uri == null || uri.equals(maps.get(i + 1)))) out.add(p); }
        return out;
    }
    public Enumeration<String> getPrefixes() { return Collections.enumeration(prefixes(0, null, false)); }
    public String getPrefix(String uri) { ArrayList<String> p = prefixes(0, uri, false); return p.isEmpty() ? null : p.get(0); }
    public Enumeration<String> getPrefixes(String uri) { return Collections.enumeration(prefixes(0, uri, false)); }
    public Enumeration<String> getDeclaredPrefixes() { return Collections.enumeration(prefixes(start(), null, true)); }
    public void setNamespaceDeclUris(boolean value) {
        if (starts.size() != 1) throw new IllegalStateException();
        if (value == declUris) return;
        declUris = value;
        // As the documentation has it, "xmlns" itself is a declared prefix then.
        if (value) { maps.add("xmlns"); maps.add(NSDECL); } else { maps.clear(); maps.add("xml"); maps.add(XMLNS); }
    }
    public boolean isNamespaceDeclUris() { return declUris; }
}
