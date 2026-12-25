package id.azzura.test.streams;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.util.*;

/** Checks streams and charsets where they meet Android, and where Android and the JDK differ: the rest is in tests/same. */
public class MainActivity extends Activity {
    private final StringBuilder wrong = new StringBuilder();
    private int count;

    private void eq(String what, Object want, Object got) { count++; if (!Objects.equals(want, got)) wrong.append(what).append(": wanted ").append(want).append(", got ").append(got).append('\n'); }
    interface Part { void run() throws Exception; }
    private void part(String name, Part p) { try { p.run(); } catch (Throwable t) { wrong.append(name).append(": ").append(t).append('\n'); t.printStackTrace(); } }
    private static byte[] bytes(int... v) { byte[] b = new byte[v.length]; for (int i = 0; i < v.length; i++) b[i] = (byte) v[i]; return b; }

    /** An app's own streams: they give and take a byte at a time, never know what is available, and may fail after some of it. */
    static class Drops extends InputStream {
        final byte[] b; final int last; int at;
        Drops(byte[] b, int last) { this.b = b; this.last = last; }
        @Override public int read() throws IOException { if (at >= last) throw new IOException("broken"); return at < b.length ? b[at++] & 255 : -1; }
        @Override public int read(byte[] to, int off, int len) throws IOException { int n = Math.min(len, 1 + at % 7), k = 0; for (int c; k < n && (c = read()) >= 0; k++) to[off + k] = (byte) c; return k == 0 ? -1 : k; }
    }
    static class Sink extends OutputStream {
        final ByteArrayOutputStream got = new ByteArrayOutputStream(); final int most;
        Sink(int most) { this.most = most; }
        @Override public void write(int b) throws IOException { if (got.size() >= most) throw new IOException("full"); got.write(b); }
    }

    private void pictures() throws Exception {
        Bitmap p = Bitmap.createBitmap(150, 90, Bitmap.Config.ARGB_8888);
        Random r = new Random(5);
        int[] px = new int[150 * 90]; for (int i = 0; i < px.length; i++) px[i] = 0xff000000 | r.nextInt(1 << 24);
        p.setPixels(px, 0, 150, 0, 0, 150, 90);
        Sink s = new Sink(Integer.MAX_VALUE);
        eq("compress", true, p.compress(Bitmap.CompressFormat.PNG, 100, s));
        byte[] png = s.got.toByteArray();
        eq("large enough to matter", true, png.length > 20000); eq("png", 0x89, png[0] & 255);
        eq("compress into a full stream", false, p.compress(Bitmap.CompressFormat.PNG, 100, new Sink(1000)));
        try { p.compress(Bitmap.CompressFormat.PNG, 100, null); eq("no stream", 0, 1); } catch (NullPointerException e) { count++; }
        Bitmap q = BitmapFactory.decodeStream(new Drops(png, Integer.MAX_VALUE));
        eq("decode", true, q != null && q.getWidth() == 150 && q.getHeight() == 90 && q.getPixel(77, 33) == p.getPixel(77, 33));
        eq("no stream", null, BitmapFactory.decodeStream(null)); eq("broken at once", null, BitmapFactory.decodeStream(new Drops(png, 0))); eq("no picture", null, BitmapFactory.decodeStream(new Drops(new byte[3000], 9999)));
        // Reading the size leaves the way back to the mark open, though the file is much larger than the limit.
        BufferedInputStream b = new BufferedInputStream(new Drops(png, Integer.MAX_VALUE));
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        b.mark(1024); eq("only the size", null, BitmapFactory.decodeStream(b, null, o)); eq("size", "150x90", o.outWidth + "x" + o.outHeight); b.reset();
        o.inJustDecodeBounds = false; o.inSampleSize = 2; q = BitmapFactory.decodeStream(b, null, o); eq("half", "75x45", q.getWidth() + "x" + q.getHeight());
        o.inJustDecodeBounds = true; BitmapFactory.decodeStream(new Drops(new byte[5000], 4000), null, o); eq("no size", "-1x-1", o.outWidth + "x" + o.outHeight);
        eq("drawable", 150, ((android.graphics.drawable.BitmapDrawable) Drawable.createFromStream(new Drops(png, Integer.MAX_VALUE), "x")).getBitmap().getWidth()); eq("no drawable", null, Drawable.createFromStream(null, "x"));
        try (FileOutputStream f = openFileOutput("p.png", 0)) { eq("into a file", true, p.compress(Bitmap.CompressFormat.PNG, 100, new BufferedOutputStream(f) { @Override public void write(byte[] x, int off, int len) throws IOException { super.write(x, off, len); flush(); } })); }
        try (InputStream f = openFileInput("p.png")) { eq("out of a file", 90, BitmapFactory.decodeStream(f).getHeight()); }
    }

    private void files() throws Exception {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getResources().openRawResource(R.raw.lines)))) { eq("raw", "[first line, second \u20ac, last, null]", Arrays.asList(r.readLine(), r.readLine(), r.readLine(), r.readLine()).toString()); }
        InputStream raw = getResources().openRawResource(R.raw.lines); eq("available", 27, raw.available()); raw.mark(0); eq("mark", true, raw.markSupported()); eq("skip", 11L, raw.skip(11)); eq("n", (int) '\n', raw.read()); raw.reset(); eq("f", (int) 'f', raw.read());
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(openFileOutput("data", MODE_PRIVATE)))) { o.writeUTF("h\u00e9\0"); o.writeDouble(1.5); }
        try (DataInputStream i = new DataInputStream(new BufferedInputStream(openFileInput("data")))) { eq("data", "h\u00e9\0 1.5 -1", i.readUTF() + " " + i.readDouble() + " " + i.read()); }
        File f = new File(getFilesDir(), "text.txt");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-16")) { w.write("satu dua\n3 4,5\n"); }
        try (Scanner s = new Scanner(f, "UTF-16")) { eq("scanner", "satu dua 3 4.5 false", s.next() + s.nextLine() + " " + s.nextInt() + " " + s.useLocale(Locale.GERMANY).nextDouble() + " " + s.hasNext()); }
        try (PrintWriter w = new PrintWriter(f)) { w.printf(Locale.US, "%d %.1f%n", 7, 2.5); eq("fine", false, w.checkError()); }
        try (Reader r = new FileReader(f)) { char[] c = new char[20]; eq("print", "7 2.5\n", new String(c, 0, r.read(c))); }
    }

    private void standard() throws Exception {
        PrintStream out = System.out, err = System.err;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(b)); System.setErr(new PrintStream(b, true));
            System.out.print("a"); System.out.println(1); System.out.printf("%s;", "x"); new IllegalStateException("gone").printStackTrace();
        } finally { System.setOut(out); System.setErr(err); }
        eq("out and err", "a1\nx;java.lang.IllegalStateException: gone\n", b.toString().substring(0, 43));
        StringWriter w = new StringWriter(); new Exception("why").printStackTrace(new PrintWriter(w)); eq("trace", true, w.toString().startsWith("java.lang.Exception: why\n"));
        eq("in", -1, System.in.read()); System.out.println("to the console: \u00e9");
    }

    private static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(String.format("%02x", x)); return s.toString(); }
    /** What Android's charsets, which are ICU's, do in another way than the JDK's. */
    private void charsets() throws Exception {
        eq("default", "UTF-8", Charset.defaultCharset().name()); eq("encoding", "UTF-8", new InputStreamReader(new ByteArrayInputStream(new byte[0])).getEncoding());
        eq("surrogate in UTF-8", "\ufffd\ufffd\ufffdx", new String(bytes(0xed, 0xa0, 0x80, 'x'), "UTF-8")); eq("half a character", "a\ufffd", new String(bytes('a', 0xe2, 0x82), StandardCharsets.UTF_8));
        eq("half a pair in UTF-16", "\ufffdA", new String(bytes(0xd8, 0, 0, 'A'), "UTF-16BE")); eq("hole in windows-1252", "\u0081\u20ac", new String(bytes(0x81, 0x80), "windows-1252"));
        eq("pair in ASCII", "??", new String("\ud83d\ude00".getBytes("US-ASCII"), "US-ASCII")); eq("pair in windows-1252", "3f", hex("\ud83d\ude00".getBytes("windows-1252")));
        eq("mark of UTF-32BE", "\ufeffA", new String(bytes(0, 0, 0xfe, 0xff, 0, 0, 0, 'A'), "UTF-32BE")); eq("UTF-16", "feff0041", hex("A".getBytes("UTF-16")));
        try { "x".getBytes("nothing"); eq("unknown", 0, 1); } catch (UnsupportedEncodingException e) { eq("unknown", "nothing", e.getMessage()); }
        try { Charset.forName("?"); eq("illegal", 0, 1); } catch (IllegalCharsetNameException e) { eq("illegal", "?", e.getCharsetName()); }
        CharsetDecoder d = StandardCharsets.UTF_8.newDecoder();
        try { d.decode(ByteBuffer.wrap(bytes('a', 0xff))); eq("strict", 0, 1); } catch (MalformedInputException e) { eq("strict", "Input length = 1", e.getMessage()); }
        CharBuffer c = CharBuffer.allocate(4); d.reset().onMalformedInput(CodingErrorAction.REPLACE); eq("part", "UNDERFLOW", d.decode(ByteBuffer.wrap(bytes(0xe2, 0x82)), c, false).toString()); c.flip(); eq("nothing yet", 0, c.length());
        eq("the app's own", "IBM", new String("HAL".getBytes("US-ASCII"), new Next())); eq("the app's own, back", "HAL", new String("IBM".getBytes(new Next()), "US-ASCII"));
        eq("reader of it", "IBM", new BufferedReader(new InputStreamReader(new Drops("HAL".getBytes("US-ASCII"), 99), new Next())).readLine());
    }
    /** Every letter is the one after its byte. */
    static class Next extends Charset {
        Next() { super("x-next", null); }
        @Override public boolean contains(Charset c) { return false; }
        @Override public CharsetDecoder newDecoder() { return new CharsetDecoder(this, 1, 1) { @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) { while (in.hasRemaining()) { if (!out.hasRemaining()) return CoderResult.OVERFLOW; out.put((char) (in.get() + 1)); } return CoderResult.UNDERFLOW; } }; }
        @Override public CharsetEncoder newEncoder() { return new CharsetEncoder(this, 1, 1) { @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) { while (in.hasRemaining()) { if (!out.hasRemaining()) return CoderResult.OVERFLOW; out.put((byte) (in.get() - 1)); } return CoderResult.UNDERFLOW; } }; }
    }

    /** A stream that gives nothing until it is closed. */
    static class Silent extends InputStream {
        private boolean closed;
        @Override public synchronized int read() throws IOException { try { while (!closed) wait(); } catch (InterruptedException e) { throw new InterruptedIOException(); } throw new IOException("closed meanwhile"); }
        @Override public synchronized void close() { closed = true; notifyAll(); }
    }
    private void waiting() throws Exception {
        // Closing from another thread ends a read that waits, through all layers.
        BufferedReader b = new BufferedReader(new InputStreamReader(new BufferedInputStream(new Silent())));
        String[] end = {"nothing"}; Thread t = new Thread(() -> { try { end[0] = b.readLine(); } catch (IOException e) { end[0] = e.getMessage(); } }); t.start();
        Thread.sleep(30); b.close(); t.join(3000); eq("closed while reading", "closed meanwhile", end[0]);
        // A picture that comes slowly, while others make so much garbage that it has to be collected.
        Bitmap p = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888); p.eraseColor(0xff336699); ByteArrayOutputStream png = new ByteArrayOutputStream(); p.compress(Bitmap.CompressFormat.PNG, 100, png);
        BitmapFactory.Options o = new BitmapFactory.Options(); Bitmap[] got = new Bitmap[1];
        t = new Thread(() -> got[0] = BitmapFactory.decodeStream(new Drops(png.toByteArray(), Integer.MAX_VALUE) { @Override public int read(byte[] to, int off, int len) throws IOException { try { Thread.sleep(1); } catch (InterruptedException e) {} return super.read(to, off, len); } }, null, o)); t.start();
        long sum = 0; for (int i = 0; t.isAlive(); i++) { byte[] g = new byte[1 << 20]; g[i & 1023] = 1; sum += g[i & 1023]; Thread.yield(); } eq("slow picture", 0xff336699, got[0].getPixel(63, 63)); eq("its size", 64, o.outWidth); eq("others went on", true, sum > 3);
    }
    private void pipes() throws Exception {
        PipedOutputStream o = new PipedOutputStream(); PipedInputStream i = new PipedInputStream(o, 16);
        Thread t = new Thread(() -> { try (Writer w = new OutputStreamWriter(o)) { for (int k = 0; k < 200; k++) w.write("line " + k + "\n"); } catch (IOException e) { eq("writer", null, e); } }); t.start();
        BufferedReader r = new BufferedReader(new InputStreamReader(i)); int n = 0; for (String s; (s = r.readLine()) != null; n++) if (!s.equals("line " + n)) eq("line", n, s);
        eq("lines", 200, n); t.join();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        part("pictures", this::pictures); part("files", this::files); part("standard", this::standard); part("charsets", this::charsets); part("waiting", this::waiting); part("pipes", this::pipes);
        TextView v = new TextView(this); v.setTextSize(12); v.setText(wrong.length() == 0 ? "ALL " + count + " CHECKS PASS" : count + " checks\n" + wrong);
        ScrollView s = new ScrollView(this); s.addView(v); setContentView(s);
    }
}
