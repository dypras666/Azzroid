package java.lang;

import java.io.IOException;
import java.nio.CharBuffer;

/** Something that characters can be read from. */
public interface Readable {
    int read(CharBuffer to) throws IOException;
}
