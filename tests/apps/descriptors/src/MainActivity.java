package id.azzura.test.descriptors;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.os.ParcelFileDescriptor.*;
import android.widget.TextView;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Checks what Android has on top of Java for files: descriptors that are handed on, parts of the package, addresses. */
public class MainActivity extends Activity {
    private static final String TONE = "stored in the package as it is";
    private final StringBuilder wrong = new StringBuilder();
    private int count;

    private synchronized void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    interface Part { Object run() throws Exception; }
    /** What comes out, or which exception. */
    private void eq(String what, Object want, Part p) { Object got; try { got = p.run(); } catch (Throwable t) { got = t.getClass().getSimpleName() + ": " + t.getMessage(); } eq(what, want, got); }
    interface Work { void run() throws Exception; }
    private void part(String name, Work p) { try { p.run(); } catch (Throwable t) { synchronized (this) { wrong.append(name).append(": ").append(t).append('\n'); } t.printStackTrace(); } }
    private static String all(InputStream in) throws IOException { try (InputStream i = in) { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[7]; for (int n; (n = i.read(b)) >= 0; ) o.write(b, 0, n); return o.toString("UTF-8"); } }
    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static void put(File f, String s) throws IOException { try (FileOutputStream o = new FileOutputStream(f)) { o.write(bytes(s)); } }

    private void files() throws Exception {
        File f = new File(getCacheDir(), "file"), none = new File(getCacheDir(), "none");
        put(f, "0123456789");
        for (String m : new String[] {"r", "w", "wt", "wa", "rw", "rwt"}) eq("mode " + m, m.equals("r") ? 0x10000000 : (m.startsWith("rw") ? 0x30000000 : 0x20000000) | 0x08000000 | (m.equals("w") || m.endsWith("t") ? 0x04000000 : 0) | (m.endsWith("a") ? 0x02000000 : 0), ParcelFileDescriptor.parseMode(m));
        for (String m : new String[] {"", "x", "R", "wr", "r "}) eq("bad mode " + m, "IllegalArgumentException: Bad mode: " + m, () -> ParcelFileDescriptor.parseMode(m));
        eq("no mode", "IllegalArgumentException: Bad mode: 0", () -> ParcelFileDescriptor.open(f, 0));
        eq("not there", "FileNotFoundException: open failed: ENOENT (No such file or directory)", () -> ParcelFileDescriptor.open(none, ParcelFileDescriptor.MODE_READ_ONLY));
        eq("not there to write", "FileNotFoundException: open failed: ENOENT (No such file or directory)", () -> ParcelFileDescriptor.open(none, ParcelFileDescriptor.MODE_READ_WRITE));
        eq("folder", "FileNotFoundException: open failed: EISDIR (Is a directory)", () -> ParcelFileDescriptor.open(getCacheDir(), ParcelFileDescriptor.MODE_WRITE_ONLY));

        ParcelFileDescriptor p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        eq("size", 10L, p.getStatSize()); eq("valid", true, p.getFileDescriptor().valid());
        FileInputStream one = new FileInputStream(p.getFileDescriptor());
        eq("one", (int) '0', one.read()); one.close(); eq("still open", true, p.getFileDescriptor().valid());
        // Copies of a descriptor share their place.
        ParcelFileDescriptor q = p.dup();
        eq("the same place", "123456789", all(new AutoCloseInputStream(q))); eq("closed with its stream", false, q.getFileDescriptor().valid()); eq("end", -1, new FileInputStream(p.getFileDescriptor()).read());
        eq("cannot write", "IOException: write failed: EBADF (Bad file descriptor)", () -> { new FileOutputStream(p.getFileDescriptor()).write(1); return null; });
        p.close(); p.close();
        eq("size of a closed one", -1L, p.getStatSize()); eq("dup of a closed one", true, dupFails(p)); eq("closed", false, p.getFileDescriptor().valid());
        eq("number of a closed one", "IllegalStateException: Already closed", () -> p.getFd()); eq("detach a closed one", "IllegalStateException: Already closed", () -> p.detachFd());
        eq("read a closed one", "IOException: read failed: EBADF (Bad file descriptor)", () -> new AutoCloseInputStream(p).read());

        try (ParcelFileDescriptor w = ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode("rw")); FileOutputStream o = new FileOutputStream(w.getFileDescriptor())) { o.write(bytes("abc")); eq("place", 3L, new FileInputStream(w.getFileDescriptor()).getChannel().position()); eq("rest", "3456789", all(new FileInputStream(w.getFileDescriptor()))); }
        try (OutputStream o = new AutoCloseOutputStream(ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode("wa")))) { o.write('x'); }
        eq("changed", "abc3456789x", all(new FileInputStream(f)));
        try (OutputStream o = new AutoCloseOutputStream(ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode("w")))) { o.write('y'); }
        eq("emptied", "y", all(new FileInputStream(f)));

        ParcelFileDescriptor n = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        int number = n.getFd(); eq("the same number", number, n.getFd());
        try (ParcelFileDescriptor d = ParcelFileDescriptor.fromFd(number)) { eq("from a number", 1L, d.getStatSize()); }
        eq("detached", number, n.detachFd()); eq("detached twice", "IllegalStateException: Already closed", () -> n.detachFd());
        ParcelFileDescriptor a = ParcelFileDescriptor.adoptFd(number); eq("adopted", "y", all(new AutoCloseInputStream(a)));
        eq("no such number", true, fromFails(number)); eq("adopted for nothing", false, ParcelFileDescriptor.adoptFd(12345).getFileDescriptor().valid());
    }
    private static boolean dupFails(ParcelFileDescriptor p) { try { p.dup(); return false; } catch (IOException e) { return e.getMessage().contains("EBADF"); } }
    private static boolean fromFails(int n) { try { ParcelFileDescriptor.fromFd(n); return false; } catch (IOException e) { return e.getMessage().contains("EBADF"); } }

    private void pipes() throws Exception {
        ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
        eq("size of a pipe", -1L, p[0].getStatSize()); eq("errors of a pipe", false, p[0].canDetectErrors());
        byte[] much = new byte[300_000]; new Random(5).nextBytes(much);
        Thread t = new Thread(() -> { try (OutputStream o = new AutoCloseOutputStream(p[1])) { for (int i = 0; i < much.length; i += 7777) o.write(much, i, Math.min(7777, much.length - i)); } catch (IOException e) { eq("writer", null, e); } }); t.start();
        ByteArrayOutputStream got = new ByteArrayOutputStream(); byte[] b = new byte[1000];
        try (InputStream i = new AutoCloseInputStream(p[0])) { for (int n; (n = i.read(b)) >= 0; ) got.write(b, 0, n); }
        t.join(); eq("through a pipe", true, Arrays.equals(much, got.toByteArray()));

        ParcelFileDescriptor[] q = ParcelFileDescriptor.createReliablePipe();
        eq("errors", true, q[0].canDetectErrors());
        InputStream in = new AutoCloseInputStream(q[0]);
        new FileOutputStream(q[1].getFileDescriptor()).write(bytes("ab")); q[0].checkError();
        q[1].closeWithError("out of luck"); q[1].closeWithError("late"); q[1].close();
        eq("a", (int) 'a', in.read()); eq("b", (int) 'b', in.read()); eq("error at the end", "IOException: Remote error: out of luck", () -> in.read()); eq("check", "IOException: Remote error: out of luck", () -> { q[0].checkError(); return null; }); in.close();
        ParcelFileDescriptor[] r = ParcelFileDescriptor.createReliablePipe(); r[1].close(); eq("good end", -1, new AutoCloseInputStream(r[0]).read()); r[0].close();
        ParcelFileDescriptor[] s = ParcelFileDescriptor.createReliablePipe(); int k = s[1].detachFd(); eq("detached", "FileDescriptorDetachedException: Remote side is detached", () -> { s[0].checkError(); return null; }); ParcelFileDescriptor.adoptFd(k).close(); s[0].close();
        eq("no text", "IllegalArgumentException: Message must not be null", () -> { ParcelFileDescriptor.createPipe()[0].closeWithError(null); return null; });

        ParcelFileDescriptor[] c = ParcelFileDescriptor.createSocketPair();
        for (int i = 0; i < 2; i++) { new FileOutputStream(c[i].getFileDescriptor()).write(65 + i); eq("both ways", 65 + i, new FileInputStream(c[1 - i].getFileDescriptor()).read()); }
        c[0].close(); eq("other end closed", -1, new FileInputStream(c[1].getFileDescriptor()).read()); c[1].close();

        BlockingQueue<String> told = new LinkedBlockingQueue<>(); Handler h = new Handler(getMainLooper()); File f = new File(getCacheDir(), "told"); put(f, "t");
        OnCloseListener l = e -> told.add(e + " " + (Looper.myLooper() == Looper.getMainLooper()));
        ParcelFileDescriptor o = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY, h, l); eq("not yet", null, told.poll(30, TimeUnit.MILLISECONDS)); o.close(); o.close(); eq("told", "null true", told.poll(3, TimeUnit.SECONDS));
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY, h, l).closeWithError("why"); eq("told why", "java.io.IOException: Remote error: why true", told.poll(3, TimeUnit.SECONDS));
        ParcelFileDescriptor w = ParcelFileDescriptor.wrap(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY, h, l), h, l); eq("wrapped", "android.os.ParcelFileDescriptor$FileDescriptorDetachedException: Remote side is detached true", told.poll(3, TimeUnit.SECONDS));
        w.close(); eq("wrapped and closed", "null true", told.poll(3, TimeUnit.SECONDS)); eq("no more", null, told.poll(30, TimeUnit.MILLISECONDS));
        eq("no handler", "IllegalArgumentException: Handler must not be null", () -> ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY, null, l));

        int[] closed = new int[1];
        ParcelFileDescriptor own = new ParcelFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) { @Override public void close() throws IOException { closed[0]++; super.close(); } };
        eq("inside another", 1L, own.getStatSize()); eq("inside another, read", "t", all(new AutoCloseInputStream(own))); eq("inside another, closed", "1 false", closed[0] + " " + own.getFileDescriptor().valid());
    }

    private void parts() throws Exception {
        try (AssetFileDescriptor a = getAssets().openFd("tone.mp3")) {
            eq("length", (long) TONE.length(), a.getLength()); eq("declared", a.getLength(), a.getDeclaredLength()); eq("start", true, a.getStartOffset() > 30); eq("whole file", true, a.getParcelFileDescriptor().getStatSize() > a.getStartOffset() + a.getLength());
            // The way of the players: the bare descriptor, whose place is at the beginning of the file.
            FileInputStream f = new FileInputStream(a.getFileDescriptor()); eq("skip", a.getStartOffset(), f.skip(a.getStartOffset())); byte[] b = new byte[TONE.length()]; eq("read", b.length, f.read(b)); eq("bytes", TONE, new String(b, "UTF-8"));
            ByteBuffer m = f.getChannel().map(FileChannel.MapMode.READ_ONLY, a.getStartOffset(), a.getDeclaredLength()); m.get(b); eq("map", TONE + 0, new String(b, "UTF-8") + m.remaining());
            // Two streams of one descriptor.
            FileInputStream x = a.createInputStream(), y = a.createInputStream();
            eq("x", (int) 's', x.read()); eq("y", (int) 's', y.read()); eq("available", TONE.length() - 1, x.available()); eq("skipped", 5L, x.skip(5)); eq("x goes on", TONE.substring(6), all(x)); eq("beyond", 0L, y.skip(0));
        }
        try (AssetFileDescriptor a = getAssets().openFd("tone.mp3"); InputStream y = a.createInputStream()) { eq("skip too far", (long) TONE.length(), y.skip(1000)); eq("at the end", -1, y.read()); eq("nothing there", 0, y.available()); eq("no mark", false, y.markSupported()); }
        try (AssetFileDescriptor a = getAssets().openNonAssetFd("assets/tone.mp3")) { eq("by its path", TONE, all(a.createInputStream())); }
        eq("packed", "FileNotFoundException: This file can not be opened as a file descriptor; it is probably compressed", () -> getAssets().openFd("words.txt")); eq("no asset", "FileNotFoundException: none.mp3", () -> getAssets().openFd("none.mp3"));
        eq("packed, as a stream", 2100, all(getAssets().open("words.txt")).length());
        try (AssetFileDescriptor a = getResources().openRawResourceFd(R.raw.bell)) { eq("raw", "a raw resource", all(a.createInputStream())); }
        eq("packed resource", "NotFoundException: File res/raw/words.txt from resource ID #0x" + Integer.toHexString(R.raw.words), () -> getResources().openRawResourceFd(R.raw.words)); eq("no resource", true, notFound());

        File f = new File(getCacheDir(), "part"); put(f, "0123456789");
        AssetFileDescriptor part = new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_WRITE), 3, 4);
        try (OutputStream o = part.createOutputStream()) { o.write('a'); o.write(bytes("bcdefgh")); o.write('z'); }
        eq("only the part", "012abcd789", all(new FileInputStream(f))); eq("closed with its stream", false, part.getFileDescriptor().valid());
        eq("unknown", "10 -1 0", () -> { try (AssetFileDescriptor a = new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH)) { return a.getLength() + " " + a.getDeclaredLength() + " " + a.getStartOffset(); } });
        eq("unknown with a start", "IllegalArgumentException: startOffset must be 0 when using UNKNOWN_LENGTH", () -> new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 1, -1)); eq("none", "IllegalArgumentException: fd must not be null", () -> new AssetFileDescriptor(null, 0, 0));
        ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe(); new FileOutputStream(p[1].getFileDescriptor()).write(bytes("abcdef")); p[1].close(); eq("part of a pipe", "cde", all(new AssetFileDescriptor(p[0], 2, 3).createInputStream()));
    }
    private boolean notFound() { try { getResources().openRawResourceFd(0x7f990099); return false; } catch (Resources.NotFoundException e) { return true; } }

    private void addresses() throws Exception {
        ContentResolver r = getContentResolver(); File f = new File(getCacheDir(), "a b%20c"); Uri u = Uri.fromFile(f), none = Uri.fromFile(new File(getCacheDir(), "none"));
        try (OutputStream o = r.openOutputStream(u)) { o.write(bytes("written")); } eq("read", "written", all(r.openInputStream(u)));
        try (OutputStream o = r.openOutputStream(u, "wa")) { o.write(bytes(" more")); } eq("more", "written more", all(r.openInputStream(u)));
        try (OutputStream o = r.openOutputStream(u, "wt")) { o.write(bytes("less")); } eq("less", "less", all(r.openInputStream(u)));
        try (ParcelFileDescriptor p = r.openFileDescriptor(u, "r")) { eq("size", 4L, p.getStatSize()); } try (ParcelFileDescriptor p = r.openFileDescriptor(u, "rw", null)) { eq("size", 4L, p.getStatSize()); }
        try (AssetFileDescriptor a = r.openAssetFileDescriptor(u, "r")) { eq("declared", "-1 4", a.getDeclaredLength() + " " + a.getLength()); } try (AssetFileDescriptor a = r.openTypedAssetFileDescriptor(u, "*/*", null)) { eq("typed", "less", all(a.createInputStream())); }
        eq("not there", true, fails(() -> r.openInputStream(none), "ENOENT")); eq("not there", true, fails(() -> r.openFileDescriptor(none, "r"), "ENOENT")); eq("bad mode", "IllegalArgumentException: Bad mode: q", () -> r.openFileDescriptor(u, "q"));
        Uri raw = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.bell), named = Uri.parse("android.resource://" + getPackageName() + "/raw/bell"), other = Uri.parse("content://nobody/1");
        eq("resource", "a raw resource", all(r.openInputStream(raw))); eq("resource by name", "a raw resource", all(r.openInputStream(named))); try (AssetFileDescriptor a = r.openAssetFileDescriptor(raw, "r")) { eq("resource as a part", "a raw resource", all(a.createInputStream())); }
        eq("not a whole file", "FileNotFoundException: Not a whole file", () -> r.openFileDescriptor(raw, "r")); eq("write a resource", "FileNotFoundException: Can't write resources: " + raw, () -> r.openOutputStream(raw));
        eq("nobody", "FileNotFoundException: No content provider: content://nobody/1", () -> r.openInputStream(other)); eq("nobody", "FileNotFoundException: No content provider: content://nobody/1", () -> r.openFileDescriptor(other, "r"));
        eq("outside", true, fails(() -> r.openInputStream(Uri.parse("file:///etc/passwd")), "ENOENT") || fails(() -> r.openInputStream(Uri.parse("file:///etc/passwd")), "EACCES"));
    }
    private static boolean fails(Part p, String text) { try { p.run(); return false; } catch (FileNotFoundException e) { return String.valueOf(e.getMessage()).contains(text); } catch (Exception e) { return false; } }

    private void pictures() throws Exception {
        Bitmap b = Bitmap.createBitmap(6, 4, Bitmap.Config.ARGB_8888); b.eraseColor(0xff102030);
        ByteArrayOutputStream png = new ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, png);
        File f = new File(getCacheDir(), "picture"); try (FileOutputStream o = new FileOutputStream(f)) { o.write(bytes("before")); o.write(png.toByteArray()); }
        try (ParcelFileDescriptor p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)) {
            FileDescriptor d = p.getFileDescriptor(); FileInputStream in = new FileInputStream(d);
            eq("no picture here", null, BitmapFactory.decodeFileDescriptor(d)); eq("place", 0L, in.getChannel().position()); in.skip(6);
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; eq("bounds", null, BitmapFactory.decodeFileDescriptor(d, null, o)); eq("size", "6 4", o.outWidth + " " + o.outHeight); eq("place", 6L, in.getChannel().position());
            Bitmap c = BitmapFactory.decodeFileDescriptor(d); eq("picture", "6 4 ff102030", c.getWidth() + " " + c.getHeight() + " " + Integer.toHexString(c.getPixel(3, 2)));
        }
        ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe(); new FileOutputStream(p[1].getFileDescriptor()).write(png.toByteArray()); p[1].close(); Bitmap c = BitmapFactory.decodeFileDescriptor(p[0].getFileDescriptor()); eq("from a pipe", 6, c == null ? 0 : c.getWidth()); p[0].close();
        eq("closed", null, BitmapFactory.decodeFileDescriptor(p[0].getFileDescriptor()));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView v = new TextView(this); v.setText("running"); setContentView(v);
        new Thread(() -> {
            part("files", this::files); part("pipes", this::pipes); part("parts", this::parts); part("addresses", this::addresses); part("pictures", this::pictures);
            String s = wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : wrong + "CHECKS FAIL";
            runOnUiThread(() -> v.setText(s));
        }).start();
    }
}
