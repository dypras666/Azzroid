package java.nio.file;

import android.system.ErrnoException;
import azz.Memory;
import azz.files.AppFileSystem;
import azz.files.AppPath;
import azz.files.Attributes;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

/** Everything that can be done with files by their paths. There are no links here: nothing makes them, and nothing follows them. */
public final class Files {
    private Files() { }

    private static String whole(Path p) { return AppPath.of(p).whole(); }
    private static void check(int error, Path p) throws IOException { if (error != 0) throw AppPath.failed(error, p, null); }
    private static <T> T some(T v) { if (v == null) throw new NullPointerException(); return v; }

    // Streams and channels

    public static InputStream newInputStream(Path p, OpenOption... options) throws IOException {
        for (OpenOption o : options) if (o == StandardOpenOption.APPEND || o == StandardOpenOption.WRITE) throw new UnsupportedOperationException("'" + o + "' not allowed");
        return Channels.newInputStream(newByteChannel(p, options));
    }
    public static OutputStream newOutputStream(Path p, OpenOption... options) throws IOException {
        Set<OpenOption> o = new HashSet<>(Arrays.asList(options));
        if (o.contains(StandardOpenOption.READ)) throw new IllegalArgumentException("READ not allowed");
        if (o.isEmpty()) { o.add(StandardOpenOption.CREATE); o.add(StandardOpenOption.TRUNCATE_EXISTING); }
        o.add(StandardOpenOption.WRITE);
        return Channels.newOutputStream(newByteChannel(p, o));
    }
    public static SeekableByteChannel newByteChannel(Path p, Set<? extends OpenOption> options, FileAttribute<?>... rights) throws IOException {
        boolean there = rights.length > 0 && exists(p);
        SeekableByteChannel c = azz.files.OpenFile.open(p, options);
        if (!there) give(p, rights);
        return c;
    }
    public static SeekableByteChannel newByteChannel(Path p, OpenOption... options) throws IOException { return newByteChannel(p, new HashSet<>(Arrays.asList(options))); }
    public static BufferedReader newBufferedReader(Path p, Charset c) throws IOException { return new BufferedReader(new InputStreamReader(newInputStream(p), c.newDecoder())); }
    public static BufferedReader newBufferedReader(Path p) throws IOException { return newBufferedReader(p, StandardCharsets.UTF_8); }
    public static BufferedWriter newBufferedWriter(Path p, Charset c, OpenOption... options) throws IOException { return new BufferedWriter(new OutputStreamWriter(newOutputStream(p, options), c.newEncoder())); }
    public static BufferedWriter newBufferedWriter(Path p, OpenOption... options) throws IOException { return newBufferedWriter(p, StandardCharsets.UTF_8, options); }

    // Whole files

    public static byte[] readAllBytes(Path p) throws IOException {
        java.io.FileDescriptor fd;
        try { fd = azz.Files.open(whole(p), azz.Files.READ); } catch (ErrnoException e) { throw AppPath.failed(e.errno, p, null); }
        try { return new FileInputStream(fd).readAllBytes(); } finally { azz.Fd.close(fd); }
    }
    public static String readString(Path p) throws IOException { return readString(p, StandardCharsets.UTF_8); }
    public static String readString(Path p, Charset c) throws IOException { some(c); return c.newDecoder().decode(ByteBuffer.wrap(readAllBytes(p))).toString(); }
    public static List<String> readAllLines(Path p, Charset c) throws IOException {
        List<String> v = new ArrayList<>();
        try (BufferedReader r = newBufferedReader(p, c)) { for (String s; (s = r.readLine()) != null; ) v.add(s); }
        return v;
    }
    public static List<String> readAllLines(Path p) throws IOException { return readAllLines(p, StandardCharsets.UTF_8); }
    public static Path write(Path p, byte[] b, OpenOption... options) throws IOException { some(b); try (OutputStream o = newOutputStream(p, options)) { o.write(b); } return p; }
    public static Path write(Path p, Iterable<? extends CharSequence> lines, Charset c, OpenOption... options) throws IOException {
        some(lines);
        try (BufferedWriter w = newBufferedWriter(p, c, options)) { for (CharSequence s : lines) { w.append(s); w.newLine(); } }
        return p;
    }
    public static Path write(Path p, Iterable<? extends CharSequence> lines, OpenOption... options) throws IOException { return write(p, lines, StandardCharsets.UTF_8, options); }
    public static Path writeString(Path p, CharSequence s, OpenOption... options) throws IOException { return writeString(p, s, StandardCharsets.UTF_8, options); }
    public static Path writeString(Path p, CharSequence s, Charset c, OpenOption... options) throws IOException {
        ByteBuffer b = c.newEncoder().encode(java.nio.CharBuffer.wrap(String.valueOf(some(s))));
        byte[] bytes = new byte[b.remaining()];
        b.get(bytes);
        return write(p, bytes, options);
    }
    /** How many bytes there are up to the end. */
    private static long pour(InputStream in, OutputStream out) throws IOException {
        byte[] b = new byte[65536];
        long all = 0;
        for (int n; (n = in.read(b, 0, b.length)) > 0; all += n) out.write(b, 0, n);
        return all;
    }

    // Making, moving, deleting

    @SuppressWarnings("unchecked")
    private static void give(Path p, FileAttribute<?>[] rights) throws IOException {
        for (FileAttribute<?> a : rights) {
            if (!a.name().equals("posix:permissions") && !a.name().equals("unix:permissions")) throw new UnsupportedOperationException("'" + a.name() + "' not supported as initial attribute");
            setPosixFilePermissions(p, (Set<PosixFilePermission>) a.value());
        }
    }
    public static Path createFile(Path p, FileAttribute<?>... rights) throws IOException {
        try { azz.Fd.close(azz.Files.open(whole(p), azz.Files.WRITE | azz.Files.NEW)); } catch (ErrnoException e) { throw AppPath.failed(e.errno, p, null); }
        give(p, rights);
        return p;
    }
    public static Path createDirectory(Path p, FileAttribute<?>... rights) throws IOException { check(azz.Files.mkdir(whole(p)), p); give(p, rights); return p; }
    public static Path createDirectories(Path p, FileAttribute<?>... rights) throws IOException {
        ArrayList<Path> missing = new ArrayList<>();
        for (Path at = p.toAbsolutePath(); at != null && !exists(at); at = at.getParent()) missing.add(at);
        if (missing.isEmpty() && !isDirectory(p)) throw new FileAlreadyExistsException(p.toString());
        for (int i = missing.size() - 1; i >= 0; i--) {
            // Somebody else may be making the same one.
            try { createDirectory(missing.get(i), rights); } catch (FileAlreadyExistsException e) { if (!isDirectory(missing.get(i))) throw e; }
        }
        return p;
    }
    private static Path temporary(Path dir, String prefix, String suffix, boolean folder, FileAttribute<?>[] rights) throws IOException {
        if (dir == null) dir = Paths.get(System.getProperty("java.io.tmpdir", "/"));
        while (true) {
            Path name = dir.getFileSystem().getPath((prefix == null ? "" : prefix) + (long) (Math.random() * (1L << 62)) + (suffix == null ? folder ? "" : ".tmp" : suffix));
            if (name.getParent() != null) throw new IllegalArgumentException("Invalid prefix or suffix");
            Path p = dir.resolve(name);
            try { return folder ? createDirectory(p, rights) : createFile(p, rights); } catch (FileAlreadyExistsException e) { }
        }
    }
    public static Path createTempFile(Path dir, String prefix, String suffix, FileAttribute<?>... rights) throws IOException { return temporary(some(dir), prefix, suffix, false, rights); }
    public static Path createTempFile(String prefix, String suffix, FileAttribute<?>... rights) throws IOException { return temporary(null, prefix, suffix, false, rights); }
    public static Path createTempDirectory(Path dir, String prefix, FileAttribute<?>... rights) throws IOException { return temporary(some(dir), prefix, null, true, rights); }
    public static Path createTempDirectory(String prefix, FileAttribute<?>... rights) throws IOException { return temporary(null, prefix, null, true, rights); }
    private static UnsupportedOperationException links() { return new UnsupportedOperationException("Symbolic links not supported on this operating system"); }
    public static Path createSymbolicLink(Path link, Path to, FileAttribute<?>... rights) throws IOException { throw links(); }
    public static Path createLink(Path link, Path to) throws IOException { throw links(); }
    public static Path readSymbolicLink(Path p) throws IOException { if (exists(p)) throw new NotLinkException(p.toString()); throw new NoSuchFileException(p.toString()); }
    public static boolean isSymbolicLink(Path p) { some(p); return false; }

    public static void delete(Path p) throws IOException {
        int e = azz.Files.remove(whole(p));
        if (e == 39) throw new DirectoryNotEmptyException(p.toString());
        check(e, p);
    }
    public static boolean deleteIfExists(Path p) throws IOException { try { delete(p); return true; } catch (NoSuchFileException e) { return false; } }

    public static Path copy(Path from, Path to, CopyOption... options) throws IOException {
        boolean replace = false, all = false;
        for (CopyOption o : options) {
            if (o == StandardCopyOption.REPLACE_EXISTING) replace = true;
            else if (o == StandardCopyOption.COPY_ATTRIBUTES) all = true;
            else if (some(o) != LinkOption.NOFOLLOW_LINKS) throw new UnsupportedOperationException(o == StandardCopyOption.ATOMIC_MOVE ? "Unsupported option" : "Unsupported option: " + o);
        }
        Attributes a = Attributes.of(from), b = Attributes.find(to);
        if (b != null) {
            if (a.fileKey().equals(b.fileKey())) return to;
            if (!replace) throw new FileAlreadyExistsException(to.toString());
            delete(to);
        }
        if (a.isDirectory()) createDirectory(to);
        else {
            try (InputStream in = newInputStream(from); OutputStream out = newOutputStream(to, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) { pour(in, out); } catch (FileAlreadyExistsException e) { throw e; } catch (IOException e) { deleteIfExists(to); throw e; }
        }
        if (all) { setPosixFilePermissions(to, a.permissions()); new Attributes.View(to, "basic").setTimes(a.lastModifiedTime(), a.lastAccessTime(), null); }
        return to;
    }
    public static long copy(InputStream in, Path to, CopyOption... options) throws IOException {
        some(in);
        boolean replace = false;
        for (CopyOption o : options) { if (some(o) != StandardCopyOption.REPLACE_EXISTING) throw new UnsupportedOperationException(o + " not supported"); replace = true; }
        if (replace) deleteIfExists(to);
        try (OutputStream out = newOutputStream(to, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) { return pour(in, out); }
    }
    public static long copy(Path from, OutputStream out) throws IOException { some(out); try (InputStream in = newInputStream(from)) { return pour(in, out); } }
    public static Path move(Path from, Path to, CopyOption... options) throws IOException {
        boolean replace = false, atomic = false;
        for (CopyOption o : options) {
            if (o == StandardCopyOption.REPLACE_EXISTING) replace = true;
            else if (o == StandardCopyOption.ATOMIC_MOVE) atomic = true;
            else if (some(o) != LinkOption.NOFOLLOW_LINKS) throw new UnsupportedOperationException(o == StandardCopyOption.COPY_ATTRIBUTES ? "Unsupported option" : "Unsupported option: " + o);
        }
        if (!atomic) {
            Attributes a = Attributes.of(from), b = Attributes.find(to);
            if (b != null) {
                if (a.fileKey().equals(b.fileKey())) return to;
                if (!replace) throw new FileAlreadyExistsException(to.toString());
                delete(to);
            }
        }
        int e = azz.Files.rename(whole(from), whole(to));
        if (e == 18) {
            // The two are not on the same disk.
            if (atomic) throw new AtomicMoveNotSupportedException(from.toString(), to.toString(), azz.Net.error(e, false));
            if (isDirectory(from)) throw new DirectoryNotEmptyException(from.toString());
            copy(from, to, StandardCopyOption.COPY_ATTRIBUTES);
            delete(from);
        } else if (e != 0) throw AppPath.failed(e, from, to);
        return to;
    }

    // What there is

    private static boolean may(Path p, int how) { return azz.Files.access(whole(p), how) == 0; }
    public static boolean exists(Path p, LinkOption... options) { return may(p, 0); }
    public static boolean notExists(Path p, LinkOption... options) { return azz.Files.access(whole(p), 0) == 2; }
    public static boolean isReadable(Path p) { return may(p, 4); }
    public static boolean isWritable(Path p) { return may(p, 2); }
    public static boolean isExecutable(Path p) { return may(p, 1); }
    public static boolean isDirectory(Path p, LinkOption... options) { Attributes a = Attributes.find(p); return a != null && a.isDirectory(); }
    public static boolean isRegularFile(Path p, LinkOption... options) { Attributes a = Attributes.find(p); return a != null && a.isRegularFile(); }
    public static boolean isHidden(Path p) throws IOException { Path n = p.getFileName(); return n != null && n.toString().startsWith("."); }
    public static boolean isSameFile(Path a, Path b) throws IOException { return a.equals(b) || Attributes.of(a).fileKey().equals(Attributes.of(b).fileKey()); }
    public static long size(Path p) throws IOException { return Attributes.of(p).size(); }
    /** Where the first byte is that is not the same, or -1. */
    public static long mismatch(Path a, Path b) throws IOException {
        if (isSameFile(a, b)) return -1;
        byte[] x = new byte[65536], y = new byte[65536];
        try (InputStream i = newInputStream(a); InputStream j = newInputStream(b)) {
            for (long all = 0; ; ) {
                int n = i.readNBytes(x, 0, x.length), m = j.readNBytes(y, 0, y.length), k = Memory.mismatch(x, 0, y, 0, Math.min(n, m));
                if (k >= 0) return all + k;
                if (n != m) return all + Math.min(n, m);
                if (n < x.length) return -1;
                all += n;
            }
        }
    }
    public static String probeContentType(Path p) throws IOException { return java.net.URLConnection.guessContentTypeFromName(p.toString().toLowerCase(Locale.ROOT)); }
    public static FileStore getFileStore(Path p) throws IOException { Attributes.of(p); return new AppFileSystem.Store(whole(p)); }

    public static FileTime getLastModifiedTime(Path p, LinkOption... options) throws IOException { return Attributes.of(p).lastModifiedTime(); }
    public static Path setLastModifiedTime(Path p, FileTime t) throws IOException { new Attributes.View(p, "basic").setTimes(some(t), null, null); return p; }
    public static Set<PosixFilePermission> getPosixFilePermissions(Path p, LinkOption... options) throws IOException { return Attributes.of(p).permissions(); }
    public static Path setPosixFilePermissions(Path p, Set<PosixFilePermission> rights) throws IOException { new Attributes.View(p, "posix").setPermissions(rights); return p; }
    public static UserPrincipal getOwner(Path p, LinkOption... options) throws IOException { return Attributes.of(p).owner(); }
    public static Path setOwner(Path p, UserPrincipal owner) throws IOException { new Attributes.View(p, "owner").setOwner(owner); return p; }
    @SuppressWarnings("unchecked")
    public static <V extends FileAttributeView> V getFileAttributeView(Path p, Class<V> type, LinkOption... options) {
        String name = type == BasicFileAttributeView.class ? "basic" : type == PosixFileAttributeView.class ? "posix" : type == FileOwnerAttributeView.class ? "owner" : null;
        if (type == null) throw new NullPointerException();
        return name == null ? null : (V) new Attributes.View(p, name);
    }
    @SuppressWarnings("unchecked")
    public static <A extends BasicFileAttributes> A readAttributes(Path p, Class<A> type, LinkOption... options) throws IOException {
        if (some(type) != BasicFileAttributes.class && type != PosixFileAttributes.class) throw new UnsupportedOperationException();
        return (A) Attributes.of(p);
    }
    public static Map<String, Object> readAttributes(Path p, String names, LinkOption... options) throws IOException { return Attributes.named(p, names); }
    public static Object getAttribute(Path p, String name, LinkOption... options) throws IOException {
        if (name.indexOf('*') >= 0 || name.indexOf(',') >= 0) throw new IllegalArgumentException(name);
        return Attributes.named(p, name).values().iterator().next();
    }
    public static Path setAttribute(Path p, String name, Object value, LinkOption... options) throws IOException { Attributes.set(p, name, value); return p; }

    // Folders

    /** What is in a folder; read at once, since a list costs less than a folder kept open. */
    private static List<Path> inside(Path dir) throws IOException {
        String[] names;
        try { names = azz.Files.list(whole(dir)); } catch (ErrnoException e) {
            if (e.errno == 20) throw new NotDirectoryException(dir.toString());
            throw AppPath.failed(e.errno, dir, null);
        }
        List<Path> v = new ArrayList<>(names.length);
        for (String n : names) v.add(dir.resolve(n));
        return v;
    }
    public static DirectoryStream<Path> newDirectoryStream(Path dir) throws IOException { return newDirectoryStream(dir, p -> true); }
    public static DirectoryStream<Path> newDirectoryStream(Path dir, String glob) throws IOException {
        if (glob.equals("*")) return newDirectoryStream(dir);
        PathMatcher m = dir.getFileSystem().getPathMatcher("glob:" + glob);
        return newDirectoryStream(dir, p -> m.matches(p.getFileName()));
    }
    public static DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
        some(filter);
        return new Folder(inside(dir), filter);
    }
    private static final class Folder implements DirectoryStream<Path>, Iterator<Path> {
        private final Iterator<Path> all;
        private final DirectoryStream.Filter<? super Path> filter;
        private boolean closed, given;
        private Path next;
        Folder(List<Path> all, DirectoryStream.Filter<? super Path> filter) { this.all = all.iterator(); this.filter = filter; }
        @Override public synchronized Iterator<Path> iterator() {
            if (closed) throw new IllegalStateException("Directory stream is closed");
            if (given) throw new IllegalStateException("Iterator already obtained");
            given = true;
            return this;
        }
        @Override public synchronized boolean hasNext() {
            try { while (next == null && !closed && all.hasNext()) { Path p = all.next(); if (filter.accept(p)) next = p; } } catch (IOException e) { throw new DirectoryIteratorException(e); }
            return next != null;
        }
        @Override public synchronized Path next() { if (!hasNext()) throw new NoSuchElementException(); Path p = next; next = null; return p; }
        @Override public synchronized void close() { closed = true; }
    }

    public static Path walkFileTree(Path p, Set<FileVisitOption> options, int depth, FileVisitor<? super Path> v) throws IOException {
        if (depth < 0) throw new IllegalArgumentException("'maxDepth' is negative");
        some(options); some(v);
        visit(p, depth, v);
        return p;
    }
    public static Path walkFileTree(Path p, FileVisitor<? super Path> v) throws IOException { return walkFileTree(p, Collections.emptySet(), Integer.MAX_VALUE, v); }
    /** The stack of the app is not used for folders in folders: there may be more of them than fit. */
    private static void visit(Path start, int depth, FileVisitor<? super Path> v) throws IOException {
        ArrayList<Path> dirs = new ArrayList<>();
        ArrayList<Iterator<Path>> rest = new ArrayList<>();
        Path p = start;
        while (true) {
            FileVisitResult r = FileVisitResult.CONTINUE;
            boolean entered = false;
            if (p != null) {
                Attributes a = null;
                IOException e = null;
                try { a = Attributes.of(p); } catch (IOException x) { e = x; }
                if (a == null) r = v.visitFileFailed(p, e);
                else if (!a.isDirectory() || dirs.size() >= depth) r = v.visitFile(p, a);
                else {
                    List<Path> in = null;
                    try { in = inside(p); } catch (IOException x) { e = x; }
                    if (in == null) r = v.visitFileFailed(p, e);
                    else {
                        r = v.preVisitDirectory(p, a);
                        if (r == FileVisitResult.CONTINUE) { dirs.add(p); rest.add(in.iterator()); entered = true; }
                    }
                }
                if (some(r) == FileVisitResult.TERMINATE) return;
                if (dirs.isEmpty()) return;
            }
            // Leave all the folders that are finished, or whose rest is not wanted.
            while (true) {
                int top = dirs.size() - 1;
                if (r != FileVisitResult.SKIP_SIBLINGS || entered) { if (rest.get(top).hasNext()) { p = rest.get(top).next(); break; } }
                entered = false;
                rest.remove(top);
                r = some(v.postVisitDirectory(dirs.remove(top), null));
                if (r == FileVisitResult.TERMINATE || dirs.isEmpty()) return;
            }
        }
    }
    /** Everything at once: the streams of this machine are lists anyway. */
    private static List<Path> all(Path start, int depth) throws IOException {
        List<Path> v = new ArrayList<>();
        visit(start, depth, new FileVisitor<Path>() {
            @Override public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) { v.add(p); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) { v.add(p); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult visitFileFailed(Path p, IOException e) throws IOException { if (p == start) throw e; throw new UncheckedIOException(e); }
            @Override public FileVisitResult postVisitDirectory(Path p, IOException e) { return FileVisitResult.CONTINUE; }
        });
        return v;
    }
    public static Stream<Path> list(Path dir) throws IOException { return inside(dir).stream(); }
    public static Stream<Path> walk(Path start, int depth, FileVisitOption... options) throws IOException {
        if (depth < 0) throw new IllegalArgumentException("'maxDepth' is negative");
        return all(start, depth).stream();
    }
    public static Stream<Path> walk(Path start, FileVisitOption... options) throws IOException { return walk(start, Integer.MAX_VALUE, options); }
    public static Stream<Path> find(Path start, int depth, BiPredicate<Path, BasicFileAttributes> wanted, FileVisitOption... options) throws IOException {
        if (depth < 0) throw new IllegalArgumentException("'maxDepth' is negative");
        List<Path> v = new ArrayList<>();
        for (Path p : all(start, depth)) { Attributes a = Attributes.find(p); if (a != null && wanted.test(p, a)) v.add(p); }
        return v.stream();
    }
    public static Stream<String> lines(Path p, Charset c) throws IOException { try { return readAllLines(p, c).stream(); } catch (CharacterCodingException e) { throw new UncheckedIOException(e); } }
    public static Stream<String> lines(Path p) throws IOException { return lines(p, StandardCharsets.UTF_8); }
}
