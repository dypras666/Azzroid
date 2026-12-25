//! What java.lang.Thread and java.util.concurrent need from the machine, and what of them is called so often that it has to
//! be quick. The classes are in library/src and are written in Java; here are their native methods. See threads.rs for
//! how threads take turns, wait and are roused.
use super::*;
use crate::interp;
use std::collections::VecDeque;

fn r(v: u64) -> Ref { v as Ref }
type Res<T> = Result<T, Stop>;

/// Blocking calls end with an exception when their thread is interrupted.
pub fn interrupted(vm: &mut Vm) -> Res<()> { if vm.th.interrupted { vm.th.interrupted = false; vm.unblock(); return Err(vm.throw("java/lang/InterruptedException", "")) } Ok(()) }
fn unit_ns(k: u64) -> i64 { [1, 1000, 1_000_000, 1_000_000_000, 60_000_000_000, 3_600_000_000_000, 86_400_000_000_000].get(k as usize).copied().unwrap_or(1) }
fn to_ns(vm: &mut Vm, n: u64, unit: u64) -> Res<i64> { if unit == 0 { return Err(vm.npe("unit")) } Ok((n as i64).saturating_mul(unit_ns(vm.get(r(unit), "ordinal")))) }


fn current(vm: &mut Vm) -> Res<Ref> { if vm.th.obj == 0 { main_thread(vm) } else { Ok(vm.th.obj) } }
/// The java.lang.Thread of the main thread, which has none before somebody asks.
pub fn main_thread(vm: &mut Vm) -> Res<Ref> {
    if let Some(t) = vm.thread(0).map(|t| t.obj).filter(|t| *t != 0) { return Ok(t) }
    let t = r(vm.call_static("Ljava/lang/Thread;", "main()Ljava/lang/Thread;", &[])?);
    vm.set(t, "$num", 1);
    if let Some(m) = vm.thread(0) { m.obj = t }
    Ok(t)
}
/// The number of a thread that has started and not ended.
fn number(vm: &mut Vm, t: u64) -> Option<u32> { if t == 0 { return None } let n = (vm.get(r(t), "$num") as u32).checked_sub(1)?; vm.thread(n).filter(|x| x.obj == r(t)).map(|x| x.id) }
fn objects(vm: &mut Vm, ids: Vec<u32>) -> R { let v = ids.into_iter().filter_map(|id| vm.thread(id).map(|t| t.obj)).filter(|t| *t != 0).collect(); o(vm.array("[Ljava/lang/Thread;", v)) }
/// Run a Runnable on a thread of its own.
pub fn spawn(vm: &mut Vm, run: Ref, name: &str) -> R {
    let (c, n) = (vm.class("Ljava/lang/Thread;"), vm.str(name));
    let t = vm.construct(c, "<init>(Ljava/lang/Runnable;Ljava/lang/String;)V", &[run as u64, n as u64])?;
    vm.call(t, "start()V", &[])?;
    o(t)
}
/// Where a thread is: class and method of every call, the last one first.
fn frames(vm: &mut Vm, id: u32) -> Vec<(u32, Rc<str>)> { vm.thread(id).map_or(vec![], |t| t.frames.iter().rev().map(|f| (f.m.class, f.m.info.name.clone())).collect()) }
pub fn elements(vm: &mut Vm, v: &[(u32, Rc<str>)]) -> R {
    let c = vm.class("Ljava/lang/StackTraceElement;");
    let mut out = vec![];
    for (k, n) in v {
        let (k, n) = (vm.java_name(*k), n.clone());
        let (k, n) = (vm.str(&k), vm.str(&n));
        out.push(vm.construct(c, "<init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I)V", &[k as u64, n as u64, 0, -1i32 as u32 as u64])?);
    }
    o(vm.array("[Ljava/lang/StackTraceElement;", out))
}

pub fn notify(vm: &mut Vm, x: Ref, all: bool) -> R {
    if vm.holds(x as u64) == 0 { return Err(vm.throw("java/lang/IllegalMonitorStateException", "object not locked by thread before notify()")) }
    vm.notify(x as u64 | WAIT, x as u64, all);
    NOTHING
}
/// `ns` is None for ever.
pub fn wait(vm: &mut Vm, x: Ref, ns: Option<i64>) -> R {
    if vm.th.stage == Stage::None && vm.holds(x as u64) == 0 { return Err(vm.throw("java/lang/IllegalMonitorStateException", "object not locked by thread before wait()")) }
    if vm.wait_in(x as u64 | WAIT, x as u64, ns, false)? == Stage::Cut { interrupted(vm)? }
    NOTHING
}
/// The time of Object.wait() and Thread.join(): 0 is for ever.
pub fn for_ever(vm: &mut Vm, ms: u64, ns: u64) -> Res<Option<i64>> {
    let (ms, ns) = (ms as i64, ns as i32 as i64);
    if ms < 0 || !(0..1_000_000).contains(&ns) { return Err(vm.throw("java/lang/IllegalArgumentException", if ms < 0 { "timeout value is negative" } else { "nanosecond timeout value out of range" })) }
    Ok(Some(ms.saturating_mul(1_000_000).saturating_add(ns)).filter(|t| *t > 0))
}

/// The first field of an object: atomics and counters have only that one.
fn word(vm: &mut Vm, x: u64) -> Res<&mut u64> {
    if vm.heap.objs.get(x as usize).is_none_or(|o| o.f.is_empty()) { return Err(vm.npe("no such object")) }
    Ok(&mut vm.heap.objs[x as usize].f[0])
}
/// The key of a lock that is part of an object.
fn key(vm: &mut Vm, x: u64) -> u64 { if !matches!(vm.d(r(x)), Data::Any(_)) { *vm.dm(r(x)) = Data::Any(Box::new(Hold::default())) } x as u32 as u64 | LOCK }
/// The lock that a ReadLock, WriteLock or Condition belongs to.
fn of(vm: &mut Vm, x: u64) -> Res<u64> { let l = *word(vm, x)?; if l == 0 { return Err(vm.npe("lock")) } Ok(key(vm, l)) }
fn lock(vm: &mut Vm, k: u64, ns: Option<i64>, deaf: bool) -> R { if !deaf { interrupted(vm)? } if vm.take(k, false) { return z(true) } vm.stand(k, ns)?; z(false) }
fn lock_shared(vm: &mut Vm, k: u64, ns: Option<i64>, deaf: bool) -> R { if !deaf { interrupted(vm)? } if vm.take_shared(k, false) { return z(true) } vm.th.reads = true; vm.stand(k, ns)?; z(false) }
fn unlocked(vm: &mut Vm, ok: bool, why: &str) -> R { if ok { NOTHING } else { Err(vm.throw("java/lang/IllegalMonitorStateException", why)) } }

fn acquire(vm: &mut Vm, x: u64, n: u64, ns: Option<i64>, deaf: bool) -> R {
    if !deaf { interrupted(vm)? }
    let (n, k) = (n as i32 as i64, x | LOCK);
    let first = vm.first(k).is_none_or(|f| f == vm.th.id);
    let left = *word(vm, x)? as i32 as i64 - n;
    // Who waits already has to wait for his turn. Others may be quicker, unless the semaphore is fair.
    if left >= 0 && (first || vm.th.line != k && vm.heap.objs[x as usize].f.get(1) == Some(&0)) { *word(vm, x)? = left as u32 as u64; vm.unblock(); return z(true) }
    vm.stand(k, ns)?;
    z(false)
}
fn count_down(vm: &mut Vm, x: u64, ns: Option<i64>) -> R { if !vm.th.told { interrupted(vm)?; if *word(vm, x)? == 0 { return z(true) } } z(vm.hear(x | EVENT, ns)?) }

/// Condition.await: whether the time was enough. The time left is in `th.end`.
fn cond_wait(vm: &mut Vm, a: &[u64], ns: Option<i64>, deaf: bool) -> R {
    let k = of(vm, a[0])?;
    if vm.th.stage == Stage::None && vm.holds(k) == 0 { return unlocked(vm, false, "") }
    let why = vm.wait_in(a[0] | WAIT, k, ns, deaf)?;
    if why == Stage::Cut { interrupted(vm)? }
    z(why != Stage::Late)
}
fn signal(vm: &mut Vm, a: &[u64], all: bool) -> R { let k = of(vm, a[0])?; if vm.holds(k) == 0 { return unlocked(vm, false, "") } vm.notify(a[0] | WAIT, k, all); NOTHING }

fn park(vm: &mut Vm, x: u64, ns: Option<i64>) -> R {
    if std::mem::take(&mut vm.th.permit) || vm.th.interrupted || ns.is_some_and(|n| n <= 0) { return parked(vm, x) }
    if x != 0 { let t = current(vm)?; vm.set(t, "$blocker", x) }
    vm.sleep_ns(ns)?;
    parked(vm, x)
}
fn parked(vm: &mut Vm, x: u64) -> R { if x != 0 { let t = current(vm)?; vm.set(t, "$blocker", 0) } NOTHING }
fn until_time(ms: u64) -> Option<i64> { Some((ms as i64).saturating_sub(lang::millis()).saturating_mul(1_000_000)) }

/// The field that an Atomic...FieldUpdater works on: its first field is the class and the place in the object.
fn field<'v>(vm: &'v mut Vm, a: &[u64]) -> Res<&'v mut u64> {
    let at = *word(vm, a[0])?;
    let (c, s, x) = ((at >> 32) as u32, at as u32 as usize, r(a[1]));
    if x == 0 || !vm.is_sub(vm.class_of(x), c) || vm.heap.objs[x as usize].f.len() <= s { return Err(vm.throw("java/lang/ClassCastException", "")) }
    Ok(&mut vm.heap.objs[x as usize].f[s])
}
/// Look for that field. `of` is the type it must have, as a class.
fn find_field(vm: &mut Vm, a: &[u64]) -> R {
    if a[0] == 0 || a[1] == 0 || a[2] == 0 { return Err(vm.npe("field updater")) }
    let (Data::Class(c), Data::Class(of)) = (vm.d(r(a[0])), vm.d(r(a[1]))) else { return Err(vm.npe("no class")) };
    let (c, of, n) = (*c, *of, vm.s(r(a[2])));
    let k = &vm.classes[c as usize];
    let own = vm.classes[k.sup as usize].slots as u32;
    let Some((s, t)) = k.ifield.get(&*n).filter(|f| f.0 >= own).cloned() else { let w = vm.throw("java/lang/NoSuchFieldException", &n); let Stop::Throw(w) = w else { return Err(w) }; let e = vm.throw("java/lang/RuntimeException", &format!("java.lang.NoSuchFieldException: {n}")); if let Stop::Throw(e) = e { vm.set(e, "cause", w as u64) } return Err(e) };
    let have = vm.class(&t);
    if have != of { let wide = &*vm.classes[of as usize].name == "J"; return Err(if !vm.classes[of as usize].name.starts_with(['L', '[']) { vm.throw("java/lang/IllegalArgumentException", if wide { "Must be long type" } else { "Must be integer type" }) } else { vm.throw("java/lang/ClassCastException", "") }) }
    if a[3] != 0 && !t.starts_with(['L', '[']) { return Err(vm.throw("java/lang/IllegalArgumentException", "Must be reference type")) }
    Ok((c as u64) << 32 | s as u64)
}

/// Everything that atomics have in common: `$at` finds the place, `$n` is the number of arguments before the value.
macro_rules! atomic {
    ($at:expr, $n:literal, $t:ty, $u:ty, $check:expr) => { &[
        ("get", |vm, a, _| $at(vm, a).copied()),
        ("set", |vm, a, _| { $check(vm, a, $n)?; *$at(vm, a)? = a[$n]; NOTHING }), ("lazySet", |vm, a, _| { $check(vm, a, $n)?; *$at(vm, a)? = a[$n]; NOTHING }),
        ("getAndSet", |vm, a, _| { $check(vm, a, $n)?; Ok(std::mem::replace($at(vm, a)?, a[$n])) }),
        ("compareAndSet", |vm, a, _| { $check(vm, a, $n + 1)?; let p = $at(vm, a)?; let same = *p == a[$n]; if same { *p = a[$n + 1] } z(same) }), ("weakCompareAndSet", |vm, a, _| { $check(vm, a, $n + 1)?; let p = $at(vm, a)?; let same = *p == a[$n]; if same { *p = a[$n + 1] } z(same) }),
        ("compareAndExchange", |vm, a, _| { let p = $at(vm, a)?; let old = *p; if old == a[$n] { *p = a[$n + 1] } Ok(old) }),
        ("incrementAndGet", |vm, a, _| { let p = $at(vm, a)?; *p = (*p as $t).wrapping_add(1) as $u as u64; Ok(*p) }), ("decrementAndGet", |vm, a, _| { let p = $at(vm, a)?; *p = (*p as $t).wrapping_sub(1) as $u as u64; Ok(*p) }),
        ("getAndIncrement", |vm, a, _| { let p = $at(vm, a)?; let old = *p; *p = (old as $t).wrapping_add(1) as $u as u64; Ok(old) }), ("getAndDecrement", |vm, a, _| { let p = $at(vm, a)?; let old = *p; *p = (old as $t).wrapping_sub(1) as $u as u64; Ok(old) }),
        ("addAndGet", |vm, a, _| { let p = $at(vm, a)?; *p = (*p as $t).wrapping_add(a[$n] as $t) as $u as u64; Ok(*p) }), ("getAndAdd", |vm, a, _| { let p = $at(vm, a)?; let old = *p; *p = (old as $t).wrapping_add(a[$n] as $t) as $u as u64; Ok(old) }),
    ] };
}
fn any(_: &mut Vm, _: &[u64], _: usize) -> Res<()> { Ok(()) }
/// A reference updater only takes what fits the field: its class is the updater's second field.
fn fits(vm: &mut Vm, a: &[u64], k: usize) -> Res<()> {
    let c = match vm.heap.objs[a[0] as usize].f.get(1).map(|c| vm.d(r(*c))) { Some(Data::Class(c)) => *c, _ => return Ok(()) };
    if a[k] == 0 || vm.is_sub(vm.class_of(r(a[k])), c) { Ok(()) } else { Err(vm.throw("java/lang/ClassCastException", "")) }
}
fn first<'v>(vm: &'v mut Vm, a: &[u64]) -> Res<&'v mut u64> { word(vm, a[0]) }

/// Atomic arrays: the first field is an array of Java.
fn slot(vm: &mut Vm, a: &[u64]) -> Res<(Ref, usize)> {
    let (d, i) = (r(*word(vm, a[0])?), a[1] as i32);
    let n = interp::array_len(vm.d(d));
    if i < 0 || i as usize >= n { return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &format!("length={n}; index={i}"))) }
    Ok((d, i as usize))
}
fn change(vm: &mut Vm, a: &[u64], f: impl Fn(u64) -> u64) -> Res<(u64, u64)> { let (d, i) = slot(vm, a)?; let old = interp::load(vm.d(d), i).unwrap_or(0); let new = f(old); interp::store(vm.dm(d), i, new); Ok((old, new)) }
macro_rules! array {
    ($t:ty, $u:ty) => { &[
        ("length", |vm, a, _| { let d = r(*word(vm, a[0])?); i(interp::array_len(vm.d(d)) as i32) }),
        ("get", |vm, a, _| Ok(change(vm, a, |v| v)?.0)),
        ("set", |vm, a, _| { change(vm, a, |_| a[2])?; NOTHING }), ("lazySet", |vm, a, _| { change(vm, a, |_| a[2])?; NOTHING }),
        ("getAndSet", |vm, a, _| Ok(change(vm, a, |_| a[2])?.0)),
        ("compareAndSet", |vm, a, _| z(change(vm, a, |v| if v == a[2] { a[3] } else { v })?.0 == a[2])), ("weakCompareAndSet", |vm, a, _| z(change(vm, a, |v| if v == a[2] { a[3] } else { v })?.0 == a[2])), ("compareAndExchange", |vm, a, _| Ok(change(vm, a, |v| if v == a[2] { a[3] } else { v })?.0)),
        ("incrementAndGet", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_add(1) as $u as u64)?.1)), ("decrementAndGet", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_sub(1) as $u as u64)?.1)),
        ("getAndIncrement", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_add(1) as $u as u64)?.0)), ("getAndDecrement", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_sub(1) as $u as u64)?.0)),
        ("addAndGet", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_add(a[2] as $t) as $u as u64)?.1)), ("getAndAdd", |vm, a, _| Ok(change(vm, a, |v| (v as $t).wrapping_add(a[2] as $t) as $u as u64)?.0)),
    ] };
}

// ---- queues ------------------------------------------------------------------------------------
// azz.Ring: its first field is how many elements there is room for.

fn whole(vm: &mut Vm, x: u64) -> &mut Queue {
    if !matches!(vm.d(r(x)), Data::Queue(_)) { *vm.dm(r(x)) = Data::Queue(Default::default()) }
    match vm.dm(r(x)) { Data::Queue(q) => q, _ => unreachable!() }
}
fn queue(vm: &mut Vm, x: u64) -> &mut VecDeque<(i64, Ref)> { &mut whole(vm, x).v }
fn room(vm: &mut Vm, x: u64) -> Res<usize> { Ok((*word(vm, x)? as usize).saturating_sub(queue(vm, x).len())) }
/// How long a method of a queue waits: not at all (then an interrupt does not matter), for ever (`Lazy`: an interrupt only
/// matters if it has to wait), or so many nanoseconds.
#[derive(Clone, Copy)]
enum Long { No, Ever, Lazy, Ns(i64) }
/// It has what it has waited for, if it had to wait.
fn served(vm: &mut Vm, k: u64) { if vm.th.line == k { vm.leave(false); vm.unblock() } }
/// Wait for the turn in the line `k`. False when the time is over.
fn queue_up(vm: &mut Vm, k: u64, n: Long) -> Res<()> { match n { Long::No => Ok(()), Long::Ever => vm.stand(k, None), Long::Lazy => { interrupted(vm)?; vm.stand(k, None) } Long::Ns(n) => vm.stand(k, Some(n)) } }
fn put(vm: &mut Vm, x: u64, e: u64, front: bool, n: Long) -> R {
    if e == 0 { return Err(vm.npe("null element")) }
    if matches!(n, Long::Ever | Long::Ns(_)) { interrupted(vm)? }
    let left = room(vm, x)?;
    if left == 0 { queue_up(vm, x | ROOM, n)?; return z(false) }
    let q = whole(vm, x);
    if front { q.low -= 1; q.v.push_front((q.low, r(e))) } else { q.high += 1; q.v.push_back((q.high, r(e))) }
    served(vm, x | ROOM);
    if left > 1 { vm.next(x | ROOM) }
    vm.next(x | TAKE);
    z(true)
}
fn get(vm: &mut Vm, x: u64, back: bool, n: Long) -> R {
    if matches!(n, Long::Ever | Long::Ns(_)) { interrupted(vm)? }
    let q = queue(vm, x);
    let Some((_, e)) = (if back { q.pop_back() } else { q.pop_front() }) else { queue_up(vm, x | TAKE, n)?; return NOTHING };
    let more = !q.is_empty();
    served(vm, x | TAKE);
    if more { vm.next(x | TAKE) }
    vm.next(x | ROOM);
    o(e)
}
/// Take out the element with a number, if it is still there.
fn cut(vm: &mut Vm, x: u64, at: i64) -> bool { let q = queue(vm, x); let Ok(i) = q.binary_search_by_key(&at, |e| e.0) else { return false }; q.remove(i); vm.next(x | ROOM); true }
/// The number of the first or last element that equals something. The comparison may be the app's.
fn find(vm: &mut Vm, x: u64, y: u64, back: bool) -> Res<Option<i64>> {
    if y == 0 { return Ok(None) }
    let mut v: Vec<(i64, Ref)> = queue(vm, x).iter().copied().collect();
    if back { v.reverse() }
    for (at, e) in v { if e == r(y) || vm.equals(r(y), e)? { return Ok(Some(at)) } }
    Ok(None)
}
fn remove(vm: &mut Vm, a: &[u64], back: bool) -> R { while let Some(at) = find(vm, a[0], a[1], back)? { if cut(vm, a[0], at) { return z(true) } } z(false) }
fn peek(vm: &mut Vm, a: &[u64], back: bool) -> R { let q = queue(vm, a[0]); o(if back { q.back() } else { q.front() }.map_or(0, |e| e.1)) }
fn long(vm: &mut Vm, a: &[u64], k: usize) -> Res<Long> { Ok(Long::Ns(to_ns(vm, a[k], a[k + 1])?)) }
// An iterator has the queue, its direction, the number of what comes next, that itself, and the number of what came last.
fn walk(vm: &mut Vm, x: u64, down: bool) -> R { let w = vm.new("azz/Walk", Data::None); let f = &mut vm.heap.objs[w as usize].f; (f[0], f[1], f[2], f[4]) = (x, down as u64, if down { i64::MAX } else { i64::MIN } as u64, i64::MIN as u64); step(vm, w); o(w) }
fn step(vm: &mut Vm, w: Ref) {
    let f = &vm.heap.objs[w as usize].f;
    let (x, down, at) = (f[0], f[1] != 0, f[2] as i64);
    let q = queue(vm, x);
    let i = q.partition_point(|e| if down { e.0 < at } else { e.0 <= at });
    let e = if down { i.checked_sub(1) } else { Some(i) }.and_then(|i| q.get(i)).copied().unwrap_or((at, 0));
    let f = &mut vm.heap.objs[w as usize].f;
    (f[2], f[3]) = (e.0 as u64, e.1 as u64);
}
/// A SynchronousQueue: `mine` is what the thread brings, 0 if it wants something. The answer is what the other one had.
fn meet(vm: &mut Vm, x: u64, mine: u64, n: Long) -> Res<Option<Ref>> {
    let (own, other) = if mine != 0 { (x | GIVE, x | WANT) } else { (x | WANT, x | GIVE) };
    if vm.th.told { let g = vm.th.gift; vm.unblock(); return Ok(Some(g)) }
    if !matches!(n, Long::No) { interrupted(vm)? }
    let fair = *word(vm, x)? != 0;
    if let Some(id) = vm.out(other, !fair) {
        let mut theirs = 0;
        if let Some(t) = vm.thread(id) { theirs = std::mem::replace(&mut t.gift, r(mine)); (t.told, t.line) = (true, 0) }
        vm.rouse(id);
        served(vm, own);
        return Ok(Some(theirs));
    }
    if !matches!(n, Long::No) { vm.th.gift = r(mine) }
    queue_up(vm, own, n)?;
    Ok(None)
}
fn bring(vm: &mut Vm, a: &[u64], n: Long) -> R { if a[1] == 0 { return Err(vm.npe("null element")) } z(meet(vm, a[0], a[1], n)?.is_some()) }
fn fetch(vm: &mut Vm, a: &[u64], n: Long) -> R { o(meet(vm, a[0], 0, n)?.unwrap_or(0)) }

pub fn register(g: &mut Registry) {
    let ring: &[(&str, Native)] = &[
        ("offer(Ljava/lang/Object;)", |vm, a, _| put(vm, a[0], a[1], false, Long::No)), ("offerLast(Ljava/lang/Object;)", |vm, a, _| put(vm, a[0], a[1], false, Long::No)), ("offerFirst(Ljava/lang/Object;)", |vm, a, _| put(vm, a[0], a[1], true, Long::No)),
        ("put", |vm, a, _| { put(vm, a[0], a[1], false, Long::Ever)?; NOTHING }), ("putLast", |vm, a, _| { put(vm, a[0], a[1], false, Long::Ever)?; NOTHING }), ("putFirst", |vm, a, _| { put(vm, a[0], a[1], true, Long::Ever)?; NOTHING }),
        ("offer", |vm, a, _| { let n = long(vm, a, 2)?; put(vm, a[0], a[1], false, n) }), ("offerLast", |vm, a, _| { let n = long(vm, a, 2)?; put(vm, a[0], a[1], false, n) }), ("offerFirst", |vm, a, _| { let n = long(vm, a, 2)?; put(vm, a[0], a[1], true, n) }),
        ("poll()", |vm, a, _| get(vm, a[0], false, Long::No)), ("pollFirst()", |vm, a, _| get(vm, a[0], false, Long::No)), ("pollLast()", |vm, a, _| get(vm, a[0], true, Long::No)),
        ("take", |vm, a, _| get(vm, a[0], false, Long::Ever)), ("takeFirst", |vm, a, _| get(vm, a[0], false, Long::Ever)), ("takeLast", |vm, a, _| get(vm, a[0], true, Long::Ever)),
        ("poll", |vm, a, _| { let n = long(vm, a, 1)?; get(vm, a[0], false, n) }), ("pollFirst", |vm, a, _| { let n = long(vm, a, 1)?; get(vm, a[0], false, n) }), ("pollLast", |vm, a, _| { let n = long(vm, a, 1)?; get(vm, a[0], true, n) }),
        ("peek", |vm, a, _| peek(vm, a, false)), ("peekFirst", |vm, a, _| peek(vm, a, false)), ("peekLast", |vm, a, _| peek(vm, a, true)),
        ("size", |vm, a, _| i(queue(vm, a[0]).len() as i32)), ("isEmpty", |vm, a, _| z(queue(vm, a[0]).is_empty())), ("remainingCapacity", |vm, a, _| i(room(vm, a[0])? as i32)), ("clear", |vm, a, _| { queue(vm, a[0]).clear(); vm.next(a[0] | ROOM); NOTHING }),
        ("contains", |vm, a, _| z(find(vm, a[0], a[1], false)?.is_some())), ("remove(Ljava/lang/Object;)", |vm, a, _| remove(vm, a, false)), ("removeLastOccurrence", |vm, a, _| remove(vm, a, true)),
        ("iterator", |vm, a, _| walk(vm, a[0], false)), ("descendingIterator", |vm, a, _| walk(vm, a[0], true)),
    ];
    g.natives("azz/Ring", ring);
    g.natives("azz/Deque", &[ring, &[
        ("put", |vm, a, _| { put(vm, a[0], a[1], false, Long::Lazy)?; NOTHING }), ("putLast", |vm, a, _| { put(vm, a[0], a[1], false, Long::Lazy)?; NOTHING }), ("putFirst", |vm, a, _| { put(vm, a[0], a[1], true, Long::Lazy)?; NOTHING }),
        ("take", |vm, a, _| get(vm, a[0], false, Long::Lazy)), ("takeFirst", |vm, a, _| get(vm, a[0], false, Long::Lazy)), ("takeLast", |vm, a, _| get(vm, a[0], true, Long::Lazy)),
    ]].concat());
    g.def("azz/Walk", "java/lang/Object", "java/util/Iterator", "of down at next last", &[
        ("hasNext", |vm, a, _| z(vm.heap.objs[a[0] as usize].f[3] != 0)),
        ("next", |vm, a, _| { let f = &mut vm.heap.objs[a[0] as usize].f; let e = f[3]; if e == 0 { return Err(vm.throw("java/util/NoSuchElementException", "")) } f[4] = f[2]; step(vm, r(a[0])); Ok(e) }),
        ("remove", |vm, a, _| { let f = &mut vm.heap.objs[a[0] as usize].f; let (x, at) = (f[0], std::mem::replace(&mut f[4], i64::MIN as u64) as i64); if at == i64::MIN { return Err(vm.throw("java/lang/IllegalStateException", "")) } cut(vm, x, at); NOTHING }),
    ]);
    g.natives("java/util/concurrent/SynchronousQueue", &[
        ("offer(Ljava/lang/Object;)", |vm, a, _| bring(vm, a, Long::No)), ("put", |vm, a, _| { bring(vm, a, Long::Ever)?; NOTHING }), ("offer", |vm, a, _| { let n = long(vm, a, 2)?; bring(vm, a, n) }),
        ("poll()", |vm, a, _| fetch(vm, a, Long::No)), ("take", |vm, a, _| fetch(vm, a, Long::Ever)), ("poll", |vm, a, _| { let n = long(vm, a, 1)?; fetch(vm, a, n) }),
    ]);
    g.natives("java/lang/Thread", &[
        ("currentThread", |vm, _, _| o(current(vm)?)), ("start0", |vm, a, _| { vm.start_thread(r(a[0])); NOTHING }), ("yield", |vm, _, _| { vm.budget = 0; NOTHING }), ("onSpinWait", |vm, _, _| { vm.budget = 0; NOTHING }),
        ("sleep0", |vm, a, _| { interrupted(vm)?; if a[0] as i64 <= 0 { vm.budget = 0 } vm.sleep_ns(Some(a[0] as i64))?; NOTHING }),
        ("join0", |vm, a, _| { let ns = for_ever(vm, a[1], a[2])?; if !vm.th.told { if number(vm, a[0]).is_none() { return NOTHING } interrupted(vm)? } vm.hear(a[0] | EVENT, ns)?; NOTHING }),
        ("interrupt", |vm, a, _| { if let Some(n) = number(vm, a[0]) { vm.interrupt(n) } NOTHING }), ("isInterrupted", |vm, a, _| { let n = number(vm, a[0]); z(n.is_some_and(|n| vm.thread(n).is_some_and(|t| t.interrupted))) }), ("interrupted", |vm, _, _| z(std::mem::take(&mut vm.th.interrupted))),
        ("isAlive", |vm, a, _| z(number(vm, a[0]).is_some())), ("holdsLock", |vm, a, _| { if a[0] == 0 { return Err(vm.npe("holdsLock")) } z(vm.holds(a[0]) > 0) }),
        // The number of the constant of Thread.State.
        ("state0", |vm, a, _| { if vm.get(r(a[0]), "$num") == 0 { return i(0) } let Some(n) = number(vm, a[0]) else { return i(5) }; let t = vm.thread(n).unwrap(); i(if !t.blocked || !t.io.is_empty() || t.line >> 32 == CLASS >> 32 { 1 } else if t.line != 0 && t.line < LOCK { 2 } else if t.wake.is_some() { 4 } else { 3 }) }),
        ("frames", |vm, a, _| { let v = match number(vm, a[0]) { Some(n) => frames(vm, n), None => vec![] }; elements(vm, &v) }),
        ("all", |vm, _, _| { main_thread(vm)?; let mut v: Vec<u32> = vm.threads().map(|t| t.id).collect(); v.sort(); objects(vm, v) }),
        // What a new thread inherits: key, value, key, value ...
        ("inheritable", |vm, _, _| { if !vm.th.heirs { return NOTHING } let l: Vec<(Ref, Ref)> = vm.th.locals.iter().map(|(k, v)| (*k, *v)).collect(); let mut v = vec![]; for (k, x) in l { if vm.is(k, "java/lang/InheritableThreadLocal") { v.extend([k, x]) } } o(vm.array("[Ljava/lang/Object;", v)) }),
    ]);
    g.natives("java/lang/ThreadLocal", &[
        // Without a value the answer is the ThreadLocal itself.
        ("value", |vm, a, _| o(vm.th.locals.get(&r(a[0])).copied().unwrap_or(r(a[0])))), ("keep", |vm, a, _| { vm.th.locals.insert(r(a[0]), r(a[1])); vm.th.heirs |= a[2] != 0; NOTHING }), ("remove", |vm, a, _| { vm.th.locals.remove(&r(a[0])); NOTHING }),
    ]);
    g.def("azz/Line", "java/lang/Object", "", "", &[
        // Nothing may have happened since the thread has looked: whoever tells counts it in `$ticks`.
        ("await", |vm, a, _| { if !vm.th.told { interrupted(vm)?; if vm.get(r(a[0]), "$ticks") as u32 != a[1] as u32 { return z(true) } } z(vm.hear(a[0] | EVENT, Some(a[2] as i64).filter(|n| *n >= 0))?) }),
        ("awaitDeaf", |vm, a, _| { if !vm.th.told && vm.get(r(a[0]), "$ticks") as u32 != a[1] as u32 { return z(true) } z(vm.hear(a[0] | EVENT, Some(a[2] as i64).filter(|n| *n >= 0))?) }),
        ("tell", |vm, a, _| { vm.tell(a[0] | EVENT, false); NOTHING }), ("tellAll", |vm, a, _| { vm.tell(a[0] | EVENT, true); NOTHING }), ("length", |vm, a, _| i(vm.in_line(a[0] | EVENT).len() as i32)),
        ("check", |vm, _, _| { interrupted(vm)?; NOTHING }), ("stop", |vm, a, _| { vm.uncaught(r(a[0])); NOTHING }),
    ]);

    // References are never cleared, so what they point to stays.
    g.def("java/lang/ref/Reference", "java/lang/Object", "", "value", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "value", a[1]); NOTHING }), ("get", |vm, a, _| Ok(vm.get(r(a[0]), "value"))), ("clear", |vm, a, _| { vm.set(r(a[0]), "value", 0); NOTHING }), ("enqueue", |_, _, _| z(false))]);
    g.same("java/lang/ref/WeakReference java/lang/ref/SoftReference java/lang/ref/PhantomReference", "java/lang/ref/Reference", "");
    g.def("java/lang/ref/ReferenceQueue", "java/lang/Object", "", "", &[("poll", |_, _, _| NOTHING), ("remove", |vm, _, _| { vm.until(None)?; NOTHING })]);

    g.natives("java/util/concurrent/atomic/AtomicInteger", atomic!(first, 1, i32, u32, any)); g.natives("java/util/concurrent/atomic/AtomicLong", atomic!(first, 1, i64, u64, any));
    g.natives("java/util/concurrent/atomic/AtomicBoolean", atomic!(first, 1, i32, u32, any)); g.natives("java/util/concurrent/atomic/AtomicReference", atomic!(first, 1, i32, u32, any));
    g.natives("java/util/concurrent/atomic/AtomicIntegerArray", array!(i32, u32)); g.natives("java/util/concurrent/atomic/AtomicLongArray", array!(i64, u64)); g.natives("java/util/concurrent/atomic/AtomicReferenceArray", array!(i32, u32));
    g.natives("azz/IntUpdater", atomic!(field, 2, i32, u32, any)); g.natives("azz/LongUpdater", atomic!(field, 2, i64, u64, any)); g.natives("azz/RefUpdater", atomic!(field, 2, i32, u32, fits));
    g.def("azz/Fields", "java/lang/Object", "", "", &[("find", |vm, a, _| find_field(vm, a))]);

    g.natives("java/util/concurrent/locks/ReentrantLock", &[
        ("lock", |vm, a, _| { let k = key(vm, a[0]); lock(vm, k, None, true)?; NOTHING }), ("lockInterruptibly", |vm, a, _| { let k = key(vm, a[0]); lock(vm, k, None, false)?; NOTHING }), ("tryLock()", |vm, a, _| { let k = key(vm, a[0]); z(vm.take(k, true)) }), ("tryLock", |vm, a, _| { let (k, ns) = (key(vm, a[0]), to_ns(vm, a[1], a[2])?); lock(vm, k, Some(ns), false) }),
        ("unlock", |vm, a, _| { let k = key(vm, a[0]); let ok = vm.give(k); unlocked(vm, ok, "") }), ("getHoldCount", |vm, a, _| { let k = key(vm, a[0]); i(vm.holds(k) as i32) }), ("isHeldByCurrentThread", |vm, a, _| { let k = key(vm, a[0]); z(vm.holds(k) > 0) }), ("isLocked", |vm, a, _| { let k = key(vm, a[0]); z(vm.hold(k).is_some_and(|h| h.holds > 0)) }),
        ("setFair", |vm, a, _| { let k = key(vm, a[0]); if let Some(h) = vm.hold(k) { h.fair = a[1] != 0 } NOTHING }), ("isFair", |vm, a, _| { let k = key(vm, a[0]); z(vm.hold(k).is_some_and(|h| h.fair)) }), ("getOwner", owner), ("waiting", waiting), ("queued", |vm, a, _| { let v = vm.in_line(a[0] | LOCK); objects(vm, v) }), ("getQueueLength", |vm, a, _| i(vm.in_line(a[0] | LOCK).len() as i32)),
    ]);
    fn owner(vm: &mut Vm, a: &[u64], _: &Method) -> R { let k = key(vm, a[0]); let id = vm.hold(k).filter(|h| h.holds > 0).map(|h| h.owner); if id == Some(vm.th.id) { return o(current(vm)?) } o(id.and_then(|id| vm.thread(id)).map_or(0, |t| t.obj)) }
    /// Those who wait for a Condition of this lock.
    fn waiting(vm: &mut Vm, a: &[u64], _: &Method) -> R {
        if a[1] == 0 { return Err(vm.npe("condition")) }
        if !vm.is(r(a[1]), "azz/Condition") || *word(vm, a[1])? != a[0] { return Err(vm.throw("java/lang/IllegalArgumentException", "not owner")) }
        let k = key(vm, a[0]);
        if vm.holds(k) == 0 { return unlocked(vm, false, "") }
        let v = vm.in_line(a[1] | WAIT);
        objects(vm, v)
    }
    g.natives("azz/Condition", &[
        ("await()", |vm, a, _| { cond_wait(vm, a, None, false)?; NOTHING }), ("await", |vm, a, _| { let ns = to_ns(vm, a[1], a[2])?; cond_wait(vm, a, Some(ns.max(0)), false) }), ("awaitUninterruptibly", |vm, a, _| { cond_wait(vm, a, None, true)?; NOTHING }), ("until", |vm, a, _| cond_wait(vm, a, until_time(a[1]), false)),
        ("awaitNanos", |vm, a, _| { cond_wait(vm, a, Some((a[1] as i64).max(0)), false)?; let (now, end) = (std::time::Instant::now(), vm.th.end.unwrap_or_else(std::time::Instant::now)); l(if end > now { (end - now).as_nanos() as i64 } else { -((now - end).as_nanos() as i64) }) }),
        ("signal", |vm, a, _| signal(vm, a, false)), ("signalAll", |vm, a, _| signal(vm, a, true)),
    ]);
    g.natives("java/util/concurrent/locks/ReentrantReadWriteLock", &[
        ("setFair", |vm, a, _| { let k = key(vm, a[0]); if let Some(h) = vm.hold(k) { h.fair = a[1] != 0 } NOTHING }), ("isFair", |vm, a, _| { let k = key(vm, a[0]); z(vm.hold(k).is_some_and(|h| h.fair)) }), ("getOwner", owner), ("waiting", waiting), ("getQueueLength", |vm, a, _| i(vm.in_line(a[0] | LOCK).len() as i32)),
        ("getReadLockCount", |vm, a, _| { let k = key(vm, a[0]); i(vm.hold(k).map_or(0, |h| h.readers.iter().map(|r| r.1).sum::<u32>()) as i32) }), ("getReadHoldCount", |vm, a, _| { let (k, me) = (key(vm, a[0]), vm.th.id); i(vm.hold(k).and_then(|h| h.readers.iter().find(|r| r.0 == me)).map_or(0, |r| r.1) as i32) }),
        ("getWriteHoldCount", |vm, a, _| { let k = key(vm, a[0]); i(vm.holds(k) as i32) }), ("isWriteLocked", |vm, a, _| { let k = key(vm, a[0]); z(vm.hold(k).is_some_and(|h| h.holds > 0)) }),
        // Which of those who wait want to read (2), to write (1) or either (3).
        ("queued", |vm, a, _| { let mut v = vm.in_line(a[0] | LOCK); v.retain(|t| vm.thread(*t).is_some_and(|t| a[1] >> (t.reads as u64) & 1 != 0)); objects(vm, v) }),
    ]);
    g.natives("java/util/concurrent/locks/ReentrantReadWriteLock$ReadLock", &[
        ("lock", |vm, a, _| { let k = of(vm, a[0])?; lock_shared(vm, k, None, true)?; NOTHING }), ("lockInterruptibly", |vm, a, _| { let k = of(vm, a[0])?; lock_shared(vm, k, None, false)?; NOTHING }), ("tryLock()", |vm, a, _| { let k = of(vm, a[0])?; z(vm.take_shared(k, true)) }), ("tryLock", |vm, a, _| { let (k, ns) = (of(vm, a[0])?, to_ns(vm, a[1], a[2])?); lock_shared(vm, k, Some(ns), false) }),
        ("unlock", |vm, a, _| { let k = of(vm, a[0])?; let ok = vm.give_shared(k); unlocked(vm, ok, "attempt to unlock read lock, not locked by current thread") }),
    ]);
    g.natives("java/util/concurrent/locks/ReentrantReadWriteLock$WriteLock", &[
        ("lock", |vm, a, _| { let k = of(vm, a[0])?; lock(vm, k, None, true)?; NOTHING }), ("lockInterruptibly", |vm, a, _| { let k = of(vm, a[0])?; lock(vm, k, None, false)?; NOTHING }), ("tryLock()", |vm, a, _| { let k = of(vm, a[0])?; z(vm.take(k, true)) }), ("tryLock", |vm, a, _| { let (k, ns) = (of(vm, a[0])?, to_ns(vm, a[1], a[2])?); lock(vm, k, Some(ns), false) }),
        ("unlock", |vm, a, _| { let k = of(vm, a[0])?; let ok = vm.give(k); unlocked(vm, ok, "") }),
    ]);
    g.natives("java/util/concurrent/locks/LockSupport", &[
        ("park()", |vm, _, _| park(vm, 0, None)), ("park", |vm, a, _| park(vm, a[0], None)), ("parkNanos(J)", |vm, a, _| park(vm, 0, Some(a[0] as i64))), ("parkNanos", |vm, a, _| park(vm, a[0], Some(a[1] as i64))), ("parkUntil(J)", |vm, a, _| park(vm, 0, until_time(a[0]))), ("parkUntil", |vm, a, _| park(vm, a[0], until_time(a[1]))),
        ("unpark", |vm, a, _| { if let Some(n) = number(vm, a[0]) { if let Some(t) = vm.thread(n) { t.permit = true } vm.rouse(n) } NOTHING }), ("getBlocker", |vm, a, _| { if a[0] == 0 { return Err(vm.npe("thread")) } Ok(vm.get(r(a[0]), "$blocker")) }), ("setCurrentBlocker", |vm, a, _| { let t = current(vm)?; vm.set(t, "$blocker", a[0]); NOTHING }),
    ]);

    g.natives("java/util/concurrent/CountDownLatch", &[
        ("countDown", |vm, a, _| { let n = word(vm, a[0])?; if *n > 0 { *n -= 1; if *n == 0 { vm.tell(a[0] | EVENT, true) } } NOTHING }), ("getCount", |vm, a, _| word(vm, a[0]).copied()), ("await()", |vm, a, _| { count_down(vm, a[0], None)?; NOTHING }), ("await", |vm, a, _| { let ns = to_ns(vm, a[1], a[2])?; count_down(vm, a[0], Some(ns)) }),
    ]);
    g.natives("java/util/concurrent/Semaphore", &[
        ("take", |vm, a, _| { acquire(vm, a[0], a[1], None, a[2] != 0)?; NOTHING }), ("takeNow", |vm, a, _| { let p = word(vm, a[0])?; let (have, n) = (*p as i32 as i64, a[1] as i32 as i64); let ok = have >= n; if ok { *p = (have - n) as u32 as u64 } z(ok) }), ("takeWithin", |vm, a, _| acquire(vm, a[0], a[1], Some(a[2] as i64), false)),
        ("give", |vm, a, _| { let p = word(vm, a[0])?; let n = (*p as i32).checked_add(a[1] as i32); match n { Some(n) => *p = n as u32 as u64, None => return Err(vm.throw("java/lang/Error", "Maximum permit count exceeded")) } vm.next(a[0] | LOCK); NOTHING }),
        ("queued", |vm, a, _| { let v = vm.in_line(a[0] | LOCK); objects(vm, v) }),
    ]);
}
