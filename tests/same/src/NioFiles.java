package same;

import java.io.*;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** Paths, and what java.nio.file.Files does with them. */
class NioFiles {
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (IndexOutOfBoundsException t) { return "out of bounds"; } catch (Throwable t) { return t.getClass().getName(); } }
    static byte[] some(int n) { byte[] b = new byte[n]; for (int i = 0; i < n; i++) b[i] = (byte) (i * 7 + (i >> 8)); return b; }
    static void remove(File f) { File[] in = f.listFiles(); if (in != null) for (File x : in) remove(x); f.delete(); }

    static void run(Out o) throws Exception {
        paths(o); patterns(o); times(o);
        Path d = Files.createTempDirectory("same");
        try { content(o, d.resolve("content")); things(o, d.resolve("things")); folders(o, d.resolve("folders")); attributes(o, d.resolve("attributes")); wrong(o, d.resolve("wrong")); } finally { remove(d.toFile()); }
    }

    static void paths(Out o) throws Exception {
        for (String s : new String[] {"", "/", "//", "a", "a/", "/a", "a//b", "//a///b//", "a/b/c.txt", ".", "..", "./a", "a/../b", "/a/./b", "/../a", "../../a/..", " ", "/.."}) {
            Path p = Paths.get(s);
            List<String> names = new ArrayList<>(); for (Path n : p) names.add(n.toString());
            o.p("'" + s + "'", p + "|" + p.getFileName() + "|" + p.getParent() + "|" + p.getRoot() + "|" + p.isAbsolute() + "|" + p.getNameCount() + "|" + names + "|" + p.normalize() + "|" + kind(() -> p.getName(0)) + "|" + kind(() -> p.getName(1)) + "|" + kind(() -> p.subpath(0, 1)) + "|" + kind(() -> p.subpath(1, 3)) + "|" + (p.hashCode() == Paths.get(s).hashCode()));
        }
        String[] all = {"", "/", "a", "/a", "a/b", "/a/b", "..", "../a", "a/b/c", "/a/bc", "b", "."};
        for (String s : all) {
            Path p = Paths.get(s);
            StringBuilder r = new StringBuilder();
            for (String t : all) { Path q = Paths.get(t); r.append(p.resolve(q)).append('|').append(p.resolveSibling(q)).append('|').append(kind(() -> p.relativize(q))).append('|').append(p.startsWith(q)).append(p.endsWith(q)).append(Integer.signum(p.compareTo(q))).append(p.equals(q)).append(' '); }
            o.p("with '" + s + "'", r);
        }
        o.p("parts", Paths.get("a", "b", "", "c/d") + " " + Paths.get("", "a") + " " + Paths.get("/", "a") + " " + Paths.get("", "", "") + "| " + Paths.get("a", "/b") + " " + Path.of("x", "y"));
        o.t("zero", () -> Paths.get("a\0b"));
        o.p("null", kind(() -> Paths.get((String) null)) + " " + kind(() -> Paths.get("a").resolve((Path) null)) + " " + kind(() -> Paths.get("a").resolve((String) null)));
        o.p("whole", Paths.get("/a/../b").toAbsolutePath() + " " + Paths.get("a").toAbsolutePath().isAbsolute() + " " + Paths.get("/a//b/").toFile());
        o.p("equal", Paths.get("a").equals(new File("a")) + " " + Paths.get("a").equals(null) + " " + new TreeSet<>(Arrays.asList(Paths.get("b"), Paths.get("a"), Paths.get("a/b"))));
        o.p("system", Paths.get("a").getFileSystem().getSeparator() + FileSystems.getDefault().isOpen() + FileSystems.getDefault().isReadOnly() + FileSystems.getDefault().getRootDirectories().iterator().next() + " " + (Paths.get("a").getFileSystem() == FileSystems.getDefault()) + " " + kind(() -> { FileSystems.getDefault().close(); return "?"; }) + " " + FileSystems.getDefault().supportedFileAttributeViews().containsAll(Arrays.asList("basic", "posix", "owner", "unix")));
        o.p("in a map", new HashSet<>(Arrays.asList(Paths.get("a"), Paths.get("a/"), Paths.get("b"))).size());
    }

    static void uris(Out o, Path d) throws Exception {
        for (String s : new String[] {"file:/a/b", "file:/a/b/", "file:///x%20y", "file:/", "a/b", "http://a/b", "file:a", "file:/a?q", "file:/a#f"}) o.p("uri " + s, kind(() -> Paths.get(new URI(s))));
        o.p("to uri", Paths.get("/nowhere/a b").toUri() + " " + Paths.get("/nowhere/\u00e9").toUri().getPath() + " " + d.toUri().toString().endsWith("/uris/") + " " + Paths.get(d.toUri()).equals(d));
    }

    static void patterns(Out o) {
        String[] p = {"*.java", "*.*", "*.{java,class}", "foo.?", "/home/*/*", "/home/**", "**/*.txt", "[a-c]*", "[!a-c]*", "[^a]b", "a\\*b", "{a*,b}", "*", "?", "", "a.b", "x[*?]y", "{,a}b", "[]", "{a", "a{b,{c}}", "[a", "a\\", "a]b", "(a|b)+", "a}b", "$^", "[a/b]"};
        String[] n = {"A.java", "A.class", "foo.x", "foo.xy", "/home/a/b", "/home/a", "/home/a/b/c", "x/y.txt", "y.txt", "abc", "dbc", "b", "^b", "a*b", "aXb", "a", "", "a.b", "axb", "x*y", "xay", "ab", "a]b", "(a|b)+", "a}b", "$^"};
        for (String x : p) {
            StringBuilder s = new StringBuilder();
            for (String y : n) s.append(kind(() -> FileSystems.getDefault().getPathMatcher("glob:" + x).matches(Paths.get(y)) ? "1" : "0"));
            o.p("glob " + x, s.length() > 40 ? s.substring(0, 40) : s);
        }
        o.p("other", FileSystems.getDefault().getPathMatcher("regex:a+").matches(Paths.get("aaa")) + " " + FileSystems.getDefault().getPathMatcher("GLOB:a*").matches(Paths.get("aaa")) + " " + kind(() -> FileSystems.getDefault().getPathMatcher("a*")) + " " + kind(() -> FileSystems.getDefault().getPathMatcher("x:a*")));
    }

    static void times(Out o) {
        for (long ms : new long[] {0, 1, -1, 1500, 1234567890123L, -62135596800000L, 999, 1000, 60000})
            o.p("time " + ms, FileTime.fromMillis(ms) + " " + FileTime.fromMillis(ms).toMillis() + " " + FileTime.fromMillis(ms).to(TimeUnit.SECONDS) + " " + FileTime.fromMillis(ms).to(TimeUnit.NANOSECONDS) + " " + FileTime.fromMillis(ms).to(TimeUnit.DAYS) + " " + FileTime.fromMillis(ms).equals(FileTime.from(ms * 1000, TimeUnit.MICROSECONDS)));
        o.p("units", FileTime.from(1, TimeUnit.DAYS) + " " + FileTime.from(123456789, TimeUnit.NANOSECONDS) + " " + FileTime.from(123456000, TimeUnit.NANOSECONDS) + " " + FileTime.from(5, TimeUnit.SECONDS).compareTo(FileTime.from(4999, TimeUnit.MILLISECONDS)) + " " + FileTime.fromMillis(5).equals("x") + " " + (FileTime.from(1, TimeUnit.HOURS).hashCode() == FileTime.from(3600, TimeUnit.SECONDS).hashCode()));
        o.p("far", FileTime.from(Long.MAX_VALUE, TimeUnit.DAYS).toMillis() + " " + FileTime.from(Long.MIN_VALUE, TimeUnit.DAYS).toMillis() + " " + FileTime.from(Long.MAX_VALUE, TimeUnit.SECONDS).to(TimeUnit.NANOSECONDS));
    }

    static void content(Out o, Path d) throws Exception {
        Files.createDirectory(d);
        Path a = d.resolve("a");
        o.p("write", Files.write(a, some(5)) == a);
        o.p("read", Arrays.toString(Files.readAllBytes(a)) + Files.size(a));
        Files.write(a, some(2), StandardOpenOption.APPEND);
        Files.write(a, new byte[] {99}, StandardOpenOption.WRITE);
        o.p("more", Files.readAllBytes(a));
        o.p("options", kind(() -> Files.write(d.resolve("no"), some(1), StandardOpenOption.WRITE)) + " " + kind(() -> Files.write(a, some(1), StandardOpenOption.CREATE_NEW)) + " " + kind(() -> Files.write(d.resolve("no/no"), some(1))) + " " + kind(() -> Files.write(a, some(1), StandardOpenOption.READ)) + " " + kind(() -> Files.newInputStream(a, StandardOpenOption.WRITE)) + " " + kind(() -> Files.newInputStream(d.resolve("no"))) + " " + kind(() -> Files.readAllBytes(d.resolve("no"))) + " " + Files.exists(d.resolve("no")));
        Files.write(a, "x\ny\r\nz\rlast".getBytes("UTF-8"));
        o.p("lines", Files.readAllLines(a) + " " + Files.readAllLines(a, StandardCharsets.ISO_8859_1).size() + " " + Files.lines(a).map(String::toUpperCase).collect(Collectors.toList()));
        Files.write(a, Arrays.asList("one", "tw\u00f6"));
        o.p("written lines", new String(Files.readAllBytes(a), "UTF-8"));
        try (InputStream i = Files.newInputStream(a)) { o.p("stream", i.available() + " " + (char) i.read() + " " + i.skip(2) + " " + i.read() + " " + i.markSupported() + " " + i.readAllBytes().length + " " + i.read()); }
        try (OutputStream w = Files.newOutputStream(a)) { w.write('a'); w.write("bcd".getBytes(), 1, 2); }
        try (OutputStream w = Files.newOutputStream(a, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) { w.write('e'); }
        try (BufferedReader r = Files.newBufferedReader(a)) { o.p("reader", r.readLine() + r.readLine()); }
        try (SeekableByteChannel c = Files.newByteChannel(a, StandardOpenOption.READ, StandardOpenOption.WRITE)) { ByteBuffer b = ByteBuffer.allocate(2); o.p("channel", c.size() + " " + c.position(1).read(b) + " " + b.get(0) + " " + c.position() + " " + c.truncate(1).size()); }
        try (BufferedWriter w = Files.newBufferedWriter(a)) { w.write("\u4e2d\n"); w.newLine(); }
        o.p("writer", Files.readAllBytes(a));
        Files.writeString(a, "gr\u00fc\u00dfe");
        o.p("text", Files.readString(a) + " " + Files.size(a) + " " + Files.readString(a, StandardCharsets.ISO_8859_1).length() + " " + Files.writeString(a, "+", StandardOpenOption.APPEND).equals(a) + " " + Files.readString(a));
        Files.write(a, new byte[] {65, (byte) 0xff, 66});
        o.p("not text", kind(() -> Files.readString(a)) + " " + kind(() -> Files.readAllLines(a)) + " " + Files.readString(a, StandardCharsets.ISO_8859_1).length());
        o.p("null", kind(() -> Files.write(a, (byte[]) null)) + " " + kind(() -> Files.readAllBytes(null)));
    }

    static void things(Out o, Path d) throws Exception {
        Files.createDirectory(d);
        Path a = d.resolve("a"), b = d.resolve("b"), sub = d.resolve("sub"), no = d.resolve("no");
        o.p("nothing", Files.exists(a) + " " + Files.notExists(a) + " " + Files.isDirectory(a) + Files.isRegularFile(a) + Files.isReadable(a) + Files.isWritable(a) + Files.isExecutable(a) + Files.isSymbolicLink(a) + " " + kind(() -> Files.size(a)) + " " + kind(() -> { Files.delete(a); return "?"; }) + " " + Files.deleteIfExists(a) + " " + kind(() -> Files.getLastModifiedTime(a)));
        o.p("made", Files.createFile(a).equals(a) + " " + kind(() -> Files.createFile(a)) + " " + Files.exists(a) + Files.notExists(a) + Files.isRegularFile(a) + Files.isDirectory(a) + Files.isReadable(a) + Files.isWritable(a) + Files.isExecutable(a) + " " + Files.size(a));
        o.p("folder", Files.createDirectory(sub).equals(sub) + " " + kind(() -> Files.createDirectory(sub)) + " " + kind(() -> Files.createDirectory(no.resolve("x"))) + " " + kind(() -> Files.createDirectory(a)) + " " + Files.isDirectory(sub));
        o.p("folders", Files.createDirectories(d.resolve("x/y/z")).equals(d.resolve("x/y/z")) + " " + Files.isDirectory(d.resolve("x/y/z")) + " " + kind(() -> Files.createDirectories(d.resolve("x/y/z")).equals(d.resolve("x/y/z"))) + " " + kind(() -> Files.createDirectories(a)) + " " + kind(() -> Files.createDirectories(a.resolve("z"))));
        Files.write(a, some(10));
        o.p("copy", Files.copy(a, b).equals(b) + " " + Files.size(b) + " " + kind(() -> Files.copy(a, b)) + " " + Files.copy(a, b, StandardCopyOption.REPLACE_EXISTING).equals(b) + " " + kind(() -> Files.copy(no, b)) + " " + kind(() -> Files.copy(a, no.resolve("x"))) + " " + kind(() -> Files.copy(a, a).equals(a)) + " " + Files.size(a) + " " + kind(() -> Files.copy(a, b, StandardCopyOption.ATOMIC_MOVE)) + " " + kind(() -> Files.copy(a, sub)) + " " + Files.exists(no));
        Files.write(sub.resolve("in"), some(3));
        o.p("copy a folder", Files.copy(sub, d.resolve("sub2")).equals(d.resolve("sub2")) + " " + Files.isDirectory(d.resolve("sub2")) + " " + Files.exists(d.resolve("sub2/in")) + " " + kind(() -> Files.copy(a, sub, StandardCopyOption.REPLACE_EXISTING)) + " " + kind(() -> Files.copy(a, d.resolve("sub2"), StandardCopyOption.REPLACE_EXISTING).equals(d.resolve("sub2"))) + " " + Files.size(d.resolve("sub2")));
        Files.setLastModifiedTime(a, FileTime.fromMillis(1234567890000L));
        Files.copy(a, b, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        o.p("with the time", Files.getLastModifiedTime(b) + " " + b.toFile().lastModified());
        o.p("streams", Files.copy(new ByteArrayInputStream(some(9)), d.resolve("c")) + " " + kind(() -> Files.copy(new ByteArrayInputStream(some(9)), d.resolve("c"))) + " " + Files.copy(new ByteArrayInputStream(some(4)), d.resolve("c"), StandardCopyOption.REPLACE_EXISTING) + " " + Files.size(d.resolve("c")));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        o.p("to a stream", Files.copy(a, out) + Arrays.toString(out.toByteArray()));
        o.p("move", Files.move(a, no).equals(no) + " " + Files.exists(a) + " " + Files.size(no) + " " + kind(() -> Files.move(no, b)) + " " + Files.move(no, b, StandardCopyOption.REPLACE_EXISTING).equals(b) + " " + kind(() -> Files.move(no, b)) + " " + kind(() -> Files.move(b, no.resolve("x"))) + " " + Files.move(b, a, StandardCopyOption.ATOMIC_MOVE).equals(a) + " " + Files.move(a, a).equals(a) + " " + Files.size(a) + " " + kind(() -> Files.move(a, sub, StandardCopyOption.REPLACE_EXISTING)) + " " + Files.move(sub, d.resolve("moved")).equals(d.resolve("moved")) + " " + Files.size(d.resolve("moved/in")) + " " + kind(() -> Files.move(d.resolve("moved"), d.resolve("moved/x"))) + " " + kind(() -> Files.move(a, b, StandardCopyOption.COPY_ATTRIBUTES)));
        o.p("delete", kind(() -> { Files.delete(d.resolve("moved")); return "?"; }) + " " + Files.deleteIfExists(d.resolve("moved/in")) + " " + Files.deleteIfExists(d.resolve("moved")) + " " + Files.exists(d.resolve("moved")) + " " + kind(() -> Files.deleteIfExists(d.resolve("x"))));
        o.p("same", Files.isSameFile(a, d.resolve("./x/../a")) + " " + Files.isSameFile(a, d.resolve("c")) + " " + Files.isSameFile(no, no) + " " + kind(() -> Files.isSameFile(a, no)) + " " + Files.isHidden(d.resolve(".x")) + Files.isHidden(a));
        Path t = Files.createTempFile(d, "pre", ".suf"), u = Files.createTempFile(null, null), v = Files.createTempDirectory(d, "dir"), w = Files.createTempDirectory(null);
        o.p("temporary", t.getFileName().toString().startsWith("pre") + " " + t.toString().endsWith(".suf") + t.getParent().equals(d) + Files.size(t) + " " + u.toString().endsWith(".tmp") + Files.exists(u) + " " + Files.isDirectory(v) + v.getFileName().toString().startsWith("dir") + " " + Files.isDirectory(w) + " " + kind(() -> Files.createTempFile(d, "../x", "y")) + " " + kind(() -> Files.createTempFile(no, "x", "y")));
        Files.delete(u); Files.delete(w);
        o.p("real path", d.resolve("./x/../a").toRealPath().equals(a.toRealPath()) + " " + kind(() -> no.toRealPath()));
        o.p("store", (Files.getFileStore(a).getTotalSpace() > 0) + " " + (Files.getFileStore(a).getUsableSpace() > 0) + " " + (Files.getFileStore(a).getUnallocatedSpace() > 0) + " " + kind(() -> Files.getFileStore(no)) + " " + Files.getFileStore(a).supportsFileAttributeView("posix") + Files.getFileStore(a).supportsFileAttributeView(PosixFileAttributeView.class));
    }

    static List<String> names(Iterable<Path> v) { List<String> l = new ArrayList<>(); for (Path p : v) l.add(p.getFileName().toString()); Collections.sort(l); return l; }
    static void folders(Out o, Path d) throws Exception {
        Files.createDirectories(d.resolve("a/b/c")); Files.createDirectories(d.resolve("e"));
        for (String s : new String[] {"1.txt", "2.dat", "a/3.txt", "a/b/4.txt", "a/b/c/5.dat"}) Files.write(d.resolve(s), some(s.length()));
        try (DirectoryStream<Path> s = Files.newDirectoryStream(d)) { o.p("stream", names(s)); }
        try (DirectoryStream<Path> s = Files.newDirectoryStream(d, "*.{txt,dat}")) { o.p("glob", names(s)); }
        try (DirectoryStream<Path> s = Files.newDirectoryStream(d, p -> Files.isDirectory(p))) { o.p("filter", names(s)); }
        DirectoryStream<Path> s = Files.newDirectoryStream(d);
        Iterator<Path> i = s.iterator();
        o.p("once", kind(() -> s.iterator()) + " " + i.next().getParent().equals(d) + " " + kind(() -> { i.remove(); return "?"; }));
        s.close();
        o.p("closed", kind(() -> s.iterator()) + " " + kind(() -> { while (true) i.next(); }));
        o.p("not a folder", kind(() -> Files.newDirectoryStream(d.resolve("1.txt"))) + " " + kind(() -> Files.newDirectoryStream(d.resolve("no"))) + " " + kind(() -> Files.list(d.resolve("1.txt"))));
        o.p("filter fails", kind(() -> names(Files.newDirectoryStream(d, p -> { throw new IOException("no"); }))));
        o.p("list", Files.list(d).map(p -> p.getFileName().toString()).sorted().collect(Collectors.toList()) + " " + Files.list(d.resolve("e")).count());
        o.p("walk", Files.walk(d).map(p -> d.relativize(p).toString()).sorted().collect(Collectors.toList()) + " " + Files.walk(d, 1).count() + " " + Files.walk(d, 0).count() + " " + Files.walk(d.resolve("1.txt")).count() + " " + kind(() -> Files.walk(d, -1)) + " " + kind(() -> Files.walk(d.resolve("no"))));
        o.p("order", Files.walk(d.resolve("a/b")).map(p -> d.relativize(p).toString()).collect(Collectors.toList()).indexOf("a/b"));
        o.p("find", Files.find(d, 9, (p, a) -> a.isRegularFile() && p.toString().endsWith(".dat")).map(p -> d.relativize(p).toString()).sorted().collect(Collectors.toList()));
        for (String stop : new String[] {"", "a/b", "a/b/4.txt", "1.txt"}) for (FileVisitResult r : FileVisitResult.values()) {
            // The order within a folder is that of the disk, so only what does not depend on it.
            Set<String> seen = new TreeSet<>();
            int[] n = {0, 0};
            Files.walkFileTree(d.resolve("a"), new SimpleFileVisitor<Path>() {
                FileVisitResult say(String what, Path p) { String x = d.relativize(p).toString(); if (r == FileVisitResult.CONTINUE || x.startsWith(stop)) seen.add(what + x); return x.equals(stop) && what.equals("+") ? r : FileVisitResult.CONTINUE; }
                @Override public FileVisitResult preVisitDirectory(Path p, BasicFileAttributes a) { n[0]++; return say("+", p); }
                @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) { return say("+", p); }
                @Override public FileVisitResult postVisitDirectory(Path p, IOException e) { n[1]++; return say("-", p); }
            });
            o.p("tree " + stop + " " + r, r == FileVisitResult.CONTINUE ? seen + " " + n[0] + " " + n[1] : stop.equals("a/b") ? seen + " " + (n[0] - n[1]) : "");
        }
        StringBuilder t = new StringBuilder();
        Files.walkFileTree(d, Collections.emptySet(), 1, new SimpleFileVisitor<Path>() { @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) { t.append(a.isDirectory() ? "D" : "F"); return FileVisitResult.CONTINUE; } });
        char[] c = t.toString().toCharArray(); Arrays.sort(c);
        o.p("one level", new String(c));
        o.p("failed", kind(() -> Files.walkFileTree(d.resolve("no"), new SimpleFileVisitor<Path>() { })) + " " + Files.walkFileTree(d.resolve("no"), new SimpleFileVisitor<Path>() { @Override public FileVisitResult visitFileFailed(Path p, IOException e) { return FileVisitResult.CONTINUE; } }).equals(d.resolve("no")) + " " + kind(() -> Files.walkFileTree(d, new SimpleFileVisitor<Path>() { @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) { return null; } })));
        Files.walkFileTree(d, new SimpleFileVisitor<Path>() {
            @Override public FileVisitResult visitFile(Path p, BasicFileAttributes a) throws IOException { Files.delete(p); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path p, IOException e) throws IOException { Files.delete(p); return FileVisitResult.CONTINUE; }
        });
        o.p("all deleted", Files.exists(d));
    }

    static void attributes(Out o, Path d) throws Exception {
        Files.createDirectories(d);
        Path a = d.resolve("a");
        Files.write(a, some(7));
        BasicFileAttributes f = Files.readAttributes(a, BasicFileAttributes.class), g = Files.readAttributes(d, BasicFileAttributes.class);
        o.p("basic", f.size() + " " + f.isRegularFile() + f.isDirectory() + f.isSymbolicLink() + f.isOther() + " " + g.isRegularFile() + g.isDirectory() + " " + (Math.abs(f.lastModifiedTime().toMillis() - System.currentTimeMillis()) < 60000) + " " + (f.fileKey() != null) + f.fileKey().equals(Files.readAttributes(a, BasicFileAttributes.class).fileKey()) + f.fileKey().equals(g.fileKey()));
        Files.setLastModifiedTime(a, FileTime.from(1600000000123456L, TimeUnit.MICROSECONDS));
        o.p("time", Files.getLastModifiedTime(a) + " " + f.lastModifiedTime().equals(Files.getLastModifiedTime(a)) + " " + Files.getAttribute(a, "lastModifiedTime") + " " + a.toFile().lastModified());
        Files.setAttribute(a, "basic:lastAccessTime", FileTime.fromMillis(5000));
        o.p("used", Files.readAttributes(a, BasicFileAttributes.class).lastAccessTime() + " " + Files.getLastModifiedTime(a));
        Files.getFileAttributeView(a, BasicFileAttributeView.class).setTimes(FileTime.fromMillis(-86400000), null, null);
        o.p("before 1970", Files.getLastModifiedTime(a) + " " + a.toFile().lastModified());
        Map<String, Object> m = Files.readAttributes(a, "*");
        o.p("map", new TreeSet<>(m.keySet()) + " " + m.get("size") + " " + m.get("isDirectory"));
        o.p("some", new TreeMap<>(Files.readAttributes(a, "size,isRegularFile")) + " " + Files.getAttribute(a, "size") + " " + kind(() -> Files.getAttribute(a, "nothing")) + " " + kind(() -> Files.getAttribute(a, "x:size")) + " " + kind(() -> Files.readAttributes(a, "size,y")) + " " + new TreeSet<>(Files.readAttributes(a, "posix:permissions,size").keySet()));
        Files.setPosixFilePermissions(a, PosixFilePermissions.fromString("rw-r-x--x"));
        o.p("rights", PosixFilePermissions.toString(Files.getPosixFilePermissions(a)) + " " + PosixFilePermissions.toString(Files.readAttributes(a, PosixFileAttributes.class).permissions()) + " " + Files.isExecutable(a) + " " + kind(() -> PosixFilePermissions.fromString("rwx")) + " " + kind(() -> PosixFilePermissions.fromString("rwxrwxrwz")) + " " + new TreeSet<>(PosixFilePermissions.fromString("r---w---x")));
        Path b = Files.createFile(d.resolve("b"), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        o.p("made with", PosixFilePermissions.toString(Files.getPosixFilePermissions(b)) + " " + Files.getOwner(b).equals(Files.getOwner(a)) + " " + Files.setOwner(b, Files.getOwner(b)).equals(b) + " " + Files.getFileAttributeView(b, PosixFileAttributeView.class).name() + Files.getFileAttributeView(b, FileOwnerAttributeView.class).name());
        o.p("unknown view", Files.getFileAttributeView(b, DosFileAttributeView.class) + " " + kind(() -> Files.readAttributes(d.resolve("no"), BasicFileAttributes.class)));
    }

    static void wrong(Out o, Path d) throws Exception {
        Files.createDirectory(d);
        Path a = d.resolve("a"), no = d.resolve("no");
        String at = d.toString();
        for (Out.Part p : new Out.Part[] {() -> Files.size(no), () -> Files.createDirectory(d), () -> Files.newInputStream(no), () -> Files.copy(no, a), () -> { Files.delete(no); return 1; }}) try { p.get(); } catch (FileSystemException e) { o.p("wrong", e.getClass().getName() + " " + e.getMessage().replace(at, "") + " " + e.getFile().replace(at, "") + " " + e.getOtherFile() + " " + e.getReason()); }
        FileSystemException e = new FileSystemException("a", "b", "c");
        o.p("text", e.getMessage() + " " + new FileSystemException("a").getMessage() + " " + new FileSystemException(null, "b", null).getMessage() + " " + new FileSystemException(null, null, "c").getMessage() + " " + new FileSystemException("a", null, "c") + " " + new NoSuchFileException("x") + " " + new DirectoryNotEmptyException("y") + " " + new NotDirectoryException("y") + " " + new AccessDeniedException("z", "u", null) + " " + new InvalidPathException("abc", "why", 1).getMessage() + " " + new InvalidPathException("abc", "why").getMessage() + " " + new AtomicMoveNotSupportedException("a", "b", "c").getMessage() + " " + (new NoSuchFileException("x") instanceof IOException));
        uris(o, Files.createDirectory(d.resolve("uris")));
    }
}
