package java.io;

import azz.Text;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Reads another reader in larger pieces, gives whole lines, and can go back to a mark. */
public class BufferedReader extends Reader {
    private Reader in;
    /** What came from the reader: buf[pos .. count) is still to be read. Nothing when closed. */
    private char[] buf;
    private int pos, count;
    /** Where the mark is in buf: NONE before the first one, LOST when more was read than it was made for. */
    private int mark = NONE;
    private int limit;
    private static final int NONE = -1, LOST = -2;
    /** The buffer ended with the carriage return of a line: a line feed that comes next belongs to it. And how that was at the mark. */
    private boolean skipLF, markedSkipLF;

    public BufferedReader(Reader in) { this(in, 8192); }
    public BufferedReader(Reader in, int size) {
        super(in);
        if (size <= 0) throw new IllegalArgumentException("Buffer size <= 0");
        this.in = in;
        buf = new char[size];
    }

    private Reader open() throws IOException {
        Reader r = in;
        if (r == null) throw new IOException("Stream closed");
        return r;
    }
    /** One read of the reader when everything has been taken. What a mark still needs stays. False at the end. It may give only a line feed that does not count. */
    private boolean fill() throws IOException {
        int kept = 0;
        if (mark >= 0) {
            kept = pos - mark;
            if (kept >= limit) {
                mark = LOST;
                limit = 0;
                kept = 0;
            } else {
                // Grow by doubling: the limit is only a promise and may be huge.
                char[] to = limit <= buf.length || kept < buf.length ? buf : new char[(int) Math.min(buf.length * 2L, limit)];
                System.arraycopy(buf, mark, to, 0, kept);
                buf = to;
                mark = 0;
            }
        }
        pos = count = kept;
        int n;
        do n = open().read(buf, pos, buf.length - pos); while (n == 0);
        if (n <= 0) return false;
        // Another thread may have closed it.
        open();
        if (skipLF && buf[pos] == '\n') pos++;
        skipLF = false;
        count = kept + n;
        return true;
    }

    @Override public int read() throws IOException {
        // No lock while there is something: threads change only at calls and loops.
        if (pos < count) return buf[pos++];
        synchronized (lock) {
            open();
            while (pos >= count) if (!fill()) return -1;
            return buf[pos++];
        }
    }
    private int some(char[] c, int off, int len) throws IOException {
        if (pos >= count) {
            // Large pieces need no way through the buffer.
            if (len >= buf.length && mark < 0 && !skipLF) return open().read(c, off, len);
            do if (!fill()) return -1; while (pos >= count);
        }
        int n = count - pos, p = pos;
        if (n > len) n = len;
        pos += n;
        System.arraycopy(buf, p, c, off, n);
        return n;
    }
    /** As much as there is without waiting, but at least one character. */
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            open();
            Objects.checkFromIndexSize(off, len, c.length);
            if (len == 0) return 0;
            int n = some(c, off, len);
            while (n > 0 && n < len && in.ready()) {
                int k = some(c, off + n, len - n);
                if (k <= 0) break;
                n += k;
            }
            return n;
        }
    }

    public String readLine() throws IOException { return readLine(false, null); }
    /** For LineNumberReader, which may know of a line feed to pass over, and asks whether the line had an end. */
    String readLine(boolean skip, boolean[] ended) throws IOException {
        synchronized (lock) {
            open();
            StringBuilder s = null;
            for (;;) {
                while (pos >= count) if (!fill()) return s == null || s.length() == 0 ? null : s.toString();
                if (skip && buf[pos] == '\n') pos++;
                skip = false;
                // Everything is taken until the end is found, so that read() without the lock does not come in between.
                int from = pos;
                pos = count;
                int at = Text.scan(Text.LINE, buf, from, count);
                if (at == count) {
                    // The line goes on. Without a piece of it nothing has begun, though: the end may come now.
                    if (s == null) s = new StringBuilder(80);
                    s.append(buf, from, at - from);
                    continue;
                }
                if (ended != null) ended[0] = true;
                int next = at + 1;
                if (buf[at] == '\r') if (next == count) skipLF = true; else if (buf[next] == '\n') next++;
                pos = next;
                return s == null ? new String(buf, from, at - from) : s.append(buf, from, at - from).toString();
            }
        }
    }

    @Override public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip value is negative");
        synchronized (lock) {
            open();
            long left = n;
            while (left > 0) {
                if (pos >= count && !fill()) break;
                int k = count - pos;
                if (k > left) k = (int) left;
                pos += k;
                left -= k;
            }
            return n - left;
        }
    }
    @Override public boolean ready() throws IOException {
        synchronized (lock) {
            open();
            if (skipLF && in.ready()) fill();
            return pos < count || in.ready();
        }
    }
    @Override public boolean markSupported() { return true; }
    @Override public void mark(int readAheadLimit) throws IOException {
        if (readAheadLimit < 0) throw new IllegalArgumentException("Read-ahead limit < 0");
        synchronized (lock) {
            open();
            limit = readAheadLimit;
            mark = pos;
            markedSkipLF = skipLF;
        }
    }
    @Override public void reset() throws IOException {
        synchronized (lock) {
            open();
            if (mark < 0) throw new IOException(mark == LOST ? "Mark invalid" : "Stream not marked");
            pos = mark;
            skipLF = markedSkipLF && pos == count;
            if (markedSkipLF && pos < count && buf[pos] == '\n') pos++;
        }
    }
    /** Without the lock, so that it can end a read that waits. */
    @Override public void close() throws IOException {
        Reader r = in;
        in = null;
        pos = count = 0;
        if (r != null) r.close();
    }

    /** All lines that are still to come. An error on the way is an UncheckedIOException. */
    public Stream<String> lines() {
        List<String> all = new ArrayList<>();
        try { for (String s; (s = readLine()) != null;) all.add(s); } catch (IOException e) { throw new UncheckedIOException(e); }
        return all.stream();
    }
}
