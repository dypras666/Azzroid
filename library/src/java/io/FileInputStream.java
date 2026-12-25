package java.io;

import azz.Fd;
import azz.Files;
import azz.files.OpenFile;
import java.nio.channels.FileChannel;
import java.util.Arrays;

public class FileInputStream extends InputStream {
    private final FileDescriptor fd;
    /** A descriptor that comes from somewhere else is also closed there. */
    private final boolean own;
    private FileChannel channel;
    private boolean closed;

    public FileInputStream(String name) throws FileNotFoundException { this(new File(name)); }
    public FileInputStream(File file) throws FileNotFoundException { fd = file.open(Files.READ); own = true; }
    public FileInputStream(FileDescriptor fd) {
        if (fd == null) throw new NullPointerException("fdObj == null");
        this.fd = fd; own = false;
    }

    private void check() throws IOException { if (closed) throw new IOException("Stream Closed"); }
    // Classes of apps that only look after read(byte[], int, int) get everything, as on Android.
    @Override public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff; }
    @Override public int read(byte[] b) throws IOException { return read(b, 0, b.length); }
    @Override public int read(byte[] b, int from, int n) throws IOException { if (n > 0) check(); return Files.read(fd, b, from, n, -1); }
    @Override public byte[] readAllBytes() throws IOException { return readNBytes(Integer.MAX_VALUE); }
    @Override public byte[] readNBytes(int max) throws IOException {
        if (max < 0) throw new IllegalArgumentException("len < 0");
        byte[] b = new byte[Math.min(max, available())];
        int n = 0;
        while (n < max) {
            if (n == b.length) {
                // Usually this is the end, and there is nothing to copy.
                int c = read();
                if (c < 0) break;
                b = Arrays.copyOf(b, (int) Math.min(max, Math.max(n * 2L, 512)));
                b[n++] = (byte) c;
            } else {
                int k = read(b, n, b.length - n);
                if (k < 0) break;
                n += k;
            }
        }
        return n == b.length ? b : Arrays.copyOf(b, n);
    }
    @Override public long skip(long n) throws IOException {
        check();
        long at;
        // A pipe has no places to go to.
        try { at = Files.seek(fd, 0, 1); } catch (IOException e) { return super.skip(n); }
        return Files.seek(fd, n, 1) - at;
    }
    @Override public int available() throws IOException { check(); return Files.available(fd); }

    public final FileDescriptor getFD() throws IOException { return fd; }
    public FileChannel getChannel() {
        synchronized (fd) {
            if (channel == null) { channel = new OpenFile(fd, true, false, false, this); if (closed) try { channel.close(); } catch (IOException e) { } }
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
