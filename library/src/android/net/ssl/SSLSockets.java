package android.net.ssl;

import azz.tls.TlsSocket;
import javax.net.ssl.SSLSocket;

public class SSLSockets {
    private SSLSockets() { }
    public static boolean isSupportedSocket(SSLSocket socket) { return socket instanceof TlsSocket; }
    private static TlsSocket own(SSLSocket s) { if (!isSupportedSocket(s)) throw new IllegalArgumentException("Socket is not a supported socket."); return (TlsSocket) s; }
    public static void setUseSessionTickets(SSLSocket socket, boolean useSessionTickets) { own(socket).setUseSessionTickets(useSessionTickets); }
}
