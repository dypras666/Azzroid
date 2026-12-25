package java.io;

/** Counts the lines that have been read. Line ends of any kind read as one line feed each, except into arrays. */
public class LineNumberReader extends BufferedReader {
    private static final int NONE = 0, TEXT = 1, EOL = 2, EOF = 3;
    private int line, markedLine;
    private boolean skipLF, markedSkipLF;
    /** What was read last: the end counts as the end of a line if there is text before it. */
    private int last = NONE, markedLast;

    public LineNumberReader(Reader in) { super(in); }
    public LineNumberReader(Reader in, int size) { super(in, size); }

    public void setLineNumber(int n) { line = n; }
    public int getLineNumber() { return line; }

    private void end() {
        if (last == TEXT) line++;
        last = EOF;
    }
    @Override public int read() throws IOException {
        synchronized (lock) {
            int c = super.read();
            if (skipLF) {
                if (c == '\n') c = super.read();
                skipLF = false;
            }
            if (c == -1) { end(); return -1; }
            if (c != '\r' && c != '\n') { last = TEXT; return c; }
            skipLF = c == '\r';
            line++;
            last = EOL;
            return '\n';
        }
    }
    @Override public int read(char[] c, int off, int len) throws IOException {
        synchronized (lock) {
            int n = super.read(c, off, len);
            if (n == -1) { end(); return -1; }
            for (int i = off; i < off + n; i++) {
                char x = c[i];
                boolean second = skipLF && x == '\n';
                skipLF = x == '\r';
                if (!second && (x == '\r' || x == '\n')) line++;
            }
            if (n > 0) {
                char x = c[off + n - 1];
                last = x == '\r' || x == '\n' ? EOL : TEXT;
            }
            return n;
        }
    }
    @Override public String readLine() throws IOException {
        synchronized (lock) {
            boolean[] ended = new boolean[1];
            String s = readLine(skipLF, ended);
            skipLF = false;
            if (s != null) {
                line++;
                last = ended[0] ? EOL : EOF;
            } else end();
            return s;
        }
    }
    @Override public long skip(long n) throws IOException {
        if (n < 0) throw new IllegalArgumentException("skip() value is negative");
        synchronized (lock) {
            char[] c = new char[(int) Math.min(n, 8192)];
            long left = n;
            while (left > 0) {
                int k = read(c, 0, (int) Math.min(c.length, left));
                if (k == -1) break;
                left -= k;
            }
            return n - left;
        }
    }
    @Override public void mark(int readAheadLimit) throws IOException {
        synchronized (lock) {
            // One more, since a line feed after the mark may be passed over.
            super.mark(Math.max(readAheadLimit, readAheadLimit + (skipLF ? 1 : 0)));
            markedLine = line;
            markedSkipLF = skipLF;
            markedLast = last;
        }
    }
    @Override public void reset() throws IOException {
        synchronized (lock) {
            super.reset();
            line = markedLine;
            skipLF = markedSkipLF;
            last = markedLast;
        }
    }
}
