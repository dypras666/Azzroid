package azz.files;

import azz.Files;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** What there is to know about a file, as it was when it was asked for. */
public final class Attributes implements PosixFileAttributes {
    private final long[] a;
    private Attributes(long[] a) { this.a = a; }
    /** Or null if there is no such file. */
    public static Attributes find(Path p) { long[] a = new long[10]; return Files.stat(AppPath.of(p).whole(), a) == 0 ? new Attributes(a) : null; }
    public static Attributes of(Path p) throws IOException {
        long[] a = new long[10];
        int e = Files.stat(AppPath.of(p).whole(), a);
        if (e != 0) throw AppPath.failed(e, p, null);
        return new Attributes(a);
    }

    private static FileTime time(long nanos) { return FileTime.from(nanos, TimeUnit.NANOSECONDS); }
    @Override public FileTime lastModifiedTime() { return time(a[2]); }
    @Override public FileTime lastAccessTime() { return time(a[3]); }
    @Override public FileTime creationTime() { return time(a[4]); }
    @Override public boolean isRegularFile() { return (a[0] & 0170000) == 0100000; }
    @Override public boolean isDirectory() { return (a[0] & 0170000) == 0040000; }
    @Override public boolean isSymbolicLink() { return false; }
    @Override public boolean isOther() { return !isRegularFile() && !isDirectory(); }
    @Override public long size() { return a[1]; }
    @Override public String fileKey() { return "(dev=" + Long.toHexString(a[6]) + ",ino=" + a[5] + ")"; }
    @Override public UserPrincipal owner() { return new AppFileSystem.User(Long.toString(a[8])); }
    @Override public GroupPrincipal group() { return new AppFileSystem.User(Long.toString(a[9])); }
    @Override public Set<PosixFilePermission> permissions() {
        EnumSet<PosixFilePermission> s = EnumSet.noneOf(PosixFilePermission.class);
        for (PosixFilePermission p : PosixFilePermission.values()) if ((a[0] & 0400 >> p.ordinal()) != 0) s.add(p);
        return s;
    }

    static void set(Path p, Set<PosixFilePermission> rights) throws IOException {
        int mode = 0;
        for (PosixFilePermission r : rights) mode |= 0400 >> r.ordinal();
        int e = Files.chmod(AppPath.of(p).whole(), mode);
        if (e != 0) throw AppPath.failed(e, p, null);
    }
    static void touch(Path p, FileTime used, FileTime changed) throws IOException {
        int e = Files.touch(AppPath.of(p).whole(), nanos(used), nanos(changed));
        if (e != 0) throw AppPath.failed(e, p, null);
    }
    private static long nanos(FileTime t) { return t == null ? Long.MIN_VALUE : Math.max(Long.MIN_VALUE + 1, t.to(TimeUnit.NANOSECONDS)); }

    /** "size,lastModifiedTime", "posix:*": by name, as an app can ask for them. */
    public static Map<String, Object> named(Path p, String names) throws IOException {
        int i = names.indexOf(':');
        String view = i < 0 ? "basic" : names.substring(0, i);
        if (!AppFileSystem.VIEWS.contains(view)) throw new UnsupportedOperationException("View '" + view + "' not available");
        Map<String, Object> all = new LinkedHashMap<>(), some = new LinkedHashMap<>();
        Attributes a = of(p);
        boolean owner = view.equals("owner"), unix = view.equals("unix");
        if (!owner) {
            all.put("size", a.size()); all.put("creationTime", a.creationTime()); all.put("lastAccessTime", a.lastAccessTime()); all.put("lastModifiedTime", a.lastModifiedTime());
            all.put("isDirectory", a.isDirectory()); all.put("isRegularFile", a.isRegularFile()); all.put("isSymbolicLink", false); all.put("isOther", a.isOther()); all.put("fileKey", a.fileKey());
        }
        if (unix || view.equals("posix")) { all.put("group", a.group()); all.put("permissions", a.permissions()); }
        if (unix) { all.put("mode", (int) a.a[0]); all.put("ino", a.a[5]); all.put("dev", a.a[6]); all.put("nlink", (int) a.a[7]); all.put("uid", (int) a.a[8]); all.put("gid", (int) a.a[9]); }
        if (!view.equals("basic")) all.put("owner", a.owner());
        for (String n : names.substring(i + 1).split(",")) {
            if (n.equals("*")) return all;
            if (!all.containsKey(n)) throw new IllegalArgumentException("'" + n + "' not recognized");
            some.put(n, all.get(n));
        }
        return some;
    }
    @SuppressWarnings("unchecked")
    public static void set(Path p, String name, Object value) throws IOException {
        int i = name.indexOf(':');
        String view = i < 0 ? "basic" : name.substring(0, i);
        if (!AppFileSystem.VIEWS.contains(view)) throw new UnsupportedOperationException("View '" + view + "' not available");
        switch (name.substring(i + 1)) {
            case "lastModifiedTime": touch(p, null, (FileTime) value); break;
            case "lastAccessTime": touch(p, (FileTime) value, null); break;
            case "creationTime": of(p); break;
            case "permissions": if (view.equals("basic")) throw new IllegalArgumentException("'permissions' not recognized"); set(p, (Set<PosixFilePermission>) value); break;
            case "owner": case "group": throw AppPath.failed(1, p, null);
            default: throw new IllegalArgumentException("'" + name.substring(i + 1) + "' not recognized");
        }
    }

    /** The same as something to ask again and to change. */
    public static final class View implements PosixFileAttributeView {
        private final Path p;
        private final String name;
        public View(Path p, String name) { AppPath.of(p); this.p = p; this.name = name; }
        @Override public String name() { return name; }
        @Override public PosixFileAttributes readAttributes() throws IOException { return of(p); }
        @Override public void setTimes(FileTime changed, FileTime used, FileTime made) throws IOException { if (changed != null || used != null) touch(p, used, changed); }
        @Override public void setPermissions(Set<PosixFilePermission> rights) throws IOException { set(p, rights); }
        @Override public UserPrincipal getOwner() throws IOException { return of(p).owner(); }
        /** Only the system may give files away. */
        @Override public void setOwner(UserPrincipal owner) throws IOException { if (owner == null) throw new NullPointerException(); if (!owner.equals(getOwner())) throw AppPath.failed(1, p, null); }
        @Override public void setGroup(GroupPrincipal group) throws IOException { if (group == null) throw new NullPointerException(); if (!group.equals(of(p).group())) throw AppPath.failed(1, p, null); }
    }
}
