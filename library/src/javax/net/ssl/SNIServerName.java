package javax.net.ssl;

import java.util.Arrays;

public abstract class SNIServerName {
    private final int type;
    private final byte[] encoded;
    protected SNIServerName(int type, byte[] encoded) {
        if (type < 0) throw new IllegalArgumentException("Server name type cannot be less than zero");
        if (type > 255) throw new IllegalArgumentException("Server name type cannot be greater than 255");
        if (encoded == null) throw new NullPointerException("Server name encoded value cannot be null");
        this.type = type; this.encoded = encoded.clone();
    }
    public final int getType() { return type; }
    public final byte[] getEncoded() { return encoded.clone(); }
    @Override public boolean equals(Object o) { return this == o || o != null && getClass() == o.getClass() && type == ((SNIServerName) o).type && Arrays.equals(encoded, ((SNIServerName) o).encoded); }
    @Override public int hashCode() { return 31 * (31 * 17 + type) + Arrays.hashCode(encoded); }
    @Override public String toString() { return (type == 0 ? "type=host_name (0)" : "type=(" + type + ")") + ", value=" + new String(encoded, java.nio.charset.StandardCharsets.UTF_8); }
}
