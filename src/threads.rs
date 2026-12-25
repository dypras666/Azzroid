//! The app's threads. They take turns on one real thread: the main thread has this program's own stack and gives the
//! others their turns. A thread that can go on stands in `soon` or `ready`; one that waits stands in neither, and is roused by
//! whoever makes happen what it waits for, by the clock, or by news of a file. Then it looks again for itself.
//! Another thread gets its turn only where the current one calls something, jumps backwards or waits.
use crate::fiber::{Fiber, Said};
use crate::heap::*;
use crate::vm::*;
use std::collections::{HashMap, VecDeque};
use std::time::{Duration, Instant};

/// How far a wait() or await() has come: after `Waiting` come the things that end it, while the lock is taken back.
#[derive(Clone, Copy, PartialEq, Default, Debug)]
pub enum Stage { #[default] None, Waiting, Told, Cut, Late }

/// Who has a monitor or lock.
#[derive(Default)]
pub struct Hold {
    pub owner: u32, pub holds: u32, /** Those who only read, and how often each has it. */ pub readers: Vec<(u32, u32)>, /** Everybody waits for his turn. */ pub fair: bool,
    /// Somebody was too late although it was his turn. Next time nobody may be quicker.
    hungry: bool,
}
impl Hold { fn free(&self) -> bool { self.holds == 0 && self.readers.is_empty() } }

// What a line is for: this and an object make its key. Monitors are 0. In the lines before WAIT everybody stays until he
// has what he wants; from the others he is taken out when he is told.
pub const LOCK: u64 = 1 << 32;
/// Those who want to take something out of a queue, and those who want to put something into a full one.
pub const TAKE: u64 = 2 << 32;
pub const ROOM: u64 = 3 << 32;
pub const WAIT: u64 = 4 << 32;
pub const EVENT: u64 = 5 << 32;
pub const CLASS: u64 = 6 << 32;
/// Those who bring something to a SynchronousQueue, and those who want it.
pub const GIVE: u64 = 7 << 32;
pub const WANT: u64 = 8 << 32;

#[derive(Default)]
pub struct Thread {
    /// 0 is the main thread.
    pub id: u32, pub regs: Vec<u64>, pub frames: Vec<Frame>, pub obj: Ref, pub exc: Ref, pub result: u64,
    /// It cannot go on before something happens, or at the latest before this moment.
    pub blocked: bool, pub wake: Option<Instant>,
    /// Nothing but the time or being roused is of use to it.
    asleep: bool,
    /// The line that it stands in, and whether it was its turn or it was told.
    pub line: u64, pub told: bool, /** It wants to read only. */ pub reads: bool, /** What it brings, or was given. */ pub gift: Ref,
    pub stage: Stage, /** How often it had the lock before a wait(). */ holds: u32, /** When a wait() ends at the latest. */ pub end: Option<Instant>, /** It waits on although it is interrupted. */ deaf: bool,
    pub interrupted: bool, /** Of LockSupport. */ pub permit: bool,
    /// The files that it waits for, with what is wanted of each (as for poll), and the object that they belong to.
    pub io: Vec<(i32, i16)>, pub io_of: Ref,
    /// The values of ThreadLocals, and whether there may be some for the threads that it starts.
    pub locals: HashMap<Ref, Ref, Fast>, pub heirs: bool,
    queued: bool, counted: Counted,
    /// Where it waits in the middle of a native call, and how many natives there may hold objects that nothing else points to.
    fiber: Option<Fiber>, held: u32, pins: Vec<Ref>,
}
/// Which of the machine's counters a thread that waits is in.
#[derive(Clone, Copy, PartialEq, Default)]
enum Counted { #[default] No, Polls, Files }

/// Instructions of a turn: calls and jumps backwards. That is about a millisecond.
pub const SLICE: i64 = 15_000;
/// Those that were roused go first, but not longer than this while others are busy.
const FIRST: Duration = Duration::from_millis(2);
/// How often busy threads leave room for a look at the clock and the files.
const LOOK: Duration = Duration::from_millis(1);

/// What the machine knows of its threads.
#[derive(Default)]
pub struct Threads {
    /// All that have started and not ended, but the main thread and the current one.
    all: HashMap<u32, Box<Thread>, Fast>,
    /// The main thread, while another has its turn.
    main: Option<Box<Thread>>, last: u32,
    /// Those that can go on: first those that have waited for something, then those that had to stop because their time was over.
    soon: VecDeque<u32>, ready: VecDeque<u32>, /** For how long the first have gone before the others. */ ahead: Duration,
    lines: HashMap<u64, VecDeque<u32>, Fast>, monitors: HashMap<Ref, Hold, Fast>,
    /// No thread wakes up before this. There may be nobody who does then.
    alarm: Option<Instant>, looked: Option<Instant>,
    /// How many wait without saying for what, for files, and in the middle of a native that holds objects.
    polls: u32, files: u32, holding: u32, /** `Vm::work` when the first kind last looked. */ seen: u64,
    /// Stacks to use again.
    spare: Vec<Fiber>, /** `native_depth` of the main thread, while another has its turn. */ under: u32, /** How often a native was let go on because garbage waited to be collected. */ hurried: u32,
    /// The main thread has something to do.
    pub called: bool,
}

impl Vm {
    /// Start the thread that a java.lang.Thread stands for.
    pub fn start_thread(&mut self, obj: Ref) {
        let c = self.class("Ljava/lang/Thread;");
        let s = self.parse_sig("begin()V");
        let m = self.find(c, s);
        let Body::Dex(code) = &m.body else { return };
        self.ts.last += 1;
        let id = self.ts.last;
        let mut regs = vec![0; code.regs];
        if let Some(r) = regs.get_mut(code.regs - code.ins.min(code.regs)) { *r = obj as u64 }
        let frame = Frame { m: m.clone(), code: code.clone(), pc: 0, base: 0 };
        self.set(obj, "$num", id as u64 + 1);
        self.ts.all.insert(id, Box::new(Thread { id, obj, regs, frames: vec![frame], ..Default::default() }));
        self.rouse(id);
    }
    pub fn thread(&mut self, id: u32) -> Option<&mut Thread> {
        if id == self.th.id { return Some(&mut self.th) }
        if id == 0 { return self.ts.main.as_deref_mut() }
        self.ts.all.get_mut(&id).map(|t| &mut **t)
    }
    /// Every thread that has started and not ended.
    pub fn threads(&self) -> impl Iterator<Item = &Thread> { [&self.th].into_iter().chain(self.ts.main.as_deref()).chain(self.ts.all.values().map(|t| &**t)) }
    fn threads_mut(&mut self) -> impl Iterator<Item = &mut Thread> { [&mut self.th].into_iter().chain(self.ts.main.as_deref_mut()).chain(self.ts.all.values_mut().map(|t| &mut **t)) }

    // ---- turns ---------------------------------------------------------------------------

    /// A thread that waits may be able to go on, and has to look.
    pub fn rouse(&mut self, id: u32) {
        if id == 0 { self.ts.called = true; return }
        if let Some(t) = self.ts.all.get_mut(&id) { if !t.queued { t.queued = true; self.ts.soon.push_back(id) } }
    }
    /// Give the threads that can go on their turns, for about so many milliseconds or until the main thread has something
    /// to do. Returns whether any of them did something. Only for the main thread.
    pub fn run_threads(&mut self, ms: i64) -> bool {
        self.ts.called = false;
        if self.ts.all.is_empty() { return false }
        let mut now = Instant::now();
        let end = now + Duration::from_millis(ms.max(0) as u64);
        let mut any = false;
        loop {
            if self.ts.soon.is_empty() && self.ts.ready.is_empty() || self.ts.looked.is_none_or(|t| now - t >= LOOK) { self.look(now) }
            let soon = if self.ts.ready.is_empty() || self.ts.ahead < FIRST { self.ts.soon.pop_front() } else { None };
            let Some(id) = soon.or_else(|| self.ts.ready.pop_front()) else { return any };
            any |= self.turn(id);
            let t = Instant::now();
            self.ts.ahead = if soon.is_some() { self.ts.ahead + (t - now) } else { Duration::ZERO };
            now = t;
            if self.ts.called || now >= end || self.ui.crash.is_some() || self.ui.quit { return any }
        }
    }
    /// Rouse those for whom something has happened that nobody tells them: their time has come, a file has news, or, for
    /// those that wait with `until` alone, anything at all.
    fn look(&mut self, now: Instant) {
        self.ts.looked = Some(now);
        let due = self.ts.alarm.is_some_and(|a| a <= now);
        let news = self.ts.polls > 0 && self.work != self.ts.seen;
        if !due && !news && self.ts.files == 0 { return }
        if due { self.ts.alarm = None }
        if news { self.ts.seen = self.work }
        let (mut up, mut files, mut p) = (vec![], vec![], vec![]);
        for t in self.ts.all.values().filter(|t| !t.queued) {
            match t.wake {
                Some(w) if due && w <= now => { up.push((w, t.id)); continue }
                Some(w) if due => self.ts.alarm = Some(self.ts.alarm.map_or(w, |a| a.min(w))),
                _ => {}
            }
            if news && t.counted == Counted::Polls { up.push((now, t.id)) }
            for (fd, events) in &t.io { files.push(t.id); p.push(libc::pollfd { fd: *fd, events: *events, revents: 0 }) }
        }
        if !p.is_empty() {
            unsafe { libc::poll(p.as_mut_ptr(), p.len() as _, 0); }
            up.extend(p.iter().zip(files).filter(|(p, _)| p.revents != 0).map(|(_, id)| (now, id)));
        }
        up.sort();
        for (_, id) in up { self.rouse(id) }
    }
    /// One thread's turn. Returns whether it did something, other than to find that it still has to wait.
    fn turn(&mut self, id: u32) -> bool {
        let Some(mut t) = self.ts.all.remove(&id) else { return false };
        match std::mem::take(&mut t.counted) { Counted::Polls => self.ts.polls -= 1, Counted::Files => self.ts.files -= 1, Counted::No => {} }
        if t.fiber.is_some() && t.held > 0 { self.ts.holding -= 1 }
        let Some(mut fiber) = t.fiber.take().or_else(|| self.ts.spare.pop()).or_else(Fiber::new) else {
            // There is no room for one more stack. That changes when another thread ends.
            std::thread::sleep(Duration::from_millis(1));
            self.ts.ready.push_back(id);
            self.ts.all.insert(id, t);
            return false;
        };
        t.queued = false;
        t.blocked = false;
        std::mem::swap(&mut self.th, &mut t);
        self.ts.main = Some(t);
        // Until the end, the thread keeps the main thread's pins, and the machine has the thread's.
        std::mem::swap(&mut self.pins, &mut self.th.pins);
        let (budget, nested, depth) = (std::mem::replace(&mut self.budget, SLICE), std::mem::replace(&mut self.nested, 0), std::mem::replace(&mut self.native_depth, 0));
        self.ts.under = depth;
        let said = fiber.resume(self);
        self.way = std::ptr::null();
        let did = !self.th.blocked || SLICE - self.budget > 1;
        self.th.held = self.native_depth;
        self.ts.under = 0;
        (self.budget, self.nested, self.native_depth) = (budget, nested, depth);
        std::mem::swap(&mut self.pins, &mut self.th.pins);
        let mut t = self.ts.main.take().unwrap();
        std::mem::swap(&mut self.th, &mut t);
        if did { self.work += 1 }
        match said {
            Said::Parked(vm) => { debug_assert!(std::ptr::eq(vm, self)); t.fiber = Some(fiber); self.put(t) }
            Said::Over(r) => {
                if self.ts.spare.len() < 8 { self.ts.spare.push(fiber) }
                if r == Err(Stop::Block) { self.put(t) } else { self.ended(&t, r); return true }
            }
        }
        did
    }
    /// A thread's turn is over: remember what it waits for.
    fn put(&mut self, mut t: Box<Thread>) {
        if t.fiber.is_some() && t.held > 0 { self.ts.holding += 1 }
        if !t.blocked { t.queued = true; self.ts.ready.push_back(t.id) } else {
            if let Some(w) = t.wake { self.ts.alarm = Some(self.ts.alarm.map_or(w, |a| a.min(w))) }
            if !t.io.is_empty() { t.counted = Counted::Files; self.ts.files += 1 } else if t.line == 0 && !t.asleep { t.counted = Counted::Polls; self.ts.polls += 1 }
        }
        self.ts.all.insert(t.id, t);
    }
    fn ended(&mut self, t: &Thread, r: R) {
        // Thread.begin() catches what the app throws, so this is an error of our own.
        if let Err(Stop::Throw(e)) = r { self.uncaught(e) }
        let kept: Vec<Ref> = self.ts.monitors.iter().filter(|(_, h)| h.holds > 0 && h.owner == t.id).map(|(o, _)| *o).collect();
        for o in kept { self.ts.monitors.remove(&o); self.next(o as u64) }
        self.tell(t.obj as u64 | EVENT, true);
        // Whoever waits on the Thread itself is notified too, as Java promises.
        self.notify(t.obj as u64 | WAIT, t.obj as u64, true);
    }
    /// What a fiber does with its thread's turn.
    pub fn turn_here(&mut self) -> R { self.run(0, false) }
    /// Leave the current thread where it is and let the others go on. It comes back here when it is next given a turn.
    fn park(&mut self) {
        let (way, nested, depth) = (self.way, self.nested, self.native_depth);
        // SAFETY: `way` belongs to the fiber that this runs on, and the machine is only used by the one that has it.
        let vm = unsafe { &mut *(*way).suspend(Said::Parked(self)) };
        (vm.way, vm.nested, vm.native_depth) = (way, nested, depth);
    }
    /// The current thread has had its share, and is in the middle of a native call.
    pub fn give_way(&mut self) {
        // Garbage can only be collected when no native is in the middle of something. When it is time for that, they come
        // to their end first, unless it takes long.
        if self.native_depth > 0 && self.heap.due() && self.ts.hurried < 60 { self.ts.hurried += 1; return }
        self.ts.hurried = 0;
        if !self.way.is_null() { self.th.blocked = false; self.park() } else { self.run_threads(1); }
    }
    /// The current thread cannot go on, and is in the middle of a native call: let the others work, and rest if they have nothing to do.
    pub fn wait_a_little(&mut self) {
        if !self.way.is_null() { return self.park() }
        let own = self.th.wake.map_or(1000, left);
        if self.run_threads(own.min(5)) || self.ts.called { return }
        self.rest(self.idle().min(own))
    }
    /// How many milliseconds none of the other threads will do anything by itself.
    pub fn idle(&self) -> i64 {
        if !self.ts.soon.is_empty() || !self.ts.ready.is_empty() || self.ts.polls > 0 && self.work != self.ts.seen { return 0 }
        self.ts.alarm.map_or(1000, left).min(1000)
    }
    /// The files that threads wait for.
    pub fn sockets(&self) -> Vec<libc::pollfd> { self.threads().flat_map(|t| &t.io).map(|(fd, events)| libc::pollfd { fd: *fd, events: *events, revents: 0 }).collect() }
    /// Do nothing until a file has news, at most so many milliseconds.
    pub fn rest(&self, ms: i64) { let mut p = self.sockets(); unsafe { libc::poll(p.as_mut_ptr(), p.len() as _, ms.clamp(0, 1000) as i32); } }

    // ---- waiting -------------------------------------------------------------------------
    // A native that has to wait returns `Stop::Block` and is called again, with the same arguments, when it may be able to
    // go on. So it changes nothing before it is done.

    /// Wait until a moment that is `ms` from the first time this is asked. `Ok` means that the time is over. Whoever calls
    /// only this looks again after everything that anybody does; `stand` and `hear` wait for something that is told.
    pub fn until(&mut self, ms: Option<i64>) -> Result<(), Stop> { self.until_ns(ms.map(|m| m.saturating_mul(1_000_000))) }
    pub fn until_ns(&mut self, ns: Option<i64>) -> Result<(), Stop> {
        self.th.blocked = true;
        let Some(ns) = ns else { return Err(Stop::Block) };
        let now = Instant::now();
        let w = *self.th.wake.get_or_insert_with(|| later(now, ns));
        if now < w { return Err(Stop::Block) }
        self.unblock();
        Ok(())
    }
    /// Wait for the time to pass, or to be roused, and nothing else.
    pub fn sleep(&mut self, ms: i64) -> Result<(), Stop> { self.sleep_ns(Some(ms.saturating_mul(1_000_000))) }
    pub fn sleep_ns(&mut self, ns: Option<i64>) -> Result<(), Stop> { self.th.asleep = true; self.until_ns(ns) }
    /// Wait until one of these files can be read or written, as for `poll`. `of` is the object they belong to: see `poke`.
    pub fn until_ready(&mut self, of: Ref, io: &[(i32, i16)], ms: Option<i64>) -> Result<(), Stop> {
        self.th.io.clear();
        self.th.io.extend_from_slice(io);
        self.th.io_of = of;
        self.until(ms)
    }
    /// Something has happened to `of`, such as that it was closed: whoever waits for its files has to look again.
    pub fn poke(&mut self, of: Ref) { self.poke_all(|t| t.io_of == of && of != 0) }
    /// The same for one file, by its number.
    pub fn poke_fd(&mut self, fd: i32) { self.poke_all(|t| t.io.iter().any(|x| x.0 == fd)) }
    fn poke_all(&mut self, which: impl Fn(&Thread) -> bool) { let ids: Vec<u32> = self.threads_mut().filter(|t| which(t)).map(|t| { t.io.clear(); t.id }).collect(); for id in ids { self.rouse(id) } }
    /// The current thread waits no longer.
    pub fn unblock(&mut self) {
        if self.th.line != 0 { self.leave(true) }
        let t = &mut self.th;
        (t.wake, t.blocked, t.asleep, t.told, t.reads, t.gift, t.io_of) = (None, false, false, false, false, 0, 0);
        t.io.clear();
    }
    /// Interrupt a thread: whatever it waits for, it has to look whether that is a reason to stop.
    pub fn interrupt(&mut self, id: u32) {
        let Some(t) = self.thread(id) else { return };
        t.interrupted = true;
        // From now on nobody may notify it, or that would be lost.
        if t.stage == Stage::Waiting && !t.deaf {
            (t.stage, t.wake) = (Stage::Cut, None);
            let k = std::mem::take(&mut t.line);
            if let Some(q) = self.ts.lines.get_mut(&k) { q.retain(|x| *x != id); if q.is_empty() { self.ts.lines.remove(&k); } }
        }
        self.rouse(id)
    }

    // ---- lines ---------------------------------------------------------------------------

    /// Stand in line for `k`, behind those who are there, or stay where one stands. `Ok` means that the time is over.
    pub fn stand(&mut self, k: u64, ns: Option<i64>) -> Result<(), Stop> {
        if self.th.line != k {
            if self.th.line != 0 { self.leave(true) }
            self.ts.lines.entry(k).or_default().push_back(self.th.id);
            self.th.line = k;
        }
        self.th.told = false;
        self.until_ns(ns)
    }
    /// Go out of the line. If that was the first place and others wait for the same thing, the next one has to look.
    pub fn leave(&mut self, look: bool) {
        let k = std::mem::take(&mut self.th.line);
        let me = self.th.id;
        let Some(q) = self.ts.lines.get_mut(&k) else { return };
        let first = q.front() == Some(&me);
        if first { q.pop_front(); } else { q.retain(|x| *x != me) }
        if q.is_empty() { self.ts.lines.remove(&k); if k < LOCK && self.ts.monitors.get(&(k as Ref)).is_some_and(Hold::free) { self.ts.monitors.remove(&(k as Ref)); } }
        else if first && look && k < WAIT { self.next(k) }
    }
    /// Wait to be told: `Ok(true)` then, and `Ok(false)` when the time is over first.
    pub fn hear(&mut self, k: u64, ns: Option<i64>) -> Result<bool, Stop> {
        if self.th.told { self.unblock(); return Ok(true) }
        self.stand(k, ns).map(|_| false)
    }
    /// Tell the first in a line, or everybody in it, to go on.
    pub fn tell(&mut self, k: u64, all: bool) {
        while let Some(id) = self.out(k, false) {
            if let Some(t) = self.thread(id) { t.told = true; t.line = 0 }
            self.rouse(id);
            if !all { return }
        }
    }
    /// Take the first one, or the last one, out of a line.
    pub fn out(&mut self, k: u64, last: bool) -> Option<u32> {
        if self.ts.lines.is_empty() { return None }
        let q = self.ts.lines.get_mut(&k)?;
        let id = if last { q.pop_back() } else { q.pop_front() };
        if q.is_empty() { self.ts.lines.remove(&k); }
        id
    }
    pub fn first(&self, k: u64) -> Option<u32> { if self.ts.lines.is_empty() { None } else { self.ts.lines.get(&k)?.front().copied() } }
    /// Those who stand in a line, the first one first.
    pub fn in_line(&self, k: u64) -> Vec<u32> { self.ts.lines.get(&k).map_or(vec![], |q| q.iter().copied().collect()) }
    /// What a line is for may be there now: it is the first one's turn.
    pub fn next(&mut self, k: u64) { if let Some(id) = self.first(k) { if let Some(t) = self.thread(id) { t.told = true } self.rouse(id) } }

    // ---- locks ---------------------------------------------------------------------------

    /// Who has the lock. That of a monitor is here as long as somebody has or wants it; the others are part of their object.
    pub fn hold(&mut self, k: u64) -> Option<&mut Hold> {
        if k < LOCK { return self.ts.monitors.get_mut(&(k as Ref)) }
        match self.dm(k as Ref) { Data::Any(h) => h.downcast_mut(), _ => None }
    }
    /// Take a lock if it is free or the thread has it already. With `now` those who wait for it do not matter.
    pub fn take(&mut self, k: u64, now: bool) -> bool {
        let (me, waited, told) = (self.th.id, self.th.line == k && k != 0, self.th.told);
        let mut wait = false;
        if let Some(h) = self.hold(k) {
            if h.holds > 0 && h.owner == me { h.holds += 1; return true }
            if !h.free() { if waited && told { h.hungry = true } return false }
            wait = h.fair || h.hungry;
        }
        if wait && !now && self.first(k).is_some_and(|f| f != me) { return false }
        if waited { self.leave(false); self.unblock() }
        match self.hold(k) { Some(h) => (h.owner, h.holds, h.hungry) = (me, 1, false), None => { self.ts.monitors.insert(k as Ref, Hold { owner: me, holds: 1, ..Default::default() }); } }
        true
    }
    /// Take the reading part of a lock.
    pub fn take_shared(&mut self, k: u64, now: bool) -> bool {
        let (me, waited, told) = (self.th.id, self.th.line == k, self.th.told);
        let first = self.first(k).filter(|f| *f != me);
        // New readers stand behind a writer that waits, or it might never have its turn.
        let writer = first.is_some_and(|f| self.thread(f).is_some_and(|t| !t.reads));
        let Some(h) = self.hold(k) else { return false };
        if h.holds > 0 && h.owner != me { if waited && told { h.hungry = true } return false }
        let own = h.holds > 0;
        if let Some(r) = h.readers.iter_mut().find(|r| r.0 == me) { r.1 += 1; return true }
        if !now && !own && (writer || first.is_some() && (h.fair || h.hungry)) { return false }
        h.hungry = false;
        h.readers.push((me, 1));
        if waited { self.leave(false); self.unblock(); if self.first(k).is_some_and(|f| self.thread(f).is_some_and(|t| t.reads)) { self.next(k) } }
        true
    }
    /// Give a lock back, once. False if the thread does not have it.
    pub fn give(&mut self, k: u64) -> bool {
        let me = self.th.id;
        let Some(h) = self.hold(k).filter(|h| h.holds > 0 && h.owner == me) else { return false };
        h.holds -= 1;
        if h.free() { if k < LOCK && !h.hungry { self.ts.monitors.remove(&(k as Ref)); } self.next(k) }
        // The writer reads on: other readers can join it.
        else if h.holds == 0 { self.next(k) }
        true
    }
    pub fn give_shared(&mut self, k: u64) -> bool {
        let me = self.th.id;
        let Some(h) = self.hold(k) else { return false };
        let Some(i) = h.readers.iter().position(|r| r.0 == me) else { return false };
        h.readers[i].1 -= 1;
        if h.readers[i].1 == 0 { h.readers.remove(i); if h.free() { self.next(k) } }
        true
    }
    /// The monitor of an object, for `synchronized`.
    pub fn lock(&mut self, o: Ref) -> Result<(), Stop> { if self.take(o as u64, false) { Ok(()) } else { self.stand(o as u64, None) } }
    pub fn unlock(&mut self, o: Ref) -> Result<(), Stop> { if self.give(o as u64) { Ok(()) } else { Err(self.throw("java/lang/IllegalMonitorStateException", "current thread is not owner")) } }
    pub fn holds(&mut self, k: u64) -> u32 { let me = self.th.id; self.hold(k).map_or(0, |h| if h.owner == me { h.holds } else { 0 }) }

    /// Object.wait() and Condition.await(): give the lock `k` back, wait to be told in the line `set`, and take the lock again.
    /// The answer is what ended it. The caller has seen that the thread has the lock.
    pub fn wait_in(&mut self, set: u64, k: u64, ns: Option<i64>, deaf: bool) -> Result<Stage, Stop> {
        if self.th.stage == Stage::None {
            if self.th.interrupted && !deaf { return Ok(Stage::Cut) }
            (self.th.holds, self.th.deaf) = (self.holds(k), deaf);
            self.th.end = ns.map(|n| later(Instant::now(), n));
            if let Some(h) = self.hold(k) { h.holds = 1 }
            self.give(k);
            self.th.stage = Stage::Waiting;
        }
        if self.th.stage == Stage::Waiting { self.stand(set, ns)?; self.th.stage = Stage::Late }
        if !self.take(k, false) { return Err(self.stand(k, None).unwrap_err()) }
        let n = self.th.holds;
        if let Some(h) = self.hold(k) { h.holds = n }
        Ok(std::mem::take(&mut self.th.stage))
    }
    /// Those who wait in the line `set` go to the line of the lock instead, whose turn comes when the lock is given back.
    pub fn notify(&mut self, set: u64, k: u64, all: bool) {
        while let Some(id) = self.out(set, false) {
            if let Some(t) = self.thread(id) { (t.stage, t.line, t.wake) = (Stage::Told, k, None) }
            self.ts.lines.entry(k).or_default().push_back(id);
            if !all { break }
        }
        if self.hold(k).is_none_or(|h| h.free()) { self.next(k) }
    }

    // ---- garbage -------------------------------------------------------------------------

    pub fn gc_if_due(&mut self) {
        // Natives keep objects in places that are not searched, those of waiting threads too.
        if !self.heap.due() || self.native_depth + self.ts.under > 0 || self.ts.holding > 0 { return }
        self.ts.hurried = 0;
        let mut roots: Vec<u64> = vec![];
        for t in self.threads() {
            roots.extend(&t.regs);
            roots.extend(t.pins.iter().map(|r| *r as u64));
            roots.extend(t.locals.iter().flat_map(|(k, v)| [*k as u64, *v as u64]));
            roots.extend([t.obj as u64, t.exc as u64, t.gift as u64, t.result]);
        }
        roots.extend(&self.statics);
        roots.extend(self.interned.values().map(|r| *r as u64));
        roots.extend(self.classes.iter().map(|c| c.object as u64));
        roots.extend(self.pins.iter().chain(&self.kept).chain(self.globals.values()).chain(self.ts.monitors.keys()).map(|r| *r as u64));
        self.ui.roots(&mut roots);
        self.heap.collect(roots.into_iter());
    }
}

fn later(now: Instant, ns: i64) -> Instant { now + Duration::from_nanos(ns.clamp(0, 1 << 60) as u64) }
/// The milliseconds until a moment, rounded up.
fn left(w: Instant) -> i64 { w.saturating_duration_since(Instant::now()).as_nanos().div_ceil(1_000_000) as i64 }
