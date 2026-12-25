package android.net.ssl;

import azz.tls.Engine;
import javax.net.ssl.SSLEngine;

public class SSLEngines {
    private SSLEngines() { }
    public static boolean isSupportedEngine(SSLEngine engine) { return engine instanceof Engine; }
    public static void setUseSessionTickets(SSLEngine engine, boolean useSessionTickets) { if (!isSupportedEngine(engine)) throw new IllegalArgumentException("Engine is not a supported engine."); }
}
