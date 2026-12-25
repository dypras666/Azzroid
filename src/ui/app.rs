//! The life of an app: its main loop, activities, services, messages between threads, and what is on the screen.
use super::drawable as dr;
use super::paint::*;
use super::view::*;
use super::widget::*;
use super::*;
use std::cell::RefCell;

type Done = Result<(), Stop>;
type M = (&'static str, Native);

// ---- messages ----------------------------------------------------------------------------------

/// Run a Runnable later. Looper 0 is the main thread.
pub fn post(vm: &mut Vm, looper: Ref, handler: Ref, run: Ref, delay: i64) { send(vm, looper, handler, 0, run, 0, touch::now(vm) + delay.max(0)) }
fn send(vm: &mut Vm, looper: Ref, handler: Ref, msg: Ref, run: Ref, token: Ref, at: i64) { let looper = if looper == vm.ui.looper { 0 } else { looper }; vm.ui.seq += 1; let seq = vm.ui.seq; vm.ui.queue.push(Msg { at, seq, looper, handler, msg, run, token }); wake(vm, looper, at) }
/// Whoever runs this looper has something to do from then on.
fn wake(vm: &mut Vm, looper: Ref, at: i64) { if looper != 0 { vm.tell(looper as u64 | EVENT, true) } else if at <= touch::now(vm) { vm.ts.called = true } }
fn take(vm: &mut Vm, looper: Ref, now: i64) -> Option<Msg> { let i = vm.ui.queue.iter().enumerate().filter(|m| m.1.looper == looper && m.1.at <= now).min_by_key(|m| (m.1.at, m.1.seq))?.0; Some(vm.ui.queue.remove(i)) }
fn deliver(vm: &mut Vm, m: &Msg) -> Done {
    if m.run != 0 { vm.call(m.run, RUN, &[])?; return Ok(()) }
    let cb = r(vm.get(m.msg, "callback"));
    if cb != 0 { vm.call(cb, RUN, &[])?; return Ok(()) }
    vm.call(m.handler, "dispatchMessage(Landroid/os/Message;)V", &[m.msg as u64])?;
    Ok(())
}
pub fn main_looper(vm: &mut Vm) -> Ref { if vm.ui.looper == 0 { let l = vm.new("android/os/Looper", Data::None); vm.ui.looper = l } vm.ui.looper }
pub fn main_handler(vm: &mut Vm) -> Ref { let l = main_looper(vm); let h = single(vm, "android/os/Handler"); vm.set(h, "looper", l as u64); h }
fn on_main(vm: &Vm) -> bool { vm.th.id == 0 }
fn my_looper(vm: &mut Vm) -> Ref { if on_main(vm) { main_looper(vm) } else { r(vm.get(vm.th.obj, "$looper")) } }

/// Something of Azzroid's own to do later, as a Runnable.
#[repr(u64)]
#[derive(Clone, Copy)]
pub enum Job { Launch, Finish, Tick, Frame, Service, Bound, Broadcast, Pending, Granted, Result, Chrono, Home, Back, Call, Recreate, StopService }
pub fn job(vm: &mut Vm, k: Job, v: [u64; 4]) -> Ref { let j = vm.new("azz/Job", Data::None); vm.set(j, "k", k as u64); for (n, x) in ["a", "b", "c", "d"].iter().zip(v) { vm.set(j, n, x) } j }
pub fn later(vm: &mut Vm, k: Job, v: [u64; 4], delay: i64) -> Ref { let j = job(vm, k, v); post(vm, 0, 0, j, delay); j }
fn run_job(vm: &mut Vm, j: Ref) -> Done {
    let v: Vec<u64> = ["a", "b", "c", "d"].iter().map(|n| vm.get(j, n)).collect();
    let (a, b, c, d) = (r(v[0]), v[1], v[2], v[3]);
    let k = vm.get(j, "k");
    match k {
        k if k == Job::Launch as u64 => launch(vm, a, r(b), c as i32)?,
        k if k == Job::Finish as u64 => finished(vm, a)?,
        k if k == Job::Recreate as u64 => recreate(vm, a)?,
        k if k == Job::Tick as u64 => count_down(vm, a)?,
        k if k == Job::Frame as u64 => { let t = vm.t0.elapsed().as_nanos() as u64; vm.call(a, "doFrame(J)V", &[t])?; }
        k if k == Job::Service as u64 => { let s = service(vm, a)?; if s != 0 { let n = vm.ui.seq; vm.call(s, "onStartCommand(Landroid/content/Intent;II)I", &[a as u64, 0, n])?; } }
        k if k == Job::StopService as u64 => end_service(vm, a)?,
        k if k == Job::Bound as u64 => { let s = service(vm, a)?; if s != 0 { let binder = vm.call(s, "onBind(Landroid/content/Intent;)Landroid/os/IBinder;", &[a as u64])?; let n = component(vm, s); if binder != 0 { vm.call(r(b), "onServiceConnected(Landroid/content/ComponentName;Landroid/os/IBinder;)V", &[n as u64, binder])?; } } }
        k if k == Job::Broadcast as u64 => { if c != 0 && !vm.ui.receivers.iter().any(|x| x.0 == a) { return Ok(()) } let x = context(vm); vm.call(a, "onReceive(Landroid/content/Context;Landroid/content/Intent;)V", &[x as u64, b])?; }
        k if k == Job::Pending as u64 => { pending(vm, a)?; if c != 0 { later(vm, Job::Pending, [a as u64, 0, c, 0], c as i64); } }
        k if k == Job::Granted as u64 => { let n = vm.items(r(b))?.len(); let cl = vm.class("[I"); let g = vm.new_of(cl, Data::Ints(vec![0; n])); vm.call(a, "onRequestPermissionsResult(I[Ljava/lang/String;[I)V", &[c, b, g as u64])?; }
        k if k == Job::Result as u64 => give_result(vm, a, b as i32, c as i32, r(d))?,
        k if k == Job::Chrono as u64 => tick_chronometer(vm, a),
        k if k == Job::Home as u64 => go_up(vm, a)?,
        k if k == Job::Back as u64 => default_back(vm, a)?,
        _ => { let s = vm.s(r(b)); vm.call(a, &s, if c != 0 { &v[3..4] } else { &[] })?; }
    }
    Ok(())
}

// ---- the main loop -----------------------------------------------------------------------------

/// Start the app. Texts of errors are for the person using it.
pub fn start(vm: &mut Vm) -> Result<(), String> {
    let n = match vm.ui.first.clone() { Some(n) => vm.ui.full_name(&n), None => launcher(vm) };
    if n.is_empty() { return Err("This app has no screen to open.".into()) }
    main_looper(vm);
    let t = vm.ui.application().and_then(|a| a.attr("theme")).map_or(0, |t| t.val.data);
    vm.ui.use_theme(t, false);
    let r = (|| -> Done {
        let name = vm.ui.application().and_then(|a| a.attr("name")).and_then(|a| vm.ui.attr_text(a)).map(|n| vm.ui.full_name(&n));
        let mut c = vm.class("Landroid/app/Application;");
        if let Some(n) = name { let d = format!("L{};", n.replace('.', "/")); if vm.known(&d) { c = vm.class(&d) } }
        // The context exists before the constructor runs, as code there may already ask for it.
        let ctx = vm.new("azz/Context", Data::None);
        vm.ui.app = ctx;
        let a = vm.construct(c, "<init>()V", &[])?;
        vm.ui.app = a;
        vm.call(a, "attachBaseContext(Landroid/content/Context;)V", &[ctx as u64])?;
        vm.call(a, "onCreate()V", &[])?;
        let x = vm.new("android/content/Intent", Data::None);
        let s = vm.str("android.intent.action.MAIN");
        vm.set(x, "act", s as u64);
        intent_class(vm, x, &n);
        launch(vm, x, 0, -1)
    })();
    done(vm, r);
    Ok(())
}
pub fn launcher(vm: &Vm) -> String { let a = vm.ui.activities(); a.iter().find(|a| if vm.ui.tv { a.tv } else { a.launcher }).or(a.iter().find(|a| a.launcher || a.tv)).or(a.first()).map_or(String::new(), |a| a.name.clone()) }

/// Do what is due. The answer is how many milliseconds nothing will happen by itself.
pub fn step(vm: &mut Vm) -> i64 {
    let begin = touch::now(vm);
    let last = vm.ui.seq;
    while vm.ui.crash.is_none() && !vm.ui.quit {
        let now = touch::now(vm);
        let Some(m) = take(vm, 0, now) else { break };
        let again = m.seq > last;
        let r = deliver(vm, &m);
        done(vm, r);
        if now - begin > 24 || (again && now - begin > 8) { break }
    }
    if vm.ui.crash.is_some() || vm.ui.quit { return 1000 }
    touch::tick(vm);
    anim::tick(vm);
    // Other threads leave time for the next picture while something moves.
    let ms = if vm.ui.moving || !vm.ui.anims.is_empty() || vm.ui.touch.busy() { 4 } else { 8 };
    vm.run_threads(ms);
    for _ in 0..3 { if vm.ui.relayout { layout_all(vm) } }
    let now = touch::now(vm);
    if vm.ui.toast.as_ref().is_some_and(|t| t.1 <= now) { vm.ui.toast = None; dirty(vm) }
    if vm.ui.blinking && now / 500 != begin / 500 { dirty(vm) }
    if vm.ui.moving { dirty(vm) }
    // The app is over when its last activity has gone and no other is on its way.
    if vm.ui.stack.is_empty() && vm.ui.windows.is_empty() && !vm.ui.queue.iter().any(|m| m.run != 0 && vm.slot(m.run, "k") != usize::MAX && vm.get(m.run, "k") == Job::Launch as u64) { vm.ui.quit = true }
    vm.gc_if_due();
    let mut wait = if vm.ui.relayout { 0 } else if vm.ui.moving || !vm.ui.anims.is_empty() || vm.ui.touch.busy() { 16 } else { 1000 };
    if vm.ui.blinking { wait = wait.min(500 - now % 500) }
    if let Some(t) = vm.ui.toast.as_ref() { wait = wait.min(t.1 - now) }
    if let Some(t) = vm.ui.touch.deadline() { wait = wait.min(t - now) }
    // The messages of other loopers are the business of their threads.
    for m in vm.ui.queue.iter().filter(|m| m.looper == 0) { wait = wait.min(m.at - now) }
    wait.min(vm.idle()).max(0)
}

/// The first window that can be seen: everything below a full one is hidden.
fn lowest(vm: &Vm) -> usize { vm.ui.windows.iter().rposition(|w| w.full).unwrap_or(0) }
fn wear(vm: &mut Vm, i: usize) { if let Some(w) = vm.ui.windows.get(i) { let (t, d, a) = (w.theme.clone(), w.dark, w.accent); (vm.ui.theme, vm.ui.dark, vm.ui.accent) = (t, d, a) } }
fn wear_top(vm: &mut Vm) { let n = vm.ui.windows.len(); if n > 0 { wear(vm, n - 1) } }
fn place(vm: &mut Vm, i: usize) -> Done {
    let (root, full, dim) = { let w = &vm.ui.windows[i]; (w.root, w.full, w.dim) };
    if root == 0 { return Ok(()) }
    let (sw, sh) = (vm.ui.w, vm.ui.h);
    let p = vw(vm, root).lp;
    if full || p == 0 { measure(vm, root, spec(EXACT, sw), spec(EXACT, sh))?; layout(vm, root, 0, 0, sw, sh)?; if let Some(w) = vm.ui.windows.iter_mut().find(|w| w.root == root) { (w.x, w.y, w.w, w.h) = (0, 0, sw, sh) } return Ok(()) }
    let g = |vm: &Vm, n: &str| vm.get(p, n) as i32;
    let edge = if dim { vm.ui.px(16.0) } else { 0 };
    let most = (sw - 2 * edge).min(if dim { vm.ui.px(if sw > sh { 420.0 } else { 560.0 }) } else { sw });
    let s = |v: i32, max: i32| if v == -1 { spec(EXACT, max) } else if v >= 0 { spec(EXACT, v.min(max)) } else { spec(MOST, max) };
    let (lw, lh) = (g(vm, "width"), g(vm, "height"));
    measure(vm, root, if lw == -1 && !dim { spec(EXACT, sw) } else { s(lw, most) }, if lh == -1 { spec(EXACT, sh) } else { s(lh, sh - 2 * edge) })?;
    let (w, h) = { let v = vw(vm, root); (v.mw, v.mh) };
    let gr = inflate::start(g(vm, "gravity"));
    let gr = if gr == 0 || gr == -1 { 0x11 } else { gr };
    let (x, y) = (g(vm, "x"), g(vm, "y"));
    let x = match gr & 7 { 3 => x, 5 => sw - w - x, _ => (sw - w) / 2 + x };
    let y = match gr & 0x70 { 0x30 => y, 0x50 => sh - h - y, _ => (sh - h) / 2 + y };
    layout(vm, root, 0, 0, w, h)?;
    if let Some(k) = vm.ui.windows.iter_mut().find(|k| k.root == root) { (k.x, k.y, k.w, k.h) = (x, y, w, h) }
    Ok(())
}
pub fn layout_all(vm: &mut Vm) {
    vm.ui.relayout = false;
    vm.native_depth += 1;
    let mut i = lowest(vm);
    while i < vm.ui.windows.len() { wear(vm, i); let r = place(vm, i); done(vm, r); i += 1 }
    vm.native_depth -= 1;
    wear_top(vm);
    let fresh: Vec<(Ref, Ref)> = vm.ui.windows.iter_mut().filter(|w| w.fresh).map(|w| { w.fresh = false; (w.owner, w.root) }).collect();
    for (o, root) in fresh {
        if (vm.ui.tv || vm.ui.keys) && vm.ui.windows.iter().any(|w| w.root == root && w.keys) { if vm.ui.focus == 0 || !inside(vm, vm.ui.focus, root) { let f = touch::first_focus(vm, root); if f != 0 { let r = set_focus(vm, f); done(vm, r); } } }
        if o != 0 && vm.overrides(o, "onWindowFocusChanged(Z)V").is_some() { fire(vm, o, "onWindowFocusChanged(Z)V", &[1]); }
        let mut all = vec![];
        every(vm, root, &mut all);
        for v in all { if vm.overrides(v, "onWindowFocusChanged(Z)V").is_some() { fire(vm, v, "onWindowFocusChanged(Z)V", &[1]); } }
    }
    observers(vm, "layouts", "onGlobalLayout()V");
}
fn every(vm: &mut Vm, v: Ref, o: &mut Vec<Ref>) { o.push(v); for k in vw(vm, v).kids.clone() { every(vm, k, o) } }
fn observers(vm: &mut Vm, list: &str, sig: &str) { let Some(t) = vm.ui.singles.get("android/view/ViewTreeObserver").copied() else { return }; let l = r(vm.get(t, list)); if l != 0 { for x in vm.items(l).unwrap_or_default() { fire(vm, x, sig, &[]); } } }

/// Draw the screen.
pub fn draw_all(vm: &mut Vm, pix: &Pix) {
    vm.ui.dirty = false;
    vm.ui.moving = false;
    vm.ui.blinking = false;
    observers(vm, "draws", "onPreDraw()Z");
    vm.native_depth += 1;
    let b = graphics::bitmap(vm, pix.clone());
    let c = graphics::canvas_on(vm, b);
    vm.pins.push(b);
    vm.pins.push(c);
    let first = lowest(vm);
    vm.canvas(c).borrow_mut().fill_all(0xff000000, tiny_skia::BlendMode::Source);
    for i in first..vm.ui.windows.len() {
        let Some(w) = vm.ui.windows.get(i) else { break };
        let (root, x, y, dim) = (w.root, w.x, w.y, w.dim);
        if root == 0 { continue }
        wear(vm, i);
        let k = vm.canvas(c);
        if dim { k.borrow_mut().fill_all(0x99000000, tiny_skia::BlendMode::SourceOver) }
        let n = { let mut k = k.borrow_mut(); let n = k.save(); k.translate(x as f32, y as f32); n };
        let r = draw_child(vm, root, c);
        k.borrow_mut().restore_to(n);
        done(vm, r);
    }
    wear_top(vm);
    if let Some((s, _)) = vm.ui.toast.clone() { draw_toast(vm, c, &s) }
    vm.pins.truncate(vm.pins.len().saturating_sub(2));
    vm.native_depth -= 1;
}
fn draw_toast(vm: &mut Vm, c: Ref, s: &str) {
    let d = vm.ui.density;
    let (sw, sh) = (vm.ui.w as f32, vm.ui.h as f32);
    let mut t = Text::new(14.0 * d, 0xffffffff);
    t.s = Rc::new(s.chars().collect());
    let l = t.layout((sw - 80.0 * d) as i32);
    let (w, h) = (l.w + 36.0 * d, l.lh * l.v.len() as f32 + 20.0 * d);
    let (x, y) = ((sw - w) / 2.0, sh - h - 56.0 * d);
    let k = vm.canvas(c);
    let mut k = k.borrow_mut();
    let mut b = Shape::default();
    b.rrect(x, y, x + w, y + h, [(h / 2.0).min(22.0 * d); 4]);
    k.shape(&b, &Paint::fill(0xf0323232));
    let p = t.paint();
    let p = Paint { color: 0xffffffff, ..p };
    for (i, v) in l.v.iter().enumerate() { let s: String = t.s[v.0..v.1].iter().collect(); k.text(&s, (sw - v.2) / 2.0, y + 10.0 * d + l.lh * i as f32 + l.base, &p); }
}
pub fn toast(vm: &mut Vm, s: &str, long: bool) { if vm.verbose { eprintln!("azzroid: toast: {s}") } let t = touch::now(vm) + if long { 3500 } else { 2000 }; vm.ui.toast = Some((s.into(), t)); dirty(vm) }
pub fn open_link(vm: &mut Vm, u: &str) { eprintln!("azzroid: link: {u}"); toast(vm, u, true) }

// ---- windows -----------------------------------------------------------------------------------

pub fn open_window(vm: &mut Vm, owner: Ref, root: Ref, full: bool, dim: bool, cancel: bool) -> Done {
    let w = Window { owner, root, x: 0, y: 0, w: vm.ui.w, h: vm.ui.h, full, dim, cancel, theme: vm.ui.theme.clone(), dark: vm.ui.dark, accent: vm.ui.accent, fresh: true, keys: true };
    vm.ui.windows.push(w);
    relayout(vm);
    if root != 0 { attach(vm, root, true)? }
    Ok(())
}
pub fn close_window(vm: &mut Vm, root: Ref) -> Done {
    if root == 0 || !vm.ui.windows.iter().any(|w| w.root == root) { return Ok(()) }
    if inside(vm, vm.ui.focus, root) { vm.ui.focus = 0 }
    vm.ui.windows.retain(|w| w.root != root);
    vm.ui.touch.no_intercept = false;
    attach(vm, root, false)?;
    wear_top(vm);
    relayout(vm);
    Ok(())
}
fn window_of(vm: &mut Vm, owner: Ref) -> Option<&mut Window> { vm.ui.windows.iter_mut().find(|w| w.owner == owner) }

/// An attribute of Android itself in the current theme, or what its default themes say.
fn sys_flag(vm: &Vm, n: &str) -> Option<bool> { let id = *attr_names().iter().find(|x| *x.1 == n)?.0; let v = *vm.ui.theme.get(&id)?; vm.ui.deref(v).map(|v| v.data != 0) }
fn has_bar(vm: &mut Vm, a: Ref) -> bool {
    if vm.get(a, "nobar") != 0 || vm.ui.tv { return false }
    let id = vm.get(a, "theme") as u32;
    let compat = vm.is(a, "androidx/appcompat/app/AppCompatActivity");
    let base = vm.ui.base_style(id);
    let own = |vm: &Vm, n: &str| vm.ui.table.id(&format!("attr/{n}")).and_then(|i| vm.ui.theme.get(&i)).and_then(|v| vm.ui.deref(*v)).map(|v| v.data != 0);
    if compat { return own(vm, "windowActionBar") == Some(true) && own(vm, "windowNoTitle") != Some(true) }
    if sys_flag(vm, "windowActionBar") == Some(false) || sys_flag(vm, "windowNoTitle") == Some(true) { return false }
    !["NoActionBar", "NoTitleBar", "Leanback", "Dialog", "Panel", "Translucent"].iter().any(|n| base.contains(n))
}
/// The root of an activity's window, made when it is first needed.
pub fn decor(vm: &mut Vm, a: Ref) -> Result<Ref, Stop> {
    let d = r(vm.get(a, "root"));
    if d != 0 { return Ok(d) }
    let root = vm.new("android/widget/FrameLayout", Data::None);
    vm.set(a, "root", root as u64);
    vw(vm, root).ctx = a;
    let bg = vm.drawable(Raw { ty: ATTR, data: 0x01010054 });
    let float = vm.get(a, "float") != 0;
    if bg != 0 { vw(vm, root).bg = bg } else { set_color(vm, root, if vm.ui.dark { 0xff303030 } else { 0xfffafafa }) }
    let col = vm.new("android/widget/LinearLayout", Data::None);
    vw(vm, col).ctx = a;
    if let Kind::Linear { down, .. } = &mut vw(vm, col).kind { *down = true }
    let fill = if float { -2 } else { -1 };
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", if float { -2 } else { -1 }, fill);
    add_view(vm, root, col, -1, p)?;
    if has_bar(vm, a) {
        let bar = vm.new("androidx/appcompat/widget/Toolbar", Data::None);
        vw(vm, bar).ctx = a;
        let c = vm.ui.themed("colorPrimary").filter(|c| c.is_color()).map_or(if vm.ui.dark { 0xff212121 } else { 0xfff5f5f5 }, |c| c.data);
        set_color(vm, bar, c);
        vw(vm, bar).elev = 4.0 * vm.ui.density;
        let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", -1, vm.ui.px(56.0));
        add_view(vm, col, bar, -1, p)?;
        vm.set(a, "bar", bar as u64);
        let t = r(vm.get(a, "title"));
        set_title(vm, bar, t, false)?;
    }
    let box_ = vm.new("android/widget/FrameLayout", Data::None);
    vw(vm, box_).ctx = a;
    vw(vm, box_).id = 0x01020002;
    let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", if float { -2 } else { -1 }, if float { -2 } else { 0 });
    if !float { vm.set(p, "weight", 1f32.to_bits() as u64) }
    add_view(vm, col, box_, -1, p)?;
    vm.set(a, "content", box_ as u64);
    if float { let p = window_params(vm, -2, -2); vw(vm, root).lp = p }
    if let Some(w) = window_of(vm, a) { w.root = root }
    attach(vm, root, true)?;
    relayout(vm);
    Ok(root)
}
pub fn window_params(vm: &mut Vm, w: i32, h: i32) -> Ref { let p = vm.new("android/view/WindowManager$LayoutParams", Data::None); vm.set(p, "width", w as u32 as u64); vm.set(p, "height", h as u32 as u64); vm.set(p, "alpha", 1f32.to_bits() as u64); p }
fn set_content(vm: &mut Vm, a: Ref, args: &[u64], m: &Method, clear: bool) -> Done {
    decor(vm, a)?;
    let c = r(vm.get(a, "content"));
    if clear { for k in vw(vm, c).kids.clone() { remove_view(vm, k)? } }
    if m.p(0) == "I" { inflate::layout(vm, a, args[0] as u32, c, true)?; } else { let p = if m.argc() > 1 { r(args[1]) } else { new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -1) }; add_view(vm, c, r(args[0]), -1, p)? }
    if vm.overrides(a, "onContentChanged()V").is_some() { vm.call(a, "onContentChanged()V", &[])?; }
    Ok(())
}

// ---- activities --------------------------------------------------------------------------------

pub fn context(vm: &Vm) -> Ref { vm.ui.stack.last().copied().unwrap_or(vm.ui.app) }
fn intent_class(vm: &mut Vm, x: Ref, n: &str) { let c = vm.new("android/content/ComponentName", Data::None); let (p, n) = (vm.ui.package.clone(), vm.str(n)); let p = vm.str(&p); vm.set(c, "pkg", p as u64); vm.set(c, "cls", n as u64); vm.set(x, "comp", c as u64) }
fn component(vm: &mut Vm, x: Ref) -> Ref { let n = vm.class_name(x); let t = vm.new("android/content/Intent", Data::None); intent_class(vm, t, &n); r(vm.get(t, "comp")) }
/// Which activity an intent opens, or nothing.
pub fn resolve(vm: &Vm, x: Ref) -> String {
    let t = content::target(vm, x);
    let all = vm.ui.activities();
    if !t.is_empty() { return all.iter().find(|a| a.name == t).map_or(String::new(), |a| a.name.clone()) }
    let Some(act) = vm.opt(r(vm.get(x, "act"))) else { return String::new() };
    if act == "android.intent.action.MAIN" { return if vm.opt(r(vm.get(x, "pkg"))).is_some_and(|p| p == vm.ui.package) { launcher(vm) } else { String::new() } }
    if act.starts_with("android.intent.action.") && vm.opt(r(vm.get(x, "pkg"))).is_none() { return String::new() }
    all.iter().find(|a| a.actions.contains(&act)).map_or(String::new(), |a| a.name.clone())
}
pub fn start_activity(vm: &mut Vm, from: Ref, x: Ref, code: i32) -> Done {
    if x == 0 { return Err(vm.npe("intent")) }
    let from = base_activity(vm, from);
    if resolve(vm, x).is_empty() {
        let act = vm.opt(r(vm.get(x, "act"))).unwrap_or_default();
        let t = content::target(vm, x);
        if !t.is_empty() { let m = format!("Unable to find explicit activity class {{{}/{t}}}; have you declared this activity in your AndroidManifest.xml?", vm.ui.package); return Err(vm.throw("android/content/ActivityNotFoundException", &m)) }
        let d = r(vm.get(x, "data"));
        let d = if d == 0 { String::new() } else { vm.opt(r(vm.get(d, "s"))).unwrap_or_default() };
        if act == "android.intent.action.MAIN" { return Ok(()) } // The home screen: there is none.
        if d.starts_with("http") { open_link(vm, &d) } else {
            let inner = r(vm.get(x, "clip"));
            let ex = if act.ends_with("CHOOSER") && inner != 0 && vm.is(inner, "android/content/Intent") { inner } else { x };
            let b = r(vm.get(ex, "ex"));
            let mut said = String::new();
            // What an app shares goes to the clipboard: from there it can be pasted anywhere.
            if b != 0 { let m = content::inner(vm, b); let k = vm.str("android.intent.extra.TEXT"); if let Some(s) = util::map_get(vm, m, k)? { said = seq(vm, s)? } }
            if !said.is_empty() { vm.ui.clip = Some(said); let s = tr(&vm.ui.lang, "Copied: paste it where you want to share it"); toast(vm, s, true) }
            else { let s = tr(&vm.ui.lang, "No app here can do this"); toast(vm, s, false) }
        }
        if code >= 0 && from != 0 { later(vm, Job::Result, [from as u64, code as u64, 0, 0], 0); }
        return Ok(());
    }
    later(vm, Job::Launch, [x as u64, from as u64, code as u32 as u64, 0], 0);
    Ok(())
}
/// The activity a context belongs to, through any wrappers.
pub fn base_activity(vm: &mut Vm, mut c: Ref) -> Ref { for _ in 0..16 { if c == 0 || vm.is(c, "android/app/Activity") { return c } if vm.slot(c, "base") == usize::MAX { return 0 } c = r(vm.get(c, "base")) } 0 }

/// Move an activity to a stage of its life: 1 created, 2 started, 3 resumed.
fn go(vm: &mut Vm, a: Ref, sig: &str, ev: &str, to: u64) -> Done {
    let down = matches!(ev, "ON_PAUSE" | "ON_STOP" | "ON_DESTROY");
    if down { life(vm, a, ev)?; fragment::stage(vm, a, to)? }
    vm.set(a, "state", to);
    vm.call(a, sig, if sig.starts_with("onCreate") { &[0] } else { &[] })?;
    if !down { life(vm, a, ev)?; fragment::stage(vm, a, to)? }
    let cbs = r(vm.get(vm.ui.app, "cbs"));
    if cbs != 0 { let n = match ev { "ON_CREATE" => "onActivityCreated(Landroid/app/Activity;Landroid/os/Bundle;)V", "ON_START" => "onActivityStarted(Landroid/app/Activity;)V", "ON_RESUME" => "onActivityResumed(Landroid/app/Activity;)V", "ON_PAUSE" => "onActivityPaused(Landroid/app/Activity;)V", "ON_STOP" => "onActivityStopped(Landroid/app/Activity;)V", _ => "onActivityDestroyed(Landroid/app/Activity;)V" }; for c in vm.items(cbs)? { let b = [a as u64, 0]; vm.call(c, n, if ev == "ON_CREATE" { &b } else { &b[..1] })?; } }
    Ok(())
}
fn state(vm: &Vm, a: Ref) -> u64 { vm.get(a, "state") }
/// Tell the androidx lifecycle of an activity or fragment, if anyone has asked for it.
pub fn life(vm: &mut Vm, o: Ref, ev: &str) -> Done {
    let l = r(vm.get(o, "life"));
    if l == 0 { return Ok(()) }
    let e = vm.get_static("Landroidx/lifecycle/Lifecycle$Event;", ev)?;
    vm.call(l, "handleLifecycleEvent(Landroidx/lifecycle/Lifecycle$Event;)V", &[e])?;
    Ok(())
}
/// The lifecycle of an activity or fragment: the app's own copy of androidx does the work.
pub fn lifecycle(vm: &mut Vm, o: Ref, state: u64) -> Result<Ref, Stop> {
    let l = r(vm.get(o, "life"));
    if l != 0 { return Ok(l) }
    const C: &str = "Landroidx/lifecycle/LifecycleRegistry;";
    if !vm.known(C) { return Ok(0) }
    let c = vm.class(C);
    let l = vm.construct(c, "<init>(Landroidx/lifecycle/LifecycleOwner;)V", &[o as u64])?;
    vm.set(o, "life", l as u64);
    for (n, e) in ["ON_CREATE", "ON_START", "ON_RESUME"].iter().enumerate() { if state > n as u64 && state < 4 { life(vm, o, e)? } }
    Ok(l)
}
pub fn view_models(vm: &mut Vm, o: Ref) -> Result<Ref, Stop> { let v = r(vm.get(o, "models")); if v != 0 { return Ok(v) } let c = vm.class("Landroidx/lifecycle/ViewModelStore;"); let v = vm.construct(c, "<init>()V", &[])?; vm.set(o, "models", v as u64); Ok(v) }
pub fn model_factory(vm: &mut Vm) -> Result<Ref, Stop> { const C: &str = "Landroidx/lifecycle/ViewModelProvider$AndroidViewModelFactory;"; if !vm.known(C) { return Ok(0) } if let Some(f) = vm.globals.get("factory") { return Ok(*f) } let c = vm.class(C); let f = vm.construct(c, "<init>(Landroid/app/Application;)V", &[vm.ui.app as u64])?; vm.globals.insert("factory".into(), f); Ok(f) }

fn launch_mode(vm: &Vm, n: &str) -> u32 { vm.ui.application().and_then(|a| a.kids.iter().find(|k| &*k.name == "activity" && k.attr("name").and_then(|x| vm.ui.attr_text(x)).is_some_and(|x| vm.ui.full_name(&x) == n))).and_then(|k| k.attr("launchMode")).map_or(0, |a| a.val.data) }
fn launch(vm: &mut Vm, x: Ref, from: Ref, code: i32) -> Done {
    let n = resolve(vm, x);
    let Some(info) = vm.ui.activities().into_iter().find(|a| a.name == n) else { return Ok(()) };
    let flags = vm.get(x, "flags") as u32;
    let mode = launch_mode(vm, &info.target);
    let class = |vm: &Vm, a: Ref| vm.class_name(a);
    let at = vm.ui.stack.iter().rposition(|a| class(vm, *a) == info.target && vm.get(*a, "ending") == 0);
    if flags & 0x8000 != 0 { for a in vm.ui.stack.clone() { vm.set(a, "ending", 1); if Some(a) != vm.ui.stack.last().copied() || true { later(vm, Job::Finish, [a as u64, 0, 0, 0], 0); } } }
    else if let Some(i) = at {
        let top = i + 1 == vm.ui.stack.len();
        if (top && (mode == 1 || flags & 0x2000_0000 != 0)) || mode >= 2 || (flags & 0x0400_0000 != 0) || (flags & 0x0002_0000 != 0) {
            let a = vm.ui.stack[i];
            if flags & 0x0002_0000 == 0 || mode >= 2 { for b in vm.ui.stack[i + 1..].to_vec().into_iter().rev() { vm.set(b, "ending", 1); finished(vm, b)? } }
            if flags & 0x0400_0000 != 0 && flags & 0x2000_0000 == 0 && mode == 0 { vm.set(a, "ending", 1); finished_quiet(vm, a)? } else {
                if state(vm, a) == 3 { go(vm, a, "onPause()V", "ON_PAUSE", 2)? }
                vm.call(a, "onNewIntent(Landroid/content/Intent;)V", &[x as u64])?;
                return go(vm, a, "onResume()V", "ON_RESUME", 3);
            }
        }
    }
    let old = vm.ui.stack.last().copied().unwrap_or(0);
    if old != 0 && state(vm, old) == 3 { go(vm, old, "onPause()V", "ON_PAUSE", 2)? }
    let a = create(vm, &info, x, from, code)?;
    if old != 0 && state(vm, old) == 2 && vm.get(a, "float") == 0 { go(vm, old, "onStop()V", "ON_STOP", 1)? }
    Ok(())
}
fn create(vm: &mut Vm, info: &ActivityInfo, x: Ref, from: Ref, code: i32) -> Result<Ref, Stop> {
    let d = format!("L{};", info.target.replace('.', "/"));
    if !vm.known(&d) { return Err(vm.throw("java/lang/ClassNotFoundException", &info.target)) }
    let c = vm.class(&d);
    let theme = if info.theme != 0 { info.theme } else { vm.ui.application().and_then(|a| a.attr("theme")).map_or(0, |t| t.val.data) };
    vm.ui.use_theme(theme, false);
    turn(vm, info.wide);
    // An intent of its own: what the caller does with the old one no longer matters here.
    let a = vm.construct(c, "<init>()V", &[])?;
    let title = info.label.clone().unwrap_or_else(|| vm.ui.label());
    let t = vm.str(&title);
    let wide = match info.wide { None => 0, Some(true) => 1, _ => 2 };
    let base = vm.ui.app;
    for (n, v) in [("intent", x as u64), ("caller", from as u64), ("code", code as u32 as u64), ("theme", theme as u64), ("title", t as u64), ("wide", wide), ("base", base as u64)] { vm.set(a, n, v) }
    let float = vm.ui.themed("windowIsFloating").is_some_and(|v| v.data != 0);
    let glass = vm.ui.themed("windowIsTranslucent").is_some_and(|v| v.data != 0);
    vm.set(a, "float", float as u64);
    vm.ui.stack.push(a);
    vm.ui.title = title;
    open_window(vm, a, 0, !float && !glass, float, float)?;
    vm.call(a, "attachBaseContext(Landroid/content/Context;)V", &[base as u64])?;
    go(vm, a, "onCreate(Landroid/os/Bundle;)V", "ON_CREATE", 1)?;
    if vm.get(a, "ending") != 0 { return Ok(a) }
    decor(vm, a)?;
    go(vm, a, "onStart()V", "ON_START", 2)?;
    vm.call(a, "onPostCreate(Landroid/os/Bundle;)V", &[0])?;
    go(vm, a, "onResume()V", "ON_RESUME", 3)?;
    vm.call(a, "onPostResume()V", &[])?;
    if vm.overrides(a, "onAttachedToWindow()V").is_some() { vm.call(a, "onAttachedToWindow()V", &[])?; }
    refresh_menu(vm, a)?;
    Ok(a)
}
/// Make the screen wide or tall. The host changes its window to match.
fn turn(vm: &mut Vm, wide: Option<bool>) { vm.ui.wide = wide; if vm.ui.tv { return } let (w, h) = (vm.ui.w, vm.ui.h); let want = wide.unwrap_or(vm.ui.lying); if want != (w > h) { (vm.ui.w, vm.ui.h) = (h, w); relayout(vm) } }
/// The host's window has another size now.
pub fn resized(vm: &mut Vm, w: i32, h: i32) { if vm.ui.wide.is_none() { vm.ui.lying = w > h } if (vm.ui.w, vm.ui.h) != (w, h) { (vm.ui.w, vm.ui.h) = (w, h); relayout(vm) } }
/// The app went out of sight, or came back.
pub fn visible(vm: &mut Vm, yes: bool) { let Some(a) = vm.ui.stack.last().copied() else { return }; let r = (|| -> Done { if yes && state(vm, a) == 1 { go(vm, a, "onStart()V", "ON_START", 2)?; go(vm, a, "onResume()V", "ON_RESUME", 3)? } else if !yes && state(vm, a) == 3 { go(vm, a, "onPause()V", "ON_PAUSE", 2)?; go(vm, a, "onStop()V", "ON_STOP", 1)? } Ok(()) })(); done(vm, r) }
/// The person closes the app's window.
pub fn close(vm: &mut Vm) { visible(vm, false); for a in vm.ui.stack.clone().into_iter().rev() { let r = go(vm, a, "onDestroy()V", "ON_DESTROY", 4); done(vm, r) } vm.ui.quit = true }

pub fn finish(vm: &mut Vm, a: Ref) { if vm.get(a, "ending") == 0 && state(vm, a) < 4 { vm.set(a, "ending", 1); later(vm, Job::Finish, [a as u64, 0, 0, 0], 0); } }
fn finished_quiet(vm: &mut Vm, a: Ref) -> Done {
    if state(vm, a) == 3 { go(vm, a, "onPause()V", "ON_PAUSE", 2)? }
    if state(vm, a) == 2 { go(vm, a, "onStop()V", "ON_STOP", 1)? }
    vm.ui.stack.retain(|x| *x != a);
    if state(vm, a) < 4 { go(vm, a, "onDestroy()V", "ON_DESTROY", 4)? }
    let models = r(vm.get(a, "models"));
    if models != 0 && vm.get(a, "again") == 0 { vm.call(models, "clear()V", &[])?; }
    let roots: Vec<Ref> = vm.ui.windows.iter().filter(|w| w.owner == a || (w.owner != 0 && vm.slot(w.owner, "ctx") != usize::MAX && vm.get(w.owner, "ctx") as Ref == a)).map(|w| w.root).collect();
    for w in roots { if w == 0 { vm.ui.windows.retain(|k| k.root != 0 || k.owner != a) } else { close_window(vm, w)? } }
    vm.ui.touch = Default::default();
    vm.ui.focus = 0;
    Ok(())
}
fn finished(vm: &mut Vm, a: Ref) -> Done {
    if state(vm, a) >= 4 || !vm.ui.stack.contains(&a) { return Ok(()) }
    let top = vm.ui.stack.last() == Some(&a);
    if top && state(vm, a) == 3 { go(vm, a, "onPause()V", "ON_PAUSE", 2)? }
    let (from, code) = (r(vm.get(a, "caller")), vm.get(a, "code") as i32);
    if code >= 0 && from != 0 && state(vm, from) < 4 { let (c, d) = (vm.get(a, "result"), r(vm.get(a, "data"))); give_result(vm, from, code, c as i32, d)? }
    vm.ui.stack.retain(|x| *x != a);
    if top {
        if let Some(b) = vm.ui.stack.last().copied() {
            if vm.get(b, "ending") == 0 {
                let w = match vm.get(b, "wide") { 1 => Some(true), 2 => Some(false), _ => None };
                turn(vm, w);
                vm.ui.title = vm.opt(r(vm.get(b, "title"))).unwrap_or_default();
                if let Some(i) = vm.ui.windows.iter().position(|w| w.owner == b) { wear(vm, i) }
                if state(vm, b) == 1 { vm.call(b, "onRestart()V", &[])?; go(vm, b, "onStart()V", "ON_START", 2)? }
                if state(vm, b) == 2 { go(vm, b, "onResume()V", "ON_RESUME", 3)? }
            }
        }
    }
    finished_quiet(vm, a)?;
    // Keep the remote's place on the screen below.
    if (vm.ui.tv || vm.ui.keys) && vm.ui.focus == 0 { if let Some(w) = vm.ui.windows.last_mut() { w.fresh = true } }
    Ok(())
}
fn recreate(vm: &mut Vm, a: Ref) -> Done {
    if state(vm, a) >= 4 { return Ok(()) }
    let Some(at) = vm.ui.stack.iter().position(|x| *x == a) else { return Ok(()) };
    let n = vm.class_name(a);
    let Some(info) = vm.ui.activities().into_iter().find(|i| i.target == n) else { return Ok(()) };
    let (x, from, code, models) = (r(vm.get(a, "intent")), r(vm.get(a, "caller")), vm.get(a, "code") as i32, vm.get(a, "models"));
    vm.set(a, "again", 1);
    finished_quiet(vm, a)?;
    let b = create(vm, &info, x, from, code)?;
    vm.set(b, "models", models);
    let _ = at;
    Ok(())
}
/// Hand an activity the answer of one it started. Numbers above 0xffff belong to launchers.
fn give_result(vm: &mut Vm, a: Ref, code: i32, res: i32, data: Ref) -> Done {
    if code >= 0x10000 {
        let l = r(vm.get(a, "asks"));
        let Some(q) = (l != 0).then(|| util::list(vm, l as u64).get((code - 0x10000) as usize).copied()).flatten() else { return Ok(()) };
        let (con, cb) = (r(vm.get(q, "con")), r(vm.get(q, "cb")));
        // A fragment that used startActivityForResult.
        if con == 0 { let n = vm.get(q, "code"); vm.call(cb, "onActivityResult(IILandroid/content/Intent;)V", &[n, res as u32 as u64, data as u64])?; return Ok(()) }
        let v = vm.call(con, "parseResult(ILandroid/content/Intent;)Ljava/lang/Object;", &[res as u32 as u64, data as u64])?;
        vm.call(cb, "onActivityResult(Ljava/lang/Object;)V", &[v])?;
        return Ok(());
    }
    vm.call(a, "onActivityResult(IILandroid/content/Intent;)V", &[code as u64, res as u32 as u64, data as u64])?;
    Ok(())
}
/// What Back does when the app leaves it to Android.
fn default_back(vm: &mut Vm, a: Ref) -> Done { if fragment::pop(vm, a)? { return Ok(()) } finish(vm, a); Ok(()) }
fn dispatcher(vm: &mut Vm, a: Ref) -> Result<Ref, Stop> {
    let d = r(vm.get(a, "back"));
    if d != 0 { return Ok(d) }
    const C: &str = "Landroidx/activity/OnBackPressedDispatcher;";
    if !vm.known(C) { return Ok(0) }
    let j = job(vm, Job::Back, [a as u64, 0, 0, 0]);
    let c = vm.class(C);
    let d = vm.construct(c, "<init>(Ljava/lang/Runnable;)V", &[j as u64])?;
    vm.set(a, "back", d as u64);
    Ok(d)
}
fn go_up(vm: &mut Vm, a: Ref) -> Done {
    let it = vm.new("azz/MenuItem", Data::None);
    vm.set(it, "id", 0x0102002c);
    if vm.call(a, "onOptionsItemSelected(Landroid/view/MenuItem;)Z", &[it as u64])? != 0 { return Ok(()) }
    if fragment::menu_click(vm, a, it)? { return Ok(()) }
    if vm.call(a, "onSupportNavigateUp()Z", &[])? != 0 { return Ok(()) }
    // The parent named in the manifest: leaving this activity usually shows it.
    Ok(())
}
/// Ask the app for its menu again and show it.
pub fn refresh_menu(vm: &mut Vm, a: Ref) -> Done {
    let bar = r(vm.get(a, "bar"));
    if bar == 0 { return Ok(()) }
    let m = dialog::new_menu(vm);
    vm.set(a, "menu", m as u64);
    let mut show = vm.call(a, "onCreateOptionsMenu(Landroid/view/Menu;)Z", &[m as u64])? != 0;
    show |= fragment::menus(vm, a, m)?;
    let ps = r(vm.get(a, "menus"));
    if ps != 0 { let i = menu_inflater(vm, a); for p in vm.items(ps)? { vm.call(p, "onCreateMenu(Landroid/view/Menu;Landroid/view/MenuInflater;)V", &[m as u64, i as u64])?; show = true } }
    if show { vm.call(a, "onPrepareOptionsMenu(Landroid/view/Menu;)Z", &[m as u64])?; } else { util::list(vm, vm.get(m, "items")).clear() }
    vm.set(m, "bar", bar as u64);
    vm.set(m, "owner", a as u64);
    show_menu(vm, bar, m, a)
}
/// The theme that the bar showing a menu has: its own, or the one a theme names for action bars.
pub fn bar_overlay(vm: &mut Vm, menu: Ref) -> u32 {
    let mut bar = r(vm.get(menu, "bar"));
    if bar == 0 { let a = context(vm); if vm.is(a, "android/app/Activity") { bar = r(vm.get(a, "bar")) } }
    if bar == 0 { return 0 }
    let over = material::overlay(vm, bar);
    if over != 0 { return over }
    let id = vm.ui.attr_id("actionBarTheme");
    if id != 0 { if let Some(v) = vm.ui.theme.get(&id).copied() { return vm.ui.style_id(v) } }
    0
}
pub fn menu_inflater(vm: &mut Vm, a: Ref) -> Ref { let i = vm.new("android/view/MenuInflater", Data::None); vm.set(i, "ctx", a as u64); i }
/// Set the theme of a context. For an activity it also changes its window.
pub fn use_theme(vm: &mut Vm, c: Ref, id: u32) {
    vm.ui.use_theme(id, false);
    if !vm.is(c, "android/app/Activity") { return }
    vm.set(c, "theme", id as u64);
    let (t, d, a) = (vm.ui.theme.clone(), vm.ui.dark, vm.ui.accent);
    if let Some(w) = window_of(vm, c) { (w.theme, w.dark, w.accent) = (t, d, a) }
}
fn bar_object(vm: &mut Vm, a: Ref) -> R { if vm.get(a, "bar") == 0 { decor(vm, a)?; } if vm.get(a, "bar") == 0 { return NOTHING } let b = r(vm.get(a, "barobj")); if b != 0 { return o(b) } let b = vm.new("azz/ActionBar", Data::None); vm.set(b, "a", a as u64); vm.set(a, "barobj", b as u64); o(b) }
pub fn title(vm: &mut Vm, a: Ref, s: Ref) -> Done { vm.set(a, "title", s as u64); if vm.ui.stack.last() == Some(&a) { vm.ui.title = seq(vm, s)? } let bar = r(vm.get(a, "bar")); if bar != 0 && vm.get(a, "notitle") == 0 { set_title(vm, bar, s, false)? } Ok(()) }
fn text_of_arg(vm: &mut Vm, x: u64, m: &Method, k: usize) -> Ref { if m.p(k) == "I" { let s = vm.ui.res_text(x as u32).unwrap_or_default(); vm.str(&s) } else { r(x) } }

const ACTIVITY: &[M] = &[
    ("<init>", |_, _, _| NOTHING), ("onCreate", |_, _, _| NOTHING), ("onStart", |_, _, _| NOTHING), ("onRestart", |_, _, _| NOTHING), ("onResume", |_, _, _| NOTHING), ("onPause", |_, _, _| NOTHING), ("onStop", |_, _, _| NOTHING), ("onDestroy", |_, _, _| NOTHING), ("onPostCreate", |_, _, _| NOTHING), ("onPostResume", |_, _, _| NOTHING), ("onNewIntent", |vm, a, _| { vm.set(r(a[0]), "intent", a[1]); NOTHING }), ("onSaveInstanceState", |_, _, _| NOTHING), ("onRestoreInstanceState", |_, _, _| NOTHING), ("onConfigurationChanged", |_, _, _| NOTHING), ("onLowMemory", |_, _, _| NOTHING), ("onTrimMemory", |_, _, _| NOTHING), ("onUserInteraction", |_, _, _| NOTHING), ("onUserLeaveHint", |_, _, _| NOTHING), ("onWindowFocusChanged", |_, _, _| NOTHING), ("onAttachedToWindow", |_, _, _| NOTHING), ("onDetachedFromWindow", |_, _, _| NOTHING), ("onContentChanged", |_, _, _| NOTHING), ("onActivityResult", |_, _, _| NOTHING), ("onRequestPermissionsResult", |_, _, _| NOTHING), ("onAttachFragment", |_, _, _| NOTHING), ("onResumeFragments", |_, _, _| NOTHING),
    ("setContentView", |vm, a, m| { set_content(vm, r(a[0]), &a[1..], m, true)?; NOTHING }), ("addContentView", |vm, a, m| { set_content(vm, r(a[0]), &a[1..], m, false)?; NOTHING }), ("findViewById", |vm, a, _| { let d = r(vm.get(r(a[0]), "root")); if d == 0 { return NOTHING } o(find(vm, d, a[1] as i32)) }), ("requireViewById", |vm, a, _| { let d = decor(vm, r(a[0]))?; o(find(vm, d, a[1] as i32)) }), ("getWindow", |vm, a, _| o(window_object(vm, r(a[0])))), ("getWindowManager", |vm, a, _| { let w = vm.new("azz/WindowManager", Data::None); vm.set(w, "ctx", a[0]); o(w) }), ("getLayoutInflater", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); vm.set(l, "ctx", a[0]); o(l) }), ("getMenuInflater", |vm, a, _| o(menu_inflater(vm, r(a[0])))), ("requestWindowFeature", |vm, a, _| { if a[1] == 1 { vm.set(r(a[0]), "nobar", 1) } z(true) }), ("supportRequestWindowFeature", |vm, a, _| { if a[1] == 1 { vm.set(r(a[0]), "nobar", 1) } z(true) }), ("getCurrentFocus", |vm, a, _| { let f = vm.ui.focus; let d = r(vm.get(r(a[0]), "root")); o(if f != 0 && inside(vm, f, d) { f } else { 0 }) }),
    ("getIntent", |vm, a, _| Ok(vm.get(r(a[0]), "intent"))), ("setIntent", |vm, a, _| { vm.set(r(a[0]), "intent", a[1]); NOTHING }), ("getApplication", |vm, _, _| o(vm.ui.app)), ("getTitle", |vm, a, _| Ok(vm.get(r(a[0]), "title"))), ("setTitle", |vm, a, m| { let s = text_of_arg(vm, a[1], m, 0); title(vm, r(a[0]), s)?; NOTHING }), ("setTitleColor", |_, _, _| NOTHING), ("getLocalClassName", |vm, a, _| { let n = vm.class_name(r(a[0])); let p = format!("{}.", vm.ui.package); o(vm.str(n.strip_prefix(&p).unwrap_or(&n))) }), ("getComponentName", |vm, a, _| o(component(vm, r(a[0])))), ("getCallingActivity", |vm, a, _| { let c = r(vm.get(r(a[0]), "caller")); if c == 0 || (vm.get(r(a[0]), "code") as i32) < 0 { return NOTHING } o(component(vm, c)) }), ("getCallingPackage", |_, _, _| NOTHING), ("getReferrer", |_, _, _| NOTHING), ("getParent", |_, _, _| NOTHING), ("getTaskId", |_, _, _| i(1)), ("isTaskRoot", |vm, a, _| z(vm.ui.stack.first() == Some(&r(a[0])))), ("isChild", |_, _, _| z(false)),
    ("finish", |vm, a, _| { finish(vm, r(a[0])); NOTHING }), ("finishAfterTransition", |vm, a, _| { finish(vm, r(a[0])); NOTHING }), ("supportFinishAfterTransition", |vm, a, _| { finish(vm, r(a[0])); NOTHING }), ("finishAffinity", |vm, _, _| { for x in vm.ui.stack.clone().into_iter().rev() { finish(vm, x) } NOTHING }), ("finishAndRemoveTask", |vm, _, _| { for x in vm.ui.stack.clone().into_iter().rev() { finish(vm, x) } NOTHING }), ("moveTaskToBack", |_, _, _| z(true)), ("isFinishing", |vm, a, _| z(vm.get(r(a[0]), "ending") != 0)), ("isDestroyed", |vm, a, _| z(state(vm, r(a[0])) >= 4)), ("isChangingConfigurations", |vm, a, _| z(vm.get(r(a[0]), "again") != 0)), ("recreate", |vm, a, _| { later(vm, Job::Recreate, [a[0], 0, 0, 0], 0); NOTHING }), ("hasWindowFocus", |vm, a, _| z(vm.ui.windows.last().is_some_and(|w| w.owner == r(a[0])))),
    ("setResult", |vm, a, m| { vm.set(r(a[0]), "result", a[1]); vm.set(r(a[0]), "data", if m.argc() > 1 { a[2] } else { 0 }); NOTHING }), ("startActivityForResult", |vm, a, _| { start_activity(vm, r(a[0]), r(a[1]), a[2] as i32)?; NOTHING }), ("startActivityIfNeeded", |vm, a, _| { start_activity(vm, r(a[0]), r(a[1]), a[2] as i32)?; z(true) }), ("startActivityFromFragment", |vm, a, _| { start_activity(vm, r(a[0]), r(a[2]), a[3] as i32)?; NOTHING }), ("requestPermissions", |vm, a, _| { later(vm, Job::Granted, [a[0], a[1], a[2], 0], 0); NOTHING }), ("shouldShowRequestPermissionRationale", |_, _, _| z(false)), ("overridePendingTransition", |_, _, _| NOTHING), ("overrideActivityTransition", |_, _, _| NOTHING), ("setRequestedOrientation", |vm, a, _| { let w = match a[1] as i32 { 0 | 6 | 8 | 11 => Some(true), 1 | 7 | 9 | 12 => Some(false), _ => None }; vm.set(r(a[0]), "wide", match w { None => 0, Some(true) => 1, _ => 2 }); if vm.ui.stack.last() == Some(&r(a[0])) { turn(vm, w) } NOTHING }), ("getRequestedOrientation", |vm, a, _| i(match vm.get(r(a[0]), "wide") { 1 => 0, 2 => 1, _ => -1 })),
    ("runOnUiThread", |vm, a, _| { if on_main(vm) { vm.call(r(a[1]), RUN, &[])?; } else { post(vm, 0, 0, r(a[1]), 0) } NOTHING }), ("getPreferences", |vm, a, _| { let n = vm.class_name(r(a[0])); let p = format!("{}.", vm.ui.package); let n = n.strip_prefix(&p).unwrap_or(&n).to_string(); o(content::prefs(vm, &n)) }), ("setVolumeControlStream", |_, _, _| NOTHING), ("setFinishOnTouchOutside", |vm, a, _| { let y = a[1] != 0; if let Some(w) = window_of(vm, r(a[0])) { w.cancel = y } NOTHING }), ("setTurnScreenOn", |_, _, _| NOTHING), ("setShowWhenLocked", |_, _, _| NOTHING), ("reportFullyDrawn", |_, _, _| NOTHING), ("isInMultiWindowMode", |_, _, _| z(false)), ("isInPictureInPictureMode", |_, _, _| z(false)), ("enterPictureInPictureMode", |_, _, _| z(false)), ("setImmersive", |_, _, _| NOTHING), ("startLockTask", |_, _, _| NOTHING), ("stopLockTask", |_, _, _| NOTHING), ("setTaskDescription", |_, _, _| NOTHING), ("postponeEnterTransition", |_, _, _| NOTHING), ("supportPostponeEnterTransition", |_, _, _| NOTHING), ("supportStartPostponedEnterTransition", |_, _, _| NOTHING), ("closeOptionsMenu", |_, _, _| NOTHING), ("openOptionsMenu", |_, _, _| NOTHING),
    ("onBackPressed", |vm, a, _| { let d = r(vm.get(r(a[0]), "back")); if d != 0 { vm.call(d, "onBackPressed()V", &[])?; } else { default_back(vm, r(a[0]))? } NOTHING }), ("getOnBackPressedDispatcher", |vm, a, _| o(dispatcher(vm, r(a[0]))?)), ("onKeyDown", |_, a, _| z(a[1] == touch::BACK as u64)), ("onKeyLongPress", |_, _, _| z(false)), ("onKeyMultiple", |_, _, _| z(false)), ("onKeyUp", |vm, a, _| { if a[1] == touch::BACK as u64 && vm.get(r(a[0]), "float") == 0 || a[1] == touch::BACK as u64 { vm.call(r(a[0]), "onBackPressed()V", &[])?; return z(true) } z(false) }), ("dispatchKeyEvent", |vm, a, _| { let root = r(vm.get(r(a[0]), "root")); z(touch::window_key(vm, root, r(a[0]), r(a[1]))?) }), ("dispatchTouchEvent", |vm, a, _| { let root = r(vm.get(r(a[0]), "root")); if root != 0 && touch::dispatch(vm, root, r(a[1]), false)? { return z(true) } vm.call(r(a[0]), "onTouchEvent(Landroid/view/MotionEvent;)Z", &[a[1]]) }), ("onTouchEvent", |_, _, _| z(false)), ("onGenericMotionEvent", |_, _, _| z(false)), ("dispatchGenericMotionEvent", |_, _, _| z(false)),
    ("onCreateOptionsMenu", |_, _, _| z(true)), ("onPrepareOptionsMenu", |_, _, _| z(true)), ("onOptionsItemSelected", |_, _, _| z(false)), ("onOptionsMenuClosed", |_, _, _| NOTHING), ("onMenuItemSelected", |_, _, _| z(false)), ("onMenuOpened", |_, _, _| z(true)), ("invalidateOptionsMenu", |vm, a, _| { refresh_menu(vm, r(a[0]))?; NOTHING }), ("supportInvalidateOptionsMenu", |vm, a, _| { refresh_menu(vm, r(a[0]))?; NOTHING }), ("invalidateMenu", |vm, a, _| { refresh_menu(vm, r(a[0]))?; NOTHING }), ("onSupportNavigateUp", |vm, a, _| { finish(vm, r(a[0])); z(true) }), ("onNavigateUp", |vm, a, _| { finish(vm, r(a[0])); z(true) }), ("registerForContextMenu", |vm, a, _| { let v = r(a[1]); on(vm, v, "context", r(a[0])); vw(vm, v).long = true; NOTHING }), ("unregisterForContextMenu", |vm, a, _| { on(vm, r(a[1]), "context", 0); NOTHING }), ("openContextMenu", |vm, a, _| { dialog::context_menu(vm, r(a[1]))?; NOTHING }), ("onCreateContextMenu", |_, _, _| NOTHING), ("onContextItemSelected", |_, _, _| z(false)), ("onContextMenuClosed", |_, _, _| NOTHING), ("startActionMode", |_, _, _| NOTHING), ("startSupportActionMode", |_, _, _| NOTHING),
    ("getActionBar", |vm, a, _| bar_object(vm, r(a[0]))), ("getSupportActionBar", |vm, a, _| bar_object(vm, r(a[0]))), ("setSupportActionBar", |vm, a, _| { set_bar(vm, r(a[0]), r(a[1]))?; NOTHING }), ("setActionBar", |vm, a, _| { set_bar(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getDelegate", |vm, a, _| { let d = vm.new("androidx/appcompat/app/AppCompatDelegate", Data::None); vm.set(d, "a", a[0]); o(d) }), ("setSupportProgressBarIndeterminateVisibility", |_, _, _| NOTHING), ("onTitleChanged", |_, _, _| NOTHING),
    ("getSupportFragmentManager", |vm, a, _| o(fragment::manager(vm, r(a[0])))), ("getFragmentManager", |vm, a, _| o(fragment::manager(vm, r(a[0])))), ("getLifecycle", |vm, a, _| { let s = state(vm, r(a[0])); o(lifecycle(vm, r(a[0]), s)?) }), ("getViewModelStore", |vm, a, _| o(view_models(vm, r(a[0]))?)), ("getDefaultViewModelProviderFactory", |vm, _, _| o(model_factory(vm)?)), ("getSavedStateRegistry", |_, _, _| NOTHING), ("getLastNonConfigurationInstance", |_, _, _| NOTHING), ("getLastCustomNonConfigurationInstance", |_, _, _| NOTHING), ("registerForActivityResult", |vm, a, m| register_ask(vm, r(a[0]), r(a[1]), r(a[m.argc()]))), ("addMenuProvider", |vm, a, _| { let mut l = vm.get(r(a[0]), "menus"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "menus", l) } util::list(vm, l).push(r(a[1])); if state(vm, r(a[0])) == 3 { refresh_menu(vm, r(a[0]))? } NOTHING }), ("removeMenuProvider", |vm, a, _| { let l = vm.get(r(a[0]), "menus"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING }), ("addOnContextAvailableListener", |vm, a, _| { vm.call(r(a[1]), "onContextAvailable(Landroid/content/Context;)V", &[a[0]])?; NOTHING }), ("getActivityResultRegistry", |_, _, _| NOTHING),
    ("setListAdapter", |vm, a, _| { let v = list_view(vm, r(a[0]))?; vm.call(v, "setAdapter(Landroid/widget/ListAdapter;)V", &[a[1]])?; NOTHING }), ("getListView", |vm, a, _| o(list_view(vm, r(a[0]))?)), ("getListAdapter", |vm, a, _| { let v = list_view(vm, r(a[0]))?; o(list::adapter(vm, v)) }), ("onListItemClick", |_, _, _| NOTHING), ("onItemClick", |vm, a, _| { vm.call(r(a[0]), "onListItemClick(Landroid/widget/ListView;Landroid/view/View;IJ)V", &a[1..5])?; NOTHING }),
];
/// The list of a ListActivity: the app's own with Android's number, or one that fills the screen.
fn list_view(vm: &mut Vm, a: Ref) -> Result<Ref, Stop> { decor(vm, a)?; let c = r(vm.get(a, "content")); let v = find(vm, c, 0x0102000a); if v != 0 { if listener(vm, v, "item") == 0 { vm.call(v, "setOnItemClickListener(Landroid/widget/AdapterView$OnItemClickListener;)V", &[a as u64])?; } return Ok(v) } let v = vm.new("android/widget/ListView", Data::None); vw(vm, v).ctx = a; vw(vm, v).id = 0x0102000a; let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -1); add_view(vm, c, v, -1, p)?; vm.call(v, "setOnItemClickListener(Landroid/widget/AdapterView$OnItemClickListener;)V", &[a as u64])?; Ok(v) }
fn set_bar(vm: &mut Vm, a: Ref, b: Ref) -> Done { vm.set(a, "bar", b as u64); vm.set(a, "barobj", 0); if b == 0 { return Ok(()) } let has = vm.call(b, "getTitle()Ljava/lang/CharSequence;", &[])?; if seq(vm, r(has))?.is_empty() { let t = r(vm.get(a, "title")); set_title(vm, b, t, false)? } if state(vm, a) == 3 { refresh_menu(vm, a)? } Ok(()) }
pub fn register_ask(vm: &mut Vm, a: Ref, con: Ref, cb: Ref) -> R {
    let l = r(vm.get(a, "asks"));
    let l = if l == 0 { let l = vm.list_of(vec![]); vm.set(a, "asks", l as u64); l } else { l };
    let n = util::list(vm, l as u64).len();
    let q = vm.new("azz/Ask", Data::None);
    for (k, v) in [("con", con), ("cb", cb), ("a", a), ("n", n as Ref)] { vm.set(q, k, v as u64) }
    util::list(vm, l as u64).push(q);
    o(q)
}
fn ask(vm: &mut Vm, q: Ref, input: u64) -> Done {
    let (a, con, cb) = (r(vm.get(q, "a")), r(vm.get(q, "con")), r(vm.get(q, "cb")));
    let n = vm.class_name(con);
    if n.ends_with("$RequestPermission") { let y = vm.boxed("Z", 1); let s = vm.str("onActivityResult(Ljava/lang/Object;)V"); later(vm, Job::Call, [cb as u64, s as u64, 1, y as u64], 0); return Ok(()) }
    if n.ends_with("$RequestMultiplePermissions") { let m = vm.new("java/util/LinkedHashMap", Data::None); util::map(vm, m); let y = vm.boxed("Z", 1); for p in vm.items(r(input))? { util::map_put(vm, m, p, y)?; } let s = vm.str("onActivityResult(Ljava/lang/Object;)V"); later(vm, Job::Call, [cb as u64, s as u64, 1, m as u64], 0); return Ok(()) }
    let x = r(vm.call(con, "createIntent(Landroid/content/Context;Ljava/lang/Object;)Landroid/content/Intent;", &[a as u64, input])?);
    let code = 0x10000 + vm.get(q, "n") as i32;
    start_activity(vm, a, x, code)
}

// ---- windows as objects ------------------------------------------------------------------------

pub fn window_object(vm: &mut Vm, owner: Ref) -> Ref { let w = r(vm.get(owner, "win")); if w != 0 { return w } let w = vm.new("android/view/Window", Data::None); vm.set(w, "owner", owner as u64); vm.set(owner, "win", w as u64); w }
fn window_root(vm: &mut Vm, w: u64) -> Result<Ref, Stop> { let a = r(vm.get(r(w), "owner")); if vm.is(a, "android/app/Activity") { decor(vm, a) } else { dialog::root(vm, a) } }
fn window_attrs(vm: &mut Vm, w: u64) -> Result<Ref, Stop> { let root = window_root(vm, w)?; let p = vw(vm, root).lp; if p != 0 && vm.is(p, "android/view/WindowManager$LayoutParams") { return Ok(p) } let q = r(vm.get(r(w), "attrs")); if q != 0 { return Ok(q) } let q = window_params(vm, -1, -1); vm.set(r(w), "attrs", q as u64); Ok(q) }
fn set_window_bg(vm: &mut Vm, w: u64, d: Ref) -> R { let root = window_root(vm, w)?; let glass = d != 0 && matches!(dr::dw(vm, d).kind, dr::Kind::Color(c) if c >> 24 == 0); let a = r(vm.get(r(w), "owner")); if vm.is(a, "android/app/Activity") { vw(vm, root).bg = d; if glass { if let Some(w) = window_of(vm, a) { if w.dim { return NOTHING } } } } else { dialog::background(vm, a, d)? } relayout(vm); NOTHING }
const WINDOW: &[M] = &[
    ("getDecorView", |vm, a, _| o(window_root(vm, a[0])?)), ("peekDecorView", |vm, a, _| o(window_root(vm, a[0])?)), ("findViewById", |vm, a, _| { let v = window_root(vm, a[0])?; o(find(vm, v, a[1] as i32)) }), ("setContentView", |vm, a, m| { let w = r(vm.get(r(a[0]), "owner")); let s = if m.p(0) == "I" { "setContentView(I)V" } else { "setContentView(Landroid/view/View;)V" }; vm.call(w, s, &a[1..2])?; NOTHING }), ("getAttributes", |vm, a, _| o(window_attrs(vm, a[0])?)), ("setAttributes", |vm, a, _| { let v = window_root(vm, a[0])?; let p = vw(vm, v).lp; if p != 0 && vm.is(p, "android/view/WindowManager$LayoutParams") { vw(vm, v).lp = r(a[1]) } vm.set(r(a[0]), "attrs", a[1]); relayout(vm); NOTHING }), ("setLayout", |vm, a, _| { let p = window_attrs(vm, a[0])?; vm.set(p, "width", a[1]); vm.set(p, "height", a[2]); relayout(vm); NOTHING }), ("setGravity", |vm, a, _| { let p = window_attrs(vm, a[0])?; vm.set(p, "gravity", a[1]); relayout(vm); NOTHING }),
    ("setBackgroundDrawable", |vm, a, _| set_window_bg(vm, a[0], r(a[1]))), ("setBackgroundDrawableResource", |vm, a, _| { let d = res_drawable(vm, a[1]); set_window_bg(vm, a[0], d) }), ("requestFeature", |vm, a, _| { let w = r(vm.get(r(a[0]), "owner")); if a[1] == 1 { vm.set(w, "nobar", 1) } z(true) }), ("hasFeature", |_, _, _| z(false)), ("getContext", |vm, a, _| { let w = r(vm.get(r(a[0]), "owner")); if vm.is(w, "android/app/Activity") { o(w) } else { Ok(vm.get(w, "ctx")) } }), ("getLayoutInflater", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); let c = vm.get(r(a[0]), "owner"); vm.set(l, "ctx", c); o(l) }), ("getWindowManager", |vm, _, _| o(vm.new("azz/WindowManager", Data::None))), ("getCallback", |vm, a, _| Ok(vm.get(r(a[0]), "owner"))), ("setCallback", |_, _, _| NOTHING), ("getInsetsController", |vm, _, _| o(single(vm, "android/view/WindowInsetsController"))), ("getStatusBarColor", |_, _, _| i(0)), ("setTitle", |_, _, _| NOTHING), ("isActive", |_, _, _| z(true)), ("getCurrentFocus", |vm, _, _| o(vm.ui.focus)),
];

/// Give a SurfaceView its picture and tell the app.
pub fn surface_changed(vm: &mut Vm, v: Ref) -> Done {
    let (w, h) = { let x = vw(vm, v); (x.w(), x.h()) };
    if w <= 0 || h <= 0 { return Ok(()) }
    let first = matches!(vw(vm, v).kind, Kind::Surface(None));
    let Some(mut p) = tiny_skia::Pixmap::new(w as u32, h as u32) else { return Ok(()) };
    if !base_is(vm, v, "TextureView") { p.fill(tiny_skia::Color::BLACK) }
    vw(vm, v).kind = Kind::Surface(Some(Rc::new(RefCell::new(p))));
    let b = graphics::new_bitmap(vm, w, h);
    vm.set(v, "spare", b as u64);
    if base_is(vm, v, "TextureView") { let l = listener(vm, v, "surface"); if l != 0 { let t = vm.new("android/graphics/SurfaceTexture", Data::None); vm.call(l, if first { "onSurfaceTextureAvailable(Landroid/graphics/SurfaceTexture;II)V" } else { "onSurfaceTextureSizeChanged(Landroid/graphics/SurfaceTexture;II)V" }, &[t as u64, w as u64, h as u64])?; } return Ok(()) }
    let hd = holder(vm, v);
    let l = r(vm.get(hd, "cbs"));
    if l == 0 { return Ok(()) }
    for c in vm.items(l)? { if first { vm.call(c, "surfaceCreated(Landroid/view/SurfaceHolder;)V", &[hd as u64])?; } vm.call(c, "surfaceChanged(Landroid/view/SurfaceHolder;III)V", &[hd as u64, 1, w as u64, h as u64])?; }
    Ok(())
}
pub fn surface_gone(vm: &mut Vm, v: Ref) -> Done { let hd = holder(vm, v); let l = r(vm.get(hd, "cbs")); if l != 0 { for c in vm.items(l)? { vm.call(c, "surfaceDestroyed(Landroid/view/SurfaceHolder;)V", &[hd as u64])?; } } vw(vm, v).kind = Kind::Surface(None); vw(vm, v).fresh = true; Ok(()) }
fn holder(vm: &mut Vm, v: Ref) -> Ref { let h = r(vm.get(v, "holder")); if h != 0 { return h } let h = vm.new("azz/Holder", Data::None); vm.set(h, "v", v as u64); vm.set(v, "holder", h as u64); h }
/// One picture in 15 ms is enough: a game's thread waits here for the next.
fn lock_canvas(vm: &mut Vm, v: Ref) -> R { let t = touch::now(vm); let next = vm.get(v, "next") as i64; if t < next { vm.sleep(next - t)? } vm.unblock(); let b = r(vm.get(v, "spare")); if b == 0 || !matches!(vw(vm, v).kind, Kind::Surface(Some(_))) { return NOTHING } o(graphics::canvas_on(vm, b)) }
fn show_canvas(vm: &mut Vm, v: Ref) -> R { let b = r(vm.get(v, "spare")); if b == 0 { return NOTHING } let s = graphics::pixels(vm, b)?; if let Kind::Surface(Some(p)) = &vw(vm, v).kind { let (mut p, s) = (p.borrow_mut(), s.borrow()); if p.data().len() == s.data().len() { p.data_mut().copy_from_slice(s.data()) } } let t = touch::now(vm) + 15; vm.set(v, "next", t as u64); dirty(vm); NOTHING }

pub fn show_chronometer(vm: &mut Vm, v: Ref) { let t = (touch::now(vm) - vm.get(v, "at") as i64) / 1000; let (g, t) = (if t < 0 { "-" } else { "" }, t.abs()); let s = if t >= 3600 { format!("{g}{}:{:02}:{:02}", t / 3600, t / 60 % 60, t % 60) } else { format!("{g}{:02}:{:02}", t / 60, t % 60) }; let s = vm.str(&s); let r = set_text(vm, v, s, false); done(vm, r) }
pub fn tick_chronometer(vm: &mut Vm, v: Ref) { if vm.get(v, "running") == 0 { return } show_chronometer(vm, v); let l = listener(vm, v, "tick"); if l != 0 { fire(vm, l, "onChronometerTick(Landroid/widget/Chronometer;)V", &[v as u64]); } if vw(vm, v).attached || vw(vm, v).fresh { vm.ui.queue.retain(|m| m.run == 0 || vm.heap.objs[m.run as usize].f.first() != Some(&(Job::Chrono as u64)) || vm.heap.objs[m.run as usize].f.get(1) != Some(&(v as u64))); later(vm, Job::Chrono, [v as u64, 0, 0, 0], 1000 - (touch::now(vm) - vm.get(v, "at") as i64).rem_euclid(1000)); } }

// ---- services and broadcasts -------------------------------------------------------------------

/// The service an intent names, started if it is not there.
fn service(vm: &mut Vm, x: Ref) -> Result<Ref, Stop> {
    let n = content::target(vm, x);
    if let Some(s) = vm.ui.services.iter().find(|s| vm.class_name(**s) == n) { return Ok(*s) }
    let d = format!("L{};", n.replace('.', "/"));
    if n.is_empty() || !vm.known(&d) { vm.report(format!("service {n}")); return Ok(0) }
    let c = vm.class(&d);
    let s = vm.construct(c, "<init>()V", &[])?;
    vm.set(s, "base", vm.ui.app as u64);
    vm.ui.services.push(s);
    vm.call(s, "attachBaseContext(Landroid/content/Context;)V", &[vm.ui.app as u64])?;
    vm.call(s, "onCreate()V", &[])?;
    life(vm, s, "ON_CREATE")?;
    Ok(s)
}
fn declared(vm: &Vm, x: Ref) -> bool { let t = content::target(vm, x); !t.is_empty() && vm.ui.application().is_some_and(|a| a.find("service").any(|k| k.attr("name").and_then(|n| vm.ui.attr_text(n)).is_some_and(|n| vm.ui.full_name(&n) == t))) }
pub fn start_service(vm: &mut Vm, x: Ref) -> R { if x == 0 { return Err(vm.npe("service intent")) } if !declared(vm, x) { return NOTHING } later(vm, Job::Service, [x as u64, 0, 0, 0], 0); Ok(vm.get(x, "comp")) }
fn end_service(vm: &mut Vm, s: Ref) -> Done { if !vm.ui.services.contains(&s) { return Ok(()) } vm.ui.services.retain(|x| *x != s); vm.call(s, "onDestroy()V", &[])?; life(vm, s, "ON_DESTROY") }
pub fn stop_service(vm: &mut Vm, x: Ref) -> R { let n = content::target(vm, x); match vm.ui.services.iter().find(|s| vm.class_name(**s) == n).copied() { Some(s) => { later(vm, Job::StopService, [s as u64, 0, 0, 0], 0); z(true) } None => z(false) } }
pub fn bind_service(vm: &mut Vm, x: Ref, con: Ref) -> R { if !declared(vm, x) { return z(false) } vm.set(con, "x", x as u64); vm.globals.insert(format!("bound{con}"), x); later(vm, Job::Bound, [x as u64, con as u64, 0, 0], 0); z(true) }
pub fn unbind_service(vm: &mut Vm, con: Ref) -> R { let Some(x) = vm.globals.remove(&format!("bound{con}")) else { return Err(vm.throw("java/lang/IllegalArgumentException", "Service not registered")) }; let n = content::target(vm, x); if let Some(s) = vm.ui.services.iter().find(|s| vm.class_name(**s) == n).copied() { vm.call(s, "onUnbind(Landroid/content/Intent;)Z", &[x as u64])?; if vm.get(s, "started") == 0 { end_service(vm, s)? } } NOTHING }
pub fn broadcast(vm: &mut Vm, x: Ref) -> Done {
    let act = r(vm.get(x, "act"));
    let t = content::target(vm, x);
    if t.is_empty() && act != 0 {
        for (rc, f) in vm.ui.receivers.clone() { if f != 0 && vm.call(f, "hasAction(Ljava/lang/String;)Z", &[act as u64])? != 0 { later(vm, Job::Broadcast, [rc as u64, x as u64, 1, 0], 0); } }
    }
    let act = vm.opt(act).unwrap_or_default();
    let mut names = vec![];
    if let Some(a) = vm.ui.application() { for k in a.find("receiver") { let Some(n) = k.attr("name").and_then(|n| vm.ui.attr_text(n)).map(|n| vm.ui.full_name(&n)) else { continue }; if n == t || (t.is_empty() && !act.is_empty() && k.find("intent-filter").any(|f| f.find("action").any(|a| a.attr("name").and_then(|n| vm.ui.attr_text(n)).is_some_and(|n| n == act)))) { names.push(n) } } }
    for n in names { let d = format!("L{};", n.replace('.', "/")); if !vm.known(&d) { continue } let c = vm.class(&d); let rc = vm.construct(c, "<init>()V", &[])?; later(vm, Job::Broadcast, [rc as u64, x as u64, 0, 0], 0); }
    Ok(())
}
/// Do what a PendingIntent stands for.
fn pending(vm: &mut Vm, p: Ref) -> Done { let x = r(vm.get(p, "x")); if x == 0 || vm.get(p, "off") != 0 { return Ok(()) } match vm.get(p, "k") { 0 => { let c = context(vm); start_activity(vm, c, x, -1) } 1 => start_service(vm, x).map(|_| ()), _ => broadcast(vm, x) } }
fn new_pending(vm: &mut Vm, k: u64, x: u64, code: u64, flags: u64) -> R {
    // The same request gives the same object, so that an alarm can be cancelled with a new one.
    let l = single(vm, "azz/Pendings");
    let mut all = r(vm.get(l, "l"));
    if all == 0 { all = vm.list_of(vec![]); vm.set(l, "l", all as u64) }
    let same = |vm: &Vm, p: Ref| vm.get(p, "k") == k && vm.get(p, "code") == code && { let y = r(vm.get(p, "x")); content::target(vm, y) == content::target(vm, r(x)) && vm.opt(r(vm.get(y, "act"))) == vm.opt(r(vm.get(r(x), "act"))) };
    if let Some(p) = vm.items(all)?.into_iter().find(|p| same(vm, *p)) { if flags & 0x0800_0000 != 0 { vm.set(p, "x", x) } vm.set(p, "off", 0); return o(p) }
    if flags & 0x2000_0000 != 0 { return NOTHING }
    let p = vm.new("android/app/PendingIntent", Data::None);
    for (n, v) in [("k", k), ("x", x), ("code", code)] { vm.set(p, n, v) }
    util::list(vm, all as u64).push(p);
    o(p)
}
fn alarm(vm: &mut Vm, kind: u64, at: i64, p: Ref, every: i64) -> R { if p == 0 { return NOTHING } unalarm(vm, p); let d = if kind < 2 { at - lang::millis() } else { at - touch::now(vm) }; later(vm, Job::Pending, [p as u64, 0, every.max(0) as u64, 0], d.max(0)); NOTHING }
fn unalarm(vm: &mut Vm, p: Ref) { let q = std::mem::take(&mut vm.ui.queue); vm.ui.queue = q.into_iter().filter(|m| m.run == 0 || vm.slot(m.run, "k") == usize::MAX || vm.get(m.run, "k") != Job::Pending as u64 || vm.get(m.run, "a") as Ref != p).collect() }

// ---- background work ---------------------------------------------------------------------------

fn count_down(vm: &mut Vm, t: Ref) -> Done {
    if vm.get(t, "off") != 0 { return Ok(()) }
    let now = touch::now(vm);
    let left = vm.get(t, "stop") as i64 - now;
    if left <= 0 { vm.call(t, "onFinish()V", &[])?; return Ok(()) }
    vm.call(t, "onTick(J)V", &[left as u64])?;
    if vm.get(t, "off") != 0 { return Ok(()) }
    let (step, spent) = ((vm.get(t, "step") as i64).max(1), touch::now(vm) - now);
    let d = if left < step { (left - spent).max(0) } else { let mut d = step - spent; while d < 0 { d += step } d };
    let j = later(vm, Job::Tick, [t as u64, 0, 0, 0], d);
    vm.set(t, "job", j as u64);
    Ok(())
}
fn message(vm: &mut Vm, h: u64, what: u64) -> Ref { let m = vm.new("android/os/Message", Data::None); vm.set(m, "target", h); vm.set(m, "what", what); m }
fn handler_send(vm: &mut Vm, h: u64, msg: Ref, at: i64) -> R { let l = r(vm.get(r(h), "looper")); vm.set(msg, "target", h); vm.set(msg, "when", at as u64); if l != 0 && vm.get(l, "quit") != 0 { return z(false) } send(vm, l, r(h), msg, 0, 0, at); z(true) }
fn handler_post(vm: &mut Vm, h: u64, run: u64, token: u64, at: i64) -> R { if run == 0 { return Err(vm.npe("runnable")) } let l = r(vm.get(r(h), "looper")); if l != 0 && vm.get(l, "quit") != 0 { return z(false) } send(vm, l, r(h), 0, r(run), r(token), at); z(true) }
const HANDLER: &[M] = &[
    ("<init>", |vm, a, m| { let mut l = 0; for k in 0..m.argc() { if m.p(k) == "Landroid/os/Looper;" { l = r(a[k + 1]); if l == 0 { return Err(vm.npe("looper")) } } else if m.p(k) == "Landroid/os/Handler$Callback;" { vm.set(r(a[0]), "cb", a[k + 1]) } } if l == 0 { l = my_looper(vm); if l == 0 { return Err(vm.throw("java/lang/RuntimeException", "Can't create handler inside thread that has not called Looper.prepare()")) } } vm.set(r(a[0]), "looper", l as u64); NOTHING }),
    ("createAsync", |vm, a, m| { let h = vm.new("android/os/Handler", Data::None); vm.set(h, "looper", a[0]); if m.argc() > 1 { vm.set(h, "cb", a[1]) } o(h) }), ("getLooper", |vm, a, _| Ok(vm.get(r(a[0]), "looper"))), ("getMain", |vm, _, _| o(main_handler(vm))),
    ("post", |vm, a, _| { let t = touch::now(vm); handler_post(vm, a[0], a[1], 0, t) }), ("postDelayed", |vm, a, m| { let t = touch::now(vm); let (tok, d) = if m.argc() == 3 { (a[2], a[3]) } else { (0, a[2]) }; handler_post(vm, a[0], a[1], tok, t + (d as i64).max(0)) }), ("postAtTime", |vm, a, m| { let (tok, t) = if m.argc() == 3 { (a[2], a[3]) } else { (0, a[2]) }; handler_post(vm, a[0], a[1], tok, t as i64) }), ("postAtFrontOfQueue", |vm, a, _| handler_post(vm, a[0], a[1], 0, 0)),
    ("sendMessage", |vm, a, _| { let t = touch::now(vm); handler_send(vm, a[0], r(a[1]), t) }), ("sendMessageDelayed", |vm, a, _| { let t = touch::now(vm) + (a[2] as i64).max(0); handler_send(vm, a[0], r(a[1]), t) }), ("sendMessageAtTime", |vm, a, _| handler_send(vm, a[0], r(a[1]), a[2] as i64)), ("sendMessageAtFrontOfQueue", |vm, a, _| handler_send(vm, a[0], r(a[1]), 0)), ("sendEmptyMessage", |vm, a, _| { let m = message(vm, a[0], a[1]); let t = touch::now(vm); handler_send(vm, a[0], m, t) }), ("sendEmptyMessageDelayed", |vm, a, _| { let m = message(vm, a[0], a[1]); let t = touch::now(vm) + (a[2] as i64).max(0); handler_send(vm, a[0], m, t) }), ("sendEmptyMessageAtTime", |vm, a, _| { let m = message(vm, a[0], a[1]); handler_send(vm, a[0], m, a[2] as i64) }),
    ("removeCallbacks", |vm, a, m| { let (h, x, t) = (r(a[0]), r(a[1]), if m.argc() > 1 { r(a[2]) } else { 0 }); vm.ui.queue.retain(|q| !(q.handler == h && q.run == x && (t == 0 || q.token == t))); NOTHING }), ("removeCallbacksAndMessages", |vm, a, _| { let (h, t) = (r(a[0]), r(a[1])); let q = std::mem::take(&mut vm.ui.queue); vm.ui.queue = q.into_iter().filter(|q| !(q.handler == h && (t == 0 || q.token == t || (q.msg != 0 && vm.get(q.msg, "obj") as Ref == t)))).collect(); NOTHING }), ("removeMessages", |vm, a, m| { let (h, t) = (r(a[0]), if m.argc() > 1 { r(a[2]) } else { 0 }); let q = std::mem::take(&mut vm.ui.queue); vm.ui.queue = q.into_iter().filter(|q| !(q.handler == h && q.msg != 0 && vm.get(q.msg, "what") as u32 == a[1] as u32 && (t == 0 || vm.get(q.msg, "obj") as Ref == t))).collect(); NOTHING }), ("hasMessages", |vm, a, _| z(vm.ui.queue.iter().any(|q| q.handler == r(a[0]) && q.msg != 0 && vm.get(q.msg, "what") as u32 == a[1] as u32))), ("hasCallbacks", |vm, a, _| z(vm.ui.queue.iter().any(|q| q.handler == r(a[0]) && q.run == r(a[1])))),
    ("obtainMessage", |vm, a, m| { let x = message(vm, a[0], a.get(1).copied().unwrap_or(0)); match m.argc() { 2 => vm.set(x, "obj", a[2]), 3 | 4 => { vm.set(x, "arg1", a[2]); vm.set(x, "arg2", a[3]); if m.argc() == 4 { vm.set(x, "obj", a[4]) } } _ => {} } o(x) }), ("dispatchMessage", |vm, a, _| { let cb = r(vm.get(r(a[1]), "callback")); if cb != 0 { vm.call(cb, RUN, &[])?; return NOTHING } let c = r(vm.get(r(a[0]), "cb")); if c != 0 && vm.call(c, "handleMessage(Landroid/os/Message;)Z", &a[1..2])? != 0 { return NOTHING } vm.call(r(a[0]), "handleMessage(Landroid/os/Message;)V", &a[1..2]) }), ("handleMessage", |_, _, _| NOTHING), ("toString", |vm, _, _| o(vm.str("Handler (android.os.Handler)"))),
];
fn run_looper(vm: &mut Vm) -> R {
    let l = r(vm.get(vm.th.obj, "$looper"));
    if l == 0 { return Err(vm.throw("java/lang/RuntimeException", "No Looper; Looper.prepare() wasn't called on this thread.")) }
    loop {
        let now = touch::now(vm);
        if let Some(m) = take(vm, l, now) { vm.unblock(); vm.call_out(&[l, m.handler, m.msg, m.run], |vm| deliver(vm, &m).map(|_| 0))?; continue }
        if vm.get(l, "quit") != 0 { vm.unblock(); return NOTHING }
        let next = vm.ui.queue.iter().filter(|m| m.looper == l).map(|m| m.at - now).min();
        vm.hear(l as u64 | EVENT, next.map(|ms| ms.saturating_mul(1_000_000)))?;
    }
}
fn quit(vm: &mut Vm, l: Ref, all: bool) { let now = touch::now(vm); vm.set(l, "quit", 1); vm.ui.queue.retain(|m| m.looper != l || !all && m.at <= now); wake(vm, l, now) }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let no: Native = |_, _, _| NOTHING;
    g.def("azz/Job", ob, "java/lang/Runnable android/view/View$OnClickListener", "k a b c d", &[("run", |vm, a, _| { run_job(vm, r(a[0]))?; NOTHING }), ("onClick", |vm, a, _| { run_job(vm, r(a[0]))?; NOTHING })]);

    // Handlers and loopers.
    g.iface("android/os/Handler$Callback", "", &[]);
    g.def("android/os/Handler", ob, "", "looper cb", HANDLER);
    g.def("androidx/core/os/HandlerCompat", ob, "", "", &[("createAsync", |vm, a, m| { let h = vm.new("android/os/Handler", Data::None); vm.set(h, "looper", a[0]); if m.argc() > 1 { vm.set(h, "cb", a[1]) } o(h) }), ("postDelayed", |vm, a, _| { let t = touch::now(vm); handler_post(vm, a[0], a[1], a[2], t + a[3] as i64) })]);
    macro_rules! sf { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); NOTHING } } }
    macro_rules! ret { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); Ok(a[0]) } } }
    macro_rules! gf_ { ($f:literal) => { |vm, a, _| Ok(vm.get(r(a[0]), $f)) } }
    g.def("android/os/Message", ob, "android/os/Parcelable", "what arg1 arg2 obj target callback data when replyTo", &[("obtain", |vm, a, m| { if m.argc() == 1 && m.p(0) == "Landroid/os/Message;" { let x = message(vm, 0, 0); for n in ["what", "arg1", "arg2", "obj", "target", "callback", "data"] { let v = vm.get(r(a[0]), n); vm.set(x, n, v) } return o(x) } let x = message(vm, a.first().copied().unwrap_or(0), 0); if m.argc() == 2 && m.p(1) != "I" { vm.set(x, "callback", a[1]) } else if m.argc() >= 2 { vm.set(x, "what", a[1]); match m.argc() { 3 => vm.set(x, "obj", a[2]), 4 | 5 => { vm.set(x, "arg1", a[2]); vm.set(x, "arg2", a[3]); if m.argc() == 5 { vm.set(x, "obj", a[4]) } } _ => {} } } o(x) }), ("sendToTarget", |vm, a, _| { let h = vm.get(r(a[0]), "target"); let t = touch::now(vm); handler_send(vm, h, r(a[0]), t) }), ("getTarget", gf_!("target")), ("setTarget", sf!("target")), ("getCallback", gf_!("callback")), ("getWhen", gf_!("when")), ("getData", |vm, a, _| { let d = vm.get(r(a[0]), "data"); if d != 0 { return Ok(d) } let d = vm.new("android/os/Bundle", Data::None); vm.set(r(a[0]), "data", d as u64); o(d) }), ("peekData", gf_!("data")), ("setData", sf!("data")), ("recycle", no), ("setAsynchronous", no)]);
    g.def("android/os/Looper", ob, "", "quit thread", &[("getMainLooper", |vm, _, _| o(main_looper(vm))), ("myLooper", |vm, _, _| o(my_looper(vm))), ("prepare", |vm, _, _| { let t = vm.th.obj; if on_main(vm) { return NOTHING } if vm.get(t, "$looper") != 0 { return Err(vm.throw("java/lang/RuntimeException", "Only one Looper may be created per thread")) } let l = vm.new("android/os/Looper", Data::None); vm.set(l, "thread", t as u64); vm.set(t, "$looper", l as u64); NOTHING }), ("prepareMainLooper", no), ("loop", |vm, _, _| if on_main(vm) { NOTHING } else { run_looper(vm) }), ("quit", |vm, a, _| { quit(vm, r(a[0]), true); NOTHING }), ("quitSafely", |vm, a, _| { quit(vm, r(a[0]), false); NOTHING }), ("isCurrentThread", |vm, a, _| z(my_looper(vm) == r(a[0]))), ("getThread", |vm, a, _| { let t = vm.get(r(a[0]), "thread"); if t != 0 { return Ok(t) } o(conc::main_thread(vm)?) }), ("myQueue", |vm, _, _| o(single(vm, "android/os/MessageQueue"))), ("getQueue", |vm, _, _| o(single(vm, "android/os/MessageQueue")))]);
    g.def("android/os/MessageQueue", ob, "", "", &[("addIdleHandler", |vm, a, _| { let s = vm.str("queueIdle()Z"); later(vm, Job::Call, [a[1], s as u64, 0, 0], 50); NOTHING }), ("removeIdleHandler", no), ("isIdle", |_, _, _| z(true))]);
    g.def("azz/MainExecutor", ob, "java/util/concurrent/Executor", "", &[("execute", |vm, a, _| { post(vm, 0, 0, r(a[1]), 0); NOTHING })]);
    g.def("azz/DiskExecutor", ob, "java/util/concurrent/Executor", "", &[("execute", |vm, a, _| { conc::spawn(vm, r(a[1]), "arch_disk_io_0")?; NOTHING })]);
    g.def("android/os/CountDownTimer", ob, "", "total step stop off job", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "total", a[1]); vm.set(r(a[0]), "step", a[2]); NOTHING }), ("start", |vm, a, _| { let t = r(a[0]); let old = r(vm.get(t, "job")); if old != 0 { vm.ui.queue.retain(|m| m.run != old) } vm.set(t, "off", 0); if (vm.get(t, "total") as i64) <= 0 { vm.call(t, "onFinish()V", &[])?; return Ok(a[0]) } let s = touch::now(vm) + vm.get(t, "total") as i64; vm.set(t, "stop", s as u64); let j = later(vm, Job::Tick, [a[0], 0, 0, 0], 0); vm.set(t, "job", j as u64); Ok(a[0]) }), ("cancel", |vm, a, _| { vm.set(r(a[0]), "off", 1); let j = r(vm.get(r(a[0]), "job")); if j != 0 { vm.ui.queue.retain(|m| m.run != j) } NOTHING })]);
    g.iface("android/view/Choreographer$FrameCallback", "", &[]);
    g.def("android/view/Choreographer", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "android/view/Choreographer"))), ("postFrameCallback", |vm, a, _| { later(vm, Job::Frame, [a[1], 0, 0, 0], 16); NOTHING }), ("postFrameCallbackDelayed", |vm, a, _| { later(vm, Job::Frame, [a[1], 0, 0, 0], 16 + a[2] as i64); NOTHING }), ("removeFrameCallback", |vm, a, _| { let q = std::mem::take(&mut vm.ui.queue); vm.ui.queue = q.into_iter().filter(|m| m.run == 0 || vm.slot(m.run, "k") == usize::MAX || vm.get(m.run, "k") != Job::Frame as u64 || vm.get(m.run, "a") != a[1]).collect(); NOTHING })]);
    g.def("androidx/arch/core/executor/ArchTaskExecutor", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "androidx/arch/core/executor/ArchTaskExecutor"))), ("isMainThread", |vm, _, _| z(on_main(vm))), ("postToMainThread", |vm, a, _| { post(vm, 0, 0, r(a[1]), 0); NOTHING }), ("executeOnMainThread", |vm, a, _| { if on_main(vm) { vm.call(r(a[1]), RUN, &[])?; } else { post(vm, 0, 0, r(a[1]), 0) } NOTHING }), ("executeOnDiskIO", |vm, a, _| { conc::spawn(vm, r(a[1]), "arch_disk_io_0")?; NOTHING }), ("getMainThreadExecutor", |vm, _, _| o(single(vm, "azz/MainExecutor"))), ("getIOThreadExecutor", |vm, _, _| o(single(vm, "azz/DiskExecutor")))]);

    // Activities.
    let own = "android/view/KeyEvent$Callback android/view/Window$Callback android/view/View$OnCreateContextMenuListener android/content/ComponentCallbacks2";
    g.def("android/app/Activity", "android/view/ContextThemeWrapper", own, "intent caller code theme title wide float root content bar barobj menu menus win state ending again result data nobar notitle life models back asks frags fm", ACTIVITY);
    g.def("android/app/ListActivity", "android/app/Activity", "android/widget/AdapterView$OnItemClickListener", "", &[]);
    g.def("androidx/core/app/ComponentActivity", "android/app/Activity", "androidx/lifecycle/LifecycleOwner", "", &[]);
    g.def("androidx/activity/ComponentActivity", "androidx/core/app/ComponentActivity", "androidx/lifecycle/LifecycleOwner androidx/lifecycle/ViewModelStoreOwner androidx/lifecycle/HasDefaultViewModelProviderFactory androidx/activity/OnBackPressedDispatcherOwner androidx/activity/result/ActivityResultCaller", "", &[("<init>", |vm, a, m| { if m.argc() == 1 { vm.set(r(a[0]), "code", 0); vm.set(r(a[0]), "content", 0); vm.globals.insert(format!("layout{}", a[0]), a[1] as Ref); } NOTHING }), ("onCreate", |vm, a, _| { if let Some(l) = vm.globals.remove(&format!("layout{}", a[0])) { decor(vm, r(a[0]))?; let c = r(vm.get(r(a[0]), "content")); inflate::layout(vm, r(a[0]), l, c, true)?; } NOTHING })]);
    g.def("androidx/fragment/app/FragmentActivity", "androidx/activity/ComponentActivity", "", "", &[]);
    g.def("androidx/appcompat/app/AppCompatActivity", "androidx/fragment/app/FragmentActivity", "", "", &[]);
    g.iface("android/view/Window$Callback", "", &[]);
    g.iface("android/content/ComponentCallbacks", "", &[]);
    g.iface("android/content/ComponentCallbacks2", "android/content/ComponentCallbacks", &[]);
    g.iface("android/app/Application$ActivityLifecycleCallbacks", "", &[("onActivityPreCreated", no), ("onActivityPostCreated", no), ("onActivityPreStarted", no), ("onActivityPostStarted", no), ("onActivityPreResumed", no), ("onActivityPostResumed", no), ("onActivitySaveInstanceState", no)]);
    g.def("android/app/Application", "android/content/ContextWrapper", "android/content/ComponentCallbacks2", "cbs", &[("<init>", no), ("onCreate", no), ("onTerminate", no), ("onLowMemory", no), ("onTrimMemory", no), ("onConfigurationChanged", no), ("registerActivityLifecycleCallbacks", |vm, a, _| { let mut l = vm.get(r(a[0]), "cbs"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "cbs", l) } util::list(vm, l).push(r(a[1])); NOTHING }), ("unregisterActivityLifecycleCallbacks", |vm, a, _| { let l = vm.get(r(a[0]), "cbs"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING }), ("getProcessName", |vm, _, _| { let s = vm.ui.package.clone(); o(vm.str(&s)) })]);
    g.same("androidx/multidex/MultiDexApplication", "android/app/Application", "");
    g.def("androidx/multidex/MultiDex", ob, "", "", &[("install", no)]);
    g.def("androidx/activity/result/ActivityResultLauncher", ob, "", "", &[]);
    g.def("azz/Ask", "androidx/activity/result/ActivityResultLauncher", "", "con cb a n code", &[("launch", |vm, a, _| { ask(vm, r(a[0]), a[1])?; NOTHING }), ("unregister", no), ("getContract", gf_!("con"))]);
    g.def("androidx/core/app/ActivityCompat", "androidx/core/content/ContextCompat", "", "", &[("requestPermissions", |vm, a, _| { later(vm, Job::Granted, [a[0], a[1], a[2], 0], 0); NOTHING }), ("shouldShowRequestPermissionRationale", |_, _, _| z(false)), ("startActivity", |vm, a, _| { start_activity(vm, r(a[0]), r(a[1]), -1)?; NOTHING }), ("startActivityForResult", |vm, a, _| { start_activity(vm, r(a[0]), r(a[1]), a[2] as i32)?; NOTHING }), ("finishAffinity", |vm, a, _| vm.call(r(a[0]), "finishAffinity()V", &[])), ("finishAfterTransition", |vm, a, _| { finish(vm, r(a[0])); NOTHING }), ("recreate", |vm, a, _| { later(vm, Job::Recreate, [a[0], 0, 0, 0], 0); NOTHING }), ("requireViewById", |vm, a, _| { let d = decor(vm, r(a[0]))?; o(find(vm, d, a[1] as i32)) })]);
    g.def("android/app/ActivityOptions", ob, "", "", &[("toBundle", no)]);
    g.def("androidx/core/app/ActivityOptionsCompat", ob, "", "", &[("toBundle", no), ("makeSceneTransitionAnimation", |vm, _, _| o(vm.new("androidx/core/app/ActivityOptionsCompat", Data::None))), ("makeCustomAnimation", |vm, _, _| o(vm.new("androidx/core/app/ActivityOptionsCompat", Data::None))), ("makeBasic", |vm, _, _| o(vm.new("androidx/core/app/ActivityOptionsCompat", Data::None)))]);
    g.def("androidx/appcompat/app/AppCompatDelegate", ob, "", "a", &[("setDefaultNightMode", |vm, a, _| { let n = match a[0] as i32 { 1 => false, 2 => true, _ => return NOTHING }; if n != vm.ui.night { vm.ui.night = n; for x in vm.ui.stack.clone() { later(vm, Job::Recreate, [x as u64, 0, 0, 0], 0); } } NOTHING }), ("getDefaultNightMode", |vm, _, _| i(if vm.ui.night { 2 } else { 1 })), ("setCompatVectorFromResourcesEnabled", no), ("setLocalNightMode", no), ("getSupportActionBar", |vm, a, _| { let x = r(vm.get(r(a[0]), "a")); bar_object(vm, x) }), ("setApplicationLocales", no), ("findViewById", |vm, a, _| { let x = r(vm.get(r(a[0]), "a")); vm.call(x, "findViewById(I)Landroid/view/View;", &a[1..2]) })]);
    g.def("androidx/activity/EdgeToEdge", ob, "", "", &[("enable", no), ("enable$default", no)]);
    g.def("androidx/activity/ComponentActivityKt", ob, "", "", &[]);

    // The bar at the top.
    let bar: &[M] = &[
        ("setTitle", |vm, a, m| { let s = text_of_arg(vm, a[1], m, 0); let x = r(vm.get(r(a[0]), "a")); vm.set(x, "notitle", 0); title(vm, x, s)?; NOTHING }), ("getTitle", |vm, a, _| { let x = r(vm.get(r(a[0]), "a")); Ok(vm.get(x, "title")) }), ("setSubtitle", |vm, a, m| { let s = text_of_arg(vm, a[1], m, 0); let b = bar_view(vm, a[0]); set_title(vm, b, s, true)?; NOTHING }),
        ("setDisplayHomeAsUpEnabled", |vm, a, _| { home(vm, a[0], a[1] != 0, 0)?; NOTHING }), ("setHomeButtonEnabled", no), ("setHomeAsUpIndicator", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; vm.set(r(a[0]), "icon", d as u64); if vm.get(r(a[0]), "home") != 0 { home(vm, a[0], true, d)? } NOTHING }), ("setDisplayOptions", |vm, a, _| { home(vm, a[0], a[1] & 4 != 0, 0)?; show_title(vm, a[0], a[1] & 8 != 0)?; NOTHING }), ("getDisplayOptions", |vm, a, _| i(if vm.get(r(a[0]), "home") != 0 { 12 } else { 8 })), ("setDisplayShowTitleEnabled", |vm, a, _| { show_title(vm, a[0], a[1] != 0)?; NOTHING }), ("setDisplayShowHomeEnabled", no), ("setDisplayUseLogoEnabled", no), ("setLogo", no), ("setIcon", no),
        ("hide", |vm, a, _| { let b = bar_view(vm, a[0]); vw(vm, b).vis = 8; relayout(vm); NOTHING }), ("show", |vm, a, _| { let b = bar_view(vm, a[0]); vw(vm, b).vis = 0; relayout(vm); NOTHING }), ("isShowing", |vm, a, _| { let b = bar_view(vm, a[0]); z(vw(vm, b).vis == 0) }), ("getHeight", |vm, a, _| { let b = bar_view(vm, a[0]); i(vw(vm, b).h()) }), ("setBackgroundDrawable", |vm, a, _| { let b = bar_view(vm, a[0]); vw(vm, b).bg = r(a[1]); dirty(vm); NOTHING }), ("setElevation", |vm, a, _| { let b = bar_view(vm, a[0]); vw(vm, b).elev = gf(a[1]); NOTHING }), ("getThemedContext", gf_!("a")),
        ("setDisplayShowCustomEnabled", no), ("setCustomView", |vm, a, m| { let b = bar_view(vm, a[0]); let v = if m.p(0) == "I" { let c = r(vm.get(r(a[0]), "a")); inflate::layout(vm, c, a[1] as u32, 0, false)? } else { r(a[1]) }; let old = r(vm.get(r(a[0]), "custom")); if old != 0 { remove_view(vm, old)? } vm.set(r(a[0]), "custom", v as u64); if v != 0 { let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", -1, -1); show_title(vm, a[0], false)?; add_view(vm, b, v, -1, p)? } NOTHING }), ("getCustomView", gf_!("custom")),
    ];
    g.def("android/app/ActionBar", ob, "", "a home icon custom", bar);
    g.def("androidx/appcompat/app/ActionBar", "android/app/ActionBar", "", "", &[]);
    g.def("azz/ActionBar", "androidx/appcompat/app/ActionBar", "", "", &[]);
    g.def("androidx/appcompat/app/ActionBarDrawerToggle", ob, "androidx/drawerlayout/widget/DrawerLayout$DrawerListener android/view/View$OnClickListener", "a d t", &[
        ("<init>", |vm, a, m| { vm.set(r(a[0]), "a", a[1]); vm.set(r(a[0]), "d", a[2]); if m.argc() == 5 { vm.set(r(a[0]), "t", a[3]) } NOTHING }),
        ("syncState", |vm, a, _| { let me = r(a[0]); let mut t = r(vm.get(me, "t")); if t == 0 { t = r(vm.get(r(vm.get(me, "a")), "bar")) } if t != 0 { let m = dr::make(vm, dr::Kind::Mark(5)); let v = set_nav(vm, t, m)?; on(vm, v, "click", me) } NOTHING }), ("onClick", |vm, a, _| { let d = r(vm.get(r(a[0]), "d")); toggle(vm, d)?; NOTHING }), ("onOptionsItemSelected", |vm, a, _| { if vm.get(r(a[1]), "id") as u32 == 0x0102002c { let d = r(vm.get(r(a[0]), "d")); toggle(vm, d)?; return z(true) } z(false) }), ("setDrawerIndicatorEnabled", no), ("onConfigurationChanged", no), ("onDrawerSlide", no), ("onDrawerOpened", no), ("onDrawerClosed", no), ("onDrawerStateChanged", no), ("setToolbarNavigationClickListener", no), ("setHomeAsUpIndicator", no),
    ]);

    // Windows.
    g.def("android/view/Window", ob, "", "owner attrs", WINDOW);
    g.iface("android/view/WindowManager", "android/view/ViewManager", &[]);
    g.def("android/view/WindowManager$LayoutParams", "android/view/ViewGroup$LayoutParams", "", "type flags format gravity x y softInputMode dimAmount alpha screenBrightness buttonBrightness windowAnimations token packageName layoutInDisplayCutoutMode preferredRefreshRate preferredDisplayModeId systemUiVisibility horizontalMargin verticalMargin horizontalWeight verticalWeight", &[("<init>", |vm, a, m| { let n: &[&str] = match m.argc() { 1 if m.p(0) == "I" => &["type"], 2 => &["type", "flags"], 3 => &["type", "flags", "format"], 5 => &["width", "height", "type", "flags", "format"], 7 => &["width", "height", "x", "y", "type", "flags", "format"], _ => &[] }; let p = r(a[0]); vm.set(p, "width", -1i32 as u32 as u64); vm.set(p, "height", -1i32 as u32 as u64); vm.set(p, "alpha", 1f32.to_bits() as u64); for (n, v) in n.iter().zip(&a[1..]) { vm.set(p, n, *v) } NOTHING }), ("copyFrom", |vm, a, _| { for n in ["width", "height", "type", "flags", "format", "gravity", "x", "y"] { let v = vm.get(r(a[1]), n); vm.set(r(a[0]), n, v) } i(-1) })]);
    let ends: Native = |vm, a, _| { close_window(vm, r(a[1]))?; NOTHING };
    g.def("azz/WindowManager", ob, "android/view/WindowManager", "ctx", &[("addView", |vm, a, _| { let v = r(a[1]); vw(vm, v).lp = r(a[2]); vw(vm, v).parent = 0; open_window(vm, 0, v, false, false, false)?; NOTHING }), ("updateViewLayout", |vm, a, _| { vw(vm, r(a[1])).lp = r(a[2]); relayout(vm); NOTHING }), ("removeView", ends), ("removeViewImmediate", ends), ("getDefaultDisplay", |vm, _, _| o(single(vm, "android/view/Display"))), ("getCurrentWindowMetrics", |vm, _, _| o(single(vm, "android/view/WindowMetrics"))), ("getMaximumWindowMetrics", |vm, _, _| o(single(vm, "android/view/WindowMetrics")))]);
    g.def("android/view/WindowMetrics", ob, "", "", &[("getBounds", |vm, _, _| { let b = (0, 0, vm.ui.w, vm.ui.h); o(rect(vm, b)) }), ("getWindowInsets", |vm, _, _| o(single(vm, "android/view/WindowInsets"))), ("getDensity", |vm, _, _| fl(vm.ui.density))]);
    let met: Native = |vm, a, _| { content::metrics(vm, r(a[1])); NOTHING };
    let siz: Native = |vm, a, _| { let (w, h) = (vm.ui.w, vm.ui.h); vm.set(r(a[1]), "x", w as u64); vm.set(r(a[1]), "y", h as u64); NOTHING };
    g.def("android/view/Display", ob, "", "", &[("getMetrics", met), ("getRealMetrics", met), ("getSize", siz), ("getRealSize", siz), ("getWidth", |vm, _, _| i(vm.ui.w)), ("getHeight", |vm, _, _| i(vm.ui.h)), ("getRotation", |vm, _, _| i((vm.ui.w > vm.ui.h && !vm.ui.tv) as i32)), ("getRefreshRate", |_, _, _| fl(60.0)), ("getDisplayId", |_, _, _| i(0)), ("getRectSize", |vm, a, _| { let b = (0, 0, vm.ui.w, vm.ui.h); set_rect(vm, r(a[1]), b); NOTHING }), ("isValid", |_, _, _| z(true)), ("getState", |_, _, _| i(2))]);
    let zero: Native = |vm, _, _| { let x = vm.new("android/graphics/Insets", Data::None); o(x) };
    g.def("android/graphics/Insets", ob, "", "left top right bottom", &[]);
    g.def("androidx/core/graphics/Insets", ob, "", "left top right bottom", &[("of", |vm, a, m| { let x = vm.new("androidx/core/graphics/Insets", Data::None); if m.argc() == 4 { for (n, v) in ["left", "top", "right", "bottom"].iter().zip(a) { vm.set(x, n, *v) } } o(x) })]);
    let ins: &[M] = &[("getInsets", zero), ("getInsetsIgnoringVisibility", zero), ("isVisible", |_, _, _| z(false)), ("consumeSystemWindowInsets", |_, a, _| Ok(a[0])), ("getSystemWindowInsetTop", |_, _, _| i(0)), ("getSystemWindowInsetBottom", |_, _, _| i(0)), ("getSystemWindowInsetLeft", |_, _, _| i(0)), ("getSystemWindowInsetRight", |_, _, _| i(0)), ("getDisplayCutout", no)];
    g.def("android/view/WindowInsets", ob, "", "", ins);
    g.def("androidx/core/view/WindowInsetsCompat", ob, "", "", &[("getInsets", |vm, _, _| o(vm.new("androidx/core/graphics/Insets", Data::None))), ("isVisible", |_, _, _| z(false)), ("consumeSystemWindowInsets", |_, a, _| Ok(a[0])), ("getSystemWindowInsets", |vm, _, _| o(vm.new("androidx/core/graphics/Insets", Data::None)))]);
    let ty: Native = |_, _, _| i(1);
    g.def("androidx/core/view/WindowInsetsCompat$Type", ob, "", "", &[("systemBars", ty), ("statusBars", ty), ("navigationBars", ty), ("ime", ty), ("displayCutout", ty)]);
    g.def("android/view/WindowInsets$Type", ob, "", "", &[("systemBars", ty), ("statusBars", ty), ("navigationBars", ty), ("ime", ty), ("displayCutout", ty)]);
    g.def("android/view/WindowInsetsController", ob, "", "", &[("hide", no), ("show", no), ("setSystemBarsBehavior", no), ("setSystemBarsAppearance", no)]);
    g.def("androidx/core/view/WindowInsetsControllerCompat", ob, "", "", &[("<init>", no), ("hide", no), ("show", no), ("setSystemBarsBehavior", no), ("setAppearanceLightStatusBars", no), ("setAppearanceLightNavigationBars", no)]);
    let wic: Native = |vm, _, _| o(single(vm, "androidx/core/view/WindowInsetsControllerCompat"));
    g.def("androidx/core/view/WindowCompat", ob, "", "", &[("setDecorFitsSystemWindows", no), ("getInsetsController", wic), ("requireViewById", |vm, a, _| { let d = window_root(vm, a[0])?; o(find(vm, d, a[1] as i32)) })]);
    fn watch_(vm: &mut Vm, a: &[u64], f: &str, add: bool) -> R { let mut l = vm.get(r(a[0]), f); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), f, l) } util::list(vm, l).retain(|x| *x != r(a[1])); if add { util::list(vm, l).push(r(a[1])); vm.ui.relayout = true } NOTHING }
    for n in ["android/view/ViewTreeObserver$OnGlobalLayoutListener", "android/view/ViewTreeObserver$OnPreDrawListener", "android/view/ViewTreeObserver$OnDrawListener", "android/view/ViewTreeObserver$OnScrollChangedListener", "android/view/ViewTreeObserver$OnGlobalFocusChangeListener", "android/view/ViewTreeObserver$OnWindowFocusChangeListener", "android/view/ViewTreeObserver$OnWindowAttachListener", "android/view/ViewTreeObserver$OnTouchModeChangeListener"] { g.iface(n, "", &[]) }
    g.def("android/view/ViewTreeObserver", ob, "", "layouts draws", &[("addOnGlobalLayoutListener", |vm, a, _| watch_(vm, a, "layouts", true)), ("removeOnGlobalLayoutListener", |vm, a, _| watch_(vm, a, "layouts", false)), ("removeGlobalOnLayoutListener", |vm, a, _| watch_(vm, a, "layouts", false)), ("addOnPreDrawListener", |vm, a, _| watch_(vm, a, "draws", true)), ("removeOnPreDrawListener", |vm, a, _| watch_(vm, a, "draws", false)), ("isAlive", |_, _, _| z(true)), ("addOnScrollChangedListener", no), ("removeOnScrollChangedListener", no), ("addOnWindowFocusChangeListener", no), ("addOnGlobalFocusChangeListener", no), ("addOnDrawListener", no), ("removeOnDrawListener", no)]);

    // Surfaces.
    g.iface("android/view/SurfaceHolder", "", &[]);
    g.iface("android/view/SurfaceHolder$Callback", "", &[]);
    g.def("android/view/SurfaceView", "android/view/View", "", "holder spare next", &[("getHolder", |vm, a, _| o(holder(vm, r(a[0])))), ("setZOrderOnTop", no), ("setZOrderMediaOverlay", no), ("setSecure", no)]);
    g.def("android/opengl/GLSurfaceView", "android/view/SurfaceView", "", "", &[("setRenderer", |vm, _, _| { vm.report("OpenGL".into()); NOTHING }), ("setEGLContextClientVersion", no), ("setRenderMode", no), ("requestRender", no), ("onPause", no), ("onResume", no), ("queueEvent", no)]);
    g.def("android/view/TextureView", "android/view/View", "", "holder spare next", &[("setSurfaceTextureListener", |vm, a, _| { on(vm, r(a[0]), "surface", r(a[1])); NOTHING }), ("isAvailable", |vm, a, _| z(matches!(vw(vm, r(a[0])).kind, Kind::Surface(Some(_))))), ("lockCanvas", |vm, a, _| lock_canvas(vm, r(a[0]))), ("unlockCanvasAndPost", |vm, a, _| show_canvas(vm, r(a[0]))), ("getSurfaceTexture", |vm, _, _| o(vm.new("android/graphics/SurfaceTexture", Data::None)))]);
    let lock: Native = |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); lock_canvas(vm, v) };
    let unlock: Native = |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); show_canvas(vm, v) };
    g.def("azz/Holder", ob, "android/view/SurfaceHolder", "v cbs", &[("addCallback", |vm, a, _| { let mut l = vm.get(r(a[0]), "cbs"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "cbs", l) } util::list(vm, l).push(r(a[1])); NOTHING }), ("removeCallback", |vm, a, _| { let l = vm.get(r(a[0]), "cbs"); if l != 0 { util::list(vm, l).retain(|x| *x != r(a[1])) } NOTHING }), ("lockCanvas", lock), ("lockHardwareCanvas", lock), ("unlockCanvasAndPost", unlock), ("getSurface", |vm, a, _| { let s = vm.new("android/view/Surface", Data::None); let v = vm.get(r(a[0]), "v"); vm.set(s, "v", v); o(s) }), ("isCreating", |_, _, _| z(false)), ("getSurfaceFrame", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let b = (0, 0, vw(vm, v).w(), vw(vm, v).h()); o(rect(vm, b)) }), ("setFormat", no), ("setType", no), ("setFixedSize", no), ("setKeepScreenOn", no), ("setSizeFromLayout", no)]);
    let lock2: Native = |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); if v == 0 { return NOTHING } lock_canvas(vm, v) };
    let unlock2: Native = |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); if v == 0 { return NOTHING } show_canvas(vm, v) };
    g.def("android/view/Surface", ob, "", "v", &[("isValid", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); z(v != 0 && matches!(vw(vm, v).kind, Kind::Surface(Some(_)))) }), ("lockCanvas", lock2), ("lockHardwareCanvas", lock2), ("unlockCanvasAndPost", unlock2), ("release", no)]);
    g.def("android/graphics/SurfaceTexture", ob, "", "", &[]);

    // Toasts.
    g.def("android/widget/Toast", ob, "", "t long v", &[("<init>", no), ("makeText", |vm, a, m| { let s = text_of_arg(vm, a[1], m, 1); let t = vm.new("android/widget/Toast", Data::None); vm.set(t, "t", s as u64); vm.set(t, "long", a[2]); o(t) }), ("setText", |vm, a, m| { let s = text_of_arg(vm, a[1], m, 0); vm.set(r(a[0]), "t", s as u64); NOTHING }), ("setDuration", sf!("long")), ("setView", sf!("v")), ("getView", gf_!("v")), ("setGravity", no), ("setMargin", no), ("cancel", |vm, _, _| { vm.ui.toast = None; dirty(vm); NOTHING }), ("show", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let mut s = seq(vm, r(vm.get(r(a[0]), "t")))?; if s.is_empty() && v != 0 { let mut all = vec![]; every(vm, v, &mut all); for k in all { if text(vm, k).is_some() { let t = get_text(vm, k); s = vm.s(t); if !s.is_empty() { break } } } } let long = vm.get(r(a[0]), "long") == 1; toast(vm, &s, long); NOTHING })]);

    // Services.
    g.def("android/app/Service", "android/content/ContextWrapper", "android/content/ComponentCallbacks2", "started life", &[("<init>", no), ("onCreate", no), ("onDestroy", no), ("onStart", no), ("onStartCommand", |vm, a, _| { vm.set(r(a[0]), "started", 1); vm.call(r(a[0]), "onStart(Landroid/content/Intent;I)V", &[a[1], a[3]])?; i(1) }), ("onBind", no), ("onUnbind", |_, _, _| z(false)), ("onRebind", no), ("onTaskRemoved", no), ("onLowMemory", no), ("onTrimMemory", no), ("onConfigurationChanged", no), ("stopSelf", |vm, a, _| { later(vm, Job::StopService, [a[0], 0, 0, 0], 0); NOTHING }), ("stopSelfResult", |vm, a, _| { later(vm, Job::StopService, [a[0], 0, 0, 0], 0); z(true) }), ("startForeground", no), ("stopForeground", no), ("getApplication", |vm, _, _| o(vm.ui.app))]);
    g.def("androidx/lifecycle/LifecycleService", "android/app/Service", "androidx/lifecycle/LifecycleOwner", "", &[("getLifecycle", |vm, a, _| o(lifecycle(vm, r(a[0]), 3)?))]);
    g.def("android/app/IntentService", "android/app/Service", "", "", &[("<init>", no), ("onStartCommand", |vm, a, _| { let w = vm.new("azz/ServiceWork", Data::None); vm.set(w, "s", a[0]); vm.set(w, "x", a[1]); conc::spawn(vm, w, "IntentService")?; i(2) }), ("setIntentRedelivery", no)]);
    g.def("azz/ServiceWork", ob, "java/lang/Runnable", "s x", &[("run", |vm, a, _| { let (s, x) = (vm.get(r(a[0]), "s"), vm.get(r(a[0]), "x")); vm.call(r(s), "onHandleIntent(Landroid/content/Intent;)V", &[x])?; later(vm, Job::StopService, [s, 0, 0, 0], 0); NOTHING })]);
    g.iface("android/os/IInterface", "", &[]);
    g.iface("android/os/IBinder", "", &[]);
    g.def("android/os/Binder", ob, "android/os/IBinder", "", &[("isBinderAlive", |_, _, _| z(true)), ("pingBinder", |_, _, _| z(true)), ("getCallingUid", |_, _, _| i(10001)), ("getCallingPid", |_, _, _| i(std::process::id() as i32))]);
    g.iface("android/content/ServiceConnection", "", &[("onBindingDied", no), ("onNullBinding", no)]);
    g.def("android/content/BroadcastReceiver", ob, "", "code", &[("<init>", no), ("abortBroadcast", no), ("isOrderedBroadcast", |_, _, _| z(false)), ("getResultCode", |_, _, _| i(-1)), ("setResultCode", no), ("goAsync", |vm, _, _| o(vm.new("android/content/BroadcastReceiver$PendingResult", Data::None)))]);
    g.def("android/content/BroadcastReceiver$PendingResult", ob, "", "", &[("finish", no)]);
    g.def("androidx/localbroadcastmanager/content/LocalBroadcastManager", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "androidx/localbroadcastmanager/content/LocalBroadcastManager"))), ("registerReceiver", |vm, a, _| { vm.ui.receivers.push((r(a[1]), r(a[2]))); NOTHING }), ("unregisterReceiver", |vm, a, _| { vm.ui.receivers.retain(|x| x.0 != r(a[1])); NOTHING }), ("sendBroadcast", |vm, a, _| { broadcast(vm, r(a[1]))?; z(true) }), ("sendBroadcastSync", |vm, a, _| { broadcast(vm, r(a[1]))?; NOTHING })]);
    g.def("android/app/PendingIntent", ob, "android/os/Parcelable", "k x code off", &[("getActivity", |vm, a, _| new_pending(vm, 0, a[2], a[1], a[3])), ("getActivities", |vm, a, _| { let l = vm.items(r(a[2]))?; new_pending(vm, 0, l.last().copied().unwrap_or(0) as u64, a[1], a[3]) }), ("getService", |vm, a, _| new_pending(vm, 1, a[2], a[1], a[3])), ("getForegroundService", |vm, a, _| new_pending(vm, 1, a[2], a[1], a[3])), ("getBroadcast", |vm, a, _| new_pending(vm, 2, a[2], a[1], a[3])), ("send", |vm, a, _| { pending(vm, r(a[0]))?; NOTHING }), ("cancel", |vm, a, _| { vm.set(r(a[0]), "off", 1); NOTHING }), ("getCreatorPackage", |vm, _, _| { let s = vm.ui.package.clone(); o(vm.str(&s)) })]);
    g.def("azz/Pendings", ob, "", "l", &[]);
    let set1: Native = |vm, a, m| if m.argc() == 3 { alarm(vm, a[1], a[2] as i64, r(a[3]), 0) } else { NOTHING };
    let rep: Native = |vm, a, _| alarm(vm, a[1], a[2] as i64, r(a[4]), a[3] as i64);
    g.def("android/app/AlarmManager", ob, "", "", &[("set", set1), ("setExact", set1), ("setExactAndAllowWhileIdle", set1), ("setAndAllowWhileIdle", set1), ("setAlarmClock", |vm, a, _| { let t = vm.get(r(a[1]), "t") as i64; alarm(vm, 0, t, r(a[2]), 0) }), ("setWindow", |vm, a, _| alarm(vm, a[1], a[2] as i64, r(a[4]), 0)), ("setRepeating", rep), ("setInexactRepeating", rep), ("cancel", |vm, a, m| { if m.p(0).contains("PendingIntent") { unalarm(vm, r(a[1])) } NOTHING }), ("canScheduleExactAlarms", |_, _, _| z(true))]);
    g.def("android/app/AlarmManager$AlarmClockInfo", ob, "", "t p", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "t", a[1]); vm.set(r(a[0]), "p", a[2]); NOTHING }), ("getTriggerTime", gf_!("t"))]);

    // Notifications are shown as a short message the first time each one appears.
    let nb: &[M] = &[("<init>", |vm, a, m| { if m.argc() > 1 { vm.set(r(a[0]), "ch", a[2]) } NOTHING }), ("setContentTitle", ret!("title")), ("setContentText", ret!("text")), ("setProgress", ret!("max")), ("build", |vm, a, _| { let n = vm.new("android/app/Notification", Data::None); for f in ["title", "text"] { let v = vm.get(r(a[0]), f); vm.set(n, f, v) } o(n) }), ("getNotification", |vm, a, _| vm.call(r(a[0]), "build()Landroid/app/Notification;", &[]))];
    g.def("android/app/Notification$Builder", ob, "", "ch title text max", nb);
    g.def("androidx/core/app/NotificationCompat$Builder", ob, "", "ch title text max", nb);
    g.def("android/app/Notification", ob, "android/os/Parcelable", "title text flags defaults contentIntent icon tickerText when", &[]);
    let notify: Native = |vm, a, m| { let k = if m.argc() == 3 { 2 } else { 1 }; let (id, n) = (a[k], r(a[k + 1])); if n == 0 { return NOTHING } let key = format!("note{id}"); if vm.globals.insert(key, n).is_none() { let (t, s) = (r(vm.get(n, "title")), r(vm.get(n, "text"))); let (t, s) = (seq(vm, t)?, seq(vm, s)?); let s = if s.is_empty() { t } else if t.is_empty() { s } else { format!("{t}: {s}") }; if !s.is_empty() { toast(vm, &s, true) } } NOTHING };
    let nm: &[M] = &[("notify", notify), ("cancel", |vm, a, m| { let k = format!("note{}", a[m.argc()]); vm.globals.remove(&k); NOTHING }), ("cancelAll", |vm, _, _| { vm.globals.retain(|k, _| !k.starts_with("note")); NOTHING }), ("createNotificationChannel", |vm, a, _| { vm.ui.channels.push(r(a[1])); NOTHING }), ("createNotificationChannels", no), ("getNotificationChannel", |vm, a, _| { for c in vm.ui.channels.clone() { let i = r(vm.get(c, "id")); if vm.equals(i, r(a[1]))? { return o(c) } } NOTHING }), ("deleteNotificationChannel", no), ("areNotificationsEnabled", |_, _, _| z(true)), ("from", |vm, _, _| o(single(vm, "androidx/core/app/NotificationManagerCompat"))), ("getActiveNotifications", |vm, _, _| o(vm.array("[Landroid/service/notification/StatusBarNotification;", vec![]))), ("isNotificationPolicyAccessGranted", |_, _, _| z(false)), ("getImportance", |_, _, _| i(3))];
    g.def("android/app/NotificationManager", ob, "", "", nm);
    g.def("androidx/core/app/NotificationManagerCompat", ob, "", "", nm);
    g.def("android/app/NotificationChannel", ob, "android/os/Parcelable", "id name imp desc", &[("<init>", |vm, a, _| { for (n, v) in ["id", "name", "imp"].iter().zip(&a[1..]) { vm.set(r(a[0]), n, *v) } NOTHING }), ("getId", gf_!("id")), ("getName", gf_!("name")), ("getImportance", gf_!("imp")), ("setDescription", sf!("desc")), ("getDescription", gf_!("desc"))]);
    g.def("android/app/KeyguardManager", ob, "", "", &[("isKeyguardLocked", |_, _, _| z(false)), ("isDeviceLocked", |_, _, _| z(false)), ("inKeyguardRestrictedInputMode", |_, _, _| z(false)), ("isDeviceSecure", |_, _, _| z(false))]);
}
fn toggle(vm: &mut Vm, d: Ref) -> Done { if d == 0 { return Ok(()) } let open = matches!(vw(vm, d).kind, Kind::Drawer { open: true, .. }); touch::set_drawer(vm, d, !open) }
fn bar_view(vm: &Vm, b: u64) -> Ref { r(vm.get(r(vm.get(r(b), "a")), "bar")) }
fn show_title(vm: &mut Vm, b: u64, yes: bool) -> Done { let x = r(vm.get(r(b), "a")); vm.set(x, "notitle", !yes as u64); let s = if yes { r(vm.get(x, "title")) } else { 0 }; let v = bar_view(vm, b); set_title(vm, v, s, false) }
fn home(vm: &mut Vm, b: u64, yes: bool, icon: Ref) -> Done {
    vm.set(r(b), "home", yes as u64);
    let t = bar_view(vm, b);
    let icon = if icon != 0 { icon } else { r(vm.get(r(b), "icon")) };
    let d = if !yes { 0 } else if icon != 0 { icon } else { dr::make(vm, dr::Kind::Mark(3)) };
    let v = set_nav(vm, t, d)?;
    if yes { let a = vm.get(r(b), "a"); let j = job(vm, Job::Home, [a, 0, 0, 0]); on(vm, v, "click", j) }
    Ok(())
}
