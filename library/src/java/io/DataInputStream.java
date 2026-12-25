package java.io;

import azz.Text;
import java.util.Objects;

/** Reads what DataOutputStream has written. */
public class DataInputStream extends FilterInputStream implements DataInput {
    /** For the bytes of one number. */
    private final byte[] b = new byte[8];

    public DataInputStream(InputStream in) { super(in); }

    @Override public final int read(byte[] b) throws IOException { return in.read(b, 0, b.length); }
    @Override public final int read(byte[] b, int off, int len) throws IOException { return in.read(b, off, len); }
    @Override public final void readFully(byte[] b) throws IOException { readFully(b, 0, b.length); }
    @Override public final void readFully(byte[] b, int off, int len) throws IOException {
        if (off < 0 || len < 0 || len > b.length - off) Objects.checkFromIndexSize(off, len, b.length);
        while (len > 0) {
            int n = in.read(b, off, len);
            if (n < 0) throw new EOFException();
            off += n;
            len -= n;
        }
    }
    @Override public final int skipBytes(int n) throws IOException {
        int done = 0;
        for (int k; done < n && (k = (int) in.skip(n - done)) > 0;) done += k;
        return done;
    }

    /** Get the next n bytes into `b`. */
    private byte[] next(int n) throws IOException {
        byte[] b = this.b;
        for (int have = 0; have < n;) {
            int k = in.read(b, have, n - have);
            if (k < 0) throw new EOFException();
            have += k;
        }
        return b;
    }
    @Override public final int readUnsignedByte() throws IOException {
        int c = in.read();
        if (c < 0) throw new EOFException();
        return c;
    }
    @Override public final boolean readBoolean() throws IOException { return readUnsignedByte() != 0; }
    @Override public final byte readByte() throws IOException { return (byte) readUnsignedByte(); }
    @Override public final short readShort() throws IOException { byte[] b = next(2); return (short) (b[0] << 8 | b[1] & 255); }
    @Override public final int readUnsignedShort() throws IOException { byte[] b = next(2); return (b[0] & 255) << 8 | b[1] & 255; }
    @Override public final char readChar() throws IOException { byte[] b = next(2); return (char) (b[0] << 8 | b[1] & 255); }
    @Override public final int readInt() throws IOException {
        byte[] b = next(4);
        return b[0] << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255;
    }
    @Override public final long readLong() throws IOException {
        byte[] b = next(8);
        int high = b[0] << 24 | (b[1] & 255) << 16 | (b[2] & 255) << 8 | b[3] & 255;
        int low = b[4] << 24 | (b[5] & 255) << 16 | (b[6] & 255) << 8 | b[7] & 255;
        return (long) high << 32 | low & 0xffffffffL;
    }
    @Override public final float readFloat() throws IOException { return Float.intBitsToFloat(readInt()); }
    @Override public final double readDouble() throws IOException { return Double.longBitsToDouble(readLong()); }

    /** Each byte is one character. Kept for old programs. */
    @Deprecated @Override public final String readLine() throws IOException {
        StringBuilder s = null;
        for (;;) {
            int c = in.read();
            if (c < 0) return s == null ? null : s.toString();
            if (s == null) s = new StringBuilder();
            if (c == '\n') return s.toString();
            if (c == '\r') {
                c = in.read();
                if (c != '\n' && c >= 0) {
                    if (!(in instanceof PushbackInputStream)) in = new PushbackInputStream(in);
                    ((PushbackInputStream) in).unread(c);
                }
                return s.toString();
            }
            s.append((char) c);
        }
    }

    @Override public final String readUTF() throws IOException { return readUTF(this); }
    public static final String readUTF(DataInput in) throws IOException {
        int n = in.readUnsignedShort();
        byte[] b = new byte[n];
        in.readFully(b, 0, n);
        return Text.modified(b, n);
    }
}
