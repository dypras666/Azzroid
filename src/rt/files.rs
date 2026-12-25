//! Files that an app has open and what lies in its folders: `azz.Files` in the Java library. Files on the disk are always
//! ready; for a pipe or a socket that is not, the machine is given back until it is. And `azz.Memory`: numbers in byte arrays.
use super::*;
use crate::net::Fd;
use std::ffi::CString;
use std::io::Seek;
use std::os::fd::{AsRawFd, FromRawFd, OwnedFd};
use std::os::unix::ffi::OsStrExt;
use std::os::unix::fs::{FileExt, MetadataExt};
use std::path::{Component, Path, PathBuf};

fn r(v: u64) -> Ref { v as Ref }
fn n(v: u64) -> i32 { v as i32 }
fn errno() -> i32 { std::io::Error::last_os_error().raw_os_error().unwrap_or(0) }
fn code(e: std::io::Error) -> i32 { e.raw_os_error().unwrap_or(libc::EINVAL) }
/// The number that an error has on Linux, which is the one that an app knows.
fn linux(e: i32) -> i32 { match e { libc::ENOTEMPTY => 39, libc::ELOOP => 40, libc::ENAMETOOLONG => 36, libc::EAGAIN => 11, libc::EOPNOTSUPP => 95, e => e } }
/// 0, or what went wrong.
fn done(e: Result<(), i32>) -> R { i(e.map_or_else(linux, |_| 0)) }
/// An IOException that says what the system said, as Android has it: "read failed: EBADF (Bad file descriptor)".
fn failed(vm: &mut Vm, call: &str, e: i32) -> Stop {
    let Stop::Throw(why) = vm.errno(call, e) else { return Stop::Block };
    let text = match vm.call(why, "getMessage()Ljava/lang/String;", &[]) { Ok(t) => vm.s(r(t)), Err(e) => return e };
    let s = vm.throw("java/io/IOException", &text);
    if let Stop::Throw(e) = s { vm.set(e, "cause", why as u64) }
    s
}

// ---- places ------------------------------------------------------------------------------

/// Folders that are there on every phone.
const SHARED: [&str; 13] = ["Alarms", "Android", "Audiobooks", "DCIM", "Documents", "Download", "Movies", "Music", "Notifications", "Pictures", "Podcasts", "Recordings", "Ringtones"];
/// The real place of a path. None if it is not one that the app may see.
fn place(vm: &Vm, p: &str) -> Option<PathBuf> {
    let q = io::real(vm, p)?;
    let shared = vm.ui.home.join("shared");
    if let Some(Component::Normal(f)) = q.strip_prefix(&shared).ok().and_then(|q| q.components().next()) { if SHARED.iter().any(|s| f == *s) { let _ = std::fs::create_dir(shared.join(f)); } }
    Some(q)
}
/// The app may read the file that it came in.
fn apk(vm: &Vm) -> String { format!("/data/app/{}/base.apk", vm.ui.package) }
/// Is this a folder above those of the app? On a phone it is there, but nobody may look into it.
fn above(vm: &Vm, p: &str) -> bool { p == "/" || !p.is_empty() && [&format!("/data/data/{}", vm.ui.package), "/storage/emulated/0", &apk(vm)].iter().any(|d| d.strip_prefix(p).is_some_and(|x| x.starts_with('/'))) }
/// The two folders themselves have to stay.
fn movable(vm: &Vm, p: &str) -> Result<PathBuf, i32> { let q = place(vm, p).ok_or(libc::ENOENT)?; if q == vm.ui.home.join("data") || q == vm.ui.home.join("shared") { Err(libc::EACCES) } else { Ok(q) } }
fn c(p: &Path) -> Result<CString, i32> { CString::new(p.as_os_str().as_bytes()).map_err(|_| libc::ENOENT) }

/// What `Files.open` is told, in the library's own numbers.
const READ: i32 = 1;
const WRITE: i32 = 2;
const APPEND: i32 = 4;
const CREATE: i32 = 8;
const NEW: i32 = 16;
const TRUNCATE: i32 = 32;
const SYNC: i32 = 64;
const DSYNC: i32 = 128;
fn open(vm: &Vm, p: &str, how: i32) -> Result<OwnedFd, i32> {
    let q = if how == READ && p == apk(vm) { vm.ui.zip.path.clone() } else {
        match place(vm, p) { Some(q) => q, None if above(vm, p) => return Err(libc::EISDIR), None => return Err(if how & (CREATE | NEW) != 0 { libc::EACCES } else { libc::ENOENT }) }
    };
    let mut f = match how & (READ | WRITE) { READ => libc::O_RDONLY, WRITE => libc::O_WRONLY, _ => libc::O_RDWR };
    for (k, v) in [(APPEND, libc::O_APPEND), (CREATE, libc::O_CREAT), (NEW, libc::O_CREAT | libc::O_EXCL), (TRUNCATE, libc::O_TRUNC), (SYNC, libc::O_SYNC), (DSYNC, libc::O_DSYNC)] { if how & k != 0 { f |= v } }
    // Whatever lies there, opening it must not wait, nor lead anywhere else.
    if p != apk(vm) { f |= libc::O_NOFOLLOW }
    let name = c(&q)?;
    // SAFETY: an ordinary system call; the number is ours from here on.
    let file = unsafe { let d = libc::open(name.as_ptr(), f | libc::O_CLOEXEC | libc::O_NONBLOCK, 0o600); if d < 0 { return Err(errno()) } OwnedFd::from_raw_fd(d) };
    if about(file.as_raw_fd()).map_err(code)?.is_dir() { return Err(libc::EISDIR) }
    Ok(file)
}
fn about(fd: i32) -> std::io::Result<std::fs::Metadata> {
    // SAFETY: the file is only looked at, and not closed.
    std::mem::ManuallyDrop::new(unsafe { std::fs::File::from_raw_fd(fd) }).metadata()
}
/// Kind and rights, size, the times of the last change, the last use and the beginning in nanoseconds, number, device, names, owner, group.
fn facts(m: &std::fs::Metadata, mode: u32) -> [i64; 10] {
    let ns = |s: i64, n: i64| s.saturating_mul(1_000_000_000).saturating_add(n);
    let changed = ns(m.mtime(), m.mtime_nsec());
    let made = m.created().ok().and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map_or(changed, |d| d.as_nanos() as i64);
    [mode as i64, m.len() as i64, changed, ns(m.atime(), m.atime_nsec()), made, m.ino() as i64, m.dev() as i64, m.nlink() as i64, m.uid() as i64, m.gid() as i64]
}
fn look(vm: &Vm, p: &str) -> Result<[i64; 10], i32> {
    if p == apk(vm) { let m = vm.ui.zip.path.metadata().map_err(code)?; return Ok(facts(&m, libc::S_IFREG as u32 | 0o444)) }
    match place(vm, p) {
        Some(q) => { let m = q.symlink_metadata().map_err(code)?; Ok(facts(&m, m.mode())) }
        None if above(vm, p) => { let m = vm.ui.home.metadata().map_err(code)?; Ok(facts(&m, libc::S_IFDIR as u32 | 0o711)) }
        None => Err(libc::ENOENT),
    }
}
fn fill(vm: &mut Vm, to: u64, v: &[i64]) { if let Data::Longs(t) = vm.dm(r(to)) { for (t, v) in t.iter_mut().zip(v) { *t = *v } } }
/// The only name of a place: without "." and "..", and shared storage is always /sdcard.
fn canonical(p: &str) -> String {
    let mut v: Vec<&str> = vec![];
    for c in p.split('/') { match c { "" | "." => {} ".." => { v.pop(); } c => v.push(c) } }
    if v.starts_with(&["storage", "emulated", "0"]) { v.splice(..3, ["sdcard"]); }
    format!("/{}", v.join("/"))
}

// ---- open files --------------------------------------------------------------------------

fn number(vm: &mut Vm, x: u64) -> Option<i32> { vm.fd(r(x)).map(|f| f.file.as_raw_fd()) }
fn open_one(vm: &mut Vm, x: u64, call: &str) -> Result<i32, Stop> { match number(vm, x) { Some(f) => Ok(f), None => Err(failed(vm, call, libc::EBADF)) } }
/// Is it FileDescriptor.in, out or err?
fn standard(vm: &mut Vm, x: u64, names: &[&str]) -> Result<bool, Stop> { for n in names { if vm.get_static("Ljava/io/FileDescriptor;", n)? == x { return Ok(true) } } Ok(false) }
/// Part of a byte array: where it starts and how much of it there is.
pub fn part(vm: &mut Vm, b: u64, at: u64, len: u64) -> Result<(usize, usize), Stop> {
    let size = match vm.d(r(b)) { Data::Bytes(v) => v.len(), _ => return Err(vm.npe("buffer")) };
    let (at, len) = (n(at), n(len));
    if at < 0 || len < 0 || at as usize + len as usize > size { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={size}; regionStart={at}; regionLength={len}"))) }
    Ok((at as usize, len as usize))
}
pub fn unsigned(v: &mut [i8]) -> &mut [u8] { /* SAFETY: i8 and u8 look the same. */ unsafe { std::slice::from_raw_parts_mut(v.as_mut_ptr().cast(), v.len()) } }
fn memory(vm: &mut Vm, b: u64, at: usize, len: usize) -> &mut [u8] { match vm.dm(r(b)) { Data::Bytes(v) => unsigned(&mut v[at..at + len]), _ => &mut [] } }

/// Try a system call until it says something else than "not now". How many bytes it moved.
fn transfer(vm: &mut Vm, x: u64, call: &str, news: i16, mut go: impl FnMut(&mut Vm, i32) -> isize) -> Result<usize, Stop> {
    let f = open_one(vm, x, call)?;
    loop {
        let k = go(vm, f);
        if k >= 0 { return Ok(k as usize) }
        match errno() { libc::EINTR => {} libc::EAGAIN => vm.until_ready(r(x), &[(f, news)], None)?, e => return Err(failed(vm, call, e)) }
    }
}
/// What comes from the place where a file is to its end. The place stays, as it does on Android when a picture is read. None for what is no file.
pub fn rest(vm: &mut Vm, x: Ref) -> Option<Vec<u8>> {
    let f = std::fs::File::from(vm.fd(x)?.file.try_clone().ok()?);
    let at = (&f).stream_position().ok()?;
    let mut b = vec![0; f.metadata().ok().filter(|m| m.is_file())?.len().saturating_sub(at).min(256 << 20) as usize];
    let mut n = 0;
    while n < b.len() { match f.read_at(&mut b[n..], at + n as u64) { Ok(0) => break, Ok(k) => n += k, Err(e) if e.kind() == std::io::ErrorKind::Interrupted => {} Err(_) => return None } }
    b.truncate(n);
    Some(b)
}
pub fn register(g: &mut Registry) {
    g.def("azz/Files", "java/lang/Object", "", "", &[
        ("open", |vm, a, _| {
            let p = vm.s(r(a[0]));
            match open(vm, &p, n(a[1])) {
                Ok(file) => o(vm.new_fd(Fd { file, net: None })),
                // Files that the app has forgotten to close are closed as garbage: look for some, once.
                Err(libc::EMFILE | libc::ENFILE) => { vm.heap.since = vm.heap.limit + 1; vm.sleep(10)?; Err(vm.errno("open", libc::EMFILE)) }
                Err(e) => Err(vm.errno("open", e)),
            }
        }),
        // The place is -1 for the file's own one, which then moves on.
        ("read", |vm, a, _| {
            let ((from, len), at) = (part(vm, a[1], a[2], a[3])?, a[4] as i64);
            if len == 0 { return i(0) }
            if number(vm, a[0]).is_none() && standard(vm, a[0], &["in"])? { return i(-1) }
            // SAFETY: the array is as long as this until the call has returned.
            let k = transfer(vm, a[0], "read", libc::POLLIN, |vm, f| { let b = memory(vm, a[1], from, len).as_mut_ptr().cast(); unsafe { if at < 0 { libc::read(f, b, len) } else { libc::pread(f, b, len, at) } } })?;
            i(if k == 0 { -1 } else { k as i32 })
        }),
        ("write", |vm, a, _| {
            let ((from, len), at) = (part(vm, a[1], a[2], a[3])?, a[4] as i64);
            if len == 0 { return i(0) }
            if number(vm, a[0]).is_none() && standard(vm, a[0], &["out", "err"])? { let _ = std::io::Write::write_all(&mut std::io::stderr(), memory(vm, a[1], from, len)); return i(len as i32) }
            // SAFETY: as for reading.
            i(transfer(vm, a[0], "write", libc::POLLOUT, |vm, f| { let b = memory(vm, a[1], from, len).as_ptr().cast(); unsafe { if at < 0 { libc::write(f, b, len) } else { libc::pwrite(f, b, len, at) } } })? as i32)
        }),
        ("seek", |vm, a, _| {
            let f = open_one(vm, a[0], "lseek")?;
            let k = unsafe { libc::lseek(f, a[1] as i64, [libc::SEEK_SET, libc::SEEK_CUR, libc::SEEK_END][a[2] as usize % 3]) };
            if k < 0 { return Err(failed(vm, "lseek", errno())) }
            l(k)
        }),
        ("available", |vm, a, _| {
            let Some(f) = number(vm, a[0]) else { return if standard(vm, a[0], &["in"])? { i(0) } else { Err(failed(vm, "ioctl", libc::EBADF)) } };
            let m = match about(f) { Ok(m) => m, Err(e) => return Err(failed(vm, "fstat", code(e))) };
            if m.is_file() { return i((m.len() as i64 - unsafe { libc::lseek(f, 0, libc::SEEK_CUR) }).clamp(0, i32::MAX as i64) as i32) }
            let mut k = 0i32;
            if unsafe { libc::ioctl(f, libc::FIONREAD, &raw mut k) } < 0 { return Err(failed(vm, "ioctl", errno())) }
            i(k)
        }),
        ("truncate", |vm, a, _| { let f = open_one(vm, a[0], "ftruncate")?; if unsafe { libc::ftruncate(f, a[1] as i64) } < 0 { return Err(failed(vm, "ftruncate", errno())) } NOTHING }),
        ("sync", |vm, a, _| { let f = open_one(vm, a[0], "fsync")?; if unsafe { libc::fsync(f) } < 0 { return Err(failed(vm, "fsync", errno())) } NOTHING }),
        ("dup", |vm, a, _| {
            let f = open_one(vm, a[0], "fcntl")?;
            // SAFETY: the number is new, and ours.
            let file = unsafe { let d = libc::fcntl(f, libc::F_DUPFD_CLOEXEC, 0); if d < 0 { return Err(failed(vm, "fcntl", errno())) } OwnedFd::from_raw_fd(d) };
            o(vm.new_fd(Fd { file, net: None }))
        }),
        // Two ends: from the first comes what is written to the second.
        ("pipe", |vm, a, _| {
            let mut p = [0i32; 2];
            if unsafe { if a[0] != 0 { libc::socketpair(libc::AF_UNIX, libc::SOCK_STREAM, 0, p.as_mut_ptr()) } else { libc::pipe(p.as_mut_ptr()) } } < 0 { return Err(failed(vm, "pipe", errno())) }
            let v = p.map(|d| { let file = unsafe { libc::fcntl(d, libc::F_SETFD, libc::FD_CLOEXEC); libc::fcntl(d, libc::F_SETFL, libc::O_NONBLOCK); OwnedFd::from_raw_fd(d) }; vm.new_fd(Fd { file, net: None }) });
            o(vm.array("[Ljava/io/FileDescriptor;", v.to_vec()))
        }),
        ("stat(Ljava/lang/String;[J)", |vm, a, _| { let p = vm.s(r(a[0])); let v = look(vm, &p); if let Ok(v) = &v { fill(vm, a[1], v) } done(v.map(|_| ())) }),
        ("stat(Ljava/io/FileDescriptor;[J)", |vm, a, _| { let f = open_one(vm, a[0], "fstat")?; match about(f) { Ok(m) => { fill(vm, a[1], &facts(&m, m.mode())); NOTHING } Err(e) => Err(failed(vm, "fstat", code(e))) } }),
        ("access", |vm, a, _| {
            let (p, how) = (vm.s(r(a[0])), n(a[1]));
            if p == apk(vm) || above(vm, &p) { let left = if p == apk(vm) { 4 } else { 1 }; return done(if how & !left == 0 { Ok(()) } else { Err(libc::EACCES) }) }
            done(place(vm, &p).ok_or(libc::ENOENT).and_then(|q| c(&q)).and_then(|q| if unsafe { libc::access(q.as_ptr(), how & 7) } < 0 { Err(errno()) } else { Ok(()) }))
        }),
        // Names in order: apps come to rely on whatever order they see.
        ("list", |vm, a, _| {
            let p = vm.s(r(a[0]));
            let d = match place(vm, &p) { Some(q) => std::fs::read_dir(q).map_err(code), None => Err(if above(vm, &p) { libc::EACCES } else if p == apk(vm) { libc::ENOTDIR } else { libc::ENOENT }) };
            let mut v: Vec<String> = match d { Ok(d) => d.flatten().filter_map(|e| e.file_name().into_string().ok()).collect(), Err(e) => return Err(vm.errno("opendir", e)) };
            v.sort();
            let v = v.iter().map(|s| vm.str(s)).collect();
            o(vm.array("[Ljava/lang/String;", v))
        }),
        ("mkdir", |vm, a, _| {
            let p = vm.s(r(a[0]));
            done(match place(vm, &p) { Some(q) => std::fs::create_dir(q).map_err(code), None => Err(if above(vm, &p) { libc::EEXIST } else { libc::EACCES }) })
        }),
        ("remove", |vm, a, _| { let p = vm.s(r(a[0])); done(movable(vm, &p).and_then(|q| if q.symlink_metadata().map_err(code)?.is_dir() { std::fs::remove_dir(q) } else { std::fs::remove_file(q) }.map_err(code))) }),
        ("rename", |vm, a, _| { let (x, y) = (vm.s(r(a[0])), vm.s(r(a[1]))); done(movable(vm, &x).and_then(|x| std::fs::rename(x, movable(vm, &y)?).map_err(code))) }),
        ("chmod", |vm, a, _| { let p = vm.s(r(a[0])); done(movable(vm, &p).and_then(|q| c(&q)).and_then(|q| if unsafe { libc::chmod(q.as_ptr(), (a[1] & 0o777) as libc::mode_t) } < 0 { Err(errno()) } else { Ok(()) })) }),
        // The times of the last use and the last change; Long.MIN_VALUE leaves one as it is.
        ("touch", |vm, a, _| {
            let p = vm.s(r(a[0]));
            let t = [a[1] as i64, a[2] as i64].map(|t| if t == i64::MIN { libc::timespec { tv_sec: 0, tv_nsec: libc::UTIME_OMIT } } else { libc::timespec { tv_sec: t.div_euclid(1_000_000_000) as _, tv_nsec: t.rem_euclid(1_000_000_000) as _ } });
            done(place(vm, &p).ok_or(libc::ENOENT).and_then(|q| c(&q)).and_then(|q| if unsafe { libc::utimensat(libc::AT_FDCWD, q.as_ptr(), t.as_ptr(), libc::AT_SYMLINK_NOFOLLOW) } < 0 { Err(errno()) } else { Ok(()) }))
        }),
        // All bytes of the disk that a file is on, those that are free, and those that are free for the app. Null if there is no such file.
        ("space", |vm, a, _| {
            let p = vm.s(r(a[0]));
            let Some(q) = place(vm, &p).or_else(|| above(vm, &p).then(|| vm.ui.home.clone())).and_then(|q| c(&q).ok()) else { return NOTHING };
            // SAFETY: plain numbers, which the system fills in.
            let mut s: libc::statvfs = unsafe { std::mem::zeroed() };
            if unsafe { libc::statvfs(q.as_ptr(), &mut s) } < 0 { return NOTHING }
            #[allow(clippy::unnecessary_cast)]
            let v = [s.f_blocks as u64, s.f_bfree as u64, s.f_bavail as u64].map(|k| k.saturating_mul(s.f_frsize as u64).min(i64::MAX as u64) as i64);
            let k = vm.class("[J");
            o(vm.new_of(k, Data::Longs(v.to_vec())))
        }),
        ("canonical", |vm, a, _| { let p = canonical(&vm.s(r(a[0]))); o(vm.str(&p)) }),
        ("report", |vm, a, _| { let s = vm.s(r(a[0])); vm.report(s); NOTHING }),
    ]);

    // Offsets and lengths are in bytes, whatever kind of array it is.
    g.def("azz/Memory", "java/lang/Object", "", "", &[
        ("get", |vm, a, _| { let (at, w) = part(vm, a[0], a[1], a[2])?; l(join(memory(vm, a[0], at, w), a[3] != 0)) }),
        ("put", |vm, a, _| {
            let (at, w) = part(vm, a[0], a[1], a[2])?;
            let b = memory(vm, a[0], at, w);
            let v = if a[3] != 0 { a[4].to_le_bytes() } else { (a[4] << (64 - 8 * w.clamp(1, 8))).to_be_bytes() };
            b.iter_mut().zip(v).for_each(|(b, v)| *b = v);
            NOTHING
        }),
        // Then turn round every group of so many bytes, if there is more than one in it.
        ("copy", |vm, a, _| {
            let (from, to, w) = (r(a[0]), r(a[2]), n(a[5]).max(0) as usize);
            if from == 0 || to == 0 { return Err(vm.npe("buffer")) }
            // Out of its place, so that both can be held at the same time.
            let mut src = std::mem::replace(vm.dm(from), Data::None);
            let ok = (|| {
                let range = |at: u64, size: usize| { let (at, len) = (n(at), n(a[4])); (at >= 0 && len >= 0 && at as usize + len as usize <= size).then(|| at as usize..at as usize + len as usize) };
                let s = raw(&mut src)?;
                let x = range(a[1], s.len())?;
                let t = if from == to { let y = range(a[3], s.len())?; s.copy_within(x, y.start); &mut s[y] } else { let t = raw(vm.dm(to))?; let y = range(a[3], t.len())?; let t = &mut t[y]; t.copy_from_slice(&s[x]); t };
                if w > 1 { t.chunks_exact_mut(w).for_each(|g| g.reverse()) }
                Some(())
            })().is_some();
            *vm.dm(from) = src;
            if ok { NOTHING } else { Err(vm.throw("java/lang/IndexOutOfBoundsException", "")) }
        }),
        ("array", |vm, a, _| if a[0] == 0 { Err(vm.npe("buffer")) } else { Ok(vm.get(r(a[0]), "bytes")) }), ("offset", |vm, a, _| Ok(vm.get(r(a[0]), "offset"))),
        // Where the bytes of two arrays begin to differ, or -1.
        ("mismatch", |vm, a, _| {
            let k = { let (x, y) = (bytes(vm, a[0], a[1], a[4]), bytes(vm, a[2], a[3], a[4])); match (x, y) { (Some(x), Some(y)) => Some(x.iter().zip(y).position(|(x, y)| x != y).map_or(-1, |k| k as i32)), _ => None } };
            match k { Some(k) => i(k), None => Err(vm.throw("java/lang/IndexOutOfBoundsException", "")) }
        }),
    ]);
}

// ---- numbers in arrays -------------------------------------------------------------------

/// A number of 2, 4 or 8 bytes with its sign.
fn join(b: &[u8], little: bool) -> i64 {
    macro_rules! of { ($t:ty) => { { let b = b.try_into().unwrap(); (if little { <$t>::from_le_bytes(b) } else { <$t>::from_be_bytes(b) }) as i64 } } }
    match b.len() { 2 => of!(i16), 4 => of!(i32), 8 => of!(i64), _ => 0 }
}
/// The memory of an array of numbers.
fn raw(d: &mut Data) -> Option<&mut [u8]> {
    // SAFETY: plain numbers without gaps, of which any bytes make some.
    macro_rules! of { ($v:expr) => { unsafe { std::slice::from_raw_parts_mut($v.as_mut_ptr().cast(), size_of_val(&$v[..])) } } }
    Some(match d { Data::Bytes(v) => of!(v), Data::Chars(v) => of!(v), Data::Shorts(v) => of!(v), Data::Ints(v) => of!(v), Data::Longs(v) => of!(v), Data::Floats(v) => of!(v), Data::Doubles(v) => of!(v), _ => return None })
}
fn bytes(vm: &Vm, b: u64, at: u64, len: u64) -> Option<&[i8]> { let (at, len) = (n(at), n(len)); if at < 0 || len < 0 { return None } match vm.d(r(b)) { Data::Bytes(v) => v.get(at as usize..at as usize + len as usize), _ => None } }

#[cfg(test)]
mod tests {
    use super::*;
    use crate::host::{Host, Options};

    fn machine(name: &str) -> Option<(Box<Vm>, PathBuf)> {
        let apk = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/apps/out/language.apk");
        let data = std::env::temp_dir().join(format!("azzroid-{name}-{}", std::process::id()));
        Path::new(apk).exists().then(|| (Host::load(apk, &Options { data: data.clone(), ..Options::default() }).unwrap(), data))
    }
    fn thrown(vm: &mut Vm, x: R) -> String { match x { Ok(v) => format!("{}", v as i64), Err(Stop::Block) => "waits".into(), Err(Stop::Throw(e)) => { let c = vm.class_name(e); let t = vm.call(e, "getMessage()Ljava/lang/String;", &[]).ok().unwrap(); format!("{c}: {}", vm.s(r(t))) } } }

    /// Whatever the arguments are, there is an answer or an exception.
    #[test] fn natives_survive_anything() {
        let Some((mut vm, data)) = machine("natives") else { return };
        let home = vm.str("/data/data/x");
        let mut seen = 0;
        let mut x = 12345u64;
        let mut any = |n: usize| { x ^= x << 13; x ^= x >> 7; x ^= x << 17; (x % n as u64) as usize };
        let fd = { let p = vm.str("/sdcard/some"); vm.call_static("Lazz/Files;", "open(Ljava/lang/String;I)Ljava/io/FileDescriptor;", &[p as u64, (READ | WRITE | CREATE) as u64]).ok().unwrap() };
        let gone = vm.new("java/io/FileDescriptor", Data::None) as u64;
        let numbers: Vec<u64> = [0, 1, -1, 2, 5, 22, 100, 1 << 20, i32::MAX as i64, i32::MIN as i64, i64::MAX, i64::MIN].iter().map(|v| *v as u64).collect();
        let strings: Vec<u64> = ["", "/", "a", "/sdcard", "/sdcard/some", "/sdcard/../../..", "/data/data/./x/..", "a\0b", "/data/data/id.azzura.test.language/files", &"x/".repeat(3000)].iter().map(|s| vm.str(s) as u64).chain([0, home as u64]).collect();
        let bytes: Vec<u64> = [0, 1, 10, 100, 70000].iter().map(|n| vm.new_bytes(&vec![7; *n]) as u64).chain([0]).collect();
        let c = vm.class("[J");
        let longs: Vec<u64> = [0, 3, 10].iter().map(|n| vm.new_of(c, Data::Longs(vec![0; *n])) as u64).chain([0]).collect();
        let c = vm.class("[I");
        let ints = vm.new_of(c, Data::Ints(vec![5; 9])) as u64;
        let mut things: Vec<u64> = (0..6).map(|_| vm.new("java/lang/Object", Data::None) as u64).collect();
        things.push(0);
        let all = [
            ("Lazz/Files;", "open(Ljava/lang/String;I)Ljava/io/FileDescriptor; read(Ljava/io/FileDescriptor;[BIIJ)I write(Ljava/io/FileDescriptor;[BIIJ)I seek(Ljava/io/FileDescriptor;JI)J available(Ljava/io/FileDescriptor;)I truncate(Ljava/io/FileDescriptor;J)V sync(Ljava/io/FileDescriptor;)V dup(Ljava/io/FileDescriptor;)Ljava/io/FileDescriptor; pipe(Z)[Ljava/io/FileDescriptor; stat(Ljava/lang/String;[J)I stat(Ljava/io/FileDescriptor;[J)V access(Ljava/lang/String;I)I list(Ljava/lang/String;)[Ljava/lang/String; mkdir(Ljava/lang/String;)I remove(Ljava/lang/String;)I rename(Ljava/lang/String;Ljava/lang/String;)I chmod(Ljava/lang/String;I)I touch(Ljava/lang/String;JJ)I space(Ljava/lang/String;)[J canonical(Ljava/lang/String;)Ljava/lang/String;"),
            ("Lazz/Memory;", "get([BIIZ)J put([BIIZJ)V copy(Ljava/lang/Object;ILjava/lang/Object;III)V mismatch([BI[BII)I"),
            ("Lazz/Zlib;", "crc32(I[BII)I crc32c(I[BII)I adler32(I[BII)I inflater(Ljava/lang/Object;Z)V deflater(Ljava/lang/Object;IZ)V level(Ljava/lang/Object;II)V input(Ljava/lang/Object;II)V inflate(Ljava/lang/Object;[B[BII)I inflate(Ljava/lang/Object;[B[BII)I deflate(Ljava/lang/Object;[B[BIII)I deflate(Ljava/lang/Object;[B[BIII)I finish(Ljava/lang/Object;)V dictionary(Ljava/lang/Object;[BII)V tell(Ljava/lang/Object;I)J reset(Ljava/lang/Object;)V end(Ljava/lang/Object;)V index(Ljava/lang/Object;Ljava/io/FileDescriptor;)I find(Ljava/lang/Object;[B)I facts(Ljava/lang/Object;I[J)V part(Ljava/lang/Object;II)[B toDos(J)J fromDos(J)J"),
        ];
        for (class, sigs) in all {
            let sigs: Vec<&str> = sigs.split(' ').collect();
            for _ in 0..30_000 {
                let s = sigs[any(sigs.len())];
                let mut a = vec![];
                for p in s[s.find('(').unwrap() + 1..s.find(')').unwrap()].replace("[B", "b").replace("[J", "j").replace("Ljava/lang/String;", "S").replace("Ljava/io/FileDescriptor;", "F").replace("Ljava/lang/Object;", "O").chars() {
                    a.push(match p {
                        'I' => numbers[any(numbers.len())] as i32 as u64, 'J' => numbers[any(numbers.len())], 'Z' => any(2) as u64, 'S' => strings[any(strings.len())],
                        'b' => bytes[any(bytes.len())], 'j' => longs[any(longs.len())], 'F' => [fd, fd, gone, 0][any(4)],
                        _ if class == "Lazz/Memory;" => [bytes[any(bytes.len())], longs[any(longs.len())], ints, strings[0]][any(4)], _ => things[any(things.len())],
                    });
                }
                // More than there is memory for is asked for in no test.
                if s.starts_with("truncate") || s.starts_with("write") { *a.last_mut().unwrap() &= 0xFFFFF }
                if vm.call_static(class, s, &a).is_ok() { seen += 1 }
            }
        }
        assert!(seen > 30_000, "{seen}");
        // Nothing has been made outside of the folders of the app.
        let mut v: Vec<_> = std::fs::read_dir(&data).unwrap().flatten().map(|e| e.file_name().into_string().unwrap()).collect();
        v.sort();
        assert_eq!(v, ["id.azzura.test.language"]);
        std::fs::remove_dir_all(data).unwrap();
    }

    /// A link leads nowhere, whoever has put it there.
    #[test] fn links_are_not_followed() {
        let Some((mut vm, data)) = machine("links") else { return };
        let home = vm.ui.home.clone();
        std::fs::write(data.join("secret"), "s").unwrap();
        std::os::unix::fs::symlink(data.join("secret"), home.join("data/file")).unwrap();
        std::os::unix::fs::symlink(&data, home.join("data/folder")).unwrap();
        let mut run = |sig: &str, p: &str, how: u64| { let p = vm.str(&format!("/data/data/id.azzura.test.language/{p}")); let x = vm.call_static("Lazz/Files;", sig, &[p as u64, how]); thrown(&mut vm, x) };
        let open = "open(Ljava/lang/String;I)Ljava/io/FileDescriptor;";
        for p in ["file", "folder/secret", "folder/new", "../../../secret", "files/../../../../secret"] { for how in [READ, WRITE | CREATE] { let s = run(open, p, how as u64); assert!(s.starts_with("android.system.ErrnoException: "), "{p} {how}: {s}") } }
        assert_ne!(run("mkdir(Ljava/lang/String;)I", "folder/made", 0), "0");
        assert_ne!(run("remove(Ljava/lang/String;)I", "folder/secret", 0), "0");
        assert_eq!(std::fs::read(data.join("secret")).unwrap(), b"s");
        std::fs::remove_dir_all(data).unwrap();
    }
}
