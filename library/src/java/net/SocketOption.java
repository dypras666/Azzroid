package java.net;

/** Something that can be set for a socket. */
public interface SocketOption<T> {
    String name();
    Class<T> type();
}
