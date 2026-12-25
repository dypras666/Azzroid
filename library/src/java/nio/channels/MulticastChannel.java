package java.nio.channels;

import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;

public interface MulticastChannel extends NetworkChannel {
    @Override void close() throws IOException;
    MembershipKey join(InetAddress group, NetworkInterface on) throws IOException;
    /** Hear only what `source` sends to the group. */
    MembershipKey join(InetAddress group, NetworkInterface on, InetAddress source) throws IOException;
}
