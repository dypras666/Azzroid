package java.io;

import azz.Fd;
import azz.Files;
import azz.files.OpenFile;
import java.nio.channels.FileChannel;

public class FileOutputStream extends OutputStream {
    private final FileDescriptor fd;
    /** A descriptor that comes from somewhere else is also closed there. */
    private final boolean own, append;
    private FileChannel channel;
    private boolean closed;

    public FileOutputStream(String name) throws FileNotFoundException { this(new File(name), false); }
    public FileOutputStream(String name, boolean append) throws FileNotFoundException { this(new File(name), append); }
    public FileOutputStream(File file) throws FileNotFoundException { this(file, false); }
    public FileOutputStream(File file, boolean append) throws FileNotFoundException {
        fd = file.open(Files.WRITE | Files.CREATE | (append ? Files.APPEND : Files.TRUNCATE));
        own = true; this.append = append;
    }
    public FileOutputStream(FileDescriptor fd) {
        if (fd == null) throw new NullPointerException("fdObj == null");
        this.fd = fd; own = false; append = false;
    }

    // Classes of apps that only look after write(byte[], int, int) get everything, as on Android.
    @Override public void write(int b) throws IOException { write(new byte[] { (byte) b }, 0, 1); }
    @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); }
    @Override public void write(byte[] b, int from, int n) throws IOException {
        if (closed && n > 0) throw new IOException("Stream Closed");
        OpenFile.write(fd, b, from, n, -1);
    }

    public final FileDescriptor getFD() throws IOException { return fd; }
    public FileChannel getChannel() {
        synchronized (fd) {
            if (channel == null) { channel = new OpenFile(fd, false, true, append, this); if (closed) try { channel.close(); } catch (IOException e) { } }
            return channel;
        }
    }
    @Override public void close() throws IOException {
        FileChannel c;
        synchronized (fd) { if (closed) return; closed = true; c = channel; }
        if (c != null) c.close();
        if (own) Fd.close(fd);
    }
}
