package id.azzura.test.status;

import android.app.Activity;
import android.content.*;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.telephony.TelephonyManager;
import android.text.format.Formatter;
import android.widget.TextView;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Checks what apps are told about the network, whether there is one or not (`--offline`). */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;
    private TextView view;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ConnectivityManager cm;
    private WifiManager wifi;
    private boolean online;

    private synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    interface Part { void run() throws Exception; }
    private void part(String name, Part p) { try { p.run(); } catch (Throwable t) { synchronized (this) { wrong.append(name).append(": ").append(t).append('\n'); } t.printStackTrace(); } }
    private void throwsIt(String what, Class<?> kind, Part p) { try { p.run(); eq(what, kind, null); } catch (Throwable t) { eq(what, kind, t.getClass()); } }

    /** Writes down everything that it hears. */
    static class Log extends ConnectivityManager.NetworkCallback {
        final BlockingQueue<String> all = new LinkedBlockingQueue<>(); final Set<String> threads = Collections.synchronizedSet(new TreeSet<>()); volatile Network network; volatile NetworkCapabilities capabilities; volatile LinkProperties link;
        private void add(String s) { threads.add(Looper.myLooper() == Looper.getMainLooper() ? "main" : Thread.currentThread().getName()); all.add(s); }
        @Override public void onAvailable(Network n) { network = n; add("available"); }
        @Override public void onLost(Network n) { add("lost"); }
        @Override public void onLosing(Network n, int ms) { add("losing"); }
        @Override public void onUnavailable() { add("unavailable"); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { capabilities = c; add("capabilities"); }
        @Override public void onLinkPropertiesChanged(Network n, LinkProperties p) { link = p; add("link"); }
        @Override public void onBlockedStatusChanged(Network n, boolean b) { add("blocked " + b); }
        /** The next `n` of them, or fewer if nothing more comes. */
        String next(int n) throws InterruptedException { StringBuilder b = new StringBuilder(); while (n-- > 0) { String s = all.poll(3, TimeUnit.SECONDS); if (s == null) break; b.append(b.length() > 0 ? ", " : "").append(s); } return b.toString(); }
    }

    private void state() throws Exception {
        eq("one manager", true, cm == getSystemService(ConnectivityManager.class) && cm == getApplicationContext().getSystemService("connectivity")); Network n = cm.getActiveNetwork(); NetworkInfo i = cm.getActiveNetworkInfo(); online = n != null; eq("info", online, i != null); eq("metered", !online, cm.isActiveNetworkMetered());
        NetworkInfo w = cm.getNetworkInfo(ConnectivityManager.TYPE_WIFI), m = cm.getNetworkInfo(ConnectivityManager.TYPE_MOBILE); eq("wifi", online, w.isConnected()); eq("wifi maybe", online, w.isConnectedOrConnecting()); eq("wifi name", "WIFI", w.getTypeName()); eq("wifi state", online ? NetworkInfo.State.CONNECTED : NetworkInfo.State.DISCONNECTED, w.getState()); eq("wifi details", online ? NetworkInfo.DetailedState.CONNECTED : NetworkInfo.DetailedState.DISCONNECTED, w.getDetailedState());
        eq("mobile", "0 MOBILE false false", m.getType() + " " + m.getTypeName() + " " + m.isConnected() + " " + m.isRoaming()); eq("no such kind", null, cm.getNetworkInfo(ConnectivityManager.TYPE_ETHERNET)); eq("valid", "true false", ConnectivityManager.isNetworkTypeValid(1) + " " + ConnectivityManager.isNetworkTypeValid(99)); int connected = 0; for (NetworkInfo x : cm.getAllNetworkInfo()) if (x.getState() == NetworkInfo.State.CONNECTED) connected++; eq("connected ones", online ? 1 : 0, connected); eq("networks", online ? 1 : 0, cm.getAllNetworks().length);
        eq("nobody's", null, cm.getNetworkCapabilities(null)); eq("nobody's", null, cm.getLinkProperties(null)); Network old = Network.fromNetworkHandle(5L << 32 | 0xcafed00dL); eq("another", null, cm.getNetworkCapabilities(old)); throwsIt("handle", IllegalArgumentException.class, () -> Network.fromNetworkHandle(7)); eq("bind to another", false, cm.bindProcessToNetwork(old)); eq("restricted", 1, cm.getRestrictBackgroundStatus()); eq("proxy", null, cm.getDefaultProxy());
        if (!online) return;
        eq("info", "1 WIFI true true CONNECTED  null", i.getType() + " " + i.getTypeName() + " " + i.isConnected() + " " + i.isAvailable() + " " + i.getState() + " " + i.getExtraInfo() + " " + i.getReason()); eq("info of it", true, cm.getNetworkInfo(n).isConnected()); eq("same one", n, cm.getActiveNetwork()); eq("handle", n, Network.fromNetworkHandle(n.getNetworkHandle())); eq("bind", "true true true null", cm.bindProcessToNetwork(n) + " " + n.equals(cm.getBoundNetworkForProcess()) + " " + cm.bindProcessToNetwork(null) + " " + cm.getBoundNetworkForProcess());
        capabilities(cm.getNetworkCapabilities(n)); link(cm.getLinkProperties(n));
        eq("name", true, n.getByName("localhost").isLoopbackAddress()); try (ServerSocket s = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) { Socket a = n.getSocketFactory().createSocket(InetAddress.getLoopbackAddress(), s.getLocalPort()); throwsIt("bind when connected", SocketException.class, () -> n.bindSocket(a)); a.close(); try (Socket b = new Socket()) { n.bindSocket(b); b.connect(s.getLocalSocketAddress()); eq("bound socket", true, b.isConnected()); } }
    }
    private void capabilities(NetworkCapabilities c) {
        eq("transport", "true false false", c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) + " " + c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) + " " + c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)); for (int k : new int[] {NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED, NetworkCapabilities.NET_CAPABILITY_NOT_METERED, NetworkCapabilities.NET_CAPABILITY_NOT_VPN, NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING, NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED}) eq("can " + k, true, c.hasCapability(k)); eq("cannot", "false false", c.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) + " " + c.hasCapability(-1));
        eq("bandwidth", true, c.getLinkDownstreamBandwidthKbps() > 1000 && c.getLinkUpstreamBandwidthKbps() > 1000); eq("copy", c, new NetworkCapabilities(c)); eq("wifi info", true, Build.VERSION.SDK_INT < 29 || c.getTransportInfo() instanceof WifiInfo); eq("text", true, c.toString().contains("Transports: WIFI") && c.toString().contains("INTERNET"));
        eq("request", "true false true false", new NetworkRequest.Builder().addCapability(12).build().canBeSatisfiedBy(c) + " " + new NetworkRequest.Builder().addTransportType(0).build().canBeSatisfiedBy(c) + " " + new NetworkRequest.Builder().addTransportType(0).addTransportType(1).build().canBeSatisfiedBy(c) + " " + new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_MMS).build().canBeSatisfiedBy(c)); throwsIt("bad capability", IllegalArgumentException.class, () -> new NetworkRequest.Builder().addCapability(99)); throwsIt("bad transport", IllegalArgumentException.class, () -> new NetworkRequest.Builder().addTransportType(-1));
    }
    /** The same address everywhere. */
    private void link(LinkProperties p) throws Exception {
        NetworkInterface n = NetworkInterface.getByName(p.getInterfaceName()); eq("interface", true, n != null && n.isUp() && !n.isLoopback()); eq("addresses", n.getInterfaceAddresses().size(), p.getLinkAddresses().size()); eq("mtu", n.getMTU(), p.getMtu()); InetAddress four = null; int length = 0; for (LinkAddress a : p.getLinkAddresses()) { if (four == null && a.getAddress() instanceof Inet4Address) { four = a.getAddress(); length = a.getPrefixLength(); } eq("ours", n, NetworkInterface.getByInetAddress(a.getAddress())); IpPrefix q = new IpPrefix(a.getAddress(), a.getPrefixLength()); eq("prefix", true, q.contains(a.getAddress())); }
        for (RouteInfo r : p.getRoutes()) { eq("default", r.getDestination().getPrefixLength() == 0, r.isDefaultRoute()); if (r.isDefaultRoute()) eq("matches", true, r.matches(InetAddress.getByName(r.getGateway() instanceof Inet4Address ? "192.0.2.1" : "2001:db8::1"))); } eq("copy", p, p); eq("not the list itself", true, p.getDnsServers() != p.getDnsServers());
        WifiInfo w = wifi.getConnectionInfo(); DhcpInfo d = wifi.getDhcpInfo(); if (four == null) return; eq("address as a number", four.getHostAddress(), Formatter.formatIpAddress(w.getIpAddress())); eq("by DHCP", four.getHostAddress(), Formatter.formatIpAddress(d.ipAddress)); eq("mask", length, Integer.bitCount(d.netmask)); if (length > 0) eq("mask begins", 1, d.netmask & 1); byte[] b = four.getAddress(); eq("as apps do it", four.getHostAddress(), (w.getIpAddress() & 255) + "." + (w.getIpAddress() >> 8 & 255) + "." + (w.getIpAddress() >> 16 & 255) + "." + (w.getIpAddress() >> 24 & 255)); eq("socket address", true, b.length == 4);
    }

    private void wifi() throws Exception {
        WifiInfo w = wifi.getConnectionInfo(); eq("wifi enabled", online ? 3 : wifi.getWifiState(), wifi.getWifiState()); eq("enabled", wifi.getWifiState() == 3, wifi.isWifiEnabled()); eq("names", "<unknown ssid> 02:00:00:00:00:00 -1 false", w.getSSID() + " " + w.getMacAddress() + " " + w.getNetworkId() + " " + w.getHiddenSSID()); eq("supplicant", online ? SupplicantState.COMPLETED : SupplicantState.DISCONNECTED, w.getSupplicantState()); eq("signal", online ? 4 : 0, WifiManager.calculateSignalLevel(w.getRssi(), 5)); eq("levels", "0 1 4", WifiManager.calculateSignalLevel(-100, 5) + " " + WifiManager.calculateSignalLevel(-80, 5) + " " + WifiManager.calculateSignalLevel(-20, 5)); eq("no address", online, w.getIpAddress() != 0); eq("nobody else", "0 0", wifi.getScanResults().size() + " " + wifi.getConfiguredNetworks().size()); eq("not for apps", "false -1 false", wifi.setWifiEnabled(false) + " " + wifi.addNetwork(null) + " " + wifi.enableNetwork(1, true)); eq("state of", NetworkInfo.DetailedState.CONNECTED, WifiInfo.getDetailedStateOf(SupplicantState.COMPLETED)); eq("text", "0.0.0.0 1.2.3.4 255.255.255.0", Formatter.formatIpAddress(0) + " " + Formatter.formatIpAddress(0x04030201) + " " + Formatter.formatIpAddress(0x00ffffff));
        WifiManager.WifiLock l = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "kunci"); eq("lock", false, l.isHeld()); l.acquire(); l.acquire(); l.release(); eq("counted", true, l.isHeld()); l.release(); eq("released", false, l.isHeld()); throwsIt("too often", RuntimeException.class, l::release); WifiManager.MulticastLock m = wifi.createMulticastLock("banyak"); m.setReferenceCounted(false); m.acquire(); m.acquire(); m.release(); m.release(); eq("not counted", false, m.isHeld());
        TelephonyManager t = (TelephonyManager) getSystemService(TELEPHONY_SERVICE); eq("telephone", "0 0 false", t.getDataNetworkType() + " " + t.getDataState() + " " + t.isNetworkRoaming()); eq("telephone", 0, t.getNetworkType());
    }

    private void callbacks() throws Exception {
        String four = "available, capabilities, link, blocked false"; Log a = new Log(), b = new Log(), c = new Log(), d = new Log(), e = new Log(), f = new Log(); NetworkRequest any = new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), mobile = new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).build();
        // On the main thread, to see that nothing comes before registering is over.
        FutureTask<Boolean> quiet = new FutureTask<>(() -> { cm.registerDefaultNetworkCallback(a, main); cm.registerNetworkCallback(any, b, main); SystemClock.sleep(50); return a.all.isEmpty() && b.all.isEmpty(); }); main.post(quiet); eq("not at once", true, quiet.get(5, TimeUnit.SECONDS));
        cm.registerNetworkCallback(any, c); cm.registerNetworkCallback(mobile, d); long t = SystemClock.elapsedRealtime(); cm.requestNetwork(mobile, e, 200); cm.requestNetwork(any, f, main, 200); eq("nothing mobile", "unavailable", e.next(1)); t = SystemClock.elapsedRealtime() - t; eq("in time " + t, true, t >= 195 && t < 1500);
        if (online) { for (Log l : new Log[] {a, b, c, f}) { eq("order", four, l.next(4)); eq("network", cm.getActiveNetwork(), l.network); eq("link", cm.getLinkProperties(l.network), l.link); eq("capabilities", cm.getNetworkCapabilities(l.network), l.capabilities); } eq("on the handler", "[main]", a.threads.toString()); eq("on its own thread", "[ConnectivityThread]", c.threads.toString()); } else eq("nothing here either", "unavailable", f.next(1));
        SystemClock.sleep(100); eq("nothing more", "0 0 0 0 0 0", a.all.size() + " " + b.all.size() + " " + c.all.size() + " " + d.all.size() + " " + e.all.size() + " " + f.all.size()); cm.unregisterNetworkCallback(a); cm.unregisterNetworkCallback(a); cm.unregisterNetworkCallback(b); cm.unregisterNetworkCallback(c); cm.unregisterNetworkCallback(d); cm.unregisterNetworkCallback(e); if (online) cm.unregisterNetworkCallback(f); throwsIt("never registered", IllegalArgumentException.class, () -> cm.unregisterNetworkCallback(new Log())); throwsIt("null", NullPointerException.class, () -> cm.registerDefaultNetworkCallback(null)); throwsIt("null request", IllegalArgumentException.class, () -> cm.registerNetworkCallback(null, new Log())); throwsIt("no time", IllegalArgumentException.class, () -> cm.requestNetwork(any, new Log(), 0)); throwsIt("no handler", NullPointerException.class, () -> cm.registerDefaultNetworkCallback(new Log(), null));
        // Used again, and given back before anything could come.
        cm.registerDefaultNetworkCallback(a); if (online) eq("again", four, a.next(4)); cm.unregisterNetworkCallback(a); Log g = new Log(); FutureTask<Integer> none = new FutureTask<>(() -> { cm.registerDefaultNetworkCallback(g, main); cm.unregisterNetworkCallback(g); return 0; }); main.post(none); none.get(5, TimeUnit.SECONDS); SystemClock.sleep(50); eq("given back", 0, g.all.size()); if (online) for (int i = 0; i < 50; i++) { Log h = new Log(); cm.registerNetworkCallback(any, h); eq("many", four, h.next(4)); cm.unregisterNetworkCallback(h); }
    }

    private void receivers() throws Exception {
        BlockingQueue<Intent> got = new LinkedBlockingQueue<>(); BroadcastReceiver r = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent x) { got.add(x); } }; Intent now = registerReceiver(r, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)); eq("sticky", ConnectivityManager.CONNECTIVITY_ACTION, now == null ? null : now.getAction()); Intent x = got.poll(3, TimeUnit.SECONDS); eq("received", ConnectivityManager.CONNECTIVITY_ACTION, x == null ? null : x.getAction()); eq("no connectivity", !online, x.getBooleanExtra(ConnectivityManager.EXTRA_NO_CONNECTIVITY, false)); eq("type", 1, x.getIntExtra(ConnectivityManager.EXTRA_NETWORK_TYPE, -1)); NetworkInfo i = x.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK_INFO); eq("info", online, i.isConnected()); unregisterReceiver(r);
        eq("only to look", ConnectivityManager.CONNECTIVITY_ACTION, registerReceiver(null, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)).getAction()); IntentFilter f = new IntentFilter(); f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION); f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION); registerReceiver(r, f); Set<String> two = new TreeSet<>(); for (int k = 0; k < 2; k++) { x = got.poll(3, TimeUnit.SECONDS); two.add(x == null ? "null" : x.getAction()); if (x != null && x.getAction().equals(WifiManager.WIFI_STATE_CHANGED_ACTION)) eq("wifi state", wifi.getWifiState(), x.getIntExtra(WifiManager.EXTRA_WIFI_STATE, -1)); } eq("wifi", "[android.net.wifi.STATE_CHANGE, android.net.wifi.WIFI_STATE_CHANGED]", two.toString()); unregisterReceiver(r); eq("another", null, registerReceiver(r, new IntentFilter("id.azzura.nothing"))); unregisterReceiver(r); SystemClock.sleep(50); eq("nothing more", 0, got.size());
    }

    private void traffic() throws Exception {
        int me = android.os.Process.myUid(); long in = TrafficStats.getUidRxBytes(me), out = TrafficStats.getUidTxBytes(me); try (ServerSocket s = new ServerSocket(0, 5, InetAddress.getLoopbackAddress()); Socket a = new Socket(InetAddress.getLoopbackAddress(), s.getLocalPort()); Socket b = s.accept()) { a.getOutputStream().write(new byte[1000]); int n = 0; while (n < 1000) n += b.getInputStream().read(new byte[2000]); } eq("received", 1000L, TrafficStats.getUidRxBytes(me) - in); eq("sent", 1000L, TrafficStats.getUidTxBytes(me) - out); eq("others", -1L, TrafficStats.getUidRxBytes(me + 1)); long all = TrafficStats.getTotalRxBytes(); eq("all", true, all >= -1); eq("mobile", 0L, TrafficStats.getMobileRxBytes()); eq("tags", "-1 5 6 -1", TrafficStats.getThreadStatsTag() + " " + tag(5) + " " + tag(6) + " " + tag(-1));
        eq("permissions", "0 0", checkSelfPermission("android.permission.ACCESS_NETWORK_STATE") + " " + getPackageManager().checkPermission("android.permission.INTERNET", getPackageName()));
    }
    /** Sockets with names, which nobody outside the app can reach. */
    private void local() throws Exception {
        String name = "azzura.status"; throwsIt("nobody", java.io.IOException.class, () -> new LocalSocket().connect(new LocalSocketAddress(name))); LocalServerSocket s = new LocalServerSocket(name); throwsIt("in use", java.io.IOException.class, () -> new LocalServerSocket(name)); Thread t = new Thread(() -> part("echo", () -> { for (int i = 0; i < 3; i++) try (LocalSocket c = s.accept()) { int n; byte[] b = new byte[100]; while ((n = c.getInputStream().read(b)) > 0) c.getOutputStream().write(b, 0, n); } })); t.start();
        for (int i = 0; i < 3; i++) try (LocalSocket c = new LocalSocket()) { eq("connected", false, c.isConnected()); c.connect(new LocalSocketAddress(name)); byte[] b = new byte[5000]; new Random(i).nextBytes(b); new Thread(() -> part("write", () -> { c.getOutputStream().write(b); c.shutdownOutput(); })).start(); byte[] got = new java.io.DataInputStream(c.getInputStream()).readAllBytes(); eq("echo", true, Arrays.equals(b, got)); eq("me", android.os.Process.myUid(), c.getPeerCredentials().getUid()); } t.join(3000);
        LocalSocket late = new LocalSocket(); late.connect(new LocalSocketAddress(name)); late.setSoTimeout(60); throwsIt("too late", SocketTimeoutException.class, () -> late.getInputStream().read()); FutureTask<Object> f = new FutureTask<>(() -> { s.accept(); try { return s.accept(); } catch (java.io.IOException e) { return "closed"; } }); new Thread(f).start(); SystemClock.sleep(30); s.close(); eq("closed while waiting", "closed", f.get(3, TimeUnit.SECONDS)); throwsIt("gone", java.io.IOException.class, () -> new LocalSocket().connect(new LocalSocketAddress(name))); LocalSocket named = new LocalSocket(); named.bind(new LocalSocketAddress(getFilesDir() + "/s", LocalSocketAddress.Namespace.FILESYSTEM)); LocalServerSocket own = new LocalServerSocket(named.getFileDescriptor()); LocalSocket c = new LocalSocket(); c.connect(named.getLocalSocketAddress()); c.getOutputStream().write(7); eq("by its file", 7, own.accept().getInputStream().read()); own.close();
    }
    private static int tag(int n) { TrafficStats.setThreadStatsTag(n); return TrafficStats.getThreadStatsTag(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        view = new TextView(this); view.setText("running"); setContentView(view); cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE); wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        new Thread(() -> {
            part("state", this::state); part("wifi", this::wifi); part("callbacks", this::callbacks); part("receivers", this::receivers); part("traffic", this::traffic); part("local", this::local);
            String s = wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong.toString();
            main.post(() -> view.setText((online ? "online: " : "offline: ") + s));
        }).start();
    }
}
