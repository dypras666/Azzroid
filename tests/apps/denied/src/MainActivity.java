package id.azzura.test.denied;

import android.app.Activity;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.widget.TextView;
import java.net.*;
import java.nio.channels.*;
import java.util.Objects;

/** An app whose manifest asks for nothing: every way to the network has to say no, as on Android. */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;

    private void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    interface Part { void run() throws Exception; }
    private void no(String what, Class<?> kind, String message, Part p) { try { p.run(); eq(what, kind, null); } catch (Throwable t) { eq(what, kind.getName() + " " + message, t.getClass().getName() + " " + t.getMessage()); } }
    private void see(String what, Part p) { no(what, SecurityException.class, "ConnectivityService: Neither user " + android.os.Process.myUid() + " nor current process has android.permission.ACCESS_NETWORK_STATE.", p); }
    private void look(String what, Part p) { no(what, SecurityException.class, "WifiService: Neither user " + android.os.Process.myUid() + " nor current process has android.permission.ACCESS_WIFI_STATE.", p); }
    private void open(String what, Class<?> kind, Part p) { no(what, kind, "socket failed: EACCES (Permission denied)", p); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ConnectivityManager cm = getSystemService(ConnectivityManager.class); NetworkRequest any = new NetworkRequest.Builder().build(); ConnectivityManager.NetworkCallback c = new ConnectivityManager.NetworkCallback();
        see("active", cm::getActiveNetwork); see("info", cm::getActiveNetworkInfo); see("wifi", () -> cm.getNetworkInfo(1)); see("all", cm::getAllNetworkInfo); see("networks", cm::getAllNetworks); see("metered", cm::isActiveNetworkMetered); see("capabilities", () -> cm.getNetworkCapabilities(null)); see("link", () -> cm.getLinkProperties(null)); see("default", () -> cm.registerDefaultNetworkCallback(c)); see("listen", () -> cm.registerNetworkCallback(any, c)); see("request", () -> cm.requestNetwork(any, c)); no("not registered by that", IllegalArgumentException.class, "NetworkCallback was not registered", () -> cm.unregisterNetworkCallback(c));
        WifiManager w = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE); look("connection", w::getConnectionInfo); look("dhcp", w::getDhcpInfo); look("enabled", w::isWifiEnabled); look("scan", w::getScanResults); no("lock", SecurityException.class, "WifiService: Neither user " + android.os.Process.myUid() + " nor current process has android.permission.CHANGE_WIFI_MULTICAST_STATE.", () -> w.createMulticastLock("x").acquire());
        eq("permission", -1, checkSelfPermission("android.permission.INTERNET")); eq("permission", -1, checkSelfPermission("android.permission.ACCESS_NETWORK_STATE")); eq("permission", -1, getPackageManager().checkPermission("android.permission.INTERNET", getPackageName()));
        InetAddress me = InetAddress.getLoopbackAddress(); open("socket", SocketException.class, () -> new Socket(me, 80)); open("server", SocketException.class, () -> new ServerSocket(0)); open("packets", SocketException.class, () -> new DatagramSocket()); open("channel", SocketException.class, () -> SocketChannel.open()); open("server channel", SocketException.class, () -> ServerSocketChannel.open()); open("packet channel", SocketException.class, () -> DatagramChannel.open());
        no("name", SecurityException.class, "Permission denied (missing INTERNET permission?)", () -> InetAddress.getByName("example.invalid")); no("a pipe is no network", IllegalStateException.class, "open", () -> { Pipe p = Pipe.open(); if (p.sink().isOpen()) throw new IllegalStateException("open"); });
        TextView v = new TextView(this); v.setText(wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong.toString()); setContentView(v);
    }
}
