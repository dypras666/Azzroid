package javax.net.ssl;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.security.NoSuchAlgorithmException;
import javax.net.SocketFactory;

public abstract class SSLSocketFactory extends SocketFactory {
    private static SSLContext of;
    private static SocketFactory byDefault;

    public SSLSocketFactory() { }
    /** That of the default context, which an app may replace. */
    public static synchronized SocketFactory getDefault() {
        try {
            SSLContext c = SSLContext.getDefault();
            if (byDefault == null || of != c) { byDefault = c.getSocketFactory(); of = c; }
            return byDefault;
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    public abstract String[] getDefaultCipherSuites();
    public abstract String[] getSupportedCipherSuites();
    public abstract Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException;
    public Socket createSocket(Socket s, InputStream consumed, boolean autoClose) throws IOException { throw new UnsupportedOperationException(); }
}
