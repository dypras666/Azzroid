package java.util.jar;

import azz.Files;
import java.io.IOException;
import java.security.CodeSigner;
import java.security.cert.Certificate;
import java.util.zip.ZipEntry;

public class JarEntry extends ZipEntry {
    /** Where it was found, which also has the manifest. */
    JarFile from;

    public JarEntry(String name) { super(name); }
    public JarEntry(ZipEntry e) { super(e); }
    public JarEntry(JarEntry e) { super(e); from = e.from; }

    public Attributes getAttributes() throws IOException {
        Manifest m = from == null ? null : from.getManifest();
        return m == null ? null : m.getAttributes(getName());
    }
    /** Signatures are not looked at. */
    public Certificate[] getCertificates() { Files.report("JarEntry.getCertificates()"); return null; }
    public CodeSigner[] getCodeSigners() { Files.report("JarEntry.getCodeSigners()"); return null; }
}
