//! org.json: JSONObject and JSONArray, kept as maps and lists of Java objects.
use super::*;

fn r(v: u64) -> Ref { v as Ref }
fn bad(vm: &mut Vm, m: &str) -> Stop { vm.throw("org/json/JSONException", m) }

struct P { s: Vec<char>, i: usize }
fn space(p: &mut P) { while p.s.get(p.i).is_some_and(|c| c.is_whitespace()) { p.i += 1 } }
fn value(vm: &mut Vm, p: &mut P, depth: u32) -> Result<Ref, Stop> {
    space(p);
    if depth > 200 { return Err(bad(vm, "nested too deeply")) }
    match p.s.get(p.i).copied() {
        None => Err(bad(vm, "End of input")),
        Some('{') => {
            let m = new_object(vm);
            p.i += 1;
            space(p);
            if p.s.get(p.i) == Some(&'}') { p.i += 1; return Ok(m) }
            loop {
                space(p);
                let k = value(vm, p, depth + 1)?;
                let k = vm.to_s(k)?;
                space(p);
                if !matches!(p.s.get(p.i), Some(':' | '=')) { return Err(bad(vm, &format!("Expected ':' after {k}"))) }
                p.i += 1;
                let v = value(vm, p, depth + 1)?;
                put(vm, m, &k, v)?;
                space(p);
                match p.s.get(p.i) { Some(',' | ';') => p.i += 1, Some('}') => { p.i += 1; return Ok(m) } _ => return Err(bad(vm, "Unterminated object")) }
            }
        }
        Some('[') => {
            let mut v = vec![];
            p.i += 1;
            space(p);
            if p.s.get(p.i) == Some(&']') { p.i += 1 } else {
                loop {
                    v.push(value(vm, p, depth + 1)?);
                    space(p);
                    match p.s.get(p.i) { Some(',' | ';') => p.i += 1, Some(']') => { p.i += 1; break } _ => return Err(bad(vm, "Unterminated array")) }
                }
            }
            Ok(vm.new("org/json/JSONArray", Data::List(v)))
        }
        Some(q @ ('"' | '\'')) => {
            let mut o: Vec<u16> = vec![];
            p.i += 1;
            loop {
                let Some(c) = p.s.get(p.i).copied() else { return Err(bad(vm, "Unterminated string")) };
                p.i += 1;
                if c == q { return Ok(vm.str16(o.into())) }
                if c != '\\' { let mut b = [0; 2]; o.extend(c.encode_utf16(&mut b).iter()); continue }
                let e = p.s.get(p.i).copied().unwrap_or('\\');
                p.i += 1;
                o.push(match e { 'n' => 10, 't' => 9, 'r' => 13, 'b' => 8, 'f' => 12, 'u' => { let h: String = p.s[p.i.min(p.s.len())..].iter().take(4).collect(); p.i += 4; match u16::from_str_radix(&h, 16) { Ok(v) => v, Err(_) => return Err(bad(vm, "Invalid escape sequence")) } } c => c as u16 });
            }
        }
        Some(_) => {
            let a = p.i;
            while p.s.get(p.i).is_some_and(|c| !c.is_whitespace() && !",:]}[{;=\"'".contains(*c)) { p.i += 1 }
            let w: String = p.s[a..p.i].iter().collect();
            if w.is_empty() { return Err(bad(vm, "Expected a value")) }
            Ok(match &*w { "null" => null(vm), "true" => vm.boxed("Z", 1), "false" => vm.boxed("Z", 0), _ => {
                if let Ok(v) = w.parse::<i32>() { vm.int(v) } else if let Ok(v) = w.parse::<i64>() { vm.boxed("J", v as u64) } else if let (Ok(v), true) = (w.parse::<f64>(), w.starts_with(['-', '+', '.']) || w.starts_with(|c: char| c.is_ascii_digit())) { vm.boxed("D", v.to_bits()) } else { vm.str(&w) }
            } })
        }
    }
}
fn null(vm: &mut Vm) -> Ref { if let Some(n) = vm.globals.get("json.null") { return *n } let n = vm.new("azz/JsonNull", Data::None); vm.globals.insert("json.null".into(), n); n }
pub fn new_object(vm: &mut Vm) -> Ref { vm.new("org/json/JSONObject", Data::Map(Box::default())) }
fn put(vm: &mut Vm, m: Ref, k: &str, v: Ref) -> Result<(), Stop> { let k = vm.str(k); util::map_put(vm, m, k, v)?; Ok(()) }

fn quote(s: &str) -> String { let mut o = String::from("\""); for c in s.chars() { match c { '"' => o += "\\\"", '\\' => o += "\\\\", '\n' => o += "\\n", '\r' => o += "\\r", '\t' => o += "\\t", '/' => o += "\\/", c if (c as u32) < 32 => o += &format!("\\u{:04x}", c as u32), c => o.push(c) } } o.push('"'); o }
fn write(vm: &mut Vm, v: Ref, step: usize, at: usize, out: &mut String) -> Result<(), Stop> {
    let nl = |out: &mut String, at: usize| if step > 0 { out.push('\n'); out.push_str(&" ".repeat(at)) };
    if v == 0 || vm.native_base(vm.class_of(v)) == "azz/JsonNull" { out.push_str("null"); return Ok(()) }
    match vm.d(v) {
        Data::Map(m) => { let e: Vec<_> = m.iter().collect(); if e.is_empty() { out.push_str("{}"); return Ok(()) } out.push('{'); for (k, (a, b)) in e.into_iter().enumerate() { if k > 0 { out.push(',') } nl(out, at + step); *out += &quote(&vm.s(a)); out.push(':'); if step > 0 { out.push(' ') } write(vm, b, step, at + step, out)? } nl(out, at); out.push('}') }
        Data::List(l) => { let l = l.clone(); if l.is_empty() { out.push_str("[]"); return Ok(()) } out.push('['); for (k, b) in l.into_iter().enumerate() { if k > 0 { out.push(',') } nl(out, at + step); write(vm, b, step, at + step, out)? } nl(out, at); out.push(']') }
        Data::Boxed(_) if !vm.native_base(vm.class_of(v)).ends_with("Character") => { let n = num::number(vm, v); let s = match n { num::Num::F(f) if f.fract() == 0.0 && f.abs() < 1e15 => format!("{}", f as i64), _ => vm.to_s(v)? }; out.push_str(&s) }
        _ => { let s = vm.to_s(v)?; *out += &quote(&s) }
    }
    Ok(())
}
/// Java collections put into JSON become JSON.
fn wrap(vm: &mut Vm, v: Ref) -> Result<Ref, Stop> {
    if v == 0 { return Ok(null(vm)) }
    if vm.is(v, "org/json/JSONObject") || vm.is(v, "org/json/JSONArray") || matches!(vm.d(v), Data::Boxed(_) | Data::Str(_)) { return Ok(v) }
    if vm.is(v, "java/util/Map") { let m = new_object(vm); for (k, x) in util::pairs(vm, v)? { let k = vm.to_s(k)?; let x = wrap(vm, x)?; put(vm, m, &k, x)? } return Ok(m) }
    if vm.is(v, "java/util/Collection") || vm.classes[vm.class_of(v) as usize].elem != 0 { let it = if vm.classes[vm.class_of(v) as usize].elem != 0 { util::boxed_items(vm, v) } else { vm.items(v)? }; let mut l = vec![]; for x in it { l.push(wrap(vm, x)?) } return Ok(vm.new("org/json/JSONArray", Data::List(l))) }
    Ok(v)
}
/// The member with a name or number, if there is one.
fn member(vm: &mut Vm, a: &[u64]) -> Result<Ref, Stop> { match vm.d(r(a[0])) { Data::List(l) => Ok(l.get(a[1] as i32 as usize).copied().unwrap_or(0)), Data::Map(_) => Ok(util::map_get(vm, r(a[0]), r(a[1]))?.unwrap_or(0)), _ => Ok(0) } }
fn what(vm: &Vm, a: &[u64]) -> String { if matches!(vm.d(r(a[0])), Data::List(_)) { format!("Index {}", a[1] as i32) } else { vm.s(r(a[1])) } }

/// get, getInt, optString and so on: all of them are one function that looks at its own name.
fn fetch(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let n = &*m.info.name;
    let opt = n.starts_with("opt");
    let kind = &n[3..];
    let v = member(vm, a)?;
    let is_null = v != 0 && vm.native_base(vm.class_of(v)) == "azz/JsonNull";
    let num = |vm: &mut Vm| -> Option<num::Num> { match vm.d(v) { Data::Boxed(_) => Some(num::number(vm, v)), Data::Str(_) => vm.s(v).trim().parse::<f64>().ok().map(num::Num::F), _ => None } };
    let hit = if v == 0 { None } else { match kind {
        "" => Some(v as u64), "Int" => num(vm).map(|x| x.i32() as u32 as u64), "Long" => match vm.d(v) { Data::Str(_) => vm.s(v).trim().parse::<i64>().ok().map(|x| x as u64).or_else(|| num(vm).map(|x| x.i() as u64)), _ => num(vm).map(|x| x.i() as u64) }, "Double" => num(vm).map(|x| x.f().to_bits()),
        "Boolean" => match vm.d(v) { Data::Boxed(b) if vm.native_base(vm.class_of(v)).ends_with("Boolean") => Some((*b != 0) as u64), Data::Str(_) => match &*vm.s(v).to_lowercase() { "true" => Some(1), "false" => Some(0), _ => None }, _ => None },
        "String" => Some(if matches!(vm.d(v), Data::Str(_)) { v } else { let s = vm.to_s(v)?; vm.str(&s) } as u64), "JSONObject" => vm.is(v, "org/json/JSONObject").then_some(v as u64), _ => vm.is(v, "org/json/JSONArray").then_some(v as u64),
    } };
    if let Some(h) = hit { return Ok(h) }
    if opt { return Ok(if m.argc() > 1 { a[2] } else { match kind { "Double" => f64::NAN.to_bits(), "String" => vm.str("") as u64, _ => 0 } }) }
    let w = what(vm, a);
    if v == 0 { return Err(bad(vm, &format!("No value for {w}"))) }
    let _ = is_null;
    let t = vm.to_s(v)?;
    Err(bad(vm, &format!("Value {t} at {w} of type {} cannot be converted to {kind}", vm.class_name(v))))
}
fn to_text(vm: &mut Vm, a: &[u64], m: &Method) -> R { let mut s = String::new(); write(vm, r(a[0]), if m.argc() > 0 { a[1] as usize } else { 0 }, 0, &mut s)?; o(vm.str(&s)) }
fn boxed_arg(vm: &mut Vm, m: &Method, k: usize, v: u64) -> Result<Ref, Stop> { let t = m.p(k); if t.starts_with('L') { Ok(r(v)) } else { let t = t.to_string(); if t == "D" && !gd(v).is_finite() { return Err(bad(vm, "Forbidden numeric value")) } Ok(vm.boxed(&t, v)) } }

pub fn register(g: &mut Registry) {
    let gets: Vec<(&'static str, Native)> = ["get", "getInt", "getLong", "getDouble", "getBoolean", "getString", "getJSONObject", "getJSONArray", "opt", "optInt", "optLong", "optDouble", "optBoolean", "optString", "optJSONObject", "optJSONArray"].iter().map(|n| (*n, fetch as Native)).collect();
    g.def("azz/JsonNull", "java/lang/Object", "", "", &[("toString", |vm, _, _| o(vm.str("null"))), ("equals", |vm, a, _| z(a[1] == 0 || a[0] == a[1] || vm.native_base(vm.class_of(r(a[1]))) == "azz/JsonNull"))]);
    g.def("org/json/JSONObject", "java/lang/Object", "", "", &[
        ("<init>()", |vm, a, _| { *vm.dm(r(a[0])) = Data::Map(Box::default()); NOTHING }), ("<init>(Ljava/util/Map;)", |vm, a, _| { *vm.dm(r(a[0])) = Data::Map(Box::default()); for (k, v) in util::pairs(vm, r(a[1]))? { let v = wrap(vm, v)?; util::map_put(vm, r(a[0]), k, v)?; } NOTHING }),
        ("<init>", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("null JSON text")) } let mut p = P { s: vm.s(r(a[1])).chars().collect(), i: 0 }; let v = value(vm, &mut p, 0)?; if !vm.is(v, "org/json/JSONObject") { let t = vm.to_s(v)?; return Err(bad(vm, &format!("Value {t} of type {} cannot be converted to JSONObject", vm.class_name(v)))) } let d = std::mem::replace(vm.dm(v), Data::None); *vm.dm(r(a[0])) = d; NOTHING }),
        ("put", |vm, a, m| { let v = boxed_arg(vm, m, 1, a[2])?; if v == 0 { util::map_del(vm, r(a[0]), r(a[1]))?; } else { let v = wrap(vm, v)?; util::map_put(vm, r(a[0]), r(a[1]), v)?; } Ok(a[0]) }), ("putOpt", |vm, a, _| { if a[1] != 0 && a[2] != 0 { util::map_put(vm, r(a[0]), r(a[1]), r(a[2]))?; } Ok(a[0]) }),
        ("has", |vm, a, _| z(member(vm, a)? != 0)), ("isNull", |vm, a, _| { let v = member(vm, a)?; z(v == 0 || vm.native_base(vm.class_of(v)) == "azz/JsonNull") }), ("length", |vm, a, _| i(util::map(vm, r(a[0])).live as i32)), ("remove", |vm, a, _| o(util::map_del(vm, r(a[0]), r(a[1]))?.unwrap_or(0))), ("keys", |vm, a, _| util::iterator(vm, r(a[0]))), ("keySet", |vm, a, _| { let v = vm.items(r(a[0]))?; let s = vm.new("java/util/LinkedHashSet", Data::None); for x in v { util::map_put(vm, s, x, 0)?; } o(s) }),
        ("names", |vm, a, _| { let v = vm.items(r(a[0]))?; if v.is_empty() { return NOTHING } o(vm.new("org/json/JSONArray", Data::List(v))) }), ("toString", to_text), ("quote", |vm, a, _| { let s = quote(&vm.s(r(a[0]))); o(vm.str(&s)) }), ("wrap", |vm, a, _| o(wrap(vm, r(a[0]))?)), ("equals", |_, a, _| z(a[0] == a[1])), ("hashCode", |_, a, _| i(a[0] as i32)),
    ]);
    g.def("org/json/JSONArray", "java/lang/Object", "", "", &[
        ("<init>()", |vm, a, _| { *vm.dm(r(a[0])) = Data::List(vec![]); NOTHING }), ("<init>(Ljava/lang/String;)", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("null JSON text")) } let mut p = P { s: vm.s(r(a[1])).chars().collect(), i: 0 }; let v = value(vm, &mut p, 0)?; if !vm.is(v, "org/json/JSONArray") { let t = vm.to_s(v)?; return Err(bad(vm, &format!("Value {t} cannot be converted to JSONArray"))) } let d = std::mem::replace(vm.dm(v), Data::None); *vm.dm(r(a[0])) = d; NOTHING }), ("<init>", |vm, a, _| { let v = wrap(vm, r(a[1]))?; let v = vm.items(v)?; *vm.dm(r(a[0])) = Data::List(v); NOTHING }),
        ("put", |vm, a, m| { if m.argc() == 1 { let v = boxed_arg(vm, m, 0, a[1])?; let v = wrap(vm, v)?; util::list(vm, a[0]).push(v) } else { let v = boxed_arg(vm, m, 1, a[2])?; let v = wrap(vm, v)?; let n = null(vm); let k = a[1] as usize; let li = util::list(vm, a[0]); if k < 1 << 24 { while li.len() <= k { li.push(n) } li[k] = v } } Ok(a[0]) }),
        ("length", |vm, a, _| i(util::list(vm, a[0]).len() as i32)), ("isNull", |vm, a, _| { let v = member(vm, a)?; z(v == 0 || vm.native_base(vm.class_of(v)) == "azz/JsonNull") }), ("remove", |vm, a, _| { let li = util::list(vm, a[0]); if (a[1] as usize) < li.len() { o(li.remove(a[1] as usize)) } else { NOTHING } }), ("toString", to_text), ("join", |vm, a, _| { let mut p = vec![]; for x in vm.items(r(a[0]))? { let mut s = String::new(); write(vm, x, 0, 0, &mut s)?; p.push(s) } let s = p.join(&vm.s(r(a[1]))); o(vm.str(&s)) }),
    ]);
    g.add("org/json/JSONObject", &gets);
    g.add("org/json/JSONArray", &gets);
    g.def("org/json/JSONTokener", "java/lang/Object", "", "text", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "text", a[1]); NOTHING }), ("nextValue", |vm, a, _| { let mut p = P { s: vm.s(r(vm.get(r(a[0]), "text"))).chars().collect(), i: 0 }; o(value(vm, &mut p, 0)?) })]);
}
