package java.io;

import azz.Fd;

/** An open file or socket. What it stands for is kept by the machine, out of the app's reach. */
public final class FileDescriptor {
    public static final FileDescriptor in = new FileDescriptor(), out = new FileDescriptor(), err = new FileDescriptor();

    public boolean valid() { return this == in || this == out || this == err || Fd.valid(this); }
    public void sync() throws SyncFailedException { if (!Fd.sync(this)) throw new SyncFailedException("sync failed"); }
}
