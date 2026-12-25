//! Classes, methods, threads and calls. The instruction loop itself is in interp.rs.
use crate::dex::{Code, Const, Dex};
use crate::fiber::Way;
use crate::heap::*;
use crate::rt::Registry;
pub use crate::threads::*;
use crate::ui::Ui;
use std::cell::{Cell, RefCell};
use std::collections::HashMap;
use std::rc::Rc;
use std::time::Instant;

/// Why a call did not return a value.
#[derive(Debug, Clone, Copy, PartialEq)]
pub enum Stop {
    Throw(Ref),
    /// The thread has to wait. The same instruction runs again when it is next scheduled.
    Block,
}
pub type R = Result<u64, Stop>;
pub type Native = fn(&mut Vm, &[u64], &Method) -> R;
pub type Sig = u32;

pub struct SigInfo { pub name: Rc<str>, pub params: Rc<[Rc<str>]>, pub ret: Rc<str>, /** "name(params)" */ pub key: Rc<str> }
#[derive(Clone)]
pub enum Body { Dex(Rc<Code>), Native(Native), Abstract, Missing, /** The handler of a Proxy answers; it is told which method was called by this java.lang.reflect.Method. */ Proxy(Ref) }
/// `index` is its number in the DEX file that describes the class, u32::MAX if none does.
#[derive(Clone)]
pub struct Method { pub class: u32, pub sig: Sig, pub info: Rc<SigInfo>, pub flags: u32, pub body: Body, pub index: u32 }
impl Method {
    /// The type of a parameter, "" if there are fewer.
    pub fn p(&self, i: usize) -> &str { self.info.params.get(i).map_or("", |s| s) }
    pub fn argc(&self) -> usize { self.info.params.len() }
    pub fn is_static(&self) -> bool { self.flags & 8 != 0 }
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Init { No, /** By this thread. */ Running(u32), Done, /** Its initialiser threw something: nobody can use the class. */ Failed }
/// Among the flags of a class: made by java.lang.reflect.Proxy.
pub const PROXY: u32 = 1 << 18;

pub struct Class {
    pub name: Rc<str>, pub sup: u32, pub ifaces: Vec<u32>, pub flags: u32, pub init: Init, pub dex: Option<(usize, usize)>, pub native: Option<&'static str>,
    pub methods: HashMap<Sig, Rc<Method>, Fast>, pub order: Vec<Rc<Method>>, vt: HashMap<Sig, Rc<Method>, Fast>, pub slots: usize, pub ifield: HashMap<Rc<str>, (u32, Rc<str>)>, pub sfield: HashMap<Rc<str>, (u32, Rc<str>)>,
    pub elem: u32, /** Nothing is known about it: neither the app nor Azzroid has it. */ pub stub: bool, pub object: Ref, /** For a class in Rust: the class of the library that has more of it in Java. */ more: u32,
}

/// A method as an instruction refers to it.
pub struct MethodRef { pub class: u32, pub sig: Sig, pub wide: Vec<bool>, pub direct: RefCell<Option<Rc<Method>>>, pub seen: Cell<u32>, pub seen_m: RefCell<Option<Rc<Method>>> }

pub struct LoadedDex { pub dex: Dex, pub types: Vec<Cell<u32>>, pub strings: Vec<Cell<Ref>>, pub ifields: Vec<Cell<u32>>, pub sfields: Vec<Cell<u32>>, pub methods: Vec<RefCell<Option<Rc<MethodRef>>>> }

pub struct Frame { pub m: Rc<Method>, pub code: Rc<Code>, pub pc: usize, pub base: usize }

pub struct Vm {
    pub heap: Heap, pub classes: Vec<Class>, by_name: HashMap<Rc<str>, u32>, pub sigs: Vec<Rc<SigInfo>>, sig_ids: HashMap<String, Sig>, pub dexes: Vec<Rc<LoadedDex>>, dex_classes: HashMap<String, (usize, usize)>,
    pub statics: Vec<u64>, pub reg: Rc<Registry>, pub interned: HashMap<Rc<[u16]>, Ref>, inst_cache: HashMap<(u32, u32), bool, Fast>,
    /// The current thread, and what there is to know of the others: see threads.rs.
    pub th: Thread, pub ts: Threads, pub budget: i64, pub native_depth: u32, pub nested: u32,
    /// The way back from the stack of the current thread; null for the main thread, which has none of its own.
    pub way: *const Way, /** Counts what the main thread has called in the app and what the others have done: afterwards a waiting thread may be able to go on. */ pub work: u64,
    pub pins: Vec<Ref>, pub globals: HashMap<String, Ref>, pub verbose: bool, pub reported: std::collections::HashSet<String>, pub t0: Instant, pub ui: Ui, pub rng: u64, pub steps: u64, /** Names being looked up. */ pub names: crate::net::Names,
    /// Where the classes that Azzroid has as natives are described (see `described`), the classes made for Proxy and for annotations by what they implement, and objects to keep for ever.
    facts: Option<HashMap<String, (usize, usize)>>, pub made: HashMap<Vec<u32>, u32>, pub kept: Vec<Ref>, /** The types of the fields of some classes, for sun.misc.Unsafe. */ pub slots: HashMap<u32, Rc<[u8]>, Fast>,
}

/// Arrays have at most 255 dimensions.
const TOO_DEEP: &str = match std::str::from_utf8(&[b'['; 256]) { Ok(s) => s, Err(_) => "" };

/// The name of a type as an app may use it. What Azzroid keeps for itself has none in the app's world, nor have arrays of it.
pub fn apart(n: String) -> String { let at = n.len() - n.trim_start_matches('[').len(); if n[at..].starts_with("Lazz/") { format!("{}Lapp/{}", &n[..at], &n[at + 1..]) } else { n } }

impl Vm {
    pub fn start(ui: Ui) -> Vm {
        let mut vm = Vm {
            heap: Heap::new(), classes: vec![], by_name: HashMap::new(), sigs: vec![], sig_ids: HashMap::new(), dexes: vec![], dex_classes: HashMap::new(), statics: vec![0], reg: Rc::new(crate::rt::registry()), interned: HashMap::new(),
            inst_cache: HashMap::default(), th: Thread::default(), ts: Threads::default(), budget: SLICE, native_depth: 0, nested: 0, way: std::ptr::null(), work: 0, pins: vec![], globals: HashMap::new(), verbose: false,
            reported: Default::default(), t0: Instant::now(), ui, rng: std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(1, |d| d.as_nanos() as u64) | 1, steps: 0, names: Default::default(), facts: None, made: HashMap::new(), kept: vec![], slots: HashMap::default(),
        };
        // Class number 0 means "none".
        vm.classes.push(Class { name: "".into(), sup: 0, ifaces: vec![], flags: 0, init: Init::Done, dex: None, native: None, methods: HashMap::default(), order: vec![], vt: HashMap::default(), slots: 0, ifield: HashMap::new(), sfield: HashMap::new(), elem: 0, stub: false, object: 0, more: 0 });
        vm
    }

    pub fn load_dex(&mut self, data: Vec<u8>) -> Result<(), String> {
        let dex = Dex::parse(data).ok_or(crate::zip::BROKEN)?;
        let at = self.dexes.len();
        for (i, c) in dex.classes.iter().enumerate() { self.dex_classes.entry(dex.type_name(c.ty)).or_insert((at, i)); }
        self.push_dex(dex);
        Ok(())
    }
    fn push_dex(&mut self, dex: Dex) {
        let cells = |n: usize| (0..n).map(|_| Cell::new(0)).collect::<Vec<_>>();
        self.dexes.push(Rc::new(LoadedDex { types: cells(dex.type_count()), strings: cells(dex.string_count()), ifields: cells(dex.fields.len()), sfields: cells(dex.fields.len()), methods: (0..dex.methods.len()).map(|_| RefCell::new(None)).collect(), dex }));
    }
    /// The DEX file and the class in it that say what members a class has. For natives that is a list made from Android's
    /// own classes, unpacked when it is first needed, or else what the app brings along under the same name.
    pub fn described(&mut self, c: u32) -> Option<(usize, usize)> {
        let k = &self.classes[c as usize];
        if k.native.is_none() { return k.dex }
        let name = k.name.clone();
        if self.facts.is_none() {
            // A gzip file: ten bytes, then the packed data.
            let d = miniz_oxide::inflate::decompress_to_vec(&include_bytes!("../assets/facts.gz")[10..]).unwrap_or_default();
            let (at, dex) = (self.dexes.len(), Dex::parse(d));
            self.facts = Some(dex.iter().flat_map(|d| d.classes.iter().enumerate().map(|(i, c)| (d.type_name(c.ty), (at, i)))).collect());
            if let Some(d) = dex { self.push_dex(d) }
        }
        self.facts.as_ref()?.get(&*name).or_else(|| self.dex_classes.get(&*name)).copied()
    }

    /// Say once that the app wanted something Azzroid does not have.
    pub fn report(&mut self, what: String) { if self.reported.insert(what.clone()) && self.verbose { eprintln!("azzroid: not supported: {what}") } }

    // ---- signatures ----------------------------------------------------------------------

    pub fn sig(&mut self, name: &str, params: &[impl AsRef<str>], ret: &str) -> Sig {
        let mut k = format!("{name}(");
        for p in params { k.push_str(p.as_ref()) }
        k.push(')');
        let n = k.len();
        k.push_str(ret);
        if let Some(s) = self.sig_ids.get(&k) { return *s }
        let id = self.sigs.len() as Sig;
        self.sigs.push(Rc::new(SigInfo { name: name.into(), params: params.iter().map(|p| p.as_ref().into()).collect(), ret: ret.into(), key: k[..n].into() }));
        self.sig_ids.insert(k, id);
        id
    }
    /// From text such as "onCreate(Landroid/os/Bundle;)V".
    pub fn parse_sig(&mut self, s: &str) -> Sig {
        if let Some(s) = self.sig_ids.get(s) { return *s }
        let (name, rest) = s.split_once('(').unwrap_or((s, ")V"));
        let (ps, ret) = rest.split_once(')').unwrap_or(("", "V"));
        let ps = split_types(ps);
        self.sig(name, &ps, ret)
    }

    // ---- classes -------------------------------------------------------------------------

    fn blank(&self, name: &str) -> Class { Class { name: name.into(), sup: 0, ifaces: vec![], flags: 1, init: Init::Done, dex: None, native: None, methods: HashMap::default(), order: vec![], vt: HashMap::default(), slots: 0, ifield: HashMap::new(), sfield: HashMap::new(), elem: 0, stub: false, object: 0, more: 0 } }

    /// Find a class by its descriptor ("Ljava/lang/String;", "[I", "I"), loading it if needed.
    pub fn class(&mut self, d: &str) -> u32 {
        if let Some(c) = self.by_name.get(d) { return *c }
        let mut c = self.blank(d);
        let reg = self.reg.clone();
        if let Some(e) = d.strip_prefix('[').filter(|_| !d.starts_with(TOO_DEEP)) {
            c.elem = self.class(e);
            c.sup = self.class("Ljava/lang/Object;");
            c.ifaces = vec![self.class("Ljava/lang/Cloneable;"), self.class("Ljava/io/Serializable;")];
        } else if !d.starts_with('L') {
            // A primitive type.
        } else {
            let name = d[1..].trim_end_matches(';');
            if let Some((k, def)) = reg.map.get_key_value(name) {
                c.native = Some(k);
                c.flags = if def.interface { 0x201 } else { 1 };
                if !def.sup.is_empty() { c.sup = self.class(&format!("L{};", def.sup)); self.inherit(&mut c) }
                c.ifaces = def.ifaces.iter().map(|i| self.class(&format!("L{i};"))).collect();
                for f in &def.fields { c.ifield.insert((*f).into(), (c.slots as u32, "".into())); c.slots += 1 }
                let more = format!("Lazz/more/{name};");
                if self.dex_classes.contains_key(&more) { c.more = self.class(&more); c.init = Init::No }
            } else if let Some((di, ci)) = self.dex_classes.get(d).copied() {
                return self.load(di, ci, c);
            } else {
                c.stub = true;
                c.sup = self.class("Ljava/lang/Object;");
                self.report(format!("class {}", name.replace('/', ".")));
            }
        }
        self.add_class(c)
    }
    pub fn add_class(&mut self, c: Class) -> u32 { let id = self.classes.len() as u32; self.by_name.insert(c.name.clone(), id); self.classes.push(c); id }
    /// Does somebody have the class, or for an array the class of its elements?
    pub fn known(&self, d: &str) -> bool {
        let e = d.trim_start_matches('[');
        if let Some(c) = self.by_name.get(e).filter(|_| e != "V") { return !self.classes[*c as usize].stub }
        match e.strip_prefix('L').and_then(|n| n.strip_suffix(';')) { Some(n) => self.reg.map.contains_key(n) || self.dex_classes.contains_key(e), None => matches!(e, "Z" | "B" | "C" | "S" | "I" | "J" | "F" | "D") }
    }
    /// A class that the machine makes by itself, below `sup` and not yet known to anybody.
    pub fn new_class(&mut self, name: &str, sup: &str) -> Class { let mut c = self.blank(name); c.sup = self.class(sup); self.inherit(&mut c); c }
    fn inherit(&self, c: &mut Class) { let s = &self.classes[c.sup as usize]; c.slots = s.slots; c.ifield = s.ifield.clone() }

    fn load(&mut self, di: usize, ci: usize, mut c: Class) -> u32 {
        let ld = self.dexes[di].clone();
        let def = ld.dex.classes[ci].clone();
        c.dex = Some((di, ci));
        c.flags = def.flags;
        c.init = Init::No;
        // Claim the number first: a damaged app could have a class that is its own ancestor.
        let id = self.add_class(self.blank(&c.name));
        if let Some(s) = def.sup { c.sup = self.class(&ld.dex.type_name(s)) }
        self.inherit(&mut c);
        c.ifaces = def.ifaces.iter().map(|t| self.class(&ld.dex.type_name(*t as u32))).collect();
        // What is only claimed yet stands below this class, not above it.
        let ready = |i: &u32| { let k = &self.classes[*i as usize]; k.dex.is_some() || k.native.is_some() || k.stub };
        c.ifaces.retain(ready);
        if !ready(&c.sup) { c.sup = 0 }
        let field = |i: u32| ld.dex.fields.get(i as usize).map(|f| (Rc::<str>::from(ld.dex.string(f.2)), Rc::<str>::from(ld.dex.type_name(f.1 as u32)))).unwrap_or_else(|| ("".into(), "I".into()));
        // What a method or a field is called takes room as well.
        let room = |n: usize| ld.dex.spend(n);
        let data = ld.dex.class_data(&def, Some(di));
        if data.is_none() { self.report(format!("class {}: damaged", c.name)) }
        if let Some(data) = data {
            for f in &data.sfields { let (n, t) = field(f.index); if !room(n.len() + t.len()) { break } c.sfield.insert(n, (self.statics.len() as u32, t)); self.statics.push(0) }
            for f in &data.ifields { let (n, t) = field(f.index); if !room(n.len() + t.len()) { break } c.ifield.insert(n, (c.slots as u32, t)); c.slots += 1 }
            for m in data.methods {
                let Some(md) = ld.dex.methods.get(m.index as usize) else { continue };
                let (ps, ret) = ld.dex.proto(md.1 as u32);
                let name = ld.dex.string(md.2);
                if !room(name.len() + ret.len() + ps.iter().map(|p| p.len()).sum::<usize>()) { break }
                let sig = self.sig(&name, &ps, &ret);
                let body = match m.code { Some(k) => Body::Dex(k), None => Body::Abstract };
                // The native methods of the Java library are in the tables of `Registry::natives`.
                let body = if di == 0 && m.flags & 0x100 != 0 { self.reg.native(&c.name, &self.sigs[sig as usize]).map_or(Body::Missing, Body::Native) } else { body };
                let m = Rc::new(Method { class: id, sig, info: self.sigs[sig as usize].clone(), flags: m.flags, body, index: m.index });
                c.methods.insert(sig, m.clone());
                c.order.push(m);
            }
        }
        self.classes[id as usize] = c;
        id
    }

    /// Everybody may use the class.
    pub fn ready(&self, c: u32) -> bool { self.classes[c as usize].init == Init::Done }
    /// An object of a class in Rust may be there before anything has started what the library adds to its class in Java.
    #[inline] pub fn start_more(&mut self, c: u32) -> Result<(), Stop> { let k = &self.classes[c as usize]; if k.more != 0 && k.init != Init::Done { self.init_class(c) } else { Ok(()) } }
    /// Run a class's static initialiser, once. For natives: when another thread is at it, they wait here.
    pub fn init_class(&mut self, c: u32) -> Result<(), Stop> {
        if self.ready(c) { return Ok(()) }
        loop { match self.init_or_block(c) { Err(Stop::Block) => self.wait_a_little(), r => return r } }
    }
    /// The same for the instruction loop, which comes back when the thread can go on.
    pub fn init_or_block(&mut self, c: u32) -> Result<(), Stop> {
        match self.classes[c as usize].init {
            Init::Done => return Ok(()),
            Init::Running(t) if t == self.th.id => return Ok(()),
            // Nobody else may use the class before it is ready.
            Init::Running(_) => { self.hear(c as u64 | CLASS, None)?; return self.init_or_block(c) }
            Init::Failed => { let m = format!("Could not initialize class {}", self.java_name(c)); return Err(self.throw("java/lang/NoClassDefFoundError", &m)) }
            Init::No => {}
        }
        self.classes[c as usize].init = Init::Running(self.th.id);
        let done = self.run_initialiser(c);
        self.classes[c as usize].init = if done.is_ok() { Init::Done } else { Init::Failed };
        self.tell(c as u64 | CLASS, true);
        let Err(Stop::Throw(e)) = done else { return Ok(()) };
        if self.is(e, "java/lang/Error") { return Err(Stop::Throw(e)) }
        let w = self.new("java/lang/ExceptionInInitializerError", Data::None);
        self.set(w, "cause", e as u64);
        self.fill_trace(w);
        Err(Stop::Throw(w))
    }
    fn run_initialiser(&mut self, c: u32) -> Result<(), Stop> {
        let sup = self.classes[c as usize].sup;
        self.init_class(sup)?;
        let more = self.classes[c as usize].more;
        if more != 0 { self.init_class(more)? }
        let Some((di, ci)) = self.classes[c as usize].dex else { return Ok(()) };
        let ld = self.dexes[di].clone();
        let def = &ld.dex.classes[ci];
        if let Some(data) = ld.dex.class_data(def, None) {
            for (f, v) in data.sfields.iter().zip(ld.dex.statics(def)) {
                let name = ld.dex.string(ld.dex.fields[f.index as usize].2);
                let v = match v { Const::Bits(b) => b, Const::Str(s) => self.literal(di, s) as u64, Const::Type(t) => { let c = self.dex_type(di, t); self.class_object(c) as u64 } _ => 0 };
                let slot = self.classes[c as usize].sfield[&*name].0;
                self.statics[slot as usize] = v;
            }
        }
        let sig = self.parse_sig("<clinit>()V");
        if let Some(m) = self.classes[c as usize].methods.get(&sig).cloned() { self.invoke(&m, &[])?; }
        Ok(())
    }

    pub fn dex_type(&mut self, di: usize, t: u32) -> u32 {
        let ld = self.dexes[di].clone();
        let Some(cell) = ld.types.get(t as usize) else { return 0 };
        if cell.get() == 0 {
            let n = ld.dex.type_name(t);
            cell.set(self.class(&if di > 0 { apart(n) } else { n }))
        }
        cell.get()
    }
    pub fn literal(&mut self, di: usize, s: u32) -> Ref {
        let ld = self.dexes[di].clone();
        let Some(cell) = ld.strings.get(s as usize) else { return 0 };
        if cell.get() == 0 { cell.set(self.intern(ld.dex.string16(s).into())) }
        cell.get()
    }
    pub fn intern(&mut self, s: Rc<[u16]>) -> Ref {
        if let Some(r) = self.interned.get(&s) { return *r }
        let r = self.str16(s.clone());
        self.interned.insert(s, r);
        r
    }
    pub fn class_object(&mut self, c: u32) -> Ref {
        if self.classes[c as usize].object == 0 { let r = self.new("java/lang/Class", Data::Class(c)); self.classes[c as usize].object = r }
        self.classes[c as usize].object
    }
    /// "com.example.Thing" for a class number.
    pub fn java_name(&self, c: u32) -> String {
        let n = &self.classes[c as usize].name;
        match &**n { "I" => "int".into(), "J" => "long".into(), "Z" => "boolean".into(), "F" => "float".into(), "D" => "double".into(), "B" => "byte".into(), "C" => "char".into(), "S" => "short".into(), "V" => "void".into(),
            n if n.starts_with('[') => n.replace('/', "."), n => n.get(1..).unwrap_or("").trim_end_matches(';').replace('/', ".") }
    }
    /// The nearest class that Azzroid itself provides: "android/widget/TextView" for an app's own text view.
    pub fn native_base(&self, mut c: u32) -> &'static str { while c != 0 { if let Some(n) = self.classes[c as usize].native { return n } c = self.classes[c as usize].sup } "" }

    pub fn is_sub(&mut self, c: u32, of: u32) -> bool {
        if c == of { return true }
        if c == 0 || of == 0 { return false }
        if let Some(b) = self.inst_cache.get(&(c, of)) { return *b }
        let k = &self.classes[c as usize];
        let (sup, ifs, elem, oe, thing) = (k.sup, k.ifaces.clone(), k.elem, self.classes[of as usize].elem, k.name.len() > 1);
        let b = self.is_sub(sup, of) || ifs.iter().any(|i| self.is_sub(*i, of)) || thing && &*self.classes[of as usize].name == "Ljava/lang/Object;" || (elem != 0 && oe != 0 && self.is_sub(elem, oe));
        self.inst_cache.insert((c, of), b);
        b
    }
    pub fn is(&mut self, r: Ref, name: &str) -> bool { if r == 0 { return false } let of = self.class(&format!("L{name};")); let c = self.heap.objs[r as usize].class; self.is_sub(c, of) }
    pub fn class_of(&self, r: Ref) -> u32 { self.heap.objs[r as usize].class }
    pub fn class_name(&self, r: Ref) -> String { self.java_name(self.class_of(r)) }

    // ---- finding methods and fields ------------------------------------------------------

    fn own(&self, c: u32, sig: Sig) -> Option<Rc<Method>> {
        let k = &self.classes[c as usize];
        if let Some(m) = k.methods.get(&sig) { return Some(m.clone()) }
        let info = &self.sigs[sig as usize];
        let (body, flags) = match self.reg.map.get(k.native?)?.find(info) { Some(f) => (Body::Native(f), 0), None => self.more(k, info)? };
        Some(Rc::new(Method { class: c, sig, info: info.clone(), flags, body, index: u32::MAX }))
    }
    /// What the library adds in Java to a class in Rust: `azz.more.java.util.UUID` has static methods for it, with the
    /// object first where there is one.
    fn more(&self, k: &Class, info: &SigInfo) -> Option<(Body, u32)> {
        if k.more == 0 { return None }
        let find = |key: String| self.classes[k.more as usize].methods.get(self.sig_ids.get(&key)?);
        // A constructor is called "init" there, because it gets the new object too.
        let name = if &*info.name == "<init>" { "init" } else { &info.name };
        let (m, flags) = find(format!("{}{}", info.key, info.ret)).filter(|_| name == &*info.name).map(|m| (m, 8)).or_else(|| find(format!("{name}({}{}{}", k.name, &info.key[info.name.len() + 1..], info.ret)).map(|m| (m, 0)))?;
        match &m.body { Body::Dex(c) => Some((Body::Dex(c.clone()), flags)), _ => None }
    }
    fn in_interfaces(&self, c: u32, sig: Sig, best: &mut Option<Rc<Method>>) {
        for i in &self.classes[c as usize].ifaces {
            if let Some(m) = self.own(*i, sig) { if !matches!(m.body, Body::Abstract) { *best = Some(m); return } }
            self.in_interfaces(*i, sig, best);
            if best.is_some() { return }
        }
    }
    /// The method that runs when `sig` is called on an object of class `c`.
    pub fn find(&mut self, c: u32, sig: Sig) -> Rc<Method> {
        if let Some(m) = self.classes[c as usize].vt.get(&sig) { return m.clone() }
        if self.classes[c as usize].flags & PROXY != 0 { if let Some(m) = crate::rt::reflect::proxy_method(self, c, sig) { self.classes[c as usize].vt.insert(sig, m.clone()); return m } }
        let (mut k, mut hit) = (c, None);
        while k != 0 {
            if let Some(m) = self.own(k, sig) { let done = !matches!(m.body, Body::Abstract); if done || hit.is_none() { hit = Some(m) } if done { break } }
            k = self.classes[k as usize].sup;
        }
        if hit.as_ref().is_none_or(|m| matches!(m.body, Body::Abstract)) {
            let mut k = c;
            while k != 0 { let mut b = None; self.in_interfaces(k, sig, &mut b); if b.is_some() { hit = b; break } k = self.classes[k as usize].sup }
        }
        if hit.is_none() && self.classes[c as usize].flags & 0x200 != 0 { let o = self.class("Ljava/lang/Object;"); hit = self.own(o, sig) }
        let m = hit.unwrap_or_else(|| Rc::new(Method { class: c, sig, info: self.sigs[sig as usize].clone(), flags: 0, body: Body::Missing, index: u32::MAX }));
        self.classes[c as usize].vt.insert(sig, m.clone());
        m
    }
    /// Is the class part of Azzroid, in Rust or in Java, and not the app's own?
    pub fn built_in(&self, c: u32) -> bool { let k = &self.classes[c as usize]; k.flags & PROXY == 0 && k.dex.is_none_or(|d| d.0 == 0) }
    /// Does the app itself provide this method for the object's class?
    pub fn overrides(&mut self, r: Ref, sig: &str) -> Option<Rc<Method>> {
        let c = self.class_of(r);
        if self.built_in(c) { return None }
        let s = self.parse_sig(sig);
        let m = self.find(c, s);
        (matches!(m.body, Body::Dex(_) | Body::Proxy(_)) && !self.built_in(m.class)).then_some(m)
    }

    pub fn method_ref(&mut self, di: usize, i: usize) -> Rc<MethodRef> {
        let ld = self.dexes[di].clone();
        if let Some(m) = ld.methods[i].borrow().as_ref() { return m.clone() }
        let (c, p, n) = ld.dex.methods[i];
        let (ps, ret) = ld.dex.proto(p as u32);
        let sig = self.sig(&ld.dex.string(n), &ps, &ret);
        let r = Rc::new(MethodRef { class: self.dex_type(di, c as u32), sig, wide: ps.iter().map(|p| p == "J" || p == "D").collect(), direct: RefCell::new(None), seen: Cell::new(0), seen_m: RefCell::new(None) });
        *ld.methods[i].borrow_mut() = Some(r.clone());
        r
    }

    /// Does something above the class name the method without having it? Interfaces in Rust do not say what they want, so they always do.
    fn wanted(&self, c: u32, sig: Sig) -> bool {
        let k = &self.classes[c as usize];
        if k.dex.is_none() { return k.flags & 0x200 != 0 }
        k.methods.get(&sig).is_some_and(|m| matches!(m.body, Body::Abstract)) || k.ifaces.iter().any(|i| self.wanted(*i, sig)) || k.sup != 0 && self.wanted(k.sup, sig)
    }
    /// What the app's code names that neither the app nor Azzroid has.
    pub fn missing(&mut self, of: std::ops::Range<usize>) -> Vec<String> {
        let mut out = std::collections::BTreeSet::new();
        for di in of {
            let ld = self.dexes[di].clone();
            for i in 0..ld.dex.methods.len() {
                let m = self.method_ref(di, i);
                let k = &self.classes[m.class as usize];
                if k.elem != 0 || k.dex.is_some_and(|d| d.0 > 0) && !self.native_base(m.class).starts_with("android") { continue }
                if k.stub { out.insert(format!("class {}", self.java_name(m.class))); continue }
                let abstract_ = k.flags & 0x600 != 0 && self.wanted(m.class, m.sig);
                let f = self.find(m.class, m.sig);
                if matches!(f.body, Body::Missing) && !abstract_ { out.insert(format!("{}.{}{}", self.java_name(m.class), f.info.key, f.info.ret)); }
            }
            for i in 0..ld.dex.fields.len() {
                let (c, _, n) = ld.dex.fields[i];
                let (c, n) = (self.dex_type(di, c as u32), ld.dex.string(n));
                let k = &self.classes[c as usize];
                if k.stub || k.dex.is_some_and(|d| d.0 > 0) || k.ifield.contains_key(&*n) || !matches!(self.look_static(c, &n), Ok(None)) { continue }
                out.insert(format!("field {}.{n}", self.java_name(c)));
            }
        }
        out.into_iter().collect()
    }

    pub fn instance_slot(&mut self, di: usize, i: usize) -> Result<usize, Stop> {
        let ld = self.dexes[di].clone();
        let v = ld.ifields[i].get();
        if v != 0 { return Ok(v as usize - 1) }
        let (c, _, n) = ld.dex.fields[i];
        let (c, n) = (self.dex_type(di, c as u32), ld.dex.string(n));
        match self.classes[c as usize].ifield.get(&*n) {
            Some(s) => { let s = s.0; ld.ifields[i].set(s + 1); Ok(s as usize) }
            None => { let m = format!("{}.{n}", self.java_name(c)); self.report(format!("field {m}")); Err(self.throw("java/lang/NoSuchFieldError", &m)) }
        }
    }
    pub fn static_slot(&mut self, di: usize, i: usize) -> Result<usize, Stop> {
        let ld = self.dexes[di].clone();
        let v = ld.sfields[i].get();
        if v != 0 { return Ok(v as usize) }
        let (c, _, n) = ld.dex.fields[i];
        let (c, n) = (self.dex_type(di, c as u32), ld.dex.string(n));
        let (owner, s) = self.find_static(c, &n)?;
        self.init_or_block(owner)?;
        // Until the class is ready, others have to ask.
        if self.ready(owner) { ld.sfields[i].set(s as u32) }
        Ok(s)
    }
    pub fn find_static(&mut self, c: u32, n: &str) -> Result<(u32, usize), Stop> {
        if let Some(s) = self.look_static(c, n)? { return Ok(s) }
        let m = format!("static field {}.{n}", self.java_name(c));
        self.report(m);
        Ok((c, self.add_static(c, n, 0)))
    }
    fn look_static(&mut self, c: u32, n: &str) -> Result<Option<(u32, usize)>, Stop> {
        let mut todo = vec![c];
        while let Some(k) = todo.pop() {
            if k == 0 { continue }
            if let Some(s) = self.classes[k as usize].sfield.get(n) { return Ok(Some((k, s.0 as usize))) }
            if let Some(name) = self.classes[k as usize].native {
                if let Some(v) = crate::rt::static_value(self, name, n)? { return Ok(Some((k, self.add_static(k, n, v)))) }
                let more = self.classes[k as usize].more;
                if let Some(s) = self.classes[more as usize].sfield.get(n) { return Ok(Some((more, s.0 as usize))) }
            }
            todo.extend(self.classes[k as usize].ifaces.iter().rev());
            todo.push(self.classes[k as usize].sup);
        }
        Ok(None)
    }
    pub fn add_static(&mut self, c: u32, n: &str, v: u64) -> usize { let s = self.statics.len(); self.statics.push(v); self.classes[c as usize].sfield.insert(n.into(), (s as u32, "".into())); s }
    pub fn get_static(&mut self, class: &str, n: &str) -> R { let c = self.class(class); self.init_class(c)?; let (o, s) = self.find_static(c, n)?; self.init_class(o)?; Ok(self.statics[s]) }

    // ---- objects -------------------------------------------------------------------------

    pub fn new(&mut self, class: &str, d: Data) -> Ref { let c = self.class(&format!("L{class};")); self.new_of(c, d) }
    pub fn new_of(&mut self, c: u32, d: Data) -> Ref { let n = self.classes[c as usize].slots; self.heap.alloc(c, n, d) }
    /// Make an object and run its constructor.
    pub fn construct(&mut self, c: u32, sig: &str, args: &[u64]) -> Result<Ref, Stop> {
        self.init_class(c)?;
        let r = self.new_of(c, Data::None);
        self.pins.push(r);
        let s = self.parse_sig(sig);
        let m = self.find(c, s);
        let mut a = vec![r as u64];
        a.extend(args);
        let done = self.invoke(&m, &a);
        self.pins.pop();
        done.map(|_| r)
    }
    pub fn array(&mut self, class: &str, v: Vec<Ref>) -> Ref { let c = self.class(class); self.new_of(c, Data::Refs(v)) }
    pub fn str16(&mut self, s: Rc<[u16]>) -> Ref { self.new("java/lang/String", Data::Str(s)) }
    pub fn str(&mut self, s: &str) -> Ref { self.str16(s.encode_utf16().collect()) }
    pub fn d(&self, r: Ref) -> &Data { &self.heap.objs[r as usize].d }
    pub fn dm(&mut self, r: Ref) -> &mut Data { &mut self.heap.objs[r as usize].d }
    /// A field of an object, by name; for classes that Azzroid defines.
    /// Where an object keeps a field. An app's class may have a field with the name of a built-in one above it: built-in code means its own.
    pub fn slot(&self, r: Ref, n: &str) -> usize {
        let own = self.class_of(r) as usize;
        let mut c = own;
        while !self.built_in(c as u32) { c = self.classes[c].sup as usize }
        self.classes[c].ifield.get(n).or_else(|| if c == own { None } else { self.classes[own].ifield.get(n) }).map_or(usize::MAX, |s| s.0 as usize)
    }
    pub fn get(&self, r: Ref, n: &str) -> u64 { let s = self.slot(r, n); self.heap.objs[r as usize].f.get(s).copied().unwrap_or(0) }
    pub fn set(&mut self, r: Ref, n: &str, v: u64) { let s = self.slot(r, n); if let Some(f) = self.heap.objs[r as usize].f.get_mut(s) { *f = v } }
    /// The text of a String, StringBuilder or null.
    pub fn text16(&self, r: Ref) -> Rc<[u16]> { match self.d(r) { Data::Str(s) => s.clone(), Data::Buf(b) => b[..].into(), _ if r == 0 => "null".encode_utf16().collect(), _ => Rc::new([]) } }
    pub fn s(&self, r: Ref) -> String { String::from_utf16_lossy(&self.text16(r)) }
    pub fn opt(&self, r: Ref) -> Option<String> { (r != 0).then(|| self.s(r)) }

    pub fn throw(&mut self, class: &str, msg: &str) -> Stop {
        let r = self.new(class, Data::None);
        let m = if msg.is_empty() { 0 } else { self.str(msg) };
        self.set(r, "message", m as u64);
        self.fill_trace(r);
        Stop::Throw(r)
    }
    /// Remember where an exception was made: class and method of the calls, without those that only make the exception.
    pub fn fill_trace(&mut self, r: Ref) {
        let c = self.class_of(r);
        let mut v = vec![];
        for i in (0..self.th.frames.len()).rev().take(1024) {
            let f = &self.th.frames[i];
            let (k, n) = (f.m.class, f.m.info.name.clone());
            if v.is_empty() && matches!(&*n, "<init>" | "fillInStackTrace") && self.is_sub(c, k) { continue }
            v.push((k, n));
        }
        *self.dm(r) = Data::Any(Box::new(v));
    }
    pub fn trace(&self, r: Ref) -> Vec<(u32, Rc<str>)> { match self.d(r) { Data::Any(t) => t.downcast_ref().cloned().unwrap_or_default(), _ => vec![] } }
    pub fn npe(&mut self, what: &str) -> Stop { self.throw("java/lang/NullPointerException", what) }

    // ---- calls ---------------------------------------------------------------------------

    /// Call a method and wait for its result. `args` has one entry per argument, the object first.
    pub fn invoke(&mut self, m: &Rc<Method>, args: &[u64]) -> R {
        match &m.body {
            Body::Dex(code) => {
                if self.nested > 180 || self.th.frames.len() > 4000 { return Err(self.throw("java/lang/StackOverflowError", "")) }
                self.start_more(m.class)?;
                let depth = self.th.frames.len();
                self.enter(m, code, args);
                self.nested += 1;
                if self.way.is_null() { self.work += 1 }
                let r = self.run(depth, true);
                self.nested -= 1;
                r
            }
            Body::Proxy(_) => { let (to, a) = crate::rt::reflect::proxy_call(self, m, args)?; self.invoke(&to, &a) }
            _ => loop {
                match self.call_native(m, args) { Err(Stop::Block) => self.wait_a_little(), r => return r }
            },
        }
    }

    /// A new frame for a method, on top of the thread's others.
    pub fn enter(&mut self, m: &Rc<Method>, code: &Rc<Code>, args: &[u64]) {
        let base = self.th.regs.len();
        self.th.regs.resize(base + code.regs, 0);
        let mut at = base + code.regs - code.ins.min(code.regs);
        let first = if m.is_static() { 0 } else { 1 };
        for (i, a) in args.iter().enumerate() {
            if at < self.th.regs.len() { self.th.regs[at] = *a }
            at += if i >= first && matches!(m.p(i - first), "J" | "D") { 2 } else { 1 };
        }
        self.th.frames.push(Frame { m: m.clone(), code: code.clone(), pc: 0, base });
    }

    pub fn call_native(&mut self, m: &Rc<Method>, args: &[u64]) -> R {
        match &m.body {
            Body::Native(f) => {
                self.native_depth += 1;
                let r = f(self, args, m);
                self.native_depth -= 1;
                // Whatever it waited for, it does no longer.
                if !matches!(r, Err(Stop::Block)) && (self.th.blocked || self.th.wake.is_some()) { self.unblock() }
                r
            }
            Body::Dex(_) | Body::Proxy(_) => self.invoke(m, args),
            Body::Abstract | Body::Missing => {
                let name = format!("{}.{}{}", self.java_name(m.class), m.info.key, m.info.ret);
                let base = self.native_base(m.class);
                if matches!(m.body, Body::Abstract) { return Err(self.throw("java/lang/AbstractMethodError", &name)) }
                self.report(name.clone());
                // The Java library must not give wrong answers quietly. For Android, doing nothing is usually right:
                // most of what is missing only changes how something looks.
                let ours = self.classes[m.class as usize].dex.is_some_and(|d| d.0 == 0) && self.classes[m.class as usize].name.starts_with("Ljava");
                if (ours || base.starts_with("java") && !self.classes[m.class as usize].stub && base != "java/lang/Object" && !base.starts_with("java/lang/Thread")) && &*m.info.name != "<init>" { return Err(self.throw("java/lang/UnsupportedOperationException", &name)) }
                if m.info.ret.starts_with('L') && !m.is_static() && args.first().is_some_and(|a| *a != 0) {
                    let (c, of) = (self.class_of(args[0] as Ref), self.class(&m.info.ret.clone()));
                    // Builders return themselves.
                    if &*m.info.ret != "Ljava/lang/Object;" && self.is_sub(c, of) { return Ok(args[0]) }
                }
                Ok(0)
            }
        }
    }

    /// Call `sig` on an object, whatever its class makes of it.
    pub fn call(&mut self, r: Ref, sig: &str, args: &[u64]) -> R {
        if r == 0 { return Err(self.npe(&format!("{sig} on null"))) }
        let s = self.parse_sig(sig);
        let m = self.find(self.class_of(r), s);
        let mut a = Vec::with_capacity(args.len() + 1);
        a.push(r as u64);
        a.extend(args);
        self.invoke(&m, &a)
    }
    /// Call the app from a native that itself needs no object but `keep`. Garbage can then be collected meanwhile, however long it takes.
    pub fn call_out(&mut self, keep: &[Ref], f: impl FnOnce(&mut Vm) -> R) -> R {
        let n = self.pins.len();
        self.pins.extend(keep);
        self.native_depth -= 1;
        let r = f(self);
        self.native_depth += 1;
        self.pins.truncate(n);
        r
    }
    pub fn call_static(&mut self, class: &str, sig: &str, args: &[u64]) -> R {
        let c = self.class(class);
        self.init_class(c)?;
        let s = self.parse_sig(sig);
        let m = self.find(c, s);
        self.invoke(&m, args)
    }

    /// An exception nobody caught ends the app, as it does on a phone.
    pub fn uncaught(&mut self, e: Ref) {
        let t = crate::rt::describe(self, e);
        eprintln!("azzroid: the app stopped:\n{t}");
        if self.ui.crash.is_none() { self.ui.crash = Some(t) }
    }

    pub fn random(&mut self) -> u64 { self.rng ^= self.rng << 13; self.rng ^= self.rng >> 7; self.rng ^= self.rng << 17; self.rng }
}

/// "ILjava/lang/String;[J" as separate types.
pub fn split_types(s: &str) -> Vec<String> {
    let (b, mut i, mut out) = (s.as_bytes(), 0, vec![]);
    while i < b.len() {
        let a = i;
        while i < b.len() && b[i] == b'[' { i += 1 }
        if i < b.len() && b[i] == b'L' { while i < b.len() && b[i] != b';' { i += 1 } }
        i += 1;
        out.push(s[a..i.min(b.len())].to_string());
    }
    out
}

#[cfg(test)]
mod tests {
    #[test] fn names_of_its_own() {
        for (n, want) in [("Lazz/Net;", "Lapp/azz/Net;"), ("[[Lazz/Net;", "[[Lapp/azz/Net;"), ("Lazzura/A;", "Lazzura/A;"), ("[I", "[I"), ("La/zz/B;", "La/zz/B;")] { assert_eq!(super::apart(n.into()), want) }
    }
}
