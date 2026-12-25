package android.net;

/** The state of a kind of network. New programs use NetworkCapabilities instead. */
public class NetworkInfo extends Packed {
    public enum State { CONNECTING, CONNECTED, SUSPENDED, DISCONNECTING, DISCONNECTED, UNKNOWN }
    public enum DetailedState {
        IDLE(State.DISCONNECTED), SCANNING(State.DISCONNECTED), CONNECTING(State.CONNECTING), AUTHENTICATING(State.CONNECTING), OBTAINING_IPADDR(State.CONNECTING), CONNECTED(State.CONNECTED), SUSPENDED(State.SUSPENDED),
        DISCONNECTING(State.DISCONNECTING), DISCONNECTED(State.DISCONNECTED), FAILED(State.DISCONNECTED), BLOCKED(State.DISCONNECTED), VERIFYING_POOR_LINK(State.CONNECTING), CAPTIVE_PORTAL_CHECK(State.CONNECTING);
        private final State state;
        DetailedState(State s) { state = s; }
    }
    private final int type, subtype;
    private final String typeName, subtypeName;
    private DetailedState state = DetailedState.IDLE;
    private String reason, extra;
    private boolean available = true;

    public NetworkInfo(int type, int subtype, String typeName, String subtypeName) {
        if (!ConnectivityManager.isNetworkTypeValid(type) && type != -1) throw new IllegalArgumentException("Invalid network type: " + type);
        this.type = type;
        this.subtype = subtype;
        this.typeName = typeName;
        this.subtypeName = subtypeName;
    }
    static NetworkInfo of(int type, String name, boolean connected) {
        NetworkInfo i = new NetworkInfo(type, 0, name, "");
        i.setDetailedState(connected ? DetailedState.CONNECTED : DetailedState.DISCONNECTED, null, "");
        i.available = connected;
        return i;
    }

    public int getType() { return type; }
    public int getSubtype() { return subtype; }
    public String getTypeName() { return typeName; }
    public String getSubtypeName() { return subtypeName; }
    public boolean isConnectedOrConnecting() { return getState() == State.CONNECTED || getState() == State.CONNECTING; }
    public boolean isConnected() { return getState() == State.CONNECTED; }
    public boolean isAvailable() { return available; }
    public boolean isFailover() { return false; }
    public boolean isRoaming() { return false; }
    public State getState() { return state.state; }
    public DetailedState getDetailedState() { return state; }
    public void setDetailedState(DetailedState state, String reason, String extraInfo) { if (state == null) throw new NullPointerException(); this.state = state; this.reason = reason; extra = extraInfo; }
    public String getReason() { return reason; }
    public String getExtraInfo() { return extra; }
    @Override public String toString() { return "[type: " + typeName + "[" + subtypeName + "], state: " + getState() + "/" + state + ", reason: " + (reason == null ? "(unspecified)" : reason) + ", extra: " + (extra == null ? "(none)" : extra) + ", failover: false, available: " + available + ", roaming: false]"; }
}
