//! java.lang: Object, Throwable, Enum and System. Class and reflection are in reflect.rs.
use super::*;
use std::time::{SystemTime, UNIX_EPOCH};

pub fn millis() -> i64 { SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |d| d.as_millis() as i64) }

pub fn cls(vm: &Vm, r: u64) -> u32 { match vm.d(r as Ref) { Data::Class(c) => *c, _ => 0 } }

pub fn static_value(vm: &mut Vm, class: &'static str, name: &str) -> Result<Option<u64>, Stop> {
    let prim = |vm: &mut Vm, d: &str| { let c = vm.class(d); Ok(Some(vm.class_object(c) as u64)) };
    match (class, name) {
        ("java/lang/Integer", "TYPE") => return prim(vm, "I"), ("java/lang/Long", "TYPE") => return prim(vm, "J"), ("java/lang/Boolean", "TYPE") => return prim(vm, "Z"), ("java/lang/Float", "TYPE") => return prim(vm, "F"),
        ("java/lang/Double", "TYPE") => return prim(vm, "D"), ("java/lang/Character", "TYPE") => return prim(vm, "C"), ("java/lang/Byte", "TYPE") => return prim(vm, "B"), ("java/lang/Short", "TYPE") => return prim(vm, "S"), ("java/lang/Void", "TYPE") => return prim(vm, "V"),
        ("java/lang/Boolean", "TRUE") => return Ok(Some(vm.boxed("Z", 1) as u64)), ("java/lang/Boolean", "FALSE") => return Ok(Some(vm.boxed("Z", 0) as u64)),
        ("java/lang/System", "out" | "err" | "in") => return io::standard(vm, name).map(Some),
        ("java/lang/String", "CASE_INSENSITIVE_ORDER") => { let c = vm.new("azz/Cmp", Data::None); vm.set(c, "kind", 4); return Ok(Some(c as u64)) }
        _ => {}
    }
    Ok(None)
}

/// System.getProperties(). Libraries find out by them that they are on Android.
fn properties(vm: &mut Vm) -> Result<Ref, Stop> {
    if let Some(p) = vm.globals.get("properties") { return Ok(*p) }
    let c = vm.class("Ljava/util/Properties;");
    let p = vm.construct(c, "<init>()V", &[])?;
    vm.globals.insert("properties".into(), p);
    let mut build = |class: &str, n: &str| -> Result<String, Stop> { let v = vm.get_static(class, n)?; Ok(vm.s(v as Ref)) };
    let agent = format!("Dalvik/2.1.0 (Linux; U; Android {}; {} Build/{})", build("Landroid/os/Build$VERSION;", "RELEASE")?, build("Landroid/os/Build;", "MODEL")?, build("Landroid/os/Build;", "ID")?);
    let cache = crate::ui::content::data(vm, "cache");
    if let Some(d) = io::real(vm, &cache) { let _ = std::fs::create_dir_all(d); }
    let android = "The Android Project";
    for (k, v) in [
        ("java.vm.name", "Dalvik"), ("java.vm.version", "2.1.0"), ("java.vm.vendor", android), ("java.vm.vendor.url", "http://www.android.com/"), ("java.vm.specification.name", "Dalvik Virtual Machine Specification"), ("java.vm.specification.vendor", android), ("java.vm.specification.version", "0.9"),
        ("java.version", "0"), ("java.vendor", android), ("java.vendor.url", "http://www.android.com/"), ("java.specification.name", "Dalvik Core Library"), ("java.specification.vendor", android), ("java.specification.version", "0.9"), ("java.runtime.name", "Android Runtime"), ("java.runtime.version", "0.9"),
        ("java.class.version", "50.0"), ("java.class.path", "."), ("java.home", "/apex/com.android.art"), ("java.library.path", "/system/lib64"), ("java.net.preferIPv6Addresses", "false"), ("java.io.tmpdir", &cache), ("http.agent", &agent),
        ("os.name", "Linux"), ("os.arch", "aarch64"), ("os.version", "6.1"), ("user.dir", "/"), ("user.home", ""), ("user.name", "u0_a1"), ("file.encoding", "UTF-8"), ("file.separator", "/"), ("path.separator", ":"), ("line.separator", "\n"),
    ] { let (k, v) = (vm.str(k), vm.str(v)); vm.call(p, "setProperty(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Object;", &[k as u64, v as u64])?; }
    Ok(p)
}
/// The text of a system property, or null.
pub fn property(vm: &mut Vm, name: u64) -> R { let p = properties(vm)?; vm.call(p, "getProperty(Ljava/lang/String;)Ljava/lang/String;", &[name]) }
fn key(vm: &mut Vm, k: u64) -> Result<(), Stop> { if k == 0 { return Err(vm.npe("key can't be null")) } if vm.text16(k as Ref).is_empty() { return Err(vm.throw("java/lang/IllegalArgumentException", "key can't be empty")) } Ok(()) }

fn copy_data(d: &Data) -> Option<Data> {
    Some(match d {
        Data::Bytes(v) => Data::Bytes(v.clone()), Data::Chars(v) => Data::Chars(v.clone()), Data::Shorts(v) => Data::Shorts(v.clone()), Data::Ints(v) => Data::Ints(v.clone()), Data::Longs(v) => Data::Longs(v.clone()),
        Data::Floats(v) => Data::Floats(v.clone()), Data::Doubles(v) => Data::Doubles(v.clone()), Data::Refs(v) => Data::Refs(v.clone()), Data::List(v) => Data::List(v.clone()), Data::Boxed(b) => Data::Boxed(*b), Data::Matrix(m) => Data::Matrix(*m),
        Data::Map(m) => Data::Map(Box::new(JMap { ents: m.ents.clone(), index: m.index.clone(), live: m.live, sorted: m.sorted, cmp: m.cmp, lru: m.lru, changes: 0 })), Data::None => Data::None, Data::Str(s) => Data::Str(s.clone()), _ => return None,
    })
}
pub fn clone(vm: &mut Vm, r: Ref) -> R {
    let Some(d) = copy_data(vm.d(r)) else { return Err(vm.throw("java/lang/CloneNotSupportedException", "")) };
    let c = vm.new_of(vm.class_of(r), d);
    vm.heap.objs[c as usize].f = vm.heap.objs[r as usize].f.clone();
    o(c)
}

/// Copy part of an array, as System.arraycopy does.
fn array_copy(vm: &mut Vm, a: &[u64]) -> R {
    let (s, sp, t, tp, n) = (a[0] as Ref, a[1] as i32, a[2] as Ref, a[3] as i32, a[4] as i32);
    if s == 0 || t == 0 { return Err(vm.npe("arraycopy")) }
    let (sl, tl) = (crate::interp::array_len(vm.d(s)) as i64, crate::interp::array_len(vm.d(t)) as i64);
    if sp < 0 || tp < 0 || n < 0 || sp as i64 + n as i64 > sl || tp as i64 + n as i64 > tl { let m = format!("arraycopy: srcPos={sp} dstPos={tp} length={n} src.length={sl} dst.length={tl}"); return Err(vm.throw("java/lang/ArrayIndexOutOfBoundsException", &m)) }
    let (sp, tp, n) = (sp as usize, tp as usize, n as usize);
    if s == t {
        macro_rules! within { ($($k:ident)*) => { match vm.dm(s) { $(Data::$k(v) => v.copy_within(sp..sp + n, tp),)* _ => {} } } }
        within!(Bytes Chars Shorts Ints Longs Floats Doubles Refs);
        return NOTHING;
    }
    let from = std::mem::replace(vm.dm(s), Data::None);
    macro_rules! copy { ($($k:ident)*) => { match (&from, vm.dm(t)) { $((Data::$k(x), Data::$k(y)) => { y[tp..tp + n].copy_from_slice(&x[sp..sp + n]); true })* _ => false } } }
    let done = copy!(Bytes Chars Shorts Ints Longs Floats Doubles Refs);
    *vm.dm(s) = from;
    if done { NOTHING } else { Err(vm.throw("java/lang/ArrayStoreException", "arrays of different types")) }
}

pub fn register(r: &mut Registry) {
    r.def("java/lang/Object", "", "", "", &[
        ("<init>", |_, _, _| NOTHING), ("equals", |_, a, _| z(a[0] == a[1])), ("hashCode", |_, a, _| i((a[0] as u32).wrapping_mul(0x9E37_79B1) as i32 & 0xfff_ffff)), ("getClass", |vm, a, _| { let c = vm.class_of(a[0] as Ref); o(vm.class_object(c)) }),
        ("toString", |vm, a, _| { let s = format!("{}@{:x}", vm.class_name(a[0] as Ref), vm.hash(a[0] as Ref)?); o(vm.str(&s)) }), ("clone", |vm, a, _| clone(vm, a[0] as Ref)), ("finalize", |_, _, _| NOTHING),
        ("notify", |vm, a, _| conc::notify(vm, a[0] as Ref, false)), ("notifyAll", |vm, a, _| conc::notify(vm, a[0] as Ref, true)), ("wait()", |vm, a, _| conc::wait(vm, a[0] as Ref, None)), ("wait", |vm, a, m| { let ns = conc::for_ever(vm, a[1], if m.argc() > 1 { a[2] } else { 0 })?; conc::wait(vm, a[0] as Ref, ns) }),
    ]);
    r.iface("java/lang/Comparable", "", &[]); r.iface("java/lang/Cloneable", "", &[]); r.iface("java/io/Serializable", "", &[]); r.iface("java/lang/Runnable", "", &[]); r.iface("java/lang/AutoCloseable", "", &[]); r.iface("java/io/Closeable", "java/lang/AutoCloseable", &[]); r.iface("java/io/Flushable", "", &[]);
    r.iface("java/lang/Appendable", "", &[]);
    r.def("java/lang/Void", "java/lang/Object", "", "", &[]);

    r.def("java/lang/Enum", "java/lang/Object", "java/lang/Comparable java/io/Serializable", "name ordinal", &[
        ("<init>", |vm, a, _| { vm.set(a[0] as Ref, "name", a[1]); vm.set(a[0] as Ref, "ordinal", a[2]); NOTHING }), ("name", |vm, a, _| Ok(vm.get(a[0] as Ref, "name"))), ("toString", |vm, a, _| Ok(vm.get(a[0] as Ref, "name"))), ("ordinal", |vm, a, _| Ok(vm.get(a[0] as Ref, "ordinal"))),
        ("compareTo", |vm, a, _| i(vm.get(a[0] as Ref, "ordinal") as i32 - vm.get(a[1] as Ref, "ordinal") as i32)), ("hashCode", |vm, a, _| i(vm.get(a[0] as Ref, "ordinal") as i32 * 31 + 17)), ("getDeclaringClass", |vm, a, _| { let mut c = vm.class_of(a[0] as Ref); let e = vm.class("Ljava/lang/Enum;"); while vm.classes[c as usize].sup != e && vm.classes[c as usize].sup != 0 { c = vm.classes[c as usize].sup } o(vm.class_object(c)) }),
    ]);

    r.def("java/lang/Throwable", "java/lang/Object", "java/io/Serializable", "message cause trace suppressed", &[
        ("<init>", |vm, a, m| {
            let r = a[0] as Ref;
            for k in 0..m.argc().min(2) { match m.p(k) { "Ljava/lang/Throwable;" => { vm.set(r, "cause", a[k + 1]); if k == 0 && a[1] != 0 { let s = vm.to_s(a[1] as Ref)?; let s = vm.str(&s); vm.set(r, "message", s as u64) } } "Ljava/lang/String;" => vm.set(r, "message", a[k + 1]), "Ljava/lang/Object;" => { let s = vm.to_s(a[k + 1] as Ref)?; let s = vm.str(&s); vm.set(r, "message", s as u64) } _ => {} } }
            // The last of four parameters says whether there is a trace at all, and a class may have its own idea of one.
            if m.argc() == 4 && a[4] == 0 { return NOTHING }
            if vm.overrides(r, "fillInStackTrace()Ljava/lang/Throwable;").is_some() { vm.call(r, "fillInStackTrace()Ljava/lang/Throwable;", &[])?; } else { vm.fill_trace(r) }
            NOTHING
        }),
        ("getMessage", |vm, a, _| Ok(vm.get(a[0] as Ref, "message"))), ("getLocalizedMessage", |vm, a, _| vm.call(a[0] as Ref, "getMessage()Ljava/lang/String;", &[])), ("getCause", |vm, a, _| Ok(vm.get(a[0] as Ref, "cause"))), ("initCause", |vm, a, _| { vm.set(a[0] as Ref, "cause", a[1]); Ok(a[0]) }),
        ("toString", |vm, a, _| { let c = vm.class_name(a[0] as Ref); let m = vm.call(a[0] as Ref, "getMessage()Ljava/lang/String;", &[])? as Ref; let s = if m == 0 { c } else { format!("{c}: {}", vm.s(m)) }; o(vm.str(&s)) }),
        ("fillInStackTrace", |vm, a, _| { vm.fill_trace(a[0] as Ref); vm.set(a[0] as Ref, "trace", 0); Ok(a[0]) }), ("getStackTrace", |vm, a, _| { let t = vm.get(a[0] as Ref, "trace"); if t != 0 { return clone(vm, t as Ref) } let v = vm.trace(a[0] as Ref); conc::elements(vm, &v) }), ("setStackTrace", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("stackTrace")) } let t = clone(vm, a[1] as Ref)?; vm.set(a[0] as Ref, "trace", t); NOTHING }),
        ("addSuppressed", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("Cannot suppress a null exception.")) } if a[1] == a[0] { return Err(vm.throw("java/lang/IllegalArgumentException", "Self-suppression not permitted")) } if vm.get(a[0] as Ref, "suppressed") == 0 { let l = vm.list_of(vec![]); vm.set(a[0] as Ref, "suppressed", l as u64) } let l = vm.get(a[0] as Ref, "suppressed"); util::list(vm, l).push(a[1] as Ref); NOTHING }),
        ("getSuppressed", |vm, a, _| { let l = vm.get(a[0] as Ref, "suppressed") as Ref; let v = vm.items(l)?; o(vm.array("[Ljava/lang/Throwable;", v)) }),
        ("printStackTrace()", |vm, a, _| { let e = vm.get_static("Ljava/lang/System;", "err")?; vm.call(a[0] as Ref, "printStackTrace(Ljava/io/PrintStream;)V", &[e]) }), ("printStackTrace", |vm, a, _| { let s = describe(vm, a[0] as Ref); let s = vm.str(&s); vm.call(a[1] as Ref, "println(Ljava/lang/String;)V", &[s as u64]) }),
    ]);
    for (sup, names) in [
        ("java/lang/Throwable", "java/lang/Exception java/lang/Error"),
        ("java/lang/Exception", "java/lang/RuntimeException java/lang/CloneNotSupportedException java/lang/InterruptedException java/lang/ReflectiveOperationException java/io/IOException java/util/concurrent/ExecutionException java/util/concurrent/TimeoutException java/text/ParseException org/json/JSONException java/security/GeneralSecurityException android/content/pm/PackageManager$NameNotFoundException"),
        ("java/lang/ReflectiveOperationException", "java/lang/ClassNotFoundException java/lang/NoSuchMethodException java/lang/NoSuchFieldException java/lang/InstantiationException java/lang/IllegalAccessException java/lang/reflect/InvocationTargetException"),
        ("java/lang/RuntimeException", "java/lang/IllegalArgumentException java/lang/IllegalStateException java/lang/NullPointerException java/lang/ArithmeticException java/lang/ClassCastException java/lang/IndexOutOfBoundsException java/lang/UnsupportedOperationException java/lang/SecurityException java/lang/NegativeArraySizeException java/lang/ArrayStoreException java/lang/IllegalMonitorStateException java/util/NoSuchElementException java/util/ConcurrentModificationException java/util/EmptyStackException java/util/concurrent/RejectedExecutionException android/content/ActivityNotFoundException android/content/res/Resources$NotFoundException android/view/InflateException android/database/SQLException android/util/AndroidRuntimeException"),
        ("java/lang/IndexOutOfBoundsException", "java/lang/ArrayIndexOutOfBoundsException java/lang/StringIndexOutOfBoundsException"), ("java/lang/IllegalArgumentException", "java/lang/NumberFormatException java/util/IllegalFormatException"),
        ("java/lang/IllegalStateException", "java/util/concurrent/CancellationException"), ("java/util/NoSuchElementException", "java/util/InputMismatchException"), ("android/util/AndroidRuntimeException", "android/view/ViewRootImpl$CalledFromWrongThreadException"),
        ("java/io/IOException", "java/io/FileNotFoundException java/io/EOFException java/net/SocketException java/net/UnknownHostException java/net/MalformedURLException java/io/InterruptedIOException java/io/UnsupportedEncodingException java/net/ProtocolException java/net/UnknownServiceException java/io/SyncFailedException"), ("java/net/SocketException", "java/net/ConnectException java/net/BindException java/net/NoRouteToHostException java/net/PortUnreachableException"), ("java/io/InterruptedIOException", "java/net/SocketTimeoutException"),
        ("java/security/GeneralSecurityException", "java/security/NoSuchAlgorithmException"), ("android/database/SQLException", "android/database/sqlite/SQLiteException"),
        ("java/lang/Error", "java/lang/AssertionError java/lang/LinkageError java/lang/VirtualMachineError java/lang/ThreadDeath"), ("java/lang/VirtualMachineError", "java/lang/OutOfMemoryError java/lang/StackOverflowError java/lang/InternalError"),
        ("java/lang/LinkageError", "java/lang/NoClassDefFoundError java/lang/IncompatibleClassChangeError java/lang/UnsatisfiedLinkError java/lang/ExceptionInInitializerError java/lang/VerifyError"), ("java/lang/IncompatibleClassChangeError", "java/lang/NoSuchMethodError java/lang/NoSuchFieldError java/lang/AbstractMethodError"),
    ] { r.same(names, sup, "") }

    r.def("java/lang/System", "java/lang/Object", "", "", &[
        ("currentTimeMillis", |_, _, _| l(millis())), ("nanoTime", |vm, _, _| l(vm.t0.elapsed().as_nanos() as i64 + 1_000_000_000)), ("arraycopy", |vm, a, _| array_copy(vm, a)), ("identityHashCode", |_, a, _| i((a[0] as u32).wrapping_mul(0x9E37_79B1) as i32 & 0xfff_ffff)), ("gc", |_, _, _| NOTHING),
        ("getProperty", |vm, a, m| { key(vm, a[0])?; let v = property(vm, a[0])?; Ok(if v == 0 && m.argc() > 1 { a[1] } else { v }) }), ("getProperties", |vm, _, _| o(properties(vm)?)), ("setProperties", |vm, a, _| { if a[0] == 0 { vm.globals.remove("properties"); } else { vm.globals.insert("properties".into(), a[0] as Ref); } NOTHING }),
        ("setProperty", |vm, a, _| { key(vm, a[0])?; if a[1] == 0 { return Err(vm.npe("value == null")) } let p = properties(vm)?; vm.call(p, "setProperty(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/Object;", a) }), ("clearProperty", |vm, a, _| { key(vm, a[0])?; let p = properties(vm)?; vm.call(p, "remove(Ljava/lang/Object;)Ljava/lang/Object;", a) }),
        ("getenv(Ljava/lang/String;)", |_, _, _| NOTHING), ("getenv", |vm, _, _| vm.call_static("Ljava/util/Collections;", "emptyMap()Ljava/util/Map;", &[])), ("getSecurityManager", |_, _, _| NOTHING), ("lineSeparator", |vm, _, _| o(vm.str("\n"))), ("exit", |vm, _, _| { vm.ui.quit = true; NOTHING }),
        ("loadLibrary", |vm, a, _| { let n = vm.s(a[0] as Ref); vm.report(format!("native library {n}")); let m = format!("lib{n}.so needs a real Android system: Azzroid runs only the DEX code of an app"); Err(vm.throw("java/lang/UnsatisfiedLinkError", &m)) }),
    ]);
    r.def("java/lang/Runtime", "java/lang/Object", "", "", &[("getRuntime", |vm, _, _| o(vm.new("java/lang/Runtime", Data::None))), ("availableProcessors", |_, _, _| i(2)), ("totalMemory", |_, _, _| l(256 << 20)), ("maxMemory", |_, _, _| l(512 << 20)), ("freeMemory", |_, _, _| l(128 << 20)), ("gc", |_, _, _| NOTHING), ("exec", |vm, _, _| Err(vm.throw("java/io/IOException", "Permission denied")))]);
}
