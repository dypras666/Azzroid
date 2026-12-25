package java.io;

/** A writer that stands before another one. */
public abstract class FilterWriter extends Writer {
    protected Writer out;

    protected FilterWriter(Writer out) {
        super(out);
        this.out = out;
    }

    @Override public void write(int c) throws IOException { out.write(c); }
    @Override public void write(char[] c, int off, int len) throws IOException { out.write(c, off, len); }
    @Override public void write(String s, int off, int len) throws IOException { out.write(s, off, len); }
    @Override public void flush() throws IOException { out.flush(); }
    @Override public void close() throws IOException { out.close(); }
}
