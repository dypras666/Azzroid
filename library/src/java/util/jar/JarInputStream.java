package java.util.jar;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Reads a JAR file. Its manifest is not among the entries if it is the first, as it should be. */
public class JarInputStream extends ZipInputStream {
    private Manifest manifest;
    private JarEntry first;

    public JarInputStream(InputStream in) throws IOException { this(in, true); }
    public JarInputStream(InputStream in, boolean verify) throws IOException {
        super(in);
        JarEntry e = (JarEntry) super.getNextEntry();
        if (e != null && e.getName().equalsIgnoreCase("META-INF/")) e = (JarEntry) super.getNextEntry();
        if (e != null && e.getName().equalsIgnoreCase(JarFile.MANIFEST_NAME)) {
            manifest = new Manifest(this);
            closeEntry();
            e = (JarEntry) super.getNextEntry();
        }
        first = e;
    }

    public Manifest getManifest() { return manifest; }
    @Override public ZipEntry getNextEntry() throws IOException {
        JarEntry e = first;
        first = null;
        return e != null ? e : super.getNextEntry();
    }
    public JarEntry getNextJarEntry() throws IOException { return (JarEntry) getNextEntry(); }
    @Override protected ZipEntry createZipEntry(String name) { return new JarEntry(name); }
}
