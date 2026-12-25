package android.webkit;

import android.os.Handler;
import android.os.Looper;

/** Takes the app's decision about a server that could not show who it is. */
public class SslErrorHandler extends Handler {
    private Load load;
    SslErrorHandler(Load l) { super(Looper.getMainLooper()); load = l; }
    public void proceed() { decide(true); }
    public void cancel() { decide(false); }
    private synchronized void decide(boolean go) {
        Load l = load;
        load = null;
        if (l != null) post(() -> l.trusted(go));
    }
}
