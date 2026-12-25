package azz;

import java.io.FileDescriptor;

/** What files and sockets have in common; carried out by src/net/mod.rs. */
public final class Fd {
    public static native boolean valid(FileDescriptor f);
    public static native boolean sync(FileDescriptor f);
    public static native void close(FileDescriptor f);
}
