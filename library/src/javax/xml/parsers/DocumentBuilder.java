package javax.xml.parsers;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import javax.xml.validation.Schema;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Reads documents into trees. */
public abstract class DocumentBuilder {
    protected DocumentBuilder() {}
    private static UnsupportedOperationException unsupported() { return new UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\""); }
    public void reset() { throw unsupported(); }
    public Document parse(InputStream is) throws SAXException, IOException { return parse(is, null); }
    public Document parse(InputStream is, String systemId) throws SAXException, IOException {
        if (is == null) throw new IllegalArgumentException("InputStream cannot be null");
        InputSource in = new InputSource(is);
        in.setSystemId(systemId);
        return parse(in);
    }
    public Document parse(String uri) throws SAXException, IOException { if (uri == null) throw new IllegalArgumentException("URI cannot be null"); return parse(new InputSource(uri)); }
    public Document parse(File f) throws SAXException, IOException { if (f == null) throw new IllegalArgumentException("File cannot be null"); return parse(new InputSource(azz.xml.Input.address(f))); }
    public abstract Document parse(InputSource is) throws SAXException, IOException;
    public abstract boolean isNamespaceAware();
    public abstract boolean isValidating();
    public abstract void setEntityResolver(EntityResolver er);
    public abstract void setErrorHandler(ErrorHandler eh);
    public abstract Document newDocument();
    public abstract DOMImplementation getDOMImplementation();
    public Schema getSchema() { throw unsupported(); }
    public boolean isXIncludeAware() { throw unsupported(); }
}
