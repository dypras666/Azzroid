package javax.net.ssl;

import java.security.NoSuchAlgorithmException;
import javax.net.ServerSocketFactory;

public abstract class SSLServerSocketFactory extends ServerSocketFactory {
    protected SSLServerSocketFactory() { }
    public static ServerSocketFactory getDefault() { try { return SSLContext.getDefault().getServerSocketFactory(); } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
    public abstract String[] getDefaultCipherSuites();
    public abstract String[] getSupportedCipherSuites();
}
