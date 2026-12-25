package java.util.zip;

import azz.Memory;
import azz.Zlib;
import java.nio.ByteBuffer;

/** What Inflater and Deflater have in common. All that they know, and where they are in their input, is with the object in src/rt/zlib.rs. */
abstract class Coder {
    byte[] input;
    /** Input that moves on itself; the app may put more into it between two calls. */
    ByteBuffer buffer;

    public void setInput(byte[] b) { setInput(b, 0, b.length); }
    public void setInput(byte[] b, int from, int n) {
        if (from < 0 || n < 0 || from > b.length - n) throw new ArrayIndexOutOfBoundsException();
        input = b; buffer = null;
        Zlib.input(this, from, from + n);
    }
    public void setInput(ByteBuffer b) { input = Memory.array(b); buffer = b; look(); }
    final void look() { int start = Memory.offset(buffer); Zlib.input(this, start + buffer.position(), start + buffer.limit()); }
    final void move() { buffer.position(buffer.limit() - (int) Zlib.tell(this, Zlib.LEFT)); }

    public void setDictionary(byte[] b) { setDictionary(b, 0, b.length); }
    public void setDictionary(byte[] b, int from, int n) { Zlib.dictionary(this, b, from, n); }
    public void setDictionary(ByteBuffer b) { Zlib.dictionary(this, Memory.array(b), Memory.offset(b) + b.position(), b.remaining()); b.position(b.limit()); }

    public boolean needsInput() { return buffer != null ? !buffer.hasRemaining() : Zlib.tell(this, Zlib.LEFT) == 0; }
    public boolean finished() { return Zlib.tell(this, Zlib.OVER) != 0; }
    public int getAdler() { return (int) Zlib.tell(this, Zlib.SUM); }
    public int getTotalIn() { return (int) getBytesRead(); }
    public long getBytesRead() { return Zlib.tell(this, Zlib.IN); }
    public int getTotalOut() { return (int) getBytesWritten(); }
    public long getBytesWritten() { return Zlib.tell(this, Zlib.OUT); }
    public void reset() { Zlib.reset(this); input = null; buffer = null; }
    public void end() { Zlib.end(this); input = null; buffer = null; }
}
