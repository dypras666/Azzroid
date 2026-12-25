package same;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

/** Manifests and the files that have one. */
class Jars {
    static String kind(Out.Part p) { try { return String.valueOf(p.get()); } catch (Throwable t) { return t.getClass().getSimpleName(); } }
    static Manifest read(String s) throws IOException { return new Manifest(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8))); }
    static String write(Manifest m) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); m.write(o); return o.toString("UTF-8"); }
    static String show(Manifest m) { StringBuilder s = new StringBuilder(m.getMainAttributes().entrySet().toString()); for (Map.Entry<String, Attributes> e : new TreeMap<>(m.getEntries()).entrySet()) s.append(' ').append(e.getKey()).append(e.getValue().entrySet()); return s.toString(); }

    static void run(Out o) throws Exception {
        String text = "Manifest-Version: 1.0\r\nCreated-By: me: you\nClass-Path: one two t\r\n hree\rX_1-y: \u00e9\r\n\r\n\r\nName: a/b.class\r\nSHA-256-Digest: abc=\r\n\nName: c\nSealed: true\nsealed: false\n";
        Manifest m = read(text);
        o.p("read", show(m));
        o.p("values", m.getMainAttributes().getValue("manifest-version") + " " + m.getMainAttributes().getValue(Attributes.Name.CLASS_PATH) + " " + m.getMainAttributes().get("Class-Path") + " " + m.getAttributes("c").getValue("SEALED") + " " + m.getAttributes("nothing") + " " + m.getEntries().size() + " " + m.getMainAttributes().size() + " " + m.getMainAttributes().containsKey(new Attributes.Name("CLASS-path")));
        for (String s : new String[] {"no colon", " x: y\n", "a:b\n", "a: b\n\nx: y\n", "a b: c\n", "", "\n\n", "a: \n", "a: b\n\nName: x\nName: y\n", "a:\n"}) o.p("read " + s, kind(() -> show(read(s))));
        Manifest n = new Manifest();
        n.getMainAttributes().putValue("Other", "first");
        o.p("no version", write(n));
        n.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        char[] c = new char[150]; Arrays.fill(c, 'x'); c[70] = '\u4e2d';
        n.getMainAttributes().putValue("Long", new String(c));
        Attributes a = new Attributes(); a.putValue("K", "v"); n.getEntries().put("e/f", a);
        String w = write(n);
        o.p("write", w.replace("x", "") + " " + w.length());
        o.p("again", read(w).equals(n) + " " + (read(w).hashCode() == n.hashCode()) + " " + n.clone().equals(n) + " " + new Manifest(n).equals(n) + " " + n.equals(m));
        o.p("wrong", kind(() -> new Attributes.Name("a b")) + " " + kind(() -> new Attributes.Name("")) + " " + kind(() -> new Attributes().put("a", "b")) + " " + kind(() -> new Attributes().put(new Attributes.Name("a"), 1)) + " " + kind(() -> { new Attributes().putAll(new HashMap<>()); return "?"; }) + " " + kind(() -> new Attributes().getValue("a b")) + " " + new Attributes().getValue("a"));

        ByteArrayOutputStream to = new ByteArrayOutputStream();
        try (JarOutputStream j = new JarOutputStream(to, m)) { j.putNextEntry(new JarEntry("c")); j.write(1); j.putNextEntry(new ZipEntry("d")); j.closeEntry(); }
        JarInputStream i = new JarInputStream(new ByteArrayInputStream(to.toByteArray()));
        o.p("stream", show(i.getManifest()) + " " + i.getNextJarEntry() + " " + i.read() + i.read() + " " + i.getNextEntry().getClass().getName() + " " + i.getNextEntry());
        o.p("without a manifest", new JarInputStream(new ByteArrayInputStream(new byte[0])).getManifest() + " " + new JarInputStream(new ByteArrayInputStream(new byte[0])).getNextEntry());
        File f = File.createTempFile("same", ".jar");
        try {
            try (FileOutputStream x = new FileOutputStream(f)) { x.write(to.toByteArray()); }
            try (JarFile j = new JarFile(f)) {
                StringBuilder s = new StringBuilder();
                for (Enumeration<JarEntry> e = j.entries(); e.hasMoreElements(); ) { JarEntry x = e.nextElement(); s.append(x).append(' ').append(x.getAttributes() == null ? null : x.getAttributes().entrySet()).append(' '); }
                o.p("file", show(j.getManifest()) + " " + s + j.getJarEntry("c").getSize() + " " + (j.getEntry("d") instanceof JarEntry) + " " + j.getJarEntry("e") + " " + j.getInputStream(j.getEntry("c")).read() + " " + j.stream().count());
            }
        } finally { f.delete(); }
    }
}
