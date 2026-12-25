package java.io;

import azz.Fd;
import azz.Files;
import azz.Memory;
import azz.files.OpenFile;
import java.nio.channels.FileChannel;

public class RandomAccessFile implements DataOutput, DataInput, Closeable {
    private final FileDescriptor fd;
    private final boolean writable;
    /** Numbers go in one piece, but byte by byte if the app has its own way to read and write. */
    private final boolean plain = getClass() == RandomAccessFile.class;
    private FileChannel channel;
    private boolean closed;

    public RandomAccessFile(String name, String mode) throws FileNotFoundException { this(new File(name), mode); }
    public RandomAccessFile(File file, String mode) throws FileNotFoundException {
        int how = Files.READ | Files.WRITE | Files.CREATE;
        switch (mode) {
            case "r": how = Files.READ; break;
            case "rw": break;
            case "rws": how |= Files.SYNC; break;
            case "rwd": how |= Files.DSYNC; break;
            default: throw new IllegalArgumentException("Illegal mode \"" + mode + "\" must be one of \"r\", \"rw\", \"rws\", or \"rwd\"");
        }
        writable = how != Files.READ;
        fd = file.open(how);
    }

    public final FileDescriptor getFD() throws IOException { return fd; }
    public final FileChannel getChannel() {
        synchronized (fd) {
            if (channel == null) { channel = new OpenFile(fd, true, writable, false, this); if (closed) try { channel.close(); } catch (IOException e) { } }
            return channel;
        }
    }
    @Override public void close() throws IOException {
        FileChannel c;
        synchronized (fd) { if (closed) return; closed = true; c = channel; }
        if (c != null) c.close();
        Fd.close(fd);
    }

    public long getFilePointer() throws IOException { return Files.seek(fd, 0, 1); }
    public void seek(long at) throws IOException { if (at < 0) throw new IOException("offset < 0: " + at); Files.seek(fd, at, 0); }
    public long length() throws IOException { long[] a = new long[10]; Files.stat(fd, a); return a[1]; }
    public void setLength(long size) throws IOException {
        if (size < 0) throw new IllegalArgumentException("newLength < 0");
        Files.truncate(fd, size);
        if (getFilePointer() > size) seek(size);
    }
    @Override public int skipBytes(int n) throws IOException {
        if (n <= 0) return 0;
        long at = getFilePointer(), to = Math.min(at + n, length());
        seek(to);
        return (int) (to - at);
    }

    public int read() throws IOException { byte[] b = new byte[1]; return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff; }
    public int read(byte[] b) throws IOException { return read(b, 0, b.length); }
    public int read(byte[] b, int from, int n) throws IOException { return Files.read(fd, b, from, n, -1); }
    @Override public final void readFully(byte[] b) throws IOException { readFully(b, 0, b.length); }
    @Override public final void readFully(byte[] b, int from, int n) throws IOException {
        do {
            int k = read(b, from, n);
            if (k < 0) throw new EOFException();
            from += k; n -= k;
        } while (n > 0);
    }
    private long number(int n) throws IOException {
        byte[] b = new byte[n];
        if (plain) readFully(b, 0, n); else for (int i = 0; i < n; i++) b[i] = (byte) readUnsignedByte();
        return Memory.get(b, 0, n, false);
    }
    @Override public final int readUnsignedByte() throws IOException { int c = read(); if (c < 0) throw new EOFException(); return c; }
    @Override public final byte readByte() throws IOException { return (byte) readUnsignedByte(); }
    @Override public final boolean readBoolean() throws IOException { return readUnsignedByte() != 0; }
    @Override public final short readShort() throws IOException { return (short) number(2); }
    @Override public final int readUnsignedShort() throws IOException { return (int) number(2) & 0xffff; }
    @Override public final char readChar() throws IOException { return (char) number(2); }
    @Override public final int readInt() throws IOException { return (int) number(4); }
    @Override public final long readLong() throws IOException { return number(8); }
    @Override public final float readFloat() throws IOException { return Float.intBitsToFloat(readInt()); }
    @Override public final double readDouble() throws IOException { return Double.longBitsToDouble(readLong()); }
    @Override public final String readUTF() throws IOException { return DataInputStream.readUTF(this); }
    /** Bytes as characters up to "\n", "\r" or "\r\n". */
    @Override public final String readLine() throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = read()) >= 0; ) {
            if (c == '\n') return s.toString();
            if (c == '\r') {
                long at = getFilePointer();
                if (read() != '\n') seek(at);
                return s.toString();
            }
            s.append((char) c);
        }
        return s.length() == 0 ? null : s.toString();
    }

    @Override public void write(int b) throws IOException { write(new byte[] { (byte) b }, 0, 1); }
    @Override public void write(byte[] b) throws IOException { write(b, 0, b.length); }
    @Override public void write(byte[] b, int from, int n) throws IOException { OpenFile.write(fd, b, from, n, -1); }
    private void number(long v, int n) throws IOException {
        byte[] b = new byte[n];
        Memory.put(b, 0, n, false, v);
        if (plain) write(b, 0, n); else for (byte x : b) write(x);
    }
    @Override public final void writeBoolean(boolean v) throws IOException { write(v ? 1 : 0); }
    @Override public final void writeByte(int v) throws IOException { write(v); }
    @Override public final void writeShort(int v) throws IOException { number(v, 2); }
    @Override public final void writeChar(int v) throws IOException { number(v, 2); }
    @Override public final void writeInt(int v) throws IOException { number(v, 4); }
    @Override public final void writeLong(long v) throws IOException { number(v, 8); }
    @Override public final void writeFloat(float v) throws IOException { writeInt(Float.floatToIntBits(v)); }
    @Override public final void writeDouble(double v) throws IOException { writeLong(Double.doubleToLongBits(v)); }
    @Override public final void writeBytes(String s) throws IOException {
        byte[] b = new byte[s.length()];
        for (int i = 0; i < b.length; i++) b[i] = (byte) s.charAt(i);
        write(b, 0, b.length);
    }
    @Override public final void writeChars(String s) throws IOException {
        byte[] b = new byte[2 * s.length()];
        Memory.copy(s.toCharArray(), 0, b, 0, b.length, 2);
        write(b, 0, b.length);
    }
    /** Characters 1 to 127 take one byte, 0 and those up to 7ff two, and all others three. */
    @Override public final void writeUTF(String s) throws IOException {
        int size = 0;
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); size += c > 0 && c < 0x80 ? 1 : c < 0x800 ? 2 : 3; }
        if (size > 65535) throw new UTFDataFormatException("encoded string too long: " + size + " bytes");
        byte[] b = new byte[2 + size];
        Memory.put(b, 0, 2, false, size);
        int n = 2;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c > 0 && c < 0x80) b[n++] = (byte) c;
            else if (c < 0x800) { b[n++] = (byte) (0xc0 | c >> 6); b[n++] = (byte) (0x80 | c & 0x3f); }
            else { b[n++] = (byte) (0xe0 | c >> 12); b[n++] = (byte) (0x80 | c >> 6 & 0x3f); b[n++] = (byte) (0x80 | c & 0x3f); }
        }
        write(b, 0, b.length);
    }
}
