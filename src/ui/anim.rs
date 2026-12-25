//! Animation: values that change with time, and views that move.
use super::view::*;
use super::widget::*;
use super::*;
use tiny_skia::Transform;

/// An animator or a view animation that is running. The object holds its settings.
pub struct Running { pub a: Ref, pub t0: i64, pub kind: u8, pub loops: i32, pub pin: Vec<Ref> }
impl Running { pub fn refs(&self, add: &mut impl FnMut(Ref)) { add(self.a); self.pin.iter().for_each(|r| add(*r)) } }
const VALUE: u8 = 0; const TWEEN: u8 = 1; const VIEW: u8 = 2; const SPRING: u8 = 3;
fn now(vm: &Vm) -> i64 { touch::now(vm) }
type Done = Result<(), Stop>;

// ---- curves ------------------------------------------------------------------------------------

/// How far along an interpolator says something is.
pub fn curve(vm: &mut Vm, i: Ref, t: f32) -> Result<f32, Stop> {
    if i == 0 { return Ok(((t + 1.0) * std::f32::consts::PI).cos() / 2.0 + 0.5) }
    const S: &str = "getInterpolation(F)F";
    if vm.overrides(i, S).is_some() { return Ok(gf(vm.call(i, S, &[t.to_bits() as u64])?)) }
    let k = gf(vm.get(i, "k"));
    let name = vm.native_base(vm.class_of(i)).rsplit('/').next().unwrap_or("");
    Ok(match name {
        "LinearInterpolator" => t, "AccelerateInterpolator" => t.powf(2.0 * if k == 0.0 { 1.0 } else { k }), "DecelerateInterpolator" => 1.0 - (1.0 - t).powf(2.0 * if k == 0.0 { 1.0 } else { k }),
        "OvershootInterpolator" => { let s = if k == 0.0 { 2.0 } else { k }; let u = t - 1.0; u * u * ((s + 1.0) * u + s) + 1.0 } "AnticipateInterpolator" => { let s = if k == 0.0 { 2.0 } else { k }; t * t * ((s + 1.0) * t - s) }
        "AnticipateOvershootInterpolator" => { let s = 3.0; if t < 0.5 { let u = 2.0 * t; 0.5 * u * u * ((s + 1.0) * u - s) } else { let u = 2.0 * t - 2.0; 0.5 * (u * u * ((s + 1.0) * u + s) + 2.0) } }
        "BounceInterpolator" => { let b = |x: f32| x * x * 8.0; let u = t * 1.1226; if u < 0.3535 { b(u) } else if u < 0.7408 { b(u - 0.54719) + 0.7 } else if u < 0.9644 { b(u - 0.8526) + 0.9 } else { b(u - 1.0435) + 0.95 } }
        "CycleInterpolator" => (2.0 * if k == 0.0 { 1.0 } else { k } * std::f32::consts::PI * t).sin(),
        "FastOutSlowInInterpolator" => bezier(0.4, 0.0, 0.2, 1.0, t), "LinearOutSlowInInterpolator" => bezier(0.0, 0.0, 0.2, 1.0, t), "FastOutLinearInInterpolator" => bezier(0.4, 0.0, 1.0, 1.0, t),
        "PathInterpolator" => { let g = |vm: &Vm, n: &str| gf(vm.get(i, n)); bezier(g(vm, "a"), g(vm, "b"), g(vm, "c"), g(vm, "d"), t) }
        _ => ((t + 1.0) * std::f32::consts::PI).cos() / 2.0 + 0.5,
    })
}
fn bezier(x1: f32, y1: f32, x2: f32, y2: f32, x: f32) -> f32 { if x <= 0.0 { return 0.0 } if x >= 1.0 { return 1.0 } let f = |a: f32, b: f32, t: f32| { let u = 1.0 - t; 3.0 * u * u * t * a + 3.0 * u * t * t * b + t * t * t }; let (mut lo, mut hi) = (0.0, 1.0); for _ in 0..20 { let m = (lo + hi) / 2.0; if f(x1, x2, m) < x { lo = m } else { hi = m } } f(y1, y2, (lo + hi) / 2.0) }

// ---- animators ---------------------------------------------------------------------------------

/// The value between keyframes: numbers, colours, or what a TypeEvaluator makes of two objects.
fn between(vm: &mut Vm, vals: Ref, ev: Ref, f: f32) -> Result<(f64, Ref), Stop> {
    let n = match vm.d(vals) { Data::Floats(v) => v.len(), Data::Ints(v) => v.len(), Data::Refs(v) => v.len(), _ => 0 };
    if n == 0 { return Ok((0.0, 0)) }
    let p = f * (n - 1) as f32;
    let i = (p.floor().max(0.0) as usize).min(n.saturating_sub(2));
    let k = if n == 1 { 1.0 } else { p - i as f32 };
    let j = (i + 1).min(n - 1);
    if ev != 0 {
        if base_is(vm, ev, "ArgbEvaluator") { let (a, b) = match vm.d(vals) { Data::Ints(v) => (v[i] as u32, v[j] as u32), Data::Refs(v) => { let (a, b) = (v[i], v[j]); (num::number(vm, a).i32() as u32, num::number(vm, b).i32() as u32) } _ => (0, 0) }; return Ok((paint::mix(a, b, k.clamp(0.0, 1.0)) as i32 as f64, 0)) }
        let at = |vm: &mut Vm, i: usize| match vm.d(vals) { Data::Ints(v) => { let x = v[i]; vm.int(x) } Data::Floats(v) => { let x = v[i]; vm.boxed("F", x.to_bits() as u64) } Data::Refs(v) => v[i], _ => 0 };
        let (a, b) = (at(vm, i), at(vm, j));
        let q = r(vm.call(ev, "evaluate(FLjava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", &[k.to_bits() as u64, a as u64, b as u64])?);
        return Ok((num::number(vm, q).f(), q));
    }
    let g = |a: f64, b: f64| a + (b - a) * k as f64;
    Ok(match vm.d(vals) { Data::Floats(v) => (g(v[i] as f64, v[j] as f64), 0), Data::Ints(v) => (g(v[i] as f64, v[j] as f64).trunc(), 0), Data::Refs(v) => { let (a, b) = (v[i], v[j]); (g(num::number(vm, a).f(), num::number(vm, b).f()), if k < 0.5 { a } else { b }) } _ => (0.0, 0) })
}
/// Set a property of an object: quickly for a view, else by its setter.
fn put(vm: &mut Vm, t: Ref, name: &str, v: f64, x: Ref, ty: u8) -> Done {
    if t == 0 { return Ok(()) }
    let f = v as f32;
    if is_view(vm, t) || base_is(vm, t, "View") {
        let up: String = name.chars().next().map_or(String::new(), |c| c.to_uppercase().collect::<String>() + &name[c.len_utf8()..]);
        if vm.overrides(t, &format!("set{up}(F)V")).is_none() {
            let w = vw(vm, t);
            match name { "alpha" => w.alpha = f, "translationX" => w.tx = f, "translationY" => w.ty = f, "translationZ" => w.tz = f, "scaleX" => w.sx = f, "scaleY" => w.sy = f, "rotation" => w.rot = f, "rotationX" => w.rot_x = f, "rotationY" => w.rot_y = f, "x" => w.tx = f - w.l as f32, "y" => w.ty = f - w.t as f32, _ => { return setter(vm, t, &up, f, v, x, ty) } }
            dirty(vm);
            return Ok(());
        }
        return setter(vm, t, &up, f, v, x, ty);
    }
    let up: String = name.chars().next().map_or(String::new(), |c| c.to_uppercase().collect::<String>() + &name[c.len_utf8()..]);
    setter(vm, t, &up, f, v, x, ty)
}
fn setter(vm: &mut Vm, t: Ref, up: &str, f: f32, v: f64, x: Ref, ty: u8) -> Done { match ty { 0 => vm.call(t, &format!("set{up}(F)V"), &[f.to_bits() as u64])?, 1 => vm.call(t, &format!("set{up}(I)V"), &[v as i32 as u32 as u64])?, _ => vm.call(t, &format!("set{up}(Ljava/lang/Object;)V"), &[x as u64])? }; Ok(()) }
fn get_prop(vm: &mut Vm, t: Ref, name: &str) -> f32 { if !is_view(vm, t) { return 0.0 } let w = vw(vm, t); match name { "alpha" => w.alpha, "translationX" => w.tx, "translationY" => w.ty, "translationZ" => w.tz, "scaleX" => w.sx, "scaleY" => w.sy, "rotation" => w.rot, "rotationX" => w.rot_x, "rotationY" => w.rot_y, "x" => w.l as f32 + w.tx, "y" => w.t as f32 + w.ty, _ => 0.0 } }

/// Move an animator to a place between 0 and 1.
fn apply(vm: &mut Vm, a: Ref, t: f32) -> Done {
    let ip = r(vm.get(a, "curve"));
    let f = curve(vm, ip, t)?;
    vm.set(a, "frac", f.to_bits() as u64);
    let holders = { let h = r(vm.get(a, "holders")); if h != 0 { vm.items(h)? } else { vec![a] } };
    let target = r(vm.get(a, "target"));
    for h in holders {
        let (vals, ev) = (r(vm.get(h, "vals")), r(vm.get(h, "eval")));
        let ev = if ev == 0 { r(vm.get(a, "eval")) } else { ev };
        let (v, x) = between(vm, vals, ev, f)?;
        let ty = match vm.d(vals) { Data::Floats(_) => 0, Data::Ints(_) => 1, _ => 2 };
        let b = match ty { 0 => vm.boxed("F", (v as f32).to_bits() as u64), 1 => vm.int(v as i32), _ if x != 0 => x, _ => vm.int(v as i32) };
        vm.set(h, "now", b as u64);
        if h != a && vm.get(a, "now") == 0 { vm.set(a, "now", b as u64) } else if h != a { let first = r(vm.get(a, "holders")); let f0 = vm.items(first)?.first().copied().unwrap_or(0); if f0 == h { vm.set(a, "now", b as u64) } }
        let n = r(vm.get(h, "prop"));
        if n != 0 && target != 0 { let n = vm.s(n); put(vm, target, &n, v, b, ty)? }
    }
    let us = r(vm.get(a, "updates"));
    if us != 0 { for l in vm.items(us)? { vm.call(l, "onAnimationUpdate(Landroid/animation/ValueAnimator;)V", &[a as u64])?; } }
    Ok(())
}
fn tell(vm: &mut Vm, a: Ref, what: &str) -> Done {
    let ls = r(vm.get(a, "ls"));
    if ls == 0 { return Ok(()) }
    for l in vm.items(ls)? { let s = format!("onAnimation{what}(Landroid/animation/Animator;)V"); vm.call(l, &s, &[a as u64])?; }
    Ok(())
}
fn values_ready(vm: &mut Vm, a: Ref) -> Done {
    // ofFloat(view, "alpha", 1f) starts from where the property is.
    let holders = { let h = r(vm.get(a, "holders")); if h != 0 { vm.items(h)? } else { vec![a] } };
    let t = r(vm.get(a, "target"));
    for h in holders { let (vals, n) = (r(vm.get(h, "vals")), r(vm.get(h, "prop"))); if n == 0 || t == 0 { continue } let n = vm.s(n); let one = matches!(vm.d(vals), Data::Floats(v) if v.len() == 1); if one { let f = get_prop(vm, t, &n); if let Data::Floats(v) = vm.dm(vals) { v.insert(0, f) } } }
    Ok(())
}
fn is_set(vm: &Vm, a: Ref) -> bool { vm.slot(a, "steps") != usize::MAX }
fn start(vm: &mut Vm, a: Ref) -> Done {
    if a == 0 { return Ok(()) }
    vm.ui.anims.retain(|x| x.a != a);
    vm.set(a, "on", 1);
    vm.ui.moving = true;
    let delay = vm.get(a, "delay") as i64;
    if is_set(vm, a) {
        tell(vm, a, "Start")?;
        let k = vm.get(a, "on");
        let _ = k;
        // The set hands out start delays: `steps` holds pairs of an animator and the one it follows.
        let steps = r(vm.get(a, "steps"));
        let v = if steps != 0 { vm.items(steps)? } else { vec![] };
        let (dur, ip) = (vm.get(a, "dur"), vm.get(a, "curve"));
        for c in &v { if vm.get(a, "dur_set") != 0 { vm.set(*c, "dur", dur); vm.set(*c, "dur_set", 1) } if ip != 0 { vm.set(*c, "curve", ip) } vm.set(*c, "in_set", a as u64) }
        vm.set(a, "left", v.len() as u64);
        if v.is_empty() { return end(vm, a) }
        for c in &v { if vm.get(*c, "after") == 0 { let d = vm.get(*c, "delay") as i64 + delay; begin(vm, *c, d)? } }
        return Ok(());
    }
    begin(vm, a, delay)
}
fn begin(vm: &mut Vm, a: Ref, delay: i64) -> Done {
    if is_set(vm, a) { return start(vm, a) }
    values_ready(vm, a)?;
    vm.set(a, "on", 1);
    vm.set(a, "back", 0);
    let t0 = now(vm) + delay;
    vm.ui.anims.push(Running { a, t0, kind: if vm.slot(a, "stiff") != usize::MAX { SPRING } else { VALUE }, loops: 0, pin: vec![] });
    if delay <= 0 { tell(vm, a, "Start")?; vm.set(a, "told", 1); if vm.slot(a, "stiff") == usize::MAX && vm.get(a, "dur") as i64 > 0 { apply(vm, a, 0.0)? } } else { vm.set(a, "told", 0) }
    Ok(())
}
fn end(vm: &mut Vm, a: Ref) -> Done {
    vm.ui.anims.retain(|x| x.a != a);
    if vm.get(a, "on") == 0 { return Ok(()) }
    vm.set(a, "on", 0);
    tell(vm, a, "End")?;
    let s = r(vm.get(a, "in_set"));
    if s != 0 && vm.get(s, "on") != 0 {
        let steps = r(vm.get(s, "steps"));
        for c in vm.items(steps)? { if vm.get(c, "after") == a as u64 { let d = vm.get(c, "delay") as i64; begin(vm, c, d)? } }
        let left = vm.get(s, "left").saturating_sub(1);
        vm.set(s, "left", left);
        if left == 0 { end(vm, s)? }
    }
    Ok(())
}
fn cancel(vm: &mut Vm, a: Ref, tell_end: bool) -> Done {
    if a == 0 || vm.get(a, "on") == 0 { return Ok(()) }
    if is_set(vm, a) { let s = r(vm.get(a, "steps")); vm.set(a, "left", u32::MAX as u64); for c in if s != 0 { vm.items(s)? } else { vec![] } { vm.set(c, "in_set", 0); cancel(vm, c, tell_end)? } }
    vm.ui.anims.retain(|x| x.a != a);
    if tell_end { if !is_set(vm, a) { let back = vm.get(a, "mode") == 2 && vm.get(a, "count") as i32 % 2 == 1; apply(vm, a, if back { 0.0 } else { 1.0 })? } } else { tell(vm, a, "Cancel")? }
    end(vm, a)
}
/// One step of everything that moves.
pub fn tick(vm: &mut Vm) {
    let t = now(vm);
    let list: Vec<(Ref, i64, u8)> = vm.ui.anims.iter().map(|a| (a.a, a.t0, a.kind)).collect();
    if list.is_empty() { return }
    vm.ui.moving = true;
    for (a, t0, kind) in list {
        if t < t0 || !vm.ui.anims.iter().any(|x| x.a == a) { continue }
        let res = (|| -> Done {
            match kind {
                VALUE => {
                    if vm.get(a, "told") == 0 { vm.set(a, "told", 1); tell(vm, a, "Start")? }
                    let (dur, count, mode) = (vm.get(a, "dur") as i64, vm.get(a, "count") as i32, vm.get(a, "mode") as i32);
                    let n = if dur <= 0 { count.max(0) as i64 + 1 } else { (t - t0) / dur };
                    let last = count >= 0 && n > count as i64;
                    let f = if last || dur <= 0 { 1.0 } else { (t - t0).rem_euclid(dur) as f32 / dur as f32 };
                    let odd = mode == 2 && (if last { count as i64 } else { n }) % 2 == 1;
                    let before = vm.ui.anims.iter().find(|x| x.a == a).map_or(0, |x| x.loops);
                    if !last && n as i32 > before { if let Some(x) = vm.ui.anims.iter_mut().find(|x| x.a == a) { x.loops = n as i32 } tell(vm, a, "Repeat")? }
                    apply(vm, a, if odd { 1.0 - f } else { f })?;
                    dirty(vm);
                    if last { end(vm, a)? }
                }
                TWEEN => tween_tick(vm, a, t - t0)?,
                VIEW => view_tick(vm, a, t - t0)?,
                _ => spring_tick(vm, a)?,
            }
            Ok(())
        })();
        done(vm, res)
    }
}

// ---- view.animate() ----------------------------------------------------------------------------

pub fn property_animator(vm: &mut Vm, v: Ref) -> Ref { if let Some(t) = vw(vm, v).tags.iter().find(|t| t.0 == -80) { return t.1 } let a = vm.new("android/view/ViewPropertyAnimator", Data::None); vm.set(a, "view", v as u64); vm.set(a, "dur", 300); vw(vm, v).tags.push((-80, a)); a }
const PROPS: [&str; 11] = ["alpha", "translationX", "translationY", "translationZ", "scaleX", "scaleY", "rotation", "rotationX", "rotationY", "x", "y"];
fn aim(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let (me, by) = (r(a[0]), m.info.name.ends_with("By"));
    let n = m.info.name.trim_end_matches("By").to_string();
    let v = r(vm.get(me, "view"));
    let from = get_prop(vm, v, &n);
    let to = gf(a[1]) + if by { from } else { 0.0 };
    let mut l = r(vm.get(me, "goals"));
    if l == 0 { l = vm.new_of_floats(vec![f32::NAN; PROPS.len()]); vm.set(me, "goals", l as u64) }
    let i = PROPS.iter().position(|p| *p == n).unwrap_or(0);
    if let Data::Floats(g) = vm.dm(l) { g[i] = to }
    go(vm, me);
    o(me)
}
impl Vm { fn new_of_floats(&mut self, v: Vec<f32>) -> Ref { let c = self.class("[F"); self.new_of(c, Data::Floats(v)) } }
/// The animation starts by itself once the app's code has set it up.
fn go(vm: &mut Vm, me: Ref) { vm.ui.moving = true; let t0 = now(vm) + vm.get(me, "delay") as i64; if let Some(x) = vm.ui.anims.iter_mut().find(|x| x.a == me && x.loops == 0) { x.t0 = t0; return } vm.ui.anims.retain(|x| x.a != me); vm.ui.anims.push(Running { a: me, t0, kind: VIEW, loops: 0, pin: vec![] }) }
fn view_tick(vm: &mut Vm, me: Ref, t: i64) -> Done {
    let v = r(vm.get(me, "view"));
    let first = vm.ui.anims.iter().find(|x| x.a == me).is_some_and(|x| x.loops == 0);
    if first {
        // Take the goals over, so that a new animate() starts afresh.
        let g = r(vm.get(me, "goals"));
        let from: Vec<f32> = PROPS.iter().map(|p| get_prop(vm, v, p)).collect();
        let f = vm.new_of_floats(from);
        for (n, x) in [("from", f as u64), ("to", g as u64), ("goals", 0)] { vm.set(me, n, x) }
        for (n, k) in [("start", "start0"), ("end", "end0")] { let x = vm.get(me, n); vm.set(me, k, x); vm.set(me, n, 0) }
        if let Some(x) = vm.ui.anims.iter_mut().find(|x| x.a == me) { x.loops = 1 }
        let s = r(vm.get(me, "start0"));
        if s != 0 { vm.call(s, RUN, &[])?; }
        tell(vm, me, "Start")?;
    }
    let dur = vm.get(me, "dur") as i64;
    let k = if dur <= 0 { 1.0 } else { (t as f32 / dur as f32).min(1.0) };
    let ip = r(vm.get(me, "curve"));
    let f = curve(vm, ip, k)?;
    let (a, b) = (r(vm.get(me, "from")), r(vm.get(me, "to")));
    if let (Data::Floats(a), Data::Floats(b)) = (vm.d(a), vm.d(b)) { let (a, b) = (a.clone(), b.clone()); for (i, p) in PROPS.iter().enumerate() { if !b[i].is_nan() { put(vm, v, p, (a[i] + (b[i] - a[i]) * f) as f64, 0, 0)? } } }
    dirty(vm);
    if k >= 1.0 {
        vm.ui.anims.retain(|x| x.a != me);
        let e = r(vm.get(me, "end0"));
        vm.set(me, "end0", 0);
        tell(vm, me, "End")?;
        if e != 0 { vm.call(e, RUN, &[])?; }
    }
    Ok(())
}

// ---- view animations of old --------------------------------------------------------------------

/// The matrix and opacity that an android.view.animation.Animation gives a view now.
pub fn tween_of(vm: &mut Vm, v: Ref) -> Option<(Transform, f32)> {
    let a = vw(vm, v).tags.iter().find(|t| t.0 == -81)?.1;
    let (w, h) = { let w = vw(vm, v); (w.w() as f32, w.h() as f32) };
    let (pw, ph) = { let p = vw(vm, v).parent; if p != 0 { let p = vw(vm, p); (p.w() as f32, p.h() as f32) } else { (w, h) } };
    let t = now(vm) - vm.get(a, "t0") as i64;
    let r_ = tween_at(vm, a, t, (w, h, pw, ph));
    done_or(vm, r_)
}
fn done_or(vm: &mut Vm, r: Result<Option<(Transform, f32)>, Stop>) -> Option<(Transform, f32)> { done(vm, r) }
fn dim(vm: &Vm, a: Ref, n: &str, ty: &str, own: f32, par: f32) -> f32 { let v = gf(vm.get(a, n)); match vm.get(a, ty) { 1 => v * own, 2 => v * par, _ => v } }
fn tween_at(vm: &mut Vm, a: Ref, t: i64, s: (f32, f32, f32, f32)) -> Result<Option<(Transform, f32)>, Stop> {
    let t = t - vm.get(a, "delay") as i64;
    let kind = vm.native_base(vm.class_of(a)).rsplit('/').next().unwrap_or("");
    if kind == "AnimationSet" { let l = r(vm.get(a, "kids")); let (mut m, mut al) = (Transform::identity(), 1.0); for k in if l != 0 { vm.items(l)? } else { vec![] } { if let Some((x, y)) = tween_at(vm, k, t, s)? { m = m.post_concat(x); al *= y } } return Ok(Some((m, al))) }
    let (dur, count, mode) = (vm.get(a, "dur") as i64, vm.get(a, "count") as i32, vm.get(a, "mode") as i32);
    if t < 0 && vm.get(a, "no_before") != 0 { return Ok(None) }
    let n = if dur <= 0 { count.max(0) as i64 + 1 } else { t.max(0) / dur };
    let last = count >= 0 && n > count as i64;
    if last && vm.get(a, "after") == 0 && vm.get(a, "in") == 0 { return Ok(None) }
    let f = if last || dur <= 0 { 1.0 } else { t.max(0).rem_euclid(dur) as f32 / dur as f32 };
    let odd = mode == 2 && (if last { count as i64 } else { n }) % 2 == 1;
    let ip = r(vm.get(a, "curve"));
    let f = curve(vm, ip, if odd { 1.0 - f } else { f })?;
    let mix = |a: f32, b: f32| a + (b - a) * f;
    let g = |vm: &Vm, n: &str| gf(vm.get(a, n));
    Ok(Some(match kind {
        "AlphaAnimation" => (Transform::identity(), mix(g(vm, "a"), g(vm, "b"))),
        "TranslateAnimation" => (Transform::from_translate(mix(dim(vm, a, "a", "ta", s.0, s.2), dim(vm, a, "b", "tb", s.0, s.2)), mix(dim(vm, a, "c", "tc", s.1, s.3), dim(vm, a, "d", "td", s.1, s.3))), 1.0),
        "ScaleAnimation" => { let (px, py) = (dim(vm, a, "e", "te", s.0, s.2), dim(vm, a, "f", "tf", s.1, s.3)); (Transform::from_translate(-px, -py).post_scale(mix(g(vm, "a"), g(vm, "b")), mix(g(vm, "c"), g(vm, "d"))).post_translate(px, py), 1.0) }
        "RotateAnimation" => { let (px, py) = (dim(vm, a, "e", "te", s.0, s.2), dim(vm, a, "f", "tf", s.1, s.3)); (Transform::from_translate(-px, -py).post_rotate(mix(g(vm, "a"), g(vm, "b"))).post_translate(px, py), 1.0) }
        _ => {
            // The app's own Animation.
            const S: &str = "applyTransformation(FLandroid/view/animation/Transformation;)V";
            if vm.overrides(a, S).is_none() { return Ok(None) }
            let m = vm.new("android/graphics/Matrix", Data::Matrix(Transform::identity()));
            let x = vm.new("android/view/animation/Transformation", Data::None);
            vm.set(x, "m", m as u64);
            vm.set(x, "alpha", 1f32.to_bits() as u64);
            vm.call(a, S, &[f.to_bits() as u64, x as u64])?;
            (match vm.d(m) { Data::Matrix(t) => *t, _ => Transform::identity() }, g_alpha(vm, x))
        }
    }))
}
fn g_alpha(vm: &Vm, x: Ref) -> f32 { gf(vm.get(x, "alpha")) }
fn length(vm: &mut Vm, a: Ref) -> i64 { let l = r(vm.get(a, "kids")); if l != 0 { let k = vm.items(l).unwrap_or_default(); return vm.get(a, "delay") as i64 + k.into_iter().map(|k| length(vm, k)).max().unwrap_or(0) } let c = vm.get(a, "count") as i32; if c < 0 { return i64::MAX / 4 } vm.get(a, "delay") as i64 + vm.get(a, "dur") as i64 * (c as i64 + 1) }
pub fn tween(vm: &mut Vm, v: Ref) -> Ref { vw(vm, v).tags.iter().find(|t| t.0 == -81).map_or(0, |t| t.1) }
pub fn start_tween(vm: &mut Vm, v: Ref, a: Ref) {
    stop_tween(vm, v);
    if a == 0 { return }
    let t = now(vm);
    vm.set(a, "t0", t as u64);
    vm.set(a, "view", v as u64);
    vm.set(a, "ended", 0);
    if vm.overrides(a, "initialize(IIII)V").is_some() { let (w, h) = { let w = vw(vm, v); (w.w() as u64, w.h() as u64) }; let r_ = vm.call(a, "initialize(IIII)V", &[w, h, w, h]).map(|_| ()); done(vm, r_) }
    vw(vm, v).tags.push((-81, a));
    vm.ui.anims.push(Running { a, t0: t, kind: TWEEN, loops: 0, pin: vec![v] });
    let l = r(vm.get(a, "l"));
    if l != 0 { let r_ = vm.call(l, "onAnimationStart(Landroid/view/animation/Animation;)V", &[a as u64]).map(|_| ()); done(vm, r_) }
    vm.ui.moving = true;
    dirty(vm)
}
pub fn stop_tween(vm: &mut Vm, v: Ref) { let a = tween(vm, v); if a != 0 { vw(vm, v).tags.retain(|t| t.0 != -81); let was = vm.ui.anims.iter().any(|x| x.a == a); vm.ui.anims.retain(|x| x.a != a); dirty(vm); let l = r(vm.get(a, "l")); if was && l != 0 { let r_ = vm.call(l, "onAnimationEnd(Landroid/view/animation/Animation;)V", &[a as u64]).map(|_| ()); done(vm, r_) } } }
fn tween_tick(vm: &mut Vm, a: Ref, t: i64) -> Done {
    dirty(vm);
    if t < length(vm, a) { return Ok(()) }
    vm.ui.anims.retain(|x| x.a != a);
    let v = r(vm.get(a, "view"));
    if vm.get(a, "after") == 0 { vw(vm, v).tags.retain(|x| x.0 != -81 || x.1 != a) }
    let l = r(vm.get(a, "l"));
    if l != 0 { vm.call(l, "onAnimationEnd(Landroid/view/animation/Animation;)V", &[a as u64])?; }
    Ok(())
}
fn from_xml(vm: &mut Vm, n: &Node) -> Ref {
    let f = |vm: &Vm, a: &str, d: f32| n.attr(a).and_then(|a| vm.ui.deref(a.val)).map_or((d, 0), |v| match v.ty { FLOAT => (f32::from_bits(v.data), 0), FRACTION => (v.complex(), if v.data & 15 == 1 { 2 } else { 1 }), DIMEN => (v.pixels(vm.ui.density), 0), _ => (v.data as i32 as f32, 0) });
    let (class, map): (&str, &[(&str, &str, f32)]) = match &*n.name { "alpha" => ("Alpha", &[("fromAlpha", "a", 1.0), ("toAlpha", "b", 1.0)]), "translate" => ("Translate", &[("fromXDelta", "a", 0.0), ("toXDelta", "b", 0.0), ("fromYDelta", "c", 0.0), ("toYDelta", "d", 0.0)]), "scale" => ("Scale", &[("fromXScale", "a", 1.0), ("toXScale", "b", 1.0), ("fromYScale", "c", 1.0), ("toYScale", "d", 1.0), ("pivotX", "e", 0.0), ("pivotY", "f", 0.0)]), "rotate" => ("Rotate", &[("fromDegrees", "a", 0.0), ("toDegrees", "b", 0.0), ("pivotX", "e", 0.0), ("pivotY", "f", 0.0)]), _ => ("", &[]) };
    let a = vm.new(&if class.is_empty() { "android/view/animation/AnimationSet".to_string() } else { format!("android/view/animation/{class}Animation") }, Data::None);
    for (x, k, d) in map { let (v, t) = f(vm, x, *d); vm.set(a, k, v.to_bits() as u64); vm.set(a, &format!("t{k}"), t) }
    for (x, k) in [("duration", "dur"), ("startOffset", "delay"), ("repeatCount", "count"), ("repeatMode", "mode"), ("fillAfter", "after")] { if let Some(v) = n.attr(x).and_then(|a| vm.ui.deref(a.val)) { vm.set(a, k, v.data as u64) } }
    if let Some(i) = n.attr("interpolator") { let i = i.val.data; let x = load_curve(vm, i); vm.set(a, "curve", x as u64) }
    if class.is_empty() { let k: Vec<Ref> = n.kids.iter().map(|k| from_xml(vm, k)).collect(); let k = k.into_iter().collect::<Vec<_>>(); for x in &k { vm.set(*x, "in", 1); if let Some(d) = n.attr("duration").and_then(|a| vm.ui.deref(a.val)) { vm.set(*x, "dur", d.data as u64) } } let l = vm.list_of(k); vm.set(a, "kids", l as u64) }
    a
}
/// An interpolator by its resource number, Android's own or the app's.
fn load_curve(vm: &mut Vm, id: u32) -> Ref {
    let n = if id >> 24 == 1 { match id & 0xffff { 2 | 5 => "AccelerateInterpolator", 3 | 6 => "DecelerateInterpolator", 7 => "AnticipateInterpolator", 8 => "OvershootInterpolator", 9 => "AnticipateOvershootInterpolator", 0xa => "BounceInterpolator", 0xb => "LinearInterpolator", _ => "AccelerateDecelerateInterpolator" }.to_string() } else { match vm.ui.res_text(id).and_then(|p| vm.ui.xml(&p)) { Some(x) => { let mut c = x.name.chars(); c.next().map_or(String::new(), |f| f.to_uppercase().collect::<String>() + c.as_str()) } None => "LinearInterpolator".into() } };
    vm.new(&format!("android/view/animation/{n}"), Data::None)
}
fn animator_xml(vm: &mut Vm, n: &Node) -> Ref {
    let g = |vm: &Vm, a: &str| n.attr(a).and_then(|a| vm.ui.deref(a.val));
    let num = |v: Raw, vm: &Vm| match v.ty { FLOAT => f32::from_bits(v.data), DIMEN => v.pixels(vm.ui.density), _ => v.data as i32 as f32 };
    let a = if n.name == "set".into() { let seq = g(vm, "ordering").is_some_and(|v| v.data == 1); let s = vm.new("android/animation/AnimatorSet", Data::None); let k: Vec<Ref> = n.kids.iter().map(|k| animator_xml(vm, k)).collect(); play(vm, s, k, seq); s } else {
        let a = vm.new(if n.name == "animator".into() { "android/animation/ValueAnimator" } else { "android/animation/ObjectAnimator" }, Data::None);
        if let Some(p) = n.attr("propertyName").and_then(|a| vm.ui.attr_text(a)) { let s = vm.str(&p); vm.set(a, "prop", s as u64) }
        let (f, t) = (g(vm, "valueFrom"), g(vm, "valueTo"));
        let ints = f.or(t).is_some_and(|v| v.is_int());
        let col = f.or(t).is_some_and(|v| v.is_color());
        let vals: Vec<f32> = f.iter().chain(&t).map(|v| num(*v, vm)).collect();
        let v = if ints { let v: Vec<i32> = f.iter().chain(&t).map(|v| v.data as i32).collect(); let c = vm.class("[I"); vm.new_of(c, Data::Ints(v)) } else { vm.new_of_floats(vals) };
        vm.set(a, "vals", v as u64);
        if col { let e = vm.new("android/animation/ArgbEvaluator", Data::None); vm.set(a, "eval", e as u64) }
        vm.set(a, "dur", 300);
        a
    };
    for (x, k) in [("duration", "dur"), ("startOffset", "delay"), ("repeatCount", "count"), ("repeatMode", "mode")] { if let Some(v) = g(vm, x) { vm.set(a, k, v.data as u64) } }
    if let Some(i) = n.attr("interpolator") { let i = i.val.data; let x = load_curve(vm, i); vm.set(a, "curve", x as u64) }
    a
}
fn play(vm: &mut Vm, s: Ref, v: Vec<Ref>, seq: bool) { let mut last = 0; for a in &v { vm.set(*a, "after", if seq { last } else { 0 }); last = *a as u64 } let l = vm.list_of(v); vm.set(s, "steps", l as u64) }
fn set_target(vm: &mut Vm, a: Ref, t: u64) { if is_set(vm, a) { let s = r(vm.get(a, "steps")); for k in if s != 0 { vm.items(s).unwrap_or_default() } else { vec![] } { set_target(vm, k, t) } } else { vm.set(a, "target", t) } }

// ---- springs -----------------------------------------------------------------------------------

fn spring_tick(vm: &mut Vm, a: Ref) -> Done {
    let (stiff, damp) = (gf(vm.get(a, "stiff")).max(1.0), gf(vm.get(a, "damp")));
    let v = r(vm.get(a, "target"));
    let n = vm.s(r(vm.get(a, "prop")));
    let goal = gf(vm.get(a, "goal"));
    let (mut x, mut s) = (get_prop(vm, v, &n), gf(vm.get(a, "speed")));
    for _ in 0..16 { let f = -stiff * (x - goal) - 2.0 * damp * stiff.sqrt() * s; s += f * 0.001; x += s * 0.001 }
    let rest = (x - goal).abs() < 0.01 && s.abs() < 1.0;
    vm.set(a, "speed", s.to_bits() as u64);
    put(vm, v, &n, if rest { goal } else { x } as f64, 0, 0)?;
    if rest { end(vm, a)? }
    Ok(())
}

fn holder(vm: &mut Vm, me: Ref, prop: u64, vals: u64) { vm.set(me, "prop", prop); vm.set(me, "vals", vals) }
fn prop_name(vm: &mut Vm, x: Ref) -> u64 { if x != 0 && matches!(vm.d(x), Data::Str(_)) { x as u64 } else { vm.get(x, "name") } }
fn add(vm: &mut Vm, me: u64, f: &str, x: u64) { let mut l = r(vm.get(r(me), f)); if l == 0 { l = vm.list_of(vec![]); vm.set(r(me), f, l as u64) } if x != 0 { util::list(vm, l as u64).push(r(x)) } }
fn of(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let ob = m.p(0) == "Ljava/lang/Object;";
    let n = vm.new(if ob { "android/animation/ObjectAnimator" } else { "android/animation/ValueAnimator" }, Data::None);
    vm.set(n, "dur", 300);
    if ob { vm.set(n, "target", a[0]) }
    if &*m.info.name == "ofPropertyValuesHolder" { let l = vm.items(r(a[m.argc() - 1]))?; let l = vm.list_of(l); vm.set(n, "holders", l as u64); return o(n) }
    let vals = a[m.argc() - 1];
    let p = if ob { prop_name(vm, r(a[1])) } else { 0 };
    holder(vm, n, p, vals);
    if &*m.info.name == "ofArgb" { let e = vm.new("android/animation/ArgbEvaluator", Data::None); vm.set(n, "eval", e as u64) }
    if &*m.info.name == "ofObject" { let k = if ob { 2 } else { 0 }; vm.set(n, "eval", a[k]) }
    o(n)
}

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    g.iface("android/animation/TimeInterpolator", "", &[]);
    g.iface("android/view/animation/Interpolator", "android/animation/TimeInterpolator", &[]);
    let gi: Native = |vm, a, _| { let f = curve(vm, r(a[0]), gf(a[1]))?; fl(f) };
    g.def("android/view/animation/BaseInterpolator", ob, "android/view/animation/Interpolator", "k a b c d", &[("<init>", |vm, a, m| { if m.argc() == 1 && m.p(0) == "F" { vm.set(r(a[0]), "k", a[1]) } else if m.argc() == 4 { for (k, n) in ["a", "b", "c", "d"].iter().enumerate() { vm.set(r(a[0]), n, a[k + 1]) } } NOTHING }), ("getInterpolation", gi)]);
    g.same("android/view/animation/LinearInterpolator android/view/animation/AccelerateInterpolator android/view/animation/DecelerateInterpolator android/view/animation/AccelerateDecelerateInterpolator android/view/animation/OvershootInterpolator android/view/animation/AnticipateInterpolator android/view/animation/AnticipateOvershootInterpolator android/view/animation/BounceInterpolator android/view/animation/CycleInterpolator android/view/animation/PathInterpolator androidx/interpolator/view/animation/FastOutSlowInInterpolator androidx/interpolator/view/animation/LinearOutSlowInInterpolator androidx/interpolator/view/animation/FastOutLinearInInterpolator", "android/view/animation/BaseInterpolator", "");
    g.def("androidx/core/view/animation/PathInterpolatorCompat", ob, "", "", &[("create", |vm, a, _| { let i = vm.new("android/view/animation/PathInterpolator", Data::None); if a.len() >= 4 { for (k, n) in ["a", "b", "c", "d"].iter().enumerate() { vm.set(i, n, a[k]) } } o(i) })]);

    for n in ["android/animation/Animator$AnimatorListener", "android/animation/ValueAnimator$AnimatorUpdateListener", "android/view/animation/Animation$AnimationListener", "android/animation/TypeEvaluator"] { g.iface(n, "", &[]) }
    // The two-argument forms that Android 8 added call the old ones.
    g.add("android/animation/Animator$AnimatorListener", &[("onAnimationStart(Landroid/animation/Animator;Z)", |vm, a, _| vm.call(r(a[0]), "onAnimationStart(Landroid/animation/Animator;)V", &[a[1]])), ("onAnimationEnd(Landroid/animation/Animator;Z)", |vm, a, _| vm.call(r(a[0]), "onAnimationEnd(Landroid/animation/Animator;)V", &[a[1]]))]);
    let no: Native = |_, _, _| NOTHING;
    g.def("android/animation/AnimatorListenerAdapter", ob, "android/animation/Animator$AnimatorListener", "", &[("onAnimationStart", no), ("onAnimationEnd", no), ("onAnimationCancel", no), ("onAnimationRepeat", no), ("onAnimationPause", no), ("onAnimationResume", no)]);
    g.def("android/animation/ArgbEvaluator", ob, "android/animation/TypeEvaluator", "", &[("evaluate", |vm, a, _| { let (x, y) = (num::number(vm, r(a[2])).i32(), num::number(vm, r(a[3])).i32()); let c = paint::mix(x as u32, y as u32, gf(a[1]).clamp(0.0, 1.0)); o(vm.int(c as i32)) }), ("getInstance", |vm, _, _| o(single(vm, "android/animation/ArgbEvaluator")))]);
    g.def("android/animation/FloatEvaluator", ob, "android/animation/TypeEvaluator", "", &[("evaluate", |vm, a, _| { let (x, y) = (num::number(vm, r(a[2])).f() as f32, num::number(vm, r(a[3])).f() as f32); let v = x + (y - x) * gf(a[1]); o(vm.boxed("F", v.to_bits() as u64)) })]);
    g.def("android/animation/IntEvaluator", ob, "android/animation/TypeEvaluator", "", &[("evaluate", |vm, a, _| { let (x, y) = (num::number(vm, r(a[2])).f() as f32, num::number(vm, r(a[3])).f() as f32); let v = x + (y - x) * gf(a[1]); o(vm.int(v as i32)) })]);
    g.def("android/animation/Animator", ob, "", "dur dur_set delay curve ls on in_set after target told back", &[
        ("addListener", |vm, a, _| { add(vm, a[0], "ls", a[1]); NOTHING }), ("removeListener", |vm, a, _| { let l = vm.get(r(a[0]), "ls"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING }), ("removeAllListeners", |vm, a, _| { vm.set(r(a[0]), "ls", 0); NOTHING }), ("getListeners", |vm, a, _| Ok(vm.get(r(a[0]), "ls"))),
        ("start", |vm, a, _| { start(vm, r(a[0]))?; NOTHING }), ("cancel", |vm, a, _| { cancel(vm, r(a[0]), false)?; NOTHING }), ("end", |vm, a, _| { if vm.get(r(a[0]), "on") == 0 { start(vm, r(a[0]))? } cancel(vm, r(a[0]), true)?; NOTHING }), ("pause", no), ("resume", no), ("isPaused", |_, _, _| z(false)), ("isRunning", |vm, a, _| z(vm.get(r(a[0]), "on") != 0)), ("isStarted", |vm, a, _| z(vm.get(r(a[0]), "on") != 0)),
        ("setDuration", |vm, a, _| { vm.set(r(a[0]), "dur", a[1]); vm.set(r(a[0]), "dur_set", 1); Ok(a[0]) }), ("getDuration", |vm, a, _| Ok(vm.get(r(a[0]), "dur"))), ("setStartDelay", |vm, a, _| { vm.set(r(a[0]), "delay", a[1]); NOTHING }), ("getStartDelay", |vm, a, _| Ok(vm.get(r(a[0]), "delay"))), ("setInterpolator", |vm, a, _| { let x = if a[1] == 0 { vm.new("android/view/animation/LinearInterpolator", Data::None) as u64 } else { a[1] }; vm.set(r(a[0]), "curve", x); NOTHING }), ("getInterpolator", |vm, a, _| Ok(vm.get(r(a[0]), "curve"))), ("setTarget", |vm, a, _| { set_target(vm, r(a[0]), a[1]); NOTHING }),
        ("clone", |vm, a, _| { let c = vm.class_of(r(a[0])); let n = vm.new_of(c, Data::None); let f = vm.heap.objs[a[0] as usize].f.clone(); vm.heap.objs[n as usize].f = f; vm.set(n, "on", 0); o(n) }),
    ]);
    g.def("android/animation/ValueAnimator", "android/animation/Animator", "", "vals eval prop now holders updates frac count mode", &[
        ("<init>", |vm, a, _| { vm.set(r(a[0]), "dur", 300); NOTHING }), ("ofFloat", of), ("ofInt", of), ("ofArgb", of), ("ofObject", of), ("ofPropertyValuesHolder", of),
        ("setFloatValues", |vm, a, _| { vm.set(r(a[0]), "vals", a[1]); NOTHING }), ("setIntValues", |vm, a, _| { vm.set(r(a[0]), "vals", a[1]); NOTHING }), ("setObjectValues", |vm, a, _| { vm.set(r(a[0]), "vals", a[1]); NOTHING }), ("setEvaluator", |vm, a, _| { vm.set(r(a[0]), "eval", a[1]); NOTHING }), ("setPropertyName", |vm, a, _| { vm.set(r(a[0]), "prop", a[1]); NOTHING }),
        ("addUpdateListener", |vm, a, _| { add(vm, a[0], "updates", a[1]); NOTHING }), ("removeAllUpdateListeners", |vm, a, _| { vm.set(r(a[0]), "updates", 0); NOTHING }), ("removeUpdateListener", |vm, a, _| { let l = vm.get(r(a[0]), "updates"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING }),
        ("getAnimatedValue", |vm, a, m| { if m.argc() == 1 { let h = r(vm.get(r(a[0]), "holders")); let want = vm.s(r(a[1])); for x in if h != 0 { vm.items(h)? } else { vec![] } { if vm.s(r(vm.get(x, "prop"))) == want { return Ok(vm.get(x, "now")) } } } let n = vm.get(r(a[0]), "now"); if n != 0 { return Ok(n) } values_ready(vm, r(a[0]))?; apply_quiet(vm, r(a[0]))?; Ok(vm.get(r(a[0]), "now")) }), ("getAnimatedFraction", |vm, a, _| Ok(vm.get(r(a[0]), "frac"))),
        ("setRepeatCount", |vm, a, _| { vm.set(r(a[0]), "count", a[1]); NOTHING }), ("setRepeatMode", |vm, a, _| { vm.set(r(a[0]), "mode", a[1]); NOTHING }), ("getRepeatCount", |vm, a, _| Ok(vm.get(r(a[0]), "count"))), ("getRepeatMode", |vm, a, _| Ok(vm.get(r(a[0]), "mode").max(1))), ("setCurrentPlayTime", |vm, a, _| { let d = vm.get(r(a[0]), "dur").max(1); apply(vm, r(a[0]), (a[1] as f32 / d as f32).clamp(0.0, 1.0))?; NOTHING }), ("setCurrentFraction", |vm, a, _| { apply(vm, r(a[0]), gf(a[1]))?; NOTHING }), ("getCurrentPlayTime", |vm, a, _| { let t = now(vm); l(vm.ui.anims.iter().find(|x| x.a == r(a[0])).map_or(0, |x| t - x.t0)) }), ("reverse", |vm, a, _| { let v = r(vm.get(r(a[0]), "vals")); let c = match vm.d(v) { Data::Floats(v) => { let mut v = v.clone(); v.reverse(); Data::Floats(v) } Data::Ints(v) => { let mut v = v.clone(); v.reverse(); Data::Ints(v) } Data::Refs(v) => { let mut v = v.clone(); v.reverse(); Data::Refs(v) } _ => Data::None }; let k = vm.class_of(v); let n = vm.new_of(k, c); vm.set(r(a[0]), "vals", n as u64); start(vm, r(a[0]))?; vm.set(r(a[0]), "vals", v as u64); NOTHING }),
        ("getFrameDelay", |_, _, _| l(16)), ("setFrameDelay", no), ("areAnimatorsEnabled", |_, _, _| z(true)), ("getDurationScale", |_, _, _| fl(1.0)),
    ]);
    g.def("android/animation/ObjectAnimator", "android/animation/ValueAnimator", "", "", &[("getTarget", |vm, a, _| Ok(vm.get(r(a[0]), "target"))), ("getPropertyName", |vm, a, _| Ok(vm.get(r(a[0]), "prop"))), ("setAutoCancel", no)]);
    let pv: Native = |vm, a, m| { let h = vm.new("android/animation/PropertyValuesHolder", Data::None); let n = prop_name(vm, r(a[0])); holder(vm, h, n, a[m.argc() - 1]); if &*m.info.name == "ofObject" { vm.set(h, "eval", a[1]) } o(h) };
    g.def("android/animation/PropertyValuesHolder", ob, "", "prop vals eval now", &[("ofFloat", pv), ("ofInt", pv), ("ofObject", pv), ("ofKeyframe", pv)]);
    g.def("android/animation/AnimatorSet", "android/animation/Animator", "", "steps left", &[("playTogether", |vm, a, _| { let v = vm.items(r(a[1]))?; play(vm, r(a[0]), v, false); NOTHING }), ("playSequentially", |vm, a, _| { let v = vm.items(r(a[1]))?; play(vm, r(a[0]), v, true); NOTHING }), ("play", |vm, a, _| { add(vm, a[0], "steps", a[1]); let b = vm.new("android/animation/AnimatorSet$Builder", Data::None); vm.set(b, "set", a[0]); vm.set(b, "a", a[1]); vm.set(r(a[1]), "after", 0); o(b) }), ("getChildAnimations", |vm, a, _| { add(vm, a[0], "steps", 0); Ok(vm.get(r(a[0]), "steps")) })]);
    g.def("android/animation/AnimatorSet$Builder", ob, "", "set a", &[("with", |vm, a, _| { let s = vm.get(r(a[0]), "set"); let base = r(vm.get(r(a[0]), "a")); let af = vm.get(base, "after"); add(vm, s, "steps", a[1]); vm.set(r(a[1]), "after", af); Ok(a[0]) }), ("before", |vm, a, _| { let s = vm.get(r(a[0]), "set"); let base = vm.get(r(a[0]), "a"); add(vm, s, "steps", a[1]); vm.set(r(a[1]), "after", base); Ok(a[0]) }), ("after", |vm, a, m| { let base = r(vm.get(r(a[0]), "a")); if m.p(0) == "J" { vm.set(base, "delay", a[1]) } else { let s = vm.get(r(a[0]), "set"); add(vm, s, "steps", a[1]); vm.set(base, "after", a[1]) } Ok(a[0]) })]);
    g.def("android/animation/AnimatorInflater", ob, "", "", &[("loadAnimator", |vm, a, _| match vm.ui.res_text(a[1] as u32).and_then(|p| vm.ui.xml(&p)) { Some(n) => o(animator_xml(vm, &n)), None => Err(vm.throw("android/content/res/Resources$NotFoundException", "animator")) })]);
    g.same("android/animation/LayoutTransition android/animation/StateListAnimator", ob, "");

    let mut va: Vec<(&'static str, Native)> = PROPS.iter().map(|p| (*p, aim as Native)).collect();
    va.extend([("alphaBy", aim as Native), ("translationXBy", aim), ("translationYBy", aim), ("translationZBy", aim), ("scaleXBy", aim), ("scaleYBy", aim), ("rotationBy", aim), ("rotationXBy", aim), ("rotationYBy", aim), ("xBy", aim), ("yBy", aim)]);
    va.extend::<[(&'static str, Native); 12]>([
        ("setDuration", |vm, a, _| { vm.set(r(a[0]), "dur", a[1]); Ok(a[0]) }), ("setStartDelay", |vm, a, _| { vm.set(r(a[0]), "delay", a[1]); if vm.ui.anims.iter().any(|x| x.a == r(a[0]) && x.loops == 0) { go(vm, r(a[0])) } Ok(a[0]) }), ("setInterpolator", |vm, a, _| { vm.set(r(a[0]), "curve", a[1]); Ok(a[0]) }), ("setListener", |vm, a, _| { vm.set(r(a[0]), "ls", 0); if a[1] != 0 { add(vm, a[0], "ls", a[1]) } Ok(a[0]) }), ("setUpdateListener", |_, a, _| Ok(a[0])), ("withStartAction", |vm, a, _| { vm.set(r(a[0]), "start", a[1]); go(vm, r(a[0])); Ok(a[0]) }), ("withEndAction", |vm, a, _| { vm.set(r(a[0]), "end", a[1]); go(vm, r(a[0])); Ok(a[0]) }), ("withLayer", |_, a, _| Ok(a[0])),
        ("start", |vm, a, _| { go(vm, r(a[0])); NOTHING }), ("cancel", |vm, a, _| { let had = vm.ui.anims.iter().any(|x| x.a == r(a[0])); vm.ui.anims.retain(|x| x.a != r(a[0])); for f in ["goals", "end", "end0", "start"] { vm.set(r(a[0]), f, 0) } if had { tell(vm, r(a[0]), "Cancel")?; tell(vm, r(a[0]), "End")? } NOTHING }), ("getDuration", |vm, a, _| Ok(vm.get(r(a[0]), "dur"))), ("getStartDelay", |vm, a, _| Ok(vm.get(r(a[0]), "delay"))),
    ]);
    g.def("android/view/ViewPropertyAnimator", ob, "", "view dur delay curve ls goals from to start end start0 end0", &va);

    g.def("android/view/animation/Animation", ob, "", "dur delay curve count mode after no_before l t0 view in ended", &[
        ("setDuration", |vm, a, _| { vm.set(r(a[0]), "dur", a[1]); NOTHING }), ("getDuration", |vm, a, _| Ok(vm.get(r(a[0]), "dur"))), ("setStartOffset", |vm, a, _| { vm.set(r(a[0]), "delay", a[1]); NOTHING }), ("getStartOffset", |vm, a, _| Ok(vm.get(r(a[0]), "delay"))), ("setInterpolator", |vm, a, m| { let x = if m.argc() == 2 { load_curve(vm, a[2] as u32) as u64 } else { a[1] }; vm.set(r(a[0]), "curve", x); NOTHING }), ("setRepeatCount", |vm, a, _| { vm.set(r(a[0]), "count", a[1]); NOTHING }), ("setRepeatMode", |vm, a, _| { vm.set(r(a[0]), "mode", a[1]); NOTHING }), ("setFillAfter", |vm, a, _| { vm.set(r(a[0]), "after", a[1]); NOTHING }), ("setFillBefore", no), ("setFillEnabled", no), ("setAnimationListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING }), ("applyTransformation", no), ("initialize", no),
        ("cancel", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); if v != 0 { stop_tween(vm, v) } NOTHING }), ("reset", no), ("start", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); if v != 0 { start_tween(vm, v, r(a[0])) } NOTHING }), ("startNow", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); if v != 0 { start_tween(vm, v, r(a[0])) } NOTHING }), ("hasStarted", |vm, a, _| z(vm.get(r(a[0]), "t0") != 0)), ("hasEnded", |vm, a, _| { let x = r(a[0]); z(vm.get(x, "t0") != 0 && !vm.ui.anims.iter().any(|q| q.a == x)) }), ("willChangeBounds", |_, _, _| z(true)),
    ]);
    g.def("android/view/animation/Transformation", ob, "", "m alpha", &[("getMatrix", |vm, a, _| Ok(vm.get(r(a[0]), "m"))), ("setAlpha", |vm, a, _| { vm.set(r(a[0]), "alpha", a[1]); NOTHING }), ("getAlpha", |vm, a, _| Ok(vm.get(r(a[0]), "alpha")))]);
    const NUMS: &str = "a b c d e f ta tb tc td te tf";
    g.def("android/view/animation/AlphaAnimation", "android/view/animation/Animation", "", NUMS, &[("<init>", |vm, a, m| { if m.p(0) == "F" { vm.set(r(a[0]), "a", a[1]); vm.set(r(a[0]), "b", a[2]) } NOTHING })]);
    let four: Native = |vm, a, m| {
        let me = r(a[0]);
        let ps: Vec<&str> = (0..m.argc()).map(|k| m.p(k)).collect();
        // Numbers come alone or with a type before them: absolute, relative to the view, relative to its parent.
        let names: &[&str] = if vm.native_base(vm.class_of(me)).ends_with("RotateAnimation") { &["a", "b", "e", "f"] } else { &["a", "b", "c", "d", "e", "f"] };
        let (mut k, mut ty) = (0, 0);
        for (q, p) in ps.iter().enumerate() { if *p == "I" { ty = a[q + 1] } else if *p == "F" && k < names.len() { vm.set(me, names[k], a[q + 1]); vm.set(me, &format!("t{}", names[k]), ty); ty = 0; k += 1 } }
        NOTHING
    };
    g.def("android/view/animation/TranslateAnimation", "android/view/animation/Animation", "", NUMS, &[("<init>", four)]);
    g.def("android/view/animation/ScaleAnimation", "android/view/animation/Animation", "", NUMS, &[("<init>", four)]);
    g.def("android/view/animation/RotateAnimation", "android/view/animation/Animation", "", NUMS, &[("<init>", four)]);
    g.def("android/view/animation/AnimationSet", "android/view/animation/Animation", "", "kids", &[("addAnimation", |vm, a, _| { add(vm, a[0], "kids", a[1]); vm.set(r(a[1]), "in", 1); NOTHING }), ("getAnimations", |vm, a, _| Ok(vm.get(r(a[0]), "kids"))), ("setDuration", |vm, a, _| { let k = r(vm.get(r(a[0]), "kids")); for x in if k != 0 { vm.items(k)? } else { vec![] } { vm.set(x, "dur", a[1]) } NOTHING })]);
    g.def("android/view/animation/AnimationUtils", ob, "", "", &[
        ("loadAnimation", |vm, a, _| { let id = a[1] as u32; if id >> 24 == 1 { let x = vm.new("android/view/animation/AlphaAnimation", Data::None); let (p, q) = if id & 1 == 0 { (0f32, 1f32) } else { (1.0, 0.0) }; vm.set(x, "a", p.to_bits() as u64); vm.set(x, "b", q.to_bits() as u64); vm.set(x, "dur", 300); return o(x) } match vm.ui.res_text(id).and_then(|p| vm.ui.xml(&p)) { Some(n) => o(from_xml(vm, &n)), None => Err(vm.throw("android/content/res/Resources$NotFoundException", "animation")) } }),
        ("loadInterpolator", |vm, a, _| o(load_curve(vm, a[1] as u32))), ("currentAnimationTimeMillis", |vm, _, _| l(now(vm))), ("loadLayoutAnimation", |_, _, _| NOTHING),
    ]);

    g.def("androidx/dynamicanimation/animation/SpringForce", ob, "", "goal stiff damp", &[("<init>", |vm, a, m| { if m.argc() == 1 { vm.set(r(a[0]), "goal", a[1]) } vm.set(r(a[0]), "stiff", 1500f32.to_bits() as u64); vm.set(r(a[0]), "damp", 0.5f32.to_bits() as u64); NOTHING }), ("setStiffness", |vm, a, _| { vm.set(r(a[0]), "stiff", a[1]); Ok(a[0]) }), ("setDampingRatio", |vm, a, _| { vm.set(r(a[0]), "damp", a[1]); Ok(a[0]) }), ("setFinalPosition", |vm, a, _| { vm.set(r(a[0]), "goal", a[1]); Ok(a[0]) })]);

    // Scrollers only do sums; the app moves the view itself.
    let sc: &[(&'static str, Native)] = &[
        ("startScroll", |vm, a, m| { let me = r(a[0]); let d = if m.argc() == 5 { a[5] as i32 as i64 } else { 250 }; let t = now(vm); for (n, v) in [("x0", a[1]), ("y0", a[2]), ("dx", a[3]), ("dy", a[4]), ("dur", d as u64), ("t0", t as u64), ("live", 1), ("mode", 0)] { vm.set(me, n, v) } NOTHING }),
        ("fling", |vm, a, _| { let me = r(a[0]); let t = now(vm); let (vx, vy) = (a[3] as i32 as f32, a[4] as i32 as f32); let lim = |s: f32, v: f32, lo: u64, hi: u64| ((s + v * 0.35) as i32).clamp((lo as i32).min(hi as i32), hi as i32) - s as i32; let (dx, dy) = (lim(a[1] as i32 as f32, vx, a[5], a[6]), lim(a[2] as i32 as f32, vy, a[7], a[8])); for (n, v) in [("x0", a[1]), ("y0", a[2]), ("dx", dx as u32 as u64), ("dy", dy as u32 as u64), ("dur", 900), ("t0", t as u64), ("live", 1), ("mode", 1)] { vm.set(me, n, v) } NOTHING }),
        ("computeScrollOffset", |vm, a, _| { let me = r(a[0]); if vm.get(me, "live") == 0 { return z(false) } let t = now(vm) - vm.get(me, "t0") as i64; let k = (t as f32 / (vm.get(me, "dur") as f32).max(1.0)).min(1.0); let f = 1.0 - (1.0 - k).powi(3); for (n, s, d) in [("x", "x0", "dx"), ("y", "y0", "dy")] { let v = vm.get(me, s) as i32 + (vm.get(me, d) as i32 as f32 * f).round() as i32; vm.set(me, n, v as u32 as u64) } if k >= 1.0 { vm.set(me, "live", 0) } z(true) }),
        ("getCurrX", |vm, a, _| Ok(vm.get(r(a[0]), "x"))), ("getCurrY", |vm, a, _| Ok(vm.get(r(a[0]), "y"))), ("getFinalX", |vm, a, _| i((vm.get(r(a[0]), "x0") as i32).wrapping_add(vm.get(r(a[0]), "dx") as i32))), ("getFinalY", |vm, a, _| i((vm.get(r(a[0]), "y0") as i32).wrapping_add(vm.get(r(a[0]), "dy") as i32))), ("isFinished", |vm, a, _| z(vm.get(r(a[0]), "live") == 0)), ("forceFinished", |vm, a, _| { vm.set(r(a[0]), "live", (a[1] == 0) as u64); NOTHING }), ("abortAnimation", |vm, a, _| { vm.set(r(a[0]), "live", 0); NOTHING }), ("getCurrVelocity", |_, _, _| fl(0.0)), ("springBack", |_, _, _| z(false)), ("getDuration", |vm, a, _| Ok(vm.get(r(a[0]), "dur"))),
    ];
    g.def("android/widget/Scroller", ob, "", "x y x0 y0 dx dy dur t0 live mode", sc);
    g.def("android/widget/OverScroller", ob, "", "x y x0 y0 dx dy dur t0 live mode", sc);
}
fn apply_quiet(vm: &mut Vm, a: Ref) -> Done { let us = vm.get(a, "updates"); vm.set(a, "updates", 0); let r_ = apply(vm, a, 0.0); vm.set(a, "updates", us); r_ }
