package org.xml.sax;

import java.io.IOException;
import java.util.Locale;

/** What XMLReader was in SAX 1. */
@Deprecated
public interface Parser {
    void setLocale(Locale locale) throws SAXException;
    void setEntityResolver(EntityResolver resolver);
    void setDTDHandler(DTDHandler handler);
    void setDocumentHandler(DocumentHandler handler);
    void setErrorHandler(ErrorHandler handler);
    void parse(InputSource source) throws SAXException, IOException;
    void parse(String systemId) throws SAXException, IOException;
}
