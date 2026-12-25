package java.security;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Hashes what is read through it. */
public class DigestInputStream extends FilterInputStream {
    private boolean on = true;
    protected MessageDigest digest;

    public DigestInputStream(InputStream stream, MessageDigest digest) { super(stream); setMessageDigest(digest); }
    public MessageDigest getMessageDigest() { return digest; }
    public void setMessageDigest(MessageDigest digest) { this.digest = digest; }
    @Override public int read() throws IOException { int c = in.read(); if (on && c != -1) digest.update((byte) c); return c; }
    @Override public int read(byte[] b, int off, int len) throws IOException { int n = in.read(b, off, len); if (on && n > 0) digest.update(b, off, n); return n; }
    public void on(boolean on) { this.on = on; }
    @Override public String toString() { return "[Digest Input Stream] " + digest; }
}
