package java.io;

import android.system.ErrnoException;
import azz.Fd;
import azz.Files;
import azz.Net;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.ArrayList;

/** The name of a file or a folder, which may be there or not. */
public class File implements Serializable, Comparable<File> {
    public static final char separatorChar = '/', pathSeparatorChar = ':';
    public static final String separator = "/", pathSeparator = ":";
    // The machine knows this name: it makes Files itself.
    private final String path;

    public File(String path) { this.path = clean(path); }
    public File(String dir, String name) { path = dir == null || dir.isEmpty() ? clean(name) : join(dir, name); }
    public File(File dir, String name) { path = dir == null ? clean(name) : join(dir.path, name); }
    public File(URI uri) {
        if (!uri.isAbsolute()) throw new IllegalArgumentException("URI is not absolute");
        if (uri.isOpaque()) throw new IllegalArgumentException("URI is not hierarchical");
        if (!"file".equalsIgnoreCase(uri.getScheme())) throw new IllegalArgumentException("URI scheme is not \"file\"");
        if (uri.getRawAuthority() != null) throw new IllegalArgumentException("URI has an authority component");
        if (uri.getRawFragment() != null) throw new IllegalArgumentException("URI has a fragment component");
        if (uri.getRawQuery() != null) throw new IllegalArgumentException("URI has a query component");
        if (uri.getPath().isEmpty()) throw new IllegalArgumentException("URI path component is empty");
        path = clean(uri.getPath());
    }
    private static String clean(String p) {
        while (p.contains("//")) p = p.replace("//", "/");
        return p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }
    private static String join(String dir, String name) { if (name == null) throw new NullPointerException(); return clean(dir + "/" + name); }

    public String getPath() { return path; }
    @Override public String toString() { return path; }
    public String getName() { return path.substring(path.lastIndexOf('/') + 1); }
    public String getParent() {
        int i = path.lastIndexOf('/');
        return i > 0 ? path.substring(0, i) : i == 0 && path.length() > 1 ? "/" : null;
    }
    public File getParentFile() { String p = getParent(); return p == null ? null : new File(p); }
    public boolean isAbsolute() { return path.startsWith("/"); }
    /** An app starts in the folder "/". */
    public String getAbsolutePath() { return isAbsolute() ? path : "/" + path; }
    public File getAbsoluteFile() { return new File(getAbsolutePath()); }
    public String getCanonicalPath() throws IOException { if (broken()) throw new IOException("Invalid file path"); return Files.canonical(getAbsolutePath()); }
    public File getCanonicalFile() throws IOException { return new File(getCanonicalPath()); }
    public Path toPath() { return FileSystems.getDefault().getPath(path); }
    private String slashed() { String p = getAbsolutePath(); return p.endsWith("/") || !isDirectory() ? p : p + "/"; }
    public URI toURI() { try { return new URI("file", null, slashed(), null); } catch (URISyntaxException e) { throw new Error(e); } }
    @Deprecated public URL toURL() throws MalformedURLException { if (broken()) throw new MalformedURLException("Invalid file path"); return new URL("file", "", slashed()); }

    /** No file has such a name. */
    private boolean broken() { return path.indexOf('\0') >= 0; }
    FileDescriptor open(int how) throws FileNotFoundException {
        if (broken()) throw new FileNotFoundException("Invalid file path");
        try { return Files.open(getAbsolutePath(), how); } catch (ErrnoException e) {
            FileNotFoundException x = new FileNotFoundException(path + ": " + e.getMessage());
            x.initCause(e);
            throw x;
        }
    }

    private long[] look() { long[] a = new long[10]; return Files.stat(getAbsolutePath(), a) == 0 && !path.isEmpty() ? a : null; }
    private boolean is(int kind) { long[] a = look(); return a != null && (a[0] & 0170000) == kind; }
    private boolean may(int how) { return !path.isEmpty() && Files.access(getAbsolutePath(), how) == 0; }
    public boolean exists() { return may(0); }
    public boolean canRead() { return may(4); }
    public boolean canWrite() { return may(2); }
    public boolean canExecute() { return may(1); }
    public boolean isFile() { return is(0100000); }
    public boolean isDirectory() { return is(0040000); }
    public boolean isHidden() { return getName().startsWith("."); }
    public long length() { long[] a = look(); return a == null ? 0 : a[1]; }
    public long lastModified() { long[] a = look(); return a == null ? 0 : Math.floorDiv(a[2], 1000000L); }

    public boolean createNewFile() throws IOException {
        if (broken()) throw new IOException("Invalid file path");
        if (path.isEmpty()) throw new IOException(Net.error(2, false));
        try { Fd.close(Files.open(getAbsolutePath(), Files.WRITE | Files.NEW)); return true; } catch (ErrnoException e) {
            if (e.errno == 17) return false;
            throw new IOException(Net.error(e.errno, false));
        }
    }
    public static File createTempFile(String prefix, String suffix) throws IOException { return createTempFile(prefix, suffix, null); }
    public static File createTempFile(String prefix, String suffix, File dir) throws IOException {
        if (prefix.length() < 3) throw new IllegalArgumentException("Prefix string \"" + prefix + "\" too short: length must be at least 3");
        if (dir == null) dir = new File(System.getProperty("java.io.tmpdir", "/"));
        // Only the last part of a name counts, so that it stays in the folder.
        prefix = new File(prefix).getName();
        while (true) {
            String name = prefix + (long) (Math.random() * (1L << 62)) + (suffix == null ? ".tmp" : suffix);
            File f = new File(dir, name);
            if (!f.getName().equals(name)) throw new IOException("Unable to create temporary file, " + f);
            if (f.createNewFile()) return f;
        }
    }
    public boolean delete() { return !path.isEmpty() && Files.remove(getAbsolutePath()) == 0; }
    /** Android ends apps without telling them, so that this does not happen there either. */
    public void deleteOnExit() { }
    public boolean mkdir() { return !path.isEmpty() && Files.mkdir(getAbsolutePath()) == 0; }
    public boolean mkdirs() {
        if (exists()) return false;
        if (mkdir()) return true;
        File f;
        try { f = getCanonicalFile(); } catch (IOException e) { return false; }
        File up = f.getParentFile();
        return up != null && (up.mkdirs() || up.exists()) && f.mkdir();
    }
    public boolean renameTo(File to) { return !path.isEmpty() && !to.path.isEmpty() && Files.rename(getAbsolutePath(), to.getAbsolutePath()) == 0; }

    public String[] list() { try { return path.isEmpty() ? null : Files.list(getAbsolutePath()); } catch (ErrnoException e) { return null; } }
    public String[] list(FilenameFilter filter) {
        String[] all = list();
        if (all == null || filter == null) return all;
        ArrayList<String> some = new ArrayList<>();
        for (String n : all) if (filter.accept(this, n)) some.add(n);
        return some.toArray(new String[0]);
    }
    private File[] files(String[] names) {
        if (names == null) return null;
        File[] f = new File[names.length];
        for (int i = 0; i < f.length; i++) f[i] = new File(this, names[i]);
        return f;
    }
    public File[] listFiles() { return files(list()); }
    public File[] listFiles(FilenameFilter filter) { return files(list(filter)); }
    public File[] listFiles(FileFilter filter) {
        File[] all = listFiles();
        if (all == null || filter == null) return all;
        ArrayList<File> some = new ArrayList<>();
        for (File f : all) if (filter.accept(f)) some.add(f);
        return some.toArray(new File[0]);
    }
    public static File[] listRoots() { return new File[] { new File("/") }; }

    public boolean setLastModified(long time) {
        if (time < 0) throw new IllegalArgumentException("Negative time");
        return !path.isEmpty() && Files.touch(getAbsolutePath(), Long.MIN_VALUE, time * 1000000) == 0;
    }
    private boolean allow(int bits, boolean yes, boolean ownerOnly) {
        if (ownerOnly) bits &= 0700;
        long[] a = look();
        return a != null && Files.chmod(getAbsolutePath(), (int) (yes ? a[0] | bits : a[0] & ~bits)) == 0;
    }
    public boolean setReadOnly() { return allow(0222, false, false); }
    public boolean setWritable(boolean yes, boolean ownerOnly) { return allow(0222, yes, ownerOnly); }
    public boolean setWritable(boolean yes) { return setWritable(yes, true); }
    public boolean setReadable(boolean yes, boolean ownerOnly) { return allow(0444, yes, ownerOnly); }
    public boolean setReadable(boolean yes) { return setReadable(yes, true); }
    public boolean setExecutable(boolean yes, boolean ownerOnly) { return allow(0111, yes, ownerOnly); }
    public boolean setExecutable(boolean yes) { return setExecutable(yes, true); }

    private long space(int which) { long[] s = path.isEmpty() ? null : Files.space(getAbsolutePath()); return s == null ? 0 : s[which]; }
    public long getTotalSpace() { return space(0); }
    public long getFreeSpace() { return space(1); }
    public long getUsableSpace() { return space(2); }

    @Override public int compareTo(File f) { return path.compareTo(f.path); }
    @Override public boolean equals(Object o) { return o instanceof File && path.equals(((File) o).path); }
    @Override public int hashCode() { return path.hashCode() ^ 1234321; }
}
