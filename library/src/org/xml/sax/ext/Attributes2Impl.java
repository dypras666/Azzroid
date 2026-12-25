package org.xml.sax.ext;

import java.util.Arrays;
import org.xml.sax.Attributes;
import org.xml.sax.helpers.AttributesImpl;

public class Attributes2Impl extends AttributesImpl implements Attributes2 {
    private boolean[] declared = new boolean[0], specified = new boolean[0];

    public Attributes2Impl() {}
    public Attributes2Impl(Attributes atts) { setAttributes(atts); }

    private int at(int index) { if (index < 0 || index >= getLength()) throw new ArrayIndexOutOfBoundsException("No attribute at index: " + index); return index; }
    private int at(String uri, String localName) { int i = getIndex(uri, localName); if (i < 0) throw new IllegalArgumentException("No such attribute: local=" + localName + ", namespace=" + uri); return i; }
    private int at(String qName) { int i = getIndex(qName); if (i < 0) throw new IllegalArgumentException("No such attribute: " + qName); return i; }
    @Override public boolean isDeclared(int index) { return declared[at(index)]; }
    @Override public boolean isDeclared(String uri, String localName) { return declared[at(uri, localName)]; }
    @Override public boolean isDeclared(String qName) { return declared[at(qName)]; }
    @Override public boolean isSpecified(int index) { return specified[at(index)]; }
    @Override public boolean isSpecified(String uri, String localName) { return specified[at(uri, localName)]; }
    @Override public boolean isSpecified(String qName) { return specified[at(qName)]; }

    private void room(int n) { if (n > declared.length) { declared = Arrays.copyOf(declared, n * 2); specified = Arrays.copyOf(specified, n * 2); } }
    @Override public void setAttributes(Attributes atts) {
        super.setAttributes(atts);
        int n = getLength();
        room(n);
        Attributes2 a = atts instanceof Attributes2 ? (Attributes2) atts : null;
        for (int i = 0; i < n; i++) { declared[i] = a != null ? a.isDeclared(i) : !"CDATA".equals(atts.getType(i)); specified[i] = a == null || a.isSpecified(i); }
    }
    @Override public void addAttribute(String uri, String localName, String qName, String type, String value) {
        super.addAttribute(uri, localName, qName, type, value);
        int n = getLength();
        room(n);
        specified[n - 1] = true;
        declared[n - 1] = !"CDATA".equals(type);
    }
    @Override public void removeAttribute(int index) {
        int left = getLength() - 1 - index;
        super.removeAttribute(index);
        if (left > 0) { System.arraycopy(declared, index + 1, declared, index, left); System.arraycopy(specified, index + 1, specified, index, left); }
    }
    public void setDeclared(int index, boolean value) { declared[at(index)] = value; }
    public void setSpecified(int index, boolean value) { specified[at(index)] = value; }
}
