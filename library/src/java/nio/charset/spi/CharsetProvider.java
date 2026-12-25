package java.nio.charset.spi;

import java.nio.charset.Charset;
import java.util.Iterator;

/** What libraries with charsets of their own extend. Charset.forName does not ask them. */
public abstract class CharsetProvider {
    protected CharsetProvider() {}
    public abstract Iterator<Charset> charsets();
    public abstract Charset charsetForName(String name);
}
