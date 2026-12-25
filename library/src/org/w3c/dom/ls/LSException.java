package org.w3c.dom.ls;

public class LSException extends RuntimeException {
    public static final short PARSE_ERR = 81, SERIALIZE_ERR = 82;
    public short code;
    public LSException(short code, String message) { super(message); this.code = code; }
}
