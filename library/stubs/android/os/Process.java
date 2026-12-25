package android.os;

/** Carried out by src/ui/content.rs. */
public class Process {
    public static native int myPid();
    public static native int myTid();
    public static native int myUid();
}
