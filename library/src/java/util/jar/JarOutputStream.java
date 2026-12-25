package java.util.jar;

import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes a JAR file, with its manifest at the beginning. */
public class JarOutputStream extends ZipOutputStream {
    public JarOutputStream(OutputStream out) throws IOException { super(out); }
    public JarOutputStream(OutputStream out, Manifest m) throws IOException {
        super(out);
        if (m == null) throw new NullPointerException("man");
        putNextEntry(new ZipEntry(JarFile.MANIFEST_NAME));
        m.write(this);
        closeEntry();
    }
}
