package android.net.http;

import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Whom a certificate is for, whom it is from, and how long it is valid. */
public class SslCertificate {
    private final DName to, by;
    private final Date from, until;
    private final X509Certificate whole;

    public SslCertificate(String to, String by, Date from, Date until) { this(to, by, from, until, null); }
    public SslCertificate(String to, String by, String from, String until) { this(to, by, date(from), date(until), null); }
    public SslCertificate(X509Certificate c) { this(c.getSubjectDN().getName(), c.getIssuerDN().getName(), c.getNotBefore(), c.getNotAfter(), c); }
    private SslCertificate(String to, String by, Date from, Date until, X509Certificate c) { this.to = new DName(to); this.by = new DName(by); this.from = from; this.until = until; whole = c; }

    private static SimpleDateFormat form() { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ssZ", Locale.US); }
    private static Date date(String s) { try { return s == null ? null : form().parse(s); } catch (Exception e) { return null; } }
    private static String text(Date d) { return d == null ? "" : form().format(d); }
    public Date getValidNotBeforeDate() { return from == null ? null : (Date) from.clone(); }
    public String getValidNotBefore() { return text(from); }
    public Date getValidNotAfterDate() { return until == null ? null : (Date) until.clone(); }
    public String getValidNotAfter() { return text(until); }
    public DName getIssuedTo() { return to; }
    public DName getIssuedBy() { return by; }
    public X509Certificate getX509Certificate() { return whole; }
    @Override public String toString() { return "Issued to: " + to.getDName() + ";\nIssued by: " + by.getDName() + ";\n"; }

    /** A name like "CN=example.com, O=Example". */
    public class DName {
        private final String all;
        public DName(String s) { all = s == null ? "" : s; }
        private String part(String key) {
            for (String p : all.split(",(?=\\s*[A-Za-z0-9.]+=)")) { int i = p.indexOf('='); if (i > 0 && p.substring(0, i).trim().equalsIgnoreCase(key)) return p.substring(i + 1).trim().replaceAll("^\"|\"$", ""); }
            return "";
        }
        public String getDName() { return all; }
        public String getCName() { return part("CN"); }
        public String getOName() { return part("O"); }
        public String getUName() { return part("OU"); }
    }
}
