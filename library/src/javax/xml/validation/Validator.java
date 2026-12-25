package javax.xml.validation;

import java.io.IOException;
import javax.xml.transform.Result;
import javax.xml.transform.Source;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

public abstract class Validator {
    protected Validator() {}
    public abstract void reset();
    public void validate(Source source) throws SAXException, IOException { validate(source, null); }
    public abstract void validate(Source source, Result result) throws SAXException, IOException;
    public abstract void setErrorHandler(ErrorHandler errorHandler);
    public abstract ErrorHandler getErrorHandler();
    public abstract void setResourceResolver(LSResourceResolver resourceResolver);
    public abstract LSResourceResolver getResourceResolver();
    public boolean getFeature(String name) throws SAXNotRecognizedException, SAXNotSupportedException { throw SchemaFactory.unknown(name); }
    public void setFeature(String name, boolean value) throws SAXNotRecognizedException, SAXNotSupportedException { throw SchemaFactory.unknown(name); }
    public void setProperty(String name, Object object) throws SAXNotRecognizedException, SAXNotSupportedException { throw SchemaFactory.unknown(name); }
    public Object getProperty(String name) throws SAXNotRecognizedException, SAXNotSupportedException { throw SchemaFactory.unknown(name); }
}
