import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Says what members the classes have that Azzroid provides in Rust: a table of functions knows their names only, but
 * reflection needs their types and flags. Used by facts.sh:
 *     java Facts.java android.jar RUST_SOURCES OUTPUT
 * writes the classes of android.jar that the sources mention, without code. Of their members only those stay whose name
 * is in the sources too, and what other classes have to implement.
 */
class Facts {
    private final byte[] b;
    /** Of the constants: the text of those that are text, and where each begins. */
    private final String[] names;
    private final int[] places;
    private final DataOutputStream out;
    private int at;

    private Facts(byte[] b, OutputStream out) { this.b = b; this.out = new DataOutputStream(out); names = new String[u2(8)]; places = new int[u2(8)]; }

    private int u2(int o) { return (b[o] & 255) << 8 | b[o + 1] & 255; }
    private int u4(int o) { return u2(o) << 16 | u2(o + 2); }
    private int size(int o) { return switch (b[o]) { case 1 -> 3 + u2(o + 1); case 7, 8, 16, 19, 20 -> 3; case 15 -> 4; case 5, 6 -> 9; default -> 5; }; }
    private void copy(int n) throws IOException { out.write(b, at, n); at += n; }

    public static void main(String[] a) throws IOException {
        Set<String> words = new HashSet<>();
        try (var files = Files.walk(Path.of(a[1]))) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".rs"))::iterator) {
                String s = Files.readString(p);
                for (Matcher m = Pattern.compile("[\\w$]+(/[\\w$]+)*").matcher(s); m.find(); ) words.add(m.group());
            }
        }
        int n = 0;
        try (ZipFile z = new ZipFile(a[0])) {
            for (ZipEntry e : Collections.list(z.entries())) {
                String name = e.getName().replace(".class", "");
                // The sources have the names of java.util.function without the package. What is written in Java describes itself.
                boolean there = words.contains(name) || name.startsWith("java/util/function/") && words.contains(name.substring(19));
                if (!e.getName().endsWith(".class") || !there || Files.exists(Path.of("src", name + ".java"))) continue;
                Path to = Path.of(a[2], e.getName());
                Files.createDirectories(to.getParent());
                try (OutputStream o = Files.newOutputStream(to)) { new Facts(z.getInputStream(e).readAllBytes(), o).strip(name, words); }
                n++;
            }
        }
        System.out.println(n + " classes");
    }

    private void strip(String name, Set<String> words) throws IOException {
        int o = 10;
        for (int i = 1; i < names.length; i++) {
            places[i] = o;
            if (b[o] == 1) names[i] = new DataInputStream(new ByteArrayInputStream(b, o + 1, b.length - o - 1)).readUTF();
            o += size(o);
            if (b[places[i]] == 5 || b[places[i]] == 6) i++;
        }
        // Android 14 has no java.util.SequencedCollection and the like. What extends only that is a Collection there, the others are one anyway.
        boolean twice = false;
        for (int i = 0; i < u2(o + 6); i++) twice |= names[u2(places[u2(o + 8 + 2 * i)] + 1)].matches("java/util/(Collection|Queue|Set|Map)");
        copy(10);
        for (int i = 1; at < o; i++) {
            if (b[at] != 1) { if (b[at] == 5 || b[at] == 6) i++; copy(size(at)); continue; }
            String s = names[i];
            if (twice) s = s.replaceAll("Ljava/util/Sequenced\\w+<(T.;)+>;", "");
            out.writeByte(1);
            out.writeUTF(s.replace("java/util/Sequenced", "java/util/"));
            at += size(at);
        }
        copy(6);
        List<Integer> above = new ArrayList<>();
        for (int i = 0, n = u2(at); i < n; i++) { int c = u2(at + 2 + 2 * i); if (!twice || !names[u2(places[c] + 1)].startsWith("java/util/Sequenced")) above.add(c); }
        at += 2 + 2 * u2(at);
        out.writeShort(above.size());
        for (int c : above) out.writeShort(c);
        // The names of Android's versions are what apps look up by name.
        boolean all = name.endsWith("$VERSION_CODES");
        Set<String> keep = new HashSet<>(List.of("Exceptions", "ConstantValue"));
        if (name.startsWith("java")) keep.add("Signature");
        members(all, words, keep, false);
        members(all, words, keep, true);
        attributes(Set.of("Signature", "InnerClasses", "EnclosingMethod"));
    }
    private void members(boolean all, Set<String> words, Set<String> keep, boolean methods) throws IOException {
        List<Integer> places = new ArrayList<>();
        int n = u2(at);
        at += 2;
        for (int i = 0; i < n; i++) {
            int flags = u2(at);
            String name = names[u2(at + 2)];
            // Only what an app can see, which is public or protected.
            int from = at, k = u2(at + 6);
            // The sources do not know constants, because the compiler puts their values into the code that uses them.
            boolean constant = false;
            at += 8;
            while (k-- > 0) { constant |= names[u2(at)].equals("ConstantValue"); at += 6 + u4(at + 2); }
            if ((flags & 5) != 0 && (all || constant || words.contains(name) || name.equals("<init>") || methods && (flags & 0x400) != 0)) places.add(from);
        }
        int end = at;
        out.writeShort(places.size());
        for (int p : places) {
            at = p;
            // d8 wants code or a reason why there is none, so everything is native. Azzroid takes that mark off again.
            out.writeShort(u2(at) | (methods && (u2(at) & 0x400) == 0 ? 0x100 : 0));
            at += 2;
            copy(4);
            attributes(keep);
        }
        at = end;
    }
    private void attributes(Set<String> keep) throws IOException {
        int n = u2(at), k = 0;
        ByteArrayOutputStream kept = new ByteArrayOutputStream();
        at += 2;
        for (int i = 0; i < n; i++) {
            int len = 6 + u4(at + 2);
            if (keep.contains(names[u2(at)])) { kept.write(b, at, len); k++; }
            at += len;
        }
        out.writeShort(k);
        out.write(kept.toByteArray());
    }
}
