package android.net;

import android.os.Process;
import azz.Status;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.Socket;
import java.net.SocketException;

/** How much has gone through the network. Labels for it are kept, but nobody else ever sees them. */
public class TrafficStats {
    public static final int UNSUPPORTED = -1;
    private static final ThreadLocal<Integer> tag = new ThreadLocal<>(), uid = new ThreadLocal<>();

    public TrafficStats() { }
    private static int get(ThreadLocal<Integer> l) { Integer n = l.get(); return n == null ? -1 : n; }
    public static void setThreadStatsTag(int n) { tag.set(n); }
    public static int getAndSetThreadStatsTag(int n) { int old = getThreadStatsTag(); tag.set(n); return old; }
    public static int getThreadStatsTag() { return get(tag); }
    public static void clearThreadStatsTag() { tag.remove(); }
    public static void setThreadStatsUid(int n) { uid.set(n); }
    public static int getThreadStatsUid() { return get(uid); }
    public static void clearThreadStatsUid() { uid.remove(); }
    public static void tagSocket(Socket s) throws SocketException { }
    public static void untagSocket(Socket s) throws SocketException { }
    public static void tagDatagramSocket(DatagramSocket s) throws SocketException { }
    public static void untagDatagramSocket(DatagramSocket s) throws SocketException { }
    public static void tagFileDescriptor(FileDescriptor f) throws IOException { }
    public static void untagFileDescriptor(FileDescriptor f) throws IOException { }
    public static void incrementOperationCount(int n) { }
    public static void incrementOperationCount(int tag, int n) { }

    private static long total(String on, int k) { long[] t = Status.traffic(on); return t == null ? UNSUPPORTED : t[k]; }
    public static long getTotalRxBytes() { return total(null, 0); }
    public static long getTotalTxBytes() { return total(null, 1); }
    public static long getTotalRxPackets() { return total(null, 2); }
    public static long getTotalTxPackets() { return total(null, 3); }
    public static long getRxBytes(String on) { return total(on, 0); }
    public static long getTxBytes(String on) { return total(on, 1); }
    public static long getRxPackets(String on) { return total(on, 2); }
    public static long getTxPackets(String on) { return total(on, 3); }
    public static long getMobileRxBytes() { return 0; }
    public static long getMobileTxBytes() { return 0; }
    public static long getMobileRxPackets() { return 0; }
    public static long getMobileTxPackets() { return 0; }
    /** Of other programs nothing is said. */
    private static long own(int uid, int k) { return uid == Process.myUid() ? Status.own()[k] : UNSUPPORTED; }
    public static long getUidRxBytes(int uid) { return own(uid, 0); }
    public static long getUidTxBytes(int uid) { return own(uid, 1); }
    public static long getUidRxPackets(int uid) { return own(uid, 2); }
    public static long getUidTxPackets(int uid) { return own(uid, 3); }
    public static long getUidTcpTxBytes(int uid) { return UNSUPPORTED; }
    public static long getUidTcpRxBytes(int uid) { return UNSUPPORTED; }
    public static long getUidUdpTxBytes(int uid) { return UNSUPPORTED; }
    public static long getUidUdpRxBytes(int uid) { return UNSUPPORTED; }
    public static long getUidTcpTxSegments(int uid) { return UNSUPPORTED; }
    public static long getUidTcpRxSegments(int uid) { return UNSUPPORTED; }
    public static long getUidUdpTxPackets(int uid) { return UNSUPPORTED; }
    public static long getUidUdpRxPackets(int uid) { return UNSUPPORTED; }
}
