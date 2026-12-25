//! Sockets and names for apps: what `azz.Net` in the Java library stands on. Every socket is non-blocking underneath.
//! A call that has to wait gives the machine back, and is made again when `poll` says that there is news.
pub mod curve;
pub mod der;
pub mod policy;
pub mod status;
pub mod suffix;
pub mod tls;
pub mod x509;
use crate::heap::*;
use crate::rt::*;
use crate::vm::*;
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr, ToSocketAddrs};
use std::os::fd::{AsRawFd, FromRawFd, OwnedFd};
use std::os::unix::net::UnixStream;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

/// What a java.io.FileDescriptor holds. Apps never see the number. The file is closed when the object is, or when it is garbage.
pub struct Fd { pub file: OwnedFd, pub net: Option<Net> }
/// What has to be known about a socket besides its number.
pub struct Net { stream: bool, v6: bool, /** What it was told, for when it has to be made anew for the other family; see `option`. */ options: Vec<(i32, i32)>, connecting: bool, bound: bool, /** Only for this computer. */ inside: bool }
impl Net { fn new(stream: bool, v6: bool, bound: bool) -> Option<Net> { Some(Net { stream, v6, options: vec![], connecting: false, bound, inside: false }) } }

/// Errors with their numbers on Linux, which are the ones an app knows, and on the system this is built for.
const ERRORS: &[(i32, i32, &str, &str)] = &[
    (1, libc::EPERM, "EPERM", "Operation not permitted"), (2, libc::ENOENT, "ENOENT", "No such file or directory"), (4, libc::EINTR, "EINTR", "Interrupted system call"), (5, libc::EIO, "EIO", "I/O error"), (9, libc::EBADF, "EBADF", "Bad file descriptor"),
    (11, libc::EAGAIN, "EAGAIN", "Try again"), (12, libc::ENOMEM, "ENOMEM", "Out of memory"), (13, libc::EACCES, "EACCES", "Permission denied"), (16, libc::EBUSY, "EBUSY", "Device or resource busy"), (17, libc::EEXIST, "EEXIST", "File exists"), (18, libc::EXDEV, "EXDEV", "Invalid cross-device link"),
    (20, libc::ENOTDIR, "ENOTDIR", "Not a directory"), (21, libc::EISDIR, "EISDIR", "Is a directory"), (22, libc::EINVAL, "EINVAL", "Invalid argument"), (24, libc::EMFILE, "EMFILE", "Too many open files"), (27, libc::EFBIG, "EFBIG", "File too large"), (28, libc::ENOSPC, "ENOSPC", "No space left on device"),
    (29, libc::ESPIPE, "ESPIPE", "Illegal seek"), (30, libc::EROFS, "EROFS", "Read-only file system"), (32, libc::EPIPE, "EPIPE", "Broken pipe"), (36, libc::ENAMETOOLONG, "ENAMETOOLONG", "File name too long"), (39, libc::ENOTEMPTY, "ENOTEMPTY", "Directory not empty"), (40, libc::ELOOP, "ELOOP", "Too many symbolic links encountered"),
    (88, libc::ENOTSOCK, "ENOTSOCK", "Socket operation on non-socket"), (89, libc::EDESTADDRREQ, "EDESTADDRREQ", "Destination address required"), (90, libc::EMSGSIZE, "EMSGSIZE", "Message too long"), (92, libc::ENOPROTOOPT, "ENOPROTOOPT", "Protocol not available"), (93, libc::EPROTONOSUPPORT, "EPROTONOSUPPORT", "Protocol not supported"),
    (95, libc::EOPNOTSUPP, "EOPNOTSUPP", "Operation not supported on transport endpoint"), (97, libc::EAFNOSUPPORT, "EAFNOSUPPORT", "Address family not supported by protocol"), (98, libc::EADDRINUSE, "EADDRINUSE", "Address already in use"), (99, libc::EADDRNOTAVAIL, "EADDRNOTAVAIL", "Cannot assign requested address"),
    (100, libc::ENETDOWN, "ENETDOWN", "Network is down"), (101, libc::ENETUNREACH, "ENETUNREACH", "Network is unreachable"), (103, libc::ECONNABORTED, "ECONNABORTED", "Software caused connection abort"), (104, libc::ECONNRESET, "ECONNRESET", "Connection reset by peer"), (105, libc::ENOBUFS, "ENOBUFS", "No buffer space available"),
    (106, libc::EISCONN, "EISCONN", "Transport endpoint is already connected"), (107, libc::ENOTCONN, "ENOTCONN", "Transport endpoint is not connected"), (110, libc::ETIMEDOUT, "ETIMEDOUT", "Connection timed out"), (111, libc::ECONNREFUSED, "ECONNREFUSED", "Connection refused"), (112, libc::EHOSTDOWN, "EHOSTDOWN", "Host is down"),
    (113, libc::EHOSTUNREACH, "EHOSTUNREACH", "No route to host"), (114, libc::EALREADY, "EALREADY", "Operation already in progress"), (115, libc::EINPROGRESS, "EINPROGRESS", "Operation now in progress"),
];
fn errno() -> i32 { std::io::Error::last_os_error().raw_os_error().unwrap_or(0) }

impl Vm {
    /// An android.system.ErrnoException for what the system said to `call`.
    pub fn errno(&mut self, call: &str, code: i32) -> Stop {
        let s = self.throw("android/system/ErrnoException", "");
        if let Stop::Throw(e) = s { let n = self.str(call); self.set(e, "functionName", n as u64); self.set(e, "errno", ERRORS.iter().find(|x| x.1 == code).map_or(code, |x| x.0) as u32 as u64) }
        s
    }
    /// The file of a java.io.FileDescriptor, if it is open.
    pub fn fd(&mut self, r: Ref) -> Option<&mut Fd> { match self.dm(r) { Data::Any(a) => a.downcast_mut(), _ => None } }
    pub fn new_fd(&mut self, f: Fd) -> Ref { self.new("java/io/FileDescriptor", Data::Any(Box::new(f))) }
    /// Close it. Whoever waits for it finds out at once.
    pub fn close_fd(&mut self, r: Ref) { if let Some(n) = self.fd(r).map(|f| f.file.as_raw_fd()) { self.poke_fd(n); *self.dm(r) = Data::None } }
    /// Too many files are open. The app may have forgotten to close some, which is garbage by now: have it collected and try again for a moment. `Ok` means that it was of no use, or that the error is another one.
    pub fn out_of_files(&mut self, e: i32) -> Result<(), Stop> {
        if e != libc::EMFILE { return Ok(()) }
        if self.th.wake.is_none() { self.heap.since = self.heap.limit + 1 }
        self.until(Some(200))
    }
    /// May the app use the network? Otherwise sockets fail as they do on a phone.
    pub fn may_connect(&self) -> bool { self.asks_for("android.permission.INTERNET") }
    /// Does the app's manifest ask for this permission?
    pub fn asks_for(&self, permission: &str) -> bool { ["uses-permission", "uses-permission-sdk-23"].iter().any(|t| self.ui.manifest.find(t).any(|k| k.attr("name").and_then(|a| self.ui.attr_text(a)).as_deref() == Some(permission))) }
}

/// Work that this program has to wait for, done beside it: looking up names. Its end of the pipe closes when it is done.
struct Lookup<T> { done: Arc<Mutex<Option<(T, Instant)>>>, wake: UnixStream }
impl<T: Send + Clone + Default + 'static> Lookup<T> {
    fn start(work: impl FnOnce() -> T + Send + 'static) -> std::io::Result<Lookup<T>> {
        let (wake, end) = UnixStream::pair()?;
        let done = Arc::new(Mutex::new(None));
        let to = done.clone();
        std::thread::Builder::new().stack_size(512 << 10).spawn(move || { let r = work(); if let Ok(mut d) = to.lock() { *d = Some((r, Instant::now())) } drop(end) })?;
        Ok(Lookup { done, wake })
    }
    /// What it found, once it has. Nothing, if it failed badly.
    fn result(&self) -> Option<T> { let gone = Arc::strong_count(&self.done) == 1; match &*self.done.lock().ok()? { Some(r) => Some(r.0.clone()), None => gone.then(T::default) } }
    fn running(&self) -> bool { Arc::strong_count(&self.done) > 1 && matches!(self.done.lock().as_deref(), Ok(None)) }
    /// Found longer ago than this.
    fn older(&self, than: u64) -> bool { matches!(self.done.lock().as_deref(), Ok(Some((_, t))) if t.elapsed() > Duration::from_secs(than)) }
}
#[derive(Default)]
pub struct Names { hosts: std::collections::HashMap<String, Lookup<Vec<IpAddr>>>, addresses: std::collections::HashMap<IpAddr, Lookup<Option<String>>>, /** What the app has received and sent: bytes, then packets, more or less. */ traffic: [i64; 4] }
impl Names {
    /// What to wait for before one more is looked up, if there are many already.
    fn full(&self) -> Option<Vec<(i32, i16)>> {
        let v: Vec<_> = self.hosts.values().filter(|l| l.running()).map(|l| &l.wake).chain(self.addresses.values().filter(|l| l.running()).map(|l| &l.wake)).map(|w| (w.as_raw_fd(), libc::POLLIN)).collect();
        (v.len() >= 16).then_some(v)
    }
    fn count(&mut self, sent: bool, n: isize) { let k = sent as usize; self.traffic[k] += n as i64; self.traffic[2 + k] += 1 + n as i64 / 1460 }
}

/// Writing to nobody is an error and no signal.
#[cfg(target_os = "linux")] const QUIET: i32 = libc::MSG_NOSIGNAL;
#[cfg(not(target_os = "linux"))] const QUIET: i32 = 0;
const TIMEOUT: &str = "java/net/SocketTimeoutException";
const SOCKET: &str = "java/net/SocketException";
const UNREACHABLE: &str = "java/net/PortUnreachableException";
fn r(v: u64) -> Ref { v as Ref }
fn n(v: u64) -> i32 { v as i32 }
fn closed(vm: &mut Vm) -> Stop { vm.throw(SOCKET, "Socket closed") }
/// The socket and its number.
fn socket(vm: &mut Vm, x: u64) -> Result<(i32, &mut Fd), Stop> {
    if vm.fd(r(x)).is_none_or(|f| f.net.is_none()) { return Err(closed(vm)) }
    let f = vm.fd(r(x)).unwrap();
    Ok((f.file.as_raw_fd(), f))
}
/// Part of a byte array: where it starts and how much of it there is.
fn part(vm: &mut Vm, b: u64, at: u64, len: u64) -> Result<(usize, usize), Stop> {
    let size = match vm.d(r(b)) { Data::Bytes(v) => v.len(), _ => return Err(vm.npe("buffer")) };
    let (at, len) = (n(at), n(len));
    if at < 0 || len < 0 || at as usize + len as usize > size { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={size}; regionStart={at}; regionLength={len}"))) }
    Ok((at as usize, len as usize))
}
fn memory(vm: &mut Vm, b: u64, at: usize, len: usize) -> &mut [u8] { match vm.dm(r(b)) { Data::Bytes(v) => { let v = &mut v[at..at + len]; /* SAFETY: i8 and u8 look the same. */ unsafe { std::slice::from_raw_parts_mut(v.as_mut_ptr().cast(), len) } } _ => &mut [] } }

// ---- addresses ---------------------------------------------------------------------------

type Raw = (libc::sockaddr_storage, libc::socklen_t);
/// An address as Java has it, 4 or 16 bytes or none for "any", in the form that a socket of this family takes.
fn raw(v6: bool, a: &[u8], scope: u32, port: u16) -> Option<Raw> {
    // SAFETY: all of these are plain numbers, for which zero is a value, and sockaddr_storage has room for each.
    let mut s: libc::sockaddr_storage = unsafe { std::mem::zeroed() };
    let n = if v6 {
        let b: [u8; 16] = match a.len() { 4 => { let mut b = [0; 16]; b[10] = 255; b[11] = 255; b[12..].copy_from_slice(a); b } 16 => a.try_into().ok()?, 0 => [0; 16], _ => return None };
        let t = unsafe { &mut *(&raw mut s).cast::<libc::sockaddr_in6>() };
        t.sin6_family = libc::AF_INET6 as libc::sa_family_t; t.sin6_port = port.to_be(); t.sin6_addr.s6_addr = b; t.sin6_scope_id = scope;
        size_of::<libc::sockaddr_in6>()
    } else {
        let b: [u8; 4] = match a.len() { 4 => a.try_into().ok()?, 0 => [0; 4], 16 => Ipv6Addr::from(<[u8; 16]>::try_from(a).ok()?).to_ipv4_mapped()?.octets(), _ => return None };
        let t = unsafe { &mut *(&raw mut s).cast::<libc::sockaddr_in>() };
        t.sin_family = libc::AF_INET as libc::sa_family_t; t.sin_port = port.to_be(); t.sin_addr.s_addr = u32::from_ne_bytes(b);
        size_of::<libc::sockaddr_in>()
    };
    #[cfg(any(target_os = "macos", target_os = "ios"))] { s.ss_len = n as u8 }
    Some((s, n as libc::socklen_t))
}
/// The bytes of an address, the interface it belongs to and the port.
pub fn cooked(s: &libc::sockaddr_storage) -> Option<(Vec<u8>, u32, u16)> {
    // SAFETY: the family says which of the two it is, and any bytes make one.
    match s.ss_family as i32 {
        libc::AF_INET => { let t = unsafe { &*(&raw const *s).cast::<libc::sockaddr_in>() }; Some((t.sin_addr.s_addr.to_ne_bytes().to_vec(), 0, u16::from_be(t.sin_port))) }
        libc::AF_INET6 => { let t = unsafe { &*(&raw const *s).cast::<libc::sockaddr_in6>() }; let a = Ipv6Addr::from(t.sin6_addr.s6_addr); Some((a.to_ipv4_mapped().map_or(a.octets().to_vec(), |v| v.octets().to_vec()), t.sin6_scope_id, u16::from_be(t.sin6_port))) }
        _ => None,
    }
}
fn is_local(a: &[u8]) -> bool { match a.len() { 4 => a[0] == 127 || a == [0; 4], 16 => { let a = Ipv6Addr::from(<[u8; 16]>::try_from(a).unwrap()); a.is_loopback() || a.is_unspecified() || a.to_ipv4_mapped().is_some_and(|v| v.is_loopback()) } _ => true } }

// ---- making sockets ----------------------------------------------------------------------

fn make(v6: bool, stream: bool) -> Result<OwnedFd, i32> {
    // SAFETY: ordinary system calls on a number that is ours from here on.
    unsafe {
        let s = libc::socket(if v6 { libc::AF_INET6 } else { libc::AF_INET }, if stream { libc::SOCK_STREAM } else { libc::SOCK_DGRAM }, 0);
        if s < 0 { return Err(errno()) }
        let s = ours(s);
        if v6 { set(s.as_raw_fd(), libc::IPPROTO_IPV6, libc::IPV6_V6ONLY, &0i32.to_ne_bytes())? }
        // Otherwise packets of more than 9 KB are refused.
        #[cfg(target_os = "macos")] if !stream { set(s.as_raw_fd(), libc::SOL_SOCKET, libc::SO_SNDBUF, &65535i32.to_ne_bytes())? }
        Ok(s)
    }
}
/// The number of the interface that leads nowhere but back to this computer.
fn loopback() -> u32 { unsafe { libc::if_nametoindex(if cfg!(target_os = "macos") { c"lo0" } else { c"lo" }.as_ptr()) } }
/// Tie a socket to that interface, so that nobody else can reach it. Linux before 5.7 lets only administrators do so: there what comes from elsewhere is only thrown away.
fn keep_inside(s: i32, v6: bool) {
    #[cfg(target_os = "macos")] let _ = if v6 { set(s, libc::IPPROTO_IPV6, 125 /* IPV6_BOUND_IF */, &loopback().to_ne_bytes()) } else { set(s, libc::IPPROTO_IP, 25 /* IP_BOUND_IF */, &loopback().to_ne_bytes()) };
    #[cfg(not(target_os = "macos"))] let _ = (v6, set(s, libc::SOL_SOCKET, libc::SO_BINDTODEVICE, b"lo\0"));
}
/// How far a packet may go.
fn far(s: i32, v6: bool, ttl: i32) { if ttl > 0 { let _ = if v6 { set(s, libc::IPPROTO_IPV6, libc::IPV6_UNICAST_HOPS, &ttl.to_ne_bytes()) } else { set(s, libc::IPPROTO_IP, libc::IP_TTL, &ttl.to_ne_bytes()) }; } }
/// Ask an address for an echo, for which most systems have a socket that needs no rights. Only its answers arrive there.
fn ping(a: &[u8], scope: u32, ttl: i32) -> Option<OwnedFd> {
    let v6 = a.len() == 16;
    let (to, k) = raw(v6, a, scope, 0)?;
    // Type, code, checksum, a number that the system replaces by its own, a sequence number and something to send back.
    let mut m = [if v6 { 128 } else { 8 }, 0, 0, 0, 0x41, 0x7a, 0, 1, 1, 2, 3, 4, 5, 6, 7, 8];
    let sum = m.chunks(2).map(|c| u16::from_be_bytes([c[0], c[1]]) as u32).sum::<u32>();
    if !v6 { m[2..4].copy_from_slice(&(!(sum + (sum >> 16)) as u16).to_be_bytes()) }
    // SAFETY: ordinary system calls on a number that is ours from here on.
    unsafe {
        let s = libc::socket(if v6 { libc::AF_INET6 } else { libc::AF_INET }, libc::SOCK_DGRAM, if v6 { libc::IPPROTO_ICMPV6 } else { libc::IPPROTO_ICMP });
        if s < 0 { return None }
        let s = ours(s);
        far(s.as_raw_fd(), v6, ttl);
        (libc::connect(s.as_raw_fd(), (&raw const to).cast(), k) == 0 && libc::send(s.as_raw_fd(), m.as_ptr().cast(), m.len(), QUIET) > 0).then_some(s)
    }
}
/// Begin a connection to the port that is for echoes. Hardly anybody has it, but most say so.
fn knock(a: &[u8], scope: u32, ttl: i32) -> Option<OwnedFd> {
    let v6 = a.len() == 16;
    let (to, k) = raw(v6, a, scope, 7)?;
    let s = make(v6, true).ok()?;
    far(s.as_raw_fd(), v6, ttl);
    // Refused at once is an answer too, which `answered` finds.
    (unsafe { libc::connect(s.as_raw_fd(), (&raw const to).cast(), k) } == 0 || matches!(errno(), libc::EINPROGRESS | libc::EINTR | libc::ECONNREFUSED)).then_some(s)
}
/// Take over a number that the system has just given to us.
unsafe fn ours(s: i32) -> OwnedFd { unsafe { libc::fcntl(s, libc::F_SETFD, libc::FD_CLOEXEC); libc::fcntl(s, libc::F_SETFL, libc::O_NONBLOCK); OwnedFd::from_raw_fd(s) } }
fn set(s: i32, level: i32, name: i32, v: &[u8]) -> Result<(), i32> { if unsafe { libc::setsockopt(s, level, name, v.as_ptr().cast(), v.len() as _) } < 0 { Err(errno()) } else { Ok(()) } }
fn get(s: i32, level: i32, name: i32) -> Result<i32, i32> { let (mut v, mut n) = (0i32, 4); if unsafe { libc::getsockopt(s, level, name, (&raw mut v).cast(), &mut n) } < 0 { Err(errno()) } else { Ok(v) } }
fn name(s: i32, peer: bool) -> Result<(Vec<u8>, u32, u16), i32> {
    let mut a: libc::sockaddr_storage = unsafe { std::mem::zeroed() };
    let mut n = size_of_val(&a) as libc::socklen_t;
    let p = (&raw mut a).cast();
    if unsafe { if peer { libc::getpeername(s, p, &mut n) } else { libc::getsockname(s, p, &mut n) } } < 0 { return Err(errno()) }
    cooked(&a).ok_or(libc::EAFNOSUPPORT)
}
impl Fd {
    /// A socket that can reach this address: it was made for IPv4, and only when it is needed becomes one for both. It keeps its number, as threads may be waiting for it.
    fn reach(&mut self, a: &[u8]) -> Result<(), i32> {
        let s = self.file.as_raw_fd();
        let Some(net) = &mut self.net else { return Err(libc::ENOTSOCK) };
        if net.v6 || a.len() < 16 || raw(false, a, 0, 0).is_some() { return Ok(()) }
        let both = make(true, net.stream)?;
        for (k, v) in &net.options { let _ = apply(both.as_raw_fd(), true, *k, *v); }
        if net.inside { keep_inside(both.as_raw_fd(), true) }
        let old = if net.bound { Some(name(s, false)?) } else { None };
        // SAFETY: both numbers are ours.
        if unsafe { libc::dup2(both.as_raw_fd(), s) } < 0 { return Err(errno()) }
        unsafe { libc::fcntl(s, libc::F_SETFD, libc::FD_CLOEXEC) };
        net.v6 = true;
        match old { Some((a, _, port)) => self.bind(if a == [0; 4] { &[] } else { &a }, 0, port), None => Ok(()) }
    }
    fn bind(&mut self, a: &[u8], scope: u32, port: u16) -> Result<(), i32> {
        self.reach(a)?;
        let Some(net) = &mut self.net else { return Err(libc::ENOTSOCK) };
        let (s, k) = raw(net.v6, a, scope, port).ok_or(libc::EAFNOSUPPORT)?;
        if unsafe { libc::bind(self.file.as_raw_fd(), (&raw const s).cast(), k) } < 0 { return Err(errno()) }
        net.bound = true;
        Ok(())
    }
}
const LINGER: i32 = 0x80;
const INTERFACE: i32 = 0x1f;
/// Where the system keeps an option, by its number in java.net.SocketOptions; SO_REUSEPORT is 14 and the time to live of multicast packets 10.
/// Of some a socket for both families has two, but macOS only takes those for IPv6 then, which are good for both.
fn option(k: i32, v6: bool) -> Option<&'static [(i32, i32)]> {
    use libc::*;
    macro_rules! family { ($four:expr, $six:expr) => { if !v6 { &[(IPPROTO_IP, $four)] } else if cfg!(target_os = "macos") { &[(IPPROTO_IPV6, $six)] } else { &[(IPPROTO_IPV6, $six), (IPPROTO_IP, $four)] } } }
    Some(match k {
        0x01 => &[(IPPROTO_TCP, TCP_NODELAY)], 0x04 => &[(SOL_SOCKET, SO_REUSEADDR)], 0x08 => &[(SOL_SOCKET, SO_KEEPALIVE)], 0x0e => &[(SOL_SOCKET, SO_REUSEPORT)], 0x20 => &[(SOL_SOCKET, SO_BROADCAST)], 0x1001 => &[(SOL_SOCKET, SO_SNDBUF)], 0x1002 => &[(SOL_SOCKET, SO_RCVBUF)], 0x1003 => &[(SOL_SOCKET, SO_OOBINLINE)],
        0x03 => family!(IP_TOS, IPV6_TCLASS), 0x0a => family!(IP_MULTICAST_TTL, IPV6_MULTICAST_HOPS), 0x12 => family!(IP_MULTICAST_LOOP, IPV6_MULTICAST_LOOP), INTERFACE => family!(IP_MULTICAST_IF, IPV6_MULTICAST_IF), LINGER => &[(SOL_SOCKET, SO_LINGER)], _ => return None,
    })
}
fn apply(s: i32, v6: bool, k: i32, v: i32) -> Result<(), i32> {
    for (level, name) in option(k, v6).ok_or(libc::ENOPROTOOPT)? {
        let v = match k {
            // Closing would hold up every thread of the app for so many seconds. The system only hears of 0, which means "break off".
            LINGER => [((v == 0) as i32).to_ne_bytes(), [0; 4]].concat(),
            // An ip_mreqn, whose last number says which interface.
            INTERFACE if *level == libc::IPPROTO_IP => [[0; 4], [0; 4], v.to_ne_bytes()].concat(),
            _ => v.to_ne_bytes().to_vec(),
        };
        set(s, *level, *name, &v)?
    }
    Ok(())
}
fn address(vm: &Vm, a: u64) -> Vec<u8> { if a == 0 { vec![] } else { vm.bytes(r(a)) } }
/// The same for something to be reached, where "any" is this computer.
fn target(vm: &Vm, a: u64) -> Vec<u8> { let a = address(vm, a); if !a.is_empty() && a.iter().all(|b| *b == 0) { if a.len() == 4 { vec![127, 0, 0, 1] } else { Ipv6Addr::LOCALHOST.octets().to_vec() } } else { a } }

/// A phone lets an app have many more open files than the 256 of macOS or the 1024 of most Linux systems.
fn more_files() {
    // SAFETY: two numbers of our own.
    unsafe {
        let mut l: libc::rlimit = std::mem::zeroed();
        if libc::getrlimit(libc::RLIMIT_NOFILE, &mut l) == 0 && l.rlim_cur < 10240 { l.rlim_cur = l.rlim_max.min(10240); libc::setrlimit(libc::RLIMIT_NOFILE, &l); }
    }
}

pub fn register(g: &mut Registry) {
    more_files();
    tls::register(g);
    x509::register(g);
    policy::register(g);
    g.def("azz/Net", "java/lang/Object", "", "", &[
        ("socket", |vm, a, m| {
            if !vm.may_connect() { vm.report("network access: the app's manifest does not ask for android.permission.INTERNET".into()); return Err(vm.errno("socket", libc::EACCES)) }
            let stream = a[0] != 0;
            // One for packets hears from both families at once, unless the app or the system wants only IPv4.
            let both = if stream || m.argc() > 1 && a[1] != 0 { None } else { make(true, false).ok() };
            let v6 = both.is_some();
            let mut net = Net::new(stream, v6, false).unwrap();
            net.inside = vm.ui.offline;
            match both.map_or_else(|| make(false, stream), Ok) { Ok(file) => { if net.inside { keep_inside(file.as_raw_fd(), v6) } o(vm.new_fd(Fd { file, net: Some(net) })) } Err(e) => { vm.out_of_files(e)?; Err(vm.errno("socket", e)) } }
        }),
        ("bind", |vm, a, _| { let b = address(vm, a[1]); let done = socket(vm, a[0])?.1.bind(&b, a[2] as u32, a[3] as u16); done.map_err(|e| vm.errno("bind", e))?; NOTHING }),
        // A server that listens everywhere does so for both families, if the system has both.
        ("listen", |vm, a, _| {
            let (scope, port, backlog) = (a[2] as u32, a[3] as u16, n(a[4]));
            let b = address(vm, a[1]);
            let (s, f) = socket(vm, a[0])?;
            if b.is_empty() { let _ = f.reach(&[0; 16]); }
            f.bind(&b, scope, port).map_err(|e| vm.errno("bind", e))?;
            if unsafe { libc::listen(s, if backlog > 0 { backlog } else { 50 }) } < 0 { return Err(vm.errno("listen", errno())) }
            NOTHING
        }),
        ("connect", |vm, a, _| {
            let (to, ms, offline) = (target(vm, a[1]), n(a[4]), vm.ui.offline);
            let (s, f) = socket(vm, a[0])?;
            if !f.net.as_ref().unwrap().connecting {
                if offline && !is_local(&to) { return Err(vm.errno("connect", libc::ENETUNREACH)) }
                let started = f.reach(&to).and_then(|_| {
                    let net = f.net.as_ref().unwrap();
                    let (t, k) = raw(net.v6, &to, a[2] as u32, a[3] as u16).ok_or(libc::EAFNOSUPPORT)?;
                    if unsafe { libc::connect(s, (&raw const t).cast(), k) } == 0 {
                        // What others have sent before must not be taken for something from there.
                        if !net.stream { for _ in 0..10_000 { if unsafe { libc::recv(s, [0u8].as_mut_ptr().cast(), 1, 0) } < 0 { break } } }
                        return Ok(true)
                    }
                    match errno() { libc::EINPROGRESS | libc::EINTR | libc::EALREADY => Ok(false), e => Err(e) }
                });
                match started { Ok(true) => return z(true), Ok(false) => f.net.as_mut().unwrap().connecting = true, Err(e) => return Err(vm.errno("connect", e)) }
                if ms < 0 { return z(false) }
            }
            connected(vm, a[0], ms)
        }),
        // Has a connection come about that was started without waiting?
        ("finish", |vm, a, _| connected(vm, a[0], n(a[1]))),
        ("accept", |vm, a, _| loop {
            let (s, f) = socket(vm, a[0])?;
            let Net { v6, inside, .. } = *f.net.as_ref().unwrap();
            let c = unsafe { libc::accept(s, std::ptr::null_mut(), std::ptr::null_mut()) };
            if c >= 0 {
                // SAFETY: the system has just given it to us.
                let file = unsafe { ours(c) };
                if inside && !name(c, true).is_ok_and(|x| is_local(&x.0)) { continue }
                return o(vm.new_fd(Fd { file, net: Net::new(true, v6, true) }));
            }
            match errno() {
                libc::EAGAIN => { if n(a[1]) < 0 { return NOTHING } wait(vm, a[0], s, libc::POLLIN, n(a[1]))?; return Err(vm.throw(TIMEOUT, "Poll timed out")) }
                libc::EINTR | libc::ECONNABORTED => {}
                e => { vm.out_of_files(e)?; return Err(vm.errno("accept", e)) }
            }
        }),
        ("read", |vm, a, _| {
            let s = socket(vm, a[0])?.0;
            let (at, len) = part(vm, a[1], a[2], a[3])?;
            if len == 0 { return i(0) }
            loop {
                let b = memory(vm, a[1], at, len);
                let k = unsafe { libc::recv(s, b.as_mut_ptr().cast(), len, 0) };
                if k > 0 { vm.names.count(false, k); return i(k as i32) }
                if k == 0 { return i(-1) }
                match errno() {
                    libc::EINTR => {}
                    libc::EAGAIN => { if n(a[4]) < 0 { return i(0) } wait(vm, a[0], s, libc::POLLIN, n(a[4]))?; return Err(vm.throw(TIMEOUT, "Read timed out")) }
                    e => return Err(broken(vm, e)),
                }
            }
        }),
        ("write", |vm, a, _| {
            let s = socket(vm, a[0])?.0;
            let (at, len) = part(vm, a[1], a[2], a[3])?;
            if len == 0 { return i(0) }
            loop {
                let b = memory(vm, a[1], at, len);
                let k = unsafe { libc::send(s, b.as_ptr().cast(), len, QUIET) };
                if k >= 0 { vm.names.count(true, k); return i(k as i32) }
                match errno() {
                    libc::EINTR => {}
                    libc::EAGAIN => { if n(a[4]) < 0 { return i(0) } wait(vm, a[0], s, libc::POLLOUT, 0)? }
                    e => return Err(broken(vm, e)),
                }
            }
        }),
        // One packet to somebody, or without an address to whom the socket is connected.
        ("send", |vm, a, _| {
            let (to, offline) = (target(vm, a[4]), vm.ui.offline);
            let (at, len) = part(vm, a[1], a[2], a[3])?;
            let (s, f) = socket(vm, a[0])?;
            let there = if to.is_empty() { Ok(None) } else if offline && !is_local(&to) { Err(libc::ENETUNREACH) } else { f.reach(&to).and_then(|_| raw(f.net.as_ref().unwrap().v6, &to, a[5] as u32, a[6] as u16).map(Some).ok_or(libc::EAFNOSUPPORT)) };
            let there = there.map_err(|e| vm.errno("sendto", e))?;
            loop {
                let b = memory(vm, a[1], at, len);
                let k = unsafe { match &there { Some((t, n)) => libc::sendto(s, b.as_ptr().cast(), len, QUIET, (&raw const *t).cast(), *n), None => libc::send(s, b.as_ptr().cast(), len, QUIET) } };
                if k >= 0 { vm.names.count(true, k); return i(k as i32) }
                match errno() {
                    libc::EINTR => {}
                    libc::EAGAIN => { if n(a[7]) < 0 { return i(-1) } wait(vm, a[0], s, libc::POLLOUT, n(a[7]))?; return Err(vm.throw(TIMEOUT, "Poll timed out")) }
                    libc::ECONNREFUSED => return Err(vm.throw(UNREACHABLE, "ICMP Port Unreachable")),
                    e => return Err(vm.errno("sendto", e)),
                }
            }
        }),
        // One packet and who has sent it: the address goes to a[4], and how long that is, its scope and the port to a[5].
        ("receive", |vm, a, _| {
            let (s, f) = socket(vm, a[0])?;
            let inside = f.net.as_ref().unwrap().inside;
            let (at, len) = part(vm, a[1], a[2], a[3])?;
            loop {
                let mut from: libc::sockaddr_storage = unsafe { std::mem::zeroed() };
                let mut size = size_of_val(&from) as libc::socklen_t;
                // Without any room macOS would not take the packet.
                let mut spare = [0];
                let b = if len == 0 { &mut spare } else { memory(vm, a[1], at, len) };
                let k = unsafe { libc::recvfrom(s, b.as_mut_ptr().cast(), b.len(), 0, (&raw mut from).cast(), &mut size) }.min(len as isize);
                if k >= 0 {
                    let (who, scope, port) = cooked(&from).unwrap_or_default();
                    if inside && !is_local(&who) { memory(vm, a[1], at, len).fill(0); continue }
                    vm.names.count(false, k);
                    if let Data::Bytes(v) = vm.dm(r(a[4])) { for (to, x) in v.iter_mut().zip(&who) { *to = *x as i8 } }
                    if let Data::Ints(v) = vm.dm(r(a[5])) { for (to, x) in v.iter_mut().zip([who.len() as i32, scope as i32, port as i32]) { *to = x } }
                    return i(k as i32)
                }
                match errno() {
                    libc::EINTR => {}
                    libc::EAGAIN => { if n(a[6]) < 0 { return i(-1) } wait(vm, a[0], s, libc::POLLIN, n(a[6]))?; return Err(vm.throw(TIMEOUT, "Poll timed out")) }
                    libc::ECONNREFUSED => return Err(vm.throw(UNREACHABLE, "ICMP Port Unreachable")),
                    e => return Err(broken(vm, e)),
                }
            }
        }),
        // Let a socket for packets hear from everybody again.
        ("disconnect", |vm, a, _| {
            let s = socket(vm, a[0])?.0;
            let port = name(s, false).map_or(0, |x| x.2);
            // SAFETY: an address of no family is only the number of that.
            #[cfg(target_os = "macos")] let k = unsafe { libc::disconnectx(s, libc::SAE_ASSOCID_ANY, libc::SAE_CONNID_ANY) };
            #[cfg(not(target_os = "macos"))] let k = unsafe { let t: libc::sockaddr_storage = std::mem::zeroed(); libc::connect(s, (&raw const t).cast(), size_of::<libc::sockaddr_in6>() as _) };
            if k < 0 && errno() != libc::ENOTCONN { return Err(broken(vm, errno())) }
            // The system may have forgotten the port with it.
            if let Ok((b, scope, 0)) = name(s, false) { let any = b.iter().all(|x| *x == 0); let done = socket(vm, a[0])?.1.bind(if any { &[] } else { &b }, scope, port); done.map_err(|e| broken(vm, e))? }
            NOTHING
        }),
        // Join a multicast group on an interface (0), leave it (1), do so for one sender (2, 3), or not hear a sender (4) and hear it again (5).
        ("group", |vm, a, _| {
            const WHAT: [i32; 6] = [libc::MCAST_JOIN_GROUP, libc::MCAST_LEAVE_GROUP, libc::MCAST_JOIN_SOURCE_GROUP, libc::MCAST_LEAVE_SOURCE_GROUP, libc::MCAST_BLOCK_SOURCE, libc::MCAST_UNBLOCK_SOURCE];
            // The group_req and group_source_req of the system.
            #[cfg_attr(target_os = "macos", repr(C, packed(4)))]
            #[cfg_attr(not(target_os = "macos"), repr(C))]
            struct Request { on: u32, group: libc::sockaddr_storage, source: libc::sockaddr_storage }
            let (group, source, on, what) = (address(vm, a[1]), address(vm, a[2]), a[3] as u32, n(a[4]) as usize % 6);
            let (s, f) = socket(vm, a[0])?;
            let on = if f.net.as_ref().unwrap().inside { loopback() } else { on };
            let done = f.reach(&group).and_then(|_| {
                #[cfg(target_os = "macos")]
                if f.net.as_ref().unwrap().v6 && group.len() == 4 {
                    // macOS has a way of its own for IPv4 on a socket for both families, and none for single senders.
                    if what > 1 { return Err(libc::EOPNOTSUPP) }
                    let g = [0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 255, 255, group[0], group[1], group[2], group[3]];
                    return set(s, libc::IPPROTO_IPV6, if what == 0 { libc::IPV6_JOIN_GROUP } else { libc::IPV6_LEAVE_GROUP }, &[&g[..], &on.to_ne_bytes()].concat())
                }
                let v6 = group.len() == 16;
                let of = |a: &[u8]| raw(v6, a, 0, 0).map(|x| x.0).ok_or(libc::EINVAL);
                let q = Request { on, group: of(&group)?, source: of(&source)? };
                let size = if what > 1 { size_of::<Request>() } else { std::mem::offset_of!(Request, source) };
                // SAFETY: the request is that long, and any bytes make one.
                set(s, if v6 { libc::IPPROTO_IPV6 } else { libc::IPPROTO_IP }, WHAT[what], unsafe { std::slice::from_raw_parts((&raw const q).cast(), size) })
            });
            done.map_err(|e| vm.errno("setsockopt", e))?;
            NOTHING
        }),
        // Two ways to find out whether somebody is at an address, both begun: a ping, if the system lets us, and a connection to TCP port 7. Null for what cannot be done.
        ("knock", |vm, a, _| {
            let (to, scope, ttl) = (target(vm, a[0]), a[1] as u32, n(a[2]));
            if !vm.may_connect() { return Err(vm.errno("socket", libc::EACCES)) }
            let both = if vm.ui.offline && !is_local(&to) { [None, None] } else { [ping(&to, scope, ttl), knock(&to, scope, ttl)] };
            let both = both.map(|f| f.map_or(0, |file| vm.new_fd(Fd { file, net: Net::new(true, to.len() == 16, true) })));
            o(vm.array("[Ljava/io/FileDescriptor;", both.to_vec()))
        }),
        // Has one of them got an answer? That nobody listens at the port is one as well.
        ("answered", |vm, a, _| {
            let mut left = vec![];
            if let Some(s) = vm.fd(r(a[0])).map(|f| f.file.as_raw_fd()) {
                let mut b = [0u8; 512];
                loop {
                    let k = unsafe { libc::recv(s, b.as_mut_ptr().cast(), b.len(), 0) };
                    // macOS leaves the head of the IPv4 packet before it.
                    let at = if b[0] >> 4 == 4 { 4 * (b[0] & 15) as usize } else { 0 };
                    if k > at as isize && matches!(b[at], 0 | 129) { return z(true) }
                    if k >= 0 || errno() == libc::EINTR { continue }
                    if errno() == libc::EAGAIN { left.push((s, libc::POLLIN)) } else { vm.close_fd(r(a[0])) }
                    break
                }
            }
            if let Some(s) = vm.fd(r(a[1])).map(|f| f.file.as_raw_fd()) {
                let mut p = libc::pollfd { fd: s, events: libc::POLLOUT, revents: 0 };
                if unsafe { libc::poll(&mut p, 1, 0) } <= 0 { left.push((s, libc::POLLOUT)) }
                else if matches!(get(s, libc::SOL_SOCKET, libc::SO_ERROR), Ok(0 | libc::ECONNREFUSED | libc::ECONNRESET)) { return z(true) }
                else { vm.close_fd(r(a[1])) }
            }
            if !left.is_empty() { vm.until_ready(0, &left, Some(n(a[2]).max(1) as i64))? }
            z(false)
        }),
        // Which of `events` (as for poll) have come about. 0 if the time is over, or if the thread is interrupted.
        ("await", |vm, a, _| {
            let s = socket(vm, a[0])?.0;
            let mut p = libc::pollfd { fd: s, events: a[1] as i16, revents: 0 };
            if unsafe { libc::poll(&mut p, 1, 0) } > 0 { return i(p.revents as i32) }
            if vm.th.interrupted || n(a[2]) < 0 { return i(0) }
            wait(vm, a[0], s, a[1] as i16, n(a[2]))?;
            i(0)
        }),
        // The same for many files, which with everything else are in fields of the object: see azz.nio.Poller. Other threads may change them while one waits.
        ("select", |vm, a, _| {
            let (x, ms) = (r(a[0]), a[1] as i64);
            let field = |vm: &Vm, f| r(vm.get(x, f));
            let count = n(vm.get(x, "count")).max(0) as usize;
            let files: Vec<Ref> = match vm.d(field(vm, "files")) { Data::Refs(v) => v.iter().take(count).copied().collect(), _ => vec![] };
            let wanted: Vec<i32> = match vm.d(field(vm, "wanted")) { Data::Ints(v) => v.iter().take(count).copied().collect(), _ => vec![] };
            // A file that is closed, or of which nothing is wanted, has no news.
            let mut p: Vec<_> = files.iter().zip(&wanted).map(|(f, w)| libc::pollfd { fd: if *w == 0 { -1 } else { vm.fd(*f).map_or(-1, |f| f.file.as_raw_fd()) }, events: *w as i16, revents: 0 }).collect();
            let some = unsafe { libc::poll(p.as_mut_ptr(), p.len() as _, 0) };
            if some <= 0 && ms >= 0 && vm.get(x, "wake") == 0 && !vm.th.interrupted {
                // With nothing to wait for it can still be woken: such a file stands for that.
                p.retain(|p| p.fd >= 0);
                let all: Vec<_> = if p.is_empty() { vec![(-1, 0)] } else { p.iter().map(|p| (p.fd, p.events)).collect() };
                vm.until_ready(x, &all, (ms > 0).then_some(ms))?;
                return i(0)
            }
            let mut k = 0;
            let ready = field(vm, "ready");
            if let Data::Ints(v) = vm.dm(ready) { for (to, (at, p)) in v.chunks_exact_mut(2).zip(p.iter().enumerate().filter(|(_, p)| p.revents != 0)) { to.copy_from_slice(&[at as i32, p.revents as i32]); k += 1 } }
            i(k)
        }),
        ("poke", |vm, a, _| { vm.poke(r(a[0])); NOTHING }),
        // Two ends that are connected to each other and to nothing else.
        ("pair", |vm, _, _| {
            let mut p = [0; 2];
            if unsafe { libc::socketpair(libc::AF_UNIX, libc::SOCK_STREAM, 0, p.as_mut_ptr()) } < 0 { let e = errno(); vm.out_of_files(e)?; return Err(vm.errno("pipe", e)) }
            // SAFETY: the system has just given them to us.
            let ends = p.map(|s| unsafe { ours(s) }).map(|file| vm.new_fd(Fd { file, net: Net::new(true, false, true) }));
            o(vm.array("[Ljava/io/FileDescriptor;", ends.to_vec()))
        }),
        ("available", |vm, a, _| { let s = socket(vm, a[0])?.0; let mut k = 0i32; if unsafe { libc::ioctl(s, libc::FIONREAD as _, &mut k) } < 0 { return Err(broken(vm, errno())) } i(k) }),
        ("shutdown", |vm, a, _| { let s = socket(vm, a[0])?.0; if unsafe { libc::shutdown(s, if a[1] != 0 { libc::SHUT_WR } else { libc::SHUT_RD }) } < 0 && errno() != libc::ENOTCONN { return Err(broken(vm, errno())) } NOTHING }),
        ("close", |vm, a, _| { if a[0] != 0 { vm.close_fd(r(a[0])) } NOTHING }),
        ("address", |vm, a, _| { let s = socket(vm, a[0])?.0; match name(s, a[1] != 0) { Ok((b, ..)) => o(vm.new_bytes(&b)), Err(_) => NOTHING } }),
        ("scope", |vm, a, _| { let s = socket(vm, a[0])?.0; i(name(s, a[1] != 0).map_or(0, |x| x.1 as i32)) }),
        ("port", |vm, a, _| { let s = socket(vm, a[0])?.0; i(name(s, a[1] != 0).map_or(-1, |x| x.2 as i32)) }),
        ("option", |vm, a, _| {
            let k = n(a[1]);
            let (s, f) = socket(vm, a[0])?;
            let net = f.net.as_ref().unwrap();
            // Of these the system does not know what the app has said.
            if k == LINGER || k == INTERFACE { return i(net.options.iter().find(|o| o.0 == k).map_or(if k == LINGER { -1 } else { 0 }, |o| o.1)) }
            option(k, net.v6).ok_or(libc::ENOPROTOOPT).and_then(|o| get(s, o[0].0, o[0].1)).map(|v| v as u32 as u64).map_err(|e| broken(vm, e))
        }),
        ("setOption", |vm, a, _| {
            let (k, v) = (n(a[1]), n(a[2]));
            let (s, f) = socket(vm, a[0])?;
            let net = f.net.as_mut().unwrap();
            let done = apply(s, net.v6, k, v);
            if done.is_ok() { net.options.retain(|o| o.0 != k); net.options.push((k, v)) }
            done.map_err(|e| broken(vm, e))?;
            NOTHING
        }),
        // Whether names below this one belong to different owners, like those below co.uk.
        ("shared", |vm, a, _| { let s = vm.s(r(a[0])); z(suffix::is_shared(&s)) }),
        ("parse", |vm, a, _| { let s = vm.s(r(a[0])); let s = s.strip_prefix('[').and_then(|s| s.strip_suffix(']')).unwrap_or(&s); match s.split('%').next().unwrap_or("").parse::<IpAddr>() { Ok(IpAddr::V4(v)) => o(vm.new_bytes(&v.octets())), Ok(IpAddr::V6(v)) => o(vm.new_bytes(&v.octets())), Err(_) => NOTHING } }),
        ("text", |vm, a, _| { let b = vm.bytes(r(a[0])); let s = ip(&b).map_or(String::new(), |a| a.to_string()); o(vm.str(&s)) }),
        ("lookup", |vm, a, _| {
            let host = vm.s(r(a[0]));
            if !vm.may_connect() { return Err(vm.errno("android_getaddrinfo", libc::EACCES)) }
            // This computer has its name everywhere, also where no /etc/hosts says so. Android has the same two.
            if host.eq_ignore_ascii_case("localhost") { let b = vm.new_bytes(&[127, 0, 0, 1]); return o(vm.array("[[B", vec![b])) }
            if host.eq_ignore_ascii_case("ip6-localhost") { let b = vm.new_bytes(&Ipv6Addr::LOCALHOST.octets()); return o(vm.array("[[B", vec![b])) }
            vm.names.hosts.retain(|_, l| !l.older(2));
            if vm.ui.offline { return NOTHING }
            if !vm.names.hosts.contains_key(&host) {
                if let Some(v) = vm.names.full() { return Err(vm.until_ready(0, &v, None).unwrap_err()) }
                let h = host.clone();
                let l = Lookup::start(move || { let mut v: Vec<IpAddr> = vec![]; for a in (h.as_str(), 0).to_socket_addrs().into_iter().flatten() { if !v.contains(&a.ip()) { v.push(a.ip()) } } v });
                match l { Ok(l) => { vm.names.hosts.insert(host.clone(), l); } Err(_) => return NOTHING }
            }
            let l = &vm.names.hosts[&host];
            let Some(v) = l.result() else { let fd = l.wake.as_raw_fd(); return Err(vm.until_ready(0, &[(fd, libc::POLLIN)], None).unwrap_err()) };
            if v.is_empty() { return NOTHING }
            let v = v.iter().map(|a| match a { IpAddr::V4(v) => vm.new_bytes(&v.octets()), IpAddr::V6(v) => vm.new_bytes(&v.octets()) }).collect();
            o(vm.array("[[B", v))
        }),
        // The name of an address, or null.
        ("reverse", |vm, a, _| {
            let b = vm.bytes(r(a[0]));
            let Some(ip) = ip(&b) else { return NOTHING };
            if !vm.may_connect() { return NOTHING }
            if ip == IpAddr::V4(Ipv4Addr::LOCALHOST) || ip == IpAddr::V6(Ipv6Addr::LOCALHOST) { return o(vm.str(if ip.is_ipv4() { "localhost" } else { "ip6-localhost" })) }
            if vm.ui.offline { return NOTHING }
            vm.names.addresses.retain(|_, l| !l.older(60));
            if !vm.names.addresses.contains_key(&ip) { if let Some(v) = vm.names.full() { return Err(vm.until_ready(0, &v, None).unwrap_err()) } match Lookup::start(move || name_of(&b)) { Ok(l) => { vm.names.addresses.insert(ip, l); } Err(_) => return NOTHING } }
            let l = &vm.names.addresses[&ip];
            match l.result() { Some(Some(s)) => o(vm.str(&s)), Some(None) => NOTHING, None => { let fd = l.wake.as_raw_fd(); Err(vm.until_ready(0, &[(fd, libc::POLLIN)], None).unwrap_err()) } }
        }),
        // Each as {name, {number, flags, MTU}, addresses, masks, broadcast addresses, {scope of each address}}.
        ("interfaces", |vm, _, _| {
            let mut all = vec![];
            for f in interfaces() {
                if vm.ui.offline && f.flags & LOOPBACK == 0 { continue }
                let name = vm.str(&f.name);
                let ints = vm.class("[I");
                let numbers = vm.new_of(ints, Data::Ints(vec![f.index as i32, f.flags as i32, f.mtu]));
                let mut row = vec![name, numbers];
                for k in 0..3 { let v = f.addresses.iter().map(|x| { let b = [&x.0, &x.1, &x.2][k]; if b.is_empty() { 0 } else { vm.new_bytes(b) } }).collect(); row.push(vm.array("[[B", v)) }
                row.push(vm.new_of(ints, Data::Ints(f.addresses.iter().map(|x| x.3 as i32).collect())));
                all.push(vm.array("[Ljava/lang/Object;", row));
            }
            o(vm.array("[[Ljava/lang/Object;", all))
        }),
        ("error", |vm, a, _| { let s = ERRORS.iter().find(|e| e.0 == n(a[0])).map_or(if a[1] != 0 { format!("errno {}", n(a[0])) } else { format!("Unknown error {}", n(a[0])) }, |e| if a[1] != 0 { e.2 } else { e.3 }.into()); o(vm.str(&s)) }),
    ]);
    g.def("azz/Fd", "java/lang/Object", "", "", &[
        ("valid", |vm, a, _| { if a[0] == 0 { return z(false) } z(vm.fd(r(a[0])).is_some()) }),
        ("sync", |vm, a, _| { let Some(f) = vm.fd(r(a[0])) else { return z(false) }; z(unsafe { libc::fsync(f.file.as_raw_fd()) } == 0) }),
        ("close", |vm, a, _| { if a[0] != 0 { vm.close_fd(r(a[0])) } NOTHING }),
    ]);
}

// ---- network interfaces ------------------------------------------------------------------

pub struct Interface { pub name: String, pub index: u32, /** As Linux numbers them. */ pub flags: u32, pub mtu: i32, /** Address, mask, broadcast address or nothing, scope. */ pub addresses: Vec<(Vec<u8>, Vec<u8>, Vec<u8>, u32)> }
pub const UP: u32 = 1;
pub const LOOPBACK: u32 = 8;
pub const MULTICAST: u32 = 0x1000;
pub fn interfaces() -> Vec<Interface> {
    let mut out: Vec<Interface> = vec![];
    let mut first: *mut libc::ifaddrs = std::ptr::null_mut();
    // SAFETY: the system gives a list that is ours to read until it is freed, and each address has the size its family says.
    unsafe {
        if libc::getifaddrs(&mut first) < 0 { return out }
        let bytes = |p: *const libc::sockaddr| -> Option<(Vec<u8>, u32)> {
            if p.is_null() { return None }
            let n = match (*p).sa_family as i32 { libc::AF_INET => size_of::<libc::sockaddr_in>(), libc::AF_INET6 => size_of::<libc::sockaddr_in6>(), _ => return None };
            let mut s: libc::sockaddr_storage = std::mem::zeroed();
            std::ptr::copy_nonoverlapping(p.cast::<u8>(), (&raw mut s).cast(), n);
            // A mask may look like a mapped address, so take it as it is.
            Some(if n == size_of::<libc::sockaddr_in>() { cooked(&s).map(|c| (c.0, 0))? } else { let t = &*(&raw const s).cast::<libc::sockaddr_in6>(); (t.sin6_addr.s6_addr.to_vec(), t.sin6_scope_id) })
        };
        let mut at = first;
        while !at.is_null() {
            let x = &*at;
            at = x.ifa_next;
            let name = std::ffi::CStr::from_ptr(x.ifa_name).to_string_lossy().into_owned();
            let i = out.iter().position(|f| f.name == name).unwrap_or_else(|| {
                let raw = x.ifa_flags as u32;
                let flags = raw & (UP | 2 | LOOPBACK | 0x10 | 0x40) | if raw & libc::IFF_MULTICAST as u32 != 0 { MULTICAST } else { 0 };
                let mtu = std::fs::read_to_string(format!("/sys/class/net/{name}/mtu")).ok().and_then(|s| s.trim().parse().ok()).unwrap_or(1500);
                out.push(Interface { index: libc::if_nametoindex(x.ifa_name), name, flags, mtu, addresses: vec![] });
                out.len() - 1
            });
            let Some((a, scope)) = bytes(x.ifa_addr) else { continue };
            let mask = bytes(x.ifa_netmask).map_or(vec![], |m| m.0);
            #[cfg(target_os = "linux")] let to = x.ifa_ifu;
            #[cfg(not(target_os = "linux"))] let to = x.ifa_dstaddr;
            let cast = if out[i].flags & 2 != 0 && a.len() == 4 { bytes(to).map_or(vec![], |m| m.0) } else { vec![] };
            out[i].addresses.push((a, mask, cast, scope));
        }
        libc::freeifaddrs(first);
    }
    out
}

/// Wait for a socket, for ever if `ms` is 0. `Ok` means that the time is over.
fn wait(vm: &mut Vm, x: u64, s: i32, events: i16, ms: i32) -> Result<(), Stop> { vm.until_ready(r(x), &[(s, events)], (ms > 0).then_some(ms as i64)) }
fn broken(vm: &mut Vm, e: i32) -> Stop {
    let s = match e { libc::ECONNRESET => "Connection reset", libc::EBADF => "Socket closed", e => ERRORS.iter().find(|x| x.1 == e).map_or("Socket error", |x| x.3) };
    vm.throw(SOCKET, s)
}
fn connected(vm: &mut Vm, x: u64, ms: i32) -> R {
    let (s, f) = socket(vm, x)?;
    if !f.net.as_ref().unwrap().connecting { return z(name(s, true).is_ok()) }
    let mut p = libc::pollfd { fd: s, events: libc::POLLOUT, revents: 0 };
    if unsafe { libc::poll(&mut p, 1, 0) } > 0 {
        f.net.as_mut().unwrap().connecting = false;
        return match get(s, libc::SOL_SOCKET, libc::SO_ERROR) { Ok(0) => z(true), Ok(e) | Err(e) => Err(vm.errno("connect", e)) };
    }
    if ms < 0 { return z(false) }
    wait(vm, x, s, libc::POLLOUT, ms)?;
    Err(vm.throw(TIMEOUT, ""))
}
fn ip(b: &[u8]) -> Option<IpAddr> { match b.len() { 4 => Some(IpAddr::from(<[u8; 4]>::try_from(b).ok()?)), 16 => Some(IpAddr::from(<[u8; 16]>::try_from(b).ok()?)), _ => None } }
fn name_of(b: &[u8]) -> Option<String> {
    let (s, k) = raw(b.len() == 16, b, 0, 0)?;
    let mut h = [0u8; 1025];
    // SAFETY: the buffer is as long as said.
    if unsafe { libc::getnameinfo((&raw const s).cast(), k, h.as_mut_ptr().cast(), h.len() as _, std::ptr::null_mut(), 0, libc::NI_NAMEREQD) } != 0 { return None }
    std::ffi::CStr::from_bytes_until_nul(&h).ok()?.to_str().ok().map(String::from)
}
