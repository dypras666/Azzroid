package android.os;

import java.util.concurrent.Executor;

/** Developers use this to find slow work on the main thread and things that were not closed. Nothing is looked for here, and nothing is punished; the policies are only kept. */
public final class StrictMode {
    private StrictMode() { }
    public interface OnThreadViolationListener { void onThreadViolation(android.os.strictmode.Violation v); }
    public interface OnVmViolationListener { void onVmViolation(android.os.strictmode.Violation v); }

    private static final ThreadLocal<ThreadPolicy> THREAD = new ThreadLocal<>();
    private static volatile VmPolicy vm = VmPolicy.LAX;

    public static ThreadPolicy getThreadPolicy() { ThreadPolicy p = THREAD.get(); return p == null ? ThreadPolicy.LAX : p; }
    public static void setThreadPolicy(ThreadPolicy policy) { THREAD.set(policy); }
    public static VmPolicy getVmPolicy() { return vm; }
    public static void setVmPolicy(VmPolicy policy) { vm = policy == null ? VmPolicy.LAX : policy; }
    /** Gives back what was in force before. */
    public static ThreadPolicy allowThreadDiskReads() { return getThreadPolicy(); }
    public static ThreadPolicy allowThreadDiskWrites() { return getThreadPolicy(); }
    public static void enableDefaults() { }
    public static void noteSlowCall(String name) { }

    public static final class ThreadPolicy {
        public static final ThreadPolicy LAX = new ThreadPolicy();
        private ThreadPolicy() { }
        @Override public String toString() { return "[StrictMode.ThreadPolicy; mask=0]"; }

        public static final class Builder {
            public Builder() { }
            public Builder(ThreadPolicy policy) { }
            public ThreadPolicy build() { return new ThreadPolicy(); }
            public Builder detectAll() { return this; }
            public Builder detectCustomSlowCalls() { return this; }
            public Builder detectDiskReads() { return this; }
            public Builder detectDiskWrites() { return this; }
            public Builder detectExplicitGc() { return this; }
            public Builder detectNetwork() { return this; }
            public Builder detectResourceMismatches() { return this; }
            public Builder detectUnbufferedIo() { return this; }
            public Builder penaltyDeath() { return this; }
            public Builder penaltyDeathOnNetwork() { return this; }
            public Builder penaltyDialog() { return this; }
            public Builder penaltyDropBox() { return this; }
            public Builder penaltyFlashScreen() { return this; }
            public Builder penaltyLog() { return this; }
            public Builder permitAll() { return this; }
            public Builder permitCustomSlowCalls() { return this; }
            public Builder permitDiskReads() { return this; }
            public Builder permitDiskWrites() { return this; }
            public Builder permitExplicitGc() { return this; }
            public Builder permitNetwork() { return this; }
            public Builder permitResourceMismatches() { return this; }
            public Builder permitUnbufferedIo() { return this; }
            public Builder penaltyListener(Executor executor, OnThreadViolationListener listener) { if (listener == null) throw new NullPointerException("listener was null"); if (executor == null) throw new NullPointerException("executor was null"); return this; }
        }
    }

    public static final class VmPolicy {
        public static final VmPolicy LAX = new VmPolicy();
        private VmPolicy() { }
        @Override public String toString() { return "[StrictMode.VmPolicy; mask=0]"; }

        public static final class Builder {
            public Builder() { }
            public Builder(VmPolicy policy) { }
            public VmPolicy build() { return new VmPolicy(); }
            public Builder detectActivityLeaks() { return this; }
            public Builder detectAll() { return this; }
            public Builder detectBlockedBackgroundActivityLaunch() { return this; }
            public Builder detectCleartextNetwork() { return this; }
            public Builder detectContentUriWithoutPermission() { return this; }
            public Builder detectCredentialProtectedWhileLocked() { return this; }
            public Builder detectFileUriExposure() { return this; }
            public Builder detectImplicitDirectBoot() { return this; }
            public Builder detectImplicitUriPermissionGrant() { return this; }
            public Builder detectIncorrectContextUse() { return this; }
            public Builder detectLeakedClosableObjects() { return this; }
            public Builder detectLeakedRegistrationObjects() { return this; }
            public Builder detectLeakedSqlLiteObjects() { return this; }
            public Builder detectNonSdkApiUsage() { return this; }
            public Builder detectUnsafeIntentLaunch() { return this; }
            public Builder detectUntaggedSockets() { return this; }
            public Builder ignoreBlockedBackgroundActivityLaunch() { return this; }
            public Builder penaltyDeath() { return this; }
            public Builder penaltyDeathOnCleartextNetwork() { return this; }
            public Builder penaltyDeathOnFileUriExposure() { return this; }
            public Builder penaltyDropBox() { return this; }
            public Builder penaltyLog() { return this; }
            public Builder permitImplicitUriPermissionGrant() { return this; }
            public Builder permitNonSdkApiUsage() { return this; }
            public Builder permitUnsafeIntentLaunch() { return this; }
            public Builder penaltyListener(Executor executor, OnVmViolationListener listener) { if (listener == null) throw new NullPointerException("listener was null"); if (executor == null) throw new NullPointerException("executor was null"); return this; }
            public Builder setClassInstanceLimit(Class<?> c, int limit) { if (c == null) throw new NullPointerException("klass == null"); return this; }
        }
    }
}
