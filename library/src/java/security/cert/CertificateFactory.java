package java.security.cert;

import azz.tls.Engines;
import java.io.InputStream;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Provider;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

public class CertificateFactory {
    private final String type;
    private final Provider provider;
    private final CertificateFactorySpi spi;

    protected CertificateFactory(CertificateFactorySpi certFacSpi, Provider provider, String type) { spi = certFacSpi; this.provider = provider; this.type = type; }
    public static final CertificateFactory getInstance(String type) throws CertificateException { try { return of(Engines.find("CertificateFactory", type), type); } catch (NoSuchAlgorithmException e) { throw new CertificateException(type + " not found", e); } }
    public static final CertificateFactory getInstance(String type, String provider) throws CertificateException, NoSuchProviderException { try { return of(Engines.find("CertificateFactory", type, provider), type); } catch (NoSuchAlgorithmException e) { throw new CertificateException(type + " not found", e); } }
    public static final CertificateFactory getInstance(String type, Provider provider) throws CertificateException { try { return of(Engines.find("CertificateFactory", type, provider), type); } catch (NoSuchAlgorithmException e) { throw new CertificateException(type + " not found", e); } }
    private static CertificateFactory of(Engines e, String type) { return new CertificateFactory((CertificateFactorySpi) e.spi, e.provider, type); }

    public final Provider getProvider() { return provider; }
    public final String getType() { return type; }
    public final Certificate generateCertificate(InputStream in) throws CertificateException { return spi.engineGenerateCertificate(in); }
    public final Iterator<String> getCertPathEncodings() { return spi.engineGetCertPathEncodings(); }
    public final CertPath generateCertPath(InputStream in) throws CertificateException { return spi.engineGenerateCertPath(in); }
    public final CertPath generateCertPath(InputStream in, String encoding) throws CertificateException { return spi.engineGenerateCertPath(in, encoding); }
    public final CertPath generateCertPath(List<? extends Certificate> certs) throws CertificateException { return spi.engineGenerateCertPath(certs); }
    public final Collection<? extends Certificate> generateCertificates(InputStream in) throws CertificateException { return spi.engineGenerateCertificates(in); }
    public final CRL generateCRL(InputStream in) throws CRLException { return spi.engineGenerateCRL(in); }
    public final Collection<? extends CRL> generateCRLs(InputStream in) throws CRLException { return spi.engineGenerateCRLs(in); }
}
