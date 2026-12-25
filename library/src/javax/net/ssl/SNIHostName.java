package javax.net.ssl;

import java.net.IDN;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SNIHostName extends SNIServerName {
    private final String name;
    public SNIHostName(String hostname) { this(IDN.toASCII(hostname, IDN.USE_STD3_ASCII_RULES), 0); }
    public SNIHostName(byte[] encoded) { this(IDN.toASCII(new String(encoded, StandardCharsets.UTF_8), IDN.USE_STD3_ASCII_RULES), 0); }
    private SNIHostName(String name, int unused) {
        super(StandardConstants.SNI_HOST_NAME, name.getBytes(StandardCharsets.US_ASCII));
        if (name.isEmpty()) throw new IllegalArgumentException("Server name value of host_name cannot be empty");
        if (name.endsWith(".")) throw new IllegalArgumentException("Server name value of host_name cannot have the trailing dot");
        this.name = name;
    }
    public String getAsciiName() { return name; }
    @Override public boolean equals(Object o) { return this == o || o instanceof SNIHostName && name.equalsIgnoreCase(((SNIHostName) o).name); }
    @Override public int hashCode() { return 31 * 17 + name.toUpperCase(Locale.ENGLISH).hashCode(); }
    @Override public String toString() { return "type=host_name (0), value=" + name; }

    public static SNIMatcher createSNIMatcher(String regex) {
        if (regex == null) throw new NullPointerException("The regular expression cannot be null");
        Pattern p = Pattern.compile(regex);
        return new SNIMatcher(StandardConstants.SNI_HOST_NAME) {
            @Override public boolean matches(SNIServerName n) {
                if (n == null) throw new NullPointerException("The SNIServerName argument cannot be null");
                return p.matcher(n instanceof SNIHostName ? ((SNIHostName) n).name : new String(n.getEncoded(), StandardCharsets.UTF_8)).matches();
            }
        };
    }
}
