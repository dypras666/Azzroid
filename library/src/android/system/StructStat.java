package android.system;

/** What is known about a file. */
public final class StructStat {
    public final long st_dev, st_ino;
    public final int st_mode;
    public final long st_nlink;
    public final int st_uid, st_gid;
    public final long st_rdev, st_size, st_atime, st_mtime, st_ctime;
    public final StructTimespec st_atim, st_mtim, st_ctim;
    public final long st_blksize, st_blocks;
    public StructStat(long dev, long ino, int mode, long nlink, int uid, int gid, long rdev, long size, StructTimespec a, StructTimespec m, StructTimespec c, long blksize, long blocks) {
        st_dev = dev; st_ino = ino; st_mode = mode; st_nlink = nlink; st_uid = uid; st_gid = gid; st_rdev = rdev; st_size = size;
        st_atim = a; st_mtim = m; st_ctim = c; st_atime = a.tv_sec; st_mtime = m.tv_sec; st_ctime = c.tv_sec; st_blksize = blksize; st_blocks = blocks;
    }
    public StructStat(long dev, long ino, int mode, long nlink, int uid, int gid, long rdev, long size, long a, long m, long c, long blksize, long blocks) {
        this(dev, ino, mode, nlink, uid, gid, rdev, size, new StructTimespec(a, 0), new StructTimespec(m, 0), new StructTimespec(c, 0), blksize, blocks);
    }
    @Override public String toString() { return "StructStat[st_dev=" + st_dev + ",st_ino=" + st_ino + ",st_mode=" + st_mode + ",st_nlink=" + st_nlink + ",st_uid=" + st_uid + ",st_gid=" + st_gid + ",st_rdev=" + st_rdev + ",st_size=" + st_size + ",st_atime=" + st_atime + ",st_mtime=" + st_mtime + ",st_ctime=" + st_ctime + ",st_blksize=" + st_blksize + ",st_blocks=" + st_blocks + "]"; }
}
