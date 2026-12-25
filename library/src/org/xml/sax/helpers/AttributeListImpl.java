package org.xml.sax.helpers;

import java.util.ArrayList;
import org.xml.sax.AttributeList;

@Deprecated
public class AttributeListImpl implements AttributeList {
    /** Name, type and value of each. */
    private final ArrayList<String> all = new ArrayList<>();

    public AttributeListImpl() {}
    public AttributeListImpl(AttributeList atts) { setAttributeList(atts); }
    public void setAttributeList(AttributeList atts) { clear(); for (int i = 0, n = atts.getLength(); i < n; i++) addAttribute(atts.getName(i), atts.getType(i), atts.getValue(i)); }
    public void addAttribute(String name, String type, String value) { all.add(name); all.add(type); all.add(value); }
    public void removeAttribute(String name) { int i = find(name); if (i >= 0) all.subList(i, i + 3).clear(); }
    public void clear() { all.clear(); }
    private int find(String name) { for (int i = 0; i < all.size(); i += 3) if (all.get(i).equals(name)) return i; return -3; }
    private String get(int i, int what) { return i < 0 || i * 3 >= all.size() ? null : all.get(i * 3 + what); }
    @Override public int getLength() { return all.size() / 3; }
    @Override public String getName(int i) { return get(i, 0); }
    @Override public String getType(int i) { return get(i, 1); }
    @Override public String getValue(int i) { return get(i, 2); }
    @Override public String getType(String name) { return get(find(name) / 3, 1); }
    @Override public String getValue(String name) { return get(find(name) / 3, 2); }
}
