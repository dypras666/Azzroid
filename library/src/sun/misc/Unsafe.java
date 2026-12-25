package sun.misc;

import azz.Mirror;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.concurrent.locks.LockSupport;

/**
 * What serialisers and coroutines use of it: objects without a constructor, and fields by their place. Threads take turns
 * between instructions, so every access is as good as a volatile one. There is no raw memory.
 */
public final class Unsafe {
    public static final int INVALID_FIELD_OFFSET = -1;
    private static final Unsafe THE_ONE = new Unsafe();
    /** The name that libraries look for. */
    private static final Unsafe theUnsafe = THE_ONE;

    private Unsafe() {}
    public static Unsafe getUnsafe() {
        if (Mirror.caller().getClassLoader() != Unsafe.class.getClassLoader()) throw new SecurityException("Unsafe access denied");
        return THE_ONE;
    }

    public Object allocateInstance(Class<?> c) throws InstantiationException { return Mirror.allocate(c); }
    public long objectFieldOffset(Field f) {
        if (Modifier.isStatic(f.getModifiers())) throw new IllegalArgumentException("valid for instance fields only");
        return Mirror.offset(f);
    }
    public long staticFieldOffset(Field f) {
        if (!Modifier.isStatic(f.getModifiers())) throw new IllegalArgumentException("valid for static fields only");
        return Mirror.offset(f);
    }
    public Object staticFieldBase(Field f) { return f.getDeclaringClass(); }
    public int arrayBaseOffset(Class<?> c) { arrayIndexScale(c); return 16; }
    public int arrayIndexScale(Class<?> c) {
        if (!c.isArray()) throw new IllegalArgumentException("Valid for array classes only: " + c);
        return Mirror.size(c);
    }
    public int addressSize() { return 8; }
    public int pageSize() { return 4096; }

    public boolean compareAndSwapInt(Object o, long at, int from, int to) { return Mirror.swap(o, at, 4, from, to); }
    public boolean compareAndSwapLong(Object o, long at, long from, long to) { return Mirror.swap(o, at, 8, from, to); }
    public boolean compareAndSwapObject(Object o, long at, Object from, Object to) { return Mirror.swapObject(o, at, from, to); }

    public int getInt(Object o, long at) { return (int) Mirror.get(o, at, 4); }
    public int getIntVolatile(Object o, long at) { return (int) Mirror.get(o, at, 4); }
    public void putInt(Object o, long at, int v) { Mirror.put(o, at, 4, v); }
    public void putIntVolatile(Object o, long at, int v) { Mirror.put(o, at, 4, v); }
    public void putOrderedInt(Object o, long at, int v) { Mirror.put(o, at, 4, v); }
    public long getLong(Object o, long at) { return Mirror.get(o, at, 8); }
    public long getLongVolatile(Object o, long at) { return Mirror.get(o, at, 8); }
    public void putLong(Object o, long at, long v) { Mirror.put(o, at, 8, v); }
    public void putLongVolatile(Object o, long at, long v) { Mirror.put(o, at, 8, v); }
    public void putOrderedLong(Object o, long at, long v) { Mirror.put(o, at, 8, v); }
    public Object getObject(Object o, long at) { return Mirror.getObject(o, at); }
    public Object getObjectVolatile(Object o, long at) { return Mirror.getObject(o, at); }
    public void putObject(Object o, long at, Object v) { Mirror.putObject(o, at, v); }
    public void putObjectVolatile(Object o, long at, Object v) { Mirror.putObject(o, at, v); }
    public void putOrderedObject(Object o, long at, Object v) { Mirror.putObject(o, at, v); }

    public boolean getBoolean(Object o, long at) { return (byte) Mirror.get(o, at, 1) != 0; }
    public void putBoolean(Object o, long at, boolean v) { Mirror.put(o, at, 1, v ? 1 : 0); }
    public byte getByte(Object o, long at) { return (byte) Mirror.get(o, at, 1); }
    public void putByte(Object o, long at, byte v) { Mirror.put(o, at, 1, v); }
    public char getChar(Object o, long at) { return (char) Mirror.get(o, at, 2); }
    public void putChar(Object o, long at, char v) { Mirror.put(o, at, 2, v); }
    public short getShort(Object o, long at) { return (short) Mirror.get(o, at, 2); }
    public void putShort(Object o, long at, short v) { Mirror.put(o, at, 2, v); }
    public float getFloat(Object o, long at) { return Float.intBitsToFloat((int) Mirror.get(o, at, 4)); }
    public void putFloat(Object o, long at, float v) { Mirror.put(o, at, 4, Float.floatToRawIntBits(v)); }
    public double getDouble(Object o, long at) { return Double.longBitsToDouble(Mirror.get(o, at, 8)); }
    public void putDouble(Object o, long at, double v) { Mirror.put(o, at, 8, Double.doubleToRawLongBits(v)); }

    public int getAndAddInt(Object o, long at, int by) { int v; do v = getInt(o, at); while (!compareAndSwapInt(o, at, v, v + by)); return v; }
    public long getAndAddLong(Object o, long at, long by) { long v; do v = getLong(o, at); while (!compareAndSwapLong(o, at, v, v + by)); return v; }
    public int getAndSetInt(Object o, long at, int to) { int v; do v = getInt(o, at); while (!compareAndSwapInt(o, at, v, to)); return v; }
    public long getAndSetLong(Object o, long at, long to) { long v; do v = getLong(o, at); while (!compareAndSwapLong(o, at, v, to)); return v; }
    public Object getAndSetObject(Object o, long at, Object to) { Object v; do v = getObject(o, at); while (!compareAndSwapObject(o, at, v, to)); return v; }

    public void loadFence() {}
    public void storeFence() {}
    public void fullFence() {}
    public void unpark(Object thread) { if (thread instanceof Thread) LockSupport.unpark((Thread) thread); }
    /** Nanoseconds from now, or a moment in milliseconds; 0 of the first kind is for ever. */
    public void park(boolean absolute, long time) { if (absolute) LockSupport.parkUntil(time); else if (time == 0) LockSupport.park(); else LockSupport.parkNanos(time); }
}
