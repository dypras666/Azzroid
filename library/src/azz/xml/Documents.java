package azz.xml;

import java.io.IOException;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Reads whole documents, with the options of the factory. */
public final class Documents extends DocumentBuilder {
    private final boolean aware, comments, sections, references;
    private EntityResolver resolver;
    private ErrorHandler errors;

    public Documents(DocumentBuilderFactory f) { aware = f.isNamespaceAware(); comments = !f.isIgnoringComments(); sections = !f.isCoalescing(); references = !f.isExpandEntityReferences(); }
    @Override public void reset() { resolver = null; errors = null; }
    @Override public Document parse(InputSource source) throws SAXException, IOException {
        if (source == null) throw new IllegalArgumentException("source == null");
        Tree.Doc doc = new Tree.Doc();
        Builder b = new Builder(doc, null);
        b.comments = comments; b.sections = sections; b.references = references;
        SaxReader r = new SaxReader();
        r.exact = false;
        r.setFeature("http://xml.org/sax/features/namespaces", aware);
        r.setFeature("http://xml.org/sax/features/namespace-prefixes", true);
        r.setProperty("http://xml.org/sax/properties/lexical-handler", b);
        r.setProperty("http://xml.org/sax/properties/declaration-handler", b);
        r.setContentHandler(b);
        r.setDTDHandler(b);
        r.setEntityResolver(resolver);
        r.setErrorHandler(errors);
        r.parse(source);
        return doc;
    }
    @Override public boolean isNamespaceAware() { return aware; }
    @Override public boolean isValidating() { return false; }
    @Override public boolean isXIncludeAware() { return false; }
    @Override public void setEntityResolver(EntityResolver r) { resolver = r; }
    @Override public void setErrorHandler(ErrorHandler e) { errors = e; }
    @Override public Document newDocument() { return new Tree.Doc(); }
    @Override public DOMImplementation getDOMImplementation() { return Tree.Maker.ONE; }
}
