package android.media;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import azz.Files;
import java.io.FileDescriptor;
import java.util.Map;

/** Films and music are not supported: every source is refused, as Android does with what it cannot read. */
public class MediaMetadataRetriever implements AutoCloseable {
    public static final int OPTION_PREVIOUS_SYNC = 0, OPTION_NEXT_SYNC = 1, OPTION_CLOSEST_SYNC = 2, OPTION_CLOSEST = 3;
    public static final int METADATA_KEY_CD_TRACK_NUMBER = 0, METADATA_KEY_ALBUM = 1, METADATA_KEY_ARTIST = 2, METADATA_KEY_AUTHOR = 3, METADATA_KEY_COMPOSER = 4, METADATA_KEY_DATE = 5, METADATA_KEY_GENRE = 6, METADATA_KEY_TITLE = 7, METADATA_KEY_YEAR = 8, METADATA_KEY_DURATION = 9, METADATA_KEY_NUM_TRACKS = 10, METADATA_KEY_WRITER = 11, METADATA_KEY_MIMETYPE = 12, METADATA_KEY_ALBUMARTIST = 13, METADATA_KEY_DISC_NUMBER = 14, METADATA_KEY_COMPILATION = 15, METADATA_KEY_HAS_AUDIO = 16, METADATA_KEY_HAS_VIDEO = 17, METADATA_KEY_VIDEO_WIDTH = 18, METADATA_KEY_VIDEO_HEIGHT = 19, METADATA_KEY_BITRATE = 20, METADATA_KEY_LOCATION = 23, METADATA_KEY_VIDEO_ROTATION = 24, METADATA_KEY_CAPTURE_FRAMERATE = 25, METADATA_KEY_HAS_IMAGE = 26, METADATA_KEY_IMAGE_COUNT = 27, METADATA_KEY_IMAGE_PRIMARY = 28, METADATA_KEY_IMAGE_WIDTH = 29, METADATA_KEY_IMAGE_HEIGHT = 30, METADATA_KEY_IMAGE_ROTATION = 31, METADATA_KEY_VIDEO_FRAME_COUNT = 32, METADATA_KEY_EXIF_OFFSET = 33, METADATA_KEY_EXIF_LENGTH = 34, METADATA_KEY_COLOR_STANDARD = 35, METADATA_KEY_COLOR_TRANSFER = 36, METADATA_KEY_COLOR_RANGE = 37, METADATA_KEY_SAMPLERATE = 38, METADATA_KEY_BITS_PER_SAMPLE = 39;

    public MediaMetadataRetriever() { }
    private static void refuse() { Files.report("films and music"); throw new RuntimeException("setDataSource failed: status = 0x80000000"); }
    public void setDataSource(String path) { if (path == null) throw new IllegalArgumentException("null path"); refuse(); }
    public void setDataSource(String uri, Map<String, String> headers) { refuse(); }
    public void setDataSource(FileDescriptor fd) { refuse(); }
    public void setDataSource(FileDescriptor fd, long offset, long length) { refuse(); }
    public void setDataSource(Context context, Uri uri) { if (uri == null) throw new IllegalArgumentException("null uri"); refuse(); }
    public void setDataSource(MediaDataSource source) { refuse(); }

    public String extractMetadata(int key) { return null; }
    public byte[] getEmbeddedPicture() { return null; }
    public Bitmap getFrameAtTime() { return null; }
    public Bitmap getFrameAtTime(long time) { return null; }
    public Bitmap getFrameAtTime(long time, int option) { return null; }
    public Bitmap getScaledFrameAtTime(long time, int option, int width, int height) { return null; }
    public void release() { }
    @Override public void close() { release(); }
}
