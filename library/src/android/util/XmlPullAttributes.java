package android.util;

import org.xmlpull.v1.XmlPullParser;

/** The attributes of the element that a parser is at, whose values are texts. */
class XmlPullAttributes implements AttributeSet {
    private final XmlPullParser p;
    XmlPullAttributes(XmlPullParser parser) { p = parser; }

    private static int number(String s, int none, boolean signed) {
        if (s == null) return none;
        // Colours are larger than an int, if they are meant without a sign.
        try { return signed ? Integer.decode(s) : Long.decode(s).intValue(); } catch (NumberFormatException e) { throw new NumberFormatException(s); }
    }
    private static boolean truth(String s, boolean none) { return s == null ? none : s.equals("1") || s.equals("true") || s.equals("TRUE") || s.equals("-1"); }
    private static float real(String s, float none) { return s == null ? none : Float.parseFloat(s); }
    private static int listed(String s, String[] options, int none) { if (s != null) for (int i = 0; i < options.length; i++) if (s.equals(options[i])) return i; return none; }

    public int getAttributeCount() { return p.getAttributeCount(); }
    public String getAttributeNamespace(int i) { return p.getAttributeNamespace(i); }
    public String getAttributeName(int i) { return p.getAttributeName(i); }
    public String getAttributeValue(int i) { return p.getAttributeValue(i); }
    public String getAttributeValue(String ns, String name) { return p.getAttributeValue(ns, name); }
    public String getPositionDescription() { return p.getPositionDescription(); }
    public int getAttributeNameResource(int i) { return 0; }
    public int getAttributeListValue(String ns, String name, String[] options, int none) { return listed(getAttributeValue(ns, name), options, none); }
    public boolean getAttributeBooleanValue(String ns, String name, boolean none) { return truth(getAttributeValue(ns, name), none); }
    public int getAttributeResourceValue(String ns, String name, int none) { return number(getAttributeValue(ns, name), none, true); }
    public int getAttributeIntValue(String ns, String name, int none) { return number(getAttributeValue(ns, name), none, true); }
    public int getAttributeUnsignedIntValue(String ns, String name, int none) { return number(getAttributeValue(ns, name), none, false); }
    public float getAttributeFloatValue(String ns, String name, float none) { return real(getAttributeValue(ns, name), none); }
    public int getAttributeListValue(int i, String[] options, int none) { return listed(getAttributeValue(i), options, none); }
    public boolean getAttributeBooleanValue(int i, boolean none) { return truth(getAttributeValue(i), none); }
    public int getAttributeResourceValue(int i, int none) { return number(getAttributeValue(i), none, true); }
    public int getAttributeIntValue(int i, int none) { return number(getAttributeValue(i), none, true); }
    public int getAttributeUnsignedIntValue(int i, int none) { return number(getAttributeValue(i), none, false); }
    public float getAttributeFloatValue(int i, float none) { return real(getAttributeValue(i), none); }
    public String getIdAttribute() { return getAttributeValue(null, "id"); }
    public String getClassAttribute() { return getAttributeValue(null, "class"); }
    public int getIdAttributeResourceValue(int none) { return getAttributeResourceValue(null, "id", none); }
    public int getStyleAttribute() { return getAttributeResourceValue(null, "style", 0); }
}
