package android.net;

import android.content.Context;
import java.io.File;
import java.io.IOException;

/** Sessions are only kept as long as the app runs, not in files. */
public final class SSLSessionCache {
    public SSLSessionCache(File dir) throws IOException { if (dir == null) throw new NullPointerException("dir"); }
    public SSLSessionCache(Context context) { }
}
