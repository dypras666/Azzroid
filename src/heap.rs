//! Java objects and the garbage collector. An object is a number: its place in one big table.
use crate::ui;
use std::any::Any;
use std::cell::RefCell;
use std::collections::{HashMap, VecDeque};
use std::rc::Rc;

pub type Ref = u32;

/// What an object holds besides the fields of its class.
pub enum Data {
    Free, None,
    Str(Rc<[u16]>), Buf(Vec<u16>), Class(u32), Boxed(u64),
    Bytes(Vec<i8>), Chars(Vec<u16>), Shorts(Vec<i16>), Ints(Vec<i32>), Longs(Vec<i64>), Floats(Vec<f32>), Doubles(Vec<f64>), Refs(Vec<Ref>),
    List(Vec<Ref>), Map(Box<JMap>), Iter(Box<Iter>),
    Queue(Box<Queue>),
    View(Box<ui::view::View>), Draw(Box<ui::drawable::Drawable>), Paint(Box<ui::paint::Paint>), Path(Box<ui::paint::Shape>), Matrix(tiny_skia::Transform),
    Bitmap(Rc<RefCell<tiny_skia::Pixmap>>), Canvas(Box<ui::paint::Target>), Attrs(Rc<Vec<crate::res::Attr>>), Typed(Box<ui::inflate::Typed>),
    /// Anything that refers to no other object.
    Any(Box<dyn Any>),
}

pub struct Obj { pub class: u32, pub mark: bool, pub f: Box<[u64]>, pub d: Data }

/// A map or set in the order things were added, or sorted. Equal keys are found by the caller, who can run app code.
#[derive(Default)]
pub struct JMap { pub ents: Vec<Option<(i32, Ref, Ref)>>, pub index: HashMap<i32, Vec<u32>, Fast>, pub live: usize, pub sorted: bool, pub cmp: Ref, pub lru: bool, /** Counts whatever moves an entry. */ pub changes: u32 }

impl JMap {
    pub fn push(&mut self, h: i32, k: Ref, v: Ref) { self.index.entry(h).or_default().push(self.ents.len() as u32); self.ents.push(Some((h, k, v))); self.live += 1; self.changes = self.changes.wrapping_add(1) }
    /// For a sorted map.
    pub fn insert(&mut self, i: usize, h: i32, k: Ref, v: Ref) { self.ents.insert(i.min(self.ents.len()), Some((h, k, v))); self.live += 1; self.changes = self.changes.wrapping_add(1) }
    /// Make an entry the last one, because it was used.
    pub fn last(&mut self, i: usize) { if let Some((h, k, v)) = self.remove(i) { self.push(h, k, v) } }
    pub fn remove(&mut self, i: usize) -> Option<(i32, Ref, Ref)> {
        let e = if i >= self.ents.len() { None } else if self.sorted { self.ents.remove(i) } else { self.ents[i].take() }?;
        self.live -= 1;
        self.changes = self.changes.wrapping_add(1);
        if !self.sorted {
            if let Some(b) = self.index.get_mut(&e.0) { b.retain(|x| *x != i as u32); if b.is_empty() { self.index.remove(&e.0); } }
            if self.ents.len() > 32 && self.live * 2 < self.ents.len() { self.compact() }
        }
        Some(e)
    }
    fn compact(&mut self) {
        self.ents.retain(|e| e.is_some());
        self.index.clear();
        for (i, e) in self.ents.iter().enumerate() { if let Some(e) = e { self.index.entry(e.0).or_default().push(i as u32) } }
    }
    pub fn clear(&mut self) { self.ents.clear(); self.index.clear(); self.live = 0; self.changes = self.changes.wrapping_add(1) }
    pub fn iter(&self) -> impl DoubleEndedIterator<Item = (Ref, Ref)> + '_ { self.ents.iter().flatten().map(|e| (e.1, e.2)) }
}

pub struct Iter { pub src: Ref, pub items: Option<Vec<Ref>>, pub pos: usize, pub last: usize, /** The list's length when last seen: it must not change on the way. */ pub len: usize }

/// A queue of java.util.concurrent. Its elements have rising numbers, which are used only once, so that an iterator finds
/// its place again. `low` and `high` are the last ones that were given.
#[derive(Default)]
pub struct Queue { pub v: VecDeque<(i64, Ref)>, pub low: i64, pub high: i64 }

/// A quick hash for small keys that no attacker gains from.
#[derive(Clone, Copy, Default)]
pub struct Fast;
pub struct FastHasher(u64);
impl std::hash::BuildHasher for Fast { type Hasher = FastHasher; fn build_hasher(&self) -> FastHasher { FastHasher(0) } }
impl std::hash::Hasher for FastHasher {
    fn finish(&self) -> u64 { self.0 }
    fn write(&mut self, b: &[u8]) { for x in b { self.write_u64(*x as u64) } }
    fn write_u32(&mut self, x: u32) { self.write_u64(x as u64) }
    fn write_i32(&mut self, x: i32) { self.write_u64(x as u32 as u64) }
    fn write_u64(&mut self, x: u64) { self.0 = (self.0.rotate_left(5) ^ x).wrapping_mul(0x517c_c1b7_2722_0a95) }
}

pub struct Heap { pub objs: Vec<Obj>, free: Vec<Ref>, pub live: usize, pub since: usize, pub limit: usize }

impl Heap {
    pub fn new() -> Heap { Heap { objs: vec![Obj { class: 0, mark: false, f: Box::new([]), d: Data::None }], free: vec![], live: 0, since: 0, limit: 64 << 20 } }

    pub fn alloc(&mut self, class: u32, fields: usize, d: Data) -> Ref {
        let size = 64 + fields * 8 + match &d {
            Data::Str(s) => s.len() * 2, Data::Bytes(v) => v.len(), Data::Chars(v) => v.len() * 2, Data::Shorts(v) => v.len() * 2, Data::Ints(v) => v.len() * 4, Data::Floats(v) => v.len() * 4,
            Data::Longs(v) => v.len() * 8, Data::Doubles(v) => v.len() * 8, Data::Refs(v) => v.len() * 4, Data::Bitmap(b) => b.borrow().data().len(), Data::View(_) => 1024, _ => 32,
        };
        self.since += size;
        self.live += 1;
        let o = Obj { class, mark: false, f: vec![0; fields].into_boxed_slice(), d };
        match self.free.pop() { Some(r) => { self.objs[r as usize] = o; r } None => { self.objs.push(o); self.objs.len() as Ref - 1 } }
    }

    pub fn due(&self) -> bool { self.since > self.limit }

    /// Free everything that cannot be reached. Roots and plain fields may be numbers that only look like objects;
    /// that keeps a few dead objects alive, which does no harm because nothing ever moves.
    pub fn collect(&mut self, roots: impl Iterator<Item = u64>) {
        let n = self.objs.len() as u64;
        let mut todo: Vec<Ref> = vec![];
        for r in roots { if r != 0 && r < n { todo.push(r as Ref) } }
        while let Some(r) = todo.pop() {
            let o = &mut self.objs[r as usize];
            if o.mark || matches!(o.d, Data::Free) { continue }
            o.mark = true;
            for v in o.f.iter() { if *v != 0 && *v < n { todo.push(*v as Ref) } }
            let mut add = |r: Ref| if r != 0 && (r as u64) < n { todo.push(r) };
            match &o.d {
                Data::Refs(v) | Data::List(v) => v.iter().for_each(|r| add(*r)),
                Data::Queue(q) => q.v.iter().for_each(|e| add(e.1)),
                Data::Map(m) => { add(m.cmp); for (k, v) in m.iter() { add(k); add(v) } }
                Data::Iter(i) => { add(i.src); if let Some(v) = &i.items { v.iter().for_each(|r| add(*r)) } }
                Data::View(v) => v.refs(&mut add),
                Data::Draw(d) => d.refs(&mut add),
                Data::Paint(p) => p.refs(&mut add),
                Data::Canvas(c) => add(c.bitmap),
                Data::Typed(t) => t.refs(&mut add),
                _ => {}
            }
        }
        for i in 1..self.objs.len() {
            let o = &mut self.objs[i];
            if o.mark { o.mark = false }
            else if !matches!(o.d, Data::Free) { o.d = Data::Free; o.f = Box::new([]); o.class = 0; self.free.push(i as Ref); self.live -= 1 }
        }
        self.since = 0;
        self.limit = (64usize << 20).max(self.live * 64);
    }
}
