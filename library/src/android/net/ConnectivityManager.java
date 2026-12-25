package android.net;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.HandlerThread;
import azz.Link;
import azz.Status;
import azz.Watcher;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Tells whether there is a network. There is one such object, and it is made without its constructor: what it knows is in `Now`. */
public class ConnectivityManager {
    public static final String CONNECTIVITY_ACTION = "android.net.conn.CONNECTIVITY_CHANGE", ACTION_BACKGROUND_DATA_SETTING_CHANGED = "android.net.conn.BACKGROUND_DATA_SETTING_CHANGED", ACTION_CAPTIVE_PORTAL_SIGN_IN = "android.net.conn.CAPTIVE_PORTAL",
        ACTION_RESTRICT_BACKGROUND_CHANGED = "android.net.conn.RESTRICT_BACKGROUND_CHANGED";
    public static final String EXTRA_NETWORK_INFO = "networkInfo", EXTRA_NETWORK_TYPE = "networkType", EXTRA_IS_FAILOVER = "isFailover", EXTRA_OTHER_NETWORK_INFO = "otherNetwork", EXTRA_NO_CONNECTIVITY = "noConnectivity", EXTRA_REASON = "reason", EXTRA_EXTRA_INFO = "extraInfo",
        EXTRA_NETWORK = "android.net.extra.NETWORK", EXTRA_NETWORK_REQUEST = "android.net.extra.NETWORK_REQUEST", EXTRA_CAPTIVE_PORTAL = "android.net.extra.CAPTIVE_PORTAL", EXTRA_CAPTIVE_PORTAL_URL = "android.net.extra.CAPTIVE_PORTAL_URL";
    public static final int TYPE_MOBILE = 0, TYPE_WIFI = 1, TYPE_MOBILE_MMS = 2, TYPE_MOBILE_SUPL = 3, TYPE_MOBILE_DUN = 4, TYPE_MOBILE_HIPRI = 5, TYPE_WIMAX = 6, TYPE_BLUETOOTH = 7, TYPE_DUMMY = 8, TYPE_ETHERNET = 9, TYPE_VPN = 17, DEFAULT_NETWORK_PREFERENCE = 1;
    public static final int MULTIPATH_PREFERENCE_HANDOVER = 1, MULTIPATH_PREFERENCE_RELIABILITY = 2, MULTIPATH_PREFERENCE_PERFORMANCE = 4, RESTRICT_BACKGROUND_STATUS_DISABLED = 1, RESTRICT_BACKGROUND_STATUS_WHITELISTED = 2, RESTRICT_BACKGROUND_STATUS_ENABLED = 3;
    private static final String WHO = "ConnectivityService";

    /** Told when the radio of a telephone is awake anyway. */
    public interface OnNetworkActiveListener { void onNetworkActive(); }

    public static class NetworkCallback {
        public static final int FLAG_INCLUDE_LOCATION_INFO = 1;
        private static final int NEW = 0, USED = 1, OVER = 2;
        private int state = NEW;
        public NetworkCallback() { }
        public NetworkCallback(int flags) { if ((flags & ~FLAG_INCLUDE_LOCATION_INFO) != 0) throw new IllegalArgumentException("Invalid flags = " + flags); }
        public void onAvailable(Network n) { }
        public void onLosing(Network n, int maxMsToLive) { }
        public void onLost(Network n) { }
        public void onUnavailable() { }
        public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { }
        public void onLinkPropertiesChanged(Network n, LinkProperties p) { }
        public void onBlockedStatusChanged(Network n, boolean blocked) { }
    }

    // ---- what there is, and who wants to know ----

    private static final class Now {
        /** Null if there is no network. Each one that the computer comes into has a number of its own. */
        static Network network;
        static Link link;
        static int last = 99;
        /** Also the lock for all of this. */
        static final List<Request> requests = new ArrayList<>();
        static final List<OnNetworkActiveListener> listeners = new ArrayList<>();
        /** What the app's receivers have heard, if there are any. */
        static boolean heard;
        static Network told;
        static Network bound;
        static Handler handler;
    }
    /** Have a look, and tell everybody what he does not know yet. */
    private static Network look() { return look(true); }
    private static Network look(boolean closely) {
        synchronized (Now.requests) {
            Link l = closely ? Link.now() : Link.recent();
            if (l == null) Now.network = null;
            else if (Now.network == null || !l.name.equals(Now.link.name)) Now.network = new Network(++Now.last);
            Now.link = l;
            for (Request r : Now.requests) r.tell();
            if (Now.heard && !Objects.equals(Now.told, Now.network)) {
                Now.told = Now.network;
                Status.tell(intent(CONNECTIVITY_ACTION));
                Status.tell(intent(WifiManager.NETWORK_STATE_CHANGED_ACTION));
            }
            return Now.network;
        }
    }
    private static void watch() { Watcher.start(() -> { look(); rest(); }); }
    /** Does nobody want to know any more? */
    private static void rest() { synchronized (Now.requests) { if (Now.requests.isEmpty() && !Status.heard()) { Now.heard = false; Watcher.stop(); } } }
    private static NetworkCapabilities capabilities(Link l) { WifiInfo i = new WifiInfo(l); return NetworkCapabilities.wifi(i, 1000 * i.getLinkSpeed()); }

    /** Called by the machine when a receiver is registered for one of these intents: the last one of that kind. */
    static Intent sticky$(String action) {
        synchronized (Now.requests) {
            Now.told = look();
            Now.heard = true;
            watch();
            return intent(action);
        }
    }
    private static Intent intent(String action) {
        Intent x = new Intent(action);
        if (action.equals(WifiManager.WIFI_STATE_CHANGED_ACTION)) {
            boolean on = !Status.offline();
            return x.putExtra(WifiManager.EXTRA_WIFI_STATE, on ? WifiManager.WIFI_STATE_ENABLED : WifiManager.WIFI_STATE_DISABLED).putExtra(WifiManager.EXTRA_PREVIOUS_WIFI_STATE, on ? WifiManager.WIFI_STATE_ENABLING : WifiManager.WIFI_STATE_DISABLING);
        }
        x.putExtra(EXTRA_NETWORK_INFO, info(TYPE_WIFI));
        if (action.equals(CONNECTIVITY_ACTION)) {
            x.putExtra(EXTRA_NETWORK_TYPE, TYPE_WIFI);
            x.putExtra(EXTRA_EXTRA_INFO, "");
            x.putExtra("inetCondition", Now.network == null ? 0 : 100);
            if (Now.network == null) x.putExtra(EXTRA_NO_CONNECTIVITY, true);
        }
        return x;
    }

    /** One callback for the networks of a kind. */
    private static final class Request {
        final NetworkRequest what;
        final NetworkCallback callback;
        final PendingIntent intent;
        final Handler handler;
        /** Hears of every such network, while others only care that there is one. */
        final boolean listens;
        /** What it has been told. */
        private Network network;
        private Link link;
        private boolean once, over;

        Request(NetworkRequest what, NetworkCallback c, PendingIntent p, Handler h, boolean listens) { this.what = what; callback = c; intent = p; handler = h; this.listens = listens; }
        private void post(Runnable r) { handler.post(() -> { if (!over) r.run(); }); }
        void tell() {
            Link l = Now.link;
            NetworkCapabilities c = l == null ? null : capabilities(l);
            Network old = network, now = l == null || what != null && !what.canBeSatisfiedBy(c) ? null : Now.network;
            network = now;
            if (old != null && !old.equals(now) && (now == null || listens)) post(() -> callback.onLost(old));
            if (now != null && !now.equals(old)) {
                once = true;
                LinkProperties p = LinkProperties.of(l);
                post(() -> { callback.onAvailable(now); callback.onCapabilitiesChanged(now, c); callback.onLinkPropertiesChanged(now, p); callback.onBlockedStatusChanged(now, false); });
            } else if (now != null && !l.equals(link)) {
                LinkProperties p = LinkProperties.of(l);
                post(() -> { callback.onCapabilitiesChanged(now, c); callback.onLinkPropertiesChanged(now, p); });
            }
            link = l;
        }
        /** It has waited long enough for its first network. */
        void late() {
            synchronized (Now.requests) { if (over || once) return; drop(); }
            callback.onUnavailable();
        }
        void drop() { over = true; Now.requests.remove(this); callback.state = NetworkCallback.OVER; rest(); }
    }
    private static Handler handler() {
        synchronized (Now.requests) {
            if (Now.handler == null) {
                HandlerThread t = new HandlerThread("ConnectivityThread");
                t.setDaemon(true);
                t.start();
                Now.handler = new Handler(t.getLooper());
            }
            return Now.handler;
        }
    }
    private static Handler handler(Handler h) { if (h == null) throw new NullPointerException("Handler cannot be null."); return new Handler(h.getLooper()); }
    private static void add(NetworkRequest what, NetworkCallback c, PendingIntent p, Handler h, boolean listens, int timeout) {
        Link.need(WHO, "ACCESS_NETWORK_STATE");
        if (!listens && what != null) Link.need(WHO, "CHANGE_NETWORK_STATE", "WRITE_SETTINGS");
        Request r = new Request(what, c, p, h, listens);
        synchronized (Now.requests) {
            c.state = NetworkCallback.USED;
            Now.requests.add(r);
            watch();
            look();
            if (timeout > 0 && !r.once) h.postDelayed(r::late, timeout);
        }
    }
    private static NetworkCallback check(NetworkRequest what, NetworkCallback c) {
        if (c == null) throw new NullPointerException("null NetworkCallback");
        if (what == null) throw new IllegalArgumentException("null NetworkCapabilities");
        return c;
    }
    /** Something that sends an intent instead. */
    private static NetworkCallback sender(PendingIntent p) {
        if (p == null) throw new NullPointerException("PendingIntent cannot be null.");
        return new NetworkCallback() { @Override public void onAvailable(Network n) { try { p.send(); } catch (PendingIntent.CanceledException e) { unregister(p); } } };
    }

    public void registerDefaultNetworkCallback(NetworkCallback c) { registerDefaultNetworkCallback(c, handler()); }
    public void registerDefaultNetworkCallback(NetworkCallback c, Handler h) { if (c == null) throw new NullPointerException("null NetworkCallback"); add(null, c, null, handler(h), false, 0); }
    public void registerNetworkCallback(NetworkRequest r, NetworkCallback c) { registerNetworkCallback(r, c, handler()); }
    public void registerNetworkCallback(NetworkRequest r, NetworkCallback c, Handler h) { add(r, check(r, c), null, handler(h), true, 0); }
    public void registerNetworkCallback(NetworkRequest r, PendingIntent p) { NetworkCallback c = check(r, sender(p)); unregister(p); add(r, c, p, handler(), true, 0); }
    public void registerBestMatchingNetworkCallback(NetworkRequest r, NetworkCallback c, Handler h) { add(r, check(r, c), null, handler(h), true, 0); }
    public void requestNetwork(NetworkRequest r, NetworkCallback c) { requestNetwork(r, c, handler()); }
    public void requestNetwork(NetworkRequest r, NetworkCallback c, Handler h) { add(r, check(r, c), null, handler(h), false, 0); }
    public void requestNetwork(NetworkRequest r, NetworkCallback c, int timeout) { requestNetwork(r, c, handler(), timeout); }
    public void requestNetwork(NetworkRequest r, NetworkCallback c, Handler h, int timeout) { if (timeout <= 0) throw new IllegalArgumentException("Non-positive timeout: " + timeout); add(r, check(r, c), null, handler(h), false, timeout); }
    public void requestNetwork(NetworkRequest r, PendingIntent p) { NetworkCallback c = check(r, sender(p)); unregister(p); add(r, c, p, handler(), false, 0); }

    public void unregisterNetworkCallback(NetworkCallback c) {
        if (c == null) throw new NullPointerException("null NetworkCallback");
        synchronized (Now.requests) {
            if (c.state == NetworkCallback.NEW) throw new IllegalArgumentException("NetworkCallback was not registered");
            for (Request r : new ArrayList<>(Now.requests)) if (r.callback == c) r.drop();
        }
    }
    private static void unregister(PendingIntent p) { synchronized (Now.requests) { for (Request r : new ArrayList<>(Now.requests)) if (p.equals(r.intent)) r.drop(); } }
    public void unregisterNetworkCallback(PendingIntent p) { if (p == null) throw new NullPointerException("PendingIntent cannot be null."); unregister(p); }
    public void releaseNetworkRequest(PendingIntent p) { unregisterNetworkCallback(p); }

    // ---- questions ----

    private static Network active() { Link.need(WHO, "ACCESS_NETWORK_STATE"); return look(false); }
    /** The state of the network as it was looked at last. */
    private static NetworkInfo info(int type) { return NetworkInfo.of(type, type == TYPE_WIFI ? "WIFI" : type == TYPE_MOBILE ? "MOBILE" : "VPN", type == TYPE_WIFI && Now.network != null); }
    public Network getActiveNetwork() { return active(); }
    public NetworkInfo getActiveNetworkInfo() { synchronized (Now.requests) { return active() == null ? null : info(TYPE_WIFI); } }
    public Network[] getAllNetworks() { Network n = active(); return n == null ? new Network[0] : new Network[] {n}; }
    /** Kinds that a telephone has. Of others there is not even a state. */
    public NetworkInfo getNetworkInfo(int type) { synchronized (Now.requests) { active(); return type == TYPE_WIFI || type == TYPE_MOBILE || type == TYPE_VPN ? info(type) : null; } }
    public NetworkInfo getNetworkInfo(Network n) { synchronized (Now.requests) { return active() != null && Now.network.equals(n) ? info(TYPE_WIFI) : null; } }
    public NetworkInfo[] getAllNetworkInfo() { synchronized (Now.requests) { active(); return new NetworkInfo[] {info(TYPE_MOBILE), info(TYPE_WIFI), info(TYPE_VPN)}; } }
    public NetworkCapabilities getNetworkCapabilities(Network n) { synchronized (Now.requests) { return active() != null && Now.network.equals(n) ? capabilities(Now.link) : null; } }
    public LinkProperties getLinkProperties(Network n) { synchronized (Now.requests) { return active() != null && Now.network.equals(n) ? LinkProperties.of(Now.link) : null; } }
    public boolean isActiveNetworkMetered() { return active() == null; }
    public int getRestrictBackgroundStatus() { return RESTRICT_BACKGROUND_STATUS_DISABLED; }
    public int getMultipathPreference(Network n) { return MULTIPATH_PREFERENCE_HANDOVER | MULTIPATH_PREFERENCE_RELIABILITY | MULTIPATH_PREFERENCE_PERFORMANCE; }
    public static boolean isNetworkTypeValid(int type) { return type >= 0 && type <= 18; }
    public ProxyInfo getDefaultProxy() { String h = Proxy.getDefaultHost(); return h == null ? null : ProxyInfo.buildDirectProxy(h, Proxy.getDefaultPort()); }
    public int getNetworkPreference() { return DEFAULT_NETWORK_PREFERENCE; }
    public void setNetworkPreference(int type) { }
    public boolean getBackgroundDataSetting() { return true; }
    public byte[] getNetworkWatchlistConfigHash() { return null; }
    public int getConnectionOwnerUid(int protocol, InetSocketAddress local, InetSocketAddress remote) { return -1; }
    /** An app that has found out more than Android wants a second look. */
    public void reportBadNetwork(Network n) { active(); }
    public void reportNetworkConnectivity(Network n, boolean good) { active(); }
    public boolean requestBandwidthUpdate(Network n) { return n != null && n.equals(active()); }

    public boolean isDefaultNetworkActive() { return look(false) != null; }
    public void addDefaultNetworkActiveListener(OnNetworkActiveListener l) { if (l == null) throw new NullPointerException(); synchronized (Now.requests) { Now.listeners.add(l); } }
    public void removeDefaultNetworkActiveListener(OnNetworkActiveListener l) { synchronized (Now.requests) { if (!Now.listeners.remove(l)) throw new IllegalArgumentException("Listener was not registered."); } }

    /** With only one network this changes nothing, but it can be asked for. */
    public boolean bindProcessToNetwork(Network n) { return setProcessDefaultNetwork(n); }
    public static boolean setProcessDefaultNetwork(Network n) { if (n != null && !n.equals(look(false))) return false; Now.bound = n; return true; }
    public Network getBoundNetworkForProcess() { return Now.bound; }
    public static Network getProcessDefaultNetwork() { return Now.bound; }
}
