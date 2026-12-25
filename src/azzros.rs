//! The window that the SigerOS desktop gives to a program.
//!
//! `AZZROS_WINDOW=a,b` names two inherited file descriptors: a stream socket for messages, and the
//! file that holds the picture. A message is a 32-bit length, one byte that says what it is, and its
//! contents; numbers are little-endian. The protocol is described in SigerOS, `crates/kit/src/proto.rs`.
use std::io::{self, ErrorKind, Read, Write};
use std::os::fd::{AsRawFd, FromRawFd, OwnedFd};
use std::os::unix::net::UnixStream;

#[derive(Debug, PartialEq)]
pub enum In { Resize(i32, i32), Look { dark: bool, accent: u32, /** Hours that local time is ahead of UTC. */ hours: i32, lang: String }, Down(i32, i32), Up(i32, i32), Move(i32, i32, bool), Wheel(i32, i32, i32), /** Key and modifiers: 1 shift, 2 ctrl, 4 cmd. */ Key(u32, u8), Close, Clipboard(String), Shown }
/// Keys that are not characters start here.
pub const NAMED: u32 = 0x11_0000;

pub struct Window { sock: UnixStream, file: OwnedFd, buf: Vec<u8>, map: Option<(*mut u32, usize)> }

fn num(b: &[u8], i: usize) -> Option<i32> { b.get(i * 4..i * 4 + 4).map(|b| i32::from_le_bytes(b.try_into().unwrap())) }
fn text(b: &[u8]) -> Option<String> { let n = num(b, 0)? as usize; b.get(4..4 + n).map(|b| String::from_utf8_lossy(b).into_owned()) }
fn read(kind: u8, b: &[u8]) -> Option<In> {
    Some(match kind {
        2 => In::Resize(num(b, 0)?, num(b, 1)?),
        3 => In::Look { dark: *b.first()? != 0, accent: num(b.get(1..)?, 0)? as u32, hours: num(b.get(5..)?, 0)?, lang: text(b.get(9..)?)? },
        4 => In::Down(num(b, 0)?, num(b, 1)?),
        5 => In::Up(num(b, 0)?, num(b, 1)?),
        6 => In::Move(num(b, 0)?, num(b, 1)?, *b.get(8)? != 0),
        8 => In::Wheel(num(b, 0)?, num(b, 1)?, num(b, 2)?),
        9 => In::Key(num(b, 0)? as u32, *b.get(4)?),
        12 => In::Close,
        13 => In::Clipboard(text(b)?),
        14 => In::Shown,
        _ => return None,
    })
}
/// Take the next message that is known out of the bytes that have arrived.
fn next_in(buf: &mut Vec<u8>) -> io::Result<Option<In>> {
    loop {
        let Some(n) = num(buf, 0) else { return Ok(None) };
        let n = n as u32 as usize;
        if n > 32 << 20 { return Err(ErrorKind::InvalidData.into()) }
        if buf.len() < n + 5 { return Ok(None) }
        let m = read(buf[4], &buf[5..5 + n]);
        buf.drain(..5 + n);
        if m.is_some() { return Ok(m) }
    }
}

impl Window {
    /// `None` when the desktop did not start this program.
    pub fn from_env() -> Option<Window> {
        let v = std::env::var("AZZROS_WINDOW").ok()?;
        let (a, b) = v.split_once(',')?;
        let (a, b) = (a.parse::<i32>().ok()?, b.parse::<i32>().ok()?);
        for fd in [a, b] { if fd < 3 || unsafe { libc::fcntl(fd, libc::F_SETFD, libc::FD_CLOEXEC) } != 0 { return None } }
        let w = unsafe { Window { sock: UnixStream::from_raw_fd(a), file: OwnedFd::from_raw_fd(b), buf: vec![], map: None } };
        w.sock.set_nonblocking(true).ok()?;
        Some(w)
    }
    fn wait(&self, events: i16, ms: i32, others: &[libc::pollfd]) { let mut p = vec![libc::pollfd { fd: self.sock.as_raw_fd(), events, revents: 0 }]; p.extend_from_slice(others); unsafe { libc::poll(p.as_mut_ptr(), p.len() as _, ms); } }
    /// The next message, waiting for it at most `ms` milliseconds. An error means that the desktop is gone.
    pub fn next(&mut self, ms: i32) -> io::Result<Option<In>> { self.next_or(ms, &[]) }
    /// The same, but stop waiting when one of these other files has news.
    pub fn next_or(&mut self, ms: i32, others: &[libc::pollfd]) -> io::Result<Option<In>> {
        let mut waited = false;
        loop {
            if let Some(m) = next_in(&mut self.buf)? { return Ok(Some(m)) }
            let mut b = [0; 16384];
            match self.sock.read(&mut b) {
                Ok(0) => return Err(ErrorKind::ConnectionAborted.into()),
                Ok(n) => self.buf.extend_from_slice(&b[..n]),
                Err(e) if e.kind() == ErrorKind::Interrupted => {}
                Err(e) if e.kind() == ErrorKind::WouldBlock => { if waited || ms == 0 { return Ok(None) } self.wait(libc::POLLIN, ms, others); waited = true }
                Err(e) => return Err(e),
            }
        }
    }
    fn send(&mut self, kind: u8, body: &[u8]) -> io::Result<()> {
        let mut b = (body.len() as u32).to_le_bytes().to_vec();
        b.push(kind);
        b.extend_from_slice(body);
        let mut at = 0;
        while at < b.len() { match self.sock.write(&b[at..]) { Ok(n) => at += n, Err(e) if e.kind() == ErrorKind::Interrupted => {} Err(e) if e.kind() == ErrorKind::WouldBlock => { self.wait(libc::POLLOUT, -1, &[]); } Err(e) => return Err(e) } }
        Ok(())
    }
    fn send_text(&mut self, kind: u8, s: &str) -> io::Result<()> { let mut b = (s.len() as u32).to_le_bytes().to_vec(); b.extend_from_slice(s.as_bytes()); self.send(kind, &b) }
    pub fn title(&mut self, s: &str) -> io::Result<()> { self.send_text(2, s) }
    pub fn clipboard(&mut self, s: &str) -> io::Result<()> { self.send_text(6, s) }
    pub fn size(&mut self, w: i32, h: i32) -> io::Result<()> { self.send(3, &[w.to_le_bytes(), h.to_le_bytes()].concat()) }
    /// Ask the desktop to close the window.
    pub fn close(&mut self) -> io::Result<()> { self.send(8, &[]) }
    /// Show a picture. The next one may be sent after `Shown`.
    pub fn show(&mut self, px: &[u32], w: i32, h: i32) -> io::Result<()> {
        let n = px.len();
        if self.map.is_none_or(|m| m.1 < n) {
            self.unmap();
            let mut st: libc::stat = unsafe { std::mem::zeroed() };
            // Touching memory past the end of the file would kill this process.
            if unsafe { libc::fstat(self.file.as_raw_fd(), &mut st) } != 0 || (st.st_size as usize) < n * 4 { return Err(io::Error::other("the picture is smaller than the window")) }
            let p = unsafe { libc::mmap(std::ptr::null_mut(), n * 4, libc::PROT_READ | libc::PROT_WRITE, libc::MAP_SHARED, self.file.as_raw_fd(), 0) };
            if p == libc::MAP_FAILED { return Err(io::Error::last_os_error()) }
            self.map = Some((p.cast(), n));
        }
        if let Some((p, _)) = self.map { unsafe { std::ptr::copy_nonoverlapping(px.as_ptr(), p, n) } }
        self.send(1, &[w, h, 0, 0, w, h].iter().flat_map(|v| v.to_le_bytes()).collect::<Vec<_>>())
    }
    fn unmap(&mut self) { if let Some((p, n)) = self.map.take() { unsafe { libc::munmap(p.cast(), n * 4); } } }
}
impl Drop for Window { fn drop(&mut self) { self.unmap() } }

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn messages_arrive_in_pieces() {
        let mut all = vec![];
        let mut put = |k: u8, b: &[u8]| { all.extend((b.len() as u32).to_le_bytes()); all.push(k); all.extend(b) };
        put(1, &1u32.to_le_bytes());
        put(2, &[360i32.to_le_bytes(), 640i32.to_le_bytes()].concat());
        put(3, &[&[1u8][..], &0xff00ff00u32.to_le_bytes(), &7i32.to_le_bytes(), &2u32.to_le_bytes(), b"id"].concat());
        put(200, b"??");
        put(9, &[&(NAMED + 1).to_le_bytes()[..], &[2]].concat());
        put(14, &[]);
        let (mut buf, mut got) = (vec![], vec![]);
        for p in all.chunks(5) { buf.extend_from_slice(p); while let Some(m) = next_in(&mut buf).unwrap() { got.push(m) } }
        assert_eq!(got, [In::Resize(360, 640), In::Look { dark: true, accent: 0xff00ff00, hours: 7, lang: "id".into() }, In::Key(NAMED + 1, 2), In::Shown]);
        assert!(next_in(&mut vec![255; 9]).is_err());
    }
}
