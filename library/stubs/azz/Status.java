package azz;

import java.io.FileDescriptor;

/** What the machine knows about the network that it is in; carried out by src/net/status.rs. */
public final class Status {
    /** Is the app to reach nothing but this computer? */
    public static native boolean offline();
    /** Does the app's manifest ask for this permission? */
    public static native boolean allowed(String permission);
    /** The address with which this computer talks to the rest of the world, by IPv6 or IPv4. Null if it cannot. */
    public static native byte[] from(boolean six);
    /** Where packets go that leave through this interface. */
    public static native byte[][] gateways(String on);
    /** Who is asked for names. */
    public static native byte[][] servers();
    /** Bytes received and sent, packets received and sent: through one interface, or with null through all but the loopback. Null if nobody counts. */
    public static native long[] traffic(String on);
    /** The same for this app alone. */
    public static native long[] own();
    /** Tells about changes. Null if the system does not. */
    public static native FileDescriptor open();
    /** Waits until something has changed. False if the file is closed. */
    public static native boolean changed(FileDescriptor f);
    /** Has the app a receiver for one of the intents about the network that stay? */
    public static native boolean heard();
    /** Send such an intent to the receivers that the app has registered. */
    public static native void tell(Object intent);
}
