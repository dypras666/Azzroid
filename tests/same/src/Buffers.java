package same;

import java.nio.*;
import java.util.*;

/** The buffers of java.nio: bytes, characters and numbers, on arrays of their own and on bytes. */
class Buffers {
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (IndexOutOfBoundsException t) { return "out of bounds"; } catch (Throwable t) { return t.getClass().getName(); } }
    static String at(Buffer b) { return b.position() + "/" + b.limit() + "/" + b.capacity(); }
    static byte[] some(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7 + (i >> 8)); return b; }

    static void run(Out o) throws Exception {
        positions(o); bytes(o); numbers(o); views(o); each(o); chars(o); compared(o);
    }

    static void positions(Out o) {
        ByteBuffer b = ByteBuffer.allocate(8);
        o.p("new", at(b) + " " + b.remaining() + b.hasRemaining() + b.isReadOnly() + b.isDirect() + b.hasArray() + b.arrayOffset() + " " + b.array().length + " " + b.order() + " " + b);
        o.p("direct", ByteBuffer.allocateDirect(4).isDirect() + " " + ByteBuffer.allocateDirect(4).asIntBuffer().isDirect() + " " + ByteBuffer.allocateDirect(4).slice().isDirect() + " " + ByteBuffer.allocateDirect(4).duplicate().asReadOnlyBuffer().isDirect() + " " + IntBuffer.allocate(1).isDirect() + " " + ByteBuffer.allocateDirect(5));
        o.t("too far", () -> b.position(9)); o.t("before", () -> b.position(-1)); o.t("too much", () -> b.limit(9)); o.t("negative limit", () -> b.limit(-1));
        o.t("allocate", () -> ByteBuffer.allocate(-1)); o.t("allocate ints", () -> IntBuffer.allocate(-1)); o.t("allocate chars", () -> CharBuffer.allocate(-5));
        o.t("no mark", () -> b.reset());
        b.position(3).mark(); b.position(5).reset();
        o.p("mark", at(b));
        b.mark(); b.position(2);
        o.t("mark is gone", () -> b.reset());
        b.position(6).mark(); b.limit(4);
        o.p("limit moves", at(b));
        o.t("mark is gone 2", () -> b.reset());
        b.clear(); o.p("clear", at(b));
        b.position(5).flip(); o.p("flip", at(b));
        b.position(2); b.rewind(); o.p("rewind", at(b));
        b.position(1); b.mark();
        ByteBuffer d = b.duplicate(); d.position(4); d.reset();
        o.p("mark of the other", at(d) + " " + at(b));
        o.t("mark of a slice", () -> b.slice().reset());
        for (Buffer x : new Buffer[] {ByteBuffer.allocate(5), CharBuffer.allocate(5), ShortBuffer.allocate(5), IntBuffer.allocate(5), LongBuffer.allocate(5), FloatBuffer.allocate(5), DoubleBuffer.allocate(5)}) {
            x.position(2).limit(4).mark(); x.position(3); Buffer s = x.slice(), t = x.duplicate();
            o.p("any", at(x) + " " + at(s) + " " + at(t) + " " + at(t.reset()) + " " + s.arrayOffset() + x.hasArray() + " " + (s.array() == x.array()) + " " + at(x.clear()) + (x instanceof CharBuffer ? "" : " " + x));
        }
    }

    static void bytes(Out o) {
        byte[] a = some(20);
        ByteBuffer b = ByteBuffer.wrap(a, 3, 10);
        o.p("wrap", at(b) + " " + b.arrayOffset() + " " + (b.array() == a) + " " + b.get() + " " + b.get(0) + " " + b.get(12) + " " + at(b));
        for (int[] x : new int[][] {{-1, 1}, {0, -1}, {0, 21}, {21, 0}, {20, 1}, {Integer.MAX_VALUE, 1}, {1, Integer.MAX_VALUE}}) o.p("range " + x[0] + " " + x[1], kind(() -> at(ByteBuffer.wrap(a, x[0], x[1]))) + " " + kind(() -> b.get(a, x[0], x[1])) + " " + kind(() -> b.put(a, x[0], x[1])) + " " + kind(() -> b.get(x[0])) + " " + at(b));
        o.p("wrap at the end", at(ByteBuffer.wrap(a, 20, 0)) + " " + kind(() -> ByteBuffer.wrap(null)));
        o.p("behind the limit", kind(() -> b.get(13)) + " " + kind(() -> b.put(13, (byte) 1)) + " " + kind(() -> b.getInt(10)) + " " + kind(() -> b.getInt(9)) + " " + kind(() -> b.getInt(-1)) + " " + kind(() -> b.getLong(Integer.MAX_VALUE)));
        ByteBuffer s = b.slice();
        s.put(0, (byte) 99);
        o.p("slice", at(s) + " " + s.arrayOffset() + " " + a[4] + " " + s.get(1) + " " + kind(() -> s.get(9)));
        ByteBuffer ss = b.duplicate().position(5).limit(8).slice();
        o.p("slice in it", at(ss) + " " + ss.arrayOffset() + " " + ss.get() + " " + at(ss.slice()) + " " + ss.slice().arrayOffset());
        byte[] to = new byte[4];
        b.get(to);
        o.p("four", Arrays.toString(to) + at(b));
        b.get(to, 1, 2);
        o.p("two", Arrays.toString(to) + at(b));
        o.p("too many", kind(() -> b.get(new byte[4])) + " " + at(b) + " " + kind(() -> b.get(new byte[0])) .startsWith("java.nio.HeapByteBuffer") + " " + kind(() -> { b.position(13); return b.get(); }) + " " + kind(() -> b.put((byte) 1)) + " " + kind(() -> b.getInt()) + " " + kind(() -> b.putLong(1)) + " " + at(b));
        b.clear().position(4).limit(9);
        b.compact();
        o.p("compact", at(b) + " " + Arrays.toString(Arrays.copyOf(a, 10)));
        b.flip();
        ByteBuffer c = ByteBuffer.allocate(7);
        c.put((byte) 1).put(b);
        o.p("put", at(c) + " " + at(b) + " " + Arrays.toString(c.array()));
        b.rewind();
        o.p("no room", kind(() -> c.put(b)) + " " + at(c) + " " + at(b));
        o.t("itself", () -> c.put(c));
        c.clear(); ByteBuffer c2 = c.duplicate(); c.limit(4); c2.position(2);
        c2.put(c);
        o.p("over itself", Arrays.toString(c.array()) + at(c) + at(c2));
        ByteBuffer r = c.asReadOnlyBuffer(); r.clear();
        o.p("fixed", r.isReadOnly() + " " + r.hasArray() + " " + r.get() + " " + kind(() -> r.put((byte) 1)) + " " + kind(() -> r.putInt(1)) + " " + kind(() -> r.put(0, (byte) 1)) + " " + kind(() -> r.array()) + " " + kind(() -> r.arrayOffset()) + " " + kind(() -> r.compact()) + " " + kind(() -> r.put(new byte[1])) + " " + kind(() -> r.put(ByteBuffer.allocate(1))) + " " + kind(() -> r.slice().put((byte) 1)) + " " + kind(() -> r.duplicate().put((byte) 1)) + " " + r.asIntBuffer().isReadOnly() + " " + kind(() -> r.asIntBuffer().put(1)) + " " + at(r) + " " + r);
        c.array()[1] = 77;
        o.p("the same bytes", r.get(1));
        o.p("order", b.order() + " " + b.order(ByteOrder.LITTLE_ENDIAN).order() + " " + b.slice().order() + " " + b.duplicate().order() + " " + b.asReadOnlyBuffer().order() + " " + b.asIntBuffer().order() + " " + b.order(null).order() + " " + ByteOrder.nativeOrder());
    }

    static void numbers(Out o) {
        for (ByteOrder x : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
            ByteBuffer b = ByteBuffer.allocate(64).order(x);
            b.putShort((short) -2).putChar('\u4e2d').putInt(0x81234567).putLong(0x8123456789abcdefL).putFloat(-1.5f).putDouble(Math.E).put((byte) -1);
            b.putInt(Integer.MIN_VALUE).putLong(Long.MIN_VALUE).putFloat(Float.NaN).putDouble(Double.NEGATIVE_INFINITY);
            o.p("bytes " + x, b.array());
            b.flip();
            o.p("back", b.getShort() + " " + (int) b.getChar() + " " + b.getInt() + " " + b.getLong() + " " + b.getFloat() + " " + b.getDouble() + " " + b.get() + " " + b.getInt() + " " + b.getLong() + " " + b.getFloat() + " " + b.getDouble() + " " + at(b));
            o.p("anywhere", b.getShort(1) + " " + (int) b.getChar(1) + " " + b.getInt(1) + " " + b.getLong(1) + " " + b.getFloat(9) + " " + b.getDouble(5) + " " + at(b));
            b.clear();
            b.putShort(0, (short) 1).putChar(3, 'a').putInt(6, -7).putLong(11, -8).putFloat(20, 2.25f).putDouble(25, 1e-300);
            o.p("put anywhere", at(b) + Arrays.toString(b.array()));
        }
        ByteBuffer b = ByteBuffer.allocate(3);
        o.p("no room", kind(() -> b.putInt(1)) + " " + kind(() -> b.getInt()) + " " + kind(() -> b.putInt(0, 1)) + " " + kind(() -> b.getLong(0)) + " " + kind(() -> b.putDouble(1)) + " " + at(b) + " " + b.putShort((short) 5).position() + " " + kind(() -> b.putChar('a')) + " " + at(b));
        int bits = 0x7fa00001;
        ByteBuffer f = ByteBuffer.allocate(8).putInt(0, bits);
        f.putInt(4, bits);
        o.p("odd numbers stay", f.getInt(0) + " " + f.getInt(4));
    }

    static void views(Out o) {
        for (ByteOrder x : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN}) {
            byte[] a = some(43);
            ByteBuffer b = ByteBuffer.wrap(a).order(x);
            b.position(3);
            ShortBuffer s = b.asShortBuffer(); IntBuffer i = b.asIntBuffer(); LongBuffer l = b.asLongBuffer(); FloatBuffer f = b.asFloatBuffer(); DoubleBuffer d = b.asDoubleBuffer(); CharBuffer c = b.asCharBuffer();
            o.p("views " + x, at(s) + " " + at(i) + " " + at(l) + " " + at(f) + " " + at(d) + " " + at(c) + " " + at(b) + " " + s.hasArray() + i.hasArray() + c.hasArray() + " " + kind(() -> i.array()) + " " + kind(() -> i.arrayOffset()) + " " + i.isDirect() + i.isReadOnly() + i.order());
            o.p("read", s.get(1) + " " + i.get(1) + " " + l.get(1) + " " + f.get(1) + " " + d.get(1) + " " + (int) c.get(1) + " " + i.get() + " " + i.get() + " " + at(i));
            int[] v = new int[4];
            i.get(v, 1, 2);
            o.p("ints", Arrays.toString(v) + at(i));
            IntBuffer part = i.slice();
            part.put(0, 1).put(new int[] {2, 3});
            o.p("written", at(part) + " " + at(i) + Arrays.toString(a));
            i.position(1); i.compact();
            o.p("compact", at(i) + Arrays.toString(a));
            i.clear(); i.put(IntBuffer.wrap(new int[] {-1, -2, -3}));
            i.put(4, IntBuffer.wrap(new int[] {5, 6, 7}).get(1));
            o.p("from another", at(i) + Arrays.toString(a));
            IntBuffer j = i.duplicate(); j.clear(); j.position(1); i.clear().limit(5);
            j.put(i);
            o.p("over itself", at(i) + at(j) + Arrays.toString(a));
            s.put(new short[] {1, -2, 3}); l.put(3, Long.MIN_VALUE); f.put(2, -0.0f); d.put(new double[] {1, 2}, 1, 1); c.position(18); c.put("xy");
            o.p("all kinds", at(s) + at(l) + at(d) + at(c) + Arrays.toString(a));
            b.order(x == ByteOrder.BIG_ENDIAN ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            o.p("order stays", i.order() + " " + i.get(0) + " " + i.slice().order() + i.duplicate().order() + i.asReadOnlyBuffer().order());
        }
        o.p("order of arrays", IntBuffer.allocate(1).order() + " " + CharBuffer.wrap("a").order() + " " + LongBuffer.wrap(new long[2]).order());
        o.p("too small", at(ByteBuffer.allocate(3).asIntBuffer()) + " " + kind(() -> ByteBuffer.allocate(3).asIntBuffer().get()) + " " + kind(() -> ByteBuffer.allocate(3).asIntBuffer().put(1)) + " " + kind(() -> ByteBuffer.allocate(3).asIntBuffer().get(0)));
    }

    /** What all kinds of numbers have, for each. */
    static void each(Out o) {
        ShortBuffer s = ShortBuffer.wrap(new short[] {1, 2, 3, 4, 5}, 1, 3);
        o.p("shorts", at(s) + " " + s.get() + s.get(0) + " " + s.put((short) 9).put(4 - 1, (short) -1).position() + " " + Arrays.toString(s.array()) + " " + s.slice().arrayOffset() + " " + s.hashCode() + " " + s.asReadOnlyBuffer().isReadOnly() + " " + s + " " + kind(() -> s.asReadOnlyBuffer().array()) + " " + kind(() -> s.get(new short[3])) + " " + at(s.compact()));
        LongBuffer l = LongBuffer.wrap(new long[] {1, 2, 3, 4, 5}, 1, 3);
        o.p("longs", at(l) + " " + l.get() + l.get(0) + " " + l.put(9L).put(3, -1L << 40).position() + " " + Arrays.toString(l.array()) + " " + l.slice().arrayOffset() + " " + l.hashCode() + " " + l.asReadOnlyBuffer().isReadOnly() + " " + l + " " + kind(() -> l.asReadOnlyBuffer().put(1)) + " " + kind(() -> l.put(new long[3])) + " " + at(l.compact()));
        FloatBuffer f = FloatBuffer.wrap(new float[] {1, 2, 3, 4, 5}, 1, 3);
        o.p("floats", at(f) + " " + f.get() + f.get(0) + " " + f.put(9f).put(3, -1.5f).position() + " " + Arrays.toString(f.array()) + " " + f.slice().arrayOffset() + " " + f.hashCode() + " " + f + " " + at(f.put(new float[] {7}, 0, 1)) + " " + kind(() -> f.get()) + " " + at(f.compact()));
        DoubleBuffer d = DoubleBuffer.wrap(new double[] {1, 2, 3, 4, 5}, 1, 3);
        o.p("doubles", at(d) + " " + d.get() + d.get(0) + " " + d.put(9).put(3, -1.5).position() + " " + Arrays.toString(d.array()) + " " + d.slice().arrayOffset() + " " + d.hashCode() + " " + d + " " + at(d.duplicate().put(DoubleBuffer.allocate(1))) + " " + kind(() -> d.put(DoubleBuffer.allocate(2))) + " " + at(d.compact()));
        IntBuffer i = IntBuffer.wrap(new int[] {1, 2, 3, 4, 5}, 1, 3);
        o.p("ints", at(i) + " " + i.get() + i.get(0) + " " + i.put(9).put(3, -1).position() + " " + Arrays.toString(i.array()) + " " + i.slice().arrayOffset() + " " + i.hashCode() + " " + i + " " + kind(() -> i.put(i)) + " " + kind(() -> i.put((IntBuffer) null)) + " " + kind(() -> IntBuffer.wrap(new int[3], 2, 2)) + " " + kind(() -> i.get(5)) + " " + at(i.compact()));
        // The buffers of a picture: numbers of one kind into bytes and back.
        ByteBuffer b = ByteBuffer.allocateDirect(4 * 100).order(ByteOrder.nativeOrder());
        float[] v = new float[100], w = new float[100];
        for (int k = 0; k < 100; k++) v[k] = k / 7f;
        b.asFloatBuffer().put(v).position(0);
        b.asFloatBuffer().get(w);
        o.p("there and back", Arrays.equals(v, w) + " " + b.getFloat(4) + " " + b.get(4) + " " + at(b));
    }

    static void chars(Out o) throws Exception {
        CharBuffer c = CharBuffer.allocate(10);
        c.put("abc").put('d').append("ef").append('g').append("hijkl", 1, 2).append(null, 0, 1).append(new StringBuilder("z"));
        o.p("filled", at(c) + " '" + c + "' " + kind(() -> c.put("x")) + " " + kind(() -> c.append("x")));
        c.flip();
        o.p("text", c + " " + c.length() + " " + c.charAt(1) + " " + c.get() + " " + c + " " + c.charAt(1) + " " + c.length() + " " + at(c));
        o.p("wrong", kind(() -> c.charAt(-1)) + " " + kind(() -> c.charAt(9)) + " " + kind(() -> c.subSequence(-1, 1)) + " " + kind(() -> c.subSequence(2, 1)) + " " + kind(() -> c.subSequence(0, 10)));
        CharSequence p = c.subSequence(2, 5);
        o.p("part", p + " " + at((CharBuffer) p) + " " + at(((CharBuffer) p).subSequence(1, 2)) + " " + ((CharBuffer) p).subSequence(1, 2) + " " + c.slice() + " " + at(c.slice()));
        CharBuffer s = CharBuffer.wrap("hello world"), t = CharBuffer.wrap(new StringBuilder("hello"), 1, 3);
        o.p("wrapped", at(s) + s.isReadOnly() + s.hasArray() + " " + at(t) + " " + t + " " + kind(() -> s.put('x')) + " " + s.get(4) + " " + kind(() -> CharBuffer.wrap("abc", 2, 1)) + " " + kind(() -> CharBuffer.wrap("abc", 0, 4)) + " " + t.slice() + " " + s.duplicate() + " " + at(CharBuffer.wrap(new char[5], 1, 3)));
        char[] a = new char[5];
        s.get(a);
        o.p("get", new String(a) + " " + s + " " + at(s) + " " + kind(() -> s.get(new char[7])) + " " + at(s));
        CharBuffer to = CharBuffer.allocate(4);
        o.p("read", s.read(to) + " " + s.read(to) + " " + at(to) + " " + to.flip() + "|" + s + " " + s.read(CharBuffer.allocate(9)) + " " + s.read(CharBuffer.allocate(9)));
        o.p("put a part", CharBuffer.allocate(5).put("hello", 1, 3).flip() + " " + kind(() -> CharBuffer.allocate(5).put("hello", 3, 1)) + " " + kind(() -> CharBuffer.allocate(5).put("hello", 3, 6)) + " " + kind(() -> CharBuffer.allocate(1).put("hello")) + " " + kind(() -> CharBuffer.allocate(1).put(CharBuffer.wrap("ab"))));
        CharBuffer v = ByteBuffer.wrap(new byte[] {0, 65, 0, 66, 0x4e, 0x2d}).asCharBuffer();
        o.p("on bytes", v + " " + v.length() + " " + v.subSequence(1, 3) + " " + v.get() + v + " " + v.compareTo(CharBuffer.wrap("B\u4e2d")) + v.equals(CharBuffer.wrap("B\u4e2d")) + " " + v.hashCode() + " " + CharBuffer.wrap("B\u4e2d").hashCode() + " " + new StringBuilder().append(v).append(v, 0, 1));
        o.p("in text", "xabcy".contains(CharBuffer.wrap("abc")) + " " + String.join("-", CharBuffer.wrap("a"), CharBuffer.wrap("b")));
    }

    static void compared(Out o) {
        ByteBuffer a = ByteBuffer.wrap(new byte[] {1, 2, 3, 4}), b = ByteBuffer.wrap(new byte[] {0, 1, 2, 3, 4, 5}, 1, 4), c = ByteBuffer.wrap(new byte[] {1, 2, -3});
        o.p("bytes", a.equals(b) + " " + a.compareTo(b) + " " + (a.hashCode() == b.hashCode()) + " " + a.hashCode() + " " + (a.compareTo(c) > 0) + (c.compareTo(a) < 0) + " " + a.equals(c) + a.equals(null) + a.equals("x") + " " + a.mismatch(b) + a.mismatch(c) + " " + a.asReadOnlyBuffer().equals(a) + " " + a.compareTo(ByteBuffer.wrap(new byte[] {1, 2})) + " " + ByteBuffer.wrap(new byte[] {1, 2}).compareTo(a) + " " + ByteBuffer.allocate(0).equals(ByteBuffer.allocateDirect(0)) + " " + a.mismatch(ByteBuffer.wrap(new byte[] {1, 2})));
        a.position(1);
        o.p("only the rest", a.equals(b) + " " + a.equals(ByteBuffer.wrap(new byte[] {2, 3, 4})) + " " + a.mismatch(ByteBuffer.wrap(new byte[] {2, 3, 5, 6})) + " " + a.hashCode());
        IntBuffer i = IntBuffer.wrap(new int[] {1, 2}), j = ByteBuffer.wrap(new byte[] {0, 0, 0, 1, 0, 0, 0, 2}).asIntBuffer();
        o.p("ints", i.equals(j) + " " + j.equals(i) + " " + i.compareTo(j) + " " + (i.hashCode() == j.hashCode()) + " " + i.compareTo(IntBuffer.wrap(new int[] {1, 3})) + " " + i.mismatch(IntBuffer.wrap(new int[] {1, 3})) + " " + i.equals(ShortBuffer.wrap(new short[] {1, 2})) + " " + i.compareTo(IntBuffer.wrap(new int[] {1})));
        FloatBuffer f = FloatBuffer.wrap(new float[] {0f, Float.NaN, 1}), g = FloatBuffer.wrap(new float[] {-0f, Float.NaN, 1});
        o.p("floats", f.equals(g) + " " + f.compareTo(g) + " " + f.compareTo(FloatBuffer.wrap(new float[] {0, 5})) + " " + FloatBuffer.wrap(new float[] {0, 5}).compareTo(f) + " " + f.mismatch(g) + " " + f.hashCode());
        DoubleBuffer d = DoubleBuffer.wrap(new double[] {0, Double.NaN}), e = DoubleBuffer.wrap(new double[] {-0.0, Double.NaN});
        o.p("doubles", d.equals(e) + " " + d.compareTo(e) + " " + d.compareTo(DoubleBuffer.wrap(new double[] {0, 5})) + " " + d.hashCode());
        LongBuffer l = LongBuffer.wrap(new long[] {1L << 40, -1});
        o.p("longs", l.equals(LongBuffer.wrap(new long[] {1L << 40, -1})) + " " + l.compareTo(LongBuffer.wrap(new long[] {0})) + " " + l.hashCode() + " " + ShortBuffer.wrap(new short[] {1}).compareTo(ShortBuffer.wrap(new short[] {-1})) + " " + CharBuffer.wrap("a").compareTo(CharBuffer.wrap("c")) + " " + CharBuffer.wrap("ab").compareTo(CharBuffer.wrap("a")) + " " + CharBuffer.wrap("ab").equals("ab"));
        o.p("sorted", new TreeSet<>(Arrays.asList(ByteBuffer.wrap(new byte[] {3}), ByteBuffer.wrap(new byte[] {1, 2}), ByteBuffer.wrap(new byte[] {1}))).first().remaining() + " " + new HashSet<>(Arrays.asList(ByteBuffer.wrap(new byte[] {3}), ByteBuffer.wrap(new byte[] {3}))).size());
    }
}
