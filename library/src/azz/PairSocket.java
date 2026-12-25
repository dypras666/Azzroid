package azz;

import java.io.FileDescriptor;
import java.net.Socket;
import java.net.SocketException;

/** One end of `Net.pair`, to be used like any other connection. */
public final class PairSocket extends Socket { public PairSocket(FileDescriptor f) throws SocketException { super(new Sock(f)); } }
