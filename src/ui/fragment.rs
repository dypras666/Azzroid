//! Fragments and their managers, for androidx and for the old android.app classes alike.
use super::app::{self, base_activity, later, Job};
use super::view::*;
use super::widget::*;
use super::*;

type Done = Result<(), Stop>;
type M = (&'static str, Native);
const F: &str = "android/app/Fragment";
// Stages of a fragment: 0 nothing, 1 created, 2 has its view, 3 started, 4 resumed.

fn stage_of(vm: &Vm, f: Ref) -> u64 { vm.get(f, "state") }
fn is_dialog(vm: &Vm, f: Ref) -> bool { vm.slot(f, "dialog") != usize::MAX && vm.get(f, "cid") == 0 && vm.get(f, "plain") == 0 }
/// The manager of the fragments inside an activity or another fragment.
pub fn manager(vm: &mut Vm, owner: Ref) -> Ref {
    let m = r(vm.get(owner, "fm"));
    if m != 0 { return m }
    let m = vm.new("azz/Fragments", Data::None);
    for n in ["list", "back", "wait", "heard", "results"] { let l = vm.list_of(vec![]); vm.set(m, n, l as u64) }
    vm.set(m, "owner", owner as u64);
    vm.set(owner, "fm", m as u64);
    m
}
fn has(vm: &Vm, owner: Ref) -> Ref { r(vm.get(owner, "fm")) }
fn all(vm: &mut Vm, m: Ref, n: &str) -> Vec<Ref> { if m == 0 { return vec![] } let l = vm.get(m, n); util::list(vm, l).clone() }
/// How far the fragments of a manager may go now.
fn level(vm: &mut Vm, m: Ref) -> u64 { let w = r(vm.get(m, "owner")); let s = vm.get(w, "state"); if vm.is(w, F) { s } else { match s { 1 => 2, 2 => 3, 3 => 4, _ => 0 } } }
fn activity(vm: &mut Vm, f: Ref) -> Ref { r(vm.get(f, "ctx")) }
fn life(vm: &mut Vm, f: Ref, ev: &str, view: bool) -> Done { app::life(vm, f, ev)?; let o = r(vm.get(f, "vlife")); if view && o != 0 { let s = match ev { "ON_CREATE" | "ON_STOP" => 1, "ON_START" | "ON_PAUSE" => 2, "ON_RESUME" => 3, _ => 4 }; vm.set(o, "state", s); app::life(vm, o, ev)? } Ok(()) }

/// Take a fragment to a stage, one step at a time, calling what Android calls on the way.
fn go(vm: &mut Vm, f: Ref, to: u64) -> Done {
    let to = if vm.get(f, "max") != 0 { to.min(vm.get(f, "max")) } else { to };
    loop {
        let s = stage_of(vm, f);
        if s == to { return Ok(()) }
        if s < to {
            match s {
                0 => { let a = activity(vm, f); vm.set(f, "state", 1); vm.call(f, "onAttach(Landroid/content/Context;)V", &[a as u64])?; vm.call(f, "onCreate(Landroid/os/Bundle;)V", &[0])?; life(vm, f, "ON_CREATE", false)? }
                1 => { if vm.get(f, "off") != 0 { return Ok(()) } vm.set(f, "state", 2); make_view(vm, f)? }
                2 => { vm.set(f, "state", 3); vm.call(f, "onStart()V", &[])?; life(vm, f, "ON_START", true)?; let d = r(vm.get(f, "dialog")); if d != 0 && is_dialog(vm, f) { vm.call(d, "show()V", &[])?; } }
                _ => { vm.set(f, "state", 4); vm.call(f, "onResume()V", &[])?; life(vm, f, "ON_RESUME", true)?; if vm.get(f, "menu") != 0 { let a = activity(vm, f); if vm.get(a, "state") == 3 { app::refresh_menu(vm, a)? } } }
            }
            // The fragment may have been taken away by its own code.
            let k = has(vm, f);
            if k != 0 { settle(vm, k)? }
        } else {
            let down = s - 1;
            let k = has(vm, f);
            if k != 0 { for c in all(vm, k, "list").into_iter().rev() { let t = stage_of(vm, c).min(if down == 1 { 0 } else { down }); go(vm, c, t)? } }
            match s {
                4 => { life(vm, f, "ON_PAUSE", true)?; vm.set(f, "state", 3); vm.call(f, "onPause()V", &[])?; }
                3 => { life(vm, f, "ON_STOP", true)?; vm.set(f, "state", 2); vm.call(f, "onStop()V", &[])?; }
                2 => {
                    let o = r(vm.get(f, "vlife"));
                    if o != 0 { app::life(vm, o, "ON_DESTROY")?; vm.set(o, "state", 4) }
                    vm.set(f, "state", 1);
                    vm.call(f, "onDestroyView()V", &[])?;
                    let v = r(vm.get(f, "view"));
                    if v != 0 && vw(vm, v).parent != 0 { remove_view(vm, v)? }
                    for n in ["view", "vlife"] { vm.set(f, n, 0) }
                    if vm.slot(f, "dialog") != usize::MAX { let d = r(vm.get(f, "dialog")); if d != 0 { vm.set(d, "gone", 0); dialog::dismiss(vm, d)?; vm.set(f, "dialog", 0) } }
                }
                _ => {
                    life(vm, f, "ON_DESTROY", false)?;
                    vm.set(f, "state", 0);
                    vm.call(f, "onDestroy()V", &[])?;
                    let ms = r(vm.get(f, "models"));
                    if ms != 0 { vm.call(ms, "clear()V", &[])?; vm.set(f, "models", 0) }
                    vm.call(f, "onDetach()V", &[])?;
                    vm.set(f, "life", 0);
                    vm.set(f, "ctx", 0);
                }
            }
        }
    }
}
fn container(vm: &mut Vm, f: Ref) -> Ref {
    let c = r(vm.get(f, "box"));
    if c != 0 { return c }
    let id = vm.get(f, "cid") as i32;
    if id == 0 { return 0 }
    let w = r(vm.get(r(vm.get(f, "fm_in")), "owner"));
    let root = if vm.is(w, F) { r(vm.get(w, "view")) } else { r(vm.get(w, "root")) };
    find(vm, root, id)
}
fn make_view(vm: &mut Vm, f: Ref) -> Done {
    let a = activity(vm, f);
    let inf = vm.new("android/view/LayoutInflater", Data::None);
    vm.set(inf, "ctx", a as u64);
    let dlg = is_dialog(vm, f);
    if dlg {
        let d = r(vm.call(f, "onCreateDialog(Landroid/os/Bundle;)Landroid/app/Dialog;", &[0])?);
        vm.set(f, "dialog", d as u64);
        let l = vm.new("azz/FragDialog", Data::None);
        vm.set(l, "f", f as u64);
        if d != 0 { vm.set(d, "gone", l as u64); vm.set(d, "cancelL", l as u64); let y = vm.get(f, "fixed"); if y != 0 { vm.set(d, "fixed", 1) } }
    }
    let c = container(vm, f);
    if c == 0 && !dlg && vm.get(f, "cid") != 0 { let m = format!("No view found for id 0x{:x} for fragment {}", vm.get(f, "cid") as u32, vm.class_name(f)); return Err(vm.throw("java/lang/IllegalArgumentException", &m)) }
    let o = vm.new("azz/ViewOwner", Data::None);
    for (n, v) in [("f", f as u64), ("state", 1)] { vm.set(o, n, v) }
    vm.set(f, "vlife", o as u64);
    let v = r(vm.call(f, "onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;", &[inf as u64, c as u64, 0])?);
    vm.set(f, "view", v as u64);
    if v != 0 {
        vw(vm, v).tags.retain(|t| t.0 != -80);
        vw(vm, v).tags.push((-80, f));
        if dlg { let d = r(vm.get(f, "dialog")); if d != 0 && vw(vm, v).parent == 0 { vm.call(d, "setContentView(Landroid/view/View;)V", &[v as u64])?; } }
        else if c != 0 && vw(vm, v).parent == 0 {
            if vw(vm, v).lp == 0 { let k = lp_class(vm, c); let p = new_lp(vm, k, -1, -1); vw(vm, v).lp = p }
            add_view(vm, c, v, -1, 0)?;
        }
        if vm.get(f, "hidden") != 0 { vw(vm, v).vis = 8 }
        // Models and lifecycles are looked up through the view, too.
        vm.call(f, "onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V", &[v as u64, 0])?;
    }
    vm.call(f, "onActivityCreated(Landroid/os/Bundle;)V", &[0])?;
    vm.call(f, "onViewStateRestored(Landroid/os/Bundle;)V", &[0])?;
    let o = r(vm.get(f, "vlife"));
    if o != 0 { app::life(vm, o, "ON_CREATE")? }
    Ok(())
}
/// Bring every fragment of a manager to where it may be.
fn settle(vm: &mut Vm, m: Ref) -> Done { let t = level(vm, m); for f in all(vm, m, "list") { let s = stage_of(vm, f); if s < t { go(vm, f, t)? } else if s > t { go(vm, f, t.max(if vm.get(f, "off") != 0 { 1 } else { 0 }))? } } Ok(()) }
/// The activity has moved on.
pub fn stage(vm: &mut Vm, a: Ref, to: u64) -> Done {
    let m = has(vm, a);
    if m == 0 { return Ok(()) }
    run_waiting(vm, m)?;
    let t = match to { 1 => 2, 2 => 3, 3 => 4, _ => 0 };
    for f in all(vm, m, "list") { if t != 0 || stage_of(vm, f) > 0 { go(vm, f, t)? } }
    Ok(())
}
fn attach(vm: &mut Vm, m: Ref, f: Ref, id: i32, tag: Ref) -> Done {
    let w = r(vm.get(m, "owner"));
    let part = vm.is(w, F);
    let a = if part { r(vm.get(w, "ctx")) } else { w };
    for (n, v) in [("ctx", a as u64), ("fm_in", m as u64), ("parent", if part { w as u64 } else { 0 }), ("cid", id as u32 as u64), ("added", 1), ("off", 0)] { vm.set(f, n, v) }
    if tag != 0 { vm.set(f, "tag", tag as u64) }
    let l = vm.get(m, "list");
    let l = util::list(vm, l);
    if !l.contains(&f) { l.push(f) }
    Ok(())
}
fn detach(vm: &mut Vm, m: Ref, f: Ref, keep: bool) -> Done { let l = vm.get(m, "list"); util::list(vm, l).retain(|x| *x != f); vm.set(f, "added", 0); let s = stage_of(vm, f); go(vm, f, if keep { s.min(1) } else { 0 }) }

// ---- transactions ------------------------------------------------------------------------------

fn op(vm: &mut Vm, k: u64, id: u64, f: Ref, tag: u64) -> Ref { let x = vm.new("azz/FragOp", Data::None); for (n, v) in [("k", k), ("id", id), ("f", f as u64), ("tag", tag)] { vm.set(x, n, v) } x }
const ADD: u64 = 1; const REMOVE: u64 = 2; const REPLACE: u64 = 3; const HIDE: u64 = 4; const SHOW: u64 = 5; const DETACH: u64 = 6; const ATTACH: u64 = 7; const AFTER: u64 = 8; const FIRST: u64 = 9; const MAX: u64 = 10;
/// Do the changes of a transaction. The answer is what undoes them.
fn apply(vm: &mut Vm, m: Ref, ops: Vec<Ref>, keep: bool) -> Result<Vec<Ref>, Stop> {
    let (mut undo, mut after) = (vec![], vec![]);
    for x in ops {
        let (k, id, f, tag) = (vm.get(x, "k"), vm.get(x, "id"), r(vm.get(x, "f")), vm.get(x, "tag"));
        match k {
            ADD | REPLACE => {
                if k == REPLACE { for g in all(vm, m, "list") { if g != f && vm.get(g, "cid") as i32 == id as i32 && id != 0 { let t = vm.get(g, "tag"); undo.push(op(vm, ADD, id, g, t)); detach(vm, m, g, keep)? } } }
                attach(vm, m, f, id as i32, r(tag))?;
                undo.push(op(vm, REMOVE, id, f, tag));
            }
            REMOVE => if vm.get(f, "added") != 0 { let (i, t) = (vm.get(f, "cid"), vm.get(f, "tag")); let m = r(vm.get(f, "fm_in")); undo.push(op(vm, ADD, i, f, t)); detach(vm, m, f, keep)? },
            HIDE | SHOW => { let h = k == HIDE; if (vm.get(f, "hidden") != 0) != h { vm.set(f, "hidden", h as u64); let v = r(vm.get(f, "view")); if v != 0 { vw(vm, v).vis = if h { 8 } else { 0 }; relayout(vm) } vm.call(f, "onHiddenChanged(Z)V", &[h as u64])?; undo.push(op(vm, if h { SHOW } else { HIDE }, 0, f, 0)) } }
            DETACH => { vm.set(f, "off", 1); let s = stage_of(vm, f); go(vm, f, s.min(1))?; undo.push(op(vm, ATTACH, 0, f, 0)) }
            ATTACH => { vm.set(f, "off", 0); undo.push(op(vm, DETACH, 0, f, 0)) }
            AFTER => after.push(f),
            FIRST => { let old = r(vm.get(m, "first")); vm.set(m, "first", f as u64); undo.push(op(vm, FIRST, 0, old, 0)) }
            MAX => vm.set(f, "max", id),
            _ => {}
        }
    }
    settle(vm, m)?;
    for x in after { vm.call(x, RUN, &[])?; }
    undo.reverse();
    Ok(undo)
}
fn perform(vm: &mut Vm, t: Ref) -> Done {
    let m = r(vm.get(t, "fm"));
    let w = r(vm.get(m, "owner"));
    if vm.get(w, "state") == 0 || (!vm.is(w, F) && vm.get(w, "state") >= 4) { return Ok(()) }
    let ops = { let l = vm.get(t, "ops"); util::list(vm, l).clone() };
    let keep = vm.get(t, "back") != 0;
    let undo = apply(vm, m, ops, keep)?;
    if keep { let u = vm.list_of(undo); let n = vm.get(t, "name"); let e = vm.new("azz/BackEntry", Data::None); let l = vm.get(m, "back"); let i = util::list(vm, l).len(); for (k, v) in [("undo", u as u64), ("name", n), ("id", i as u64)] { vm.set(e, k, v) } util::list(vm, l).push(e); changed(vm, m)? }
    Ok(())
}
fn changed(vm: &mut Vm, m: Ref) -> Done { for l in all(vm, m, "heard") { vm.call(l, "onBackStackChanged()V", &[])?; } Ok(()) }
fn run_waiting(vm: &mut Vm, m: Ref) -> Done { loop { let l = vm.get(m, "wait"); let l = util::list(vm, l); if l.is_empty() { return Ok(()) } let t = l.remove(0); if vm.is(t, "azz/PopLater") { let (n, i, inc) = (r(vm.get(t, "name")), vm.get(t, "id") as i32, vm.get(t, "inc") != 0); pop_to(vm, m, n, i, inc)?; } else { perform(vm, t)? } } }
fn commit(vm: &mut Vm, t: Ref, now: bool) -> R {
    let m = r(vm.get(t, "fm"));
    if now { perform(vm, t)? } else { let l = vm.get(m, "wait"); util::list(vm, l).push(t); let s = vm.str("run()V"); later(vm, Job::Call, [m as u64, s as u64, 0, 0], 0); }
    i(if vm.get(t, "back") != 0 { let l = vm.get(m, "back"); util::list(vm, l).len() as i32 } else { -1 })
}
/// Undo entries of the back stack: the last one, or down to the one with a name or number.
fn pop_to(vm: &mut Vm, m: Ref, name: Ref, id: i32, inclusive: bool) -> Result<bool, Stop> {
    let l = all(vm, m, "back");
    if l.is_empty() { return Ok(false) }
    let mut at = l.len() - 1;
    if name != 0 || id >= 0 {
        let mut f = None;
        for (i, e) in l.iter().enumerate().rev() { let n = r(vm.get(*e, "name")); if (name != 0 && n != 0 && vm.s(n) == vm.s(name)) || (id >= 0 && i as i32 == id) { f = Some(i); break } }
        let Some(f) = f else { return Ok(false) };
        at = if inclusive { f } else { f + 1 };
    }
    if at >= l.len() { return Ok(false) }
    for e in l[at..].iter().rev() { let b = vm.get(m, "back"); util::list(vm, b).retain(|x| x != e); let u = vm.get(*e, "undo"); let u = util::list(vm, u).clone(); apply(vm, m, u, false)?; }
    changed(vm, m)?;
    Ok(true)
}
/// Back: undo the last change of the innermost manager that has one.
pub fn pop(vm: &mut Vm, a: Ref) -> Result<bool, Stop> {
    let m = has(vm, a);
    if m == 0 { return Ok(false) }
    run_waiting(vm, m)?;
    let first = r(vm.get(m, "first"));
    if first != 0 && pop(vm, first)? { return Ok(true) }
    pop_to(vm, m, 0, -1, false)
}

// ---- for layouts, pages and menus --------------------------------------------------------------

fn owner_of(vm: &mut Vm, ctx: Ref) -> Ref { if ctx == 0 { return app::context(vm) } if vm.is(ctx, F) || vm.is(ctx, "android/app/Activity") { ctx } else if vm.is(ctx, "azz/Fragments") { r(vm.get(ctx, "owner")) } else { base_activity(vm, ctx) } }
/// Put a fragment into a view of its own and return its view.
pub fn show(vm: &mut Vm, ctx: Ref, f: Ref, c: Ref) -> Result<Ref, Stop> { let w = owner_of(vm, ctx); let m = manager(vm, w); let id = vw(vm, c).id; attach(vm, m, f, id, 0)?; vm.set(f, "box", c as u64); if vm.get(f, "cid") == 0 { vm.set(f, "cid", u32::MAX as u64) } let t = level(vm, m); go(vm, f, t)?; Ok(r(vm.get(f, "view"))) }
pub fn remove(vm: &mut Vm, f: Ref) -> Done { let m = r(vm.get(f, "fm_in")); if m == 0 { return Ok(()) } detach(vm, m, f, false)?; vm.set(f, "box", 0); Ok(()) }
fn make(vm: &mut Vm, name: &str) -> Result<Ref, Stop> { let n = if name.starts_with('.') { vm.ui.full_name(name) } else { name.to_string() }; let d = format!("L{};", n.replace('.', "/")); if !vm.known(&d) { return Err(vm.throw("androidx/fragment/app/Fragment$InstantiationException", &format!("Unable to instantiate fragment {n}: make sure class name exists"))) } let c = vm.class(&d); vm.construct(c, "<init>()V", &[]) }
/// A fragment named in a layout.
pub fn layout_fragment(vm: &mut Vm, ctx: Ref, n: &Node, parent: Ref) -> Done {
    let c = vm.new("android/widget/FrameLayout", Data::None);
    vw(vm, c).ctx = ctx;
    if let Some(a) = n.attr("id") { vw(vm, c).id = a.val.data as i32 }
    let p = inflate::params(vm, parent, &n.attrs)?;
    add_view(vm, parent, c, -1, p)?;
    let Some(name) = n.attr("name").or(n.attr("class")).and_then(|a| vm.ui.attr_text(a)) else { return Ok(()) };
    let tag = n.attr("tag").and_then(|a| vm.ui.attr_text(a));
    let f = fragment_new(vm, ctx, &name, c)?;
    if let Some(t) = tag { let t = vm.str(&t); vm.set(f, "tag", t as u64) }
    Ok(())
}
fn fragment_new(vm: &mut Vm, ctx: Ref, name: &str, c: Ref) -> Result<Ref, Stop> {
    let w = owner_of(vm, ctx);
    let id = vw(vm, c).id;
    let m = manager(vm, w);
    if let Some(f) = all(vm, m, "list").into_iter().find(|f| vm.get(*f, "cid") as i32 == id && id > 0) { return Ok(f) }
    let f = make(vm, name)?;
    show(vm, w, f, c)?;
    Ok(f)
}
pub fn fragment_in(vm: &mut Vm, ctx: Ref, name: &str, c: Ref) -> Done { fragment_new(vm, ctx, name, c).map(|_| ()) }
fn live(vm: &mut Vm, a: Ref, o: &mut Vec<Ref>) { let m = has(vm, a); for f in all(vm, m, "list") { if vm.get(f, "hidden") == 0 && stage_of(vm, f) >= 2 { o.push(f); live(vm, f, o) } } }
/// Let the fragments add to the activity's menu.
pub fn menus(vm: &mut Vm, a: Ref, menu: Ref) -> Result<bool, Stop> { if !vm.is(a, "android/app/Activity") { return Ok(false) } let mut l = vec![]; live(vm, a, &mut l); let mut any = false; for f in l { if vm.get(f, "menu") != 0 { let i = app::menu_inflater(vm, a); vm.call(f, "onCreateOptionsMenu(Landroid/view/Menu;Landroid/view/MenuInflater;)V", &[menu as u64, i as u64])?; vm.call(f, "onPrepareOptionsMenu(Landroid/view/Menu;)V", &[menu as u64])?; any = true } } Ok(any) }
fn ask_all(vm: &mut Vm, a: Ref, it: Ref, sig: &str, menu: bool) -> Result<bool, Stop> { if vm.slot(a, "fm") == usize::MAX { return Ok(false) } let mut l = vec![]; live(vm, a, &mut l); for f in l { if (!menu || vm.get(f, "menu") != 0) && vm.call(f, sig, &[it as u64])? != 0 { return Ok(true) } } Ok(false) }
pub fn menu_click(vm: &mut Vm, a: Ref, it: Ref) -> Result<bool, Stop> { ask_all(vm, a, it, "onOptionsItemSelected(Landroid/view/MenuItem;)Z", true) }
pub fn context_click(vm: &mut Vm, a: Ref, it: Ref) -> Result<bool, Stop> { ask_all(vm, a, it, "onContextItemSelected(Landroid/view/MenuItem;)Z", false) }

// ---- the classes -------------------------------------------------------------------------------

fn need(vm: &mut Vm, f: u64, n: &str, what: &str) -> R { let v = vm.get(r(f), n); if v != 0 { return Ok(v) } let m = format!("Fragment {} {what}", vm.class_name(r(f))); Err(vm.throw("java/lang/IllegalStateException", &m)) }
fn via(vm: &mut Vm, a: &[u64], sig: &str) -> R { let c = r(need(vm, a[0], "ctx", "not attached to a context.")?); vm.call(c, sig, &a[1..]) }
fn give(vm: &mut Vm, m: Ref, key: Ref, b: u64) -> Done { let l = vm.get(m, "results"); for x in util::list(vm, l).clone() { let k = r(vm.get(x, "tag")); if vm.s(k) == vm.s(key) && vm.is(x, "azz/FragOp") && vm.get(x, "k") == 1 { let c = r(vm.get(x, "f")); vm.call(c, "onFragmentResult(Ljava/lang/String;Landroid/os/Bundle;)V", &[key as u64, b])?; return Ok(()) } } let e = op(vm, 0, b, 0, key as u64); vm.set(e, "f", b); util::list(vm, l).push(e); Ok(()) }
fn hear(vm: &mut Vm, m: Ref, key: Ref, l_: Ref) -> Done { let e = op(vm, 1, 0, l_, key as u64); let l = vm.get(m, "results"); let old = util::list(vm, l).clone(); let mut keep = vec![]; let mut got = vec![]; for x in old { let k = r(vm.get(x, "tag")); if vm.s(k) != vm.s(key) { keep.push(x) } else if vm.get(x, "k") == 0 { got.push(vm.get(x, "f")) } } keep.push(e); *util::list(vm, l) = keep; for b in got { vm.call(l_, "onFragmentResult(Ljava/lang/String;Landroid/os/Bundle;)V", &[key as u64, b])?; } Ok(()) }
macro_rules! gf_ { ($f:literal) => { |vm, a, _| Ok(vm.get(r(a[0]), $f)) } }
macro_rules! sf { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); NOTHING } } }
const NO: Native = |_, _, _| NOTHING;
const NOZ: Native = |_, _, _| z(false);
const FRAGMENT: &[M] = &[
    ("<init>", |vm, a, m| { if m.argc() == 1 { vm.set(r(a[0]), "layout", a[1]) } NOTHING }), ("onAttach", |vm, a, m| { if m.p(0) == "Landroid/content/Context;" && vm.overrides(r(a[0]), "onAttach(Landroid/app/Activity;)V").is_some() { vm.call(r(a[0]), "onAttach(Landroid/app/Activity;)V", &a[1..2])?; } NOTHING }), ("onCreate", NO), ("onCreateView", |vm, a, _| { let l = vm.get(r(a[0]), "layout") as u32; if l == 0 { return NOTHING } let c = r(vm.get(r(a[1]), "ctx")); o(inflate::layout(vm, c, l, r(a[2]), false)?) }), ("onViewCreated", NO), ("onActivityCreated", NO), ("onViewStateRestored", NO), ("onStart", NO), ("onResume", NO), ("onPause", NO), ("onStop", NO), ("onDestroyView", NO), ("onDestroy", NO), ("onDetach", NO), ("onHiddenChanged", NO), ("onSaveInstanceState", NO), ("onLowMemory", NO), ("onConfigurationChanged", NO), ("onActivityResult", NO), ("onRequestPermissionsResult", NO), ("onAttachFragment", NO), ("onInflate", NO), ("onCreateOptionsMenu", NO), ("onPrepareOptionsMenu", NO), ("onOptionsItemSelected", NOZ), ("onContextItemSelected", NOZ), ("onCreateContextMenu", NO), ("onDestroyOptionsMenu", NO), ("onCreateAnimation", NO), ("onCreateAnimator", NO), ("onPrimaryNavigationFragmentChanged", NO), ("onMultiWindowModeChanged", NO), ("onPictureInPictureModeChanged", NO), ("onGetLayoutInflater", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); let c = vm.get(r(a[0]), "ctx"); vm.set(l, "ctx", c); o(l) }),
    ("getActivity", gf_!("ctx")), ("getContext", gf_!("ctx")), ("getHost", gf_!("ctx")), ("requireActivity", |vm, a, _| need(vm, a[0], "ctx", "not attached to an activity.")), ("requireContext", |vm, a, _| need(vm, a[0], "ctx", "not attached to a context.")), ("requireHost", |vm, a, _| need(vm, a[0], "ctx", "not attached to a host.")), ("getView", gf_!("view")), ("requireView", |vm, a, _| need(vm, a[0], "view", "did not return a View from onCreateView() or this was called before onCreateView().")), ("getArguments", gf_!("args")), ("setArguments", sf!("args")), ("requireArguments", |vm, a, _| need(vm, a[0], "args", "does not have any arguments.")), ("getTag", gf_!("tag")), ("getId", |vm, a, _| i(vm.get(r(a[0]), "cid") as i32)),
    ("getString", |vm, a, m| via(vm, a, if m.argc() > 1 { "getString(I[Ljava/lang/Object;)Ljava/lang/String;" } else { "getString(I)Ljava/lang/String;" })), ("getText", |vm, a, _| via(vm, a, "getText(I)Ljava/lang/CharSequence;")), ("getResources", |vm, a, _| via(vm, a, "getResources()Landroid/content/res/Resources;")), ("getLayoutInflater", |vm, a, m| { let l = vm.new("android/view/LayoutInflater", Data::None); let _ = m; let c = vm.get(r(a[0]), "ctx"); vm.set(l, "ctx", c); o(l) }),
    ("getChildFragmentManager", |vm, a, _| o(manager(vm, r(a[0])))), ("getParentFragmentManager", |vm, a, _| need(vm, a[0], "fm_in", "not associated with a fragment manager.")), ("requireFragmentManager", |vm, a, _| need(vm, a[0], "fm_in", "not associated with a fragment manager.")), ("getFragmentManager", gf_!("fm_in")), ("getParentFragment", gf_!("parent")), ("requireParentFragment", |vm, a, _| need(vm, a[0], "parent", "is not a child Fragment.")),
    ("isAdded", |vm, a, _| z(vm.get(r(a[0]), "added") != 0 && vm.get(r(a[0]), "ctx") != 0)), ("isDetached", |vm, a, _| z(vm.get(r(a[0]), "off") != 0)), ("isRemoving", |vm, a, _| z(vm.get(r(a[0]), "added") == 0)), ("isHidden", |vm, a, _| z(vm.get(r(a[0]), "hidden") != 0)), ("isResumed", |vm, a, _| z(stage_of(vm, r(a[0])) == 4)), ("isInLayout", NOZ), ("isStateSaved", NOZ), ("isVisible", |vm, a, _| { let f = r(a[0]); let v = r(vm.get(f, "view")); z(vm.get(f, "added") != 0 && vm.get(f, "hidden") == 0 && v != 0 && vw(vm, v).attached && vw(vm, v).vis == 0) }),
    ("setHasOptionsMenu", |vm, a, _| { let f = r(a[0]); vm.set(f, "menu", a[1]); let c = activity(vm, f); if stage_of(vm, f) == 4 && vm.get(c, "state") == 3 { app::refresh_menu(vm, c)? } NOTHING }), ("hasOptionsMenu", |vm, a, _| z(vm.get(r(a[0]), "menu") != 0)), ("setMenuVisibility", NO), ("setRetainInstance", NO), ("getRetainInstance", NOZ), ("setUserVisibleHint", sf!("hint")), ("getUserVisibleHint", |vm, a, _| z(vm.get(r(a[0]), "hint") != 0)), ("setTargetFragment", |vm, a, _| { vm.set(r(a[0]), "target", a[1]); vm.set(r(a[0]), "tcode", a[2]); NOTHING }), ("getTargetFragment", gf_!("target")), ("getTargetRequestCode", |vm, a, _| i(vm.get(r(a[0]), "tcode") as i32)), ("setInitialSavedState", NO),
    ("startActivity", |vm, a, _| { let c = r(need(vm, a[0], "ctx", "not attached to Activity")?); app::start_activity(vm, c, r(a[1]), -1)?; NOTHING }), ("startActivityForResult", |vm, a, _| { let c = r(need(vm, a[0], "ctx", "not attached to Activity")?); let q = r(app::register_ask(vm, c, 0, r(a[0]))?); vm.set(q, "code", a[2]); let n = 0x10000 + vm.get(q, "n") as i32; app::start_activity(vm, c, r(a[1]), n)?; NOTHING }), ("requestPermissions", |vm, a, _| { later(vm, Job::Granted, [a[0], a[1], a[2], 0], 0); NOTHING }), ("shouldShowRequestPermissionRationale", NOZ), ("registerForActivityResult", |vm, a, m| { let c = r(vm.get(r(a[0]), "ctx")); let c = if c != 0 { c } else { app::context(vm) }; app::register_ask(vm, c, r(a[1]), r(a[m.argc()])) }), ("registerForContextMenu", |vm, a, _| { let v = r(a[1]); on(vm, v, "context", r(a[0])); vw(vm, v).long = true; NOTHING }), ("unregisterForContextMenu", |vm, a, _| { on(vm, r(a[1]), "context", 0); NOTHING }),
    ("getLifecycle", |vm, a, _| { let s = match stage_of(vm, r(a[0])) { 0 => 0, 1 | 2 => 1, 3 => 2, _ => 3 }; o(app::lifecycle(vm, r(a[0]), s)?) }), ("getViewLifecycleOwner", |vm, a, _| { let v = vm.get(r(a[0]), "vlife"); if v == 0 { return Err(vm.throw("java/lang/IllegalStateException", "Can't access the Fragment View's LifecycleOwner when getView() is null i.e., before onCreateView() or after onDestroyView()")) } Ok(v) }), ("getViewModelStore", |vm, a, _| o(app::view_models(vm, r(a[0]))?)), ("getDefaultViewModelProviderFactory", |vm, _, _| o(app::model_factory(vm)?)), ("getSavedStateRegistry", NO),
    ("setEnterTransition", NO), ("setExitTransition", NO), ("setReenterTransition", NO), ("setReturnTransition", NO), ("setSharedElementEnterTransition", NO), ("setSharedElementReturnTransition", NO), ("postponeEnterTransition", NO), ("startPostponedEnterTransition", NO), ("setAllowEnterTransitionOverlap", NO), ("setAllowReturnTransitionOverlap", NO),
    ("instantiate", |vm, a, m| { let n = vm.s(r(a[1])); let f = make(vm, &n)?; if m.argc() > 2 { vm.set(f, "args", a[2]) } o(f) }), ("getListView", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); o(find(vm, v, 0x0102000a)) }),
];
const DIALOG: &[M] = &[
    ("onCreateDialog", |vm, a, _| { let c = r(vm.get(r(a[0]), "ctx")); let n = if vm.is(r(a[0]), "com/google/android/material/bottomsheet/BottomSheetDialogFragment") { "com/google/android/material/bottomsheet/BottomSheetDialog" } else { "androidx/appcompat/app/AppCompatDialog" }; let d = vm.new(n, Data::None); vm.set(d, "ctx", c as u64); let t = vm.get(r(a[0]), "theme"); vm.set(d, "theme", t); o(d) }), ("getDialog", gf_!("dialog")), ("requireDialog", |vm, a, _| need(vm, a[0], "dialog", "does not have a Dialog.")), ("getTheme", |vm, a, _| i(vm.get(r(a[0]), "theme") as i32)), ("setStyle", |vm, a, _| { vm.set(r(a[0]), "theme", a[2]); NOTHING }), ("setShowsDialog", |vm, a, _| { vm.set(r(a[0]), "plain", (a[1] == 0) as u64); NOTHING }), ("getShowsDialog", |vm, a, _| z(is_dialog(vm, r(a[0])))), ("setCancelable", |vm, a, _| { vm.set(r(a[0]), "fixed", (a[1] == 0) as u64); let d = r(vm.get(r(a[0]), "dialog")); if d != 0 { vm.call(d, "setCancelable(Z)V", &a[1..2])?; } NOTHING }), ("isCancelable", |vm, a, _| z(vm.get(r(a[0]), "fixed") == 0)),
    ("show", |vm, a, m| { if m.p(0).ends_with("FragmentTransaction;") { let x = op(vm, ADD, 0, r(a[0]), a[2]); let l = vm.get(r(a[1]), "ops"); util::list(vm, l).push(x); return commit(vm, r(a[1]), false) } let t = begin(vm, r(a[1])); let x = op(vm, ADD, 0, r(a[0]), a[2]); let l = vm.get(t, "ops"); util::list(vm, l).push(x); commit(vm, t, false)?; NOTHING }), ("showNow", |vm, a, _| { let t = begin(vm, r(a[1])); let x = op(vm, ADD, 0, r(a[0]), a[2]); let l = vm.get(t, "ops"); util::list(vm, l).push(x); commit(vm, t, true)?; NOTHING }), ("dismiss", |vm, a, _| { close(vm, r(a[0])); NOTHING }), ("dismissAllowingStateLoss", |vm, a, _| { close(vm, r(a[0])); NOTHING }), ("dismissNow", |vm, a, _| { remove(vm, r(a[0]))?; NOTHING }), ("onCancel", NO), ("onDismiss", NO),
];
fn close(vm: &mut Vm, f: Ref) { let m = r(vm.get(f, "fm_in")); if m == 0 { return } let d = r(vm.get(f, "dialog")); if d != 0 { let r = dialog::dismiss(vm, d); done(vm, r) } let t = begin(vm, m); let x = op(vm, REMOVE, 0, f, 0); let l = vm.get(t, "ops"); util::list(vm, l).push(x); let r = commit(vm, t, false); done(vm, r); }
fn begin(vm: &mut Vm, m: Ref) -> Ref { let t = vm.new("azz/Transaction", Data::None); vm.set(t, "fm", m as u64); let l = vm.list_of(vec![]); vm.set(t, "ops", l as u64); t }
fn put(vm: &mut Vm, t: u64, k: u64, id: u64, f: u64, tag: u64) -> R { let f = r(f); if f == 0 && k != FIRST { return Err(vm.npe("fragment")) } let x = op(vm, k, id, f, tag); let l = vm.get(r(t), "ops"); util::list(vm, l).push(x); Ok(t) }
fn put_view(vm: &mut Vm, a: &[u64], m: &Method, k: u64) -> R {
    let tag = if m.argc() >= 3 { a[3] } else { 0 };
    if m.p(0).ends_with("Fragment;") { return put(vm, a[0], k, 0, a[1], a[2]) }
    if m.p(1) == "Ljava/lang/Class;" { let c = match vm.d(r(a[2])) { Data::Class(c) => *c, _ => 0 }; let f = vm.construct(c, "<init>()V", &[])?; if m.argc() >= 3 { vm.set(f, "args", a[3]) } return put(vm, a[0], k, a[1], f as u64, if m.argc() >= 4 { a[4] } else { 0 }) }
    let id = if m.p(0) == "I" { a[1] } else { vw(vm, r(a[1])).id as u32 as u64 };
    put(vm, a[0], k, id, a[2], tag)
}
const SAME: Native = |_, a, _| Ok(a[0]);
const TRANSACTION: &[M] = &[
    ("add", |vm, a, m| put_view(vm, a, m, ADD)), ("replace", |vm, a, m| put_view(vm, a, m, REPLACE)), ("remove", |vm, a, _| put(vm, a[0], REMOVE, 0, a[1], 0)), ("hide", |vm, a, _| put(vm, a[0], HIDE, 0, a[1], 0)), ("show", |vm, a, _| put(vm, a[0], SHOW, 0, a[1], 0)), ("detach", |vm, a, _| put(vm, a[0], DETACH, 0, a[1], 0)), ("attach", |vm, a, _| put(vm, a[0], ATTACH, 0, a[1], 0)), ("runOnCommit", |vm, a, _| put(vm, a[0], AFTER, 0, a[1], 0)), ("setPrimaryNavigationFragment", |vm, a, _| put(vm, a[0], FIRST, 0, a[1], 0)), ("setMaxLifecycle", |vm, a, _| { let n = match ord(vm, a[2]) { 0 | 1 | 2 => 2, 3 => 3, _ => 4 }; put(vm, a[0], MAX, n, a[1], 0) }),
    ("addToBackStack", |vm, a, _| { vm.set(r(a[0]), "back", 1); vm.set(r(a[0]), "name", a[1]); Ok(a[0]) }), ("disallowAddToBackStack", SAME), ("isAddToBackStackAllowed", |_, _, _| z(true)), ("isEmpty", |vm, a, _| { let l = vm.get(r(a[0]), "ops"); z(util::list(vm, l).is_empty()) }), ("setCustomAnimations", SAME), ("setTransition", SAME), ("setTransitionStyle", SAME), ("setReorderingAllowed", SAME), ("setAllowOptimization", SAME), ("addSharedElement", SAME), ("setBreadCrumbTitle", SAME), ("setBreadCrumbShortTitle", SAME),
    ("commit", |vm, a, _| commit(vm, r(a[0]), false)), ("commitAllowingStateLoss", |vm, a, _| commit(vm, r(a[0]), false)), ("commitNow", |vm, a, _| { commit(vm, r(a[0]), true)?; NOTHING }), ("commitNowAllowingStateLoss", |vm, a, _| { commit(vm, r(a[0]), true)?; NOTHING }),
];
fn pop_later(vm: &mut Vm, a: &[u64], m: &Method, now: bool) -> R {
    let me = r(a[0]);
    let (n, id, inc) = match m.argc() { 0 => (0, -1, false), _ if m.p(0) == "I" => (0, a[1] as i32, m.argc() > 1 && a[2] & 1 != 0), _ => (r(a[1]), -1, a[2] & 1 != 0) };
    if now { run_waiting(vm, me)?; return z(pop_to(vm, me, n, id, inc)?) }
    let t = vm.new("azz/PopLater", Data::None);
    for (k, v) in [("name", n as u64), ("id", id as u32 as u64), ("inc", inc as u64)] { vm.set(t, k, v) }
    let l = vm.get(me, "wait");
    util::list(vm, l).push(t);
    let s = vm.str("run()V");
    later(vm, Job::Call, [a[0], s as u64, 0, 0], 0);
    NOTHING
}
fn seek(vm: &mut Vm, m: Ref, ok: &dyn Fn(&mut Vm, Ref) -> bool) -> Ref { for f in all(vm, m, "list").into_iter().rev() { if ok(vm, f) { return f } } 0 }
const MANAGER: &[M] = &[
    ("run", |vm, a, _| { run_waiting(vm, r(a[0]))?; NOTHING }), ("beginTransaction", |vm, a, _| o(begin(vm, r(a[0])))), ("executePendingTransactions", |vm, a, _| { run_waiting(vm, r(a[0]))?; z(true) }), ("findFragmentById", |vm, a, _| { let id = a[1] as i32; o(seek(vm, r(a[0]), &|vm, f| vm.get(f, "cid") as i32 == id)) }), ("findFragmentByTag", |vm, a, _| { let Some(t) = vm.opt(r(a[1])) else { return NOTHING }; o(seek(vm, r(a[0]), &|vm, f| vm.opt(r(vm.get(f, "tag"))).as_deref() == Some(&t))) }), ("getFragments", |vm, a, _| { let l = all(vm, r(a[0]), "list"); o(vm.list_of(l)) }), ("getBackStackEntryCount", |vm, a, _| i(all(vm, r(a[0]), "back").len() as i32)), ("getBackStackEntryAt", |vm, a, _| { let l = all(vm, r(a[0]), "back"); match l.get(a[1] as usize) { Some(e) => o(*e), None => Err(vm.throw("java/lang/IndexOutOfBoundsException", "")) } }),
    ("popBackStack", |vm, a, m| pop_later(vm, a, m, false)), ("popBackStackImmediate", |vm, a, m| pop_later(vm, a, m, true)), ("addOnBackStackChangedListener", |vm, a, _| { let l = vm.get(r(a[0]), "heard"); util::list(vm, l).push(r(a[1])); NOTHING }), ("removeOnBackStackChangedListener", |vm, a, _| { let l = vm.get(r(a[0]), "heard"); util::list(vm, l).retain(|x| *x != r(a[1])); NOTHING }), ("registerFragmentLifecycleCallbacks", NO), ("unregisterFragmentLifecycleCallbacks", NO), ("addFragmentOnAttachListener", NO), ("getPrimaryNavigationFragment", gf_!("first")), ("isStateSaved", NOZ), ("isDestroyed", |vm, a, _| { let w = r(vm.get(r(a[0]), "owner")); z(vm.get(w, "state") == 0 || (!vm.is(w, F) && vm.get(w, "state") == 4)) }), ("setFragmentFactory", NO), ("getFragmentFactory", |vm, _, _| o(single(vm, "androidx/fragment/app/FragmentFactory"))), ("saveFragmentInstanceState", NO), ("setFragmentResult", |vm, a, _| { give(vm, r(a[0]), r(a[1]), a[2])?; NOTHING }), ("setFragmentResultListener", |vm, a, _| { hear(vm, r(a[0]), r(a[1]), r(a[3]))?; NOTHING }), ("clearFragmentResult", NO), ("clearFragmentResultListener", |vm, a, _| { let l = vm.get(r(a[0]), "results"); let k = vm.s(r(a[1])); let old = util::list(vm, l).clone(); let keep = old.into_iter().filter(|x| { let t = r(vm.get(*x, "tag")); vm.s(t) != k }).collect(); *util::list(vm, l) = keep; NOTHING }), ("findFragment", |vm, a, _| { let mut v = r(a[0]); while v != 0 { if let Some(t) = vw(vm, v).tags.iter().find(|t| t.0 == -80) { return o(t.1) } v = vw(vm, v).parent } Err(vm.throw("java/lang/IllegalStateException", "View does not have a Fragment set")) }), ("enableDebugLogging", NO),
];

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    g.def(F, ob, "android/content/ComponentCallbacks2 android/view/View$OnCreateContextMenuListener androidx/lifecycle/LifecycleOwner androidx/lifecycle/ViewModelStoreOwner androidx/lifecycle/HasDefaultViewModelProviderFactory androidx/activity/result/ActivityResultCaller", "ctx fm fm_in parent args tag cid box view state hidden added off life vlife models menu target tcode layout max hint", FRAGMENT);
    g.def("androidx/fragment/app/Fragment", F, "", "", &[]);
    g.def("azz/ViewOwner", ob, "androidx/lifecycle/LifecycleOwner androidx/lifecycle/ViewModelStoreOwner androidx/lifecycle/HasDefaultViewModelProviderFactory", "f state life", &[("getLifecycle", |vm, a, _| { let s = vm.get(r(a[0]), "state"); o(app::lifecycle(vm, r(a[0]), s)?) }), ("getViewModelStore", |vm, a, _| { let f = r(vm.get(r(a[0]), "f")); o(app::view_models(vm, f)?) }), ("getDefaultViewModelProviderFactory", |vm, _, _| o(app::model_factory(vm)?))]);
    g.def("android/app/DialogFragment", F, "android/content/DialogInterface$OnCancelListener android/content/DialogInterface$OnDismissListener", "dialog theme plain fixed", DIALOG);
    g.def("androidx/fragment/app/DialogFragment", "androidx/fragment/app/Fragment", "android/content/DialogInterface$OnCancelListener android/content/DialogInterface$OnDismissListener", "dialog theme plain fixed", DIALOG);
    g.def("androidx/appcompat/app/AppCompatDialogFragment", "androidx/fragment/app/DialogFragment", "", "", &[]);
    g.def("com/google/android/material/bottomsheet/BottomSheetDialogFragment", "androidx/appcompat/app/AppCompatDialogFragment", "", "", &[]);
    g.def("azz/FragDialog", ob, "android/content/DialogInterface$OnCancelListener android/content/DialogInterface$OnDismissListener", "f", &[("onCancel", |vm, a, _| { let f = r(vm.get(r(a[0]), "f")); vm.call(f, "onCancel(Landroid/content/DialogInterface;)V", &a[1..2])?; NOTHING }), ("onDismiss", |vm, a, _| { let f = r(vm.get(r(a[0]), "f")); vm.call(f, "onDismiss(Landroid/content/DialogInterface;)V", &a[1..2])?; if vm.get(f, "added") != 0 { close(vm, f) } NOTHING })]);
    let lf: &[M] = &[("onCreateView", |vm, a, _| { let v = vm.new("android/widget/ListView", Data::None); let c = r(vm.get(r(a[1]), "ctx")); let w = vw(vm, v); (w.ctx, w.id) = (c, 0x0102000a); let k = vm.new("azz/ListTap", Data::None); vm.set(k, "f", a[0]); on(vm, v, "item", k); o(v) }), ("setListAdapter", |vm, a, _| { vm.set(r(a[0]), "adapter", a[1]); let v = r(vm.get(r(a[0]), "view")); if v != 0 { let v = find(vm, v, 0x0102000a); if v != 0 { list::set_adapter(vm, v, r(a[1]))? } } NOTHING }), ("getListAdapter", gf_!("adapter")), ("onListItemClick", NO), ("setListShown", NO), ("setEmptyText", NO), ("onViewCreated", |vm, a, _| { let v = find(vm, r(a[1]), 0x0102000a); let ad = r(vm.get(r(a[0]), "adapter")); if v != 0 { if ad != 0 { list::set_adapter(vm, v, ad)? } if listener(vm, v, "item") == 0 { let k = vm.new("azz/ListTap", Data::None); vm.set(k, "f", a[0]); on(vm, v, "item", k) } } NOTHING })];
    g.def("androidx/fragment/app/ListFragment", "androidx/fragment/app/Fragment", "", "adapter", lf);
    g.def("android/app/ListFragment", F, "", "adapter", lf);
    g.def("azz/ListTap", ob, "android/widget/AdapterView$OnItemClickListener", "f", &[("onItemClick", |vm, a, _| { let f = r(vm.get(r(a[0]), "f")); vm.call(f, "onListItemClick(Landroid/widget/ListView;Landroid/view/View;IJ)V", &a[1..5]) })]);
    g.def("androidx/fragment/app/FragmentFactory", ob, "", "", &[("<init>", NO), ("instantiate", |vm, a, _| { let n = vm.s(r(a[2])); o(make(vm, &n)?) }), ("loadFragmentClass", |vm, a, _| { let n = vm.s(r(a[1])); let c = vm.class(&format!("L{};", n.replace('.', "/"))); o(vm.class_object(c)) })]);
    g.def("android/app/FragmentTransaction", ob, "", "", TRANSACTION);
    g.def("androidx/fragment/app/FragmentTransaction", "android/app/FragmentTransaction", "", "", &[]);
    g.def("azz/Transaction", "androidx/fragment/app/FragmentTransaction", "", "fm ops back name", &[]);
    g.def("azz/FragOp", ob, "", "k id f tag", &[]);
    g.def("azz/PopLater", ob, "", "name id inc", &[]);
    g.iface("android/app/FragmentManager$BackStackEntry", "", &[]);
    g.iface("androidx/fragment/app/FragmentManager$BackStackEntry", "android/app/FragmentManager$BackStackEntry", &[]);
    g.def("azz/BackEntry", ob, "androidx/fragment/app/FragmentManager$BackStackEntry", "name id undo", &[("getName", gf_!("name")), ("getId", |vm, a, _| i(vm.get(r(a[0]), "id") as i32))]);
    g.def("android/app/FragmentManager", ob, "", "", MANAGER);
    g.def("androidx/fragment/app/FragmentManager", "android/app/FragmentManager", "", "", &[]);
    g.def("azz/Fragments", "androidx/fragment/app/FragmentManager", "", "owner list back wait heard results first", &[]);
    g.def("androidx/fragment/app/FragmentManager$FragmentLifecycleCallbacks", ob, "", "", &[("<init>", NO)]);
    g.add("androidx/fragment/app/FragmentContainerView", &[("getFragment", |vm, a, _| { let v = r(a[0]); let k = vw(vm, v).kids.first().copied().unwrap_or(0); if k == 0 { return NOTHING } o(vw(vm, k).tags.iter().find(|t| t.0 == -80).map_or(0, |t| t.1)) })]);
}
