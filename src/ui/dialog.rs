//! Dialogs, drop-down lists, menus, and everything else that opens above an activity.
use super::app::{base_activity, close_window, later, open_window, window_params, Job};
use super::drawable as dr;
use super::view::*;
use super::widget::*;
use super::*;
pub use super::fragment::{fragment_in, layout_fragment, remove as remove_fragment, show as show_fragment};

type Done = Result<(), Stop>;
type M = (&'static str, Native);
const WRAP: i32 = -2;
const FILL: i32 = -1;

// ---- building blocks ---------------------------------------------------------------------------

pub fn linear(vm: &mut Vm, ctx: Ref, down_: bool) -> Ref { let b = vm.new("android/widget/LinearLayout", Data::None); let w = vw(vm, b); w.ctx = ctx; if let Kind::Linear { down, .. } = &mut w.kind { *down = down_ } b }
pub fn lin(vm: &mut Vm, w: i32, h: i32, weight: f32) -> Ref { let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", w, h); vm.set(p, "weight", weight.to_bits() as u64); p }
pub fn ink(vm: &Vm, soft: bool) -> u32 { match (vm.ui.dark, soft) { (true, false) => 0xffffffff, (true, true) => 0xb3ffffff, (false, false) => 0xde000000, _ => 0x8a000000 } }
pub fn label(vm: &mut Vm, ctx: Ref, s: Ref, size: f32, color: u32) -> Result<Ref, Stop> { let v = new_text(vm, ctx, ""); set_text(vm, v, s, false)?; let d = vm.ui.density; if let Some(t) = text(vm, v) { t.size = size * d; t.color = dr::plain(color) } Ok(v) }
/// The surface that dialogs and menus are drawn on.
pub fn card(vm: &mut Vm, radius: f32) -> Ref { let c = vm.ui.themed("colorBackgroundFloating").filter(|c| c.is_color()).map_or(if vm.ui.dark { 0xff424242 } else { 0xffffffff }, |c| c.data); let q = radius * vm.ui.density; dr::make(vm, dr::Kind::Shape(Box::new(dr::ShapeInfo { color: Some(dr::plain(c)), radii: [q; 4], ..Default::default() }))) }
fn pad(vm: &mut Vm, v: Ref, l: f32, t: f32, rt: f32, b: f32) { let d = vm.ui.density; vw(vm, v).pad = ((l * d) as i32, (t * d) as i32, (rt * d) as i32, (b * d) as i32) }
fn button(vm: &mut Vm, ctx: Ref, s: Ref) -> Result<Ref, Stop> { let v = vm.new("android/widget/Button", Data::None); vw(vm, v).ctx = ctx; set_text(vm, v, s, false)?; let (d, c) = (vm.ui.density, vm.ui.accent); if let Some(t) = text(vm, v) { t.size = 14.0 * d; t.color = dr::plain(c); t.face.bold = true; t.gravity = 0x11 } let w = vw(vm, v); (w.click, w.focus, w.bg, w.min_h, w.min_w) = (true, true, 0, (40.0 * d) as i32, (64.0 * d) as i32); pad(vm, v, 12.0, 0.0, 12.0, 0.0); Ok(v) }
fn arg_text(vm: &mut Vm, x: u64, m: &Method, k: usize) -> Ref { if m.p(k) == "I" { let s = vm.ui.res_text(x as u32).unwrap_or_default(); vm.str(&s) } else { r(x) } }

// ---- dialogs -----------------------------------------------------------------------------------

/// The view that holds everything in a dialog's window.
pub fn root(vm: &mut Vm, d: Ref) -> Result<Ref, Stop> {
    let v = r(vm.get(d, "root"));
    if v != 0 { return Ok(v) }
    let ctx = r(vm.get(d, "ctx"));
    let v = vm.new("android/widget/FrameLayout", Data::None);
    vm.set(d, "root", v as u64);
    vw(vm, v).ctx = ctx;
    let theme = vm.get(d, "theme") as u32;
    let old = (vm.ui.theme.clone(), vm.ui.dark, vm.ui.accent);
    if theme != 0 { vm.ui.use_theme(theme, true) }
    let full = theme != 0 && (vm.ui.base_style(theme).contains("NoActionBar") || vm.ui.base_style(theme).contains("NoTitleBar") || vm.ui.theme_flag("windowIsFloating") == Some(false));
    let sheet = vm.is(d, "com/google/android/material/bottomsheet/BottomSheetDialog");
    let alert = vm.is(d, "android/app/AlertDialog");
    let bg = if full { let c = if vm.ui.dark { 0xff303030 } else { 0xfffafafa }; dr::make(vm, dr::Kind::Color(c)) } else { card(vm, if sheet { 12.0 } else { 6.0 }) };
    vw(vm, v).bg = bg;
    vw(vm, v).outline = !full;
    let e = 16.0 * vm.ui.density;
    vw(vm, v).elev = e;
    let p = window_params(vm, if full || sheet || alert { FILL } else { WRAP }, if full { FILL } else { WRAP });
    if sheet { vm.set(p, "gravity", 0x50) }
    vw(vm, v).lp = p;
    let col = linear(vm, ctx, true);
    let q = new_lp(vm, "android/widget/FrameLayout$LayoutParams", if full || sheet || alert { FILL } else { WRAP }, if full { FILL } else { WRAP });
    add_view(vm, v, col, -1, q)?;
    let t = r(vm.get(d, "title"));
    if !alert && !sheet && !full && t != 0 && vm.get(d, "nobar") == 0 && !vm.is(d, "androidx/appcompat/app/AppCompatDialog") {
        let c = ink(vm, false);
        let l = label(vm, ctx, t, 20.0, c)?;
        pad(vm, l, 24.0, 18.0, 24.0, 6.0);
        vm.set(d, "titleView", l as u64);
        add_view(vm, col, l, -1, 0)?;
    }
    let c = vm.new("android/widget/FrameLayout", Data::None);
    vw(vm, c).ctx = ctx;
    vw(vm, c).id = 0x01020002;
    let q = lin(vm, if full || sheet || alert { FILL } else { WRAP }, if full { 0 } else { WRAP }, if full { 1.0 } else { 0.0 });
    add_view(vm, col, c, -1, q)?;
    vm.set(d, "content", c as u64);
    (vm.ui.theme, vm.ui.dark, vm.ui.accent) = old;
    Ok(v)
}
pub fn background(vm: &mut Vm, d: Ref, bg: Ref) -> Done { let v = root(vm, d)?; vw(vm, v).bg = bg; let clear = bg == 0 || matches!(dr::dw(vm, bg).kind, dr::Kind::Color(c) if c >> 24 == 0); if clear { vw(vm, v).elev = 0.0; vw(vm, v).outline = false } Ok(()) }
fn show(vm: &mut Vm, d: Ref) -> Done {
    if vm.get(d, "showing") != 0 { let v = r(vm.get(d, "root")); if vw(vm, v).vis != 0 { vw(vm, v).vis = 0; relayout(vm) } return Ok(()) }
    let act = r(vm.get(d, "ctx"));
    let act = base_activity(vm, act);
    if act == 0 || vm.get(act, "state") >= 4 { return Err(vm.throw("android/view/WindowManager$BadTokenException", "Unable to add window -- token null is not valid; is your activity running?")) }
    if vm.get(d, "made") == 0 { vm.set(d, "made", 1); vm.call(d, "onCreate(Landroid/os/Bundle;)V", &[0])?; }
    if vm.is(d, "android/app/AlertDialog") { build(vm, d)? }
    let v = root(vm, d)?;
    vm.set(d, "showing", 1);
    let theme = vm.get(d, "theme") as u32;
    if theme != 0 { vm.ui.use_theme(theme, true) }
    let cancel = vm.get(d, "fixed") == 0 && vm.get(d, "noout") == 0;
    let p = vw(vm, v).lp;
    let full = vm.get(p, "height") as i32 == FILL && vm.get(p, "width") as i32 == FILL;
    vm.ui.focus = 0;
    open_window(vm, d, v, false, !full, cancel)?;
    vm.call(d, "onStart()V", &[])?;
    if vm.overrides(d, "onAttachedToWindow()V").is_some() { vm.call(d, "onAttachedToWindow()V", &[])?; }
    let l = r(vm.get(d, "showL"));
    if l != 0 { let s = vm.str("onShow(Landroid/content/DialogInterface;)V"); later(vm, Job::Call, [l as u64, s as u64, 1, d as u64], 0); }
    Ok(())
}
pub fn dismiss(vm: &mut Vm, d: Ref) -> Done {
    if vm.get(d, "showing") == 0 { return Ok(()) }
    vm.set(d, "showing", 0);
    let v = r(vm.get(d, "root"));
    close_window(vm, v)?;
    vm.call(d, "onStop()V", &[])?;
    if let Some(w) = vm.ui.windows.last_mut() { w.fresh = true }
    let l = r(vm.get(d, "gone"));
    if l != 0 { let s = vm.str("onDismiss(Landroid/content/DialogInterface;)V"); later(vm, Job::Call, [l as u64, s as u64, 1, d as u64], 0); }
    Ok(())
}
fn cancel(vm: &mut Vm, d: Ref) -> Done { if vm.get(d, "showing") == 0 { return Ok(()) } let l = r(vm.get(d, "cancelL")); if l != 0 { let s = vm.str("onCancel(Landroid/content/DialogInterface;)V"); later(vm, Job::Call, [l as u64, s as u64, 1, d as u64], 0); } vm.call(d, "dismiss()V", &[])?; Ok(()) }
/// The person touched beside a window, or pressed Back in it.
pub fn cancel_window(vm: &mut Vm, root: Ref, owner: Ref) -> Done {
    if owner == 0 { return close_window(vm, root) }
    if vm.is(owner, "android/app/Dialog") { vm.call(owner, "cancel()V", &[])?; return Ok(()) }
    if vm.is(owner, "android/app/Activity") { app::finish(vm, owner); return Ok(()) }
    drop_popup(vm, owner)
}
/// A dialog's own key listener comes before its onKeyDown.
pub fn key_listener(vm: &mut Vm, owner: Ref, code: i32, e: Ref) -> Result<bool, Stop> { let l = r(vm.get(owner, "keyL")); Ok(l != 0 && vm.call(l, "onKey(Landroid/content/DialogInterface;ILandroid/view/KeyEvent;)Z", &[owner as u64, code as u64, e as u64])? != 0) }
fn set_content(vm: &mut Vm, d: Ref, v: Ref, lp: Ref) -> Done { root(vm, d)?; let c = r(vm.get(d, "content")); for k in vw(vm, c).kids.clone() { remove_view(vm, k)? } if v == 0 { return Ok(()) } if vw(vm, v).parent != 0 { remove_view(vm, v)? } let wide = vm.is(d, "com/google/android/material/bottomsheet/BottomSheetDialog"); let p = if lp != 0 { lp } else if vw(vm, v).lp != 0 { vw(vm, v).lp } else { new_lp(vm, "android/widget/FrameLayout$LayoutParams", if wide { FILL } else { WRAP }, WRAP) }; add_view(vm, c, v, -1, p) }

const DIALOG: &[M] = &[
    ("<init>", |vm, a, m| { let d = r(a[0]); vm.set(d, "ctx", a[1]); for k in 1..m.argc() { match m.p(k) { "I" => vm.set(d, "theme", a[k + 1]), "Z" => vm.set(d, "fixed", (a[k + 1] == 0) as u64), "Landroid/content/DialogInterface$OnCancelListener;" => vm.set(d, "cancelL", a[k + 1]), _ => {} } } NOTHING }),
    ("onCreate", |_, _, _| NOTHING), ("onStart", |_, _, _| NOTHING), ("onStop", |_, _, _| NOTHING), ("onSaveInstanceState", |_, _, _| NOTHING), ("onAttachedToWindow", |_, _, _| NOTHING), ("onDetachedFromWindow", |_, _, _| NOTHING), ("onWindowFocusChanged", |_, _, _| NOTHING), ("onContentChanged", |_, _, _| NOTHING), ("create", |vm, a, _| { let d = r(a[0]); if vm.get(d, "made") == 0 { vm.set(d, "made", 1); vm.call(d, "onCreate(Landroid/os/Bundle;)V", &[0])?; } if vm.is(d, "android/app/AlertDialog") { build(vm, d)? } NOTHING }),
    ("show", |vm, a, _| { show(vm, r(a[0]))?; NOTHING }), ("dismiss", |vm, a, _| { dismiss(vm, r(a[0]))?; NOTHING }), ("cancel", |vm, a, _| { cancel(vm, r(a[0]))?; NOTHING }), ("hide", |vm, a, _| { let v = root(vm, r(a[0]))?; vw(vm, v).vis = 8; relayout(vm); NOTHING }), ("isShowing", |vm, a, _| z(vm.get(r(a[0]), "showing") != 0)),
    ("setContentView", |vm, a, m| { let d = r(a[0]); let v = if m.p(0) == "I" { root(vm, d)?; let c = r(vm.get(d, "content")); let ctx = r(vm.get(d, "ctx")); inflate::layout(vm, ctx, a[1] as u32, c, false)? } else { r(a[1]) }; set_content(vm, d, v, if m.argc() > 1 { r(a[2]) } else { 0 })?; NOTHING }),
    ("findViewById", |vm, a, _| { if vm.is(r(a[0]), "android/app/AlertDialog") { build(vm, r(a[0]))? } let v = root(vm, r(a[0]))?; o(find(vm, v, a[1] as i32)) }), ("requireViewById", |vm, a, _| { let v = root(vm, r(a[0]))?; o(find(vm, v, a[1] as i32)) }), ("getWindow", |vm, a, _| o(app::window_object(vm, r(a[0])))), ("getContext", |vm, a, _| Ok(vm.get(r(a[0]), "ctx"))), ("getOwnerActivity", |vm, a, _| { let c = r(vm.get(r(a[0]), "ctx")); o(base_activity(vm, c)) }), ("setOwnerActivity", |_, _, _| NOTHING), ("getLayoutInflater", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); let c = vm.get(r(a[0]), "ctx"); vm.set(l, "ctx", c); o(l) }), ("requestWindowFeature", |vm, a, _| { if a[1] == 1 { vm.set(r(a[0]), "nobar", 1) } z(true) }), ("supportRequestWindowFeature", |vm, a, _| { if a[1] == 1 { vm.set(r(a[0]), "nobar", 1) } z(true) }),
    ("setTitle", |vm, a, m| { let s = arg_text(vm, a[1], m, 0); vm.set(r(a[0]), "title", s as u64); let t = r(vm.get(r(a[0]), "titleView")); if t != 0 { set_text(vm, t, s, false)?; vw(vm, t).vis = if s == 0 { 8 } else { 0 }; relayout(vm) } NOTHING }),
    ("setCancelable", |vm, a, _| { let d = r(a[0]); vm.set(d, "fixed", (a[1] == 0) as u64); outside(vm, d); NOTHING }), ("setCanceledOnTouchOutside", |vm, a, _| { let d = r(a[0]); vm.set(d, "noout", (a[1] == 0) as u64); outside(vm, d); NOTHING }), ("setOnDismissListener", |vm, a, _| { vm.set(r(a[0]), "gone", a[1]); NOTHING }), ("setOnCancelListener", |vm, a, _| { vm.set(r(a[0]), "cancelL", a[1]); NOTHING }), ("setOnShowListener", |vm, a, _| { vm.set(r(a[0]), "showL", a[1]); NOTHING }), ("setOnKeyListener", |vm, a, _| { vm.set(r(a[0]), "keyL", a[1]); NOTHING }), ("getCurrentFocus", |vm, _, _| o(vm.ui.focus)),
    ("onBackPressed", |vm, a, _| { if vm.get(r(a[0]), "fixed") == 0 { vm.call(r(a[0]), "cancel()V", &[])?; } NOTHING }), ("onKeyDown", |_, a, _| z(a[1] == touch::BACK as u64)), ("onKeyUp", |vm, a, _| { if a[1] == touch::BACK as u64 { vm.call(r(a[0]), "onBackPressed()V", &[])?; return z(true) } z(false) }), ("onTouchEvent", |_, _, _| z(false)), ("dispatchTouchEvent", |vm, a, _| { let v = root(vm, r(a[0]))?; if touch::dispatch(vm, v, r(a[1]), false)? { return z(true) } vm.call(r(a[0]), "onTouchEvent(Landroid/view/MotionEvent;)Z", &[a[1]]) }), ("dispatchKeyEvent", |vm, a, _| { let v = root(vm, r(a[0]))?; z(touch::window_key(vm, v, r(a[0]), r(a[1]))?) }), ("getBehavior", |vm, _, _| o(vm.new("com/google/android/material/bottomsheet/BottomSheetBehavior", Data::None))), ("setDismissWithAnimation", |_, _, _| NOTHING), ("getOnBackPressedDispatcher", |_, _, _| NOTHING),
];
fn outside(vm: &mut Vm, d: Ref) { let c = vm.get(d, "fixed") == 0 && vm.get(d, "noout") == 0; if let Some(w) = vm.ui.windows.iter_mut().find(|w| w.owner == d) { w.cancel = c } }

/// Fill an AlertDialog from what it was told: title, text, choices, buttons.
fn build(vm: &mut Vm, d: Ref) -> Done {
    if vm.get(d, "built") != 0 { return Ok(()) }
    vm.set(d, "built", 1);
    root(vm, d)?;
    let ctx = r(vm.get(d, "ctx"));
    let col = linear(vm, ctx, true);
    let (dark, soft) = (ink(vm, false), ink(vm, true));
    let title = r(vm.get(d, "title"));
    let own = r(vm.get(d, "ownTitle"));
    if own != 0 { add_view(vm, col, own, -1, 0)? } else {
        let row = linear(vm, ctx, false);
        if let Kind::Linear { gravity, .. } = &mut vw(vm, row).kind { *gravity = 0x10 }
        pad(vm, row, 24.0, 18.0, 24.0, 4.0);
        let icon = r(vm.get(d, "icon"));
        if icon != 0 { let v = vm.new("android/widget/ImageView", Data::None); vw(vm, v).ctx = ctx; if let Kind::Image(i) = &mut vw(vm, v).kind { i.d = icon } let s = vm.ui.px(28.0); let p = lin(vm, s, s, 0.0); let m = vm.ui.px(12.0); vm.set(p, "rightMargin", m as u64); add_view(vm, row, v, -1, p)? }
        let t = label(vm, ctx, title, 20.0, dark)?;
        if let Some(x) = text(vm, t) { x.face.bold = true }
        vw(vm, t).id = 0x01020016;
        vm.set(d, "titleView", t as u64);
        if title == 0 && icon == 0 { vw(vm, row).vis = 8 }
        add_view(vm, row, t, -1, 0)?;
        add_view(vm, col, row, -1, 0)?;
    }
    let msg = r(vm.get(d, "msg"));
    let sc = vm.new("android/widget/ScrollView", Data::None);
    vw(vm, sc).ctx = ctx;
    let t = label(vm, ctx, msg, 16.0, if title == 0 { dark } else { soft })?;
    vw(vm, t).id = 0x0102000b;
    pad(vm, t, 24.0, if title == 0 && own == 0 { 20.0 } else { 6.0 }, 24.0, 8.0);
    vm.set(d, "msgView", t as u64);
    add_view(vm, sc, t, -1, 0)?;
    vw(vm, sc).vis = if msg == 0 { 8 } else { 0 };
    let p = lin(vm, FILL, WRAP, 0.0);
    vm.set(p, "shrink", 1);
    add_view(vm, col, sc, -1, p)?;
    let items = r(vm.get(d, "items"));
    let ad = r(vm.get(d, "adapter"));
    if items != 0 || ad != 0 {
        let kind = vm.get(d, "kind");
        let l = vm.new("android/widget/ListView", Data::None);
        vw(vm, l).ctx = ctx;
        if let Some(x) = list(vm, l) { x.divider = 0; x.divider_d = 0; x.choice = kind as u8 }
        let a = if ad != 0 { ad } else {
            let a = vm.new("android/widget/ArrayAdapter", Data::None);
            let i = vm.items(items)?;
            let i = vm.list_of(i);
            for (n, x) in [("ctx", ctx as u64), ("items", i as u64), ("layout", match kind { 1 => 0x0109000f, 2 => 0x01090010, _ => 0x01090003 }), ("drop", 0x01090009)] { vm.set(a, n, x) }
            a
        };
        list::set_adapter(vm, l, a)?;
        let set: Vec<i32> = match kind { 1 => vec![vm.get(d, "sel") as i32], 2 => { let b = r(vm.get(d, "sel")); if b == 0 { vec![] } else { vm.bytes(b).iter().enumerate().filter(|x| *x.1 != 0).map(|x| x.0 as i32).collect() } } _ => vec![] };
        if let Some(x) = list(vm, l) { x.checked = set.iter().copied().filter(|i| *i >= 0).collect(); if kind == 1 { x.first = (set[0] - 2).max(0) } }
        let c = vm.new("azz/DlgItem", Data::None);
        vm.set(c, "d", d as u64);
        on(vm, l, "item", c);
        vm.set(d, "list", l as u64);
        let p = lin(vm, FILL, WRAP, 0.0);
        vm.set(p, "shrink", 1);
        add_view(vm, col, l, -1, p)?;
    }
    let v = r(vm.get(d, "view"));
    let v = if v == 0 && vm.get(d, "viewId") != 0 { let id = vm.get(d, "viewId") as u32; let b = vm.new("android/widget/FrameLayout", Data::None); inflate::layout(vm, ctx, id, b, false)? } else { v };
    if v != 0 { if vw(vm, v).parent != 0 { remove_view(vm, v)? } let b = vm.new("android/widget/FrameLayout", Data::None); vw(vm, b).ctx = ctx; vw(vm, b).id = 0x0102002b; let q = new_lp(vm, "android/widget/FrameLayout$LayoutParams", FILL, WRAP); add_view(vm, b, v, -1, q)?; let p = lin(vm, FILL, WRAP, 0.0); vm.set(p, "shrink", 1); add_view(vm, col, b, -1, p)? }
    let row = linear(vm, ctx, false);
    pad(vm, row, 8.0, 6.0, 8.0, 6.0);
    let mut any = false;
    for (n, which, id) in [("3", -3i32, 0x0102001bu32), ("", 0, 0), ("2", -2, 0x0102001a), ("1", -1, 0x01020019)] {
        if which == 0 { let s = vm.new("android/view/View", Data::None); let p = lin(vm, 0, 1, 1.0); add_view(vm, row, s, -1, p)?; continue }
        let s = r(vm.get(d, &format!("t{n}")));
        let b = button(vm, ctx, s)?;
        vw(vm, b).id = id as i32;
        if seq(vm, s)?.is_empty() { vw(vm, b).vis = 8 } else { any = true }
        let c = vm.new("azz/DlgClick", Data::None);
        vm.set(c, "d", d as u64);
        vm.set(c, "which", which as u32 as u64);
        on(vm, b, "click", c);
        vm.set(d, &format!("b{n}"), b as u64);
        add_view(vm, row, b, -1, 0)?;
    }
    if !any { vw(vm, row).vis = 8 }
    add_view(vm, col, row, -1, 0)?;
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", FILL, WRAP);
    set_content(vm, d, col, p)
}
macro_rules! bset { ($f:literal) => { |vm, a, m| { let s = arg_text(vm, a[1], m, 0); vm.set(r(a[0]), $f, s as u64); Ok(a[0]) } } }
macro_rules! bbtn { ($t:literal, $l:literal) => { |vm, a, m| { let s = arg_text(vm, a[1], m, 0); vm.set(r(a[0]), $t, s as u64); vm.set(r(a[0]), $l, a[2]); Ok(a[0]) } } }
macro_rules! bput { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); Ok(a[0]) } } }
fn items_arg(vm: &mut Vm, x: u64, m: &Method) -> Ref { if m.p(0) == "I" { let l = content::string_array(vm, x as u32); vm.array("[Ljava/lang/CharSequence;", l) } else { r(x) } }
const PARAMS: &str = "title msg icon ownTitle view viewId items adapter kind sel itemL t1 t2 t3 l1 l2 l3 fixed gone cancelL keyL";
const BUILDER: &[M] = &[
    ("<init>", |vm, a, m| { vm.set(r(a[0]), "ctx", a[1]); if m.argc() > 1 { vm.set(r(a[0]), "theme", a[2]) } NOTHING }), ("getContext", |vm, a, _| Ok(vm.get(r(a[0]), "ctx"))), ("setTitle", bset!("title")), ("setMessage", bset!("msg")), ("setCustomTitle", bput!("ownTitle")), ("setIcon", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; vm.set(r(a[0]), "icon", d as u64); Ok(a[0]) }), ("setIconAttribute", |_, a, _| Ok(a[0])), ("setView", |vm, a, m| { vm.set(r(a[0]), if m.p(0) == "I" { "viewId" } else { "view" }, a[1]); Ok(a[0]) }), ("setCancelable", |vm, a, _| { vm.set(r(a[0]), "fixed", (a[1] == 0) as u64); Ok(a[0]) }), ("setOnCancelListener", bput!("cancelL")), ("setOnDismissListener", bput!("gone")), ("setOnKeyListener", bput!("keyL")), ("setInverseBackgroundForced", |_, a, _| Ok(a[0])), ("setBackground", |_, a, _| Ok(a[0])), ("setOnItemSelectedListener", |_, a, _| Ok(a[0])),
    ("setPositiveButton", bbtn!("t1", "l1")), ("setNegativeButton", bbtn!("t2", "l2")), ("setNeutralButton", bbtn!("t3", "l3")),
    ("setItems", |vm, a, m| { let l = items_arg(vm, a[1], m); vm.set(r(a[0]), "items", l as u64); vm.set(r(a[0]), "itemL", a[2]); Ok(a[0]) }), ("setAdapter", |vm, a, _| { vm.set(r(a[0]), "adapter", a[1]); vm.set(r(a[0]), "itemL", a[2]); Ok(a[0]) }),
    ("setSingleChoiceItems", |vm, a, m| { let b = r(a[0]); if m.p(0) == "Landroid/widget/ListAdapter;" { vm.set(b, "adapter", a[1]) } else { let l = items_arg(vm, a[1], m); vm.set(b, "items", l as u64) } vm.set(b, "kind", 1); vm.set(b, "sel", a[2]); vm.set(b, "itemL", a[m.argc()]); Ok(a[0]) }), ("setMultiChoiceItems", |vm, a, m| { let b = r(a[0]); let l = items_arg(vm, a[1], m); vm.set(b, "items", l as u64); vm.set(b, "kind", 2); vm.set(b, "sel", a[2]); vm.set(b, "itemL", a[3]); Ok(a[0]) }),
    ("create", |vm, a, m| { let b = r(a[0]); let mut c = m.class; while !vm.classes[c as usize].name.ends_with("AlertDialog$Builder;") { let s = vm.classes[c as usize].sup; if s == 0 { break } c = s } let x = vm.is(b, "androidx/appcompat/app/AlertDialog$Builder"); let d = vm.new(if x { "androidx/appcompat/app/AlertDialog" } else { "android/app/AlertDialog" }, Data::None); let _ = c; for f in PARAMS.split(' ').chain(["ctx", "theme"]) { let v = vm.get(b, f); vm.set(d, f, v) } o(d) }),
    ("show", |vm, a, m| { let x = vm.is(r(a[0]), "androidx/appcompat/app/AlertDialog$Builder"); let _ = m; let d = r(vm.call(r(a[0]), if x { "create()Landroidx/appcompat/app/AlertDialog;" } else { "create()Landroid/app/AlertDialog;" }, &[])?); show(vm, d)?; o(d) }),
];
const ALERT: &[M] = &[
    ("setMessage", |vm, a, _| { let d = r(a[0]); vm.set(d, "msg", a[1]); let t = r(vm.get(d, "msgView")); if t != 0 { set_text(vm, t, r(a[1]), false)?; let p = vw(vm, t).parent; vw(vm, p).vis = 0; relayout(vm) } NOTHING }), ("setView", |vm, a, _| { vm.set(r(a[0]), "view", a[1]); NOTHING }), ("setIcon", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; vm.set(r(a[0]), "icon", d as u64); NOTHING }), ("setCustomTitle", |vm, a, _| { vm.set(r(a[0]), "ownTitle", a[1]); NOTHING }),
    ("setButton", |vm, a, m| { let d = r(a[0]); let n = (-(a[1] as i32)).clamp(1, 3); vm.set(d, &format!("t{n}"), a[2]); if m.p(2).contains("OnClickListener") { vm.set(d, &format!("l{n}"), a[3]) } let b = r(vm.get(d, &format!("b{n}"))); if b != 0 { set_text(vm, b, r(a[2]), false)?; vw(vm, b).vis = 0; let p = vw(vm, b).parent; vw(vm, p).vis = 0; relayout(vm) } NOTHING }), ("getButton", |vm, a, _| { build(vm, r(a[0]))?; let n = (-(a[1] as i32)).clamp(1, 3); Ok(vm.get(r(a[0]), &format!("b{n}"))) }), ("getListView", |vm, a, _| { build(vm, r(a[0]))?; Ok(vm.get(r(a[0]), "list")) }),
];

// ---- things that open next to a view -----------------------------------------------------------

/// Put rows into a scrolling card.
fn sheet(vm: &mut Vm, ctx: Ref, rows: Vec<Ref>, listener: impl Fn(&mut Vm, usize) -> Ref) -> Result<Ref, Stop> {
    let sc = vm.new("android/widget/ScrollView", Data::None);
    vw(vm, sc).ctx = ctx;
    let bg = card(vm, 4.0);
    let e = 8.0 * vm.ui.density;
    let w = vw(vm, sc);
    (w.bg, w.elev, w.outline) = (bg, e, true);
    let col = linear(vm, ctx, true);
    pad(vm, col, 0.0, 6.0, 0.0, 6.0);
    for (i, k) in rows.into_iter().enumerate() {
        if vw(vm, k).parent != 0 { remove_view(vm, k)? }
        let l = listener(vm, i);
        let w = vw(vm, k);
        w.click = true;
        w.focus = true;
        if w.enabled { on(vm, k, "click", l) }
        let p = vw(vm, k).lp;
        let h = if p != 0 { vm.get(p, "height") as i32 } else { WRAP };
        let p = lin(vm, FILL, h, 0.0);
        add_view(vm, col, k, -1, p)?;
    }
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", FILL, WRAP);
    add_view(vm, sc, col, -1, p)?;
    Ok(sc)
}
/// Where a window of `min` width or more goes: under the anchor, or above it when there is more room.
fn near(vm: &mut Vm, root: Ref, anchor: Ref, min: i32, end: bool, off: (i32, i32), over: bool) -> Done {
    let (sw, sh) = (vm.ui.w, vm.ui.h);
    let (ax, ay, aw, ah) = place_of(vm, anchor);
    measure(vm, root, spec(MOST, sw), spec(MOST, sh))?;
    let (w, h) = { let v = vw(vm, root); (v.mw.max(min).min(sw), v.mh) };
    let m = vm.ui.px(8.0);
    let x = if end { ax + aw - w } else { ax } + off.0;
    let top = if over { ay } else { ay + ah } + off.1;
    let (y, h) = if top + h <= sh - m { (top, h) } else if ay - h >= m && !over { (ay - h - off.1, h) } else if over || sh - top >= ay { ((sh - m - h).max(m).min(if over { sh } else { top.max(m) }), h.min(if over { sh - 2 * m } else { sh - m - top })) } else { (m, ay - m) };
    let p = window_params(vm, w, h);
    for (n, v) in [("x", x.clamp(0, (sw - w).max(0))), ("y", y.max(0)), ("gravity", 0x33)] { vm.set(p, n, v as u32 as u64) }
    vw(vm, root).lp = p;
    Ok(())
}
/// Where a view is on the screen, with its size.
pub fn place_of(vm: &mut Vm, v: Ref) -> R4 { if v == 0 { return (0, 0, vm.ui.w, 0) } let (x, y) = origin(vm, v); let t = super::view::root(vm, v); let (wx, wy) = vm.ui.windows.iter().find(|w| w.root == t).map_or((0, 0), |w| (w.x, w.y)); (x + wx, y + wy, vw(vm, v).w(), vw(vm, v).h()) }
fn popup(vm: &mut Vm, ctx: Ref, root: Ref, kind: u64, anchor: Ref) -> Result<Ref, Stop> { let p = vm.new("azz/Popup", Data::None); let c = base_activity(vm, ctx); for (n, v) in [("ctx", c as u64), ("root", root as u64), ("kind", kind), ("v", anchor as u64)] { vm.set(p, n, v) } open_window(vm, p, root, false, false, true)?; if kind == 1 { if let Some(w) = vm.ui.windows.last_mut() { w.keys = false } } Ok(p) }
/// The rows of a spinner or the suggestions of a text field.
pub fn drop_down(vm: &mut Vm, anchor: Ref, rows: Vec<Ref>, kind: &'static str) -> Done {
    let ctx = vw(vm, anchor).ctx;
    let sug = kind == "suggest";
    let p = vm.new("azz/DropClick", Data::None);
    vm.set(p, "v", anchor as u64);
    let nums: Vec<i32> = rows.iter().enumerate().map(|(i, k)| vw(vm, *k).tags.iter().find(|t| t.0 == -72).map_or(i as i32, |t| t.1 as i32)).collect();
    let root = sheet(vm, ctx, rows, |vm, i| { let l = vm.new("azz/DropClick", Data::None); vm.set(l, "v", anchor as u64); vm.set(l, "i", nums[i] as u64); vm.set(l, "sug", sug as u64); l })?;
    let w = vw(vm, anchor).w();
    near(vm, root, anchor, w, false, (0, 0), false)?;
    let q = popup(vm, ctx, root, sug as u64, anchor)?;
    let _ = q;
    Ok(())
}
/// Close every drop-down list and menu.
pub fn close_drops(vm: &mut Vm) -> Done { let l: Vec<Ref> = vm.ui.windows.iter().map(|w| w.owner).filter(|o| *o != 0).collect(); for p in l { if vm.is(p, "azz/Popup") { drop_popup(vm, p)? } } Ok(()) }
fn drop_popup(vm: &mut Vm, p: Ref) -> Done {
    let v = r(vm.get(p, "root"));
    if !vm.ui.windows.iter().any(|w| w.owner == p) { return Ok(()) }
    close_window(vm, v)?;
    let l = r(vm.get(p, "gone"));
    if l != 0 { if vm.is(p, "android/widget/PopupWindow") { vm.call(l, "onDismiss()V", &[])?; } else { let m = vm.get(p, "pm"); vm.call(l, "onDismiss(Landroid/widget/PopupMenu;)V", &[m])?; } }
    if vm.is(p, "android/widget/PopupWindow") { let c = r(vm.get(p, "view")); if c != 0 && vw(vm, c).parent == v { remove_view(vm, c)? } vm.set(p, "root", 0) }
    let a = r(vm.get(p, "v"));
    if a != 0 && (vm.ui.keys || vm.ui.tv) && view(vm, a).is_some_and(|v| v.focus && v.attached) { set_focus(vm, a)?; }
    Ok(())
}
const POPUP_KEYS: &[M] = &[
    ("dispatchTouchEvent", |vm, a, _| { let v = r(vm.get(r(a[0]), "root")); if v == 0 { return z(false) } let l = r(vm.get(r(a[0]), "touchL")); if l != 0 && vm.call(l, "onTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z", &[v as u64, a[1]])? != 0 { return z(true) } z(touch::dispatch(vm, v, r(a[1]), false)?) }), ("onKeyDown", |_, a, _| z(a[1] == touch::BACK as u64)), ("onKeyUp", |vm, a, _| { if a[1] == touch::BACK as u64 { drop_popup(vm, r(a[0]))?; return z(true) } z(false) }),
];
fn show_popup(vm: &mut Vm, p: Ref, anchor: Ref, at: Option<(i32, i32, i32)>, off: (i32, i32), gravity: i32) -> Done {
    if vm.ui.windows.iter().any(|w| w.owner == p) { return Ok(()) }
    let c = r(vm.get(p, "view"));
    if c == 0 { return Ok(()) }
    let ctx = vw(vm, c).ctx;
    let ctx = if ctx != 0 { ctx } else if anchor != 0 { vw(vm, anchor).ctx } else { 0 };
    let ctx = base_activity(vm, ctx);
    let ctx = if ctx != 0 { ctx } else { app::context(vm) };
    vm.set(p, "ctx", ctx as u64);
    let root = vm.new("android/widget/FrameLayout", Data::None);
    vw(vm, root).ctx = ctx;
    vw(vm, root).bg = r(vm.get(p, "bg"));
    vw(vm, root).elev = gf(vm.get(p, "elev"));
    let (w, h) = (vm.get(p, "w") as i32, vm.get(p, "h") as i32);
    let f = |n: i32| if n >= 0 { FILL } else { n };
    let q = new_lp(vm, "android/widget/FrameLayout$LayoutParams", f(w), f(h));
    if vw(vm, c).parent != 0 { remove_view(vm, c)? }
    add_view(vm, root, c, -1, q)?;
    let q = window_params(vm, w, h);
    if let Some((g, x, y)) = at { for (n, v) in [("gravity", if g == 0 { 0x33 } else { g }), ("x", x), ("y", y)] { vm.set(q, n, v as u32 as u64) } } else {
        near(vm, root, anchor, 0, gravity & 7 == 5, off, false)?;
        let n = vw(vm, root).lp;
        for f in ["gravity", "x", "y"] { let v = vm.get(n, f); vm.set(q, f, v) }
        if h == FILL { let y = vm.get(n, "y") as i32; vm.set(q, "height", (vm.ui.h - y) as u64) }
    }
    vw(vm, root).lp = q;
    vm.set(p, "root", root as u64);
    vm.set(p, "v", anchor as u64);
    let focus = vm.get(p, "focus") != 0;
    let out = focus || vm.get(p, "out") != 0;
    open_window(vm, p, root, false, false, out)?;
    if !focus { if let Some(w) = vm.ui.windows.last_mut() { w.keys = false } }
    Ok(())
}
const POPUP: &[M] = &[
    ("<init>", |vm, a, m| { let p = r(a[0]); vm.set(p, "w", WRAP as u32 as u64); vm.set(p, "h", WRAP as u32 as u64); match (m.argc(), if m.argc() > 0 { m.p(0) } else { "" }) { (_, "Landroid/view/View;") => { vm.set(p, "view", a[1]); if m.argc() >= 3 { vm.set(p, "w", a[2]); vm.set(p, "h", a[3]) } if m.argc() == 4 { vm.set(p, "focus", a[4]) } } (2, "I") => { vm.set(p, "w", a[1]); vm.set(p, "h", a[2]) } _ => {} } NOTHING }),
    ("setContentView", |vm, a, _| { vm.set(r(a[0]), "view", a[1]); NOTHING }), ("getContentView", |vm, a, _| Ok(vm.get(r(a[0]), "view"))), ("setWidth", |vm, a, _| { vm.set(r(a[0]), "w", a[1]); NOTHING }), ("setHeight", |vm, a, _| { vm.set(r(a[0]), "h", a[1]); NOTHING }), ("getWidth", |vm, a, _| i(vm.get(r(a[0]), "w") as i32)), ("getHeight", |vm, a, _| i(vm.get(r(a[0]), "h") as i32)), ("setFocusable", |vm, a, _| { vm.set(r(a[0]), "focus", a[1]); NOTHING }), ("isFocusable", |vm, a, _| z(vm.get(r(a[0]), "focus") != 0)), ("setOutsideTouchable", |vm, a, _| { vm.set(r(a[0]), "out", a[1]); NOTHING }), ("setTouchable", |_, _, _| NOTHING), ("setBackgroundDrawable", |vm, a, _| { vm.set(r(a[0]), "bg", a[1]); let v = r(vm.get(r(a[0]), "root")); if v != 0 { vw(vm, v).bg = r(a[1]); dirty(vm) } NOTHING }), ("getBackground", |vm, a, _| Ok(vm.get(r(a[0]), "bg"))), ("setElevation", |vm, a, _| { vm.set(r(a[0]), "elev", a[1]); NOTHING }), ("setAnimationStyle", |_, _, _| NOTHING), ("setOnDismissListener", |vm, a, _| { vm.set(r(a[0]), "gone", a[1]); NOTHING }), ("setTouchInterceptor", |vm, a, _| { vm.set(r(a[0]), "touchL", a[1]); NOTHING }), ("setInputMethodMode", |_, _, _| NOTHING), ("setSoftInputMode", |_, _, _| NOTHING), ("setClippingEnabled", |_, _, _| NOTHING), ("setOverlapAnchor", |_, _, _| NOTHING), ("setEnterTransition", |_, _, _| NOTHING), ("setExitTransition", |_, _, _| NOTHING),
    ("showAsDropDown", |vm, a, m| { let off = if m.argc() >= 3 { (a[2] as i32, a[3] as i32) } else { (0, 0) }; show_popup(vm, r(a[0]), r(a[1]), None, off, if m.argc() == 4 { a[4] as i32 } else { 3 })?; NOTHING }), ("showAtLocation", |vm, a, _| { show_popup(vm, r(a[0]), r(a[1]), Some((a[2] as i32, a[3] as i32, a[4] as i32)), (0, 0), 0)?; NOTHING }), ("dismiss", |vm, a, _| { drop_popup(vm, r(a[0]))?; NOTHING }), ("isShowing", |vm, a, _| z(vm.ui.windows.iter().any(|w| w.owner == r(a[0])))),
    ("update", |vm, a, m| { let v = r(vm.get(r(a[0]), "root")); if v == 0 { return NOTHING } let p = vw(vm, v).lp; match m.argc() { 4 if m.p(0) == "I" => for (n, x) in ["x", "y", "width", "height"].iter().zip(&a[1..]) { if x.wrapping_add(1) as u32 != 0 || n.len() == 1 { vm.set(p, n, *x) } }, 2 => { vm.set(p, "width", a[1]); vm.set(p, "height", a[2]) } _ => {} } relayout(vm); NOTHING }),
];

// ---- menus -------------------------------------------------------------------------------------

pub fn new_menu(vm: &mut Vm) -> Ref { let m = vm.new("azz/Menu", Data::None); let l = vm.list_of(vec![]); vm.set(m, "items", l as u64); m }
fn all_items(vm: &mut Vm, m: Ref) -> Vec<Ref> { if m == 0 { return vec![] } let l = vm.get(m, "items"); if l == 0 { vec![] } else { util::list(vm, l).clone() } }
pub fn visible_items(vm: &mut Vm, m: Ref) -> Vec<Ref> { all_items(vm, m).into_iter().filter(|i| vm.get(*i, "hide") == 0).collect() }
pub fn find_item(vm: &mut Vm, m: Ref, id: i32) -> Ref { for i in all_items(vm, m) { if vm.get(i, "id") as i32 == id { return i } let s = r(vm.get(i, "sub")); if s != 0 { let f = find_item(vm, s, id); if f != 0 { return f } } } 0 }
fn add_item(vm: &mut Vm, m: Ref, group: i32, id: i32, order: i32, title: Ref) -> Ref {
    let i = vm.new("azz/MenuItem", Data::None);
    for (n, v) in [("menu", m as u64), ("group", group as u64), ("id", id as u32 as u64), ("order", order as u64), ("title", title as u64)] { vm.set(i, n, v) }
    let l = all_items(vm, m);
    let at = l.iter().rposition(|x| (vm.get(*x, "order") as i32 & 0xffff) <= order & 0xffff).map_or(0, |x| x + 1);
    let l = vm.get(m, "items");
    util::list(vm, l).insert(at, i);
    i
}
fn sub_menu(vm: &mut Vm, i: Ref) -> Ref { let s = new_menu(vm); vm.set(s, "item", i as u64); vm.set(i, "sub", s as u64); s }
/// Read a menu resource into a menu.
pub fn inflate_menu(vm: &mut Vm, id: u32, menu: Ref) -> Done {
    let n = vm.ui.deref(Raw { ty: REF, data: id }).and_then(|v| vm.ui.text_of(v)).and_then(|p| vm.ui.xml(&p));
    let Some(n) = n else { return Err(vm.throw("android/content/res/Resources$NotFoundException", &format!("Resource ID #0x{id:x}"))) };
    menu_nodes(vm, &n, menu, 0, None)
}
fn menu_nodes(vm: &mut Vm, n: &Node, menu: Ref, group: i32, one: Option<bool>) -> Done {
    let num = |vm: &Vm, k: &Node, a: &str| k.attr(a).and_then(|a| vm.ui.deref(a.val)).map(|v| v.data);
    for k in &n.kids {
        match &*k.name {
            "group" => { let id = k.attr("id").map_or(0, |a| a.val.data as i32); let b = num(vm, k, "checkableBehavior"); let had = all_items(vm, menu).len(); menu_nodes(vm, k, menu, id, match b { Some(1) => Some(false), Some(2) => Some(true), _ => None })?; if num(vm, k, "visible") == Some(0) { for i in all_items(vm, menu).into_iter().skip(had) { vm.set(i, "hide", 1) } } }
            "item" => {
                let t = k.attr("title").and_then(|a| vm.ui.attr_text(a)).unwrap_or_default();
                let t = vm.str(&t);
                let id = k.attr("id").map_or(0, |a| a.val.data as i32);
                let order = num(vm, k, "orderInCategory").unwrap_or(0) as i32;
                let i = add_item(vm, menu, group, id, order, t);
                if let Some(a) = k.attr("icon") { let v = a.val; let d = vm.drawable(v); vm.set(i, "icon", d as u64) }
                if let Some(s) = num(vm, k, "showAsAction") { vm.set(i, "show", s as u64) }
                if num(vm, k, "visible") == Some(0) { vm.set(i, "hide", 1) }
                if num(vm, k, "enabled") == Some(0) { vm.set(i, "off", 1) }
                if one.is_some() || num(vm, k, "checkable").unwrap_or(0) != 0 { vm.set(i, "checkable", if one == Some(false) { 2 } else { 1 }) }
                if num(vm, k, "checked").unwrap_or(0) != 0 { vm.set(i, "check", 1) }
                if let Some(s) = k.attr("onClick").and_then(|a| vm.ui.attr_text(a)) { let s = vm.str(&s); vm.set(i, "fn", s as u64) }
                let ctx = app::context(vm);
                let over = app::bar_overlay(vm, menu);
                if let Some(c) = k.attr("actionViewClass").and_then(|a| vm.ui.attr_text(a)) { let d = format!("L{};", c.replace('.', "/")); if vm.known(&d) { let c = vm.class(&d); let v = material::under(vm, over, |vm| vm.construct(c, "<init>(Landroid/content/Context;)V", &[ctx as u64]))?; vw(vm, v).over = over; vm.set(i, "actionView", v as u64) } }
                if let Some(l) = num(vm, k, "actionLayout").and(k.attr("actionLayout")).map(|a| a.val.data) { let b = vm.new("android/widget/FrameLayout", Data::None); let v = material::under(vm, over, |vm| inflate::layout(vm, ctx, l, b, false))?; vm.set(i, "actionView", v as u64) }
                if let Some(s) = k.kids.iter().find(|x| &*x.name == "menu") { let m = sub_menu(vm, i); menu_nodes(vm, s, m, 0, None)? }
            }
            _ => {}
        }
    }
    Ok(())
}
/// Open a menu next to a view.
pub fn open_menu(vm: &mut Vm, anchor: Ref, ctx: Ref, items: Vec<Ref>, owner: Ref, end: bool, over: bool) -> Result<Ref, Stop> {
    let d = vm.ui.density;
    let mut rows = vec![];
    for it in &items {
        let t = r(vm.get(*it, "title"));
        let c = ink(vm, vm.get(*it, "off") != 0);
        let v = label(vm, ctx, t, 16.0, c)?;
        let chk = vm.get(*it, "checkable");
        let icon = r(vm.get(*it, "icon"));
        if let Some(x) = text(vm, v) { x.gravity = 0x13; x.single = true; x.ellipsize = 3; x.max_w = (280.0 * d) as i32 }
        if chk != 0 { let m = dr::make(vm, dr::Kind::Mark(if chk == 2 { 1 } else { 0 })); let mut st = vec![dr::ENABLED]; if vm.get(*it, "check") != 0 { st.push(dr::CHECKED) } dr::set_state(vm, m, &st); dr::dw(vm, m).bounds = (0, 0, (24.0 * d) as i32, (24.0 * d) as i32); if let Some(x) = text(vm, v) { x.around[2] = m; x.around_pad = (12.0 * d) as i32 } }
        let _ = icon;
        vw(vm, v).min_h = (48.0 * d) as i32;
        vw(vm, v).min_w = (168.0 * d) as i32;
        vw(vm, v).enabled = vm.get(*it, "off") == 0;
        pad(vm, v, 16.0, 0.0, 16.0, 0.0);
        rows.push(v)
    }
    let root = sheet(vm, ctx, rows, |vm, i| { let l = vm.new("azz/MenuClick", Data::None); vm.set(l, "item", items[i] as u64); vm.set(l, "owner", owner as u64); vm.set(l, "v", anchor as u64); l })?;
    near(vm, root, anchor, 0, end, (0, 0), over)?;
    popup(vm, ctx, root, 0, anchor)
}
/// Run a menu item: its own listener first, then whoever the menu belongs to.
fn choose_item(vm: &mut Vm, it: Ref, owner: Ref, anchor: Ref) -> Done {
    if vm.get(it, "off") != 0 { return Ok(()) }
    let l = r(vm.get(it, "cb"));
    if l != 0 && vm.call(l, "onMenuItemClick(Landroid/view/MenuItem;)Z", &[it as u64])? != 0 { return Ok(()) }
    let f = r(vm.get(it, "fn"));
    if f != 0 { let a = app::context(vm); let s = format!("{}(Landroid/view/MenuItem;)V", vm.s(f)); if vm.overrides(a, &s).is_some() { vm.call(a, &s, &[it as u64])?; return Ok(()) } let s = s.replace(")V", ")Z"); vm.call(a, &s, &[it as u64])?; return Ok(()) }
    let sub = r(vm.get(it, "sub"));
    if sub != 0 { tell(vm, it, owner)?; let items = visible_items(vm, sub); if items.is_empty() { return Ok(()) } let ctx = if anchor != 0 { vw(vm, anchor).ctx } else { app::context(vm) }; open_menu(vm, anchor, ctx, items, owner, true, true)?; return Ok(()) }
    if tell(vm, it, owner)? { return Ok(()) }
    let x = r(vm.get(it, "intent"));
    if x != 0 { let a = app::context(vm); app::start_activity(vm, a, x, -1)? }
    Ok(())
}
fn tell(vm: &mut Vm, it: Ref, owner: Ref) -> Result<bool, Stop> {
    let b = [it as u64];
    if owner == 0 { return Ok(false) }
    if vm.is(owner, "android/widget/PopupMenu") { let l = r(vm.get(owner, "l")); return Ok(l != 0 && vm.call(l, "onMenuItemClick(Landroid/view/MenuItem;)Z", &b)? != 0) }
    if vm.is(owner, "azz/ContextOwner") { let a = r(vm.get(owner, "a")); if vm.call(a, "onContextItemSelected(Landroid/view/MenuItem;)Z", &b)? != 0 { return Ok(true) } return fragment::context_click(vm, a, it) }
    if is_view(vm, owner) { if base_is(vm, owner, "Toolbar") { let l = listener(vm, owner, "menu"); return Ok(l != 0 && vm.call(l, "onMenuItemClick(Landroid/view/MenuItem;)Z", &b)? != 0) } return select_nav(vm, owner, it, true) }
    for p in { let l = r(vm.get(owner, "menus")); if l == 0 { vec![] } else { vm.items(l)? } } { if vm.call(p, "onMenuItemSelected(Landroid/view/MenuItem;)Z", &b)? != 0 { return Ok(true) } }
    if vm.call(owner, "onOptionsItemSelected(Landroid/view/MenuItem;)Z", &b)? != 0 { return Ok(true) }
    fragment::menu_click(vm, owner, it)
}
/// Show the menu that a view's owner has for it.
pub fn context_menu(vm: &mut Vm, v: Ref) -> Result<bool, Stop> {
    let l = listener(vm, v, "context");
    if l == 0 { return Ok(false) }
    let m = new_menu(vm);
    let info = vm.globals.get("menu info").copied().unwrap_or(0);
    vm.set(m, "info", info as u64);
    vm.call(l, "onCreateContextMenu(Landroid/view/ContextMenu;Landroid/view/View;Landroid/view/ContextMenu$ContextMenuInfo;)V", &[m as u64, v as u64, info as u64])?;
    let items = visible_items(vm, m);
    if items.is_empty() { return Ok(false) }
    let ctx = vw(vm, v).ctx;
    let a = base_activity(vm, ctx);
    let w = vm.new("azz/ContextOwner", Data::None);
    vm.set(w, "a", if a != 0 { a } else { app::context(vm) } as u64);
    let at = if info != 0 { r(vm.get(info, "targetView")) } else { v };
    open_menu(vm, if at != 0 { at } else { v }, ctx, items, w, false, true)?;
    Ok(true)
}
fn mi(vm: &mut Vm, a: &[u64], f: &str, v: u64) -> R { if vm.get(r(a[0]), f) != v { vm.set(r(a[0]), f, v); let m = r(vm.get(r(a[0]), "menu")); if m != 0 { menu_changed(vm, m)? } } Ok(a[0]) }
macro_rules! gf_ { ($f:literal) => { |vm, a, _| Ok(vm.get(r(a[0]), $f)) } }
macro_rules! gi { ($f:literal) => { |vm, a, _| i(vm.get(r(a[0]), $f) as i32) } }
const ITEM: &[M] = &[
    ("getItemId", gi!("id")), ("getGroupId", gi!("group")), ("getOrder", gi!("order")), ("getTitle", gf_!("title")), ("getTitleCondensed", gf_!("title")), ("setTitle", |vm, a, m| { let s = arg_text(vm, a[1], m, 0); mi(vm, a, "title", s as u64) }), ("setTitleCondensed", |_, a, _| Ok(a[0])), ("getIcon", gf_!("icon")), ("setIcon", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; mi(vm, a, "icon", d as u64) }), ("setIconTintList", |_, a, _| Ok(a[0])),
    ("setVisible", |vm, a, _| mi(vm, a, "hide", (a[1] == 0) as u64)), ("isVisible", |vm, a, _| z(vm.get(r(a[0]), "hide") == 0)), ("setEnabled", |vm, a, _| mi(vm, a, "off", (a[1] == 0) as u64)), ("isEnabled", |vm, a, _| z(vm.get(r(a[0]), "off") == 0)), ("setCheckable", |vm, a, _| mi(vm, a, "checkable", a[1])), ("isCheckable", |vm, a, _| z(vm.get(r(a[0]), "checkable") != 0)),
    ("setChecked", |vm, a, _| { let it = r(a[0]); if a[1] != 0 && vm.get(it, "checkable") == 2 { let m = r(vm.get(it, "menu")); let g = vm.get(it, "group"); for x in all_items(vm, m) { if vm.get(x, "group") == g { vm.set(x, "check", 0) } } } let m = r(vm.get(it, "menu")); let v = r(vm.get(m, "bar")); if a[1] != 0 && v != 0 && is_view(vm, v) && (base_is(vm, v, "BottomNavigationView") || base_is(vm, v, "NavigationView")) { select_nav(vm, v, it, false)?; } mi(vm, a, "check", a[1]) }), ("isChecked", |vm, a, _| z(vm.get(r(a[0]), "check") != 0)),
    ("setShowAsAction", |vm, a, _| { mi(vm, a, "show", a[1])?; NOTHING }), ("setShowAsActionFlags", |vm, a, _| mi(vm, a, "show", a[1])), ("setOnMenuItemClickListener", |vm, a, _| { vm.set(r(a[0]), "cb", a[1]); Ok(a[0]) }), ("setActionView", |vm, a, m| { let v = if m.p(0) == "I" { let c = app::context(vm); let b = vm.new("android/widget/FrameLayout", Data::None); inflate::layout(vm, c, a[1] as u32, b, false)? } else { r(a[1]) }; mi(vm, a, "actionView", v as u64) }), ("getActionView", gf_!("actionView")), ("setIntent", |vm, a, _| { vm.set(r(a[0]), "intent", a[1]); Ok(a[0]) }), ("getIntent", gf_!("intent")), ("getSubMenu", gf_!("sub")), ("hasSubMenu", |vm, a, _| z(vm.get(r(a[0]), "sub") != 0)), ("getMenuInfo", |vm, a, _| { let m = r(vm.get(r(a[0]), "menu")); if m == 0 { return NOTHING } Ok(vm.get(m, "info")) }), ("setOnActionExpandListener", |vm, a, _| { vm.set(r(a[0]), "expandL", a[1]); Ok(a[0]) }), ("expandActionView", |_, _, _| z(true)), ("collapseActionView", |_, _, _| z(true)), ("isActionViewExpanded", |_, _, _| z(false)), ("setAlphabeticShortcut", |_, a, _| Ok(a[0])), ("setNumericShortcut", |_, a, _| Ok(a[0])), ("setShortcut", |_, a, _| Ok(a[0])), ("setContentDescription", |_, a, _| Ok(a[0])), ("setTooltipText", |_, a, _| Ok(a[0])),
];
fn plus(vm: &mut Vm, a: &[u64], m: &Method) -> Ref { if m.argc() == 1 { let t = arg_text(vm, a[1], m, 0); add_item(vm, r(a[0]), 0, 0, 0, t) } else { let t = arg_text(vm, a[4], m, 3); add_item(vm, r(a[0]), a[1] as i32, a[2] as i32, a[3] as i32, t) } }
fn each(vm: &mut Vm, a: &[u64], f: &str, v: u64) -> R { for x in all_items(vm, r(a[0])) { if vm.get(x, "group") as i32 == a[1] as i32 { vm.set(x, f, v) } } menu_changed(vm, r(a[0]))?; NOTHING }
const MENU: &[M] = &[
    ("add", |vm, a, m| { let i = plus(vm, a, m); menu_changed(vm, r(a[0]))?; o(i) }), ("addSubMenu", |vm, a, m| { let i = plus(vm, a, m); o(sub_menu(vm, i)) }), ("findItem", |vm, a, _| o(find_item(vm, r(a[0]), a[1] as i32))), ("getItem", |vm, a, m| { if m.argc() == 0 { return Ok(vm.get(r(a[0]), "item")) } let l = all_items(vm, r(a[0])); match l.get(a[1] as i32 as usize) { Some(x) => o(*x), None => Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("Index: {}, Size: {}", a[1] as i32, l.len()))) } }), ("size", |vm, a, _| i(all_items(vm, r(a[0])).len() as i32)), ("clear", |vm, a, _| { let l = vm.get(r(a[0]), "items"); util::list(vm, l).clear(); menu_changed(vm, r(a[0]))?; NOTHING }), ("removeItem", |vm, a, _| { let i = find_item(vm, r(a[0]), a[1] as i32); let l = vm.get(r(a[0]), "items"); util::list(vm, l).retain(|x| *x != i); menu_changed(vm, r(a[0]))?; NOTHING }), ("removeGroup", |vm, a, _| { let l = vm.get(r(a[0]), "items"); let keep: Vec<Ref> = all_items(vm, r(a[0])).into_iter().filter(|x| vm.get(*x, "group") as i32 != a[1] as i32).collect(); *util::list(vm, l) = keep; menu_changed(vm, r(a[0]))?; NOTHING }), ("hasVisibleItems", |vm, a, _| z(!visible_items(vm, r(a[0])).is_empty())), ("setGroupVisible", |vm, a, _| each(vm, a, "hide", (a[2] == 0) as u64)), ("setGroupEnabled", |vm, a, _| each(vm, a, "off", (a[2] == 0) as u64)), ("setGroupCheckable", |vm, a, _| { let v = if a[2] == 0 { 0 } else if a[3] != 0 { 2 } else { 1 }; each(vm, a, "checkable", v) }),
    ("setHeaderTitle", |_, a, _| Ok(a[0])), ("setHeaderIcon", |_, a, _| Ok(a[0])), ("setIcon", |_, a, _| Ok(a[0])), ("setGroupDividerEnabled", |_, _, _| NOTHING), ("setOptionalIconsVisible", |_, _, _| NOTHING), ("close", |vm, _, _| { close_drops(vm)?; NOTHING }),
];

// ---- a calendar and a clock --------------------------------------------------------------------

fn month_days(y: i64, m: i64) -> i64 { let (a, b) = if m == 11 { (y + 1, 0) } else { (y, m + 1) }; time::days(a, b as i64 + 1, 1) - time::days(y, m + 1, 1) }
/// Draw the month that a calendar shows. Fields: y, m, d chosen; sy, sm shown.
fn calendar(vm: &mut Vm, v: Ref) -> Done {
    for k in vw(vm, v).kids.clone() { remove_view(vm, k)? }
    let ctx = vw(vm, v).ctx;
    // The words of java.text: twelve months from the 25th on, and seven short days from the 56th on, Sunday first.
    let l = crate::rt::time::default_locale(vm);
    let words = vm.call_static("Lazz/time/DateNames;", "of(Ljava/util/Locale;)[Ljava/lang/String;", &[l as u64])?;
    let words: Vec<String> = vm.items(words as Ref)?.into_iter().map(|w| vm.s(w).to_string()).collect();
    let (sy, sm) = (vm.get(v, "sy") as i32 as i64, vm.get(v, "sm") as i32 as i64);
    let chosen = (vm.get(v, "y") as i32 as i64, vm.get(v, "m") as i32 as i64, vm.get(v, "d") as i32 as i64);
    let col = linear(vm, ctx, true);
    pad(vm, col, 12.0, 8.0, 12.0, 4.0);
    let (dark, soft, accent, size) = (ink(vm, false), ink(vm, true), vm.ui.accent, vm.ui.px(40.0));
    let cell = |vm: &mut Vm, row: Ref, s: &str, c: u32, by: i32, w: f32| -> Result<Ref, Stop> {
        let s = vm.str(s);
        let t = label(vm, ctx, s, 15.0, c)?;
        if let Some(x) = text(vm, t) { x.gravity = 0x11 }
        if by != 0 { let l = vm.new("azz/CalClick", Data::None); vm.set(l, "v", v as u64); vm.set(l, "n", by as u32 as u64); on(vm, t, "click", l); vw(vm, t).click = true; vw(vm, t).focus = true }
        let p = lin(vm, 0, size, w);
        add_view(vm, row, t, -1, p)?;
        Ok(t)
    };
    let head = linear(vm, ctx, false);
    cell(vm, head, "«", soft, -200, 1.0)?;
    cell(vm, head, "‹", dark, -100, 1.0)?;
    let t = cell(vm, head, &format!("{} {sy}", words[25 + sm as usize % 12]), dark, 0, 5.0)?;
    if let Some(x) = text(vm, t) { x.face.bold = true }
    cell(vm, head, "›", dark, 100, 1.0)?;
    cell(vm, head, "»", soft, 200, 1.0)?;
    add_view(vm, col, head, -1, 0)?;
    let row = linear(vm, ctx, false);
    for s in &words[56..63] { let c = if vm.ui.lang == "zh" { s.chars().last() } else { s.chars().next() }; let c: String = c.into_iter().flat_map(char::to_uppercase).collect(); cell(vm, row, &c, soft, 0, 1.0)?; }
    add_view(vm, col, row, -1, 0)?;
    let first = (time::days(sy, sm + 1, 1) + 4).rem_euclid(7);
    let n = month_days(sy, sm);
    let mut day = 1 - first;
    while day <= n {
        let row = linear(vm, ctx, false);
        for _ in 0..7 {
            let there = (1..=n).contains(&day);
            let on_ = there && chosen == (sy, sm, day);
            let t = cell(vm, row, &if there { day.to_string() } else { String::new() }, if on_ { 0xffffffff } else { dark }, if there { day as i32 } else { 0 }, 1.0)?;
            if on_ { let s = dr::ShapeInfo { shape: 1, color: Some(dr::plain(accent)), w: size, h: size, ..Default::default() }; vw(vm, t).bg = dr::make(vm, dr::Kind::Shape(Box::new(s))) }
            day += 1;
        }
        add_view(vm, col, row, -1, 0)?;
    }
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", FILL, WRAP);
    add_view(vm, v, col, -1, p)
}
fn cal_set(vm: &mut Vm, v: Ref, y: i32, m: i32, d: i32) -> Done { for (n, x) in [("y", y), ("m", m), ("d", d), ("sy", y), ("sm", m)] { vm.set(v, n, x as u32 as u64) } calendar(vm, v) }
fn cal_make(vm: &mut Vm, v: Ref, ctx: Ref) -> Done { vw(vm, v).ctx = ctx; let now = lang::millis() + time::offset(lang::millis()); let (y, m, d) = time::civil(now.div_euclid(86_400_000)); cal_set(vm, v, y as i32, m as i32 - 1, d as i32) }
fn cal_click(vm: &mut Vm, v: Ref, n: i32) -> Done {
    let (sy, sm) = (vm.get(v, "sy") as i32, vm.get(v, "sm") as i32);
    if n.abs() >= 100 { let t = sy * 12 + sm + if n.abs() == 200 { 12 * n.signum() } else { n.signum() }; vm.set(v, "sy", t.div_euclid(12) as u64); vm.set(v, "sm", t.rem_euclid(12) as u64); return calendar(vm, v) }
    cal_set(vm, v, sy, sm, n)?;
    let l = r(vm.get(v, "l"));
    if l != 0 { let s = if vm.is(v, "android/widget/CalendarView") { "onSelectedDayChange(Landroid/widget/CalendarView;III)V" } else { "onDateChanged(Landroid/widget/DatePicker;III)V" }; vm.call(l, s, &[v as u64, sy as u64, sm as u64, n as u64])?; }
    Ok(())
}
fn clock(vm: &mut Vm, v: Ref, ctx: Ref) -> Done {
    vw(vm, v).ctx = ctx;
    let row = linear(vm, ctx, false);
    if let Kind::Linear { gravity, .. } = &mut vw(vm, row).kind { *gravity = 0x11 }
    pad(vm, row, 16.0, 16.0, 16.0, 8.0);
    let now = lang::millis() + time::offset(lang::millis());
    let c = vm.class("Landroid/widget/NumberPicker;");
    for (n, max, x) in [("hp", 23, now / 3_600_000 % 24), ("mp", 59, now / 60_000 % 60)] {
        let p = vm.construct(c, "<init>(Landroid/content/Context;)V", &[ctx as u64])?;
        vm.call(p, "setMaxValue(I)V", &[max])?;
        vm.call(p, "setValue(I)V", &[x as u64])?;
        let l = vm.new("azz/ClockTick", Data::None);
        vm.set(l, "v", v as u64);
        vm.call(p, "setOnValueChangedListener(Landroid/widget/NumberPicker$OnValueChangeListener;)V", &[l as u64])?;
        vm.set(v, n, p as u64);
        if n == "mp" { let s = vm.str(":"); let c = ink(vm, false); let t = label(vm, ctx, s, 24.0, c)?; pad(vm, t, 8.0, 0.0, 8.0, 0.0); add_view(vm, row, t, -1, 0)? }
        add_view(vm, row, p, -1, 0)?;
    }
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", FILL, WRAP);
    add_view(vm, v, row, -1, p)
}
fn clock_now(vm: &mut Vm, v: Ref) -> (u64, u64) { let (h, m) = (r(vm.get(v, "hp")), r(vm.get(v, "mp"))); (vm.get(h, "val"), vm.get(m, "val")) }
/// The OK and Cancel of a date or time dialog.
fn picker_buttons(vm: &mut Vm, d: Ref) { let l = vm.new("azz/PickDone", Data::None); vm.set(l, "d", d as u64); let (a, b) = (say(vm, 0), say(vm, 1)); let (a, b) = (vm.str(a), vm.str(b)); for (n, v) in [("t1", a), ("l1", l), ("t2", b)] { vm.set(d, n, v as u64) } }

// ---- register ----------------------------------------------------------------------------------

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let no: Native = |_, _, _| NOTHING;
    g.iface("android/content/DialogInterface", "", &[]);
    g.def("android/app/Dialog", ob, "android/content/DialogInterface android/view/Window$Callback android/view/KeyEvent$Callback", "ctx theme root content title titleView nobar made showing fixed noout gone cancelL showL keyL win", DIALOG);
    g.def("androidx/activity/ComponentDialog", "android/app/Dialog", "", "", &[]);
    g.def("androidx/appcompat/app/AppCompatDialog", "androidx/activity/ComponentDialog", "", "", &[]);
    let al = "msg icon ownTitle view viewId items adapter kind sel itemL t1 t2 t3 l1 l2 l3 b1 b2 b3 list msgView built";
    g.def("android/app/AlertDialog", "android/app/Dialog", "", al, ALERT);
    g.def("androidx/appcompat/app/AlertDialog", "android/app/AlertDialog", "", "", &[]);
    let bf = "ctx theme title msg icon ownTitle view viewId items adapter kind sel itemL t1 t2 t3 l1 l2 l3 fixed gone cancelL keyL";
    g.def("android/app/AlertDialog$Builder", ob, "", bf, BUILDER);
    g.def("androidx/appcompat/app/AlertDialog$Builder", ob, "", bf, BUILDER);
    g.def("com/google/android/material/dialog/MaterialAlertDialogBuilder", "androidx/appcompat/app/AlertDialog$Builder", "", "", &[]);
    g.def("azz/DlgClick", ob, "android/view/View$OnClickListener", "d which", &[("onClick", |vm, a, _| { let d = r(vm.get(r(a[0]), "d")); let w = vm.get(r(a[0]), "which"); let l = r(vm.get(d, &format!("l{}", -(w as i32)))); if l != 0 { vm.call(l, "onClick(Landroid/content/DialogInterface;I)V", &[d as u64, w])?; } vm.call(d, "dismiss()V", &[])?; NOTHING })]);
    g.def("azz/DlgItem", ob, "android/widget/AdapterView$OnItemClickListener", "d", &[("onItemClick", |vm, a, _| { let d = r(vm.get(r(a[0]), "d")); let l = r(vm.get(d, "itemL")); let k = vm.get(d, "kind"); if k == 2 { let v = r(a[1]); let on_ = list(vm, v).is_some_and(|l| l.checked.contains(&(a[3] as i32))); let b = r(vm.get(d, "sel")); if b != 0 { if let Data::Bytes(x) = vm.dm(b) { if let Some(x) = x.get_mut(a[3] as usize) { *x = on_ as i8 } } } if l != 0 { vm.call(l, "onClick(Landroid/content/DialogInterface;IZ)V", &[d as u64, a[3], on_ as u64])?; } return NOTHING } if l != 0 { vm.call(l, "onClick(Landroid/content/DialogInterface;I)V", &[d as u64, a[3]])?; } if k == 0 { vm.call(d, "dismiss()V", &[])?; } NOTHING })]);
    let pd: &[M] = &[("<init>", |vm, a, m| { vm.set(r(a[0]), "ctx", a[1]); if m.argc() > 1 { vm.set(r(a[0]), "theme", a[2]) } let c = r(a[1]); let row = linear(vm, c, false); if let Kind::Linear { gravity, .. } = &mut vw(vm, row).kind { *gravity = 0x10 } pad(vm, row, 24.0, 20.0, 24.0, 20.0); let b = vm.new("android/widget/ProgressBar", Data::None); vw(vm, b).ctx = c; let s = vm.ui.px(40.0); let p = lin(vm, s, s, 0.0); add_view(vm, row, b, -1, p)?; let k = ink(vm, false); let t = label(vm, c, 0, 16.0, k)?; pad(vm, t, 20.0, 0.0, 0.0, 0.0); add_view(vm, row, t, -1, 0)?; vm.set(r(a[0]), "bar", b as u64); vm.set(r(a[0]), "say", t as u64); vm.set(r(a[0]), "view", row as u64); NOTHING }), ("setMessage", |vm, a, _| { let t = r(vm.get(r(a[0]), "say")); set_text(vm, t, r(a[1]), false)?; NOTHING }), ("setProgressStyle", |vm, a, _| { if let Kind::Bar(b) = &mut { let b = r(vm.get(r(a[0]), "bar")); vw(vm, b) }.kind { b.spin = a[1] == 0; b.wide = a[1] != 0 } NOTHING }), ("setIndeterminate", no), ("setMax", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); vm.call(b, "setMax(I)V", &a[1..2])?; NOTHING }), ("setProgress", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); set_progress(vm, b, a[1] as i32, false)?; NOTHING }), ("getProgress", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); vm.call(b, "getProgress()I", &[]) }), ("incrementProgressBy", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); vm.call(b, "incrementProgressBy(I)V", &a[1..2]) }), ("show", |vm, a, m| { if m.argc() == 0 { show(vm, r(a[0]))?; return NOTHING } let c = vm.class("Landroid/app/ProgressDialog;"); let d = vm.construct(c, "<init>(Landroid/content/Context;)V", &a[0..1])?; vm.set(d, "title", a[1]); vm.set(d, "fixed", (m.argc() < 5 || a[4] == 0) as u64); let t = r(vm.get(d, "say")); set_text(vm, t, r(a[2]), false)?; show(vm, d)?; o(d) })];
    g.def("android/app/ProgressDialog", "android/app/AlertDialog", "", "bar say", pd);
    g.same("com/google/android/material/bottomsheet/BottomSheetDialog", "androidx/appcompat/app/AppCompatDialog", "");

    g.def("android/widget/DatePicker", "android/widget/FrameLayout", "", "y m d sy sm l", &[("<init>", |vm, a, m| { cal_make(vm, r(a[0]), r(a[1]))?; if m.argc() > 1 && a[2] != 0 { inflate::apply(vm, r(a[0]), r(a[2]))? } NOTHING }), ("init", |vm, a, _| { vm.set(r(a[0]), "l", a[4]); cal_set(vm, r(a[0]), a[1] as i32, a[2] as i32, a[3] as i32)?; NOTHING }), ("updateDate", |vm, a, _| { cal_set(vm, r(a[0]), a[1] as i32, a[2] as i32, a[3] as i32)?; NOTHING }), ("getYear", gi!("y")), ("getMonth", gi!("m")), ("getDayOfMonth", gi!("d")), ("setMinDate", no), ("setMaxDate", no), ("setOnDateChangedListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING }), ("setCalendarViewShown", no), ("setSpinnersShown", no), ("setFirstDayOfWeek", no)]);
    g.def("android/widget/CalendarView", "android/widget/FrameLayout", "", "y m d sy sm l", &[("<init>", |vm, a, m| { cal_make(vm, r(a[0]), r(a[1]))?; if m.argc() > 1 && a[2] != 0 { inflate::apply(vm, r(a[0]), r(a[2]))? } NOTHING }), ("setOnDateChangeListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING }), ("setDate", |vm, a, _| { let t = a[1] as i64; let (y, m, d) = time::civil((t + time::offset(t)).div_euclid(86_400_000)); cal_set(vm, r(a[0]), y as i32, m as i32 - 1, d as i32)?; NOTHING }), ("getDate", |vm, a, _| { let f = |n| vm.get(r(a[0]), n) as i32 as i64; let t = time::days(f("y"), f("m") + 1, f("d")) * 86_400_000; l(t - time::offset(t)) }), ("setMinDate", no), ("setMaxDate", no), ("setFirstDayOfWeek", no)]);
    g.def("azz/CalClick", ob, "android/view/View$OnClickListener", "v n", &[("onClick", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let n = vm.get(r(a[0]), "n") as i32; cal_click(vm, v, n)?; NOTHING })]);
    let hour: Native = |vm, a, _| { let h = clock_now(vm, r(a[0])).0; i(h as i32) };
    let hour_o: Native = |vm, a, _| { let h = clock_now(vm, r(a[0])).0; o(vm.int(h as i32)) };
    let min: Native = |vm, a, _| { let h = clock_now(vm, r(a[0])).1; i(h as i32) };
    let min_o: Native = |vm, a, _| { let h = clock_now(vm, r(a[0])).1; o(vm.int(h as i32)) };
    fn put(vm: &mut Vm, a: &[u64], f: &str, m: &Method) -> R { let p = r(vm.get(r(a[0]), f)); let x = if m.p(0) == "I" { a[1] } else { match vm.d(r(a[1])) { Data::Boxed(v) => *v, _ => 0 } }; vm.call(p, "setValue(I)V", &[x]) }
    g.def("android/widget/TimePicker", "android/widget/FrameLayout", "", "hp mp l", &[("<init>", |vm, a, m| { clock(vm, r(a[0]), r(a[1]))?; if m.argc() > 1 && a[2] != 0 { inflate::apply(vm, r(a[0]), r(a[2]))? } NOTHING }), ("getHour", hour), ("getCurrentHour", hour_o), ("getMinute", min), ("getCurrentMinute", min_o), ("setHour", |vm, a, m| put(vm, a, "hp", m)), ("setCurrentHour", |vm, a, m| put(vm, a, "hp", m)), ("setMinute", |vm, a, m| put(vm, a, "mp", m)), ("setCurrentMinute", |vm, a, m| put(vm, a, "mp", m)), ("setIs24HourView", no), ("is24HourView", |_, _, _| z(true)), ("setOnTimeChangedListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING })]);
    g.def("azz/ClockTick", ob, "android/widget/NumberPicker$OnValueChangeListener", "v", &[("onValueChange", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let l = r(vm.get(v, "l")); if l != 0 { let (h, m) = clock_now(vm, v); vm.call(l, "onTimeChanged(Landroid/widget/TimePicker;II)V", &[v as u64, h, m])?; } NOTHING })]);
    g.def("android/app/DatePickerDialog", "android/app/AlertDialog", "", "pick l", &[
        ("<init>", |vm, a, m| { let d = r(a[0]); vm.set(d, "ctx", a[1]); let k = (0..m.argc()).find(|k| m.p(*k).contains("OnDateSetListener")).unwrap_or(0); let c = vm.class("Landroid/widget/DatePicker;"); let p = vm.construct(c, "<init>(Landroid/content/Context;)V", &a[1..2])?; if k > 0 { vm.set(d, "l", a[k + 1]); cal_set(vm, p, a[k + 2] as i32, a[k + 3] as i32, a[k + 4] as i32)? } vm.set(d, "pick", p as u64); vm.set(d, "view", p as u64); picker_buttons(vm, d); NOTHING }),
        ("getDatePicker", gf_!("pick")), ("updateDate", |vm, a, _| { let p = r(vm.get(r(a[0]), "pick")); cal_set(vm, p, a[1] as i32, a[2] as i32, a[3] as i32)?; NOTHING }), ("setOnDateSetListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING }),
    ]);
    g.def("android/app/TimePickerDialog", "android/app/AlertDialog", "", "pick l", &[
        ("<init>", |vm, a, m| { let d = r(a[0]); vm.set(d, "ctx", a[1]); let k = (0..m.argc()).find(|k| m.p(*k).contains("OnTimeSetListener")).unwrap_or(1); let c = vm.class("Landroid/widget/TimePicker;"); let p = vm.construct(c, "<init>(Landroid/content/Context;)V", &a[1..2])?; for (n, x) in [("hp", a[k + 2]), ("mp", a[k + 3])] { let q = r(vm.get(p, n)); vm.call(q, "setValue(I)V", &[x])?; } vm.set(d, "l", a[k + 1]); vm.set(d, "pick", p as u64); vm.set(d, "view", p as u64); picker_buttons(vm, d); NOTHING }),
        ("updateTime", |vm, a, _| { let p = r(vm.get(r(a[0]), "pick")); for (n, x) in [("hp", a[1]), ("mp", a[2])] { let q = r(vm.get(p, n)); vm.call(q, "setValue(I)V", &[x])?; } NOTHING }),
    ]);
    g.def("azz/PickDone", ob, "android/content/DialogInterface$OnClickListener", "d", &[("onClick", |vm, a, _| { let d = r(vm.get(r(a[0]), "d")); let (p, l) = (r(vm.get(d, "pick")), r(vm.get(d, "l"))); if l == 0 { return NOTHING } if vm.is(d, "android/app/DatePickerDialog") { let (y, m, n) = (vm.get(p, "y"), vm.get(p, "m"), vm.get(p, "d")); vm.call(l, "onDateSet(Landroid/widget/DatePicker;III)V", &[p as u64, y, m, n])?; } else { let (h, m) = clock_now(vm, p); vm.call(l, "onTimeSet(Landroid/widget/TimePicker;II)V", &[p as u64, h, m])?; } NOTHING })]);

    // Menus and popups.
    g.def("azz/Popup", ob, "", "ctx root kind v gone pm", POPUP_KEYS);
    g.def("azz/ContextOwner", ob, "", "a", &[]);
    g.def("azz/DropClick", ob, "android/view/View$OnClickListener", "v i sug", &[("onClick", |vm, a, _| {
        let (v, n) = (r(vm.get(r(a[0]), "v")), vm.get(r(a[0]), "i") as i32);
        close_drops(vm)?;
        if vm.get(r(a[0]), "sug") == 0 { if vm.is(v, "android/widget/Spinner") { list::choose(vm, v, n)? } return NOTHING }
        let ad = vw(vm, v).tags.iter().find(|t| t.0 == -9).map_or(0, |t| t.1);
        let it = r(vm.call(ad, "getItem(I)Ljava/lang/Object;", &[n as u64])?);
        let s = vm.to_s(it)?;
        let s = vm.str(&s);
        set_text(vm, v, s, true)?;
        if let Some(t) = text(vm, v) { t.cursor = t.s.len(); t.anchor = t.cursor }
        close_drops(vm)?;
        let l = listener(vm, v, "item");
        if l != 0 { vm.call(l, "onItemClick(Landroid/widget/AdapterView;Landroid/view/View;IJ)V", &[0, a[1], n as u64, n as u64])?; }
        NOTHING
    })]);
    g.def("azz/MenuClick", ob, "android/view/View$OnClickListener", "item owner more v", &[("onClick", |vm, a, _| {
        let me = r(a[0]);
        let (it, owner, more) = (r(vm.get(me, "item")), r(vm.get(me, "owner")), r(vm.get(me, "more")));
        close_drops(vm)?;
        if more != 0 { let l = vm.items(more)?; let c = vw(vm, r(a[1])).ctx; open_menu(vm, r(a[1]), c, l, owner, true, true)?; return NOTHING }
        let v = r(vm.get(me, "v"));
        choose_item(vm, it, owner, if v != 0 { v } else { r(a[1]) })?;
        NOTHING
    })]);
    g.iface("android/view/Menu", "", &[]);
    g.iface("android/view/SubMenu", "android/view/Menu", &[]);
    g.iface("android/view/ContextMenu", "android/view/Menu", &[]);
    g.iface("android/view/ContextMenu$ContextMenuInfo", "", &[]);
    g.iface("android/view/MenuItem", "", &[]);
    g.def("android/widget/AdapterView$AdapterContextMenuInfo", ob, "android/view/ContextMenu$ContextMenuInfo", "targetView position id", &[("<init>", |vm, a, _| { for (n, v) in ["targetView", "position", "id"].iter().zip(&a[1..]) { vm.set(r(a[0]), n, *v) } NOTHING })]);
    g.def("azz/Menu", ob, "android/view/SubMenu android/view/ContextMenu", "items bar owner item info", MENU);
    g.def("azz/MenuItem", ob, "android/view/MenuItem", "menu id group order title icon show hide off check checkable actionView cb sub intent expandL fn", ITEM);
    let inf: Native = |vm, a, _| { inflate_menu(vm, a[1] as u32, r(a[2]))?; NOTHING };
    g.def("android/view/MenuInflater", ob, "", "ctx", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "ctx", a[1]); NOTHING }), ("inflate", inf)]);
    g.def("androidx/appcompat/view/SupportMenuInflater", "android/view/MenuInflater", "", "", &[]);
    let pm: &[M] = &[("<init>", |vm, a, m| { let p = r(a[0]); vm.set(p, "ctx", a[1]); vm.set(p, "v", a[2]); if m.argc() > 2 { vm.set(p, "g", a[3]) } let n = new_menu(vm); vm.set(p, "menu", n as u64); NOTHING }), ("getMenu", gf_!("menu")), ("getMenuInflater", |vm, a, _| { let c = r(vm.get(r(a[0]), "ctx")); o(app::menu_inflater(vm, c)) }), ("inflate", |vm, a, _| { let m = r(vm.get(r(a[0]), "menu")); inflate_menu(vm, a[1] as u32, m)?; NOTHING }), ("setOnMenuItemClickListener", |vm, a, _| { vm.set(r(a[0]), "l", a[1]); NOTHING }), ("setOnDismissListener", |vm, a, _| { vm.set(r(a[0]), "gone", a[1]); NOTHING }), ("setGravity", |vm, a, _| { vm.set(r(a[0]), "g", a[1]); NOTHING }), ("setForceShowIcon", no), ("show", |vm, a, _| { let p = r(a[0]); let m = r(vm.get(p, "menu")); let items = visible_items(vm, m); if items.is_empty() { return NOTHING } let (c, v) = (r(vm.get(p, "ctx")), r(vm.get(p, "v"))); let end = inflate::start(vm.get(p, "g") as i32) & 7 == 5; let w = open_menu(vm, v, c, items, p, end, false)?; vm.set(p, "w", w as u64); let l = vm.get(p, "gone"); vm.set(w, "gone", l); vm.set(w, "pm", p as u64); NOTHING }), ("dismiss", |vm, a, _| { let w = r(vm.get(r(a[0]), "w")); if w != 0 { drop_popup(vm, w)? } NOTHING })];
    g.def("android/widget/PopupMenu", ob, "", "ctx v g menu l gone w", pm);
    g.def("androidx/appcompat/widget/PopupMenu", "android/widget/PopupMenu", "", "", &[]);
    g.def("android/widget/PopupWindow", ob, "", "ctx root view w h focus out bg elev gone touchL v", POPUP);
    g.add("android/widget/PopupWindow", POPUP_KEYS);
    g.def("android/widget/ListPopupWindow", "android/widget/PopupWindow", "", "anchor adapter itemL list", &[("<init>", |vm, a, _| { let p = r(a[0]); vm.set(p, "ctx", a[1]); vm.set(p, "w", WRAP as u32 as u64); vm.set(p, "h", WRAP as u32 as u64); vm.set(p, "focus", 1); let b = card(vm, 4.0); vm.set(p, "bg", b as u64); let v = vm.new("android/widget/ListView", Data::None); vw(vm, v).ctx = r(a[1]); vm.set(p, "view", v as u64); NOTHING }), ("setAnchorView", |vm, a, _| { vm.set(r(a[0]), "anchor", a[1]); NOTHING }), ("setAdapter", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); list::set_adapter(vm, v, r(a[1]))?; NOTHING }), ("setOnItemClickListener", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); on(vm, v, "item", r(a[1])); NOTHING }), ("setModal", |vm, a, _| { vm.set(r(a[0]), "focus", a[1]); NOTHING }), ("setContentWidth", |vm, a, _| { vm.set(r(a[0]), "w", a[1]); NOTHING }), ("getListView", gf_!("view")), ("show", |vm, a, _| { let p = r(a[0]); let v = r(vm.get(p, "anchor")); if vm.get(p, "w") as i32 == WRAP && v != 0 { let w = vw(vm, v).w(); vm.set(p, "w", w as u64) } show_popup(vm, p, v, None, (0, 0), 3)?; NOTHING })]);
    g.same("androidx/appcompat/widget/ListPopupWindow", "android/widget/ListPopupWindow", "");

    // A message at the bottom, with an action.
    g.def("com/google/android/material/snackbar/BaseTransientBottomBar", ob, "", "v text act actL dur root cbs", &[
        ("show", |vm, a, _| { let s = r(a[0]); if vm.get(s, "root") != 0 { return NOTHING } let v = r(vm.get(s, "v")); let c = vw(vm, v).ctx; let ctx = base_activity(vm, c); let row = linear(vm, c, false); if let Kind::Linear { gravity, .. } = &mut vw(vm, row).kind { *gravity = 0x10 } pad(vm, row, 16.0, 4.0, 4.0, 4.0); let q = 4.0 * vm.ui.density; vw(vm, row).bg = dr::make(vm, dr::Kind::Shape(Box::new(dr::ShapeInfo { color: Some(dr::plain(0xff323232)), radii: [q; 4], ..Default::default() }))); let t = r(vm.get(s, "text")); let t = label(vm, c, t, 14.0, 0xffffffff)?; pad(vm, t, 0.0, 10.0, 8.0, 10.0); let p = lin(vm, 0, WRAP, 1.0); add_view(vm, row, t, -1, p)?; let act = r(vm.get(s, "act")); if act != 0 { let b = button(vm, c, act)?; if let Some(x) = text(vm, b) { x.color = dr::plain(0xff8ab4f8) } let l = vm.new("azz/SnackClick", Data::None); vm.set(l, "s", a[0]); on(vm, b, "click", l); add_view(vm, row, b, -1, 0)? } let (w, m) = (vm.ui.w, vm.ui.px(8.0)); let p = window_params(vm, (w - 2 * m).min(vm.ui.px(560.0)), WRAP); vm.set(p, "gravity", 0x51); vm.set(p, "y", m as u64); vw(vm, row).lp = p; vm.set(s, "root", row as u64); vm.set(s, "ctx", ctx as u64); open_window(vm, 0, row, false, false, false)?; if let Some(w) = vm.ui.windows.last_mut() { w.keys = act != 0 && vm.ui.tv } let d = vm.get(s, "dur") as i32; if d != -2 { let k = vm.str("dismiss()V"); later(vm, Job::Call, [a[0], k as u64, 0, 0], if d == 0 { 2750 } else if d < 0 { 1500 } else { d as i64 }); } NOTHING }),
        ("dismiss", |vm, a, _| { let v = r(vm.get(r(a[0]), "root")); if v != 0 { close_window(vm, v)?; vm.set(r(a[0]), "root", 0); let l = r(vm.get(r(a[0]), "cbs")); if l != 0 { vm.call(l, "onDismissed(Ljava/lang/Object;I)V", &[a[0], 2])?; } } NOTHING }), ("isShown", |vm, a, _| z(vm.get(r(a[0]), "root") != 0)), ("addCallback", |vm, a, _| { vm.set(r(a[0]), "cbs", a[1]); Ok(a[0]) }), ("setCallback", |vm, a, _| { vm.set(r(a[0]), "cbs", a[1]); Ok(a[0]) }), ("setDuration", |vm, a, _| { vm.set(r(a[0]), "dur", a[1]); Ok(a[0]) }), ("setAnchorView", |_, a, _| Ok(a[0])), ("setAnimationMode", |_, a, _| Ok(a[0])), ("getView", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let c = vw(vm, v).ctx; o(linear(vm, c, false)) }), ("getContext", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); o(vw(vm, v).ctx) }),
    ]);
    g.def("com/google/android/material/snackbar/BaseTransientBottomBar$BaseCallback", ob, "", "", &[("<init>", no), ("onShown", no), ("onDismissed", no)]);
    g.def("com/google/android/material/snackbar/Snackbar$Callback", "com/google/android/material/snackbar/BaseTransientBottomBar$BaseCallback", "", "", &[]);
    g.def("com/google/android/material/snackbar/Snackbar", "com/google/android/material/snackbar/BaseTransientBottomBar", "", "", &[("make", |vm, a, m| { let k = m.argc() - 3; let s = vm.new("com/google/android/material/snackbar/Snackbar", Data::None); let t = arg_text(vm, a[k + 1], m, k + 1); for (n, v) in [("v", a[k]), ("text", t as u64), ("dur", a[k + 2])] { vm.set(s, n, v) } o(s) }), ("setText", bset!("text")), ("setAction", bbtn!("act", "actL")), ("setActionTextColor", |_, a, _| Ok(a[0])), ("setTextColor", |_, a, _| Ok(a[0])), ("setBackgroundTint", |_, a, _| Ok(a[0])), ("setMaxInlineActionWidth", |_, a, _| Ok(a[0])), ("setTextMaxLines", |_, a, _| Ok(a[0]))]);
    g.def("azz/SnackClick", ob, "android/view/View$OnClickListener", "s", &[("onClick", |vm, a, _| { let s = r(vm.get(r(a[0]), "s")); let l = r(vm.get(s, "actL")); if l != 0 { vm.call(l, "onClick(Landroid/view/View;)V", &[a[1]])?; } vm.call(s, "dismiss()V", &[])?; NOTHING })]);
}
