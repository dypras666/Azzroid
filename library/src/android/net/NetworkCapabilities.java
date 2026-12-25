package android.net;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** What a network can do and which way it goes. */
public final class NetworkCapabilities extends Packed {
    public static final int NET_CAPABILITY_MMS = 0, NET_CAPABILITY_SUPL = 1, NET_CAPABILITY_DUN = 2, NET_CAPABILITY_FOTA = 3, NET_CAPABILITY_IMS = 4, NET_CAPABILITY_CBS = 5, NET_CAPABILITY_WIFI_P2P = 6, NET_CAPABILITY_IA = 7, NET_CAPABILITY_RCS = 8,
        NET_CAPABILITY_XCAP = 9, NET_CAPABILITY_EIMS = 10, NET_CAPABILITY_NOT_METERED = 11, NET_CAPABILITY_INTERNET = 12, NET_CAPABILITY_NOT_RESTRICTED = 13, NET_CAPABILITY_TRUSTED = 14, NET_CAPABILITY_NOT_VPN = 15, NET_CAPABILITY_VALIDATED = 16,
        NET_CAPABILITY_CAPTIVE_PORTAL = 17, NET_CAPABILITY_NOT_ROAMING = 18, NET_CAPABILITY_FOREGROUND = 19, NET_CAPABILITY_NOT_CONGESTED = 20, NET_CAPABILITY_NOT_SUSPENDED = 21, NET_CAPABILITY_MCX = 23, NET_CAPABILITY_TEMPORARILY_NOT_METERED = 25,
        NET_CAPABILITY_ENTERPRISE = 29, NET_CAPABILITY_HEAD_UNIT = 32, NET_CAPABILITY_MMTEL = 33, NET_CAPABILITY_PRIORITIZE_LATENCY = 34, NET_CAPABILITY_PRIORITIZE_BANDWIDTH = 35, NET_CAPABILITY_LOCAL_NETWORK = 36;
    public static final int NET_ENTERPRISE_ID_1 = 1, NET_ENTERPRISE_ID_2 = 2, NET_ENTERPRISE_ID_3 = 3, NET_ENTERPRISE_ID_4 = 4, NET_ENTERPRISE_ID_5 = 5;
    public static final int TRANSPORT_CELLULAR = 0, TRANSPORT_WIFI = 1, TRANSPORT_BLUETOOTH = 2, TRANSPORT_ETHERNET = 3, TRANSPORT_VPN = 4, TRANSPORT_WIFI_AWARE = 5, TRANSPORT_LOWPAN = 6, TRANSPORT_USB = 8, TRANSPORT_THREAD = 9, TRANSPORT_SATELLITE = 10;
    public static final int SIGNAL_STRENGTH_UNSPECIFIED = Integer.MIN_VALUE;
    private static final String[] CAN = ("MMS SUPL DUN FOTA IMS CBS WIFI_P2P IA RCS XCAP EIMS NOT_METERED INTERNET NOT_RESTRICTED TRUSTED NOT_VPN VALIDATED CAPTIVE_PORTAL NOT_ROAMING FOREGROUND NOT_CONGESTED NOT_SUSPENDED OEM_PAID MCX PARTIAL_CONNECTIVITY "
        + "TEMPORARILY_NOT_METERED OEM_PRIVATE VEHICLE_INTERNAL NOT_VCN_MANAGED ENTERPRISE VSIM BIP HEAD_UNIT MMTEL PRIORITIZE_LATENCY PRIORITIZE_BANDWIDTH LOCAL_NETWORK").split(" ");
    private static final String[] GOES = "CELLULAR WIFI BLUETOOTH ETHERNET VPN WIFI_AWARE LOWPAN TEST USB THREAD SATELLITE".split(" ");

    /** One bit for each. */
    long can, goes;
    NetworkSpecifier specifier;
    private TransportInfo info;
    private int kbps;

    /** With what a request asks for if it says nothing. */
    public NetworkCapabilities() { can = 1L << NET_CAPABILITY_NOT_RESTRICTED | 1L << NET_CAPABILITY_TRUSTED | 1L << NET_CAPABILITY_NOT_VPN; }
    public NetworkCapabilities(NetworkCapabilities c) { if (c != null) { can = c.can; goes = c.goes; specifier = c.specifier; info = c.info; kbps = c.kbps; } }
    /** Those of the one network that there is. */
    static NetworkCapabilities wifi(TransportInfo info, int kbps) {
        NetworkCapabilities c = new NetworkCapabilities();
        for (int k : new int[] {NET_CAPABILITY_NOT_METERED, NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED, NET_CAPABILITY_NOT_ROAMING, NET_CAPABILITY_FOREGROUND, NET_CAPABILITY_NOT_CONGESTED, NET_CAPABILITY_NOT_SUSPENDED}) c.can |= 1L << k;
        c.goes = 1 << TRANSPORT_WIFI;
        c.info = info;
        c.kbps = kbps;
        return c;
    }
    static long capability(int k) { if (k < 0 || k >= CAN.length) throw new IllegalArgumentException("NetworkCapability " + k + " out of range"); return 1L << k; }
    static long transport(int k) { if (k < 0 || k >= GOES.length) throw new IllegalArgumentException("Invalid TransportType " + k); return 1L << k; }
    static int[] numbers(long bits) { int[] all = new int[Long.bitCount(bits)]; for (int i = 0; i < all.length; i++, bits &= bits - 1) all[i] = Long.numberOfTrailingZeros(bits); return all; }

    public boolean hasCapability(int k) { return k >= 0 && k < CAN.length && (can >> k & 1) != 0; }
    public boolean hasTransport(int k) { return k >= 0 && k < GOES.length && (goes >> k & 1) != 0; }
    public int[] getCapabilities() { return numbers(can); }
    public int[] getEnterpriseIds() { return new int[0]; }
    public boolean hasEnterpriseId(int id) { return false; }
    public int getOwnerUid() { return -1; }
    public int getLinkUpstreamBandwidthKbps() { return kbps; }
    public int getLinkDownstreamBandwidthKbps() { return kbps; }
    public NetworkSpecifier getNetworkSpecifier() { return specifier; }
    public TransportInfo getTransportInfo() { return info; }
    public int getSignalStrength() { return info == null ? SIGNAL_STRENGTH_UNSPECIFIED : ((android.net.wifi.WifiInfo) info).getRssi(); }
    public Set<Integer> getSubscriptionIds() { return new HashSet<>(); }

    @Override public boolean equals(Object o) {
        if (!(o instanceof NetworkCapabilities)) return false;
        NetworkCapabilities c = (NetworkCapabilities) o;
        return can == c.can && goes == c.goes && kbps == c.kbps && Objects.equals(specifier, c.specifier) && Objects.equals(info, c.info);
    }
    @Override public int hashCode() { return Long.hashCode(can) + 31 * Long.hashCode(goes); }
    private static void names(StringBuilder b, String what, String[] names, long bits) {
        if (bits == 0) return;
        b.append(what);
        String and = " ";
        for (int k : numbers(bits)) { b.append(and).append(names[k]); and = "&"; }
    }
    @Override public String toString() {
        StringBuilder b = new StringBuilder("[");
        names(b, " Transports:", GOES, goes);
        names(b, " Capabilities:", CAN, can);
        if (kbps > 0) b.append(" LinkUpBandwidth>=").append(kbps).append("Kbps LinkDnBandwidth>=").append(kbps).append("Kbps");
        if (specifier != null) b.append(" Specifier: <").append(specifier).append(">");
        if (info != null) b.append(" TransportInfo: <").append(info).append("> SignalStrength: ").append(getSignalStrength());
        return b.append("]").toString();
    }
}
