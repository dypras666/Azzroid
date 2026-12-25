package java.util.jar;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A ZIP file with a manifest. Signatures are not checked, whatever is asked for. */
public class JarFile extends ZipFile {
    public static final String MANIFEST_NAME = "META-INF/MANIFEST.MF";
    private Manifest manifest;

    public JarFile(String path) throws IOException { this(new File(path), true, OPEN_READ); }
    public JarFile(String path, boolean verify) throws IOException { this(new File(path), verify, OPEN_READ); }
    public JarFile(File f) throws IOException { this(f, true, OPEN_READ); }
    public JarFile(File f, boolean verify) throws IOException { this(f, verify, OPEN_READ); }
    public JarFile(File f, boolean verify, int mode) throws IOException { super(f, mode); }

    public Manifest getManifest() throws IOException {
        if (manifest == null) {
            ZipEntry e = super.getEntry(MANIFEST_NAME);
            for (Enumeration<? extends ZipEntry> all = super.entries(); e == null && all.hasMoreElements(); ) { ZipEntry x = all.nextElement(); if (x.getName().equalsIgnoreCase(MANIFEST_NAME)) e = x; }
            if (e != null) try (InputStream in = getInputStream(e)) { manifest = new Manifest(in); }
        }
        return manifest;
    }
    private JarEntry of(ZipEntry e) {
        JarEntry x = new JarEntry(e);
        x.from = this;
        return x;
    }
    public JarEntry getJarEntry(String name) { return (JarEntry) getEntry(name); }
    @Override public ZipEntry getEntry(String name) { ZipEntry e = super.getEntry(name); return e == null ? null : of(e); }
    @Override public Enumeration<JarEntry> entries() {
        Enumeration<? extends ZipEntry> all = super.entries();
        return new Enumeration<JarEntry>() {
            @Override public boolean hasMoreElements() { return all.hasMoreElements(); }
            @Override public JarEntry nextElement() { return of(all.nextElement()); }
        };
    }
    @Override public Stream<JarEntry> stream() {
        ArrayList<JarEntry> v = new ArrayList<>();
        for (Enumeration<JarEntry> e = entries(); e.hasMoreElements(); ) v.add(e.nextElement());
        return v.stream();
    }
}
