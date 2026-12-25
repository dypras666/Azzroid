package org.xml.sax;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;

/** Where a document comes from: characters, else bytes, else an address. */
public class InputSource {
    private String publicId, systemId, encoding;
    private InputStream bytes;
    private Reader chars;

    public InputSource() {}
    public InputSource(String systemId) { this.systemId = systemId; }
    public InputSource(InputStream byteStream) { bytes = byteStream; }
    public InputSource(Reader characterStream) { chars = characterStream; }
    public void setPublicId(String publicId) { this.publicId = publicId; }
    public String getPublicId() { return publicId; }
    public void setSystemId(String systemId) { this.systemId = systemId; }
    public String getSystemId() { return systemId; }
    public void setByteStream(InputStream byteStream) { bytes = byteStream; }
    public InputStream getByteStream() { return bytes; }
    public void setEncoding(String encoding) { this.encoding = encoding; }
    public String getEncoding() { return encoding; }
    public void setCharacterStream(Reader characterStream) { chars = characterStream; }
    public Reader getCharacterStream() { return chars; }
    /** Whether there is nothing to read: no names, and streams that are missing or already at their end. */
    public boolean isEmpty() {
        try { return publicId == null && systemId == null && (chars == null || !chars.ready()) && (bytes == null || bytes.available() <= 0); } catch (IOException e) { return false; }
    }
}
