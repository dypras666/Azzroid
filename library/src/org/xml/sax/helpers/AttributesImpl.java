package org.xml.sax.helpers;

import java.util.Arrays;
import org.xml.sax.Attributes;

/** A list of attributes that can be kept and changed. */
public class AttributesImpl implements Attributes {
    /** Address, local name, full name, type and value of each. */
    private String[] all = new String[25];
    private int length;

    public AttributesImpl() {}
    public AttributesImpl(Attributes atts) { setAttributes(atts); }
    private String get(int i, int what) { return i >= 0 && i < length ? all[i * 5 + what] : null; }
    @Override public int getLength() { return length; }
    @Override public String getURI(int index) { return get(index, 0); }
    @Override public String getLocalName(int index) { return get(index, 1); }
    @Override public String getQName(int index) { return get(index, 2); }
    @Override public String getType(int index) { return get(index, 3); }
    @Override public String getValue(int index) { return get(index, 4); }
    @Override public int getIndex(String uri, String localName) { for (int i = 0; i < length; i++) if (all[i * 5].equals(uri) && all[i * 5 + 1].equals(localName)) return i; return -1; }
    @Override public int getIndex(String qName) { for (int i = 0; i < length; i++) if (all[i * 5 + 2].equals(qName)) return i; return -1; }
    @Override public String getType(String uri, String localName) { return get(getIndex(uri, localName), 3); }
    @Override public String getType(String qName) { return get(getIndex(qName), 3); }
    @Override public String getValue(String uri, String localName) { return get(getIndex(uri, localName), 4); }
    @Override public String getValue(String qName) { return get(getIndex(qName), 4); }

    public void clear() { Arrays.fill(all, 0, length * 5, null); length = 0; }
    public void setAttributes(Attributes atts) {
        clear();
        for (int i = 0, n = atts.getLength(); i < n; i++) addAttribute(atts.getURI(i), atts.getLocalName(i), atts.getQName(i), atts.getType(i), atts.getValue(i));
    }
    public void addAttribute(String uri, String localName, String qName, String type, String value) {
        if (length * 5 == all.length) all = Arrays.copyOf(all, length * 10);
        length++;
        setAttribute(length - 1, uri, localName, qName, type, value);
    }
    public void setAttribute(int index, String uri, String localName, String qName, String type, String value) {
        setURI(index, uri); setLocalName(index, localName); setQName(index, qName); setType(index, type); setValue(index, value);
    }
    public void removeAttribute(int index) {
        check(index);
        System.arraycopy(all, index * 5 + 5, all, index * 5, (length - index - 1) * 5);
        length--;
        Arrays.fill(all, length * 5, length * 5 + 5, null);
    }
    private int check(int index) { if (index < 0 || index >= length) throw new ArrayIndexOutOfBoundsException("Attempt to modify attribute at illegal index: " + index); return index * 5; }
    public void setURI(int index, String uri) { all[check(index)] = uri; }
    public void setLocalName(int index, String localName) { all[check(index) + 1] = localName; }
    public void setQName(int index, String qName) { all[check(index) + 2] = qName; }
    public void setType(int index, String type) { all[check(index) + 3] = type; }
    public void setValue(int index, String value) { all[check(index) + 4] = value; }
}
