package javax.net.ssl;

import java.security.AlgorithmConstraints;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SSLParameters {
    private String[] suites, protocols, applications = new String[0];
    private boolean want, need, order;
    private AlgorithmConstraints constraints;
    private String identification;
    private List<SNIServerName> names;
    private Collection<SNIMatcher> matchers;
    private boolean retransmissions = true;
    private int packet;

    public SSLParameters() { }
    public SSLParameters(String[] cipherSuites) { setCipherSuites(cipherSuites); }
    public SSLParameters(String[] cipherSuites, String[] protocols) { setCipherSuites(cipherSuites); setProtocols(protocols); }
    private static String[] copy(String[] s) { return s == null ? null : s.clone(); }
    public String[] getCipherSuites() { return copy(suites); }
    public void setCipherSuites(String[] s) { suites = copy(s); }
    public String[] getProtocols() { return copy(protocols); }
    public void setProtocols(String[] s) { protocols = copy(s); }
    public boolean getWantClientAuth() { return want; }
    public void setWantClientAuth(boolean w) { want = w; need = false; }
    public boolean getNeedClientAuth() { return need; }
    public void setNeedClientAuth(boolean n) { want = false; need = n; }
    public AlgorithmConstraints getAlgorithmConstraints() { return constraints; }
    public void setAlgorithmConstraints(AlgorithmConstraints c) { constraints = c; }
    public String getEndpointIdentificationAlgorithm() { return identification; }
    public void setEndpointIdentificationAlgorithm(String a) { identification = a; }
    public final void setServerNames(List<SNIServerName> n) {
        if (n == null) { names = null; return; }
        Set<Integer> types = new HashSet<>();
        for (SNIServerName s : n) if (!types.add(s.getType())) throw new IllegalArgumentException("Duplicated server name of type " + s.getType());
        names = Collections.unmodifiableList(new ArrayList<>(n));
    }
    public final List<SNIServerName> getServerNames() { return names; }
    public final void setSNIMatchers(Collection<SNIMatcher> m) {
        if (m == null) { matchers = null; return; }
        Set<Integer> types = new HashSet<>();
        for (SNIMatcher s : m) if (!types.add(s.getType())) throw new IllegalArgumentException("Duplicated server name of type " + s.getType());
        matchers = Collections.unmodifiableList(new ArrayList<>(m));
    }
    public final Collection<SNIMatcher> getSNIMatchers() { return matchers; }
    public final void setUseCipherSuitesOrder(boolean o) { order = o; }
    public final boolean getUseCipherSuitesOrder() { return order; }
    public void setEnableRetransmissions(boolean on) { retransmissions = on; }
    public boolean getEnableRetransmissions() { return retransmissions; }
    public void setMaximumPacketSize(int n) { if (n < 0) throw new IllegalArgumentException("The maximum packet size cannot be negative"); packet = n; }
    public int getMaximumPacketSize() { return packet; }
    public String[] getApplicationProtocols() { return applications.clone(); }
    public void setApplicationProtocols(String[] p) {
        if (p == null) throw new IllegalArgumentException("protocols was null");
        for (String s : p) if (s == null || s.isEmpty()) throw new IllegalArgumentException("An element of protocols was null/empty");
        applications = p.clone();
    }
}
