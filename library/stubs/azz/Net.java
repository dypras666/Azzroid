package azz;

import android.system.ErrnoException;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.SocketException;

/**
 * Sockets and names as the machine has them; carried out by src/net/mod.rs. An address is 4 or 16 bytes, null for "any".
 * A `timeout` is in milliseconds; 0 waits for ever and -1 not at all. Other threads go on while one waits.
 */
public final class Net {
    /** Whether names below this one, in small letters and ASCII, belong to different owners: "co.uk". */
    public static native boolean shared(String name);
    /** A TCP or a UDP socket. One for UDP hears from both families, unless only IPv4 is asked for. */
    public static native FileDescriptor socket(boolean stream, boolean four) throws ErrnoException;
    public static native void bind(FileDescriptor s, byte[] address, int scope, int port) throws ErrnoException, SocketException;
    /** Bind it and let others connect. */
    public static native void listen(FileDescriptor s, byte[] address, int scope, int port, int backlog) throws ErrnoException, SocketException;
    /** False if the connection has not come about yet, which only happens without waiting. SocketTimeoutException if it took too long. For UDP it only says whom to talk to. */
    public static native boolean connect(FileDescriptor s, byte[] address, int scope, int port, int timeout) throws ErrnoException, IOException;
    /** The same for a connection that was started before. */
    public static native boolean finish(FileDescriptor s, int timeout) throws ErrnoException, IOException;
    /** Null if nobody has called, which only happens without waiting. */
    public static native FileDescriptor accept(FileDescriptor s, int timeout) throws ErrnoException, IOException;
    /** How many bytes came, at least one; -1 at the end, and 0 if there is nothing yet, which only happens without waiting. */
    public static native int read(FileDescriptor s, byte[] b, int from, int n, int timeout) throws IOException;
    /** How many bytes were taken, at least one if it may wait (0) and maybe none if not (-1). */
    public static native int write(FileDescriptor s, byte[] b, int from, int n, int timeout) throws IOException;
    /** Send one packet to an address, or with null to whom the socket is connected. Returns its length; -1 if there is no room, which only happens without waiting. */
    public static native int send(FileDescriptor s, byte[] b, int from, int n, byte[] address, int scope, int port, int timeout) throws ErrnoException, IOException;
    /** The length of one packet, of which `b` gets no more than fits; -1 if there is none, which only happens without waiting. `who` (16 bytes) becomes the sender's address and `about` its length, its scope and the port. */
    public static native int receive(FileDescriptor s, byte[] b, int from, int n, byte[] who, int[] about, int timeout) throws IOException;
    /** Stop talking to only one address (UDP). */
    public static native void disconnect(FileDescriptor s) throws SocketException;
    /** 0: join a multicast group on an interface, 1: leave it; 2 and 3: the same for what `source` sends; 4 and 5: do not hear `source`, and hear it again. */
    public static native void group(FileDescriptor s, byte[] group, byte[] source, int on, int what) throws ErrnoException, SocketException;
    /** Two ways to find out whether somebody is at an address, both begun, or null for one that this system does not have. */
    public static native FileDescriptor[] knock(byte[] address, int scope, int ttl) throws ErrnoException;
    /** Waits until one of them has an answer. False if there is none in this time. */
    public static native boolean answered(FileDescriptor ping, FileDescriptor port, int timeout);
    /** Which of these events of `poll` have come about: 1 can be read, 4 can be written, 8 and 16 are errors. 0 if the time is over or the thread is interrupted. */
    public static native int await(FileDescriptor s, int events, int timeout) throws SocketException;
    /**
     * The same for many files, for a Poller that has them in its fields: the first `count` of `files`, each with the events that are `wanted` of it or 0.
     * Returns how many have news, and `ready` gets the place and the events of each. It ends early if the thread is interrupted or the field `wake` is set: see `poke`.
     */
    public static native int select(Object poller, long timeout);
    /** Whoever selects for it has to look at its fields again. */
    public static native void poke(Object poller);
    /** Two sockets that are connected to each other. */
    public static native FileDescriptor[] pair() throws ErrnoException;
    public static native int available(FileDescriptor s) throws IOException;
    public static native void shutdown(FileDescriptor s, boolean output) throws IOException;
    /** Threads that wait for it get an exception. */
    public static native void close(FileDescriptor s);
    /** This end's address, or the other one's. Null if there is none. */
    public static native byte[] address(FileDescriptor s, boolean peer) throws SocketException;
    public static native int scope(FileDescriptor s, boolean peer) throws SocketException;
    public static native int port(FileDescriptor s, boolean peer) throws SocketException;
    /** Options have the numbers of java.net.SocketOptions; 14 is SO_REUSEPORT and 10 IP_MULTICAST_TTL. SO_LINGER is -1 when off, and IP_MULTICAST_IF2 the number of an interface or 0. */
    public static native int option(FileDescriptor s, int option) throws SocketException;
    public static native void setOption(FileDescriptor s, int option, int value) throws SocketException;

    /** The bytes of an address in numbers, or null if it is not one. */
    public static native byte[] parse(String address);
    public static native String text(byte[] address);
    /** The addresses of a host, or null if there are none. */
    public static native byte[][] lookup(String host) throws ErrnoException;
    /** The name of an address, or null. */
    public static native String reverse(byte[] address);
    /** The network interfaces, each as {String name, int[] {index, flags, MTU}, byte[][] addresses, byte[][] masks, byte[][] broadcast, int[] scopes}. */
    public static native Object[][] interfaces();
    /** What errno means: its name or a sentence. The numbers are those of Linux. */
    public static native String error(int errno, boolean name);
}
