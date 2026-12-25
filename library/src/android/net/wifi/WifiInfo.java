package android.net.wifi;

import android.net.NetworkInfo;
import android.net.Packed;
import android.net.TransportInfo;
import azz.Link;
import azz.Sock;
import java.net.InetAddress;
import java.net.InterfaceAddress;

/** The network of Wi-Fi that this computer is in. Like on a telephone without the user's leave, its name is not told. */
public class WifiInfo extends Packed implements TransportInfo {
    public static final String LINK_SPEED_UNITS = "Mbps", FREQUENCY_UNITS = "MHz";
    public static final int LINK_SPEED_UNKNOWN = -1;
    private static final String NO_ADDRESS = "02:00:00:00:00:00";
    /** A good one: how it really is nobody has asked. */
    private static final int RSSI = -50, NO_RSSI = -127, SPEED = 433, FREQUENCY = 5180, WIFI_5 = 5;
    private final boolean connected;
    private final int address;

    /** Not in any network with null. */
    public WifiInfo(Link l) { connected = l != null; InterfaceAddress a = connected ? l.four() : null; address = a == null ? 0 : Link.number(a.getAddress()); }
    public String getSSID() { return WifiManager.UNKNOWN_SSID; }
    public String getBSSID() { return connected ? NO_ADDRESS : null; }
    public String getMacAddress() { return NO_ADDRESS; }
    public boolean getHiddenSSID() { return false; }
    public int getIpAddress() { return address; }
    public int getNetworkId() { return -1; }
    public int getRssi() { return connected ? RSSI : NO_RSSI; }
    public int getLinkSpeed() { return connected ? SPEED : LINK_SPEED_UNKNOWN; }
    public int getTxLinkSpeedMbps() { return getLinkSpeed(); }
    public int getRxLinkSpeedMbps() { return getLinkSpeed(); }
    public int getMaxSupportedTxLinkSpeedMbps() { return getLinkSpeed(); }
    public int getMaxSupportedRxLinkSpeedMbps() { return getLinkSpeed(); }
    public int getFrequency() { return connected ? FREQUENCY : -1; }
    public int getWifiStandard() { return connected ? WIFI_5 : 0; }
    public int getCurrentSecurityType() { return -1; }
    public int getSubscriptionId() { return -1; }
    public boolean isRestricted() { return false; }
    public String getPasspointFqdn() { return null; }
    public String getPasspointProviderFriendlyName() { return null; }
    public String getPasspointUniqueId() { return null; }
    public SupplicantState getSupplicantState() { return connected ? SupplicantState.COMPLETED : SupplicantState.DISCONNECTED; }
    public static NetworkInfo.DetailedState getDetailedStateOf(SupplicantState s) {
        switch (s) {
            case DISCONNECTED: case INTERFACE_DISABLED: case INACTIVE: case DORMANT: return NetworkInfo.DetailedState.DISCONNECTED;
            case SCANNING: return NetworkInfo.DetailedState.SCANNING;
            case AUTHENTICATING: case ASSOCIATING: case ASSOCIATED: return NetworkInfo.DetailedState.CONNECTING;
            case FOUR_WAY_HANDSHAKE: case GROUP_HANDSHAKE: return NetworkInfo.DetailedState.AUTHENTICATING;
            case COMPLETED: return NetworkInfo.DetailedState.CONNECTED;
            case UNINITIALIZED: return NetworkInfo.DetailedState.IDLE;
            default: return NetworkInfo.DetailedState.FAILED;
        }
    }
    @Override public boolean equals(Object o) { return o instanceof WifiInfo && connected == ((WifiInfo) o).connected && address == ((WifiInfo) o).address; }
    @Override public int hashCode() { return address; }
    @Override public String toString() {
        InetAddress a = Sock.address(new byte[] {(byte) address, (byte) (address >> 8), (byte) (address >> 16), (byte) (address >> 24)}, 0);
        return "SSID: " + getSSID() + ", BSSID: " + (connected ? getBSSID() : "<none>") + ", MAC: " + getMacAddress() + ", IP: " + (address == 0 ? null : a) + ", Supplicant state: " + getSupplicantState() + ", RSSI: " + getRssi() + ", Link speed: " + getLinkSpeed() + LINK_SPEED_UNITS + ", Frequency: " + getFrequency() + FREQUENCY_UNITS + ", Net ID: -1";
    }
}
