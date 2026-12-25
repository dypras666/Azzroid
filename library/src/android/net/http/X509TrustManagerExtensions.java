package android.net.http;

import azz.tls.Trust;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.List;
import javax.net.ssl.X509TrustManager;

public class X509TrustManagerExtensions {
    private final X509TrustManager of;
    private final Method check, same;

    public X509TrustManagerExtensions(X509TrustManager tm) throws IllegalArgumentException {
        of = tm;
        if (tm instanceof Trust) { check = same = null; return; }
        try { check = tm.getClass().getMethod("checkServerTrusted", X509Certificate[].class, String.class, String.class); } catch (NoSuchMethodException e) { throw new IllegalArgumentException("Required method checkServerTrusted(X509Certificate[], String, String, String) missing"); }
        Method m = null;
        try { m = tm.getClass().getMethod("isSameTrustConfiguration", String.class, String.class); } catch (NoSuchMethodException e) { }
        same = m;
    }
    @SuppressWarnings("unchecked")
    public List<X509Certificate> checkServerTrusted(X509Certificate[] chain, String authType, String host) throws CertificateException {
        if (of instanceof Trust) return ((Trust) of).checkServerTrusted(chain, authType, host);
        try { return (List<X509Certificate>) check.invoke(of, chain, authType, host); }
        catch (IllegalAccessException e) { throw new CertificateException("Failed to call checkServerTrusted", e); }
        catch (InvocationTargetException e) {
            if (e.getCause() instanceof CertificateException) throw (CertificateException) e.getCause();
            if (e.getCause() instanceof RuntimeException) throw (RuntimeException) e.getCause();
            throw new CertificateException("checkServerTrusted failed", e.getCause());
        }
    }
    /** Nobody can add certificates to this system by hand. */
    public boolean isUserAddedCertificate(X509Certificate cert) { return false; }
    public boolean isSameTrustConfiguration(String hostname1, String hostname2) {
        if (of instanceof Trust) return ((Trust) of).isSameTrustConfiguration(hostname1, hostname2);
        if (same == null) return true;
        try { return (Boolean) same.invoke(of, hostname1, hostname2); }
        catch (IllegalAccessException e) { throw new RuntimeException("Failed to call isSameTrustConfiguration", e); }
        catch (InvocationTargetException e) { if (e.getCause() instanceof RuntimeException) throw (RuntimeException) e.getCause(); throw new RuntimeException("isSameTrustConfiguration failed", e.getCause()); }
    }
}
