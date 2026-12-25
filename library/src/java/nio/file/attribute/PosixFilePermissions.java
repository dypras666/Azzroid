package java.nio.file.attribute;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;


public final class PosixFilePermissions {
    private PosixFilePermissions() { }
    public static String toString(Set<PosixFilePermission> rights) {
        StringBuilder s = new StringBuilder();
        for (PosixFilePermission p : PosixFilePermission.values()) s.append(rights.contains(p) ? "rwx".charAt(p.ordinal() % 3) : '-');
        return s.toString();
    }
    public static Set<PosixFilePermission> fromString(String s) {
        if (s.length() != 9) throw new IllegalArgumentException("Invalid mode");
        Set<PosixFilePermission> rights = new HashSet<>();
        for (int i = 0; i < 9; i++) {
            if (s.charAt(i) == "rwx".charAt(i % 3)) rights.add(PosixFilePermission.values()[i]);
            else if (s.charAt(i) != '-') throw new IllegalArgumentException("Invalid mode");
        }
        return rights;
    }
    public static FileAttribute<Set<PosixFilePermission>> asFileAttribute(Set<PosixFilePermission> rights) {
        Set<PosixFilePermission> copy = new HashSet<>(rights);
        for (PosixFilePermission p : copy) if (p == null) throw new NullPointerException();
        return new FileAttribute<Set<PosixFilePermission>>() {
            @Override public String name() { return "posix:permissions"; }
            @Override public Set<PosixFilePermission> value() { return Collections.unmodifiableSet(copy); }
        };
    }
}
