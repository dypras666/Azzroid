package android.net.http;

import java.security.cert.X509Certificate;

/** What is wrong with a server's certificate. */
public class SslError {
    public static final int SSL_NOTYETVALID = 0, SSL_EXPIRED = 1, SSL_IDMISMATCH = 2, SSL_UNTRUSTED = 3, SSL_DATE_INVALID = 4, SSL_INVALID = 5, SSL_MAX_ERROR = 6;
    private final SslCertificate certificate;
    private final String url;
    private int errors;

    public SslError(int error, SslCertificate c) { this(error, c, ""); }
    public SslError(int error, X509Certificate c) { this(error, c, ""); }
    public SslError(int error, X509Certificate c, String url) { this(error, new SslCertificate(c), url); }
    public SslError(int error, SslCertificate c, String url) {
        if (c == null || url == null) throw new NullPointerException(c == null ? "certificate is null" : "url is null");
        certificate = c;
        this.url = url;
        addError(error);
    }
    public SslCertificate getCertificate() { return certificate; }
    public String getUrl() { return url; }
    public boolean addError(int error) { if (error < 0 || error >= SSL_MAX_ERROR) return false; errors |= 1 << error; return true; }
    public boolean hasError(int error) { return error >= 0 && error < SSL_MAX_ERROR && (errors >> error & 1) != 0; }
    /** The worst of them, or -1. */
    public int getPrimaryError() { for (int i = SSL_MAX_ERROR; --i >= 0; ) if (hasError(i)) return i; return -1; }
    @Override public String toString() { return "primary error: " + getPrimaryError() + " certificate: " + certificate + " on URL: " + url; }
}
