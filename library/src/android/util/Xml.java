package android.util;

import azz.xml.PullParser;
import azz.xml.SaxReader;
import azz.xml.Serializer;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.io.UnsupportedEncodingException;
import org.xml.sax.ContentHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import org.xmlpull.v1.XmlSerializer;

/** The readers and writers of XML that apps ask for. */
public class Xml {
    private Xml() { }
    public static String FEATURE_RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed";

    public enum Encoding {
        US_ASCII("US-ASCII"), UTF_8("UTF-8"), UTF_16("UTF-16"), ISO_8859_1("ISO-8859-1");
        final String expatName;
        Encoding(String name) { expatName = name; }
    }
    public static Encoding findEncodingByName(String name) throws UnsupportedEncodingException {
        if (name == null) return Encoding.UTF_8;
        for (Encoding e : Encoding.values()) if (e.expatName.equalsIgnoreCase(name)) return e;
        throw new UnsupportedEncodingException(name);
    }

    public static XmlPullParser newPullParser() {
        try {
            PullParser p = new PullParser();
            p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, true);
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            return p;
        } catch (XmlPullParserException e) { throw new AssertionError(e); }
    }
    public static XmlSerializer newSerializer() { return new Serializer(); }

    public static void parse(String xml, ContentHandler handler) throws SAXException { try { parse(new StringReader(xml), handler); } catch (IOException e) { throw new AssertionError(e); } }
    public static void parse(Reader in, ContentHandler handler) throws IOException, SAXException { read(new InputSource(in), handler); }
    public static void parse(InputStream in, Encoding encoding, ContentHandler handler) throws IOException, SAXException { InputSource s = new InputSource(in); s.setEncoding(encoding.expatName); read(s, handler); }
    private static void read(InputSource in, ContentHandler handler) throws IOException, SAXException { SaxReader r = new SaxReader(); r.setContentHandler(handler); r.parse(in); }

    public static AttributeSet asAttributeSet(XmlPullParser parser) { return parser instanceof AttributeSet ? (AttributeSet) parser : new XmlPullAttributes(parser); }
}
