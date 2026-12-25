package java.io;

import azz.Text;

/** Writes numbers and text so that DataInputStream can read them again. */
public class DataOutputStream extends FilterOutputStream implements DataOutput {
    /** How much has been written; no more than an int can say. */
    protected int written;
    /** For the bytes of one number. */
    private final byte[] b = new byte[8];

    public DataOutputStream(OutputStream out) { super(out); }

    private void count(int n) { if ((written += n) < 0) written = Integer.MAX_VALUE; }
    private void put(byte[] b, int n) throws IOException {
        out.write(b, 0, n);
        if ((written += n) < 0) written = Integer.MAX_VALUE;
    }

    @Override public synchronized void write(int v) throws IOException {
        out.write(v);
        count(1);
    }
    @Override public synchronized void write(byte[] b, int off, int len) throws IOException {
        out.write(b, off, len);
        count(len);
    }
    @Override public void flush() throws IOException { out.flush(); }

    @Override public final void writeBoolean(boolean v) throws IOException { writeByte(v ? 1 : 0); }
    @Override public final void writeByte(int v) throws IOException {
        out.write(v);
        count(1);
    }
    @Override public final void writeShort(int v) throws IOException {
        byte[] b = this.b;
        b[0] = (byte) (v >> 8);
        b[1] = (byte) v;
        put(b, 2);
    }
    @Override public final void writeChar(int v) throws IOException { writeShort(v); }
    @Override public final void writeInt(int v) throws IOException {
        byte[] b = this.b;
        b[0] = (byte) (v >> 24);
        b[1] = (byte) (v >> 16);
        b[2] = (byte) (v >> 8);
        b[3] = (byte) v;
        out.write(b, 0, 4);
        if ((written += 4) < 0) written = Integer.MAX_VALUE;
    }
    @Override public final void writeLong(long v) throws IOException {
        for (int i = 0; i < 8; i++) b[i] = (byte) (v >> 56 - i * 8);
        put(b, 8);
    }
    @Override public final void writeFloat(float v) throws IOException { writeInt(Float.floatToIntBits(v)); }
    @Override public final void writeDouble(double v) throws IOException { writeLong(Double.doubleToLongBits(v)); }
    @Override public final void writeBytes(String s) throws IOException {
        byte[] b = Text.low(s);
        put(b, b.length);
    }
    @Override public final void writeChars(String s) throws IOException {
        byte[] b = new byte[s.length() * 2];
        for (int i = 0; i < b.length; i += 2) {
            char c = s.charAt(i / 2);
            b[i] = (byte) (c >> 8);
            b[i + 1] = (byte) c;
        }
        put(b, b.length);
    }
    @Override public final void writeUTF(String s) throws IOException {
        byte[] b = Text.modified(s);
        put(b, b.length);
    }
    public final int size() { return written; }
}
