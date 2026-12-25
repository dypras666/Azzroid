//! android.content, android.os and android.util: contexts, intents, settings, resources and the small tools.
use super::drawable as dr;
use super::widget::*;
use super::*;

// ---- bundles and maps of extras ----------------------------------------------------------------

/// The map inside a Bundle, Intent or settings object, made when it is first wanted.
pub fn inner(vm: &mut Vm, x: Ref) -> Ref { let mut m = r(vm.get(x, "m")); if m == 0 { m = vm.new("java/util/LinkedHashMap", Data::None); util::map(vm, m); vm.set(x, "m", m as u64) } m }
fn put(vm: &mut Vm, a: &[u64], m: &Method) -> Result<(), Stop> { let k = inner(vm, r(a[0])); let v = if m.p(1).len() == 1 { let t = m.p(1).to_string(); vm.boxed(&t, a[2]) } else { r(a[2]) }; util::map_put(vm, k, r(a[1]), v)?; Ok(()) }
/// Read a value of the type that the method returns, or the default given as its last argument.
fn get(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let k = inner(vm, r(a[0]));
    let v = util::map_get(vm, k, r(a[1]))?.unwrap_or(0);
    let ret = m.info.ret.to_string();
    let def = if m.argc() > 1 && m.p(1) == ret { a[2] } else { 0 };
    if ret.len() == 1 { return Ok(match vm.d(v) { Data::Boxed(b) if v != 0 && prim(vm, v) == ret => *b, _ => def }) }
    if v == 0 { return Ok(def) }
    let ok = match &*ret { "Ljava/lang/String;" => matches!(vm.d(v), Data::Str(_)), "Ljava/lang/Object;" | "Landroid/os/Parcelable;" | "Ljava/io/Serializable;" => true, t if t.starts_with('[') => vm.class_name(v).starts_with('['), _ => true };
    Ok(if ok { v as u64 } else { def })
}
/// The letter of a boxed value's type.
fn prim(vm: &Vm, v: Ref) -> &'static str { match vm.native_base(vm.class_of(v)) { "java/lang/Integer" => "I", "java/lang/Long" => "J", "java/lang/Float" => "F", "java/lang/Double" => "D", "java/lang/Boolean" => "Z", "java/lang/Short" => "S", "java/lang/Byte" => "B", "java/lang/Character" => "C", _ => "" } }
const BUNDLE: Methods = &[
    ("<init>", |vm, a, m| { if m.argc() == 1 && a[1] != 0 && m.p(0) != "I" && !m.p(0).contains("ClassLoader") { let (f, t) = (inner(vm, r(a[1])), inner(vm, r(a[0]))); for (k, v) in util::pairs(vm, f)? { util::map_put(vm, t, k, v)?; } } NOTHING }),
    ("putAll", |vm, a, _| { let (f, t) = (inner(vm, r(a[1])), inner(vm, r(a[0]))); for (k, v) in util::pairs(vm, f)? { util::map_put(vm, t, k, v)?; } NOTHING }), ("containsKey", |vm, a, _| { let m = inner(vm, r(a[0])); z(util::map_get(vm, m, r(a[1]))?.is_some()) }), ("remove", |vm, a, _| { let m = inner(vm, r(a[0])); util::map_del(vm, m, r(a[1]))?; NOTHING }), ("clear", |vm, a, _| { let m = inner(vm, r(a[0])); util::map(vm, m).clear(); NOTHING }), ("isEmpty", |vm, a, _| { let m = inner(vm, r(a[0])); z(util::map(vm, m).live == 0) }), ("size", |vm, a, _| { let m = inner(vm, r(a[0])); i(util::map(vm, m).live as i32) }), ("keySet", |vm, a, _| { let m = inner(vm, r(a[0])); vm.call(m, "keySet()Ljava/util/Set;", &[]) }),
    ("setClassLoader", |_, _, _| NOTHING), ("deepCopy", |_, a, _| Ok(a[0])), ("clone", |_, a, _| Ok(a[0])), ("toString", |vm, a, _| { let m = inner(vm, r(a[0])); let s = format!("Bundle[{}]", vm.to_s(m)?); o(vm.str(&s)) }),
];

// ---- intents -----------------------------------------------------------------------------------

pub fn extras(vm: &mut Vm, x: Ref) -> Ref { let mut b = r(vm.get(x, "ex")); if b == 0 { b = vm.new("android/os/Bundle", Data::None); vm.set(x, "ex", b as u64) } b }
fn component(vm: &mut Vm, x: Ref, class: Ref) { let c = vm.new("android/content/ComponentName", Data::None); let p = vm.ui.package.clone(); let p = vm.str(&p); vm.set(c, "pkg", p as u64); vm.set(c, "cls", class as u64); vm.set(x, "comp", c as u64) }
fn class_text(vm: &mut Vm, c: u64) -> Ref { let n = match vm.d(r(c)) { Data::Class(c) => vm.java_name(*c), _ => String::new() }; vm.str(&n) }
/// The class an intent names, or an empty text.
pub fn target(vm: &Vm, x: Ref) -> String { let c = r(vm.get(x, "comp")); if c == 0 { String::new() } else { vm.opt(r(vm.get(c, "cls"))).map_or(String::new(), |n| vm.ui.full_name(&n)) } }
macro_rules! store { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); Ok(a[0]) } } }
macro_rules! load { ($f:literal) => { |vm, a, _| Ok(vm.get(r(a[0]), $f)) } }
const INTENT: Methods = &[
    ("<init>", |vm, a, m| { let x = r(a[0]); match m.argc() { 1 if m.p(0) == "Landroid/content/Intent;" => { copy_intent(vm, r(a[1]), x)?; } 1 => vm.set(x, "act", a[1]), 2 if m.p(0) == "Ljava/lang/String;" => { vm.set(x, "act", a[1]); vm.set(x, "data", a[2]) } 2 => { let n = class_text(vm, a[2]); component(vm, x, n) } 4 => { vm.set(x, "act", a[1]); vm.set(x, "data", a[2]); let n = class_text(vm, a[4]); component(vm, x, n) } _ => {} } NOTHING }),
    ("setClass", |vm, a, _| { let n = class_text(vm, a[2]); component(vm, r(a[0]), n); Ok(a[0]) }), ("setClassName", |vm, a, _| { component(vm, r(a[0]), r(a[2])); Ok(a[0]) }), ("setComponent", store!("comp")), ("getComponent", load!("comp")), ("setPackage", store!("pkg")), ("getPackage", load!("pkg")), ("setAction", store!("act")), ("getAction", load!("act")), ("setData", store!("data")), ("getData", load!("data")), ("setType", store!("type")), ("getType", load!("type")), ("setDataAndType", |vm, a, _| { vm.set(r(a[0]), "data", a[1]); vm.set(r(a[0]), "type", a[2]); Ok(a[0]) }), ("getDataString", |vm, a, _| { let d = r(vm.get(r(a[0]), "data")); if d == 0 { NOTHING } else { Ok(vm.get(d, "s")) } }), ("getScheme", |vm, a, _| { let d = r(vm.get(r(a[0]), "data")); if d == 0 { NOTHING } else { vm.call(d, "getScheme()Ljava/lang/String;", &[]) } }),
    ("addFlags", |vm, a, _| { let f = vm.get(r(a[0]), "flags") | a[1]; vm.set(r(a[0]), "flags", f); Ok(a[0]) }), ("setFlags", store!("flags")), ("getFlags", load!("flags")), ("addCategory", |vm, a, _| { let mut l = vm.get(r(a[0]), "cats"); if l == 0 { l = vm.new("java/util/LinkedHashSet", Data::None) as u64; util::map(vm, r(l)); vm.set(r(a[0]), "cats", l) } util::map_put(vm, r(l), r(a[1]), 0)?; Ok(a[0]) }), ("getCategories", load!("cats")), ("hasCategory", |vm, a, _| { let l = r(vm.get(r(a[0]), "cats")); z(l != 0 && util::map_get(vm, l, r(a[1]))?.is_some()) }), ("setClipData", store!("clip")), ("getClipData", load!("clip")),
    ("putExtra", |vm, a, m| { let b = extras(vm, r(a[0])); put(vm, &[b as u64, a[1], a[2]], m)?; Ok(a[0]) }), ("putStringArrayListExtra", |vm, a, m| { let b = extras(vm, r(a[0])); put(vm, &[b as u64, a[1], a[2]], m)?; Ok(a[0]) }), ("putParcelableArrayListExtra", |vm, a, m| { let b = extras(vm, r(a[0])); put(vm, &[b as u64, a[1], a[2]], m)?; Ok(a[0]) }), ("putIntegerArrayListExtra", |vm, a, m| { let b = extras(vm, r(a[0])); put(vm, &[b as u64, a[1], a[2]], m)?; Ok(a[0]) }), ("putExtras", |vm, a, m| { let b = extras(vm, r(a[0])); if a[1] != 0 { let from = if m.p(0).contains("Intent") { extras(vm, r(a[1])) } else { r(a[1]) }; let (f, t) = (inner(vm, from), inner(vm, b)); for (k, v) in util::pairs(vm, f)? { util::map_put(vm, t, k, v)?; } } Ok(a[0]) }), ("replaceExtras", |vm, a, _| { vm.set(r(a[0]), "ex", a[1]); Ok(a[0]) }),
    ("getExtras", load!("ex")), ("hasExtra", |vm, a, _| { let b = r(vm.get(r(a[0]), "ex")); if b == 0 { return z(false) } let m = inner(vm, b); z(util::map_get(vm, m, r(a[1]))?.is_some()) }), ("removeExtra", |vm, a, _| { let b = extras(vm, r(a[0])); let m = inner(vm, b); util::map_del(vm, m, r(a[1]))?; NOTHING }),
    ("createChooser", |vm, a, _| { let x = vm.new("android/content/Intent", Data::None); let s = vm.str("android.intent.action.CHOOSER"); vm.set(x, "act", s as u64); vm.set(x, "clip", a[0]); o(x) }), ("resolveActivity", |vm, a, _| { let t = app::resolve(vm, r(a[0])); if t.is_empty() { return NOTHING } let n = vm.str(&t); let x = r(a[0]); let old = vm.get(x, "comp"); component(vm, x, n); let c = vm.get(x, "comp"); vm.set(x, "comp", old); Ok(c) }), ("cloneFilter", |_, a, _| Ok(a[0])), ("clone", |vm, a, _| { let x = vm.new("android/content/Intent", Data::None); copy_intent(vm, r(a[0]), x)?; o(x) }), ("filterEquals", |vm, a, _| z(a[0] == a[1] || target(vm, r(a[0])) == target(vm, r(a[1])))), ("toString", |vm, a, _| { let s = format!("Intent {{ act={} cmp={} }}", vm.opt(r(vm.get(r(a[0]), "act"))).unwrap_or_default(), target(vm, r(a[0]))); o(vm.str(&s)) }),
];
fn copy_intent(vm: &mut Vm, f: Ref, t: Ref) -> Result<(), Stop> { if f == 0 { return Ok(()) } for n in ["act", "data", "type", "pkg", "comp", "flags", "cats", "clip"] { let v = vm.get(f, n); vm.set(t, n, v) } if vm.get(f, "ex") != 0 { let (x, y) = (extras(vm, f), extras(vm, t)); let (x, y) = (inner(vm, x), inner(vm, y)); for (k, v) in util::pairs(vm, x)? { util::map_put(vm, y, k, v)?; } } Ok(()) }
fn extra_get(vm: &mut Vm, a: &[u64], m: &Method) -> R { let b = r(vm.get(r(a[0]), "ex")); if b == 0 { return Ok(if m.argc() > 1 && m.p(1) == &*m.info.ret { a[2] } else { 0 }) } let mut c = a.to_vec(); c[0] = b as u64; get(vm, &c, m) }

// ---- addresses ---------------------------------------------------------------------------------

pub fn uri(vm: &mut Vm, s: &str) -> Ref { let u = vm.new("android/net/Uri", Data::None); let s = vm.str(s); vm.set(u, "s", s as u64); u }
fn uri_text(vm: &Vm, u: u64) -> String { vm.s(r(vm.get(r(u), "s"))) }
/// scheme, authority, path, query, fragment
fn split(s: &str) -> (Option<&str>, Option<&str>, &str, Option<&str>, Option<&str>) {
    let (s, frag) = match s.split_once('#') { Some((a, b)) => (a, Some(b)), None => (s, None) };
    let (scheme, rest) = match s.split_once(':') { Some((a, b)) if !a.is_empty() && a.chars().all(|c| c.is_ascii_alphanumeric() || "+-.".contains(c)) => (Some(a), b), _ => (None, s) };
    let (rest, q) = match rest.split_once('?') { Some((a, b)) => (a, Some(b)), None => (rest, None) };
    let (auth, path) = match rest.strip_prefix("//") { Some(x) => { let e = x.find('/').unwrap_or(x.len()); (Some(&x[..e]), &x[e..]) } None => (None, rest) };
    (scheme, auth, path, q, frag)
}
fn some(vm: &mut Vm, s: Option<String>) -> R { match s { Some(s) => o(vm.str(&s)), None => NOTHING } }
fn encode(s: &str, keep: &str) -> String { let mut o = String::new(); for b in s.bytes() { if b.is_ascii_alphanumeric() || b"_-!.~'()*".contains(&b) || keep.as_bytes().contains(&b) { o.push(b as char) } else { o += &format!("%{b:02X}") } } o }
/// What an address points to, if it is a file of the app's.
pub fn uri_bytes(vm: &mut Vm, u: Ref) -> Option<Vec<u8>> {
    if u == 0 { return None }
    let s = uri_text(vm, u as u64);
    let (scheme, auth, path, ..) = split(&s);
    let path = io::percent(path, false);
    match scheme {
        None | Some("file") => { if let Some(p) = path.strip_prefix("/android_asset/") { return vm.ui.zip.read(&format!("assets/{p}")) } std::fs::read(io::real(vm, &path)?).ok() }
        Some("android.resource") => { let _ = auth; let p = resource(vm, &path)?; vm.ui.zip.read(&p) }
        _ => None,
    }
}
/// The file of the package that such an address means: a number, or a kind and a name.
fn resource(vm: &Vm, path: &str) -> Option<String> { let t = path.trim_start_matches('/'); let id = t.parse().ok().or_else(|| vm.ui.table.id(t))?; vm.ui.res_text(id) }
/// A part of the package as an AssetFileDescriptor, which is possible for what is stored there as it is.
fn stored(vm: &mut Vm, n: &str) -> R {
    let Some((file, at, len)) = vm.ui.zip.stored(n) else { let s = if vm.ui.zip.has(n) { "This file can not be opened as a file descriptor; it is probably compressed" } else { n.trim_start_matches("assets/") }; return Err(vm.throw("java/io/FileNotFoundException", s)) };
    let f = vm.new_fd(crate::net::Fd { file: file.into(), net: None });
    let c = vm.class("Landroid/os/ParcelFileDescriptor;");
    let p = vm.construct(c, "<init>(Ljava/io/FileDescriptor;)V", &[f as u64])?;
    descriptor(vm, p, at, len as i64)
}
fn descriptor(vm: &mut Vm, p: Ref, at: u64, len: i64) -> R { let c = vm.class("Landroid/content/res/AssetFileDescriptor;"); o(vm.construct(c, "<init>(Landroid/os/ParcelFileDescriptor;JJ)V", &[p as u64, at, len as u64])?) }
/// What an address stands for, as an AssetFileDescriptor.
fn opened(vm: &mut Vm, u: u64, mode: &str) -> R {
    if u == 0 { return Err(vm.npe("uri")) }
    let s = uri_text(vm, u);
    let (scheme, _, path, ..) = split(&s);
    let path = io::percent(path, false);
    let none = |vm: &mut Vm, what: &str| Err(vm.throw("java/io/FileNotFoundException", &format!("{what}: {s}")));
    match scheme {
        Some("file") => {
            if let (Some(p), "r") = (path.strip_prefix("/android_asset/"), mode) { return stored(vm, &format!("assets/{p}")) }
            let (c, m) = ("Landroid/os/ParcelFileDescriptor;", vm.str(mode));
            let how = vm.call_static(c, "parseMode(Ljava/lang/String;)I", &[m as u64])?;
            let f = io::file(vm, &path);
            let p = vm.call_static(c, "open(Ljava/io/File;I)Landroid/os/ParcelFileDescriptor;", &[f as u64, how])?;
            descriptor(vm, r(p), 0, -1)
        }
        Some("android.resource") if mode != "r" => none(vm, "Can't write resources"),
        Some("android.resource") => match resource(vm, &path) { Some(p) => stored(vm, &p), None => none(vm, "Resource does not exist") },
        _ => none(vm, "No content provider"),
    }
}
/// The mode that was given, or the usual one.
fn mode(vm: &mut Vm, a: &[u64], m: &Method, usual: &str) -> Result<String, Stop> { if m.argc() < 2 || m.p(1) != "Ljava/lang/String;" { return Ok(usual.into()) } match vm.opt(r(a[2])) { Some(s) => Ok(s), None => Err(vm.npe("mode")) } }
const DESCRIPTORS: Methods = &[
    ("openInputStream", |vm, a, _| {
        if a[1] == 0 { return Err(vm.npe("uri")) }
        let s = uri_text(vm, a[1]);
        let (scheme, _, path, ..) = split(&s);
        // A file can be large, so it is read as the app asks for it.
        if scheme == Some("file") && !path.starts_with("/android_asset/") { let p = vm.str(&io::percent(path, false)); let c = vm.class("Ljava/io/FileInputStream;"); return o(vm.construct(c, "<init>(Ljava/lang/String;)V", &[p as u64])?) }
        match uri_bytes(vm, r(a[1])) { Some(b) => o(io::input(vm, b)), None => Err(vm.throw("java/io/FileNotFoundException", &format!("{}: {s}", if scheme == Some("android.resource") { "Resource does not exist" } else { "No content provider" }))) }
    }),
    ("openOutputStream", |vm, a, m| { let k = mode(vm, a, m, "w")?; let f = opened(vm, a[1], &k)?; vm.call(r(f), "createOutputStream()Ljava/io/FileOutputStream;", &[]) }),
    ("openAssetFileDescriptor", |vm, a, m| { let k = mode(vm, a, m, "r")?; opened(vm, a[1], &k) }), ("openAssetFile", |vm, a, m| { let k = mode(vm, a, m, "r")?; opened(vm, a[1], &k) }),
    // One kind of data is all there is, whichever is asked for.
    ("openTypedAssetFileDescriptor", |vm, a, _| opened(vm, a[1], "r")), ("openTypedAssetFile", |vm, a, _| opened(vm, a[1], "r")),
    ("openFileDescriptor", whole), ("openFile", whole),
];
fn whole(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let k = mode(vm, a, m, "r")?;
    let f = r(opened(vm, a[1], &k)?);
    if vm.call(f, "getDeclaredLength()J", &[])? as i64 >= 0 { vm.call(f, "close()V", &[])?; return Err(vm.throw("java/io/FileNotFoundException", "Not a whole file")) }
    vm.call(f, "getParcelFileDescriptor()Landroid/os/ParcelFileDescriptor;", &[])
}

// ---- settings ----------------------------------------------------------------------------------

fn esc(s: &str) -> String { s.replace('\\', "\\\\").replace('\n', "\\n").replace('\t', "\\t").replace('\r', "\\r") }
fn unesc(s: &str) -> String { let mut o = String::new(); let mut it = s.chars(); while let Some(c) = it.next() { if c == '\\' { match it.next() { Some('n') => o.push('\n'), Some('t') => o.push('\t'), Some('r') => o.push('\r'), Some(c) => o.push(c), None => {} } } else { o.push(c) } } o }
fn prefs_file(vm: &Vm, name: &str) -> PathBuf { vm.ui.home.join("data/shared_prefs").join(format!("{}.prefs", name.replace(['/', '\0'], "_"))) }
pub fn prefs(vm: &mut Vm, name: &str) -> Ref {
    if let Some(p) = vm.ui.prefs.get(name) { return *p }
    let p = vm.new("azz/Prefs", Data::None);
    vm.ui.prefs.insert(name.into(), p);
    let n = vm.str(name);
    vm.set(p, "name", n as u64);
    let m = inner(vm, p);
    // One setting on a line: its type, name and value.
    for l in std::fs::read_to_string(prefs_file(vm, name)).unwrap_or_default().lines() {
        let mut f = l.splitn(3, '\t');
        let (Some(t), Some(k), Some(v)) = (f.next(), f.next(), f.next()) else { continue };
        let k = vm.str(&unesc(k));
        let v = match t { "s" => vm.str(&unesc(v)), "I" => vm.boxed("I", v.parse::<i32>().unwrap_or(0) as u32 as u64), "J" => vm.boxed("J", v.parse::<i64>().unwrap_or(0) as u64), "F" => vm.boxed("F", v.parse::<f32>().unwrap_or(0.0).to_bits() as u64), "Z" => vm.boxed("Z", (v == "true") as u64), "S" => { let s = vm.new("java/util/LinkedHashSet", Data::None); util::map(vm, s); for x in v.split('\t').filter(|x| !x.is_empty()) { let x = vm.str(&unesc(&x[1..])); let _ = util::map_put(vm, s, x, 0); } s } _ => continue };
        let _ = util::map_put(vm, m, k, v);
    }
    p
}
fn save_prefs(vm: &mut Vm, p: Ref) -> Result<bool, Stop> {
    let m = inner(vm, p);
    let mut out = String::new();
    for (k, v) in util::pairs(vm, m)? {
        let k = esc(&vm.s(k));
        let (t, v) = match vm.d(v) { Data::Str(_) => ("s", esc(&vm.s(v))), Data::Boxed(_) => { let t = prim(vm, v); (t, vm.to_s(v)?) } _ => { let mut s = vec![]; for x in vm.items(v)? { s.push(format!("={}", esc(&vm.s(x)))) } ("S", s.join("\t")) } };
        out += &format!("{t}\t{k}\t{v}\n");
    }
    let f = prefs_file(vm, &vm.s(r(vm.get(p, "name"))));
    let tmp = f.with_extension("new");
    let _ = std::fs::create_dir_all(f.parent().unwrap());
    Ok(std::fs::write(&tmp, out).and_then(|_| std::fs::rename(&tmp, &f)).is_ok())
}
fn commit(vm: &mut Vm, e: Ref) -> R {
    let p = r(vm.get(e, "p"));
    let (m, c) = (inner(vm, p), inner(vm, e));
    let mut told = vec![];
    if vm.get(e, "clear") != 0 { for (k, _) in util::pairs(vm, m)? { told.push(k) } util::map(vm, m).clear() }
    // null means "remove".
    for (k, v) in util::pairs(vm, c)? { told.push(k); if v == 0 { util::map_del(vm, m, k)?; } else { util::map_put(vm, m, k, v)?; } }
    util::map(vm, c).clear();
    vm.set(e, "clear", 0);
    let ok = save_prefs(vm, p)?;
    let ls = r(vm.get(p, "ls"));
    if ls != 0 { for l in vm.items(ls)? { for k in &told { vm.call(l, "onSharedPreferenceChanged(Landroid/content/SharedPreferences;Ljava/lang/String;)V", &[p as u64, *k as u64])?; } } }
    z(ok)
}

// ---- resources ---------------------------------------------------------------------------------

pub fn resources(vm: &mut Vm) -> Ref { single(vm, "android/content/res/Resources") }
fn missing(vm: &mut Vm, id: u64) -> Stop { vm.throw("android/content/res/Resources$NotFoundException", &format!("Resource ID #0x{:x}", id as u32)) }
fn raw(vm: &mut Vm, id: u64) -> Result<Raw, Stop> { match vm.ui.deref(Raw { ty: REF, data: id as u32 }) { Some(v) => Ok(v), None => Err(missing(vm, id)) } }
fn text_res(vm: &mut Vm, id: u64) -> Result<String, Stop> { let v = raw(vm, id)?; match vm.ui.text_of(v) { Some(s) => Ok(s), None => Err(missing(vm, id)) } }
fn dimen(vm: &mut Vm, id: u64) -> Result<f32, Stop> { let v = raw(vm, id)?; Ok(match v.ty { DIMEN => v.pixels(vm.ui.density), FLOAT => f32::from_bits(v.data), _ => v.data as i32 as f32 }) }
fn bag(vm: &mut Vm, id: u64) -> Result<Vec<(u32, Raw)>, Stop> { match vm.ui.bag(id as u32) { Some((_, v)) => Ok(v.clone()), None => Err(missing(vm, id)) } }
pub fn string_array(vm: &mut Vm, id: u32) -> Vec<Ref> { let b = vm.ui.bag(id).map(|b| b.1.clone()).unwrap_or_default(); b.into_iter().map(|(_, v)| { let s = vm.ui.deref(v).and_then(|v| vm.ui.text_of(v)).unwrap_or_default(); vm.str(&s) }).collect() }
fn format(vm: &mut Vm, s: &str, args: u64) -> R { let s = vm.str(s); vm.call_static("Ljava/lang/String;", "format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;", &[s as u64, args]) }
fn get_string(vm: &mut Vm, a: &[u64], m: &Method) -> R { let s = text_res(vm, a[1])?; if m.argc() == 2 { format(vm, &s, a[2]) } else { o(vm.str(&s)) } }
fn color_res(vm: &mut Vm, id: u64) -> Result<dr::States, Stop> { match vm.states(Raw { ty: REF, data: id as u32 }) { Some(c) => Ok(c), None => Err(missing(vm, id)) } }
fn drawable(vm: &mut Vm, id: u64) -> R { let d = res_drawable(vm, id); if d == 0 { if raw(vm, id).is_err() { return Err(missing(vm, id)) } } o(d) }
fn configuration(vm: &mut Vm) -> Ref {
    let c = single(vm, "android/content/res/Configuration");
    let (w, h) = ((vm.ui.w as f32 / vm.ui.density) as u64, (vm.ui.h as f32 / vm.ui.density) as u64);
    let l = vm.call_static("Ljava/util/Locale;", "getDefault()Ljava/util/Locale;", &[]).unwrap_or(0);
    for (n, v) in [("orientation", if w > h { 2 } else { 1 }), ("screenWidthDp", w), ("screenHeightDp", h), ("smallestScreenWidthDp", w.min(h)), ("densityDpi", (vm.ui.density * 160.0) as u64), ("fontScale", 1f32.to_bits() as u64), ("uiMode", if vm.ui.tv { 4 } else { 1 } | if vm.ui.night { 32 } else { 16 }), ("screenLayout", 0x50 | if w.min(h) >= 600 { 3 } else { 2 }), ("keyboard", 2), ("touchscreen", if vm.ui.tv { 1 } else { 3 }), ("locale", l)] { vm.set(c, n, v) }
    c
}
pub fn metrics(vm: &mut Vm, m: Ref) { let d = vm.ui.density; let dpi = d * 160.0; for (n, v) in [("density", d.to_bits()), ("scaledDensity", d.to_bits()), ("xdpi", dpi.to_bits()), ("ydpi", dpi.to_bits()), ("densityDpi", dpi as u32), ("widthPixels", vm.ui.w as u32), ("heightPixels", vm.ui.h as u32)] { vm.set(m, n, v as u64) } }
fn quantity(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let b = bag(vm, a[1])?;
    let n = a[2] as i32;
    let want = [crate::locale::plural(&vm.ui.lang, n), 4, 6];
    let v = want.iter().find_map(|w| b.iter().find(|x| x.0 & 0xffff == *w)).or(b.first()).map(|x| x.1);
    let s = v.and_then(|v| vm.ui.deref(v)).and_then(|v| vm.ui.text_of(v)).unwrap_or_default();
    if m.argc() == 3 { format(vm, &s, a[3]) } else { o(vm.str(&s)) }
}
fn open_asset(vm: &mut Vm, n: &str) -> R { match vm.ui.zip.read(n) { Some(b) => o(io::input(vm, b)), None => Err(vm.throw("java/io/FileNotFoundException", n.trim_start_matches("assets/"))) } }
fn styled(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let ints = |vm: &Vm, x: u64| match vm.d(r(x)) { Data::Ints(v) => v.clone(), _ => vec![] };
    let (set, want, da, ds) = match (m.argc(), m.p(0)) { (4, _) => (r(a[1]), ints(vm, a[2]), a[3] as u32, a[4] as u32), (2, "I") => (0, ints(vm, a[2]), 0, a[1] as u32), (2, _) => (r(a[1]), ints(vm, a[2]), 0, 0), _ => (0, ints(vm, a[1]), 0, 0) };
    o(inflate::styled(vm, set, &want, da, ds))
}
const RESOURCES: Methods = &[
    ("getSystem", |vm, _, _| o(resources(vm))), ("getString", get_string), ("getText", |vm, a, _| { let s = text_res(vm, a[1])?; if s.contains('<') && s.contains("</") { return o(graphics::html(vm, &s)) } o(vm.str(&s)) }), ("getQuantityString", quantity), ("getQuantityText", |vm, a, m| quantity(vm, a, m)),
    ("getStringArray", |vm, a, _| { bag(vm, a[1])?; let v = string_array(vm, a[1] as u32); o(vm.array("[Ljava/lang/String;", v)) }), ("getTextArray", |vm, a, _| { bag(vm, a[1])?; let v = string_array(vm, a[1] as u32); o(vm.array("[Ljava/lang/CharSequence;", v)) }), ("getIntArray", |vm, a, _| { let b = bag(vm, a[1])?; let v = b.iter().map(|x| vm.ui.deref(x.1).map_or(0, |v| v.data as i32)).collect(); let c = vm.class("[I"); o(vm.new_of(c, Data::Ints(v))) }), ("obtainTypedArray", |vm, a, _| { let b = bag(vm, a[1])?; let vals = b.into_iter().map(|(id, v)| Some(Attr { name: "".into(), id, val: v, text: None })).collect(); o(vm.new("android/content/res/TypedArray", Data::Typed(Box::new(inflate::Typed { vals })))) }),
    ("getInteger", |vm, a, _| i(raw(vm, a[1])?.data as i32)), ("getBoolean", |vm, a, _| z(raw(vm, a[1])?.data != 0)), ("getFloat", |vm, a, _| fl(dimen(vm, a[1])?)), ("getDimension", |vm, a, _| fl(dimen(vm, a[1])?)), ("getDimensionPixelSize", |vm, a, _| i((dimen(vm, a[1])? + 0.5) as i32)), ("getDimensionPixelOffset", |vm, a, _| i(dimen(vm, a[1])? as i32)), ("getFraction", |vm, a, _| { let v = raw(vm, a[1])?; fl(v.complex() * a[2] as i32 as f32) }),
    ("getColor", |vm, a, _| i(dr::pick(&color_res(vm, a[1])?, &[dr::ENABLED]) as i32)), ("getColorStateList", |vm, a, _| { let c = color_res(vm, a[1])?; o(new_color_list(vm, c)) }), ("getDrawable", |vm, a, _| drawable(vm, a[1])), ("getDrawableForDensity", |vm, a, _| drawable(vm, a[1])), ("getFont", |vm, _, _| o(graphics::typeface(vm, 0))), ("getMovie", |_, _, _| NOTHING),
    ("getDisplayMetrics", |vm, _, _| { let m = single(vm, "android/util/DisplayMetrics"); metrics(vm, m); o(m) }), ("getConfiguration", |vm, _, _| o(configuration(vm))), ("updateConfiguration", |_, _, _| NOTHING), ("getAssets", |vm, _, _| o(single(vm, "android/content/res/AssetManager"))),
    ("getIdentifier", |vm, a, _| { let n = vm.s(r(a[1])); let n = n.rsplit(':').next().unwrap_or("").to_string(); let n = if n.contains('/') { n } else { format!("{}/{n}", vm.opt(r(a[2])).unwrap_or_default()) }; i(vm.ui.table.id(&n).unwrap_or(0) as i32) }), ("getResourceEntryName", |vm, a, _| match vm.ui.table.name(a[1] as u32) { Some(n) => { let s = n.split('/').nth(1).unwrap_or("").to_string(); o(vm.str(&s)) } None => Err(missing(vm, a[1])) }), ("getResourceTypeName", |vm, a, _| match vm.ui.table.name(a[1] as u32) { Some(n) => { let s = n.split('/').next().unwrap_or("").to_string(); o(vm.str(&s)) } None => Err(missing(vm, a[1])) }), ("getResourcePackageName", |vm, _, _| { let s = vm.ui.package.clone(); o(vm.str(&s)) }), ("getResourceName", |vm, a, _| match vm.ui.table.name(a[1] as u32) { Some(n) => { let s = format!("{}:{n}", vm.ui.package); o(vm.str(&s)) } None => Err(missing(vm, a[1])) }),
    ("openRawResource", |vm, a, _| { let p = text_res(vm, a[1])?; open_asset(vm, &p) }), ("openRawResourceFd", |vm, a, _| { let p = text_res(vm, a[1])?; match stored(vm, &p) { Err(Stop::Throw(_)) => Err(vm.throw("android/content/res/Resources$NotFoundException", &format!("File {p} from resource ID #0x{:x}", a[1] as u32))), x => x } }), ("getValue", |vm, a, m| { let id = if m.p(0) == "I" { a[1] as u32 } else { let n = vm.s(r(a[1])); vm.ui.table.id(&n).unwrap_or(0) }; let v = raw(vm, id as u64)?; inflate::fill_value(vm, r(a[2]), v, id); NOTHING }), ("newTheme", |vm, _, _| o(single(vm, "android/content/res/Resources$Theme"))), ("obtainAttributes", |vm, a, _| { let w = match vm.d(r(a[2])) { Data::Ints(v) => v.clone(), _ => vec![] }; o(inflate::styled(vm, r(a[1]), &w, 0, 0)) }),
];

// ---- contexts ----------------------------------------------------------------------------------

fn dir(vm: &mut Vm, p: &str) -> R { if let Some(q) = io::real(vm, p) { let _ = std::fs::create_dir_all(q); } o(io::file(vm, p)) }
pub fn data(vm: &Vm, sub: &str) -> String { format!("/data/data/{}/{sub}", vm.ui.package) }
const SERVICES: &[(&str, &str)] = &[("window", "android/view/WindowManager"), ("power", "android/os/PowerManager"), ("vibrator", "android/os/Vibrator"), ("vibrator_manager", "android/os/VibratorManager"), ("connectivity", "android/net/ConnectivityManager"), ("wifi", "android/net/wifi/WifiManager"), ("audio", "android/media/AudioManager"), ("notification", "android/app/NotificationManager"), ("alarm", "android/app/AlarmManager"), ("clipboard", "android/content/ClipboardManager"), ("input_method", "android/view/inputmethod/InputMethodManager"), ("activity", "android/app/ActivityManager"), ("sensor", "android/hardware/SensorManager"), ("location", "android/location/LocationManager"), ("phone", "android/telephony/TelephonyManager"), ("keyguard", "android/app/KeyguardManager"), ("download", "android/app/DownloadManager"), ("uimode", "android/app/UiModeManager"), ("device_policy", "android/app/admin/DevicePolicyManager"), ("display", "android/hardware/display/DisplayManager"), ("jobscheduler", "android/app/job/JobScheduler"), ("accessibility", "android/view/accessibility/AccessibilityManager"), ("batterymanager", "android/os/BatteryManager"), ("storage", "android/os/storage/StorageManager"), ("bluetooth", "android/bluetooth/BluetoothManager"), ("camera", "android/hardware/camera2/CameraManager"), ("usb", "android/hardware/usb/UsbManager"), ("shortcut", "android/content/pm/ShortcutManager")];
fn service(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    if a[1] == 0 { return NOTHING }
    let class = if m.p(0) == "Ljava/lang/Class;" { match vm.d(r(a[1])) { Data::Class(c) => vm.java_name(*c).replace('.', "/"), _ => return NOTHING } } else { let n = vm.s(r(a[1])); if n == "layout_inflater" { "android/view/LayoutInflater".into() } else { match SERVICES.iter().find(|s| s.0 == n) { Some(s) => s.1.to_string(), None => { vm.report(format!("service {n}")); return NOTHING } } } };
    if class == "android/view/LayoutInflater" { let l = vm.new("android/view/LayoutInflater", Data::None); vm.set(l, "ctx", a[0]); return o(l) }
    if class == "android/view/WindowManager" { let w = vm.new("azz/WindowManager", Data::None); vm.set(w, "ctx", a[0]); return o(w) }
    o(single(vm, &class))
}
fn app_info(vm: &mut Vm) -> Ref {
    let x = single(vm, "android/content/pm/ApplicationInfo");
    let (p, l) = (vm.ui.package.clone(), vm.ui.label());
    for (n, s) in [("packageName", p.clone()), ("processName", p.clone()), ("name", l), ("dataDir", format!("/data/data/{p}")), ("sourceDir", format!("/data/app/{p}/base.apk")), ("nativeLibraryDir", format!("/data/app/{p}/lib"))] { let s = vm.str(&s); vm.set(x, n, s as u64) }
    let id = |vm: &Vm, n: &str| vm.ui.application().and_then(|a| a.attr(n)).filter(|a| a.val.ty == REF).map_or(0, |a| a.val.data);
    let (icon, label, theme) = (id(vm, "icon"), id(vm, "label"), id(vm, "theme"));
    let dbg = vm.ui.application().and_then(|a| vm.ui.flag(a, "debuggable")) == Some(true);
    for (n, v) in [("icon", icon as u64), ("labelRes", label as u64), ("theme", theme as u64), ("flags", if dbg { 2 } else { 0 }), ("targetSdkVersion", vm.ui.target_sdk() as u64), ("minSdkVersion", 21), ("uid", 10001), ("enabled", 1)] { vm.set(x, n, v) }
    // <meta-data> of the application.
    if vm.get(x, "metaData") == 0 { let b = vm.new("android/os/Bundle", Data::None); let m = inner(vm, b); let man = vm.ui.manifest.clone(); for k in man.find("application").flat_map(|a| a.find("meta-data")) { let Some(n) = k.attr("name").and_then(|a| vm.ui.attr_text(a)) else { continue }; let v = match (k.attr("value"), k.attr("resource")) { (Some(v), _) => { let q = vm.ui.deref(v.val); match q { Some(q) if q.ty == BOOL => vm.boxed("Z", (q.data != 0) as u64), Some(q) if q.is_int() => vm.boxed("I", q.data as u64), _ => { let s = vm.ui.attr_text(v).unwrap_or_default(); vm.str(&s) } } } (_, Some(v)) => vm.boxed("I", v.val.data as u64), _ => continue }; let n = vm.str(&n); let _ = util::map_put(vm, m, n, v); } vm.set(x, "metaData", b as u64) }
    x
}
fn package_info(vm: &mut Vm) -> Ref {
    let x = vm.new("android/content/pm/PackageInfo", Data::None);
    let v = |vm: &Vm, n: &str| vm.ui.manifest.attr(n).and_then(|a| vm.ui.attr_text(a));
    let (p, name, code) = (vm.ui.package.clone(), v(vm, "versionName").unwrap_or("1.0".into()), v(vm, "versionCode").and_then(|c| c.parse::<i64>().ok()).unwrap_or(1));
    let a = app_info(vm);
    let (p, name) = (vm.str(&p), vm.str(&name));
    let sig = vm.array("[Landroid/content/pm/Signature;", vec![]);
    for (n, v) in [("packageName", p as u64), ("versionName", name as u64), ("versionCode", code as u32 as u64), ("code", code as u64), ("applicationInfo", a as u64), ("firstInstallTime", 1_700_000_000_000), ("lastUpdateTime", 1_700_000_000_000), ("signatures", sig as u64)] { vm.set(x, n, v) }
    let perms: Vec<String> = vm.ui.manifest.find("uses-permission").filter_map(|k| k.attr("name").and_then(|a| vm.ui.attr_text(a))).collect();
    let perms = perms.iter().map(|s| vm.str(s)).collect();
    let q = vm.array("[Ljava/lang/String;", perms);
    vm.set(x, "requestedPermissions", q as u64);
    x
}
fn own(vm: &mut Vm, name: u64) -> Result<(), Stop> { let n = vm.opt(r(name)).unwrap_or_default(); if n == vm.ui.package { Ok(()) } else { Err(vm.throw("android/content/pm/PackageManager$NameNotFoundException", &n)) } }
const CONTEXT: Methods = &[
    ("getApplicationContext", |vm, _, _| o(vm.ui.app)), ("getPackageName", |vm, _, _| { let s = vm.ui.package.clone(); o(vm.str(&s)) }), ("getOpPackageName", |vm, _, _| { let s = vm.ui.package.clone(); o(vm.str(&s)) }), ("getAttributionTag", |_, _, _| NOTHING), ("getResources", |vm, _, _| o(resources(vm))), ("getAssets", |vm, _, _| o(single(vm, "android/content/res/AssetManager"))), ("getTheme", |vm, _, _| o(single(vm, "android/content/res/Resources$Theme"))), ("setTheme", |vm, a, _| { app::use_theme(vm, r(a[0]), a[1] as u32); NOTHING }), ("getPackageManager", |vm, _, _| o(single(vm, "android/content/pm/PackageManager"))), ("getContentResolver", |vm, _, _| o(single(vm, "android/content/ContentResolver"))), ("getClassLoader", |vm, _, _| o(single(vm, "java/lang/ClassLoader"))), ("getApplicationInfo", |vm, _, _| o(app_info(vm))),
    ("getMainLooper", |vm, _, _| o(app::main_looper(vm))), ("getMainExecutor", |vm, _, _| o(single(vm, "azz/MainExecutor"))), ("getSystemService", service), ("getSystemServiceName", |_, _, _| NOTHING), ("getDisplay", |vm, _, _| o(single(vm, "android/view/Display"))),
    ("getString", get_string), ("getText", |vm, a, _| { let s = text_res(vm, a[1])?; o(vm.str(&s)) }), ("getColor", |vm, a, _| i(dr::pick(&color_res(vm, a[1])?, &[dr::ENABLED]) as i32)), ("getDrawable", |vm, a, _| drawable(vm, a[1])), ("getColorStateList", |vm, a, _| { let c = color_res(vm, a[1])?; o(new_color_list(vm, c)) }), ("obtainStyledAttributes", styled),
    ("getSharedPreferences", |vm, a, _| { let n = vm.opt(r(a[1])).unwrap_or("null".into()); o(prefs(vm, &n)) }), ("deleteSharedPreferences", |vm, a, _| { let n = vm.s(r(a[1])); vm.ui.prefs.remove(&n); z(std::fs::remove_file(prefs_file(vm, &n)).is_ok()) }),
    ("getFilesDir", |vm, _, _| { let p = data(vm, "files"); dir(vm, &p) }), ("getCacheDir", |vm, _, _| { let p = data(vm, "cache"); dir(vm, &p) }), ("getCodeCacheDir", |vm, _, _| { let p = data(vm, "code_cache"); dir(vm, &p) }), ("getNoBackupFilesDir", |vm, _, _| { let p = data(vm, "no_backup"); dir(vm, &p) }), ("getDataDir", |vm, _, _| { let p = data(vm, ""); dir(vm, &p) }), ("getDir", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, &format!("app_{n}")); dir(vm, &p) }), ("getExternalFilesDir", |vm, a, _| { let t = vm.opt(r(a[1])).unwrap_or_default(); let p = format!("/sdcard/Android/data/{}/files/{t}", vm.ui.package); dir(vm, &p) }), ("getExternalCacheDir", |vm, _, _| { let p = format!("/sdcard/Android/data/{}/cache", vm.ui.package); dir(vm, &p) }), ("getExternalFilesDirs", |vm, a, m| { let _ = m; let p = format!("/sdcard/Android/data/{}/files", vm.ui.package); let f = dir(vm, &p)?; let _ = a; o(vm.array("[Ljava/io/File;", vec![r(f)])) }), ("getDatabasePath", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, "databases"); dir(vm, &p)?; o(io::file(vm, &format!("{p}/{n}"))) }), ("getFileStreamPath", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, &format!("files/{n}")); o(io::file(vm, &p)) }), ("getPackageCodePath", |vm, _, _| { let s = format!("/data/app/{}/base.apk", vm.ui.package); o(vm.str(&s)) }), ("getPackageResourcePath", |vm, _, _| { let s = format!("/data/app/{}/base.apk", vm.ui.package); o(vm.str(&s)) }),
    ("openFileInput", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, &format!("files/{n}")); let s = vm.str(&p); let c = vm.class("Ljava/io/FileInputStream;"); o(vm.construct(c, "<init>(Ljava/lang/String;)V", &[s as u64])?) }), ("openFileOutput", |vm, a, _| { let n = vm.s(r(a[1])); let d = data(vm, "files"); dir(vm, &d)?; let s = vm.str(&format!("{d}/{n}")); let c = vm.class("Ljava/io/FileOutputStream;"); o(vm.construct(c, "<init>(Ljava/lang/String;Z)V", &[s as u64, (a[2] & 0x8000 != 0) as u64])?) }), ("deleteFile", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, &format!("files/{n}")); z(io::real(vm, &p).is_some_and(|p| std::fs::remove_file(p).is_ok())) }), ("deleteDatabase", |vm, a, _| { let n = vm.s(r(a[1])); let p = data(vm, &format!("databases/{n}")); z(io::real(vm, &p).is_some_and(|p| std::fs::remove_file(p).is_ok())) }), ("fileList", |vm, _, _| { let p = data(vm, "files"); let v: Vec<String> = io::real(vm, &p).and_then(|p| std::fs::read_dir(p).ok()).map(|d| d.flatten().map(|e| e.file_name().to_string_lossy().into_owned()).collect()).unwrap_or_default(); let v = v.iter().map(|s| vm.str(s)).collect(); o(vm.array("[Ljava/lang/String;", v)) }),
    // Every permission is given: what it would open up, other people's data, is not there.
    ("checkSelfPermission", |_, _, _| i(0)), ("checkPermission", |_, _, _| i(0)), ("checkCallingOrSelfPermission", |_, _, _| i(0)), ("checkCallingPermission", |_, _, _| i(0)), ("createConfigurationContext", |_, a, _| Ok(a[0])), ("createDeviceProtectedStorageContext", |_, a, _| Ok(a[0])), ("createAttributionContext", |_, a, _| Ok(a[0])), ("createPackageContext", |vm, a, _| { own(vm, a[1])?; Ok(a[0]) }), ("isRestricted", |_, _, _| z(false)), ("isDeviceProtectedStorage", |_, _, _| z(false)),
    ("startActivity", |vm, a, _| { app::start_activity(vm, r(a[0]), r(a[1]), -1)?; NOTHING }), ("startActivities", |vm, a, _| { for x in vm.items(r(a[1]))? { app::start_activity(vm, r(a[0]), x, -1)? } NOTHING }), ("startService", |vm, a, _| app::start_service(vm, r(a[1]))), ("startForegroundService", |vm, a, _| app::start_service(vm, r(a[1]))), ("stopService", |vm, a, _| app::stop_service(vm, r(a[1]))), ("bindService", |vm, a, _| app::bind_service(vm, r(a[1]), r(a[2]))), ("unbindService", |vm, a, _| app::unbind_service(vm, r(a[1]))),
    ("registerReceiver", |vm, a, _| { if a[1] != 0 { vm.ui.receivers.push((r(a[1]), r(a[2]))) } NOTHING }), ("unregisterReceiver", |vm, a, _| { let n = vm.ui.receivers.len(); vm.ui.receivers.retain(|x| x.0 != r(a[1])); if n == vm.ui.receivers.len() { return Err(vm.throw("java/lang/IllegalArgumentException", "Receiver not registered")) } NOTHING }), ("sendBroadcast", |vm, a, _| { app::broadcast(vm, r(a[1]))?; NOTHING }), ("sendOrderedBroadcast", |vm, a, _| { app::broadcast(vm, r(a[1]))?; NOTHING }), ("sendStickyBroadcast", |vm, a, _| { app::broadcast(vm, r(a[1]))?; NOTHING }), ("grantUriPermission", |_, _, _| NOTHING), ("registerComponentCallbacks", |_, _, _| NOTHING), ("unregisterComponentCallbacks", |_, _, _| NOTHING),
];

// ---- small collections -------------------------------------------------------------------------

/// The keys of a SparseArray are kept sorted in the object, the values beside them in `v`.
fn keys(vm: &mut Vm, x: u64) -> &mut Vec<i64> { let d = vm.dm(r(x)); if !matches!(d, Data::Longs(_)) { *d = Data::Longs(vec![]) } match d { Data::Longs(v) => v, _ => unreachable!() } }
fn values(vm: &mut Vm, x: u64) -> Ref { let mut v = r(vm.get(r(x), "v")); if v == 0 { v = if vm.native_base(vm.class_of(r(x))).ends_with("SparseArray") { vm.list_of(vec![]) } else { let c = vm.class("[J"); vm.new_of(c, Data::Longs(vec![])) }; vm.set(r(x), "v", v as u64) } v }
fn at(vm: &mut Vm, x: u64, i: usize) -> u64 { let v = values(vm, x); match vm.d(v) { Data::List(l) => l.get(i).copied().unwrap_or(0) as u64, Data::Longs(l) => l.get(i).copied().unwrap_or(0) as u64, _ => 0 } }
fn set_at(vm: &mut Vm, x: u64, i: usize, n: Option<u64>, add: bool) { let v = values(vm, x); match vm.dm(v) { Data::List(l) => match n { Some(n) if add => l.insert(i, n as Ref), Some(n) => l[i] = n as Ref, None => { l.remove(i); } }, Data::Longs(l) => match n { Some(n) if add => l.insert(i, n as i64), Some(n) => l[i] = n as i64, None => { l.remove(i); } }, _ => {} } }
fn key(a: u64, m: &Method) -> i64 { if m.p(0) == "J" { a as i64 } else { a as i32 as i64 } }
const SPARSE: Methods = &[
    ("put", |vm, a, m| { let k = key(a[1], m); match keys(vm, a[0]).binary_search(&k) { Ok(i) => set_at(vm, a[0], i, Some(a[2]), false), Err(i) => { keys(vm, a[0]).insert(i, k); set_at(vm, a[0], i, Some(a[2]), true) } } NOTHING }), ("append", |vm, a, m| { let k = key(a[1], m); match keys(vm, a[0]).binary_search(&k) { Ok(i) => set_at(vm, a[0], i, Some(a[2]), false), Err(i) => { keys(vm, a[0]).insert(i, k); set_at(vm, a[0], i, Some(a[2]), true) } } NOTHING }), ("set", |vm, a, m| { let k = key(a[1], m); match keys(vm, a[0]).binary_search(&k) { Ok(i) => set_at(vm, a[0], i, Some(a[2]), false), Err(i) => { keys(vm, a[0]).insert(i, k); set_at(vm, a[0], i, Some(a[2]), true) } } NOTHING }),
    ("get", |vm, a, m| { let k = key(a[1], m); match keys(vm, a[0]).binary_search(&k) { Ok(i) => Ok(at(vm, a[0], i)), Err(_) => Ok(if m.argc() > 1 { a[2] } else { 0 }) } }), ("contains", |vm, a, m| { let k = key(a[1], m); z(keys(vm, a[0]).binary_search(&k).is_ok()) }), ("containsKey", |vm, a, m| { let k = key(a[1], m); z(keys(vm, a[0]).binary_search(&k).is_ok()) }), ("indexOfKey", |vm, a, m| { let k = key(a[1], m); i(match keys(vm, a[0]).binary_search(&k) { Ok(i) => i as i32, Err(i) => !(i as i32) }) }), ("indexOfValue", |vm, a, _| { let n = keys(vm, a[0]).len(); i((0..n).find(|k| at(vm, a[0], *k) == a[1]).map_or(-1, |k| k as i32)) }),
    ("remove", |vm, a, m| { let k = key(a[1], m); if let Ok(i) = keys(vm, a[0]).binary_search(&k) { keys(vm, a[0]).remove(i); set_at(vm, a[0], i, None, false) } NOTHING }), ("delete", |vm, a, m| { let k = key(a[1], m); if let Ok(i) = keys(vm, a[0]).binary_search(&k) { keys(vm, a[0]).remove(i); set_at(vm, a[0], i, None, false) } NOTHING }), ("removeAt", |vm, a, _| { let i = a[1] as usize; if i < keys(vm, a[0]).len() { keys(vm, a[0]).remove(i); set_at(vm, a[0], i, None, false) } NOTHING }), ("clear", |vm, a, _| { keys(vm, a[0]).clear(); vm.set(r(a[0]), "v", 0); NOTHING }), ("size", |vm, a, _| i(keys(vm, a[0]).len() as i32)), ("isEmpty", |vm, a, _| z(keys(vm, a[0]).is_empty())), ("keyAt", |vm, a, _| { let k = keys(vm, a[0]).get(a[1] as usize).copied().unwrap_or(0); Ok(if vm.native_base(vm.class_of(r(a[0]))).contains("Long") && !vm.native_base(vm.class_of(r(a[0]))).contains("SparseLong") { k as u64 } else { k as i32 as u32 as u64 }) }), ("valueAt", |vm, a, _| Ok(at(vm, a[0], a[1] as usize))), ("setValueAt", |vm, a, _| { set_at(vm, a[0], a[1] as usize, Some(a[2]), false); NOTHING }),
    ("clone", |vm, a, _| { let c = vm.class_of(r(a[0])); let k = keys(vm, a[0]).clone(); let n = vm.new_of(c, Data::Longs(k.clone())); for i in 0..k.len() { let v = at(vm, a[0], i); set_at(vm, n as u64, i, Some(v), true) } o(n) }),
];

fn log(vm: &mut Vm, a: &[u64], m: &Method) -> R { if vm.verbose { let s: Vec<String> = a.iter().enumerate().map(|(k, x)| if m.p(k) == "Ljava/lang/Throwable;" { if *x == 0 { String::new() } else { describe(vm, r(*x)) } } else if m.p(k) == "I" { (*x as i32).to_string() } else { vm.opt(r(*x)).unwrap_or("null".into()) }).collect(); eprintln!("{}/{}", m.info.name.to_uppercase(), s.join(": ")) } i(0) }
fn pair(vm: &mut Vm, x: u64, y: u64, m: &Method) -> Ref { let c = vm.java_name(m.class).replace('.', "/"); let p = vm.new(&c, Data::None); vm.set(p, "first", x); vm.set(p, "second", y); p }

pub fn static_value(vm: &mut Vm, class: &str, name: &str) -> Option<u64> {
    match class {
        "android/os/Environment" => { let s = match name { "DIRECTORY_DOWNLOADS" => "Download", "DIRECTORY_PICTURES" => "Pictures", "DIRECTORY_MUSIC" => "Music", "DIRECTORY_MOVIES" => "Movies", "DIRECTORY_DOCUMENTS" => "Documents", "DIRECTORY_DCIM" => "DCIM", n => n.strip_prefix("DIRECTORY_")? }; Some(vm.str(s) as u64) }
        "android/util/DisplayMetrics" => Some((vm.ui.density * 160.0) as u64),
        c if c.starts_with("android/provider/") && name.ends_with("CONTENT_URI") => Some(uri(vm, "content://media") as u64),
        _ => None,
    }
}

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let no: Native = |_, _, _| NOTHING;
    g.iface("android/os/Parcelable", "", &[]);
    g.iface("android/os/Parcelable$Creator", "", &[]);
    let gets = ["getString", "getInt", "getBoolean", "getLong", "getFloat", "getDouble", "getShort", "getByte", "getChar", "getCharSequence", "getParcelable", "getSerializable", "getStringArray", "getIntArray", "getLongArray", "getFloatArray", "getDoubleArray", "getBooleanArray", "getByteArray", "getCharArray", "getStringArrayList", "getIntegerArrayList", "getParcelableArrayList", "getCharSequenceArrayList", "getParcelableArray", "getCharSequenceArray", "getSparseParcelableArray", "getBundle", "getBinder", "get"];
    let mut b = BUNDLE.to_vec();
    for n in gets { b.push((n, get)) }
    let puts: Native = |vm, a, m| { put(vm, a, m)?; NOTHING };
    for n in ["putString", "putInt", "putBoolean", "putLong", "putFloat", "putDouble", "putShort", "putByte", "putChar", "putCharSequence", "putParcelable", "putSerializable", "putStringArray", "putIntArray", "putLongArray", "putFloatArray", "putDoubleArray", "putBooleanArray", "putByteArray", "putCharArray", "putStringArrayList", "putIntegerArrayList", "putParcelableArrayList", "putCharSequenceArrayList", "putParcelableArray", "putCharSequenceArray", "putSparseParcelableArray", "putBundle", "putBinder"] { b.push((n, puts)) }
    g.def("android/os/BaseBundle", ob, "", "m", &b);
    g.def("android/os/Bundle", "android/os/BaseBundle", "android/os/Parcelable", "", &[]);
    g.def("android/os/PersistableBundle", "android/os/BaseBundle", "android/os/Parcelable", "", &[]);
    let mut n = INTENT.to_vec();
    for x in ["getStringExtra", "getIntExtra", "getBooleanExtra", "getLongExtra", "getFloatExtra", "getDoubleExtra", "getCharExtra", "getShortExtra", "getByteExtra", "getCharSequenceExtra", "getParcelableExtra", "getSerializableExtra", "getStringArrayExtra", "getIntArrayExtra", "getLongArrayExtra", "getByteArrayExtra", "getFloatArrayExtra", "getBooleanArrayExtra", "getDoubleArrayExtra", "getStringArrayListExtra", "getIntegerArrayListExtra", "getParcelableArrayListExtra", "getParcelableArrayExtra", "getBundleExtra"] { n.push((x, extra_get)) }
    g.def("android/content/Intent", ob, "android/os/Parcelable", "act data type pkg comp ex flags cats clip", &n);
    g.def("android/content/ComponentName", ob, "android/os/Parcelable", "pkg cls", &[("<init>", |vm, a, m| { let p = if m.p(0) == "Ljava/lang/String;" { a[1] } else { let s = vm.ui.package.clone(); vm.str(&s) as u64 }; let c = if m.p(1) == "Ljava/lang/Class;" { class_text(vm, a[2]) as u64 } else { a[2] }; vm.set(r(a[0]), "pkg", p); vm.set(r(a[0]), "cls", c); NOTHING }), ("getPackageName", load!("pkg")), ("getClassName", load!("cls")), ("getShortClassName", load!("cls")), ("flattenToString", |vm, a, _| { let s = format!("{}/{}", vm.s(r(vm.get(r(a[0]), "pkg"))), vm.s(r(vm.get(r(a[0]), "cls")))); o(vm.str(&s)) }), ("flattenToShortString", |vm, a, _| { let s = format!("{}/{}", vm.s(r(vm.get(r(a[0]), "pkg"))), vm.s(r(vm.get(r(a[0]), "cls")))); o(vm.str(&s)) }), ("equals", |vm, a, _| { if a[1] == 0 || !vm.is(r(a[1]), "android/content/ComponentName") { return z(false) } z(vm.s(r(vm.get(r(a[0]), "cls"))) == vm.s(r(vm.get(r(a[1]), "cls")))) }), ("hashCode", |vm, a, _| { let c = r(vm.get(r(a[0]), "cls")); i(vm.hash(c)?) })]);
    g.def("android/content/IntentFilter", ob, "", "acts", &[("<init>", |vm, a, m| { let v = if m.argc() > 0 && m.p(0) == "Ljava/lang/String;" { vec![r(a[1])] } else { vec![] }; let l = vm.list_of(v); vm.set(r(a[0]), "acts", l as u64); NOTHING }), ("addAction", |vm, a, _| { let l = vm.get(r(a[0]), "acts"); util::list(vm, l).push(r(a[1])); NOTHING }), ("countActions", |vm, a, _| { let l = vm.get(r(a[0]), "acts"); i(util::list(vm, l).len() as i32) }), ("getAction", |vm, a, _| { let l = vm.get(r(a[0]), "acts"); o(util::list(vm, l).get(a[1] as usize).copied().unwrap_or(0)) }), ("hasAction", |vm, a, _| { let l = r(vm.get(r(a[0]), "acts")); for x in vm.items(l)? { if vm.equals(x, r(a[1]))? { return z(true) } } z(false) })]);


    // Settings.
    g.iface("android/content/SharedPreferences", "", &[]);
    g.iface("android/content/SharedPreferences$Editor", "", &[]);
    g.iface("android/content/SharedPreferences$OnSharedPreferenceChangeListener", "", &[]);
    let pg: Native = |vm, a, m| {
        let k = inner(vm, r(a[0]));
        let v = util::map_get(vm, k, r(a[1]))?.unwrap_or(0);
        if v == 0 { return Ok(a[2]) }
        let bad = match &*m.info.name { "getString" => !matches!(vm.d(v), Data::Str(_)), "getStringSet" => matches!(vm.d(v), Data::Str(_) | Data::Boxed(_)), _ => prim(vm, v) != &*m.info.ret };
        if bad { let t = format!("{} cannot be cast", vm.class_name(v)); return Err(vm.throw("java/lang/ClassCastException", &t)) }
        Ok(match vm.d(v) { Data::Boxed(b) => *b, _ => v as u64 })
    };
    g.def("azz/Prefs", ob, "android/content/SharedPreferences", "m name ls", &[("getString", pg), ("getInt", pg), ("getLong", pg), ("getFloat", pg), ("getBoolean", pg), ("getStringSet", pg), ("contains", |vm, a, _| { let m = inner(vm, r(a[0])); z(util::map_get(vm, m, r(a[1]))?.is_some()) }), ("getAll", |vm, a, _| { let (f, t) = (inner(vm, r(a[0])), vm.new("java/util/LinkedHashMap", Data::None)); util::map(vm, t); for (k, v) in util::pairs(vm, f)? { util::map_put(vm, t, k, v)?; } o(t) }), ("edit", |vm, a, _| { let e = vm.new("azz/PrefsEdit", Data::None); vm.set(e, "p", a[0]); o(e) }),
        ("registerOnSharedPreferenceChangeListener", |vm, a, _| { let mut l = vm.get(r(a[0]), "ls"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "ls", l) } util::list(vm, l).push(r(a[1])); NOTHING }), ("unregisterOnSharedPreferenceChangeListener", |vm, a, _| { let l = vm.get(r(a[0]), "ls"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING })]);
    let pe: Native = |vm, a, m| { put(vm, a, m)?; Ok(a[0]) };
    let ps: Native = |vm, a, _| { let v = if a[2] == 0 { 0 } else { let v = vm.items(r(a[2]))?; let s = vm.new("java/util/LinkedHashSet", Data::None); util::map(vm, s); for x in v { util::map_put(vm, s, x, 0)?; } s }; let m = inner(vm, r(a[0])); util::map_put(vm, m, r(a[1]), v)?; Ok(a[0]) };
    g.def("azz/PrefsEdit", ob, "android/content/SharedPreferences$Editor", "m p clear", &[("putString", pe), ("putInt", pe), ("putLong", pe), ("putFloat", pe), ("putBoolean", pe), ("putStringSet", ps), ("remove", |vm, a, _| { let m = inner(vm, r(a[0])); util::map_put(vm, m, r(a[1]), 0)?; Ok(a[0]) }), ("clear", |vm, a, _| { vm.set(r(a[0]), "clear", 1); Ok(a[0]) }), ("commit", |vm, a, _| commit(vm, r(a[0]))), ("apply", |vm, a, _| { commit(vm, r(a[0]))?; NOTHING })]);
    let dp: Native = |vm, _, _| { let n = format!("{}_preferences", vm.ui.package); o(prefs(vm, &n)) };
    g.def("android/preference/PreferenceManager", ob, "", "", &[("getDefaultSharedPreferences", dp), ("setDefaultValues", no)]);
    g.def("androidx/preference/PreferenceManager", ob, "", "", &[("getDefaultSharedPreferences", dp), ("setDefaultValues", no)]);
    g.def("androidx/security/crypto/EncryptedSharedPreferences", ob, "", "", &[("create", |vm, a, m| { let k = (0..m.argc()).filter(|k| m.p(*k) == "Ljava/lang/String;").map(|k| vm.s(r(a[k]))).next().unwrap_or_default(); o(prefs(vm, &k)) })]);

    // Contexts.
    g.def("android/content/Context", ob, "", "", CONTEXT);
    g.def("android/content/ContextWrapper", "android/content/Context", "", "base", &[("<init>", |vm, a, m| { if m.argc() > 0 { vm.set(r(a[0]), "base", a[1]) } NOTHING }), ("attachBaseContext", |vm, a, _| { vm.set(r(a[0]), "base", a[1]); NOTHING }), ("getBaseContext", |vm, a, _| { let b = vm.get(r(a[0]), "base"); Ok(if b == 0 { vm.ui.app as u64 } else { b }) })]);
    g.def("azz/Context", "android/content/Context", "", "", &[]);
    g.def("android/content/res/Resources", ob, "", "", RESOURCES);
    g.def("android/content/res/Resources$Theme", ob, "", "", &[("obtainStyledAttributes", styled), ("resolveAttribute", |vm, a, _| { let id = a[1] as u32; let mut v = vm.ui.theme.get(&id).copied().unwrap_or(Raw { ty: ATTR, data: id }); let mut from = 0; if a[3] == 0 { if vm.ui.deref(v).is_none() { return z(false) } } else { for _ in 0..8 { if v.ty == REF { from = v.data; break } if v.ty == ATTR { match vm.ui.theme.get(&v.data) { Some(t) => v = *t, None => break } } else { break } } match vm.ui.deref(v) { Some(x) => v = x, None => return z(false) } } inflate::fill_value(vm, r(a[2]), v, from); z(true) }), ("applyStyle", |vm, a, _| { vm.ui.use_theme(a[1] as u32, true); NOTHING }), ("setTo", no), ("getResources", |vm, _, _| o(resources(vm))), ("getDrawable", |vm, a, _| drawable(vm, a[1]))]);
    g.def("android/content/res/Configuration", ob, "", "orientation screenWidthDp screenHeightDp smallestScreenWidthDp densityDpi fontScale uiMode screenLayout keyboard touchscreen locale keyboardHidden navigation", &[("<init>", |vm, a, _| { let c = configuration(vm); let f = vm.heap.objs[c as usize].f.clone(); if vm.heap.objs[a[0] as usize].f.len() >= f.len() { vm.heap.objs[a[0] as usize].f[..f.len()].copy_from_slice(&f) } NOTHING }), ("getLocales", |vm, a, _| { let l = vm.new("android/os/LocaleList", Data::None); let x = vm.get(r(a[0]), "locale"); vm.set(l, "l", x); o(l) }), ("setLocale", |vm, a, _| { vm.set(r(a[0]), "locale", a[1]); NOTHING }), ("isLayoutSizeAtLeast", |vm, a, _| z(vm.get(r(a[0]), "screenLayout") & 15 >= a[1])), ("getLayoutDirection", |_, _, _| i(0)), ("setTo", no), ("setToDefaults", no)]);
    g.def("android/os/LocaleList", ob, "", "l", &[("get", load!("l")), ("size", |_, _, _| i(1)), ("isEmpty", |_, _, _| z(false)), ("getDefault", |vm, _, _| { let l = vm.new("android/os/LocaleList", Data::None); let x = vm.call_static("Ljava/util/Locale;", "getDefault()Ljava/util/Locale;", &[])?; vm.set(l, "l", x); o(l) })]);
    g.def("androidx/core/os/ConfigurationCompat", ob, "", "", &[("getLocales", |vm, a, _| vm.call(r(a[0]), "getLocales()Landroid/os/LocaleList;", &[]))]);
    g.def("android/util/DisplayMetrics", ob, "", "density densityDpi widthPixels heightPixels scaledDensity xdpi ydpi", &[]);
    g.def("android/util/TypedValue", ob, "", "type data resourceId string assetCookie density changingConfigurations", &[("applyDimension", |vm, a, _| { let v = gf(a[1]); let d = vm.ui.density; fl(match a[0] { 1 | 2 => v * d, 3 => v * d * 160.0 / 72.0, 4 => v * d * 160.0, 5 => v * d * 160.0 / 25.4, _ => v }) }), ("complexToDimensionPixelSize", |vm, a, _| i((Raw { ty: DIMEN, data: a[0] as u32 }.pixels(vm.ui.density) + 0.5) as i32)), ("complexToDimension", |vm, a, _| fl(Raw { ty: DIMEN, data: a[0] as u32 }.pixels(vm.ui.density))), ("complexToDimensionPixelOffset", |vm, a, _| i(Raw { ty: DIMEN, data: a[0] as u32 }.pixels(vm.ui.density) as i32)), ("getDimension", |vm, a, _| { let v = vm.get(r(a[0]), "data") as u32; fl(Raw { ty: DIMEN, data: v }.pixels(vm.ui.density)) }), ("getFloat", |vm, a, _| fl(gf(vm.get(r(a[0]), "data")))), ("coerceToString", |vm, a, _| { let v = Raw { ty: vm.get(r(a[0]), "type") as u8, data: vm.get(r(a[0]), "data") as u32 }; let s = vm.ui.text_of(v); some(vm, s) })]);
    g.def("android/content/res/AssetManager$AssetInputStream", "java/io/InputStream", "", "", &[]);
    g.def("android/content/res/AssetManager", ob, "", "", &[("open", |vm, a, _| { let n = format!("assets/{}", vm.s(r(a[1])).trim_start_matches('/')); open_asset(vm, &n) }), ("list", |vm, a, _| { let p = vm.s(r(a[1])); let p = if p.is_empty() { "assets/".to_string() } else { format!("assets/{}/", p.trim_matches('/')) }; let mut v: Vec<String> = vm.ui.zip.names().filter_map(|n| n.strip_prefix(&p)).map(|n| n.split('/').next().unwrap_or("").to_string()).collect(); v.sort(); v.dedup(); let v = v.iter().map(|s| vm.str(s)).collect(); o(vm.array("[Ljava/lang/String;", v)) }), ("openFd", |vm, a, _| { let n = format!("assets/{}", vm.s(r(a[1])).trim_start_matches('/')); stored(vm, &n) }), ("openNonAssetFd", |vm, a, m| { let n = vm.s(r(a[m.argc()])); stored(vm, &n) }), ("close", no)]);
    let cc: &[(&'static str, Native)] = &[("getColor", |vm, a, _| i(dr::pick(&color_res(vm, a[1])?, &[dr::ENABLED]) as i32)), ("getDrawable", |vm, a, _| drawable(vm, a[1])), ("getColorStateList", |vm, a, _| { let c = color_res(vm, a[1])?; o(new_color_list(vm, c)) }), ("checkSelfPermission", |_, _, _| i(0)), ("startActivity", |vm, a, _| { app::start_activity(vm, r(a[0]), r(a[1]), -1)?; NOTHING }), ("startForegroundService", |vm, a, _| { app::start_service(vm, r(a[1]))?; NOTHING }), ("getMainExecutor", |vm, _, _| o(single(vm, "azz/MainExecutor"))), ("getSystemService", service_of), ("getExternalFilesDirs", |vm, a, _| vm.call(r(a[0]), "getExternalFilesDirs(Ljava/lang/String;)[Ljava/io/File;", &[a[1]])), ("registerReceiver", |vm, a, _| { if a[1] != 0 { vm.ui.receivers.push((r(a[1]), r(a[2]))) } NOTHING }), ("getString", |vm, a, _| { let s = text_res(vm, a[1])?; o(vm.str(&s)) })];
    g.def("androidx/core/content/ContextCompat", ob, "", "", cc);
    g.def("androidx/appcompat/content/res/AppCompatResources", ob, "", "", cc);
    g.def("androidx/core/content/res/ResourcesCompat", ob, "", "", &[("getColor", |vm, a, _| i(dr::pick(&color_res(vm, a[1])?, &[dr::ENABLED]) as i32)), ("getDrawable", |vm, a, _| drawable(vm, a[1])), ("getColorStateList", |vm, a, _| { let c = color_res(vm, a[1])?; o(new_color_list(vm, c)) }), ("getFont", |vm, _, _| o(graphics::typeface(vm, 0))), ("getFloat", |vm, a, _| fl(dimen(vm, a[1])?))]);
    g.def("com/google/android/material/color/MaterialColors", ob, "", "", &[("getColor", |vm, a, m| { let k = (0..m.argc()).find(|k| m.p(*k) == "I").unwrap_or(1); let v = vm.states(Raw { ty: ATTR, data: a[k] as u32 }); i(v.map_or(if m.p(m.argc() - 1) == "I" && k + 1 < m.argc() { a[m.argc() - 1] as u32 } else { vm.ui.accent }, |c| dr::pick(&c, &[])) as i32) })]);

    g.def("android/content/ContentResolver", ob, "", "", DESCRIPTORS);
    g.add("android/content/ContentResolver", &[("query", no), ("getType", no), ("takePersistableUriPermission", no), ("notifyChange", no), ("registerContentObserver", no), ("unregisterContentObserver", no)]);
    g.def("androidx/core/content/FileProvider", "android/content/ContentProvider", "", "", &[("getUriForFile", |vm, a, _| { let p = io::path(vm, r(a[2])); o(uri(vm, &format!("file://{}", encode(&p, "/")))) })]);
    g.def("android/content/ContentProvider", ob, "", "", &[("getContext", |vm, _, _| o(vm.ui.app))]);
    g.def("android/content/ContentValues", ob, "", "m", &[("put", |vm, a, m| { put(vm, a, m)?; NOTHING }), ("size", |vm, a, _| { let m = inner(vm, r(a[0])); i(util::map(vm, m).live as i32) }), ("get", |vm, a, _| { let m = inner(vm, r(a[0])); o(util::map_get(vm, m, r(a[1]))?.unwrap_or(0)) }), ("getAsString", |vm, a, _| { let m = inner(vm, r(a[0])); match util::map_get(vm, m, r(a[1]))? { Some(v) if v != 0 => { let s = vm.to_s(v)?; o(vm.str(&s)) } _ => NOTHING } }), ("containsKey", |vm, a, _| { let m = inner(vm, r(a[0])); z(util::map_get(vm, m, r(a[1]))?.is_some()) }), ("clear", |vm, a, _| { let m = inner(vm, r(a[0])); util::map(vm, m).clear(); NOTHING })]);

    // Packages.
    g.def("android/content/pm/ApplicationInfo", ob, "", "packageName processName name dataDir sourceDir nativeLibraryDir icon labelRes theme flags targetSdkVersion minSdkVersion uid enabled metaData publicSourceDir", &[("loadLabel", |vm, _, _| { let s = vm.ui.label(); o(vm.str(&s)) }), ("loadIcon", |vm, a, _| o(res_drawable(vm, vm.get(r(a[0]), "icon"))))]);
    g.def("android/content/pm/PackageInfo", ob, "", "packageName versionName versionCode code applicationInfo firstInstallTime lastUpdateTime signatures requestedPermissions activities services signingInfo", &[("getLongVersionCode", load!("code"))]);
    g.def("androidx/core/content/pm/PackageInfoCompat", ob, "", "", &[("getLongVersionCode", |vm, a, _| Ok(vm.get(r(a[0]), "code")))]);
    let pm: &[(&'static str, Native)] = &[("getPackageInfo", |vm, a, _| { own(vm, a[1])?; o(package_info(vm)) }), ("getApplicationInfo", |vm, a, _| { own(vm, a[1])?; o(app_info(vm)) }), ("getApplicationLabel", |vm, _, _| { let s = vm.ui.label(); o(vm.str(&s)) }), ("getApplicationIcon", |vm, _, _| { let a = app_info(vm); o(res_drawable(vm, vm.get(a, "icon"))) }), ("hasSystemFeature", |vm, a, _| { let f = vm.s(r(a[1])); z(match f.as_str() { "android.software.leanback" | "android.hardware.type.television" => vm.ui.tv, "android.hardware.touchscreen" => !vm.ui.tv, "android.hardware.screen.portrait" | "android.hardware.screen.landscape" => true, _ => false }) }), ("queryIntentActivities", |vm, _, _| o(vm.list_of(vec![]))), ("queryBroadcastReceivers", |vm, _, _| o(vm.list_of(vec![]))), ("queryIntentServices", |vm, _, _| o(vm.list_of(vec![]))), ("getInstalledPackages", |vm, _, _| { let p = package_info(vm); o(vm.list_of(vec![p])) }), ("getInstalledApplications", |vm, _, _| { let p = app_info(vm); o(vm.list_of(vec![p])) }), ("resolveActivity", |vm, a, _| { let t = app::resolve(vm, r(a[1])); if t.is_empty() { NOTHING } else { o(vm.new("android/content/pm/ResolveInfo", Data::None)) } }), ("checkPermission", |_, _, _| i(0)), ("getLaunchIntentForPackage", |vm, a, _| { if own(vm, a[1]).is_err() { return NOTHING } let x = vm.new("android/content/Intent", Data::None); let s = vm.str("android.intent.action.MAIN"); vm.set(x, "act", s as u64); let n = app::launcher(vm); let n = vm.str(&n); component(vm, x, n); o(x) }), ("getLeanbackLaunchIntentForPackage", no), ("getInstallerPackageName", no), ("setComponentEnabledSetting", no), ("getComponentEnabledSetting", |_, _, _| i(0)), ("canRequestPackageInstalls", |_, _, _| z(false)), ("getActivityInfo", |vm, _, _| { let x = vm.new("android/content/pm/ActivityInfo", Data::None); let a = app_info(vm); for n in ["packageName", "metaData", "theme", "icon", "labelRes"] { let v = vm.get(a, n); vm.set(x, n, v) } o(x) }), ("getPackagesForUid", |vm, _, _| { let s = vm.ui.package.clone(); let s = vm.str(&s); o(vm.array("[Ljava/lang/String;", vec![s])) })];
    g.def("android/content/pm/PackageManager", ob, "", "", pm);
    g.def("android/content/pm/ResolveInfo", ob, "", "activityInfo", &[]);
    g.def("android/content/pm/ActivityInfo", ob, "", "packageName name metaData theme icon labelRes applicationInfo", &[]);
    g.def("android/content/pm/Signature", ob, "", "", &[]);

    // Clipboard.
    g.def("android/content/ClipData", ob, "", "t", &[("newPlainText", |vm, a, _| { let c = vm.new("android/content/ClipData", Data::None); vm.set(c, "t", a[1]); o(c) }), ("getItemCount", |_, _, _| i(1)), ("getItemAt", |vm, a, _| { let c = vm.new("android/content/ClipData$Item", Data::None); let t = vm.get(r(a[0]), "t"); vm.set(c, "t", t); o(c) }), ("getDescription", |vm, _, _| o(vm.new("android/content/ClipDescription", Data::None)))]);
    g.def("android/content/ClipData$Item", ob, "", "t", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "t", a[1]); NOTHING }), ("getText", load!("t")), ("coerceToText", load!("t")), ("getUri", no), ("getIntent", no)]);
    g.def("android/content/ClipDescription", ob, "", "", &[("hasMimeType", |vm, a, _| z(vm.s(r(a[1])).starts_with("text/"))), ("getLabel", no)]);
    g.def("android/content/ClipboardManager", ob, "", "", &[("setPrimaryClip", |vm, a, _| { let t = r(vm.get(r(a[1]), "t")); let s = seq(vm, t)?; vm.ui.clip = Some(s); NOTHING }), ("getPrimaryClip", |vm, _, _| { let Some(s) = vm.ui.clip.clone() else { return NOTHING }; let c = vm.new("android/content/ClipData", Data::None); let s = vm.str(&s); vm.set(c, "t", s as u64); o(c) }), ("hasPrimaryClip", |vm, _, _| z(vm.ui.clip.is_some())), ("getPrimaryClipDescription", |vm, _, _| if vm.ui.clip.is_some() { o(vm.new("android/content/ClipDescription", Data::None)) } else { NOTHING }), ("clearPrimaryClip", |vm, _, _| { vm.ui.clip = None; NOTHING }), ("setText", |vm, a, _| { let s = seq(vm, r(a[1]))?; vm.ui.clip = Some(s); NOTHING }), ("getText", |vm, _, _| { let s = vm.ui.clip.clone(); some(vm, s) }), ("hasText", |vm, _, _| z(vm.ui.clip.is_some()))]);

    // Services of the system. What is not named here answers 0, false or null, which fits a device without the part.
    g.def("android/os/PowerManager", ob, "", "", &[("newWakeLock", |vm, _, _| o(vm.new("android/os/PowerManager$WakeLock", Data::None))), ("isScreenOn", |_, _, _| z(true)), ("isInteractive", |_, _, _| z(true)), ("isPowerSaveMode", |_, _, _| z(false)), ("isIgnoringBatteryOptimizations", |_, _, _| z(true))]);
    g.def("android/os/PowerManager$WakeLock", ob, "", "held", &[("acquire", |vm, a, _| { vm.set(r(a[0]), "held", 1); NOTHING }), ("release", |vm, a, _| { vm.set(r(a[0]), "held", 0); NOTHING }), ("isHeld", |vm, a, _| z(vm.get(r(a[0]), "held") != 0)), ("setReferenceCounted", no)]);
    g.def("android/media/AudioManager", ob, "", "", &[("getStreamVolume", |_, _, _| i(7)), ("getStreamMaxVolume", |_, _, _| i(15)), ("requestAudioFocus", |_, _, _| i(1)), ("abandonAudioFocus", |_, _, _| i(1)), ("getRingerMode", |_, _, _| i(2))]);
    g.def("android/view/inputmethod/InputMethodManager", ob, "", "", &[("showSoftInput", |_, _, _| z(true)), ("hideSoftInputFromWindow", |_, _, _| z(true)), ("isActive", |vm, _, _| z(vm.ui.focus != 0)), ("toggleSoftInput", no), ("restartInput", no)]);
    g.def("android/app/UiModeManager", ob, "", "", &[("getCurrentModeType", |vm, _, _| i(if vm.ui.tv { 4 } else { 1 })), ("getNightMode", |vm, _, _| i(if vm.ui.night { 2 } else { 1 })), ("setNightMode", no)]);
    g.def("android/app/ActivityManager", ob, "", "", &[("getRunningServices", |vm, _, _| { let v = vm.ui.services.clone(); let mut q = vec![]; for s in v { let n = vm.class_name(s); let n = vm.str(&n); let c = vm.new("android/content/ComponentName", Data::None); vm.set(c, "cls", n as u64); let i = vm.new("android/app/ActivityManager$RunningServiceInfo", Data::None); vm.set(i, "service", c as u64); q.push(i) } o(vm.list_of(q)) }), ("getMemoryClass", |_, _, _| i(256)), ("getLargeMemoryClass", |_, _, _| i(512)), ("isLowRamDevice", |_, _, _| z(false)), ("getRunningAppProcesses", |vm, _, _| o(vm.list_of(vec![]))), ("getRunningTasks", |vm, _, _| o(vm.list_of(vec![]))), ("getAppTasks", |vm, _, _| o(vm.list_of(vec![]))), ("getMemoryInfo", |vm, a, _| { for (n, v) in [("availMem", 1u64 << 30), ("totalMem", 2 << 30), ("threshold", 64 << 20)] { vm.set(r(a[1]), n, v) } NOTHING }), ("isUserAMonkey", |_, _, _| z(false))]);
    g.def("android/app/ActivityManager$RunningServiceInfo", ob, "", "service foreground", &[]);
    g.def("android/app/ActivityManager$MemoryInfo", ob, "", "availMem totalMem threshold lowMemory", &[]);
    g.def("android/hardware/SensorManager", ob, "", "", &[("getSensorList", |vm, _, _| o(vm.list_of(vec![])))]);
    g.def("android/os/BatteryManager", ob, "", "", &[("getIntProperty", |_, a, _| i(if a[1] == 4 { 100 } else { 0 })), ("isCharging", |_, _, _| z(true))]);
    g.def("android/provider/Settings", ob, "", "", &[("canDrawOverlays", |_, _, _| z(true))]);
    for n in ["android/provider/Settings$Secure", "android/provider/Settings$System", "android/provider/Settings$Global"] { g.def(n, ob, "", "", &[("getString", |vm, a, _| { let k = vm.opt(r(a[1])).unwrap_or_default(); if k == "android_id" { let mut h = 0xcbf2_9ce4_8422_2325u64; for b in vm.ui.package.clone().bytes() { h = (h ^ b as u64).wrapping_mul(0x100_0000_01b3) } return o(vm.str(&format!("{h:016x}"))) } NOTHING }), ("getInt", |vm, a, m| if m.argc() > 2 { Ok(a[2]) } else { Err(vm.throw("java/lang/RuntimeException", "setting not found")) }), ("getFloat", |_, a, m| Ok(if m.argc() > 2 { a[2] } else { 1f32.to_bits() as u64 })), ("putInt", |_, _, _| z(false)), ("canWrite", |_, _, _| z(false))]) }

    // Tools.
    let mut lg: Vec<(&'static str, Native)> = ["v", "d", "i", "w", "e", "wtf"].iter().map(|n| (*n, log as Native)).collect();
    lg.extend::<[(&'static str, Native); 3]>([("println", |_, _, _| i(0)), ("isLoggable", |_, a, _| z(a[1] as i32 >= 4)), ("getStackTraceString", |vm, a, _| { let s = if a[0] == 0 { String::new() } else { describe(vm, r(a[0])) }; o(vm.str(&s)) })]);
    g.def("android/util/Log", ob, "", "", &lg);
    g.def("android/os/SystemClock", ob, "", "", &[("elapsedRealtime", |vm, _, _| l(touch::now(vm))), ("uptimeMillis", |vm, _, _| l(touch::now(vm))), ("currentThreadTimeMillis", |vm, _, _| l(touch::now(vm))), ("elapsedRealtimeNanos", |vm, _, _| l(vm.t0.elapsed().as_nanos() as i64)), ("sleep", |vm, a, _| { vm.sleep(a[0] as i64)?; NOTHING }), ("setCurrentTimeMillis", |_, _, _| z(false))]);
    g.def("android/os/Environment", ob, "", "", &[("getExternalStorageDirectory", |vm, _, _| dir(vm, "/sdcard")), ("getExternalStorageState", |vm, _, _| o(vm.str("mounted"))), ("getExternalStoragePublicDirectory", |vm, a, _| { let t = vm.opt(r(a[0])).unwrap_or_default(); dir(vm, &format!("/sdcard/{t}")) }), ("getDataDirectory", |vm, _, _| o(io::file(vm, "/data"))), ("getRootDirectory", |vm, _, _| o(io::file(vm, "/system"))), ("isExternalStorageEmulated", |_, _, _| z(true)), ("isExternalStorageManager", |_, _, _| z(true)), ("isExternalStorageRemovable", |_, _, _| z(false))]);
    g.def("android/os/Process", ob, "", "", &[("myPid", |_, _, _| i(std::process::id() as i32)), ("myUid", |_, _, _| i(10001)), ("myTid", |vm, _, _| i(vm.th.id as i32)), ("killProcess", |vm, _, _| { vm.ui.quit = true; NOTHING }), ("setThreadPriority", no), ("getElapsedCpuTime", |vm, _, _| l(touch::now(vm)))]);
    g.def("android/os/StatFs", ob, "", "", &[("getAvailableBytes", |_, _, _| l(4 << 30)), ("getFreeBytes", |_, _, _| l(4 << 30)), ("getTotalBytes", |_, _, _| l(16 << 30)), ("getBlockSizeLong", |_, _, _| l(4096)), ("getAvailableBlocksLong", |_, _, _| l(1 << 20)), ("getBlockCountLong", |_, _, _| l(4 << 20)), ("getBlockSize", |_, _, _| i(4096)), ("getAvailableBlocks", |_, _, _| i(1 << 20)), ("getBlockCount", |_, _, _| i(4 << 20))]);
    g.def("android/text/TextUtils", ob, "", "", &[
        ("isEmpty", |vm, a, _| { if a[0] == 0 { return z(true) } let n = vm.call(r(a[0]), "length()I", &[])?; z(n == 0) }), ("equals", |vm, a, _| { if a[0] == a[1] { return z(true) } if a[0] == 0 || a[1] == 0 { return z(false) } z(seq(vm, r(a[0]))? == seq(vm, r(a[1]))?) }), ("isDigitsOnly", |vm, a, _| { let s = seq(vm, r(a[0]))?; z(s.chars().all(|c| c.is_numeric())) }), ("isGraphic", |vm, a, m| { if m.p(0) == "C" { return z(a[0] > 32) } let s = seq(vm, r(a[0]))?; z(s.chars().any(|c| !c.is_whitespace())) }), ("getTrimmedLength", |vm, a, _| { let s = seq(vm, r(a[0]))?; i(s.trim().encode_utf16().count() as i32) }), ("htmlEncode", |vm, a, _| { let s = vm.s(r(a[0])).replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('\'', "&#39;").replace('"', "&quot;"); o(vm.str(&s)) }),
        ("join", |vm, a, _| { let d = seq(vm, r(a[0]))?; let mut v = vec![]; for x in vm.items(r(a[1]))? { v.push(vm.to_s(x)?) } let s = v.join(&d); o(vm.str(&s)) }), ("split", |vm, a, _| { let s = vm.s(r(a[0])); if s.is_empty() { return o(vm.array("[Ljava/lang/String;", vec![])) } vm.call(r(a[0]), "split(Ljava/lang/String;I)[Ljava/lang/String;", &[a[1], u32::MAX as u64]) }), ("concat", |vm, a, _| { let b = vm.new("android/text/SpannableStringBuilder", Data::Buf(vec![])); for x in vm.items(r(a[0]))? { vm.call(b, "append(Ljava/lang/CharSequence;)Landroid/text/SpannableStringBuilder;", &[x as u64])?; } o(b) }), ("substring", |vm, a, _| { let s = vm.call(r(a[0]), "subSequence(II)Ljava/lang/CharSequence;", &[a[1], a[2]])?; let s = seq(vm, r(s))?; o(vm.str(&s)) }), ("indexOf", |vm, a, m| { let s = seq(vm, r(a[0]))?; let s = vm.str(&s); if m.p(1) == "C" { vm.call(s, "indexOf(I)I", &[a[1]]) } else { let t = seq(vm, r(a[1]))?; let t = vm.str(&t); vm.call(s, "indexOf(Ljava/lang/String;)I", &[t as u64]) } }),
        ("ellipsize", |vm, a, _| { let s = seq(vm, r(a[0]))?; let p = graphics::pt(vm, a[1]).clone(); let w = gf(a[2]); if paint::text_width(&p, &s) <= w { return Ok(a[0]) } let mut t = s; while !t.is_empty() && paint::text_width(&p, &t) + paint::text_width(&p, "…") > w { t.pop(); } let t = t + "…"; o(vm.str(&t)) }), ("stringOrSpannedString", |_, a, _| Ok(a[0])), ("copySpansFrom", no),
    ]);
    g.def("android/telephony/PhoneNumberUtils", ob, "", "", &[("formatNumber", |_, a, _| Ok(a[0])), ("isGlobalPhoneNumber", |vm, a, _| { let s = vm.s(r(a[0])); z(!s.is_empty() && s.chars().all(|c| c.is_ascii_digit() || "+-. ()#*".contains(c))) })]);
    let pq: &[(&'static str, Native)] = &[("<init>", |vm, a, _| { vm.set(r(a[0]), "first", a[1]); vm.set(r(a[0]), "second", a[2]); NOTHING }), ("create", |vm, a, m| o(pair(vm, a[0], a[1], m))), ("equals", |vm, a, _| { if a[1] == 0 || vm.class_of(r(a[0])) != vm.class_of(r(a[1])) { return z(false) } for n in ["first", "second"] { let (x, y) = (vm.get(r(a[0]), n), vm.get(r(a[1]), n)); if !vm.equals(r(x), r(y))? { return z(false) } } z(true) }), ("hashCode", |vm, a, _| { let (x, y) = (r(vm.get(r(a[0]), "first")), r(vm.get(r(a[0]), "second"))); i(vm.hash(x)? ^ vm.hash(y)?) }), ("toString", |vm, a, _| { let (x, y) = (r(vm.get(r(a[0]), "first")), r(vm.get(r(a[0]), "second"))); let s = format!("Pair{{{} {}}}", vm.to_s(x)?, vm.to_s(y)?); o(vm.str(&s)) })];
    g.def("android/util/Pair", ob, "", "first second", pq);
    g.def("androidx/core/util/Pair", ob, "", "first second", pq);
    let sz: &[(&'static str, Native)] = &[("<init>", |vm, a, _| { vm.set(r(a[0]), "w", a[1]); vm.set(r(a[0]), "h", a[2]); NOTHING }), ("getWidth", load!("w")), ("getHeight", load!("h"))];
    g.def("android/util/Size", ob, "", "w h", sz);
    g.def("android/util/SizeF", ob, "", "w h", sz);
    g.def("android/util/Property", ob, "", "name", &[("getName", load!("name")), ("<init>", |vm, a, _| { vm.set(r(a[0]), "name", a[2]); NOTHING })]);
    for n in ["android/util/SparseArray", "android/util/SparseIntArray", "android/util/SparseBooleanArray", "android/util/SparseLongArray", "android/util/LongSparseArray", "androidx/collection/SparseArrayCompat", "androidx/collection/LongSparseArray"] { g.def(n, ob, "", "v", SPARSE) }
    g.same("android/util/ArrayMap androidx/collection/ArrayMap androidx/collection/SimpleArrayMap", "java/util/LinkedHashMap", "");
    g.same("android/util/ArraySet androidx/collection/ArraySet", "java/util/LinkedHashSet", "");
    let am: &[(&'static str, Native)] = &[("keyAt", |vm, a, _| { let k = util::map(vm, r(a[0])).iter().nth(a[1] as usize).map_or(0, |x| x.0); o(k) }), ("valueAt", |vm, a, m| { let k = util::map(vm, r(a[0])).iter().nth(a[1] as usize).map_or(0, |x| if m.info.name.is_empty() { x.0 } else { x.1 }); o(k) }), ("indexOfKey", |vm, a, _| { let v: Vec<Ref> = util::map(vm, r(a[0])).iter().map(|x| x.0).collect(); for (n, k) in v.into_iter().enumerate() { if vm.equals(k, r(a[1]))? { return i(n as i32) } } i(-1) })];
    for n in ["android/util/ArrayMap", "androidx/collection/ArrayMap", "androidx/collection/SimpleArrayMap"] { g.add(n, am) }
    let lru: &[(&'static str, Native)] = &[("<init>", |vm, a, _| { vm.set(r(a[0]), "max", a[1]); NOTHING }), ("get", |vm, a, _| { let m = inner(vm, r(a[0])); if let Some(v) = util::map_get(vm, m, r(a[1]))? { util::map_del(vm, m, r(a[1]))?; util::map_put(vm, m, r(a[1]), v)?; return o(v) } let v = vm.call(r(a[0]), "create(Ljava/lang/Object;)Ljava/lang/Object;", &[a[1]])?; if v != 0 { util::map_put(vm, m, r(a[1]), r(v))?; } Ok(v) }),
        ("put", |vm, a, _| { let me = r(a[0]); let m = inner(vm, me); let old = util::map_del(vm, m, r(a[1]))?.unwrap_or(0); util::map_put(vm, m, r(a[1]), r(a[2]))?; const S: &str = "sizeOf(Ljava/lang/Object;Ljava/lang/Object;)I"; let mut n = 0; for (k, v) in util::pairs(vm, m)? { n += vm.call(me, S, &[k as u64, v as u64])? as i32 } let max = vm.get(me, "max") as i32; while n > max { let Some((k, v)) = util::map(vm, m).iter().next() else { break }; n -= vm.call(me, S, &[k as u64, v as u64])? as i32; util::map_del(vm, m, k)?; vm.call(me, "entryRemoved(ZLjava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", &[1, k as u64, v as u64, 0])?; } o(old) }),
        ("sizeOf", |_, _, _| i(1)), ("create", no), ("entryRemoved", no), ("remove", |vm, a, _| { let m = inner(vm, r(a[0])); o(util::map_del(vm, m, r(a[1]))?.unwrap_or(0)) }), ("evictAll", |vm, a, _| { let m = inner(vm, r(a[0])); util::map(vm, m).clear(); NOTHING }), ("size", |vm, a, _| { let m = inner(vm, r(a[0])); i(util::map(vm, m).live as i32) }), ("maxSize", load!("max")), ("snapshot", |vm, a, _| o(inner(vm, r(a[0])))), ("trimToSize", no), ("resize", |vm, a, _| { vm.set(r(a[0]), "max", a[1]); NOTHING })];
    g.def("android/util/LruCache", ob, "", "m max", lru);
    g.def("androidx/collection/LruCache", ob, "", "m max", lru);
    g.def("androidx/core/os/BundleKt", ob, "", "", &[("bundleOf", |vm, a, m| { let b = vm.new("android/os/Bundle", Data::None); let t = inner(vm, b); if m.argc() > 0 { for p in vm.items(r(a[0]))? { let k = vm.call(p, "getFirst()Ljava/lang/Object;", &[])?; let v = vm.call(p, "getSecond()Ljava/lang/Object;", &[])?; util::map_put(vm, t, r(k), r(v))?; } } o(b) })]);
    g.def("android/util/AttributeSetCompat", ob, "", "", &[]);
    g.def("android/os/Trace", ob, "", "", &[("beginSection", no), ("endSection", no)]);
    g.def("android/os/Debug", ob, "", "", &[("isDebuggerConnected", |_, _, _| z(false)), ("getNativeHeapAllocatedSize", |_, _, _| l(1 << 20))]);
}
fn service_of(vm: &mut Vm, a: &[u64], m: &Method) -> R { let _ = m; let n = match vm.d(r(a[1])) { Data::Class(c) => vm.java_name(*c).replace('.', "/"), _ => return NOTHING }; if n == "android/view/LayoutInflater" { let l = vm.new("android/view/LayoutInflater", Data::None); vm.set(l, "ctx", a[0]); return o(l) } o(single(vm, &n)) }
