//! What classes say about themselves: java.lang.Class, java.lang.reflect and annotations. It is read from the DEX files when
//! somebody asks. The shapes that need little of that (generic types, Proxy, Modifier ...) are Java: library/src.
use super::lang::cls;
use super::*;
use crate::dex::{Const, Note, Of};
use crate::interp::{array_len, load, store};

type Res<T> = Result<T, Stop>;

/// What a java.lang.reflect.Field stands for.
struct Fld { class: u32, index: u32, name: Rc<str>, ty: Rc<str>, flags: u32 }

const STATIC: u32 = 8;
const FINAL: u32 = 0x10;
const INTERFACE: u32 = 0x200;
const ABSTRACT: u32 = 0x400;
const SYNTHETIC: u32 = 0x1000;
const ENUM: u32 = 0x4000;
/// The mark of a class, method or field that Azzroid has but that is described nowhere.
const UNKNOWN: u32 = u32::MAX;

const CLASS: &str = "Ljava/lang/Class;";
const OBJECT: &str = "Ljava/lang/Object;";
const BAD: &str = "java/lang/IllegalArgumentException";

fn r(v: u64) -> Ref { v as Ref }

// ---- what the DEX file says about something --------------------------------------------------

/// A class, method or field in a DEX file.
#[derive(Clone, Copy)]
struct Place { di: usize, ci: usize, of: Of }

fn place_of(vm: &mut Vm, c: u32, of: Of) -> Option<Place> { let (di, ci) = vm.described(c)?; Some(Place { di, ci, of }) }
/// Of a Class, Method, Constructor or Field object.
fn place(vm: &mut Vm, x: Ref) -> Option<Place> {
    let (c, of) = match vm.d(x) {
        Data::Class(c) => (*c, Of::Class),
        _ => match (method(vm, x), field(vm, x)) { (Some(m), _) => (m.class, Of::Method(m.index)), (_, Some(f)) => (f.class, Of::Field(f.index)), _ => return None },
    };
    place_of(vm, c, of)
}
fn notes(vm: &Vm, p: Place) -> Vec<Note> { let d = &vm.dexes[p.di].dex; d.notes(&d.classes[p.ci], p.of) }
/// One of the annotations that a DEX file has where a class file has attributes, such as "InnerClass".
fn system(vm: &Vm, p: Place, name: &str) -> Option<Note> { let d = &vm.dexes[p.di].dex; let t = format!("Ldalvik/annotation/{name};"); notes(vm, p).into_iter().find(|n| n.seen == 2 && d.type_name(n.ty) == t) }
/// The generic signature, which is stored in pieces. It comes from a class file, where no text is longer than this.
fn signature(vm: &mut Vm, x: Ref) -> Option<String> {
    let p = place(vm, x)?;
    let (n, d) = (system(vm, p, "Signature")?, &vm.dexes[p.di].dex);
    let Const::Array(v) = n.get(d, "value")? else { return None };
    let mut t = String::new();
    for s in v { if let Const::Str(s) = s { t += &d.string(*s) } if t.len() > 65535 { return None } }
    Some(t)
}
/// The classes that such an annotation lists: what a method throws, or the classes inside a class.
fn listed(vm: &mut Vm, p: Option<Place>, name: &str) -> Vec<u32> {
    let Some((p, n)) = p.and_then(|p| Some((p, system(vm, p, name)?))) else { return vec![] };
    let d = &vm.dexes[p.di].dex;
    let ts: Vec<u32> = match n.get(d, "value") { Some(Const::Array(v)) => v.iter().filter_map(|t| if let Const::Type(t) = t { Some(*t) } else { None }).collect(), _ => vec![] };
    ts.into_iter().filter_map(|t| if_known(vm, p.di, t)).collect()
}
/// The class behind a type of a DEX file, if anybody has it.
fn if_known(vm: &mut Vm, di: usize, t: u32) -> Option<u32> { let n = vm.dexes[di].dex.type_name(t); vm.known(&n).then(|| vm.dex_type(di, t)) }

// ---- classes ---------------------------------------------------------------------------------

/// Is it a class that Azzroid or the app has, not one that the machine has made?
fn written(vm: &Vm, c: u32) -> bool { let k = &vm.classes[c as usize]; k.dex.is_some() || k.native.is_some() }
/// How the class is called inside another one, if it has a name there at all, and its flags. None for a class that stands by itself.
fn inner(vm: &mut Vm, c: u32) -> Option<(Option<String>, u32)> {
    if !written(vm, c) { return None }
    let Some(p) = place_of(vm, c, Of::Class) else { return vm.java_name(c).rsplit_once('$').map(|(_, n)| (Some(n.to_string()), 9)) };
    let (n, d) = (system(vm, p, "InnerClass")?, &vm.dexes[p.di].dex);
    let name = match n.get(d, "name") { Some(Const::Str(s)) => Some(d.string(*s)), _ => None };
    Some((name, match n.get(d, "accessFlags") { Some(Const::Bits(b)) => *b as u32, _ => 1 }))
}
/// The method that a local or anonymous class is written in.
fn enclosing_method(vm: &mut Vm, c: u32) -> Option<(u32, Rc<Method>)> {
    let p = place_of(vm, c, Of::Class)?;
    let (n, d) = (system(vm, p, "EnclosingMethod")?, vm.dexes[p.di].clone());
    let Some(Const::Method(i)) = n.get(&d.dex, "value") else { return None };
    let (k, proto, name) = *d.dex.methods.get(*i as usize)?;
    let k = if_known(vm, p.di, k as u32)?;
    let ((ps, ret), name) = (d.dex.proto(proto as u32), d.dex.string(name));
    let sig = vm.sig(&name, &ps, &ret);
    declared(vm, k, k, Some(&name)).into_iter().find(|m| m.sig == sig).map(|m| (k, m))
}
/// The class around a member class.
fn owner(vm: &mut Vm, c: u32) -> u32 {
    if !written(vm, c) { return 0 }
    let Some(p) = place_of(vm, c, Of::Class) else { return match vm.classes[c as usize].name.rsplit_once('$') { Some((o, _)) => { let o = format!("{o};"); if vm.known(&o) { vm.class(&o) } else { 0 } } None => 0 } };
    let Some(n) = system(vm, p, "EnclosingClass") else { return 0 };
    match n.get(&vm.dexes[p.di].dex, "value") { Some(Const::Type(t)) => { let t = *t; if_known(vm, p.di, t).unwrap_or(0) } _ => 0 }
}
fn enclosing(vm: &mut Vm, c: u32) -> u32 { match owner(vm, c) { 0 => enclosing_method(vm, c).map_or(0, |m| m.0), o => o } }
fn anonymous(vm: &mut Vm, c: u32) -> bool { matches!(inner(vm, c), Some((None, _))) }

fn is_array(vm: &Vm, c: u32) -> bool { vm.classes[c as usize].elem != 0 }
fn is_primitive(vm: &Vm, c: u32) -> bool { vm.classes[c as usize].name.len() == 1 }
fn is_interface(vm: &Vm, c: u32) -> bool { vm.classes[c as usize].flags & INTERFACE != 0 }
fn modifiers(vm: &mut Vm, c: u32) -> u32 {
    let k = &vm.classes[c as usize];
    let (elem, flags) = (k.elem, k.flags);
    if elem != 0 { return modifiers(vm, elem) & 7 | FINAL | ABSTRACT }
    if is_primitive(vm, c) { return 1 | FINAL | ABSTRACT }
    let own = match vm.described(c) { Some((di, ci)) => vm.dexes[di].dex.classes[ci].flags, None if flags & INTERFACE != 0 => flags | ABSTRACT, None => flags };
    // 0x20 is an old mark that every class has.
    inner(vm, c).map_or(own, |i| i.1) & 0x7fdf
}
/// The superclass and the interfaces as Java has them. The tables of Azzroid's own classes are simpler in places.
fn supers(vm: &mut Vm, c: u32) -> (u32, Vec<u32>) {
    let k = &vm.classes[c as usize];
    let (native, sup, ifaces) = (k.native.is_some(), if k.flags & INTERFACE != 0 { 0 } else { k.sup }, k.ifaces.clone());
    let Some((di, ci)) = vm.described(c).filter(|_| native) else { return (sup, ifaces) };
    let def = vm.dexes[di].dex.classes[ci].clone();
    let better = def.sup.filter(|_| sup != 0).and_then(|s| if_known(vm, di, s));
    (better.unwrap_or(sup), def.ifaces.iter().filter_map(|i| if_known(vm, di, *i as u32)).collect())
}
/// All interfaces of a class, each once, those that others extend first.
fn interfaces(vm: &mut Vm, c: u32) -> Vec<u32> {
    fn add(vm: &mut Vm, c: u32, all: &mut Vec<u32>, depth: u32) {
        if c == 0 || depth > 200 { return }
        let (sup, own) = supers(vm, c);
        add(vm, sup, all, depth + 1);
        for i in own { if !all.contains(&i) { add(vm, i, all, depth + 1); if !all.contains(&i) { all.push(i) } } }
    }
    let mut v = vec![];
    add(vm, c, &mut v, 0);
    v
}

/// "java.lang.String[]"
fn type_name(vm: &Vm, mut c: u32) -> String {
    let mut dims = String::new();
    while is_array(vm, c) { dims += "[]"; c = vm.classes[c as usize].elem }
    vm.java_name(c) + &dims
}
fn simple_name(vm: &mut Vm, c: u32) -> String {
    let e = vm.classes[c as usize].elem;
    if e != 0 { return simple_name(vm, e) + "[]" }
    match inner(vm, c) { Some((n, _)) => n.unwrap_or_default(), None => { let n = vm.java_name(c); n.rsplit('.').next().unwrap_or("").to_string() } }
}
fn canonical_name(vm: &mut Vm, c: u32, depth: u32) -> Option<String> {
    let e = vm.classes[c as usize].elem;
    if e != 0 { return Some(canonical_name(vm, e, depth)? + "[]") }
    let Some((name, _)) = inner(vm, c) else { return Some(vm.java_name(c)) };
    let o = owner(vm, c);
    // A class in a method has no such name, and one that contains itself does not exist.
    if o == 0 || depth > 50 { return None }
    Some(format!("{}.{}", canonical_name(vm, o, depth + 1)?, name?))
}
/// "java.lang.Class<Thing>", as Android's messages have it.
fn pretty_class(vm: &Vm, c: u32) -> String { format!("java.lang.Class<{}>", type_name(vm, c)) }
fn package(n: &str) -> &str { n.rsplit_once('/').map_or("", |p| p.0) }

fn class_ref(vm: &mut Vm, ty: &str) -> Ref { let c = vm.class(ty); vm.class_object(c) }
/// An array of classes.
fn classes(vm: &mut Vm, v: Vec<u32>) -> R { let v = v.into_iter().map(|c| vm.class_object(c)).collect(); o(vm.array("[Ljava/lang/Class;", v)) }
fn class_or_null(vm: &mut Vm, c: u32) -> R { if c == 0 { NOTHING } else { o(vm.class_object(c)) } }
/// The classes in an array of them.
fn given(vm: &Vm, v: u64) -> Vec<u32> { match vm.d(r(v)) { Data::Refs(v) => v.iter().map(|c| cls(vm, *c as u64)).collect(), _ => vec![] } }

fn by_name(vm: &mut Vm, n: &str) -> Option<u32> {
    let p = n.replace('.', "/");
    let d = apart(if n.starts_with('[') { p } else { format!("L{p};") });
    (!n.contains('/') && vm.known(&d)).then(|| vm.class(&d))
}
fn load_class(vm: &mut Vm, n: Ref) -> Res<u32> {
    if n == 0 { return Err(vm.npe("name == null")) }
    let n = vm.s(n);
    if let Some(c) = by_name(vm, &n) { return Ok(c) }
    vm.report(format!("class {n}, by name"));
    Err(vm.throw("java/lang/ClassNotFoundException", &n))
}
fn loader(vm: &mut Vm) -> Ref { crate::ui::single(vm, "dalvik/system/PathClassLoader") }
/// A file inside the APK.
fn resource(vm: &mut Vm, name: &str) -> R { match vm.ui.zip.read(name) { Some(b) => o(io::input(vm, b)), None => NOTHING } }

// ---- values and objects ----------------------------------------------------------------------

/// The object for a value of a type.
fn object(vm: &mut Vm, ty: &str, v: u64) -> Ref { match ty { "V" => 0, t if t.starts_with(['L', '[']) => r(v), t => vm.boxed(t, v) } }
/// A number as a wider type holds it, or None if the type is not wider.
fn widen(from: &str, to: &str, v: u64) -> Option<u64> {
    if from == to { return Some(v) }
    let at = |t: &str| "BSIJFD".find(t);
    let from = if from == "C" { "I" } else { from };
    if to == "C" || at(from)? >= at(to)? && !(from == "I" && to == "I") { return None }
    let whole = if from == "J" { v as i64 } else { v as i32 as i64 };
    Some(match (from, to) { (_, "S" | "I") => v, (_, "J") => whole as u64, ("F", _) => (gf(v) as f64).to_bits(), (_, "F") => (whole as f32).to_bits() as u64, _ => (whole as f64).to_bits() })
}
/// What a variable of a type holds for an object, or None if it cannot.
fn unbox(vm: &mut Vm, ty: &str, x: Ref) -> Option<u64> {
    if ty.starts_with(['L', '[']) { let c = vm.class(ty); return (x == 0 || vm.classes[c as usize].stub || vm.is_sub(vm.class_of(x), c)).then_some(x as u64) }
    let Data::Boxed(v) = *vm.d(x) else { return None };
    let from = match vm.native_base(vm.class_of(x)) { "java/lang/Boolean" => "Z", "java/lang/Character" => "C", "java/lang/Byte" => "B", "java/lang/Short" => "S", "java/lang/Integer" => "I", "java/lang/Long" => "J", "java/lang/Float" => "F", "java/lang/Double" => "D", _ => return None };
    widen(from, ty, v)
}
fn what(vm: &Vm, x: Ref) -> String { if x == 0 { "null".into() } else { type_name(vm, vm.class_of(x)) } }

/// May the code that is calling now use a member of a class? `x` is the object that stands for it.
fn allowed(vm: &mut Vm, x: Ref, c: u32, flags: u32, this: Ref, name: &str) -> Res<()> {
    if flags & 1 != 0 || vm.get(x, "ok") != 0 { return Ok(()) }
    let me = vm.th.frames.last().map_or(0, |f| f.m.class);
    if me == 0 || me == c || vm.built_in(me) { return Ok(()) }
    let near = package(&vm.classes[me as usize].name) == package(&vm.classes[c as usize].name);
    if flags & 2 == 0 && (near || flags & 4 != 0 && vm.is_sub(me, c) && (this == 0 || vm.is_sub(vm.class_of(this), me))) { return Ok(()) }
    let t = format!("Class {} cannot access {} {name} of class {}", pretty_class(vm, me), access(flags), pretty_class(vm, c));
    Err(vm.throw("java/lang/IllegalAccessException", &t))
}
/// The marks of a member as Android's messages list them, each with a space behind it.
fn access(flags: u32) -> String { [(1, "public "), (2, "private "), (4, "protected "), (STATIC, "static "), (FINAL, "final ")].iter().filter(|f| flags & f.0 != 0).map(|f| f.1).collect() }
/// An instance member needs an object of its class.
fn receiver(vm: &mut Vm, c: u32, this: Ref) -> Res<()> {
    if this == 0 { return Err(vm.npe("null receiver")) }
    if vm.is_sub(vm.class_of(this), c) { return Ok(()) }
    let t = format!("Expected receiver of type {}, but got {}", vm.java_name(c), vm.class_name(this));
    Err(vm.throw(BAD, &t))
}

// ---- fields ----------------------------------------------------------------------------------

fn field(vm: &Vm, x: Ref) -> Option<&Fld> { match vm.d(x) { Data::Any(a) => a.downcast_ref(), _ => None } }
/// The fields that a class declares, those of its objects first. Of Azzroid's own classes only what is there.
fn fields(vm: &mut Vm, c: u32) -> Res<Vec<Fld>> {
    let Some((di, ci)) = vm.described(c) else { return Ok(vec![]) };
    let d = vm.dexes[di].clone();
    let Some(data) = d.dex.class_data(&d.dex.classes[ci], None) else { return Ok(vec![]) };
    let mut v = vec![];
    for f in data.ifields.iter().chain(&data.sfields) {
        let Some((_, t, n)) = d.dex.fields.get(f.index as usize) else { continue };
        let f = Fld { class: c, index: f.index, name: d.dex.string(*n).into(), ty: d.dex.type_name(*t as u32).into(), flags: f.flags & 0xffff };
        let there = vm.classes[c as usize].native.is_none() || if f.flags & STATIC != 0 { static_slot(vm, c, &f.name)?.is_some() } else { vm.classes[c as usize].ifield.contains_key(&f.name) };
        if there { v.push(f) }
    }
    Ok(v)
}
fn declared_field(vm: &mut Vm, c: u32, name: &str) -> Res<Option<Fld>> {
    if let Some(f) = fields(vm, c)?.into_iter().find(|f| *f.name == *name) { return Ok(Some(f)) }
    // Azzroid may have something that is no part of Android's public classes.
    if vm.classes[c as usize].native.is_none() { return Ok(None) }
    let inside = vm.classes[c as usize].ifield.contains_key(name);
    if !inside && (vm.described(c).is_some() || static_slot(vm, c, name)?.is_none()) { return Ok(None) }
    Ok(Some(Fld { class: c, index: UNKNOWN, name: name.into(), ty: OBJECT.into(), flags: if inside { 1 } else { 1 | STATIC } }))
}
/// Where a class keeps the value of a static field.
fn static_slot(vm: &mut Vm, c: u32, name: &str) -> Res<Option<usize>> {
    if let Some(s) = vm.classes[c as usize].sfield.get(name) { return Ok(Some(s.0 as usize)) }
    let Some(native) = vm.classes[c as usize].native else { return Ok(None) };
    let v = match static_value(vm, native, name)? { Some(v) => Some(v), None => constant(vm, c, name) };
    Ok(v.map(|v| vm.add_static(c, name, v)))
}
/// The value of a constant of Android's that Azzroid itself has no use for.
fn constant(vm: &mut Vm, c: u32, name: &str) -> Option<u64> {
    let (di, ci) = vm.described(c)?;
    let d = vm.dexes[di].clone();
    let data = d.dex.class_data(&d.dex.classes[ci], None)?;
    let i = data.sfields.iter().position(|f| d.dex.fields.get(f.index as usize).is_some_and(|f| d.dex.string(f.2) == name))?;
    if data.sfields[i].flags & FINAL == 0 { return None }
    match d.dex.statics(&d.dex.classes[ci]).get(i)? { Const::Bits(b) => Some(*b), Const::Str(s) => Some(vm.literal(di, *s) as u64), _ => None }
}
fn new_field(vm: &mut Vm, f: Fld) -> Ref { vm.new("java/lang/reflect/Field", Data::Any(Box::new(f))) }
fn field_array(vm: &mut Vm, v: Vec<Fld>) -> R { let v = v.into_iter().map(|f| new_field(vm, f)).collect(); o(vm.array("[Ljava/lang/reflect/Field;", v)) }
/// The class, its superclasses and then its interfaces: where a public member can come from.
fn family(vm: &mut Vm, c: u32) -> Vec<u32> {
    let (mut v, mut k) = (vec![], c);
    while k != 0 && v.len() < 1000 { v.push(k); k = supers(vm, k).0 }
    // The more special ones first.
    let is = interfaces(vm, c);
    v.extend(is.into_iter().rev().filter(|i| *i != c));
    v
}
fn get_field(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let c = cls(vm, a[0]);
    if a[1] == 0 { return Err(vm.npe("name == null")) }
    let n = vm.s(r(a[1]));
    if &*m.info.name == "getField" {
        for k in family(vm, c) { if let Some(f) = declared_field(vm, k, &n)?.filter(|f| f.flags & 1 != 0) { return o(new_field(vm, f)) } }
        return Err(vm.throw("java/lang/NoSuchFieldException", &n));
    }
    if let Some(f) = declared_field(vm, c, &n)? { return o(new_field(vm, f)) }
    let t = format!("No field {n} in class {}", vm.classes[c as usize].name);
    Err(vm.throw("java/lang/NoSuchFieldException", &t))
}
fn all_fields(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let c = cls(vm, a[0]);
    let mut v = vec![];
    if &*m.info.name == "getFields" { for k in family(vm, c) { v.extend(fields(vm, k)?.into_iter().filter(|f| f.flags & 1 != 0)) } } else { v = fields(vm, c)? }
    field_array(vm, v)
}
/// The value of a field: in the slot of an object, or of object 0, which are the static ones.
fn spot(vm: &mut Vm, x: Ref, this: Ref, set: bool) -> Res<(usize, usize)> {
    let Some(f) = field(vm, x) else { return Err(vm.npe("field == null")) };
    let (c, name, ty, flags) = (f.class, f.name.clone(), f.ty.clone(), f.flags);
    let fixed = flags & STATIC != 0;
    if !fixed { receiver(vm, c, this)? }
    let pretty = |vm: &mut Vm| { let t = vm.class(&ty); format!("field {} {}.{name}", type_name(vm, t), vm.java_name(c)) };
    if flags & 1 == 0 { let n = pretty(vm); allowed(vm, x, c, flags, if fixed { 0 } else { this }, &n)? }
    if set && flags & FINAL != 0 && vm.get(x, "ok") == 0 {
        let t = format!("Cannot set {} {} of class {}", access(flags), pretty(vm), pretty_class(vm, c));
        return Err(vm.throw("java/lang/IllegalAccessException", &t));
    }
    let slot = if fixed { vm.init_class(c)?; static_slot(vm, c, &name)? } else { vm.classes[c as usize].ifield.get(&name).map(|s| s.0 as usize).filter(|s| *s < vm.heap.objs[this as usize].f.len()) };
    match slot { Some(s) => Ok((if fixed { 0 } else { this as usize }, s)), None => Err(vm.throw("java/lang/NoSuchFieldError", &name)) }
}
fn field_get(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (i, s) = spot(vm, r(a[0]), r(a[1]), false)?;
    let v = if i == 0 { vm.statics[s] } else { vm.heap.objs[i].f[s] };
    let ty = field(vm, r(a[0])).map(|f| f.ty.clone()).unwrap_or_default();
    if &*m.info.name == "get" { return o(object(vm, &ty, v)) }
    match widen(&ty, &m.info.ret, v) { Some(v) => Ok(v), None => { let t = type_text(vm, &ty); let to = type_text(vm, &m.info.ret); Err(vm.throw(BAD, &format!("a field of type {t} cannot be read as {to}"))) } }
}
fn field_set(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (i, s) = spot(vm, r(a[0]), r(a[1]), true)?;
    let (ty, name, c) = field(vm, r(a[0])).map(|f| (f.ty.clone(), f.name.clone(), f.class)).unwrap_or_default();
    let v = if &*m.info.name == "set" { unbox(vm, &ty, r(a[2])) } else { widen(m.p(1), &ty, a[2]) };
    let Some(v) = v else {
        let got = if &*m.info.name == "set" { what(vm, r(a[2])) } else { type_text(vm, m.p(1)) };
        let t = format!("field {}.{name} has type {}, got {got}", vm.java_name(c), type_text(vm, &ty));
        return Err(vm.throw(BAD, &t));
    };
    if i == 0 { vm.statics[s] = v } else { vm.heap.objs[i].f[s] = v }
    NOTHING
}
fn type_text(vm: &mut Vm, ty: &str) -> String { let c = vm.class(ty); type_name(vm, c) }

// ---- methods and constructors ----------------------------------------------------------------

/// What a Method or Constructor object stands for.
fn method(vm: &Vm, x: Ref) -> Option<&Rc<Method>> { match vm.d(x) { Data::Any(a) => a.downcast_ref(), _ => None } }
fn the_method(vm: &mut Vm, x: u64) -> Res<Rc<Method>> { match method(vm, r(x)) { Some(m) => Ok(m.clone()), None => Err(vm.npe("no method")) } }
/// The methods and constructors that a class declares, in the order of the DEX file. Of Azzroid's own classes only what is
/// there; `asked` is the class whose methods somebody wants to know, which may have what `c` only promises.
fn declared(vm: &mut Vm, c: u32, asked: u32, name: Option<&str>) -> Vec<Rc<Method>> {
    if vm.classes[c as usize].flags & PROXY != 0 { return proxied(vm, c, name) }
    let k = &vm.classes[c as usize];
    if k.native.is_none() { return k.order.iter().filter(|m| name.map_or(&*m.info.name != "<clinit>", |n| *m.info.name == *n)).cloned().collect() }
    let Some((di, ci)) = vm.described(c) else { return vec![] };
    let d = vm.dexes[di].clone();
    let mut v = vec![];
    for x in d.dex.class_data(&d.dex.classes[ci], None).map(|d| d.methods).unwrap_or_default() {
        let Some((_, proto, n)) = d.dex.methods.get(x.index as usize) else { continue };
        let n = d.dex.string(*n);
        if name.is_some_and(|x| x != n) || n == "<clinit>" { continue }
        let (ps, ret) = d.dex.proto(*proto as u32);
        let sig = vm.sig(&n, &ps, &ret);
        let mut body = if x.flags & ABSTRACT != 0 { Body::Abstract } else { vm.find(c, sig).body.clone() };
        if matches!(body, Body::Missing) && c != asked { body = vm.find(asked, sig).body.clone() }
        if matches!(body, Body::Missing) { vm.report(format!("{}.{n}, by name", vm.java_name(c))); continue }
        // The list says "native" of everything, because it has no code.
        v.push(Rc::new(Method { class: c, sig, info: vm.sigs[sig as usize].clone(), flags: x.flags & !0x100, body, index: x.index }));
    }
    v
}
/// The methods of a proxy's class, which are only made when somebody needs them.
fn proxied(vm: &mut Vm, c: u32, name: Option<&str>) -> Vec<Rc<Method>> {
    let mut sigs = vec![vm.parse_sig("equals(Ljava/lang/Object;)Z"), vm.parse_sig("hashCode()I"), vm.parse_sig("toString()Ljava/lang/String;")];
    for i in interfaces(vm, c) { for m in declared(vm, i, i, name) { if m.flags & (STATIC | 2) == 0 && !sigs.contains(&m.sig) { sigs.push(m.sig) } } }
    let mut v = vm.classes[c as usize].order.clone();
    v.extend(sigs.into_iter().map(|s| vm.find(c, s)).filter(|m| matches!(m.body, Body::Proxy(_))));
    v.retain(|m| name.is_none_or(|n| *m.info.name == *n));
    v
}
fn same_types(vm: &Vm, m: &Method, ps: &[u32]) -> bool { m.argc() == ps.len() && m.info.params.iter().zip(ps).all(|(p, c)| **p == *vm.classes[*c as usize].name) }
fn declared_method(vm: &mut Vm, c: u32, asked: u32, name: &str, ps: &[u32]) -> Option<Rc<Method>> {
    let all = declared(vm, c, asked, Some(name));
    // One that the compiler added, because an overridden method has another result, comes last.
    let hit = all.iter().filter(|m| same_types(vm, m, ps)).min_by_key(|m| m.flags & SYNTHETIC);
    if hit.is_some() || !all.is_empty() { return hit.cloned() }
    // Azzroid may have something that is no part of Android's public classes.
    let k = vm.classes[c as usize].native?;
    let ps: Vec<Rc<str>> = ps.iter().map(|p| vm.classes[*p as usize].name.clone()).collect();
    let sig = vm.sig(name, &ps, "V");
    let info = vm.sigs[sig as usize].clone();
    let f = vm.reg.map.get(k)?.find(&info)?;
    Some(Rc::new(Method { class: c, sig, info, flags: 1, body: Body::Native(f), index: UNKNOWN }))
}
fn new_method(vm: &mut Vm, m: Rc<Method>) -> Ref { let n = if &*m.info.name == "<init>" { "java/lang/reflect/Constructor" } else { "java/lang/reflect/Method" }; vm.new(n, Data::Any(Box::new(m))) }
fn method_array(vm: &mut Vm, v: Vec<Rc<Method>>, class: &str) -> R { let v = v.into_iter().map(|m| new_method(vm, m)).collect(); o(vm.array(class, v)) }

/// getMethod, getDeclaredMethod, getConstructor and getDeclaredConstructor.
fn get_method(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let c = cls(vm, a[0]);
    let maker = m.info.name.ends_with("Constructor");
    if !maker && a[1] == 0 { return Err(vm.npe("name == null")) }
    let (name, ps) = if maker { ("<init>".to_string(), given(vm, a[1])) } else { (vm.s(r(a[1])), given(vm, a[2])) };
    let public = !m.info.name.starts_with("getDeclared");
    let mut hit = None;
    if maker != (name == "<init>") || name == "<clinit>" {}
    else if public && !maker { for k in family(vm, c) { hit = declared_method(vm, k, c, &name, &ps).filter(|m| m.flags & 1 != 0 && (k == c || m.flags & STATIC == 0 || !is_interface(vm, k))); if hit.is_some() { break } } }
    else { hit = declared_method(vm, c, c, &name, &ps).filter(|m| !public || m.flags & 1 != 0) }
    if let Some(m) = hit { return o(new_method(vm, m)) }
    let ps: Vec<String> = ps.iter().map(|p| class_text(vm, *p)).collect();
    let t = format!("{}.{name} [{}]", vm.java_name(c), ps.join(", "));
    Err(vm.throw("java/lang/NoSuchMethodException", &t))
}
fn all_methods(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let c = cls(vm, a[0]);
    let (maker, public) = (m.info.name.ends_with("Constructors"), !m.info.name.starts_with("getDeclared"));
    if maker || !public {
        let v = declared(vm, c, c, None).into_iter().filter(|m| (&*m.info.name == "<init>") == maker && (!public || m.flags & 1 != 0)).collect();
        return method_array(vm, v, if maker { "[Ljava/lang/reflect/Constructor;" } else { "[Ljava/lang/reflect/Method;" });
    }
    let mut v = vec![];
    for k in family(vm, c) { v.extend(declared(vm, k, c, None).into_iter().filter(|m| m.flags & 1 != 0 && &*m.info.name != "<init>" && (k == c || m.flags & STATIC == 0 || !is_interface(vm, k)))) }
    // Android sorts them, and of those that look the same keeps the first.
    v.sort_by_key(|m| (m.info.name.clone(), m.argc(), m.info.params.clone(), m.info.ret.clone()));
    v.dedup_by_key(|m| m.sig);
    method_array(vm, v, "[Ljava/lang/reflect/Method;")
}
/// "class java.lang.String", "interface java.util.List" or "int"
fn class_text(vm: &Vm, c: u32) -> String { if c == 0 { return "null".into() } format!("{}{}", if is_primitive(vm, c) { "" } else if is_interface(vm, c) { "interface " } else { "class " }, vm.java_name(c)) }
/// "void Thing.put(int, java.lang.String)"
fn pretty(vm: &mut Vm, m: &Method) -> String { let ps: Vec<String> = m.info.params.iter().map(|p| type_text(vm, p)).collect(); format!("{} {}.{}({})", type_text(vm, &m.info.ret), vm.java_name(m.class), m.info.name, ps.join(", ")) }

/// The arguments for a method from the array that reflection was given.
fn arguments(vm: &mut Vm, m: &Method, list: Ref) -> Res<Vec<u64>> {
    let given = match vm.d(list) { Data::Refs(v) => v.clone(), _ => vec![] };
    if given.len() != m.argc() { let t = format!("Wrong number of arguments; expected {}, got {}", m.argc(), given.len()); return Err(vm.throw(BAD, &t)) }
    let mut v = Vec::with_capacity(given.len() + 1);
    for (k, x) in given.into_iter().enumerate() {
        let Some(a) = unbox(vm, m.p(k), x) else {
            let t = format!("method {}.{} argument {} has type {}, got {}", vm.java_name(m.class), m.info.name, k + 1, type_text(vm, m.p(k)), what(vm, x));
            return Err(vm.throw(BAD, &t));
        };
        v.push(a);
    }
    Ok(v)
}
/// Whatever the app's code throws arrives inside another exception.
fn wrapped<T>(vm: &mut Vm, done: Res<T>) -> Res<T> {
    let Err(Stop::Throw(e)) = done else { return done };
    let w = vm.new("java/lang/reflect/InvocationTargetException", Data::None);
    vm.set(w, "cause", e as u64);
    vm.fill_trace(w);
    Err(Stop::Throw(w))
}
fn invoke(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    let fixed = m.flags & STATIC != 0 || m.index == UNKNOWN && a[1] == 0;
    let this = if fixed { 0 } else { r(a[1]) };
    if fixed { let c = m.class; vm.init_class(c)? } else { receiver(vm, m.class, this)? }
    let mut args = arguments(vm, &m, r(a[2]))?;
    if m.flags & 1 == 0 { let n = pretty(vm, &m); allowed(vm, r(a[0]), m.class, m.flags, this, &format!("method {n}"))? }
    let to = if fixed || m.flags & 2 != 0 { m.clone() } else { vm.find(vm.class_of(this), m.sig) };
    if !fixed { args.insert(0, this as u64) }
    let v = vm.call_out(&[this, r(a[2])], |vm| vm.invoke(&to, &args));
    let v = wrapped(vm, v)?;
    o(object(vm, &m.info.ret, v))
}
/// Call exactly this method, even if the object's class has its own. What it throws arrives as it is.
fn special(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    if m.flags & STATIC == 0 { receiver(vm, m.class, r(a[1]))? } else { let c = m.class; vm.init_class(c)? }
    let mut args = arguments(vm, &m, r(a[2]))?;
    if m.flags & STATIC == 0 { args.insert(0, a[1]) }
    let v = vm.call_out(&[r(a[1]), r(a[2])], |vm| vm.invoke(&m, &args))?;
    o(object(vm, &m.info.ret, v))
}
/// A new object by a constructor.
fn construct(vm: &mut Vm, m: &Rc<Method>, list: Ref) -> R {
    let args = arguments(vm, m, list)?;
    let c = m.class;
    vm.init_class(c)?;
    let x = vm.new_of(c, Data::None);
    let mut all = vec![x as u64];
    all.extend(args);
    vm.call_out(&[x, list], |vm| vm.invoke(m, &all))?;
    o(x)
}
fn new_instance(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    let (c, flags) = (m.class, modifiers(vm, m.class));
    if flags & ABSTRACT != 0 { let t = format!("Can't instantiate abstract class {}", vm.java_name(c)); return Err(vm.throw("java/lang/InstantiationException", &t)) }
    if flags & ENUM != 0 { return Err(vm.throw(BAD, "Cannot reflectively create enum objects")) }
    if m.flags & 1 == 0 { let n = pretty(vm, &m); allowed(vm, r(a[0]), c, m.flags, 0, &format!("constructor {n}"))? }
    // Wrong arguments are the caller's mistake, anything later is the constructor's.
    arguments(vm, &m, r(a[1]))?;
    vm.init_class(c)?;
    let x = construct(vm, &m, r(a[1]));
    wrapped(vm, x)
}
/// Class.newInstance: like `new`, exceptions included.
fn new_plain(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let c = cls(vm, a[0]);
    let t = pretty_class(vm, c);
    if modifiers(vm, c) & ABSTRACT != 0 { return Err(vm.throw("java/lang/InstantiationException", &format!("{t} cannot be instantiated"))) }
    let Some(m) = declared_method(vm, c, c, "<init>", &[]) else { return Err(vm.throw("java/lang/InstantiationException", &format!("{t} has no zero argument constructor"))) };
    if m.flags & 1 == 0 { let n = pretty(vm, &m); allowed(vm, 0, c, m.flags, 0, &format!("constructor {n}"))? }
    construct(vm, &m, 0)
}
fn thrown(vm: &mut Vm, x: Ref) -> Vec<u32> { let p = place(vm, x); listed(vm, p, "Throws") }
fn parameters(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    // Names are only there if the app was compiled so.
    let note = place(vm, r(a[0])).and_then(|p| Some((p.di, system(vm, p, "MethodParameters")?)));
    let mut v = vec![];
    for k in 0..m.argc() {
        let one = |vm: &Vm, n: &str| -> Option<Const> { let (di, note) = note.as_ref()?; match note.get(&vm.dexes[*di].dex, n)? { Const::Array(v) if v.len() == m.argc() => match v[k] { Const::Str(s) => Some(Const::Str(s)), Const::Bits(b) => Some(Const::Bits(b)), _ => None }, _ => None } };
        let p = vm.new("java/lang/reflect/Parameter", Data::None);
        if let (Some(Const::Str(s)), Some((di, _))) = (one(vm, "names"), &note) { let s = vm.literal(*di, s); vm.set(p, "name", s as u64) }
        if let Some(Const::Bits(b)) = one(vm, "accessFlags") { vm.set(p, "flags", b) }
        vm.set(p, "of", a[0]);
        vm.set(p, "index", k as u64);
        v.push(p);
    }
    o(vm.array("[Ljava/lang/reflect/Parameter;", v))
}

// ---- generic types ---------------------------------------------------------------------------

/// How long the first type of a signature is.
fn type_len(s: &str) -> Option<usize> {
    let b = s.as_bytes();
    let n = b.iter().take_while(|c| matches!(c, b'[' | b'+' | b'-')).count();
    match b.get(n)? {
        b'L' => { let mut depth = 0; for (i, c) in b.iter().enumerate().skip(n) { match c { b'<' => depth += 1, b'>' => depth -= 1, b';' if depth == 0 => return Some(i + 1), _ => {} } } None }
        b'T' => Some(s[n..].find(';')? + n + 1),
        b'*' | b'V' | b'Z' | b'B' | b'S' | b'C' | b'I' | b'J' | b'F' | b'D' => Some(n + 1),
        _ => None,
    }
}
/// The types at the start of a signature, and what comes after them.
fn types(mut s: &str) -> (Vec<&str>, &str) { let mut v = vec![]; while let Some(n) = type_len(s) { v.push(&s[..n]); s = &s[n..] } (v, s) }
/// The type variables that a signature declares, "<T:Ljava/lang/Object;>" at its start, each with its bounds; and the rest.
fn variables(s: &str) -> (Vec<(&str, &str)>, &str) {
    let (mut v, Some(mut t)) = (vec![], s.strip_prefix('<')) else { return (vec![], s) };
    while !t.starts_with('>') {
        let Some(n) = t.find(':') else { return (vec![], s) };
        let (name, all) = t.split_at(n);
        t = all;
        // The first bound is empty if the others are all interfaces.
        while let Some(b) = t.strip_prefix(':') { t = if b.starts_with(':') { b } else { &b[type_len(b).unwrap_or(0)..] } }
        v.push((name, &all[..all.len() - t.len()]));
    }
    (v, &t[1..])
}
fn malformed(vm: &mut Vm, s: &str) -> Stop { vm.throw("java/lang/reflect/GenericSignatureFormatError", s) }
fn type_array(vm: &mut Vm, v: Vec<Ref>) -> Ref { vm.array("[Ljava/lang/reflect/Type;", v) }
/// The java.lang.reflect.Type for the type at the start of a signature that belongs to `of`, a Class, Method, Constructor or Field.
fn generic(vm: &mut Vm, of: Ref, s: &str, depth: u32) -> Res<Ref> {
    if depth > 60 { return Err(malformed(vm, s)) }
    let Some(s) = type_len(s).map(|n| &s[..n]) else { return Err(malformed(vm, s)) };
    match s.as_bytes()[0] {
        b'T' => variable(vm, of, &s[1..s.len() - 1]),
        b'[' => {
            let e = generic(vm, of, &s[1..], depth + 1)?;
            if let Data::Class(c) = *vm.d(e) { let n = format!("[{}", vm.classes[c as usize].name); return Ok(class_ref(vm, &n)) }
            let x = vm.new("azz/reflect/ArrayOf", Data::None);
            vm.set(x, "type", e as u64);
            Ok(x)
        }
        b'*' | b'+' | b'-' => {
            let e = if s.len() > 1 { generic(vm, of, &s[1..], depth + 1)? } else { 0 };
            let any = class_ref(vm, OBJECT);
            let (upper, lower) = match s.as_bytes()[0] { b'+' => (vec![e], vec![]), b'-' => (vec![any], vec![e]), _ => (vec![any], vec![]) };
            let (upper, lower) = (type_array(vm, upper), type_array(vm, lower));
            let x = vm.new("azz/reflect/Wildcard", Data::None);
            vm.set(x, "upper", upper as u64);
            vm.set(x, "lower", lower as u64);
            Ok(x)
        }
        b'L' => {
            // "Lpkg/Outer<TT;>.Inner<TS;>;": each class with arguments of its own.
            let (mut s, mut name, mut outer) = (&s[1..s.len() - 1], String::from("L"), 0);
            loop {
                let n = s.find('<').unwrap_or(s.len());
                name += &s[..n].replace('.', "$");
                s = &s[n..];
                let mut args = vec![];
                if let Some(a) = s.strip_prefix('<') {
                    let (v, rest) = types(a);
                    let Some(rest) = rest.strip_prefix('>') else { return Err(malformed(vm, s)) };
                    s = rest;
                    for t in v { args.push(generic(vm, of, t, depth + 1)?) }
                }
                let raw = class_ref(vm, &format!("{name};"));
                if args.is_empty() && outer == 0 { if s.is_empty() { return Ok(raw) } } else {
                    if outer == 0 { let c = cls(vm, raw as u64); let k = owner(vm, c); outer = r(class_or_null(vm, k)?) }
                    let args = type_array(vm, args);
                    let x = vm.new("azz/reflect/TypeWith", Data::None);
                    for (n, v) in [("raw", raw), ("args", args), ("owner", outer)] { vm.set(x, n, v as u64) }
                    outer = x;
                }
                match s.strip_prefix('.') { Some(rest) => { name.push('$'); s = rest } None if s.is_empty() => return Ok(outer), None => return Err(malformed(vm, s)) }
            }
        }
        _ => Ok(class_ref(vm, s)),
    }
}
/// The type variable with a name: from the method or class that declares it, looking outwards.
fn variable(vm: &mut Vm, of: Ref, name: &str) -> Res<Ref> {
    let mut at = of;
    for _ in 0..50 {
        if at == 0 { break }
        if let Some(s) = signature(vm, at) { if let Some(v) = variables(&s).0.iter().find(|v| v.0 == name) { return Ok(new_variable(vm, at, name, v.1)) } }
        at = if let Data::Class(c) = *vm.d(at) {
            match enclosing_method(vm, c) { Some((_, m)) => new_method(vm, m), None => { let c = owner(vm, c); r(class_or_null(vm, c)?) } }
        } else { r(declaring(vm, at)?) };
    }
    // The class around may have lost its signature. It is better to know the name than nothing.
    Ok(new_variable(vm, of, name, ""))
}
fn new_variable(vm: &mut Vm, of: Ref, name: &str, bounds: &str) -> Ref {
    let (n, b) = (vm.str(name), vm.str(bounds));
    let x = vm.new("azz/reflect/Variable", Data::None);
    for (k, v) in [("of", of), ("name", n), ("bounds", b)] { vm.set(x, k, v as u64) }
    x
}
/// The class of a Method, Constructor or Field.
fn declaring(vm: &mut Vm, x: Ref) -> R { let c = match (method(vm, x), field(vm, x)) { (Some(m), _) => m.class, (_, Some(f)) => f.class, _ => 0 }; class_or_null(vm, c) }
fn generics(vm: &mut Vm, of: Ref, v: &[&str]) -> R { let mut t = vec![]; for s in v { t.push(generic(vm, of, s, 0)?) } o(type_array(vm, t)) }
fn type_variables(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let s = signature(vm, r(a[0])).unwrap_or_default();
    let v = variables(&s).0.iter().map(|v| new_variable(vm, r(a[0]), v.0, v.1)).collect();
    o(vm.array("[Ljava/lang/reflect/TypeVariable;", v))
}
/// getGenericSuperclass and getGenericInterfaces. The signature must agree with the plain classes, or it is ignored.
fn generic_supers(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (c, one) = (cls(vm, a[0]), &*m.info.name == "getGenericSuperclass");
    let (sup, is) = supers(vm, c);
    let s = signature(vm, r(a[0])).unwrap_or_default();
    let (mut ts, _) = types(variables(&s).1);
    // Azzroid may not have all the interfaces.
    let raw = |t: &str| t[1..].split('<').next().unwrap_or("").trim_end_matches(';').replace('.', "$");
    let (first, rest) = if ts.is_empty() { ("", vec![]) } else { let f = ts.remove(0); (f, ts) };
    let name = |vm: &Vm, c: u32| { let n = &vm.classes[c as usize].name; n[1.min(n.len())..].trim_end_matches(';').to_string() };
    if one { if sup == 0 { return NOTHING } return if !first.is_empty() && raw(first) == name(vm, sup) { o(generic(vm, r(a[0]), first, 0)?) } else { o(vm.class_object(sup)) } }
    let mut v = vec![];
    for i in is { let n = name(vm, i); v.push(match rest.iter().find(|t| raw(t) == n) { Some(t) => generic(vm, r(a[0]), t, 0)?, None => vm.class_object(i) }) }
    o(type_array(vm, v))
}
/// The generic types of a method's parameters, of its result and of what it throws; the plain ones if it has no signature.
fn generic_types(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (me, x) = (the_method(vm, a[0])?, r(a[0]));
    let s = signature(vm, x).unwrap_or_default();
    let (ps, rest) = types(variables(&s).1.strip_prefix('(').unwrap_or(""));
    let mut rest = rest.strip_prefix(')').unwrap_or("").split('^');
    let ret = rest.next().unwrap_or("");
    match &*m.info.name {
        "getGenericReturnType" => if ret.is_empty() { o(class_ref(vm, &me.info.ret)) } else { o(generic(vm, x, ret, 0)?) },
        "getGenericParameterTypes" if s.is_empty() => { let v = me.info.params.iter().map(|p| class_ref(vm, p)).collect(); o(vm.array("[Ljava/lang/Class;", v)) }
        "getGenericParameterTypes" => generics(vm, x, &ps),
        _ => { let v: Vec<&str> = rest.collect(); if v.is_empty() { let v = thrown(vm, x); classes(vm, v) } else { generics(vm, x, &v) } }
    }
}
fn generic_field(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let ty = field(vm, r(a[0])).map(|f| f.ty.clone()).unwrap_or_default();
    match signature(vm, r(a[0])) { Some(s) => o(generic(vm, r(a[0]), &s, 0)?), None => o(class_ref(vm, &ty)) }
}

// ---- annotations -----------------------------------------------------------------------------

/// The class of the objects for an annotation. Its objects have a slot for each member, which are plain functions.
fn note_class(vm: &mut Vm, c: u32) -> u32 {
    if let Some(k) = vm.made.get(&vec![0, c]) { return *k }
    let mut k = proxy_blank(vm, "", vec![c]);
    let id = vm.classes.len() as u32;
    let mut add = |vm: &mut Vm, sig: Sig, f: Native, index: u32| { let m = Rc::new(Method { class: id, sig, info: vm.sigs[sig as usize].clone(), flags: 1 | FINAL, body: Body::Native(f), index }); k.methods.insert(sig, m.clone()); k.order.push(m); };
    let mut slot = k.slots as u32;
    for m in declared(vm, c, c, None) { if m.flags & STATIC == 0 && m.argc() == 0 { add(vm, m.sig, note_member, slot); slot += 1 } }
    for (s, f) in [("annotationType()Ljava/lang/Class;", note_type as Native), ("equals(Ljava/lang/Object;)Z", note_equals), ("hashCode()I", note_hash), ("toString()Ljava/lang/String;", note_text)] { let s = vm.parse_sig(s); add(vm, s, f, UNKNOWN) }
    k.slots = slot as usize;
    vm.made.insert(vec![0, c], id);
    vm.add_class(k)
}
/// The object for an annotation, or 0 if nobody has its class. `around` are the kinds that it is inside of.
fn note_object(vm: &mut Vm, di: usize, n: &Note, around: &[u32]) -> Res<Ref> {
    let Some(c) = if_known(vm, di, n.ty).filter(|c| is_interface(vm, *c)) else { return Ok(0) };
    let normal = normal(vm, c, around)?;
    if normal == 0 { return Ok(0) }
    let x = r(lang::clone(vm, normal)?);
    note_fill(vm, x, di, n, around)?;
    Ok(x)
}
/// An annotation of which nothing is said: every member has its default, if there is one. Kept, to be copied.
fn normal(vm: &mut Vm, c: u32, around: &[u32]) -> Res<Ref> {
    let k = note_class(vm, c);
    if let Some(s) = vm.classes[k as usize].sfield.get("normal") { return Ok(r(vm.statics[s.0 as usize])) }
    // No compiler lets an annotation contain itself.
    if around.contains(&c) || around.len() > 32 { return Ok(0) }
    let x = vm.new_of(k, Data::None);
    *vm.dm(x) = Data::Ints(members(vm, k).iter().map(|m| m.index as i32).collect());
    let p = place_of(vm, c, Of::Class);
    if let Some((p, n)) = p.and_then(|p| Some((p, system(vm, p, "AnnotationDefault")?))) {
        if let Some(Const::Note(n)) = n.get(&vm.dexes[p.di].dex, "value") { note_fill(vm, x, p.di, n, &[around, &[c]].concat())? }
    }
    vm.add_static(k, "normal", x as u64);
    Ok(x)
}
/// Gives an annotation's object the values from the DEX file. Its data are the members that still have none.
fn note_fill(vm: &mut Vm, x: Ref, di: usize, n: &Note, around: &[u32]) -> Res<()> {
    for m in members(vm, vm.class_of(x)) {
        let v = match n.get(&vm.dexes[di].dex, &m.info.name) { Some(v) => note_value(vm, di, &m.info.ret, v, around)?, None => None };
        let Some(v) = v else { continue };
        vm.heap.objs[x as usize].f[m.index as usize] = v;
        if let Data::Ints(v) = vm.dm(x) { v.retain(|i| *i != m.index as i32) }
    }
    Ok(())
}
/// What a member of type `ty` returns for a value in the DEX file, or None if that does not fit.
fn note_value(vm: &mut Vm, di: usize, ty: &str, v: &Const, around: &[u32]) -> Res<Option<u64>> {
    Ok(match v {
        Const::Bits(b) if !ty.starts_with(['L', '[']) => Some(*b),
        Const::Str(s) if ty == "Ljava/lang/String;" => Some(vm.literal(di, *s) as u64),
        Const::Type(t) if ty == CLASS => { let c = vm.dex_type(di, *t); Some(vm.class_object(c) as u64) }
        Const::Enum(f) if (*f as usize) < vm.dexes[di].dex.fields.len() => { let s = vm.static_slot(di, *f as usize)?; let v = vm.statics[s]; unbox(vm, ty, r(v)).filter(|v| *v != 0) }
        Const::Note(n) => { let x = note_object(vm, di, n, around)?; unbox(vm, ty, x).filter(|v| *v != 0) }
        Const::Array(v) if ty.starts_with('[') => {
            let c = vm.class(ty);
            let x = vm.new_array(c, v.len() as i32)?;
            for (i, e) in v.iter().enumerate() { match note_value(vm, di, &ty[1..], e, around)? { Some(e) => { store(vm.dm(x), i, e); } None => return Ok(None) } }
            Some(x as u64)
        }
        _ => None,
    })
}
fn members(vm: &Vm, k: u32) -> Vec<Rc<Method>> { vm.classes[k as usize].order.iter().filter(|m| m.index != UNKNOWN).cloned().collect() }
fn note_type(vm: &mut Vm, a: &[u64], _: &Method) -> R { let c = vm.classes[vm.class_of(r(a[0])) as usize].ifaces[0]; o(vm.class_object(c)) }
fn note_member(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    if let Data::Ints(v) = vm.d(r(a[0])) { if v.contains(&(m.index as i32)) { let c = vm.classes[vm.class_of(r(a[0])) as usize].ifaces[0]; let t = format!("{} missing element {}", vm.java_name(c), m.info.name); return Err(vm.throw("java/lang/annotation/IncompleteAnnotationException", &t)) } }
    let v = vm.heap.objs[a[0] as usize].f[m.index as usize];
    // Nobody may change what others will read.
    if m.info.ret.starts_with('[') { lang::clone(vm, r(v)) } else { Ok(v) }
}
/// The values of an annotation, as objects.
fn note_values(vm: &mut Vm, x: Ref) -> Vec<(Rc<Method>, Ref)> { members(vm, vm.class_of(x)).into_iter().map(|m| { let v = vm.heap.objs[x as usize].f[m.index as usize]; let v = object(vm, &m.info.ret, v); (m, v) }).collect() }
/// The elements of an array as objects, or None for anything else.
fn elements(vm: &mut Vm, x: Ref) -> Option<Vec<Ref>> {
    let ty = vm.classes[vm.class_of(x) as usize].name.strip_prefix('[')?.to_string();
    Some((0..array_len(vm.d(x))).map(|i| { let v = load(vm.d(x), i).unwrap_or(0); object(vm, &ty, v) }).collect())
}
fn note_hash(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let mut h = 0i32;
    for (m, v) in note_values(vm, r(a[0])) {
        let n = hash_of(&m.info.name);
        let v = match elements(vm, v) { Some(e) => { let mut h = 1i32; for x in e { h = h.wrapping_mul(31).wrapping_add(vm.hash(x)?) } h } None => vm.hash(v)? };
        h = h.wrapping_add(n.wrapping_mul(127) ^ v);
    }
    i(h)
}
fn note_equals(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let (x, y) = (r(a[0]), r(a[1]));
    let (k, c) = (vm.class_of(x), vm.classes[vm.class_of(x) as usize].ifaces[0]);
    if y == 0 || !vm.is_sub(vm.class_of(y), c) { return z(false) }
    for (m, v) in note_values(vm, x) {
        // The other one may be somebody else's idea of an annotation.
        let w = if vm.class_of(y) == k { vm.heap.objs[y as usize].f[m.index as usize] } else { let to = vm.find(vm.class_of(y), m.sig); vm.invoke(&to, &[y as u64])? };
        let w = object(vm, &m.info.ret, w);
        let same = match (elements(vm, v), elements(vm, w)) { (Some(v), Some(w)) => v.len() == w.len() && { let mut same = true; for (v, w) in v.into_iter().zip(w) { same = same && vm.equals(v, w)? } same }, _ => vm.equals(v, w)? };
        if !same { return z(false) }
    }
    z(true)
}
fn note_text(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let c = vm.classes[vm.class_of(r(a[0])) as usize].ifaces[0];
    let mut v = vec![];
    for (m, x) in note_values(vm, r(a[0])) {
        let t = match elements(vm, x) { Some(e) => { let mut t = vec![]; for x in e { t.push(vm.to_s(x)?) } format!("[{}]", t.join(", ")) } None => vm.to_s(x)? };
        v.push(format!("{}={t}", m.info.name));
    }
    let t = format!("@{}({})", vm.java_name(c), v.join(", "));
    o(vm.str(&t))
}
/// The annotations of something that an app may see; only those of class `want` unless that is 0.
fn annotations(vm: &mut Vm, x: Ref, want: u32) -> Res<Vec<Ref>> {
    let Some(p) = place(vm, x) else { return Ok(vec![]) };
    let n = notes(vm, p);
    chosen(vm, p.di, &n, want)
}
fn chosen(vm: &mut Vm, di: usize, notes: &[Note], want: u32) -> Res<Vec<Ref>> {
    let mut v = vec![];
    for n in notes.iter().filter(|n| n.seen == 1) {
        if want != 0 && vm.dexes[di].dex.type_name(n.ty) != *vm.classes[want as usize].name { continue }
        let x = note_object(vm, di, n, &[])?;
        if x != 0 { v.push(x) }
    }
    Ok(v)
}
/// Does an annotation of this class also count for subclasses?
fn inherited(vm: &mut Vm, c: u32) -> bool { place_of(vm, c, Of::Class).is_some_and(|p| notes(vm, p).iter().any(|n| vm.dexes[p.di].dex.type_name(n.ty) == "Ljava/lang/annotation/Inherited;")) }
/// An annotation by its class, for a class also from those above it, if it is of that kind and `up`.
fn annotation(vm: &mut Vm, mut x: Ref, want: u64, up: bool) -> R {
    if want == 0 { return Err(vm.npe("annotationClass == null")) }
    let want = cls(vm, want);
    let up = up && matches!(vm.d(x), Data::Class(_)) && inherited(vm, want);
    for _ in 0..1000 {
        if let Some(n) = annotations(vm, x, want)?.first() { return o(*n) }
        if !up { break }
        let c = cls(vm, x as u64);
        let sup = supers(vm, c).0;
        if sup == 0 { break }
        x = vm.class_object(sup);
    }
    NOTHING
}
fn annotation_array(vm: &mut Vm, v: Vec<Ref>) -> R { o(vm.array("[Ljava/lang/annotation/Annotation;", v)) }
fn all_annotations(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let mut v = annotations(vm, r(a[0]), 0)?;
    if &*m.info.name == "getAnnotations" && matches!(vm.d(r(a[0])), Data::Class(_)) {
        let c = cls(vm, a[0]);
        for k in family(vm, c).into_iter().skip(1).filter(|k| *k != c) {
            if is_interface(vm, k) { break }
            let x = vm.class_object(k);
            for n in annotations(vm, x, 0)? { let t = |vm: &Vm, n: Ref| vm.classes[vm.class_of(n) as usize].ifaces[0]; let mine = t(vm, n); if inherited(vm, mine) && !v.iter().any(|n| t(vm, *n) == mine) { v.push(n) } }
        }
    }
    annotation_array(vm, v)
}
fn parameter_annotations(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    let mut v = vec![];
    if let Some(p) = place_of(vm, m.class, Of::Method(m.index)) {
        let d = vm.dexes[p.di].clone();
        for n in d.dex.param_notes(&d.dex.classes[p.ci], m.index) { let n = chosen(vm, p.di, &n, 0)?; v.push(r(annotation_array(vm, n)?)) }
    }
    // What the compiler added to an inner class's constructor has none, and comes first.
    while v.len() < m.argc() { let none = r(annotation_array(vm, vec![])?); v.insert(0, none) }
    o(vm.array("[[Ljava/lang/annotation/Annotation;", v))
}
fn default_value(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let m = the_method(vm, a[0])?;
    let Some(p) = place_of(vm, m.class, Of::Class) else { return NOTHING };
    let (Some(n), d) = (system(vm, p, "AnnotationDefault"), vm.dexes[p.di].clone()) else { return NOTHING };
    let Some(Const::Note(n)) = n.get(&d.dex, "value") else { return NOTHING };
    let v = match n.get(&d.dex, &m.info.name) { Some(v) => note_value(vm, p.di, &m.info.ret, v, &[m.class])?, None => None };
    match v { Some(v) => o(object(vm, &m.info.ret, v)), None => NOTHING }
}

// ---- proxies ---------------------------------------------------------------------------------

/// A class like those of java.lang.reflect.Proxy, not yet known to the machine.
fn proxy_blank(vm: &mut Vm, package: &str, ifaces: Vec<u32>) -> Class {
    let name = format!("L{package}$Proxy{};", vm.made.len());
    let mut k = vm.new_class(&name, "Ljava/lang/reflect/Proxy;");
    k.flags = 1 | FINAL;
    k.ifaces = ifaces;
    k
}
/// The class of proxies for some interfaces, which Proxy.java has looked at. The same ones in the same order share a class.
fn proxy_class(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let is = given(vm, a[0]);
    let mut key = vec![1];
    key.extend(&is);
    if let Some(k) = vm.made.get(&key) { let k = *k; return o(vm.class_object(k)) }
    // It has to be in the package of an interface that is not public.
    let mut hidden = String::new();
    for i in &is { if modifiers(vm, *i) & 1 == 0 { hidden = package(&vm.classes[*i as usize].name[1..]).to_string(); if !hidden.is_empty() { hidden.push('/') } } }
    let mut k = proxy_blank(vm, &hidden, is);
    k.flags |= PROXY;
    let id = vm.classes.len() as u32;
    // The constructor, for those who look for it instead of calling newProxyInstance.
    let sig = vm.parse_sig("<init>(Ljava/lang/reflect/InvocationHandler;)V");
    let m = vm.find(k.sup, sig);
    let m = Rc::new(Method { class: id, flags: 1, index: UNKNOWN, ..(*m).clone() });
    k.methods.insert(sig, m.clone());
    k.order.push(m);
    vm.made.insert(key, id);
    vm.add_class(k);
    o(vm.class_object(id))
}
/// What runs when a method is called on a proxy: None for what it has from Object, like any other object.
pub fn proxy_method(vm: &mut Vm, c: u32, sig: Sig) -> Option<Rc<Method>> {
    let info = vm.sigs[sig as usize].clone();
    let object = vm.class(OBJECT);
    let to = if matches!(&*info.key, "equals(Ljava/lang/Object;)" | "hashCode()" | "toString()") { declared(vm, object, object, Some(&info.name)).into_iter().find(|m| m.sig == sig)? } else {
        let mut hit = None;
        let mut unknown = 0;
        for i in vm.classes[c as usize].ifaces.clone() {
            let mut all = interfaces(vm, i);
            all.push(i);
            for i in all.into_iter().rev() {
                hit = declared(vm, i, i, Some(&info.name)).into_iter().find(|m| m.sig == sig && m.flags & (STATIC | 2) == 0);
                if hit.is_some() { break }
                if unknown == 0 && vm.classes[i as usize].native.is_some() && vm.described(i).is_none() { unknown = i }
            }
            if hit.is_some() { break }
        }
        match hit { Some(m) => m, None if unknown != 0 && !matches!(vm.find(object, sig).body, Body::Native(_)) => Rc::new(Method { class: unknown, sig, info: info.clone(), flags: 1 | ABSTRACT, body: Body::Abstract, index: UNKNOWN }), None => return None }
    };
    let x = new_method(vm, to);
    vm.kept.push(x);
    Some(Rc::new(Method { class: c, sig, info, flags: 1 | FINAL, body: Body::Proxy(x), index: UNKNOWN }))
}
/// The method in azz.reflect.Calls that asks the handler of a proxy, by what the result is, and its arguments.
pub fn proxy_call(vm: &mut Vm, m: &Rc<Method>, args: &[u64]) -> Res<(Rc<Method>, [u64; 3])> {
    let Body::Proxy(x) = m.body else { return Err(vm.npe("no proxy")) };
    let v: Vec<Ref> = m.info.params.iter().zip(args.iter().skip(1)).map(|(p, a)| object(vm, p, *a)).collect();
    let list = if v.is_empty() { 0 } else { vm.array("[Ljava/lang/Object;", v) };
    let (name, ret) = match &*m.info.ret { "V" => ("nothing", "V"), "J" | "D" => ("wide", "J"), t if t.starts_with(['L', '[']) => ("object", OBJECT), _ => ("narrow", "I") };
    let c = vm.class("Lazz/reflect/Calls;");
    vm.init_class(c)?;
    let s = vm.sig(name, &[OBJECT, "Ljava/lang/reflect/Method;", "[Ljava/lang/Object;"], ret);
    Ok((vm.find(c, s), [args.first().copied().unwrap_or(0), x as u64, list as u64]))
}

/// What a proxy's handler returned, as the method would have returned it.
fn result(vm: &mut Vm, m: u64, x: Ref) -> R {
    let ty = the_method(vm, m)?.info.ret.clone();
    if x == 0 && !ty.starts_with(['L', '[']) { let t = format!("Expected to unbox a '{}' primitive type but was returned null", type_text(vm, &ty)); return Err(vm.npe(&t)) }
    if let Some(v) = unbox(vm, &ty, x) { return Ok(v) }
    let t = format!("Couldn't convert result of type {} to {}", what(vm, x), type_text(vm, &ty));
    Err(vm.throw("java/lang/ClassCastException", &t))
}

// ---- arrays ----------------------------------------------------------------------------------

/// What is in an array: "I" for int[].
fn element(vm: &mut Vm, x: Ref) -> Res<String> {
    if x == 0 { return Err(vm.npe("array == null")) }
    let n = vm.classes[vm.class_of(x) as usize].name.clone();
    match n.strip_prefix('[') { Some(e) => Ok(e.to_string()), None => { let t = format!("Not an array: {}", vm.class_name(x)); Err(vm.throw(BAD, &t)) } }
}
fn outside(vm: &mut Vm, x: Ref, i: u64) -> Stop { let t = format!("length={}; index={}", array_len(vm.d(x)), i as i32); vm.throw("java/lang/ArrayIndexOutOfBoundsException", &t) }
fn array_get(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let ty = element(vm, r(a[0]))?;
    let Some(v) = load(vm.d(r(a[0])), a[1] as i32 as usize) else { return Err(outside(vm, r(a[0]), a[1])) };
    if &*m.info.name == "get" { return o(object(vm, &ty, v)) }
    match widen(&ty, &m.info.ret, v) { Some(v) => Ok(v), None => Err(vm.throw(BAD, "Array has incompatible type")) }
}
fn array_set(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let ty = element(vm, r(a[0]))?;
    let v = if &*m.info.name == "set" { unbox(vm, &ty, r(a[2])) } else { widen(m.p(2), &ty, a[2]) };
    let Some(v) = v else { return Err(vm.throw(BAD, "Array has incompatible type")) };
    if store(vm.dm(r(a[0])), a[1] as i32 as usize, v) { NOTHING } else { Err(outside(vm, r(a[0]), a[1])) }
}
fn new_array(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    if a[0] == 0 { return Err(vm.npe("componentType == null")) }
    let sizes = if m.p(1) == "I" { vec![a[1] as i32] } else { match vm.d(r(a[1])) { Data::Ints(v) => v.clone(), _ => return Err(vm.npe("dimensions == null")) } };
    let ty = vm.classes[cls(vm, a[0]) as usize].name.clone();
    if &*ty == "V" || sizes.is_empty() || sizes.len() + ty.bytes().take_while(|c| *c == b'[').count() > 255 { return Err(vm.throw(BAD, "Can't make such an array")) }
    if let Some(n) = sizes.iter().find(|n| **n < 0) { return Err(vm.throw("java/lang/NegativeArraySizeException", &n.to_string())) }
    fn make(vm: &mut Vm, ty: &str, sizes: &[i32], left: &mut i64) -> Res<Ref> {
        *left -= 1 + sizes[0] as i64;
        if *left < 0 { return Err(vm.throw("java/lang/OutOfMemoryError", "array is too large")) }
        let c = vm.class(&format!("{}{ty}", "[".repeat(sizes.len())));
        let x = vm.new_array(c, sizes[0])?;
        if sizes.len() > 1 { for i in 0..sizes[0] as usize { let e = make(vm, ty, &sizes[1..], left)?; store(vm.dm(x), i, e as u64); } }
        Ok(x)
    }
    o(make(vm, &ty, &sizes, &mut (128 << 20))?)
}

// ---- sun.misc.Unsafe -------------------------------------------------------------------------

/// The first field of an object is this far into it, and the first element of an array.
const FIRST: i64 = 16;
/// Static fields: this far into the Class object.
const STATICS: i64 = 1 << 40;

/// How many bytes a value of a type takes in an array.
fn size_of(ty: &str) -> i64 { match ty { "Z" | "B" => 1, "S" | "C" => 2, "J" | "D" => 8, _ => 4 } }
/// The first letters of the types that the slots of an object have, by their numbers.
fn slots(vm: &mut Vm, c: u32) -> Rc<[u8]> {
    if let Some(v) = vm.slots.get(&c) { return v.clone() }
    let mut v = vec![0; vm.classes[c as usize].slots];
    // A field may hide one of the superclass that has the same name.
    let mut k = c;
    while k != 0 { for (at, ty) in vm.classes[k as usize].ifield.values() { if let Some(x) = v.get_mut(*at as usize) { *x = ty.bytes().next().unwrap_or(0) } } k = vm.classes[k as usize].sup }
    let v: Rc<[u8]> = v.into();
    vm.slots.insert(c, v.clone());
    v
}
/// A place that Unsafe has given out: the field of an object or a static one, with its type, or a byte in an array.
enum Cell { Field(usize, u8), Static(usize, u8), Byte(usize) }
/// Finds the place for a value of `w` bytes, or for an object if that is 0. On a phone a wrong place would read or destroy
/// somebody else's memory, and a number in the place of an object would be the end.
fn cell(vm: &mut Vm, x: u64, at: i64, w: usize) -> Res<Cell> {
    let c = vm.class_of(r(x));
    let i = at.wrapping_sub(FIRST).try_into().unwrap_or(usize::MAX);
    let hit = match vm.classes[c as usize].name.strip_prefix('[') {
        _ if x == 0 => None,
        Some(e) => {
            let end = array_len(vm.d(r(x))) * size_of(e) as usize;
            let fits = if e.starts_with(['L', '[']) { w == 0 && i < end && i % 4 == 0 } else { w > 0 && i < end && end - i >= w };
            fits.then_some(Cell::Byte(i))
        }
        None => {
            let (n, k) = if at >= STATICS { (((at - STATICS) / 8) as u32, cls(vm, x)) } else { (0, 0) };
            let (hit, rest) = if k != 0 { (vm.classes[k as usize].sfield.values().find(|s| s.0 == n).and_then(|s| s.1.bytes().next()).map(|t| (Cell::Static(n as usize, t), t)), at) } else { (slots(vm, c).get(i / 8).map(|t| (Cell::Field(i / 8, *t), *t)), i as i64) };
            hit.filter(|h| rest % 8 == 0 && h.1 != 0 && (w == 0) == matches!(h.1, b'L' | b'[')).map(|h| h.0)
        }
    };
    hit.ok_or_else(|| vm.throw("java/lang/InternalError", "no such field at this address"))
}
/// The bytes from `at` on in an array of numbers, the lowest one first, whatever the array is made of.
fn bytes(d: &Data, n: usize, at: usize, w: usize) -> u64 {
    if n == w && at % n == 0 { return load(d, at / n).unwrap_or(0) }
    (0..w).map(|k| (load(d, (at + k) / n).unwrap_or(0) >> ((at + k) % n * 8) & 0xff) << (k * 8)).fold(0, |a, b| a | b)
}
fn put_bytes(d: &mut Data, n: usize, at: usize, w: usize, v: u64) {
    if n == w && at % n == 0 { store(d, at / n, v); return }
    for k in 0..w { let (e, s) = ((at + k) / n, (at + k) % n * 8); let old = load(d, e).unwrap_or(0); store(d, e, old & !(0xff << s) | (v >> (k * 8) & 0xff) << s); }
}
fn width(w: u64) -> usize { (w as usize).clamp(1, 8) }
fn unit(vm: &Vm, x: u64) -> usize { size_of(&vm.classes[vm.class_of(r(x)) as usize].name[1..]) as usize }
fn peek(vm: &mut Vm, x: u64, at: u64, w: usize) -> R {
    Ok(match cell(vm, x, at as i64, w)? { Cell::Field(i, _) => vm.heap.objs[x as usize].f[i], Cell::Static(i, _) => vm.statics[i], Cell::Byte(i) if w == 0 => load(vm.d(r(x)), i / 4).unwrap_or(0), Cell::Byte(i) => bytes(vm.d(r(x)), unit(vm, x), i, w) })
}
fn poke(vm: &mut Vm, x: u64, at: u64, w: usize, v: u64) -> R {
    // A variable that is shorter keeps only what it can hold.
    let cut = |t: u8| match t { b'Z' => v & 1, b'B' => v as i8 as u32 as u64, b'S' => v as i16 as u32 as u64, b'C' => v as u16 as u64, b'J' | b'D' => v, _ => v as u32 as u64 };
    match cell(vm, x, at as i64, w)? {
        Cell::Field(i, t) => vm.heap.objs[x as usize].f[i] = cut(t), Cell::Static(i, t) => vm.statics[i] = cut(t),
        Cell::Byte(i) if w == 0 => { store(vm.dm(r(x)), i / 4, v); } Cell::Byte(i) => { let n = unit(vm, x); put_bytes(vm.dm(r(x)), n, i, w, v) }
    }
    NOTHING
}
fn swap(vm: &mut Vm, x: u64, at: u64, w: usize, from: u64, to: u64) -> R {
    let old = peek(vm, x, at, w)?;
    if old != from && (w == 8 || old as u32 != from as u32) { return z(false) }
    poke(vm, x, at, w, to)?;
    z(true)
}
fn offset(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let Some((c, name, flags)) = field(vm, r(a[0])).map(|f| (f.class, f.name.clone(), f.flags)) else { return Err(vm.npe("field == null")) };
    if flags & STATIC != 0 { vm.init_class(c)?; return l(STATICS + 8 * static_slot(vm, c, &name)?.unwrap_or(0) as i64) }
    l(FIRST + 8 * vm.classes[c as usize].ifield.get(&name).map_or(0, |s| s.0) as i64)
}
fn allocate(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let c = cls(vm, a[0]);
    if c == 0 || is_array(vm, c) || modifiers(vm, c) & ABSTRACT != 0 { let t = format!("{} cannot be instantiated", pretty_class(vm, c)); return Err(vm.throw("java/lang/InstantiationException", &t)) }
    vm.init_class(c)?;
    o(vm.new_of(c, Data::None))
}

// ---- the tables ------------------------------------------------------------------------------

/// All constants of an enum, in their order; null for any other class.
fn enum_constants(vm: &mut Vm, c: u32) -> R {
    if vm.class("Ljava/lang/Enum;") != vm.classes[c as usize].sup { return NOTHING }
    let n = vm.classes[c as usize].name.to_string();
    if vm.classes[c as usize].native.is_none() { let v = vm.call_static(&n, &format!("values()[{n}"), &[])?; return if v == 0 { NOTHING } else { lang::clone(vm, r(v)) } }
    let mut v = vec![];
    for f in fields(vm, c)? { if f.flags & ENUM != 0 { if let Some(s) = static_slot(vm, c, &f.name)? { v.push(r(vm.statics[s])) } } }
    v.sort_by_key(|x| vm.get(*x, "ordinal"));
    o(vm.array(&format!("[{n}"), v))
}
fn value_of(vm: &mut Vm, c: u32, name: u64) -> R {
    if c == 0 || name == 0 { return Err(vm.npe(if c == 0 { "enumClass == null" } else { "Name is null" })) }
    let all = enum_constants(vm, c)?;
    let all = match vm.d(r(all)) { Data::Refs(v) if all != 0 => v.clone(), _ => { let t = format!("{} is not an enum class", class_text(vm, c)); return Err(vm.throw(BAD, &t)) } };
    for x in all { if vm.text16(r(vm.get(x, "name"))) == vm.text16(r(name)) { return o(x) } }
    let t = format!("No enum constant {}.{}", canonical_name(vm, c, 0).unwrap_or_default(), vm.s(r(name)));
    Err(vm.throw(BAD, &t))
}
fn text(vm: &mut Vm, s: Option<String>) -> R { match s { Some(s) => o(vm.str(&s)), None => NOTHING } }
/// The name of the package of a class, None for what is in none, such as an array.
fn package_name(vm: &Vm, c: u32) -> Option<String> { let k = &vm.classes[c as usize]; k.name.strip_prefix('L').map(|n| package(n).replace('/', ".")) }
fn bit(vm: &Vm, x: u64, mask: u32) -> R { let f = match (method(vm, r(x)), field(vm, r(x))) { (Some(m), _) => m.flags, (_, Some(f)) => f.flags, _ => 0 }; z(f & mask != 0) }
fn java_text(vm: &mut Vm, a: &[u64], m: &Method) -> R { let g = &*m.info.name == "toGenericString"; vm.call_static("Lazz/reflect/Text;", "of(Ljava/lang/Object;Z)Ljava/lang/String;", &[a[0], g as u64]) }
/// String.hashCode
fn hash_of(s: &str) -> i32 { s.encode_utf16().fold(0, |h, c| h.wrapping_mul(31).wrapping_add(c as i32)) }

/// What some classes also are. The tables leave it out, because nothing is called that way, but apps ask for it and cast to it.
const ALSO: &[(&str, &str)] = &[
    ("java/io/Serializable", "java/lang/Number java/lang/StackTraceElement java/lang/StringBuffer java/lang/StringBuilder java/math/MathContext java/net/URL java/text/DecimalFormatSymbols java/text/Format java/util/AbstractMap$SimpleEntry java/util/BitSet java/util/Calendar java/util/Locale java/util/Random \
        java/util/TimeZone java/util/UUID java/util/concurrent/Semaphore java/util/concurrent/atomic/AtomicBoolean java/util/concurrent/atomic/AtomicIntegerArray java/util/concurrent/atomic/AtomicLongArray java/util/concurrent/atomic/AtomicReference java/util/concurrent/atomic/AtomicReferenceArray \
        java/util/concurrent/locks/ReentrantLock java/util/concurrent/locks/ReentrantReadWriteLock"),
    ("java/lang/Cloneable", "java/text/DecimalFormatSymbols java/text/Format java/util/BitSet java/util/Locale java/util/TimeZone android/animation/Animator android/animation/PropertyValuesHolder android/animation/StateListAnimator android/content/ComponentName android/content/Intent \
        android/graphics/drawable/shapes/Shape android/os/Bundle android/os/PersistableBundle android/util/LongSparseArray android/util/SparseArray android/util/SparseBooleanArray android/util/SparseIntArray android/util/SparseLongArray android/view/animation/Animation"),
    ("android/os/Parcelable", "android/app/ActivityManager$MemoryInfo android/app/ActivityManager$RunningServiceInfo android/app/AlarmManager$AlarmClockInfo android/app/job/JobInfo android/content/ClipData android/content/ClipDescription android/content/ContentValues android/content/IntentFilter \
        android/content/pm/ActivityInfo android/content/pm/ApplicationInfo android/content/pm/PackageInfo android/content/pm/ResolveInfo android/content/pm/Signature android/content/res/ColorStateList android/content/res/Configuration android/graphics/Insets android/graphics/Point android/graphics/PointF \
        android/graphics/Rect android/graphics/RectF android/graphics/Region android/graphics/drawable/Icon android/media/AudioAttributes android/media/AudioFormat android/net/DhcpInfo android/net/NetworkRequest android/net/wifi/WifiInfo android/os/LocaleList android/os/VibrationEffect \
        android/text/ParcelableSpan android/util/SizeF android/view/InputEvent android/view/Surface android/view/WindowManager$LayoutParams"),
    ("android/text/ParcelableSpan", "android/text/style/AbsoluteSizeSpan android/text/style/AlignmentSpan$Standard android/text/style/BulletSpan android/text/style/LeadingMarginSpan$Standard android/text/style/QuoteSpan android/text/style/TypefaceSpan android/text/style/URLSpan"),
    ("android/text/GetChars", "android/text/Editable android/text/SpannableString android/text/SpannableStringBuilder android/text/SpannedString"), ("android/text/style/MetricAffectingSpan", "android/text/style/ReplacementSpan"),
    ("android/graphics/drawable/Drawable$Callback", "android/view/View android/graphics/drawable/AdaptiveIconDrawable android/graphics/drawable/LayerDrawable"), ("android/view/KeyEvent$Callback", "android/view/View"), ("android/widget/Adapter", "android/widget/ListAdapter android/widget/SpinnerAdapter"),
    ("java/util/AbstractQueue", "java/util/PriorityQueue java/util/concurrent/ArrayBlockingQueue java/util/concurrent/ConcurrentLinkedQueue java/util/concurrent/LinkedBlockingDeque java/util/concurrent/LinkedBlockingQueue java/util/concurrent/SynchronousQueue"), ("java/util/AbstractSequentialList", "java/util/LinkedList"),
    ("java/util/concurrent/AbstractExecutorService", "java/util/concurrent/ThreadPoolExecutor"), ("java/util/concurrent/ExecutorService", "java/util/concurrent/AbstractExecutorService"), ("java/lang/IncompatibleClassChangeError", "java/lang/IllegalAccessError java/lang/InstantiationError"),
];
/// Goes over the tables when all of them are there.
pub fn complete(g: &mut Registry) {
    for (also, names) in ALSO { for n in names.split_whitespace() { if let Some(d) = g.map.get_mut(n) { if !d.ifaces.contains(also) { d.ifaces.push(also) } } } }
    // Made as classes, because their objects have no other one.
    for n in ["java/util/stream/Stream", "java/util/stream/IntStream", "java/util/stream/LongStream", "java/util/stream/DoubleStream", "android/util/AttributeSet", "android/view/WindowInsetsController"] { if let Some(d) = g.map.get_mut(n) { d.interface = true } }
    if let Some(d) = g.map.get_mut("java/util/concurrent/AbstractExecutorService") { (d.interface, d.sup) = (false, "java/lang/Object") }
}

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let noted: Methods = &[
        ("getAnnotation", |vm, a, _| annotation(vm, r(a[0]), a[1], true)), ("getDeclaredAnnotation", |vm, a, _| annotation(vm, r(a[0]), a[1], false)), ("isAnnotationPresent", |vm, a, _| z(annotation(vm, r(a[0]), a[1], true)? != 0)),
        ("getAnnotations", all_annotations), ("getDeclaredAnnotations", all_annotations),
    ];

    g.def("java/lang/Class", ob, "java/io/Serializable java/lang/reflect/GenericDeclaration java/lang/reflect/Type", "", &[
        ("getName", |vm, a, _| { let s = vm.java_name(cls(vm, a[0])); o(vm.str(&s)) }), ("getTypeName", |vm, a, _| { let s = type_name(vm, cls(vm, a[0])); o(vm.str(&s)) }), ("getSimpleName", |vm, a, _| { let c = cls(vm, a[0]); let s = simple_name(vm, c); o(vm.str(&s)) }),
        ("getCanonicalName", |vm, a, _| { let c = cls(vm, a[0]); let s = canonical_name(vm, c, 0); text(vm, s) }), ("getPackageName", |vm, a, _| { let mut c = cls(vm, a[0]); while is_array(vm, c) { c = vm.classes[c as usize].elem } let s = package_name(vm, c).unwrap_or("java.lang".into()); o(vm.str(&s)) }),
        ("descriptorString", |vm, a, _| { let s = vm.classes[cls(vm, a[0]) as usize].name.to_string(); o(vm.str(&s)) }), ("toString", |vm, a, _| { let s = class_text(vm, cls(vm, a[0])); o(vm.str(&s)) }), ("toGenericString", java_text), ("hashCode", |_, a, _| i(a[0] as i32)),
        ("isInstance", |vm, a, _| { let c = cls(vm, a[0]); z(a[1] != 0 && vm.is_sub(vm.class_of(r(a[1])), c)) }), ("isAssignableFrom", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("cls == null")) } let (c, d) = (cls(vm, a[0]), cls(vm, a[1])); z(c == d || !is_primitive(vm, d) && vm.is_sub(d, c)) }),
        ("isInterface", |vm, a, _| z(is_interface(vm, cls(vm, a[0])))), ("isArray", |vm, a, _| z(is_array(vm, cls(vm, a[0])))), ("isPrimitive", |vm, a, _| z(is_primitive(vm, cls(vm, a[0])))),
        ("isEnum", |vm, a, _| { let c = cls(vm, a[0]); let e = vm.class("Ljava/lang/Enum;"); z(vm.classes[c as usize].sup == e && (vm.classes[c as usize].native.is_some() || modifiers(vm, c) & ENUM != 0)) }),
        ("isAnnotation", |vm, a, _| { let c = cls(vm, a[0]); z(modifiers(vm, c) & 0x2000 != 0) }), ("isSynthetic", |vm, a, _| { let c = cls(vm, a[0]); z(modifiers(vm, c) & SYNTHETIC != 0) }), ("desiredAssertionStatus", |_, _, _| z(false)), ("getModifiers", |vm, a, _| { let c = cls(vm, a[0]); i(modifiers(vm, c) as i32) }),
        ("isAnonymousClass", |vm, a, _| { let c = cls(vm, a[0]); z(anonymous(vm, c)) }), ("isLocalClass", |vm, a, _| { let c = cls(vm, a[0]); z(inner(vm, c).is_some_and(|i| i.0.is_some()) && owner(vm, c) == 0) }), ("isMemberClass", |vm, a, _| { let c = cls(vm, a[0]); z(!anonymous(vm, c) && owner(vm, c) != 0) }),
        ("getSuperclass", |vm, a, _| { let c = cls(vm, a[0]); let s = supers(vm, c).0; class_or_null(vm, s) }), ("getInterfaces", |vm, a, _| { let c = cls(vm, a[0]); let v = supers(vm, c).1; classes(vm, v) }), ("getGenericSuperclass", generic_supers), ("getGenericInterfaces", generic_supers), ("getTypeParameters", type_variables),
        ("getComponentType", |vm, a, _| { let c = vm.classes[cls(vm, a[0]) as usize].elem; class_or_null(vm, c) }), ("componentType", |vm, a, _| { let c = vm.classes[cls(vm, a[0]) as usize].elem; class_or_null(vm, c) }), ("arrayType", |vm, a, _| { let n = format!("[{}", vm.classes[cls(vm, a[0]) as usize].name); o(class_ref(vm, &n)) }),
        ("getDeclaringClass", |vm, a, _| { let c = cls(vm, a[0]); let k = if anonymous(vm, c) { 0 } else { owner(vm, c) }; class_or_null(vm, k) }), ("getEnclosingClass", |vm, a, _| { let c = cls(vm, a[0]); let k = enclosing(vm, c); class_or_null(vm, k) }),
        ("getEnclosingMethod", |vm, a, _| { let c = cls(vm, a[0]); match enclosing_method(vm, c) { Some((_, m)) if &*m.info.name != "<init>" => o(new_method(vm, m)), _ => NOTHING } }), ("getEnclosingConstructor", |vm, a, _| { let c = cls(vm, a[0]); match enclosing_method(vm, c) { Some((_, m)) if &*m.info.name == "<init>" => o(new_method(vm, m)), _ => NOTHING } }),
        ("getDeclaredClasses", |vm, a, _| { let c = cls(vm, a[0]); let p = place_of(vm, c, Of::Class); let v = listed(vm, p, "MemberClasses"); classes(vm, v) }),
        ("getClasses", |vm, a, _| { let c = cls(vm, a[0]); let mut v = vec![]; for k in family(vm, c) { let p = place_of(vm, k, Of::Class); for i in listed(vm, p, "MemberClasses") { if modifiers(vm, i) & 1 != 0 && !v.contains(&i) { v.push(i) } } } classes(vm, v) }),
        ("getPackage", |vm, a, _| { let c = cls(vm, a[0]); let Some(n) = package_name(vm, c).filter(|n| !n.is_empty()) else { return NOTHING }; let (p, n) = (vm.new("java/lang/Package", Data::None), vm.str(&n)); vm.set(p, "name", n as u64); o(p) }),
        ("forName", |vm, a, m| { let c = load_class(vm, r(a[0]))?; if m.argc() < 2 || a[1] != 0 { vm.init_class(c)? } o(vm.class_object(c)) }), ("newInstance", new_plain),
        ("cast", |vm, a, _| { let c = cls(vm, a[0]); if a[1] != 0 && !vm.is_sub(vm.class_of(r(a[1])), c) { let t = format!("Cannot cast {} to {}", vm.class_name(r(a[1])), vm.java_name(c)); return Err(vm.throw("java/lang/ClassCastException", &t)) } Ok(a[1]) }),
        ("asSubclass", |vm, a, _| { let (c, of) = (cls(vm, a[0]), cls(vm, a[1])); if vm.is_sub(c, of) { Ok(a[0]) } else { let t = class_text(vm, c); Err(vm.throw("java/lang/ClassCastException", &t)) } }),
        ("getEnumConstants", |vm, a, _| { let c = cls(vm, a[0]); enum_constants(vm, c) }),
        ("getMethod", get_method), ("getDeclaredMethod", get_method), ("getConstructor", get_method), ("getDeclaredConstructor", get_method), ("getMethods", all_methods), ("getDeclaredMethods", all_methods), ("getConstructors", all_methods), ("getDeclaredConstructors", all_methods),
        ("getField", get_field), ("getDeclaredField", get_field), ("getFields", all_fields), ("getDeclaredFields", all_fields),
        ("getClassLoader", |vm, a, _| { let c = cls(vm, a[0]); if is_primitive(vm, c) { return NOTHING } let mut e = c; while is_array(vm, e) { e = vm.classes[e as usize].elem } o(if vm.built_in(e) { crate::ui::single(vm, "java/lang/BootClassLoader") } else { loader(vm) }) }),
        ("getResourceAsStream", |vm, a, _| { let n = vm.s(r(a[1])); let n = match n.strip_prefix('/') { Some(n) => n.to_string(), None => { let p = package_name(vm, cls(vm, a[0])).unwrap_or_default().replace('.', "/"); if p.is_empty() { n } else { format!("{p}/{n}") } } }; resource(vm, &n) }),
        ("getSigners", |_, _, _| NOTHING), ("getProtectionDomain", |_, _, _| NOTHING),
    ]);
    g.add("java/lang/Class", noted);
    g.def("java/lang/Package", ob, "java/lang/reflect/AnnotatedElement", "name", &[
        ("getName", |vm, a, _| Ok(vm.get(r(a[0]), "name"))), ("toString", |vm, a, _| { let s = format!("package {}", vm.s(r(vm.get(r(a[0]), "name")))); o(vm.str(&s)) }), ("hashCode", |vm, a, _| { let n = vm.get(r(a[0]), "name"); i(vm.hash(r(n))?) }),
        ("equals", |vm, a, _| { let same = a[1] != 0 && vm.class_of(r(a[0])) == vm.class_of(r(a[1])) && vm.text16(r(vm.get(r(a[0]), "name"))) == vm.text16(r(vm.get(r(a[1]), "name"))); z(same) }),
        ("getImplementationVersion", |_, _, _| NOTHING), ("getImplementationTitle", |_, _, _| NOTHING), ("getImplementationVendor", |_, _, _| NOTHING), ("getSpecificationVersion", |_, _, _| NOTHING), ("getSpecificationTitle", |_, _, _| NOTHING), ("getSpecificationVendor", |_, _, _| NOTHING), ("isSealed", |_, _, _| z(false)),
        ("getAnnotation", package_annotation), ("getDeclaredAnnotation", package_annotation), ("getAnnotations", package_annotation), ("getDeclaredAnnotations", package_annotation),
    ]);
    fn package_annotation(vm: &mut Vm, a: &[u64], m: &Method) -> R {
        // They are on a class with a name that no program could give.
        let n = format!("{}.package-info", vm.s(r(vm.get(r(a[0]), "name"))));
        let one = m.argc() == 1;
        match by_name(vm, &n) { Some(c) => { let x = vm.class_object(c) as u64; if one { annotation(vm, r(x), a[1], false) } else { all_annotations(vm, &[x], m) } } None if one => NOTHING, None => annotation_array(vm, vec![]) }
    }
    g.def("java/lang/ClassLoader", ob, "", "parent", &[
        ("<init>", |vm, a, m| { let p = if m.p(0) == "Ljava/lang/ClassLoader;" { a[1] } else { loader(vm) as u64 }; vm.set(r(a[0]), "parent", p); NOTHING }),
        ("loadClass", |vm, a, _| {
            if a[1] == 0 { return Err(vm.npe("name == null")) }
            let n = vm.s(r(a[1]));
            match by_name(vm, &n) { Some(c) => o(vm.class_object(c)), None => vm.call_out(&[r(a[0]), r(a[1])], |vm| vm.call(r(a[0]), "findClass(Ljava/lang/String;)Ljava/lang/Class;", &[a[1]])) }
        }),
        ("findClass", |vm, a, _| { let c = load_class(vm, r(a[1]))?; o(vm.class_object(c)) }), ("findLoadedClass", |vm, a, _| { let n = vm.s(r(a[1])); match by_name(vm, &n) { Some(c) => o(vm.class_object(c)), None => NOTHING } }),
        ("getSystemClassLoader", |vm, _, _| o(loader(vm))), ("getParent", |vm, a, _| Ok(vm.get(r(a[0]), "parent"))), ("getResourceAsStream", |vm, a, _| { let n = vm.s(r(a[1])); resource(vm, &n) }), ("getResources", |vm, _, _| { let v = vm.list_of(vec![]); util::iterator(vm, v) }),
    ]);
    g.def("java/lang/BootClassLoader", "java/lang/ClassLoader", "", "", &[]);
    g.def("dalvik/system/BaseDexClassLoader", "java/lang/ClassLoader", "", "", &[("toString", |vm, a, _| { let s = format!("{}[DexPathList[[zip file \"/data/app/{}/base.apk\"]]]", vm.class_name(r(a[0])), vm.ui.package); o(vm.str(&s)) }), ("getParent", |vm, _, _| o(crate::ui::single(vm, "java/lang/BootClassLoader")))]);
    g.same("dalvik/system/PathClassLoader dalvik/system/DexClassLoader", "dalvik/system/BaseDexClassLoader", "");
    g.def("java/util/ServiceLoader", ob, "java/lang/Iterable", "", &[("load", |vm, _, _| o(vm.new("java/util/ServiceLoader", Data::None))), ("iterator", |vm, _, _| { let v = vm.list_of(vec![]); util::iterator(vm, v) })]);

    g.def("java/lang/reflect/AccessibleObject", ob, "java/lang/reflect/AnnotatedElement", "ok", &[
        ("setAccessible(Z)", |vm, a, _| { vm.set(r(a[0]), "ok", a[1]); NOTHING }), ("setAccessible", |vm, a, _| { for x in given_objects(vm, a[0]) { if x != 0 { vm.set(x, "ok", a[1]) } } NOTHING }), ("trySetAccessible", |vm, a, _| { vm.set(r(a[0]), "ok", 1); z(true) }), ("isAccessible", |vm, a, _| z(vm.get(r(a[0]), "ok") != 0)),
        ("canAccess", |vm, a, _| { let (c, f) = match (method(vm, r(a[0])), field(vm, r(a[0]))) { (Some(m), _) => (m.class, m.flags), (_, Some(f)) => (f.class, f.flags), _ => (0, 0) }; z(allowed(vm, r(a[0]), c, f, r(a[1]), "").is_ok()) }),
        ("getDeclaringClass", |vm, a, _| declaring(vm, r(a[0]))), ("isSynthetic", |vm, a, _| bit(vm, a[0], SYNTHETIC)), ("toString", java_text), ("toGenericString", java_text),
        // 0x20000 is what the DEX format has for a synchronized method; 0x20 would mean that the machine has to lock.
        ("getModifiers", |vm, a, _| i(match (method(vm, r(a[0])), field(vm, r(a[0]))) { (Some(m), _) => m.flags & 0xffff | m.flags >> 12 & 0x20, (_, Some(f)) => f.flags, _ => 0 } as i32)),
    ]);
    fn given_objects(vm: &Vm, x: u64) -> Vec<Ref> { match vm.d(r(x)) { Data::Refs(v) => v.clone(), _ => vec![] } }
    g.add("java/lang/reflect/AccessibleObject", noted);
    g.def("java/lang/reflect/Executable", "java/lang/reflect/AccessibleObject", "java/lang/reflect/Member java/lang/reflect/GenericDeclaration", "", &[
        ("getParameterTypes", |vm, a, _| { let m = the_method(vm, a[0])?; let v = m.info.params.iter().map(|p| vm.class(p)).collect(); classes(vm, v) }), ("getParameterCount", |vm, a, _| { let m = the_method(vm, a[0])?; i(m.argc() as i32) }), ("getExceptionTypes", |vm, a, _| { let v = thrown(vm, r(a[0])); classes(vm, v) }),
        ("getTypeParameters", type_variables), ("getGenericParameterTypes", generic_types), ("getGenericExceptionTypes", generic_types), ("getParameters", parameters), ("getParameterAnnotations", parameter_annotations), ("isVarArgs", |vm, a, _| bit(vm, a[0], 0x80)),
    ]);
    g.def("java/lang/reflect/Method", "java/lang/reflect/Executable", "", "", &[
        ("invoke", invoke), ("getName", |vm, a, _| { let m = the_method(vm, a[0])?; o(vm.str(&m.info.name)) }), ("getReturnType", |vm, a, _| { let m = the_method(vm, a[0])?; o(class_ref(vm, &m.info.ret)) }), ("getGenericReturnType", generic_types), ("getDefaultValue", default_value), ("isBridge", |vm, a, _| bit(vm, a[0], 0x40)),
        ("isDefault", |vm, a, _| { let m = the_method(vm, a[0])?; z(m.flags & (ABSTRACT | STATIC | 1) == 1 && is_interface(vm, m.class)) }),
        ("equals", |vm, a, _| z(matches!((method(vm, r(a[0])), method(vm, r(a[1]))), (Some(x), Some(y)) if x.class == y.class && x.sig == y.sig))), ("hashCode", |vm, a, _| { let m = the_method(vm, a[0])?; i(hash_of(&vm.java_name(m.class)) ^ hash_of(&m.info.name)) }),
    ]);
    g.def("java/lang/reflect/Constructor", "java/lang/reflect/Executable", "", "", &[
        ("newInstance", new_instance), ("getName", |vm, a, _| { let m = the_method(vm, a[0])?; let s = vm.java_name(m.class); o(vm.str(&s)) }),
        ("equals", |vm, a, _| z(matches!((method(vm, r(a[0])), method(vm, r(a[1]))), (Some(x), Some(y)) if x.class == y.class && x.sig == y.sig))), ("hashCode", |vm, a, _| { let m = the_method(vm, a[0])?; i(hash_of(&vm.java_name(m.class))) }),
    ]);
    g.def("java/lang/reflect/Field", "java/lang/reflect/AccessibleObject", "java/lang/reflect/Member", "", &[
        ("getName", |vm, a, _| { let n = field(vm, r(a[0])).map(|f| f.name.to_string()); text(vm, n) }), ("getType", |vm, a, _| { let t = field(vm, r(a[0])).map(|f| f.ty.clone()).unwrap_or_default(); o(class_ref(vm, &t)) }), ("getGenericType", generic_field), ("isEnumConstant", |vm, a, _| bit(vm, a[0], ENUM)),
        ("get", field_get), ("getBoolean", field_get), ("getByte", field_get), ("getChar", field_get), ("getShort", field_get), ("getInt", field_get), ("getLong", field_get), ("getFloat", field_get), ("getDouble", field_get),
        ("set", field_set), ("setBoolean", field_set), ("setByte", field_set), ("setChar", field_set), ("setShort", field_set), ("setInt", field_set), ("setLong", field_set), ("setFloat", field_set), ("setDouble", field_set),
        ("equals", |vm, a, _| z(matches!((field(vm, r(a[0])), field(vm, r(a[1]))), (Some(x), Some(y)) if x.class == y.class && x.name == y.name && x.ty == y.ty))), ("hashCode", |vm, a, _| i(field(vm, r(a[0])).map_or(0, |f| hash_of(&vm.java_name(f.class)) ^ hash_of(&f.name)))),
    ]);
    g.def("java/lang/reflect/Array", ob, "", "", &[
        ("newInstance", new_array), ("getLength", |vm, a, _| { element(vm, r(a[0]))?; i(array_len(vm.d(r(a[0]))) as i32) }),
        ("get", array_get), ("getBoolean", array_get), ("getByte", array_get), ("getChar", array_get), ("getShort", array_get), ("getInt", array_get), ("getLong", array_get), ("getFloat", array_get), ("getDouble", array_get),
        ("set", array_set), ("setBoolean", array_set), ("setByte", array_set), ("setChar", array_set), ("setShort", array_set), ("setInt", array_set), ("setLong", array_set), ("setFloat", array_set), ("setDouble", array_set),
    ]);
    g.add("java/lang/reflect/InvocationTargetException", &[("getTargetException", |vm, a, _| Ok(vm.get(r(a[0]), "cause")))]);
    g.add("java/lang/Enum", &[
        // What the compiler gives every enum of an app, for those that Azzroid has.
        ("values", |vm, _, m| { let c = vm.class(m.info.ret.strip_prefix('[').unwrap_or(OBJECT)); enum_constants(vm, c) }), ("valueOf(Ljava/lang/String;)", |vm, a, m| { let c = vm.class(&m.info.ret); value_of(vm, c, a[0]) }),
        ("valueOf", |vm, a, _| { let c = cls(vm, a[0]); value_of(vm, c, a[1]) }),
    ]);
    g.add("java/lang/Thread", &[("getContextClassLoader", |vm, _, _| o(loader(vm)))]);

    // For library/src/azz/reflect, java/lang/reflect/Proxy, java/lang/invoke and sun/misc/Unsafe.
    g.def("azz/Mirror", ob, "", "", &[
        ("bounds", |vm, a, _| { let s = vm.s(r(a[1])); generics(vm, r(a[0]), &bounds(&s)) }),
        ("proxy", proxy_class), ("isProxy", |vm, a, _| z({ let k = &vm.classes[cls(vm, a[0]) as usize]; k.dex.is_none() && k.native.is_none() && k.sup != 0 && &*vm.classes[k.sup as usize].name == "Ljava/lang/reflect/Proxy;" })),
        ("object", |vm, a, _| { result(vm, a[0], r(a[1]))?; Ok(a[1]) }), ("bits", |vm, a, _| result(vm, a[0], r(a[1]))),
        // The top frame is the one that asks, below it is the one it asks about.
        ("caller", |vm, _, _| { let c = vm.th.frames.iter().rev().nth(1).map_or(0, |f| f.m.class); class_or_null(vm, c) }),
        ("special", special), ("allocate", allocate), ("offset", offset), ("size", |vm, a, _| i(vm.classes[cls(vm, a[0]) as usize].name.strip_prefix('[').map_or(0, |e| size_of(e) as i32))),
        ("get", |vm, a, _| peek(vm, a[0], a[1], width(a[2]))), ("getObject", |vm, a, _| peek(vm, a[0], a[1], 0)),
        ("put", |vm, a, _| poke(vm, a[0], a[1], width(a[2]), a[3])), ("putObject", |vm, a, _| poke(vm, a[0], a[1], 0, a[2])),
        ("swap", |vm, a, _| swap(vm, a[0], a[1], width(a[2]), a[3], a[4])), ("swapObject", |vm, a, _| swap(vm, a[0], a[1], 0, a[2], a[3])),
    ]);
}
/// The bounds of a type variable, ":Ljava/lang/Object;:Ljava/util/List<TT;>;", as separate types.
fn bounds(s: &str) -> Vec<&str> { let (mut v, mut t) = (vec![], s); while let Some(b) = t.strip_prefix(':') { let n = type_len(b).unwrap_or(0); if n > 0 { v.push(&b[..n]) } t = &b[n..] } v }
