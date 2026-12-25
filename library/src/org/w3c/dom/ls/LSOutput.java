package org.w3c.dom.ls;

import java.io.OutputStream;
import java.io.Writer;

public interface LSOutput {
    Writer getCharacterStream();
    void setCharacterStream(Writer characterStream);
    OutputStream getByteStream();
    void setByteStream(OutputStream byteStream);
    String getSystemId();
    void setSystemId(String systemId);
    String getEncoding();
    void setEncoding(String encoding);
}
