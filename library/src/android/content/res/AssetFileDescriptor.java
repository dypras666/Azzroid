package android.content.res;

import android.os.Bundle;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Parcelable;
import azz.Files;
import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;

/** A part of an open file, like a sound that lies in the app's package. */
public class AssetFileDescriptor implements Parcelable, Closeable {
    public static final long UNKNOWN_LENGTH = -1;
    private final ParcelFileDescriptor fd;
    private final long start, length;
    private final Bundle extras;

    public AssetFileDescriptor(ParcelFileDescriptor fd, long start, long length) { this(fd, start, length, null); }
    public AssetFileDescriptor(ParcelFileDescriptor fd, long start, long length, Bundle extras) {
        if (fd == null) throw new IllegalArgumentException("fd must not be null");
        if (length < 0 && start != 0) throw new IllegalArgumentException("startOffset must be 0 when using UNKNOWN_LENGTH");
        this.fd = fd; this.start = start; this.length = length; this.extras = extras;
    }

    public ParcelFileDescriptor getParcelFileDescriptor() { return fd; }
    public FileDescriptor getFileDescriptor() { return fd.getFileDescriptor(); }
    public long getStartOffset() { return start; }
    public Bundle getExtras() { return extras; }
    public long getDeclaredLength() { return length; }
    /** As declared, or the size of the file, or UNKNOWN_LENGTH. */
    public long getLength() { return length >= 0 ? length : fd.getStatSize(); }
    @Override public void close() throws IOException { fd.close(); }

    public FileInputStream createInputStream() throws IOException { return length < 0 ? new ParcelFileDescriptor.AutoCloseInputStream(fd) : new AutoCloseInputStream(this); }
    public FileOutputStream createOutputStream() throws IOException { return length < 0 ? new ParcelFileDescriptor.AutoCloseOutputStream(fd) : new AutoCloseOutputStream(this); }

    @Override public String toString() { return "{AssetFileDescriptor: " + fd + " start=" + start + " len=" + length + "}"; }
    @Override public int describeContents() { return fd.describeContents(); }
    @Override public void writeToParcel(Parcel to, int flags) { Files.report("android.content.res.AssetFileDescriptor.writeToParcel"); }
    public static final Creator<AssetFileDescriptor> CREATOR = new Creator<AssetFileDescriptor>() {
        @Override public AssetFileDescriptor createFromParcel(Parcel from) { Files.report("android.content.res.AssetFileDescriptor.createFromParcel"); return null; }
        @Override public AssetFileDescriptor[] newArray(int n) { return new AssetFileDescriptor[n]; }
    };

    /** Reads the part and no more. Its place is its own, so that several of one descriptor do not disturb each other. */
    public static class AutoCloseInputStream extends ParcelFileDescriptor.AutoCloseInputStream {
        private final FileDescriptor file;
        /** Whether one can read at any place, which a pipe does not let one do. */
        private final boolean places;
        private long at, left;

        public AutoCloseInputStream(AssetFileDescriptor a) throws IOException {
            super(a.getParcelFileDescriptor());
            file = a.getFileDescriptor();
            places = a.fd.getStatSize() >= 0;
            left = Long.MAX_VALUE;
            if (!places) for (long n = a.start, k; n > 0 && (k = skip(n)) > 0; ) n -= k;
            at = a.start;
            if (a.getLength() >= 0) left = a.getLength();
        }
        @Override public int available() throws IOException { return (int) Math.min(left, left == Long.MAX_VALUE ? super.available() : Integer.MAX_VALUE); }
        @Override public int read() throws IOException { return super.read(); }
        @Override public int read(byte[] b) throws IOException { return super.read(b); }
        @Override public int read(byte[] b, int from, int n) throws IOException {
            if (left <= 0 && n > 0) return -1;
            n = (int) Math.min(n, left);
            int k = places ? Files.read(file, b, from, n, at) : super.read(b, from, n);
            if (k > 0) { at += k; if (left != Long.MAX_VALUE) left -= k; }
            return k;
        }
        @Override public long skip(long n) throws IOException {
            n = Math.min(n, left);
            if (n <= 0) return 0;
            // This one reads.
            if (!places) return super.skip(n);
            at += n;
            if (left != Long.MAX_VALUE) left -= n;
            return n;
        }
        /** The whole file, at the place where this stream is. */
        @Override public FileChannel getChannel() {
            FileChannel c = super.getChannel();
            if (places) try { c.position(at); } catch (IOException e) { }
            return c;
        }
        @Override public boolean markSupported() { return false; }
        @Override public void mark(int limit) { }
        // On Android this does nothing where InputStream throws.
        @Override public synchronized void reset() throws IOException { }
        @Override public void close() throws IOException { super.close(); }
    }

    /** Writes the part; what does not fit is dropped, as on Android. */
    public static class AutoCloseOutputStream extends ParcelFileDescriptor.AutoCloseOutputStream {
        private long left;
        public AutoCloseOutputStream(AssetFileDescriptor a) throws IOException {
            super(a.getParcelFileDescriptor());
            Files.seek(a.getFileDescriptor(), a.start, 0);
            left = a.getLength() < 0 ? Long.MAX_VALUE : a.getLength();
        }
        @Override public void write(int b) throws IOException { super.write(b); }
        @Override public void write(byte[] b) throws IOException { super.write(b); }
        @Override public void write(byte[] b, int from, int n) throws IOException {
            int k = (int) Math.min(n, left);
            super.write(b, from, k);
            if (left != Long.MAX_VALUE) left -= k;
        }
    }
}
