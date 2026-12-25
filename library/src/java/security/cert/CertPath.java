package java.security.cert;

import java.io.Serializable;
import java.util.Iterator;
import java.util.List;

public abstract class CertPath implements Serializable {
    private final String type;
    protected CertPath(String type) { this.type = type; }
    public String getType() { return type; }
    public abstract Iterator<String> getEncodings();
    @Override public boolean equals(Object o) { return this == o || o instanceof CertPath && type.equals(((CertPath) o).type) && getCertificates().equals(((CertPath) o).getCertificates()); }
    @Override public int hashCode() { return 31 * type.hashCode() + getCertificates().hashCode(); }
    @Override public String toString() {
        StringBuilder s = new StringBuilder("\n" + type + " Cert Path: length = " + getCertificates().size() + ".\n[\n");
        int i = 1;
        for (Certificate c : getCertificates()) s.append("=========================================================Certificate ").append(i++).append(" start.\n").append(c).append("\n=========================================================Certificate end.\n\n\n");
        return s.append("\n]").toString();
    }
    public abstract byte[] getEncoded() throws CertificateEncodingException;
    public abstract byte[] getEncoded(String encoding) throws CertificateEncodingException;
    public abstract List<? extends Certificate> getCertificates();
}
