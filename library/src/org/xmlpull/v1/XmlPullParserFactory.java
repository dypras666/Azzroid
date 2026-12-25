package org.xmlpull.v1;

import java.util.ArrayList;
import java.util.HashMap;

public class XmlPullParserFactory {
    public static final String PROPERTY_NAME = "org.xmlpull.v1.XmlPullParserFactory";
    protected ArrayList parserClasses;
    protected ArrayList serializerClasses;
    /** Unused. */
    protected String classNamesLocation = null;
    /** Set to true or false for each parser that this makes. */
    protected HashMap<String, Boolean> features = new HashMap<>();

    protected XmlPullParserFactory() {}
    public void setFeature(String name, boolean state) throws XmlPullParserException { features.put(name, state); }
    public boolean getFeature(String name) { Boolean b = features.get(name); return b != null && b; }
    public void setNamespaceAware(boolean awareness) { features.put(XmlPullParser.FEATURE_PROCESS_NAMESPACES, awareness); }
    public boolean isNamespaceAware() { return getFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES); }
    public void setValidating(boolean validating) { features.put(XmlPullParser.FEATURE_VALIDATION, validating); }
    public boolean isValidating() { return getFeature(XmlPullParser.FEATURE_VALIDATION); }

    public XmlPullParser newPullParser() throws XmlPullParserException {
        XmlPullParser p = (XmlPullParser) make(parserClasses, "parser");
        if (p == null) p = new azz.xml.PullParser();
        // A parser need not know a feature to have it switched off.
        for (java.util.Map.Entry<String, Boolean> e : features.entrySet()) if (e.getValue()) p.setFeature(e.getKey(), true);
        return p;
    }
    public XmlSerializer newSerializer() throws XmlPullParserException {
        XmlSerializer s = (XmlSerializer) make(serializerClasses, "serializer");
        return s != null ? s : new azz.xml.Serializer();
    }
    /** An object of the first class that a subclass put into the list; null if there is no list. */
    private static Object make(ArrayList classes, String what) throws XmlPullParserException {
        if (classes == null) return null;
        StringBuilder issues = new StringBuilder();
        for (Object c : classes) {
            if (c == null) continue;
            try { return ((Class<?>) c).newInstance(); }
            catch (InstantiationException | IllegalAccessException | ClassCastException e) { issues.append(((Class<?>) c).getName()).append(": ").append(e).append("; "); }
        }
        throw new XmlPullParserException("Invalid " + what + " class list" + (issues.length() > 0 ? ": " + issues : ""));
    }
    public static XmlPullParserFactory newInstance() throws XmlPullParserException { return new XmlPullParserFactory(); }
    /** There is only one parser here, so the names of others are not looked at, as on Android. */
    public static XmlPullParserFactory newInstance(String unused, Class unused2) throws XmlPullParserException { return newInstance(); }
}
