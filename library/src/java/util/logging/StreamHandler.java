package java.util.logging;

import java.io.*;

public class StreamHandler extends Handler {
    private OutputStream out;
    private Writer writer;
    private boolean started;

    public StreamHandler() { setLevel(Level.INFO); setFormatter(new SimpleFormatter()); }
    public StreamHandler(OutputStream out, Formatter f) { setLevel(Level.INFO); setFormatter(f); setOutputStream(out); }
    protected synchronized void setOutputStream(OutputStream o) throws SecurityException {
        if (o == null) throw new NullPointerException();
        end();
        out = o;
        started = false;
        try { writer = getEncoding() == null ? new OutputStreamWriter(o) : new OutputStreamWriter(o, getEncoding()); } catch (UnsupportedEncodingException e) { throw new Error(e); }
    }
    @Override public synchronized void setEncoding(String s) throws SecurityException, UnsupportedEncodingException {
        super.setEncoding(s);
        if (out == null) return;
        flush();
        writer = s == null ? new OutputStreamWriter(out) : new OutputStreamWriter(out, s);
    }
    @Override public boolean isLoggable(LogRecord r) { return writer != null && super.isLoggable(r); }
    @Override public synchronized void publish(LogRecord r) {
        if (!isLoggable(r)) return;
        String s;
        try { s = getFormatter().format(r); } catch (Exception e) { reportError(null, e, ErrorManager.FORMAT_FAILURE); return; }
        try { if (!started) { writer.write(getFormatter().getHead(this)); started = true; } writer.write(s); } catch (Exception e) { reportError(null, e, ErrorManager.WRITE_FAILURE); }
    }
    @Override public synchronized void flush() { if (writer != null) try { writer.flush(); } catch (Exception e) { reportError(null, e, ErrorManager.FLUSH_FAILURE); } }
    private void end() {
        if (writer == null) return;
        try { if (!started) writer.write(getFormatter().getHead(this)); writer.write(getFormatter().getTail(this)); writer.flush(); writer.close(); } catch (Exception e) { reportError(null, e, ErrorManager.CLOSE_FAILURE); }
        writer = null;
        out = null;
    }
    @Override public synchronized void close() throws SecurityException { end(); }
}
