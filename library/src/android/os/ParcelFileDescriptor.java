package android.os;

import android.system.ErrnoException;
import azz.Fd;
import azz.Files;
import java.io.Closeable;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramSocket;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;

/** An open file, pipe or socket that is handed on. There is one process here, so that needs no more than the object itself. */
public class ParcelFileDescriptor implements Parcelable, Closeable {
    public static final int MODE_READ_ONLY = 0x10000000, MODE_WRITE_ONLY = 0x20000000, MODE_READ_WRITE = 0x30000000;
    public static final int MODE_CREATE = 0x08000000, MODE_TRUNCATE = 0x04000000, MODE_APPEND = 0x02000000;
    @Deprecated public static final int MODE_WORLD_READABLE = 1, MODE_WORLD_WRITEABLE = 2;

    /** Numbers are for code that is not Java, of which there is none; so any will do, as long as they come back as what they stood for. */
    private static final Map<Integer, FileDescriptor> numbers = new HashMap<>();
    private static int last = 99;

    /** How an end was closed, for the other end of a reliable pair to see. */
    private static final class Line { volatile IOException error; }

    private final FileDescriptor fd;
    private final ParcelFileDescriptor inner;
    private final Line mine, other;
    private Handler handler;
    private OnCloseListener listener;
    private boolean closed;

    /** One that passes everything on to another one, to be extended. */
    public ParcelFileDescriptor(ParcelFileDescriptor inner) { fd = null; this.inner = inner; mine = other = null; }
    /** Not for apps: Android's has no such constructor. */
    public ParcelFileDescriptor(FileDescriptor fd) { this(fd, null, null); }
    private ParcelFileDescriptor(FileDescriptor fd, Line mine, Line other) {
        if (fd == null) throw new NullPointerException("FileDescriptor must not be null");
        this.fd = fd; inner = null; this.mine = mine; this.other = other;
    }
    private ParcelFileDescriptor told(Handler h, OnCloseListener l) {
        if (h == null) throw new IllegalArgumentException("Handler must not be null");
        if (l == null) throw new IllegalArgumentException("Listener must not be null");
        handler = h; listener = l;
        return this;
    }

    public static ParcelFileDescriptor open(File file, int mode) throws FileNotFoundException {
        int how = mode >>> 28 & (Files.READ | Files.WRITE);
        if (how == 0) throw new IllegalArgumentException("Bad mode: " + mode);
        if ((mode & MODE_CREATE) != 0) how |= Files.CREATE;
        if ((mode & MODE_TRUNCATE) != 0) how |= Files.TRUNCATE;
        if ((mode & MODE_APPEND) != 0) how |= Files.APPEND;
        try { return new ParcelFileDescriptor(Files.open(file.getAbsolutePath(), how)); }
        catch (ErrnoException e) { throw new FileNotFoundException(e.getMessage()); }
    }
    public static ParcelFileDescriptor open(File file, int mode, Handler h, OnCloseListener l) throws IOException {
        if (h == null || l == null) throw new IllegalArgumentException((h == null ? "Handler" : "Listener") + " must not be null");
        return open(file, mode).told(h, l);
    }
    public static ParcelFileDescriptor wrap(ParcelFileDescriptor p, Handler h, OnCloseListener l) throws IOException {
        if (h == null || l == null) throw new IllegalArgumentException((h == null ? "Handler" : "Listener") + " must not be null");
        return new ParcelFileDescriptor(p.detach()).told(h, l);
    }
    public static ParcelFileDescriptor dup(FileDescriptor f) throws IOException { return new ParcelFileDescriptor(Files.dup(f)); }
    public ParcelFileDescriptor dup() throws IOException { return inner != null ? inner.dup() : dup(getFileDescriptor()); }

    public static ParcelFileDescriptor fromFd(int number) throws IOException {
        FileDescriptor f;
        synchronized (numbers) { f = numbers.get(number); }
        return dup(f == null ? new FileDescriptor() : f);
    }
    public static ParcelFileDescriptor adoptFd(int number) {
        FileDescriptor f;
        synchronized (numbers) { f = numbers.remove(number); }
        return new ParcelFileDescriptor(f == null ? new FileDescriptor() : f);
    }
    public static ParcelFileDescriptor fromSocket(Socket s) {
        FileDescriptor f = s.getFileDescriptor$();
        try { return f == null || !f.valid() ? null : dup(f); } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    public static ParcelFileDescriptor fromDatagramSocket(DatagramSocket s) {
        Files.report("android.os.ParcelFileDescriptor.fromDatagramSocket");
        throw new UnsupportedOperationException("fromDatagramSocket");
    }

    /** Two ends: what is written to the second comes out of the first. */
    public static ParcelFileDescriptor[] createPipe() throws IOException { return pair(Files.pipe(false), false); }
    public static ParcelFileDescriptor[] createReliablePipe() throws IOException { return pair(Files.pipe(false), true); }
    public static ParcelFileDescriptor[] createSocketPair() throws IOException { return pair(Files.pipe(true), false); }
    public static ParcelFileDescriptor[] createReliableSocketPair() throws IOException { return pair(Files.pipe(true), true); }
    private static ParcelFileDescriptor[] pair(FileDescriptor[] f, boolean reliable) {
        Line a = reliable ? new Line() : null, b = reliable ? new Line() : null;
        return new ParcelFileDescriptor[] { new ParcelFileDescriptor(f[0], a, b), new ParcelFileDescriptor(f[1], b, a) };
    }

    /** "w" empties the file, as it did up to Android 9: later versions leave the end of a longer one in place, which only does harm. */
    public static int parseMode(String mode) {
        switch (mode) {
            case "r": return MODE_READ_ONLY;
            case "w": case "wt": return MODE_WRITE_ONLY | MODE_CREATE | MODE_TRUNCATE;
            case "wa": return MODE_WRITE_ONLY | MODE_CREATE | MODE_APPEND;
            case "rw": return MODE_READ_WRITE | MODE_CREATE;
            case "rwt": return MODE_READ_WRITE | MODE_CREATE | MODE_TRUNCATE;
            case "rwa": return MODE_READ_WRITE | MODE_CREATE | MODE_APPEND;
            default: throw new IllegalArgumentException("Bad mode: " + mode);
        }
    }

    public FileDescriptor getFileDescriptor() { return inner != null ? inner.getFileDescriptor() : fd; }
    /** The size of a file, or -1 for what is none. */
    public long getStatSize() {
        if (inner != null) return inner.getStatSize();
        long[] s = new long[10];
        try { Files.stat(fd, s); } catch (IOException e) { return -1; }
        return (s[0] & 0xf000) == 0x8000 ? s[1] : -1;
    }

    public int getFd() {
        if (inner != null) return inner.getFd();
        if (closed) throw new IllegalStateException("Already closed");
        synchronized (numbers) {
            for (Map.Entry<Integer, FileDescriptor> e : numbers.entrySet()) if (e.getValue() == fd) return e.getKey();
            numbers.put(++last, fd);
            return last;
        }
    }
    /** The number is what is left of it, and is to be closed by whoever gets it. */
    public int detachFd() {
        if (inner != null) return inner.detachFd();
        int n = getFd();
        detach();
        return n;
    }
    private FileDescriptor detach() {
        if (inner != null) return inner.detach();
        if (closed) throw new IllegalStateException("Already closed");
        over(new FileDescriptorDetachedException());
        return fd;
    }

    @Override public void close() throws IOException { if (inner != null) inner.close(); else end(null); }
    public void closeWithError(String text) throws IOException {
        if (inner != null) { inner.closeWithError(text); return; }
        if (text == null) throw new IllegalArgumentException("Message must not be null");
        end(new IOException("Remote error: " + text));
    }
    private void end(IOException why) {
        if (!over(why)) return;
        synchronized (numbers) { numbers.values().remove(fd); }
        Fd.close(fd);
    }
    /** From now on it is closed, and whoever wants to know is told why. */
    private boolean over(IOException why) {
        synchronized (this) { if (closed) return false; closed = true; }
        // Before the file itself is closed: at the end of the data the other side asks for this.
        if (mine != null) mine.error = why;
        if (listener != null) handler.post(() -> listener.onClose(why));
        return true;
    }

    public boolean canDetectErrors() { return inner != null ? inner.canDetectErrors() : other != null; }
    /** Throws what the other end was closed with, if it was an error. */
    public void checkError() throws IOException {
        if (inner != null) inner.checkError();
        else if (other != null && other.error != null) throw other.error;
    }

    @Override public String toString() { return inner != null ? inner.toString() : "{ParcelFileDescriptor: " + fd + "}"; }
    @Override public int describeContents() { return inner != null ? inner.describeContents() : CONTENTS_FILE_DESCRIPTOR; }
    @Override public void writeToParcel(Parcel to, int flags) { Files.report("android.os.ParcelFileDescriptor.writeToParcel"); }
    public static final Creator<ParcelFileDescriptor> CREATOR = new Creator<ParcelFileDescriptor>() {
        @Override public ParcelFileDescriptor createFromParcel(Parcel from) { Files.report("android.os.ParcelFileDescriptor.createFromParcel"); return null; }
        @Override public ParcelFileDescriptor[] newArray(int n) { return new ParcelFileDescriptor[n]; }
    };

    public interface OnCloseListener { void onClose(IOException e); }
    public static class FileDescriptorDetachedException extends IOException {
        public FileDescriptorDetachedException() { super("Remote side is detached"); }
    }

    /** A stream that closes the descriptor when it is closed itself. */
    public static class AutoCloseInputStream extends FileInputStream {
        private final ParcelFileDescriptor p;
        public AutoCloseInputStream(ParcelFileDescriptor p) { super(p.getFileDescriptor()); this.p = p; }
        @Override public void close() throws IOException { p.close(); }
        @Override public int read() throws IOException { return super.read(); }
        @Override public int read(byte[] b) throws IOException { return super.read(b); }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            int k = super.read(b, from, n);
            if (k < 0) p.checkError();
            return k;
        }
    }
    /** A stream that closes the descriptor when it is closed itself. */
    public static class AutoCloseOutputStream extends FileOutputStream {
        private final ParcelFileDescriptor p;
        public AutoCloseOutputStream(ParcelFileDescriptor p) { super(p.getFileDescriptor()); this.p = p; }
        @Override public void close() throws IOException { p.close(); }
    }
}
