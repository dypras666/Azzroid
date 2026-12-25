package android.net.wifi;

import android.net.DhcpInfo;
import android.os.WorkSource;
import azz.Link;
import azz.Status;
import java.net.InterfaceAddress;
import java.util.ArrayList;
import java.util.List;

/** What apps want to know of Wi-Fi. They cannot change anything about it, and of other networks they see none. There is one such object, made without its constructor. */
public class WifiManager {
    public static final String UNKNOWN_SSID = "<unknown ssid>";
    public static final String WIFI_STATE_CHANGED_ACTION = "android.net.wifi.WIFI_STATE_CHANGED", NETWORK_STATE_CHANGED_ACTION = "android.net.wifi.STATE_CHANGE", SCAN_RESULTS_AVAILABLE_ACTION = "android.net.wifi.SCAN_RESULTS", RSSI_CHANGED_ACTION = "android.net.wifi.RSSI_CHANGED",
        SUPPLICANT_CONNECTION_CHANGE_ACTION = "android.net.wifi.supplicant.CONNECTION_CHANGE", SUPPLICANT_STATE_CHANGED_ACTION = "android.net.wifi.supplicant.STATE_CHANGE", NETWORK_IDS_CHANGED_ACTION = "android.net.wifi.NETWORK_IDS_CHANGED", ACTION_PICK_WIFI_NETWORK = "android.net.wifi.PICK_WIFI_NETWORK";
    public static final String EXTRA_WIFI_STATE = "wifi_state", EXTRA_PREVIOUS_WIFI_STATE = "previous_wifi_state", EXTRA_NETWORK_INFO = "networkInfo", EXTRA_WIFI_INFO = "wifiInfo", EXTRA_BSSID = "bssid", EXTRA_NEW_RSSI = "newRssi", EXTRA_NEW_STATE = "newState", EXTRA_RESULTS_UPDATED = "resultsUpdated",
        EXTRA_SUPPLICANT_CONNECTED = "connected", EXTRA_SUPPLICANT_ERROR = "supplicantError";
    public static final int WIFI_STATE_DISABLING = 0, WIFI_STATE_DISABLED = 1, WIFI_STATE_ENABLING = 2, WIFI_STATE_ENABLED = 3, WIFI_STATE_UNKNOWN = 4;
    public static final int WIFI_MODE_FULL = 1, WIFI_MODE_SCAN_ONLY = 2, WIFI_MODE_FULL_HIGH_PERF = 3, WIFI_MODE_FULL_LOW_LATENCY = 4;
    private static final String WHO = "WifiService";

    private static void see() { Link.need(WHO, "ACCESS_WIFI_STATE"); }
    private static void change() { Link.need(WHO, "CHANGE_WIFI_STATE"); }
    public int getWifiState() { see(); return Status.offline() ? WIFI_STATE_DISABLED : WIFI_STATE_ENABLED; }
    public boolean isWifiEnabled() { return getWifiState() == WIFI_STATE_ENABLED; }
    public WifiInfo getConnectionInfo() { see(); return new WifiInfo(Link.recent()); }
    public DhcpInfo getDhcpInfo() {
        see();
        DhcpInfo d = new DhcpInfo();
        Link l = Link.recent();
        InterfaceAddress a = l == null ? null : l.four();
        if (a == null) return d;
        d.ipAddress = Link.number(a.getAddress());
        d.gateway = d.serverAddress = Link.first(l.gateways, 0);
        d.netmask = Link.mask(a.getNetworkPrefixLength());
        d.dns1 = Link.first(l.servers, 0);
        d.dns2 = Link.first(l.servers, 1);
        d.leaseDuration = 86400;
        return d;
    }
    public List<ScanResult> getScanResults() { see(); return new ArrayList<>(); }
    public List<WifiConfiguration> getConfiguredNetworks() { see(); return new ArrayList<>(); }
    public List<WifiConfiguration> getCallerConfiguredNetworks() { see(); return new ArrayList<>(); }

    // Whatever an app wants to change, it does not succeed, as on Android 10 and later.
    public boolean setWifiEnabled(boolean on) { change(); return false; }
    public boolean startScan() { change(); return false; }
    public int addNetwork(WifiConfiguration c) { change(); return -1; }
    public int updateNetwork(WifiConfiguration c) { change(); return -1; }
    public boolean removeNetwork(int id) { change(); return false; }
    public boolean enableNetwork(int id, boolean only) { change(); return false; }
    public boolean disableNetwork(int id) { change(); return false; }
    public boolean disconnect() { change(); return false; }
    public boolean reconnect() { change(); return false; }
    public boolean reassociate() { change(); return false; }
    public boolean saveConfiguration() { change(); return false; }
    public boolean pingSupplicant() { return isWifiEnabled(); }

    public boolean isScanAlwaysAvailable() { return false; }
    public boolean isScanThrottleEnabled() { return true; }
    public boolean isP2pSupported() { return false; }
    public boolean isDeviceToApRttSupported() { return false; }
    public boolean isPreferredNetworkOffloadSupported() { return false; }
    public boolean isTdlsSupported() { return false; }
    public boolean isEnhancedPowerReportingSupported() { return false; }
    public boolean is24GHzBandSupported() { return true; }
    public boolean is5GHzBandSupported() { return true; }
    public boolean is6GHzBandSupported() { return false; }
    public boolean is60GHzBandSupported() { return false; }

    private static final int WORST = -100, BEST = -55, LEVELS = 5;
    public static int calculateSignalLevel(int rssi, int levels) { return rssi <= WORST ? 0 : rssi >= BEST ? levels - 1 : (int) ((float) (rssi - WORST) * (levels - 1) / (BEST - WORST)); }
    public int calculateSignalLevel(int rssi) { return calculateSignalLevel(rssi, LEVELS); }
    public int getMaxSignalLevel() { return LEVELS - 1; }
    public static int compareSignalLevel(int a, int b) { return a - b; }

    // ---- locks ----

    /** Keeps the radio awake, which it is anyway. */
    private static final class Held {
        private final String kind, tag;
        private boolean counted = true;
        private int n;
        Held(String kind, String tag) { this.kind = kind; this.tag = tag; }
        synchronized void acquire() { n = counted ? n + 1 : 1; }
        synchronized void release() {
            if (n == 0 && counted) throw new RuntimeException(kind + " under-locked " + tag);
            n = counted ? n - 1 : 0;
        }
        synchronized boolean held() { return n > 0; }
        synchronized void count(boolean on) { counted = on; }
        @Override public synchronized String toString() { return kind + "{ " + Integer.toHexString(System.identityHashCode(this)) + "; " + (n > 0 ? "held; " : "") + (counted ? "refcounted: refcount = " + n : "not refcounted") + " }"; }
    }
    public class WifiLock {
        private final Held h;
        private WifiLock(String tag) { h = new Held("WifiLock", tag); }
        public void acquire() { Link.need(WHO, "WAKE_LOCK"); h.acquire(); }
        public void release() { h.release(); }
        public void setReferenceCounted(boolean on) { h.count(on); }
        public boolean isHeld() { return h.held(); }
        public void setWorkSource(WorkSource s) { }
        @Override public String toString() { return h.toString(); }
    }
    public class MulticastLock {
        private final Held h;
        private MulticastLock(String tag) { h = new Held("MulticastLock", tag); }
        public void acquire() { Link.need(WHO, "CHANGE_WIFI_MULTICAST_STATE"); h.acquire(); }
        public void release() { h.release(); }
        public void setReferenceCounted(boolean on) { h.count(on); }
        public boolean isHeld() { return h.held(); }
        @Override public String toString() { return h.toString(); }
    }
    public WifiLock createWifiLock(String tag) { return new WifiLock(tag); }
    public WifiLock createWifiLock(int mode, String tag) { return new WifiLock(tag); }
    public MulticastLock createMulticastLock(String tag) { return new MulticastLock(tag); }
}
