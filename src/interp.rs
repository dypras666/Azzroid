//! The instruction loop. A register is 64 bits; a wide value sits whole in the first register of its pair.
use crate::heap::*;
use crate::vm::*;
use std::rc::Rc;

#[inline(always)] fn f(v: u64) -> f32 { f32::from_bits(v as u32) }
#[inline(always)] fn d(v: u64) -> f64 { f64::from_bits(v) }
#[inline(always)] fn fb(v: f32) -> u64 { v.to_bits() as u64 }
#[inline(always)] fn ib(v: i32) -> u64 { v as u32 as u64 }

impl Vm {
    /// Go to the handler for an exception, dropping frames down to `stop`. False if nobody handles it.
    fn unwind(&mut self, ex: Ref, stop: usize) -> bool {
        while self.th.frames.len() > stop {
            let fr = self.th.frames.last().unwrap();
            let (code, pc, base) = (fr.code.clone(), fr.pc as u32, fr.base);
            for t in &code.tries {
                if pc < t.start || pc >= t.end { continue }
                let mut to = None;
                for (ty, at) in &t.handlers {
                    let c = self.dex_type(code.dex, *ty);
                    if self.is_sub(self.class_of(ex), c) { to = Some(*at); break }
                }
                if let Some(at) = to.or(t.any) {
                    self.th.frames.last_mut().unwrap().pc = at as usize;
                    self.th.exc = ex;
                    return true;
                }
                break;
            }
            self.th.frames.pop();
            self.th.regs.truncate(base);
        }
        false
    }

    /// Run until the frame above `stop` returns. A `nested` run waits out whatever blocks it;
    /// otherwise `Stop::Block` comes back when it is another thread's turn, and calling again goes on.
    pub fn run(&mut self, stop: usize, nested: bool) -> R {
        'frame: loop {
            let fr = self.th.frames.last().unwrap();
            let (code, base, mut pc, class) = (fr.code.clone(), fr.base, fr.pc, fr.m.class);
            let di = code.dex;
            let ins = &code.insns[..];
            macro_rules! g { ($n:expr) => { self.th.regs[base + $n as usize] } }
            macro_rules! fail { ($e:expr) => {{
                let e: Stop = $e;
                self.th.frames.last_mut().unwrap().pc = pc;
                match e {
                    Stop::Throw(r) => { if self.unwind(r, stop) { continue 'frame } return Err(e) }
                    Stop::Block => { if !nested { return Err(e) } self.wait_a_little(); continue }
                }
            }} }
            macro_rules! ok { ($e:expr) => { match $e { Ok(v) => v, Err(e) => fail!(e) } } }
            macro_rules! throw { ($c:expr, $m:expr) => {{ let e = self.throw($c, $m); fail!(e) }} }
            macro_rules! turn { () => {{
                self.budget -= 1;
                if self.budget < 0 {
                    self.budget = SLICE;
                    self.steps += 1;
                    if !nested { self.th.frames.last_mut().unwrap().pc = pc; return Err(Stop::Block) }
                    self.th.frames.last_mut().unwrap().pc = pc;
                    self.give_way();
                }
            }} }
            macro_rules! jump { ($o:expr) => {{ let o = $o as i32; pc = (pc as i64 + o as i64) as usize; if o <= 0 { turn!() } continue }} }
            loop {
                if pc >= ins.len() { throw!("java/lang/VerifyError", "the code runs past its end") }
                let i = ins[pc];
                let (aa, a4, b4) = ((i >> 8) as usize, (i >> 8 & 15) as usize, (i >> 12) as usize);
                macro_rules! n { ($k:expr) => { match ins.get(pc + $k) { Some(v) => *v, None => throw!("java/lang/VerifyError", "cut off instruction") } } }
                macro_rules! n32 { ($k:expr) => { (n!($k) as u32 | (n!($k + 1) as u32) << 16) } }
                macro_rules! bc { () => {{ let w = n!(1); ((w & 255) as usize, (w >> 8) as usize) }} }
                macro_rules! test { ($e:expr) => { if $e { jump!(n!(1) as i16) } else { pc += 2 } } }
                macro_rules! un { ($e:expr) => {{ let x = g!(b4); g!(a4) = $e(x); pc += 1 }} }
                macro_rules! bin { ($e:expr) => {{ let (b, c) = bc!(); let (x, y) = (g!(b), g!(c)); g!(aa) = $e(x, y); pc += 2 }} }
                macro_rules! two { ($e:expr) => {{ let (x, y) = (g!(a4), g!(b4)); g!(a4) = $e(x, y); pc += 1 }} }
                match i as u8 {
                    0x00 => pc += 1,
                    0x01 | 0x04 | 0x07 => { g!(a4) = g!(b4); pc += 1 }
                    0x02 | 0x05 | 0x08 => { g!(aa) = g!(n!(1)); pc += 2 }
                    0x03 | 0x06 | 0x09 => { g!(n!(1)) = g!(n!(2)); pc += 3 }
                    0x0a..=0x0c => { g!(aa) = self.th.result; pc += 1 }
                    0x0d => { g!(aa) = self.th.exc as u64; self.th.exc = 0; pc += 1 }
                    0x0e..=0x11 => {
                        self.th.result = if i as u8 == 0x0e { 0 } else { g!(aa) };
                        self.th.frames.pop();
                        self.th.regs.truncate(base);
                        if self.th.frames.len() <= stop { return Ok(self.th.result) }
                        self.th.frames.last_mut().unwrap().pc += 3;
                        continue 'frame;
                    }
                    0x12 => { g!(a4) = ib((i as i16 >> 12) as i32); pc += 1 }
                    0x13 => { g!(aa) = ib(n!(1) as i16 as i32); pc += 2 }
                    0x14 => { g!(aa) = n32!(1) as u64; pc += 3 }
                    0x15 => { g!(aa) = (n!(1) as u64) << 16; pc += 2 }
                    0x16 => { g!(aa) = n!(1) as i16 as i64 as u64; pc += 2 }
                    0x17 => { g!(aa) = n32!(1) as i32 as i64 as u64; pc += 3 }
                    0x18 => { g!(aa) = n32!(1) as u64 | (n32!(3) as u64) << 32; pc += 5 }
                    0x19 => { g!(aa) = (n!(1) as u64) << 48; pc += 2 }
                    0x1a => { g!(aa) = self.literal(di, n!(1) as u32) as u64; pc += 2 }
                    0x1b => { g!(aa) = self.literal(di, n32!(1)) as u64; pc += 3 }
                    0x1c => { let c = self.dex_type(di, n!(1) as u32); g!(aa) = self.class_object(c) as u64; pc += 2 }
                    0x1d => { let o = g!(aa) as Ref; if o == 0 { throw!("java/lang/NullPointerException", "synchronized on null") } ok!(self.lock(o)); pc += 1 }
                    0x1e => { let o = g!(aa) as Ref; if o == 0 { throw!("java/lang/NullPointerException", "synchronized on null") } ok!(self.unlock(o)); pc += 1 }
                    0x1f => {
                        let o = g!(aa) as Ref;
                        if o != 0 {
                            let c = self.dex_type(di, n!(1) as u32);
                            let k = self.class_of(o);
                            if !self.is_sub(k, c) && !self.classes[c as usize].stub && !self.classes[k as usize].stub {
                                let m = format!("{} cannot be cast to {}", self.java_name(k), self.java_name(c));
                                throw!("java/lang/ClassCastException", &m)
                            }
                        }
                        pc += 2
                    }
                    0x20 => { let c = self.dex_type(di, n!(1) as u32); let o = g!(b4) as Ref; g!(a4) = (o != 0 && self.is_sub(self.class_of(o), c)) as u64; pc += 2 }
                    0x21 => {
                        let o = g!(b4) as Ref;
                        if o == 0 { throw!("java/lang/NullPointerException", "Attempt to get length of null array") }
                        g!(a4) = array_len(self.d(o)) as u64;
                        pc += 1
                    }
                    0x22 => {
                        self.gc_if_due();
                        let c = self.dex_type(di, n!(1) as u32);
                        if !self.ready(c) { self.th.frames.last_mut().unwrap().pc = pc; ok!(self.init_or_block(c)) }
                        g!(aa) = self.new_of(c, Data::None) as u64;
                        pc += 2
                    }
                    0x23 => {
                        self.gc_if_due();
                        let (c, len) = (self.dex_type(di, n!(1) as u32), g!(b4) as i32);
                        g!(a4) = ok!(self.new_array(c, len)) as u64;
                        pc += 2
                    }
                    0x24 | 0x25 => {
                        let c = self.dex_type(di, n!(1) as u32);
                        let first = n!(2);
                        let v: Vec<u64> = if i as u8 == 0x25 { (0..aa).map(|k| g!(first as usize + k)).collect() }
                            else { (0..b4).map(|k| if k < 4 { g!(first >> (4 * k) & 15) } else { g!(a4) }).collect() };
                        let d = if &*self.classes[c as usize].name == "[I" { Data::Ints(v.iter().map(|x| *x as i32).collect()) } else { Data::Refs(v.iter().map(|x| *x as Ref).collect()) };
                        self.th.result = self.new_of(c, d) as u64;
                        pc += 3
                    }
                    0x26 => {
                        let (o, at) = (g!(aa) as Ref, (pc as i64 + n32!(1) as i32 as i64) as usize);
                        if let (Some(w), Some(l), Some(h)) = (ins.get(at + 1), ins.get(at + 2), ins.get(at + 3)) {
                            let (w, count) = (*w as usize, *l as usize | (*h as usize) << 16);
                            let bytes: Vec<u8> = ins[at + 4..].iter().take((w * count).div_ceil(2)).flat_map(|x| x.to_le_bytes()).collect();
                            fill(self.dm(o), &bytes, w);
                        }
                        pc += 3
                    }
                    0x27 => { let o = g!(aa) as Ref; if o == 0 { throw!("java/lang/NullPointerException", "throw null") } fail!(Stop::Throw(o)) }
                    0x28 => jump!(i as i16 >> 8),
                    0x29 => jump!(n!(1) as i16),
                    0x2a => jump!(n32!(1)),
                    0x2b | 0x2c => {
                        let (v, at) = (g!(aa) as i32, (pc as i64 + n32!(1) as i32 as i64) as usize);
                        let w = |k: usize| ins.get(k).copied().unwrap_or(0);
                        let w2 = |k: usize| w(k) as u32 as i32 | (w(k + 1) as i32) << 16;
                        let count = w(at + 1) as usize;
                        let hit = if i as u8 == 0x2b { let k = v.wrapping_sub(w2(at + 2)); (k >= 0 && (k as usize) < count).then(|| w2(at + 4 + 2 * k as usize)) }
                            else {
                                let (mut lo, mut hi) = (0, count);
                                while lo < hi { let m = (lo + hi) / 2; if w2(at + 2 + 2 * m) < v { lo = m + 1 } else { hi = m } }
                                (lo < count && w2(at + 2 + 2 * lo) == v).then(|| w2(at + 2 + 2 * count + 2 * lo))
                            };
                        match hit { Some(o) => jump!(o), None => pc += 3 }
                    }
                    0x2d | 0x2e => { let less = i as u8 == 0x2d; bin!(|x, y| { let (x, y) = (f(x), f(y)); ib(if x > y { 1 } else if x == y { 0 } else if x < y || less { -1 } else { 1 }) }) }
                    0x2f | 0x30 => { let less = i as u8 == 0x2f; bin!(|x, y| { let (x, y) = (d(x), d(y)); ib(if x > y { 1 } else if x == y { 0 } else if x < y || less { -1 } else { 1 }) }) }
                    0x31 => bin!(|x, y| ib((x as i64).cmp(&(y as i64)) as i32)),
                    0x32 => test!(g!(a4) as u32 == g!(b4) as u32), 0x33 => test!(g!(a4) as u32 != g!(b4) as u32),
                    0x34 => test!((g!(a4) as i32) < g!(b4) as i32), 0x35 => test!(g!(a4) as i32 >= g!(b4) as i32),
                    0x36 => test!(g!(a4) as i32 > g!(b4) as i32), 0x37 => test!(g!(a4) as i32 <= g!(b4) as i32),
                    0x38 => test!(g!(aa) as u32 == 0), 0x39 => test!(g!(aa) as u32 != 0),
                    0x3a => test!((g!(aa) as i32) < 0), 0x3b => test!(g!(aa) as i32 >= 0), 0x3c => test!(g!(aa) as i32 > 0), 0x3d => test!(g!(aa) as i32 <= 0),
                    0x44..=0x4a => {
                        let (b, c) = bc!();
                        let (o, k) = (g!(b) as Ref, g!(c) as i32);
                        if o == 0 { throw!("java/lang/NullPointerException", "Attempt to read from null array") }
                        match load(self.d(o), k as usize) {
                            Some(v) => { g!(aa) = v; pc += 2 }
                            None => { let m = format!("length={}; index={k}", array_len(self.d(o))); throw!("java/lang/ArrayIndexOutOfBoundsException", &m) }
                        }
                    }
                    0x4b..=0x51 => {
                        let (b, c) = bc!();
                        let (o, k, v) = (g!(b) as Ref, g!(c) as i32, g!(aa));
                        if o == 0 { throw!("java/lang/NullPointerException", "Attempt to write to null array") }
                        if store(self.dm(o), k as usize, v) { pc += 2 } else { let m = format!("length={}; index={k}", array_len(self.d(o))); throw!("java/lang/ArrayIndexOutOfBoundsException", &m) }
                    }
                    0x52..=0x58 => {
                        let o = g!(b4) as usize;
                        let s = ok!(self.instance_slot(di, n!(1) as usize));
                        if o == 0 { let m = format!("Attempt to read field '{}' on a null object reference", self.field_name(di, n!(1) as usize)); throw!("java/lang/NullPointerException", &m) }
                        match self.heap.objs[o].f.get(s) { Some(v) => g!(a4) = *v, None => throw!("java/lang/NoSuchFieldError", "wrong kind of object") }
                        pc += 2
                    }
                    0x59..=0x5f => {
                        let (o, v) = (g!(b4) as usize, g!(a4));
                        let s = ok!(self.instance_slot(di, n!(1) as usize));
                        if o == 0 { let m = format!("Attempt to write to field '{}' on a null object reference", self.field_name(di, n!(1) as usize)); throw!("java/lang/NullPointerException", &m) }
                        match self.heap.objs[o].f.get_mut(s) { Some(x) => *x = v, None => throw!("java/lang/NoSuchFieldError", "wrong kind of object") }
                        pc += 2
                    }
                    0x60..=0x66 => { self.th.frames.last_mut().unwrap().pc = pc; let s = ok!(self.static_slot(di, n!(1) as usize)); g!(aa) = self.statics[s]; pc += 2 }
                    0x67..=0x6d => { self.th.frames.last_mut().unwrap().pc = pc; let s = ok!(self.static_slot(di, n!(1) as usize)); self.statics[s] = g!(aa); pc += 2 }
                    0x6e..=0x72 | 0x74..=0x78 => {
                        let range = i as u8 >= 0x74;
                        let kind = if range { i as u8 - 0x74 } else { i as u8 - 0x6e };
                        let (idx, w) = (n!(1) as usize, n!(2));
                        let count = if range { aa } else { b4 };
                        let reg = |k: usize| if range { w as usize + k } else if k < 4 { (w >> (4 * k) & 15) as usize } else { a4 };
                        self.th.frames.last_mut().unwrap().pc = pc;
                        turn!();
                        if self.heap.due() { self.gc_if_due() }
                        let ld = self.dexes[di].clone();
                        let mr = match ld.methods.get(idx).and_then(|m| m.borrow().clone()) { Some(m) => m, None => self.method_ref(di, idx) };
                        let m = match kind {
                            0 | 4 => {
                                let o = g!(reg(0)) as Ref;
                                if o == 0 { let s = &self.sigs[mr.sig as usize]; let t = format!("Attempt to invoke method '{}.{}' on a null object reference", self.java_name(mr.class), s.name); throw!("java/lang/NullPointerException", &t) }
                                let c = self.class_of(o);
                                if mr.seen.get() == c { mr.seen_m.borrow().clone().unwrap() } else {
                                    let m = self.find(c, mr.sig);
                                    mr.seen.set(c);
                                    *mr.seen_m.borrow_mut() = Some(m.clone());
                                    m
                                }
                            }
                            1 => {
                                let from = if self.classes[mr.class as usize].flags & 0x200 != 0 { mr.class } else { self.classes[class as usize].sup };
                                self.find(from, mr.sig)
                            }
                            _ => {
                                let hit = mr.direct.borrow().clone();
                                match hit { Some(m) => m, None => {
                                    let m = self.find(mr.class, mr.sig);
                                    if kind == 3 { ok!(self.init_or_block(m.class)); ok!(self.init_or_block(mr.class)) }
                                    let m = if kind == 3 && m.flags & 8 == 0 { Rc::new(Method { flags: m.flags | 8, ..(*m).clone() }) } else { m };
                                    if kind != 3 || self.ready(m.class) && self.ready(mr.class) { *mr.direct.borrow_mut() = Some(m.clone()) }
                                    m
                                } }
                            }
                        };
                        if kind == 2 && g!(reg(0)) == 0 { throw!("java/lang/NullPointerException", "method called on null") }
                        ok!(self.start_more(m.class));
                        if let Body::Dex(to) = &m.body {
                            if self.th.frames.len() > 4000 { throw!("java/lang/StackOverflowError", "stack size 8MB") }
                            let nb = self.th.regs.len();
                            self.th.regs.resize(nb + to.regs, 0);
                            let at = nb + to.regs - to.ins.min(to.regs);
                            for k in 0..count.min(to.ins) { self.th.regs[at + k] = g!(reg(k)) }
                            self.th.frames.push(Frame { m: m.clone(), code: to.clone(), pc: 0, base: nb });
                            continue 'frame;
                        }
                        let mut args = [0u64; 12];
                        let mut long;
                        let (mut k, mut cnt) = (0, 0);
                        let out: &mut [u64] = if count <= 12 { &mut args } else { long = vec![0; count]; &mut long };
                        if kind != 3 { out[0] = g!(reg(0)); k = 1; cnt = 1 }
                        for wide in &mr.wide { if k >= count { break } out[cnt] = g!(reg(k)); cnt += 1; k += if *wide { 2 } else { 1 } }
                        // The handler of a proxy may take its time, so it gets a frame like any other method.
                        if let Body::Proxy(_) = m.body {
                            let (to, a) = ok!(crate::rt::reflect::proxy_call(self, &m, &out[..cnt]));
                            if let Body::Dex(code) = &to.body { self.enter(&to, code, &a); continue 'frame }
                        }
                        self.th.result = ok!(self.call_native(&m, &out[..cnt]));
                        pc += 3
                    }
                    0x7b => un!(|x| ib((x as i32).wrapping_neg())), 0x7c => un!(|x| ib(!(x as i32))),
                    0x7d => un!(|x| (x as i64).wrapping_neg() as u64), 0x7e => un!(|x: u64| !x),
                    0x7f => un!(|x| fb(-f(x))), 0x80 => un!(|x| (-d(x)).to_bits()),
                    0x81 => un!(|x| x as i32 as i64 as u64), 0x82 => un!(|x| fb(x as i32 as f32)), 0x83 => un!(|x| (x as i32 as f64).to_bits()),
                    0x84 => un!(|x| x as u32 as u64), 0x85 => un!(|x| fb(x as i64 as f32)), 0x86 => un!(|x| (x as i64 as f64).to_bits()),
                    0x87 => un!(|x| ib(f(x) as i32)), 0x88 => un!(|x| f(x) as i64 as u64), 0x89 => un!(|x| (f(x) as f64).to_bits()),
                    0x8a => un!(|x| ib(d(x) as i32)), 0x8b => un!(|x| d(x) as i64 as u64), 0x8c => un!(|x| fb(d(x) as f32)),
                    0x8d => un!(|x| ib(x as i8 as i32)), 0x8e => un!(|x| x as u16 as u64), 0x8f => un!(|x| ib(x as i16 as i32)),
                    op @ 0x90..=0x9a => {
                        let (b, c) = bc!();
                        g!(aa) = match int_op(op - 0x90, g!(b) as i32, g!(c) as i32) { Some(v) => ib(v), None => throw!("java/lang/ArithmeticException", "divide by zero") };
                        pc += 2
                    }
                    op @ 0x9b..=0xa5 => {
                        let (b, c) = bc!();
                        g!(aa) = match long_op(op - 0x9b, g!(b) as i64, g!(c)) { Some(v) => v as u64, None => throw!("java/lang/ArithmeticException", "divide by zero") };
                        pc += 2
                    }
                    0xa6 => bin!(|x, y| fb(f(x) + f(y))), 0xa7 => bin!(|x, y| fb(f(x) - f(y))), 0xa8 => bin!(|x, y| fb(f(x) * f(y))), 0xa9 => bin!(|x, y| fb(f(x) / f(y))), 0xaa => bin!(|x, y| fb(f(x) % f(y))),
                    0xab => bin!(|x, y| (d(x) + d(y)).to_bits()), 0xac => bin!(|x, y| (d(x) - d(y)).to_bits()), 0xad => bin!(|x, y| (d(x) * d(y)).to_bits()), 0xae => bin!(|x, y| (d(x) / d(y)).to_bits()), 0xaf => bin!(|x, y| (d(x) % d(y)).to_bits()),
                    op @ 0xb0..=0xba => { g!(a4) = match int_op(op - 0xb0, g!(a4) as i32, g!(b4) as i32) { Some(v) => ib(v), None => throw!("java/lang/ArithmeticException", "divide by zero") }; pc += 1 }
                    op @ 0xbb..=0xc5 => { g!(a4) = match long_op(op - 0xbb, g!(a4) as i64, g!(b4)) { Some(v) => v as u64, None => throw!("java/lang/ArithmeticException", "divide by zero") }; pc += 1 }
                    0xc6 => two!(|x, y| fb(f(x) + f(y))), 0xc7 => two!(|x, y| fb(f(x) - f(y))), 0xc8 => two!(|x, y| fb(f(x) * f(y))), 0xc9 => two!(|x, y| fb(f(x) / f(y))), 0xca => two!(|x, y| fb(f(x) % f(y))),
                    0xcb => two!(|x, y| (d(x) + d(y)).to_bits()), 0xcc => two!(|x, y| (d(x) - d(y)).to_bits()), 0xcd => two!(|x, y| (d(x) * d(y)).to_bits()), 0xce => two!(|x, y| (d(x) / d(y)).to_bits()), 0xcf => two!(|x, y| (d(x) % d(y)).to_bits()),
                    op @ (0xd0..=0xd7 | 0xd8..=0xe2) => {
                        let (to, x, y, k) = if op < 0xd8 { (a4, g!(b4), n!(1) as i16 as i32, op - 0xd0) } else { let (b, c) = bc!(); (aa, g!(b), c as u8 as i8 as i32, op - 0xd8) };
                        // The second kind, "rsub", takes the operands the other way round.
                        let v = if k == 1 { Some(y.wrapping_sub(x as i32)) } else { int_op(k, x as i32, y) };
                        g!(to) = match v { Some(v) => ib(v), None => throw!("java/lang/ArithmeticException", "divide by zero") };
                        pc += 2
                    }
                    op => { let m = format!("instruction {op:#04x}"); self.report(m.clone()); throw!("java/lang/VerifyError", &m) }
                }
            }
        }
    }

    fn field_name(&self, di: usize, i: usize) -> String { let d = &self.dexes[di].dex; format!("{}.{}", d.type_name(d.fields[i].0 as u32).trim_matches(['L', ';']).replace('/', "."), d.string(d.fields[i].2)) }

    pub fn new_array(&mut self, c: u32, len: i32) -> Result<Ref, Stop> {
        if len < 0 { return Err(self.throw("java/lang/NegativeArraySizeException", &len.to_string())) }
        if len > 128 << 20 { return Err(self.throw("java/lang/OutOfMemoryError", "array is too large")) }
        let n = len as usize;
        let d = match &*self.classes[c as usize].name {
            "[Z" | "[B" => Data::Bytes(vec![0; n]), "[C" => Data::Chars(vec![0; n]), "[S" => Data::Shorts(vec![0; n]), "[I" => Data::Ints(vec![0; n]), "[J" => Data::Longs(vec![0; n]),
            "[F" => Data::Floats(vec![0.0; n]), "[D" => Data::Doubles(vec![0.0; n]), _ => Data::Refs(vec![0; n]),
        };
        Ok(self.new_of(c, d))
    }
}

fn int_op(op: u8, x: i32, y: i32) -> Option<i32> {
    Some(match op {
        0 => x.wrapping_add(y), 1 => x.wrapping_sub(y), 2 => x.wrapping_mul(y), 3 => { if y == 0 { return None } x.wrapping_div(y) } 4 => { if y == 0 { return None } x.wrapping_rem(y) }
        5 => x & y, 6 => x | y, 7 => x ^ y, 8 => x.wrapping_shl(y as u32), 9 => x.wrapping_shr(y as u32), _ => (x as u32).wrapping_shr(y as u32) as i32,
    })
}
fn long_op(op: u8, x: i64, y: u64) -> Option<i64> {
    let z = y as i64;
    Some(match op {
        0 => x.wrapping_add(z), 1 => x.wrapping_sub(z), 2 => x.wrapping_mul(z), 3 => { if z == 0 { return None } x.wrapping_div(z) } 4 => { if z == 0 { return None } x.wrapping_rem(z) }
        5 => x & z, 6 => x | z, 7 => x ^ z, 8 => x.wrapping_shl(y as u32), 9 => x.wrapping_shr(y as u32), _ => (x as u64).wrapping_shr(y as u32) as i64,
    })
}

pub fn array_len(d: &Data) -> usize {
    match d { Data::Bytes(v) => v.len(), Data::Chars(v) => v.len(), Data::Shorts(v) => v.len(), Data::Ints(v) => v.len(), Data::Longs(v) => v.len(), Data::Floats(v) => v.len(), Data::Doubles(v) => v.len(), Data::Refs(v) => v.len(), _ => 0 }
}
/// An array element as a register holds it.
pub fn load(d: &Data, i: usize) -> Option<u64> {
    Some(match d {
        Data::Refs(v) => *v.get(i)? as u64, Data::Ints(v) => ib(*v.get(i)?), Data::Bytes(v) => ib(*v.get(i)? as i32), Data::Chars(v) => *v.get(i)? as u64, Data::Shorts(v) => ib(*v.get(i)? as i32),
        Data::Longs(v) => *v.get(i)? as u64, Data::Floats(v) => fb(*v.get(i)?), Data::Doubles(v) => v.get(i)?.to_bits(), _ => return None,
    })
}
pub fn store(d: &mut Data, i: usize, x: u64) -> bool {
    macro_rules! put { ($v:expr, $x:expr) => { match $v.get_mut(i) { Some(p) => { *p = $x; true } None => false } } }
    match d {
        Data::Refs(v) => put!(v, x as Ref), Data::Ints(v) => put!(v, x as i32), Data::Bytes(v) => put!(v, x as i8), Data::Chars(v) => put!(v, x as u16), Data::Shorts(v) => put!(v, x as i16),
        Data::Longs(v) => put!(v, x as i64), Data::Floats(v) => put!(v, f(x)), Data::Doubles(v) => put!(v, d64(x)), _ => false,
    }
}
fn d64(x: u64) -> f64 { f64::from_bits(x) }

fn fill(d: &mut Data, b: &[u8], w: usize) {
    let mut le = b.chunks_exact(w.max(1)).map(|c| { let mut x = [0u8; 8]; x[..c.len().min(8)].copy_from_slice(&c[..c.len().min(8)]); u64::from_le_bytes(x) });
    let n = array_len(d);
    for i in 0..n { match le.next() { Some(x) => { store(d, i, x); } None => break } }
}
