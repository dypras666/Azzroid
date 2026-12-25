package android.webkit;

import android.content.Context;

/** From the time when cookies were not saved by themselves. */
public final class CookieSyncManager implements Runnable {
    private static final CookieSyncManager ONE = new CookieSyncManager();
    private CookieSyncManager() { }
    public static CookieSyncManager getInstance() { return ONE; }
    public static CookieSyncManager createInstance(Context c) { if (c == null) throw new IllegalArgumentException("Invalid context argument"); return ONE; }
    @Override public void run() { sync(); }
    public void sync() { CookieManager.getInstance().flush(); }
    public void resetSync() { }
    public void startSync() { }
    public void stopSync() { }
}
