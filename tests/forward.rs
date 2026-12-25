//! Leads ports of 127.0.0.1 to the same ports of another computer. tests/vm.py runs it inside the virtual machine, where the
//! servers of the tests are at 10.0.2.2 and the test apps look for them at 127.0.0.1. Usage: forward ADDRESS PORT...
use std::io::{Read, Write};
use std::net::{Shutdown, TcpListener, TcpStream};
use std::os::fd::AsRawFd;
use std::thread::{sleep, spawn};
use std::time::Duration;

extern "C" {
    fn setsockopt(fd: i32, level: i32, name: i32, value: *const [i32; 2], size: u32) -> i32;
}

/// Passes on what comes; false if the other side broke off.
fn pass(mut from: TcpStream, mut to: TcpStream) -> bool {
    let mut b = vec![0; 65536];
    loop {
        match from.read(&mut b) {
            Ok(0) => { let _ = to.shutdown(Shutdown::Write); return true }
            Ok(n) => if to.write_all(&b[..n]).is_err() { return false },
            Err(_) => return false,
        }
    }
}

/// Closes a connection the hard way, with a reset.
fn reset(s: &TcpStream) {
    let (socket, linger) = (1, 13);
    unsafe { setsockopt(s.as_raw_fd(), socket, linger, &[1, 0], 8) };
}

fn main() {
    let a: Vec<String> = std::env::args().skip(1).collect();
    for port in &a[1..] {
        let (port, there) = (port.parse::<u16>().unwrap(), a[0].clone());
        let l = TcpListener::bind(("127.0.0.1", port)).unwrap();
        spawn(move || for near in l.incoming().flatten() {
            let there = there.clone();
            spawn(move || {
                let Ok(far) = TcpStream::connect((&*there, port)) else { reset(&near); return };
                let (n, f) = (near.try_clone().unwrap(), far.try_clone().unwrap());
                let up = spawn(move || pass(n, f));
                let whole = pass(far.try_clone().unwrap(), near.try_clone().unwrap());
                if !whole { reset(&near); let _ = near.shutdown(Shutdown::Both); }
                let _ = up.join();
            });
        });
    }
    println!("forwarding");
    loop { sleep(Duration::from_secs(3600)) }
}
