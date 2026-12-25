package javax.xml.validation;

import java.io.File;
import java.net.URL;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;
import org.w3c.dom.ls.LSResourceResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;

/** Android has no grammar language of its own: only an app that brings a factory gets one. */
public abstract class SchemaFactory {
    protected SchemaFactory() {}
    public static SchemaFactory newDefaultInstance() { return newInstance("http://www.w3.org/2001/XMLSchema"); }
    public static SchemaFactory newInstance(String schemaLanguage) {
        if (schemaLanguage == null) throw new NullPointerException("schemaLanguage == null");
        String name = System.getProperty("javax.xml.validation.SchemaFactory:" + schemaLanguage);
        if (name == null) throw new IllegalArgumentException("No SchemaFactory that implements the schema language specified by: " + schemaLanguage + " could be loaded");
        return newInstance(schemaLanguage, name, null);
    }
    public static SchemaFactory newInstance(String schemaLanguage, String factoryClassName, ClassLoader classLoader) {
        if (schemaLanguage == null) throw new NullPointerException("schemaLanguage == null");
        if (factoryClassName == null) throw new NullPointerException("factoryClassName == null");
        SchemaFactory f;
        try { f = (SchemaFactory) azz.xml.Input.make(factoryClassName, classLoader); } catch (ReflectiveOperationException e) { throw new IllegalArgumentException(e); }
        if (!f.isSchemaLanguageSupported(schemaLanguage)) throw new IllegalArgumentException(factoryClassName + " does not support " + schemaLanguage);
        return f;
    }
    public abstract boolean isSchemaLanguageSupported(String schemaLanguage);
    public boolean getFeature(String name) throws SAXNotRecognizedException, SAXNotSupportedException { throw unknown(name); }
    public void setFeature(String name, boolean value) throws SAXNotRecognizedException, SAXNotSupportedException { throw unknown(name); }
    public void setProperty(String name, Object object) throws SAXNotRecognizedException, SAXNotSupportedException { throw unknown(name); }
    public Object getProperty(String name) throws SAXNotRecognizedException, SAXNotSupportedException { throw unknown(name); }
    static SAXNotRecognizedException unknown(String name) { if (name == null) throw new NullPointerException("name == null"); return new SAXNotRecognizedException(name); }
    public abstract void setErrorHandler(ErrorHandler errorHandler);
    public abstract ErrorHandler getErrorHandler();
    public abstract void setResourceResolver(LSResourceResolver resourceResolver);
    public abstract LSResourceResolver getResourceResolver();
    public Schema newSchema(Source schema) throws SAXException { return newSchema(new Source[] { schema }); }
    public Schema newSchema(File schema) throws SAXException { return newSchema(new StreamSource(schema)); }
    public Schema newSchema(URL schema) throws SAXException { return newSchema(new StreamSource(schema.toExternalForm())); }
    public abstract Schema newSchema(Source[] schemas) throws SAXException;
    public abstract Schema newSchema() throws SAXException;
}
