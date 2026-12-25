package android.net;

import java.util.HashSet;
import java.util.Set;

/** What a network must be like for a program to be interested in it. */
public class NetworkRequest extends Packed {
    private final NetworkCapabilities c;
    private NetworkRequest(NetworkCapabilities c) { this.c = c; }

    public static class Builder {
        private final NetworkCapabilities c;
        public Builder() { c = new NetworkCapabilities(); }
        public Builder(NetworkRequest r) { if (r == null) throw new NullPointerException(); c = new NetworkCapabilities(r.c); }
        public NetworkRequest build() { return new NetworkRequest(new NetworkCapabilities(c)); }
        public Builder addCapability(int k) { c.can |= NetworkCapabilities.capability(k); return this; }
        public Builder removeCapability(int k) { c.can &= ~NetworkCapabilities.capability(k); return this; }
        public Builder clearCapabilities() { c.can = 0; return this; }
        public Builder addTransportType(int k) { c.goes |= NetworkCapabilities.transport(k); return this; }
        public Builder removeTransportType(int k) { c.goes &= ~NetworkCapabilities.transport(k); return this; }
        public Builder setNetworkSpecifier(String s) { return setNetworkSpecifier(s == null || s.isEmpty() ? null : new Named(s)); }
        public Builder setNetworkSpecifier(NetworkSpecifier s) {
            if (s != null && Long.bitCount(c.goes) != 1) throw new IllegalStateException("Must have a single transport specified to use setNetworkSpecifier");
            c.specifier = s;
            return this;
        }
        public Builder setSubscriptionIds(Set<Integer> ids) { return this; }
        public Builder setIncludeOtherUidNetworks(boolean on) { return this; }
    }
    private static final class Named extends NetworkSpecifier {
        private final String name;
        Named(String name) { this.name = name; }
        @Override public boolean equals(Object o) { return o instanceof Named && name.equals(((Named) o).name); }
        @Override public int hashCode() { return name.hashCode(); }
        @Override public String toString() { return name; }
    }

    public boolean hasCapability(int k) { return c.hasCapability(k); }
    public boolean hasTransport(int k) { return c.hasTransport(k); }
    public int[] getCapabilities() { return c.getCapabilities(); }
    public int[] getTransportTypes() { return NetworkCapabilities.numbers(c.goes); }
    public NetworkSpecifier getNetworkSpecifier() { return c.specifier; }
    public Set<Integer> getSubscriptionIds() { return new HashSet<>(); }
    public boolean canBeSatisfiedBy(NetworkCapabilities n) { return n != null && (c.can & ~n.can) == 0 && (c.goes == 0 || (c.goes & n.goes) != 0) && (c.specifier == null || c.specifier.equals(n.specifier)); }
    @Override public boolean equals(Object o) { return o instanceof NetworkRequest && c.equals(((NetworkRequest) o).c); }
    @Override public int hashCode() { return c.hashCode(); }
    @Override public String toString() { return "NetworkRequest " + c; }
}
