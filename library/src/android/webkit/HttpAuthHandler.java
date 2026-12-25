package android.webkit;

import android.os.Handler;
import android.os.Looper;

/** Takes the name and the password that a server wants. */
public class HttpAuthHandler extends Handler {
    private Load load;
    private final boolean first;
    HttpAuthHandler(Load l, boolean first) { super(Looper.getMainLooper()); load = l; this.first = first; }
    /** May a stored password be used? Not if the server has refused one already. */
    public boolean useHttpAuthUsernamePassword() { return first; }
    public void proceed(String user, String password) { decide(user, password); }
    public void cancel() { decide(null, null); }
    private synchronized void decide(String user, String password) {
        Load l = load;
        load = null;
        if (l != null) post(() -> l.login(user, password));
    }
}
