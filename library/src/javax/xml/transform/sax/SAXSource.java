package javax.xml.transform.sax;

import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

public class SAXSource implements Source {
    public static final String FEATURE = "http://javax.xml.transform.sax.SAXSource/feature";
    private XMLReader reader;
    private InputSource input;

    public SAXSource() {}
    public SAXSource(XMLReader reader, InputSource inputSource) { this.reader = reader; input = inputSource; }
    public SAXSource(InputSource inputSource) { input = inputSource; }
    public void setXMLReader(XMLReader reader) { this.reader = reader; }
    public XMLReader getXMLReader() { return reader; }
    public void setInputSource(InputSource inputSource) { input = inputSource; }
    public InputSource getInputSource() { return input; }
    @Override public void setSystemId(String systemId) { if (input == null) input = new InputSource(systemId); else input.setSystemId(systemId); }
    @Override public String getSystemId() { return input == null ? null : input.getSystemId(); }
    public static InputSource sourceToInputSource(Source source) {
        if (source instanceof SAXSource) return ((SAXSource) source).getInputSource();
        if (!(source instanceof StreamSource)) return null;
        StreamSource s = (StreamSource) source;
        InputSource in = new InputSource(s.getSystemId());
        in.setByteStream(s.getInputStream());
        in.setCharacterStream(s.getReader());
        in.setPublicId(s.getPublicId());
        return in;
    }
    @Override public boolean isEmpty() { return getSystemId() == null && (input == null || input.isEmpty()); }
}
