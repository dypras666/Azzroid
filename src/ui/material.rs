//! What Material's widgets look like and do beyond Android's own: the styles that a theme gives
//! them, text fields with labels, groups of chips and of buttons.
use super::drawable as dr;
use super::inflate::{dim, drawable, flag, flt, num, states, string, Set};
use super::paint::*;
use super::view::*;
use super::widget::*;
use super::*;

type Done = Result<(), Stop>;
type M = (&'static str, Native);

// ---- themes ----------------------------------------------------------------------------------

/// Do something under a theme that a view lays over the one in use.
pub fn under<T>(vm: &mut Vm, over: u32, f: impl FnOnce(&mut Vm) -> T) -> T {
    if over == 0 { return f(vm) }
    let old = (vm.ui.theme.clone(), vm.ui.dark, vm.ui.accent);
    vm.ui.use_theme(over, true);
    let r = f(vm);
    (vm.ui.theme, vm.ui.dark, vm.ui.accent) = old;
    r
}
/// The overlay that holds for a view: its own or that of the nearest view around it.
pub fn overlay(vm: &Vm, v: Ref) -> u32 { let mut v = v; while let Some(w) = view(vm, v) { if w.over != 0 { return w.over } v = w.parent; if v == 0 { break } } 0 }

/// Which attribute of a theme names the style of a widget. The first part are Material's own
/// widgets, whose looks are all in their styles. Of the others only what the app itself adds
/// counts: the rest is how Azzroid draws them anyway.
const STYLES: &[(&str, &str, bool)] = &[
    ("ExtendedFloatingActionButton", "extendedFloatingActionButtonStyle", true), ("FloatingActionButton", "floatingActionButtonStyle", true), ("MaterialButton", "materialButtonStyle", true), ("ChipGroup", "chipGroupStyle", true), ("Chip", "chipStyle", true),
    ("TextInputLayout", "textInputStyle", true), ("MaterialCardView", "materialCardViewStyle", true), ("BottomNavigationView", "bottomNavigationStyle", true), ("NavigationView", "navigationViewStyle", true), ("TabLayout", "tabStyle", true), ("AppBarLayout", "appBarLayoutStyle", true),
    ("Toolbar", "toolbarStyle", true), ("MaterialButtonToggleGroup", "materialButtonToggleGroupStyle", true),
    ("CardView", "cardViewStyle", false), ("CheckBox", "checkboxStyle", false), ("RadioButton", "radioButtonStyle", false), ("SwitchCompat", "switchStyle", false), ("Switch", "switchStyle", false), ("CompoundButton", "", false), ("Button", "buttonStyle", false), ("ImageButton", "imageButtonStyle", false),
    ("AutoCompleteTextView", "autoCompleteTextViewStyle", false), ("EditText", "editTextStyle", false), ("Spinner", "spinnerStyle", false), ("RatingBar", "ratingBarStyle", false), ("SeekBar", "seekBarStyle", false), ("ProgressBar", "progressBarStyle", false), ("ListView", "listViewStyle", false), ("TextView", "textViewStyle", false),
];
fn from_library(n: &str) -> bool { let n = n.trim_start_matches("style/").trim_start_matches("Base.").trim_start_matches("Platform."); ["Widget.AppCompat", "Widget.Material", "Widget.Design", "Widget.Holo", "Widget.Leanback", "Widget.Support", "Widget.Compat", "V7.", "V14.", "V21.", "V22.", "V23.", "V26.", "V28.", "AlertDialog.AppCompat", "TextAppearance.AppCompat", "TextAppearance.Material", "TextAppearance.Design"].iter().any(|p| n.starts_with(p)) }

/// The values that the theme gives every widget of a kind.
pub fn defaults(vm: &mut Vm, v: Ref, material_button: bool) -> Rc<Vec<(u32, Raw)>> {
    thread_local! { static NONE: Rc<Vec<(u32, Raw)>> = Rc::default() }
    let none = NONE.with(|n| n.clone());
    let mut b = vm.native_base(vm.class_of(v));
    let (name, whole) = if material_button { ("materialButtonStyle", true) } else {
        loop {
            let short = b.rsplit('/').next().unwrap_or("");
            if let Some(s) = STYLES.iter().find(|s| s.0 == short) { break (s.1, s.2) }
            match vm.reg.map.get(b) { Some(d) if !d.sup.is_empty() => b = d.sup, _ => return none }
        }
    };
    if name.is_empty() { return none }
    let key = (Rc::as_ptr(&vm.ui.theme) as usize, name);
    if let Some(d) = vm.ui.defaults.get(&key) { return d.1.clone() }
    let own = vm.ui.attr_id(name);
    let v = vm.ui.theme.get(&own).filter(|_| own != 0).or_else(|| system_attr(name).and_then(|a| vm.ui.theme.get(&a))).copied();
    let mut at = v.map_or(0, |v| vm.ui.style_id(v));
    let o = if at == 0 { none } else if whole { vm.ui.style(at) } else {
        let mut o: Vec<(u32, Raw)> = vec![];
        for _ in 0..20 {
            if at == 0 || at >> 24 == 1 || vm.ui.table.name(at).is_some_and(|n| from_library(&n)) { break }
            let Some((up, items)) = vm.ui.bag(at) else { break };
            for (k, v) in items { if !o.iter().any(|x| x.0 == *k) { o.push((*k, *v)) } }
            at = up;
        }
        Rc::new(o)
    };
    // The theme is kept with the answer, so that its address is not used again.
    vm.ui.defaults.insert(key, (vm.ui.theme.clone(), o.clone()));
    o
}
fn themed(vm: &Vm, n: &str, or: u32) -> u32 { vm.ui.themed(n).filter(|c| c.is_color()).map_or(or, |c| c.data) }
pub fn paint(vm: &mut Vm, v: Ref, n: &str) -> Option<dr::States> { vw(vm, v).paints.iter().find(|p| p.0 == n).map(|p| p.1.clone()) }
/// Remember colours that a widget draws with later.
pub fn keep(vm: &mut Vm, v: Ref, s: &Set, names: &[&'static str]) { for n in names { if let Some(c) = states(vm, s, n) { let w = vw(vm, v); w.paints.retain(|p| p.0 != *n); w.paints.push((n, c)) } } }

/// The corners of a widget: its own radius, or that of the shape its style names. Half as round
/// as it is high comes out as a very large number.
pub fn radius(vm: &mut Vm, s: &Set) -> Option<f32> {
    for n in ["cornerRadius", "chipCornerRadius", "cardCornerRadius", "boxCornerRadiusTopStart"] { if let Some(r) = flt(vm, s, n) { return Some(r) } }
    for n in ["shapeAppearanceOverlay", "shapeAppearance"] {
        let Some(a) = s.get(n) else { continue };
        let id = vm.ui.style_id(a.val);
        if id == 0 { continue }
        let st = vm.ui.style(id);
        for n in ["cornerSize", "cornerSizeTopLeft"] {
            let k = vm.ui.attr_id(n);
            if let Some(v) = st.iter().find(|x| x.0 == k && k != 0).and_then(|x| vm.ui.deref(x.1)) { return Some(if v.ty == FRACTION { if v.complex() >= 0.3 { 1e4 } else { v.complex() * 100.0 } } else { v.pixels(vm.ui.density) }) }
        }
    }
    None
}
fn ripple(vm: &mut Vm, s: &Set, fill: u32) -> u32 { states(vm, s, "rippleColor").map(|c| dr::pick(&c, &[dr::ENABLED, dr::PRESSED])).filter(|c| c >> 24 != 0).unwrap_or(if fill >> 24 > 100 && is_dark(fill) { 0x40ffffff } else { 0x24000000 }) }

/// The background of a MaterialButton, from its style.
pub fn button(vm: &mut Vm, v: Ref, s: &Set) {
    let d = vm.ui.density;
    let fill = states(vm, s, "backgroundTint").unwrap_or_else(|| { let c = themed(vm, "colorPrimary", vm.ui.accent); dr::plain(c) });
    let c = dr::pick(&fill, &[dr::ENABLED]);
    let line = flt(vm, s, "strokeWidth").unwrap_or(0.0);
    let sh = dr::ShapeInfo { color: Some(fill), stroke: line, stroke_color: states(vm, s, "strokeColor"), radii: [radius(vm, s).unwrap_or(4.0 * d); 4], ..Default::default() };
    let sh = dr::make(vm, dr::Kind::Shape(Box::new(sh)));
    let six = (6.0 * d) as i32;
    let i = (dim(vm, s, "insetLeft").unwrap_or(0), dim(vm, s, "insetTop").unwrap_or(six), dim(vm, s, "insetRight").unwrap_or(0), dim(vm, s, "insetBottom").unwrap_or(six));
    let sh = dr::make(vm, dr::Kind::Inset(sh, i));
    let color = ripple(vm, s, c);
    vw(vm, v).bg = dr::make(vm, dr::Kind::Ripple { color, inner: sh });
}

/// Material 3 puts a pill behind the chosen picture of a navigation bar.
pub fn indicator(vm: &mut Vm, v: Ref, s: &Set) {
    let Some(id) = s.get("itemActiveIndicatorStyle").map(|a| vm.ui.style_id(a.val)).filter(|i| *i != 0) else { return };
    let c = vm.ui.style(id).iter().find(|x| x.0 == 0x0101_01a5).map(|x| x.1).and_then(|c| vm.states(c));
    if let Some(c) = c { vw(vm, v).paints.push(("pill", c)); vm.set(v, "pill", 1) }
}
/// The picture of an item of a navigation bar, on its pill if there are any.
pub fn pill(vm: &mut Vm, v: Ref, icon: Ref, chosen: bool) -> Ref {
    let d = vm.ui.density;
    let Some(c) = paint(vm, v, "pill") else { dr::dw(vm, icon).bounds = (0, 0, (24.0 * d) as i32, (24.0 * d) as i32); return icon };
    let sh = dr::ShapeInfo { color: Some(if chosen { c } else { dr::plain(0) }), radii: [16.0 * d; 4], w: (64.0 * d) as i32, h: (32.0 * d) as i32, ..Default::default() };
    let sh = dr::make(vm, dr::Kind::Shape(Box::new(sh)));
    let (x, y) = ((20.0 * d) as i32, (4.0 * d) as i32);
    let l = dr::make(vm, dr::Kind::Layers(vec![(sh, (0, 0, 0, 0), 0, 0, 0), (icon, (x, y, x, y), 0, 0, 0)]));
    dr::dw(vm, l).bounds = (0, 0, (64.0 * d) as i32, (32.0 * d) as i32);
    l
}

// ---- chips -----------------------------------------------------------------------------------

pub fn chip(vm: &mut Vm, v: Ref, s: &Set) {
    let d = vm.ui.density;
    let h = dim(vm, s, "chipMinHeight").unwrap_or((32.0 * d) as i32);
    let r = radius(vm, s).unwrap_or(1e4).min(h as f32 / 2.0);
    let touch = flag(vm, s, "ensureMinTouchTargetSize") == Some(true);
    let over = if touch { ((48.0 * d) as i32 - h).max(0) / 2 } else { 0 };
    if let Some(c) = states(vm, s, "chipBackgroundColor") {
        let sh = dr::ShapeInfo { color: Some(c.clone()), stroke: flt(vm, s, "chipStrokeWidth").unwrap_or(0.0), stroke_color: states(vm, s, "chipStrokeColor"), radii: [r; 4], ..Default::default() };
        let sh = dr::make(vm, dr::Kind::Shape(Box::new(sh)));
        let sh = dr::make(vm, dr::Kind::Inset(sh, (0, over, 0, over)));
        let color = ripple(vm, s, dr::pick(&c, &[dr::ENABLED]));
        vw(vm, v).bg = dr::make(vm, dr::Kind::Ripple { color, inner: sh });
    }
    let w = vw(vm, v);
    w.min_h = h + 2 * over;
    let seen = |vm: &Vm, a: &str, b: &str, def: bool| flag(vm, s, a).or(flag(vm, s, b)).unwrap_or(def);
    if flag(vm, s, "checkable") == Some(true) { if let Some(t) = text(vm, v) { t.check = 5 } }
    if let Some(i) = drawable(vm, s, "chipIcon").filter(|_| seen(vm, "chipIconVisible", "chipIconEnabled", true)) { on(vm, v, "chipicon", i) }
    if seen(vm, "checkedIconVisible", "checkedIconEnabled", false) { if let Some(i) = drawable(vm, s, "checkedIcon") { if let Some(c) = states(vm, s, "checkedIconTint") { dr::dw(vm, i).tint = Some(c) } on(vm, v, "tick", i) } }
    if let Some(i) = drawable(vm, s, "closeIcon") { if let Some(c) = states(vm, s, "closeIconTint") { dr::dw(vm, i).tint = Some(c) } on(vm, v, "crossicon", i) }
    if let Some(t) = text(vm, v) { t.single = true; t.gravity = 0x10 }
    if seen(vm, "closeIconVisible", "closeIconEnabled", false) { let i = listener(vm, v, "crossicon"); on(vm, v, "cross", i) }
    let w = vw(vm, v);
    w.click = true;
    chip_icons(vm, v)
}
/// Put the right pictures beside a chip's text.
pub fn chip_icons(vm: &mut Vm, v: Ref) {
    let d = vm.ui.density;
    let (own, tick, cross, checked) = (listener(vm, v, "chipicon"), listener(vm, v, "tick"), listener(vm, v, "cross"), vw(vm, v).checked);
    let start = if checked && tick != 0 { tick } else { own };
    for (i, n) in [(start, 20.0), (cross, 18.0)] { if i != 0 { dr::dw(vm, i).bounds = (0, 0, (n * d) as i32, (n * d) as i32) } }
    let Some(t) = text(vm, v) else { return };
    (t.around[0], t.around[2], t.around_pad) = (start, cross, (8.0 * d) as i32);
    t.changed();
    let pad = vw(vm, v).pad;
    let side = |has: bool| ((if has { 8.0 } else { 12.0 }) * d) as i32;
    vw(vm, v).pad = (side(start != 0), pad.1.min((6.0 * d) as i32), side(cross != 0), pad.3.min((6.0 * d) as i32));
    relayout(vm)
}
/// Whether a touch at `x` is on a chip's cross, and if so what the app does then.
pub fn chip_cross(vm: &mut Vm, v: Ref) -> Result<bool, Stop> {
    let l = listener(vm, v, "close");
    if l == 0 || listener(vm, v, "cross") == 0 { return Ok(false) }
    let (o, w) = (origin(vm, v), vw(vm, v).w());
    let x = vm.ui.touch.now.0 as i32 - o.0;
    if x < w - (34.0 * vm.ui.density) as i32 || x > w { return Ok(false) }
    vm.call(l, "onClick(Landroid/view/View;)V", &[v as u64])?;
    Ok(true)
}
const CHIP: &[M] = &[
    ("setCheckable", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.check = if a[1] != 0 { 5 } else { 0 } } NOTHING }), ("isCheckable", |vm, a, _| z(text(vm, r(a[0])).is_some_and(|t| t.check > 0))),
    ("setOnCloseIconClickListener", |vm, a, _| { on(vm, r(a[0]), "close", r(a[1])); NOTHING }),
    ("setCloseIconVisible", |vm, a, m| { let yes = if m.p(0) == "I" { vm.ui.deref(Raw { ty: REF, data: a[1] as u32 }).is_some_and(|v| v.data != 0) } else { a[1] != 0 }; let v = r(a[0]); let mut i = listener(vm, v, "crossicon"); if yes && i == 0 { i = own_picture(vm, "ic_mtrl_chip_close_circle"); on(vm, v, "crossicon", i) } on(vm, v, "cross", if yes { i } else { 0 }); chip_icons(vm, v); NOTHING }),
    ("setCloseIconEnabled", |vm, a, _| { let v = r(a[0]); let i = listener(vm, v, "crossicon"); on(vm, v, "cross", if a[1] != 0 { i } else { 0 }); chip_icons(vm, v); NOTHING }),
    ("isCloseIconVisible", |vm, a, _| z(listener(vm, r(a[0]), "cross") != 0)),
    ("setCloseIcon", |vm, a, _| { on(vm, r(a[0]), "crossicon", r(a[1])); if listener(vm, r(a[0]), "cross") != 0 { on(vm, r(a[0]), "cross", r(a[1])) } chip_icons(vm, r(a[0])); NOTHING }),
    ("setChipIcon", |vm, a, _| { on(vm, r(a[0]), "chipicon", r(a[1])); chip_icons(vm, r(a[0])); NOTHING }), ("setChipIconResource", |vm, a, _| { let i = res_drawable(vm, a[1]); on(vm, r(a[0]), "chipicon", i); chip_icons(vm, r(a[0])); NOTHING }), ("getChipIcon", |vm, a, _| o(listener(vm, r(a[0]), "chipicon"))),
    ("setChipIconVisible", |vm, a, _| { if a[1] == 0 { on(vm, r(a[0]), "chipicon", 0); chip_icons(vm, r(a[0])) } NOTHING }),
    ("setCheckedIconVisible", |vm, a, m| { let v = r(a[0]); if a[1] == 0 { on(vm, v, "tick", 0) } else if m.p(0) == "Z" && listener(vm, v, "tick") == 0 { let i = own_picture(vm, "ic_mtrl_chip_checked_black"); on(vm, v, "tick", i) } chip_icons(vm, v); NOTHING }),
    ("setChipBackgroundColor", |vm, a, _| { if let Some(c) = color_list(vm, r(a[1])) { tint_shape(vm, r(a[0]), c, None) } NOTHING }), ("setChipBackgroundColorResource", |vm, a, _| { if let Some(c) = vm.states(Raw { ty: REF, data: a[1] as u32 }) { tint_shape(vm, r(a[0]), c, None) } NOTHING }),
    ("setChipStrokeColor", |vm, a, _| { let c = color_list(vm, r(a[1])); stroke(vm, r(a[0]), c, None); NOTHING }), ("setChipStrokeColorResource", |vm, a, _| { let c = vm.states(Raw { ty: REF, data: a[1] as u32 }); stroke(vm, r(a[0]), c, None); NOTHING }), ("setChipStrokeWidth", |vm, a, _| { stroke(vm, r(a[0]), None, Some(gf(a[1]))); NOTHING }),
    ("setChipCornerRadius", |vm, a, _| { corner(vm, r(a[0]), gf(a[1])); NOTHING }), ("setChipMinHeight", |vm, a, _| { vw(vm, r(a[0])).min_h = gf(a[1]) as i32; relayout(vm); NOTHING }),
];
const BUTTON: &[M] = &[
    ("setCheckable", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.check = if a[1] != 0 { 5 } else { 0 } } NOTHING }), ("isCheckable", |vm, a, _| z(text(vm, r(a[0])).is_some_and(|t| t.check > 0))),
    ("setStrokeColor", |vm, a, _| { let c = color_list(vm, r(a[1])); stroke(vm, r(a[0]), c, None); NOTHING }), ("setStrokeColorResource", |vm, a, _| { let c = vm.states(Raw { ty: REF, data: a[1] as u32 }); stroke(vm, r(a[0]), c, None); NOTHING }), ("setStrokeWidth", |vm, a, _| { stroke(vm, r(a[0]), None, Some(a[1] as i32 as f32)); NOTHING }), ("setStrokeWidthResource", |vm, a, _| { let w = vm.ui.deref(Raw { ty: REF, data: a[1] as u32 }).map(|v| v.pixels(vm.ui.density)); stroke(vm, r(a[0]), None, w); NOTHING }),
    ("setBackgroundColor", |vm, a, _| { tint_shape(vm, r(a[0]), dr::plain(a[1] as u32), None); NOTHING }), ("setBackgroundTintList", |vm, a, _| { if let Some(c) = color_list(vm, r(a[1])) { tint_shape(vm, r(a[0]), c, None) } NOTHING }),
    ("setIconTint", |vm, a, _| { if let Some(c) = color_list(vm, r(a[1])) { let i = text(vm, r(a[0])).map_or(0, |t| t.around[0]); if i != 0 { dr::dw(vm, i).tint = Some(c) } } dirty(vm); NOTHING }),
    ("addOnCheckedChangeListener", |vm, a, _| { on(vm, r(a[0]), "picked", r(a[1])); NOTHING }),
];
/// The shape inside a button's or chip's background.
fn shape_of(vm: &mut Vm, v: Ref) -> Option<&mut dr::ShapeInfo> {
    let mut d = vw(vm, v).bg;
    for _ in 0..6 { if d == 0 { return None } match &dr::dw(vm, d).kind { dr::Kind::Ripple { inner, .. } | dr::Kind::Inset(inner, _) => d = *inner, dr::Kind::Shape(_) => break, _ => return None } }
    match &mut dr::dw(vm, d).kind { dr::Kind::Shape(s) => Some(s), _ => None }
}
/// Give a widget's background another colour, keeping its shape.
pub fn tint_shape(vm: &mut Vm, v: Ref, c: dr::States, _more: Option<()>) { if let Some(s) = shape_of(vm, v) { s.color = Some(c); s.grad.clear() } else { vw(vm, v).bg_tint = Some(c) } dirty(vm) }
fn stroke(vm: &mut Vm, v: Ref, c: Option<dr::States>, w: Option<f32>) { if let Some(s) = shape_of(vm, v) { if c.is_some() { s.stroke_color = c } if let Some(w) = w { s.stroke = w } } dirty(vm) }
/// A picture of the Material library that the app carries with it.
fn own_picture(vm: &mut Vm, n: &str) -> Ref { vm.ui.table.id(&format!("drawable/{n}")).map_or(0, |id| res_drawable(vm, id as u64)) }

// ---- groups ----------------------------------------------------------------------------------

/// Children in rows, as many in each as fit. Gives each child's place and the size of it all.
pub fn flow(vm: &mut Vm, v: Ref, width: i32) -> (Vec<(Ref, i32, i32)>, i32, i32) {
    let Kind::Flow { gx, gy, one } = vw(vm, v).kind else { return (vec![], 0, 0) };
    let pad = vw(vm, v).pad;
    let end = width - pad.2;
    let (mut x, mut y, mut row, mut far) = (pad.0, pad.1, 0, 0);
    let mut o = vec![];
    for k in vw(vm, v).kids.clone() {
        let w = vw(vm, k);
        if w.vis == 8 { continue }
        let (mw, mh) = (w.mw, w.mh);
        let m = lp(vm, k).m;
        if x > pad.0 && x + m.0 + mw + m.2 > end && !one { x = pad.0; y += row + gy; row = 0 }
        o.push((k, x + m.0, y + m.1));
        x += m.0 + mw + m.2;
        far = far.max(x);
        x += gx;
        row = row.max(mh + m.1 + m.3);
    }
    (o, far + pad.2, y + row + pad.3)
}
/// One child of a group was chosen or left: tell the others, then the app.
pub fn group_changed(vm: &mut Vm, g: Ref, v: Ref, yes: bool) -> Result<bool, Stop> {
    let (chips, buttons) = (base_is(vm, g, "ChipGroup"), base_is(vm, g, "MaterialButtonToggleGroup"));
    if !chips && !buttons { return Ok(false) }
    if vm.get(g, "busy") != 0 { return Ok(true) }
    let (one, must) = (vm.get(g, "one") != 0, vm.get(g, "must") != 0);
    vm.set(g, "busy", 1);
    let res = (|| -> Result<bool, Stop> {
        if yes && one { for k in vw(vm, g).kids.clone() { if k != v && vw(vm, k).checked { set_checked(vm, k, false)?; if buttons { tell_button(vm, g, k, false)? } } } }
        if !yes && must && !vw(vm, g).kids.clone().iter().any(|k| vw(vm, *k).checked) { set_checked(vm, v, true)?; return Ok(false) }
        Ok(true)
    })();
    vm.set(g, "busy", 0);
    if !res? { return Ok(true) }
    if buttons { tell_button(vm, g, v, yes)?; return Ok(true) }
    let on_: Vec<i32> = chosen(vm, g);
    let l = listener(vm, g, "group");
    if l != 0 && one { let id = on_.first().copied().unwrap_or(-1); vm.call(l, "onCheckedChanged(Lcom/google/android/material/chip/ChipGroup;I)V", &[g as u64, id as u32 as u64])?; }
    let l = listener(vm, g, "groups");
    if l != 0 { let ids = ids(vm, on_); vm.call(l, "onCheckedChanged(Lcom/google/android/material/chip/ChipGroup;Ljava/util/List;)V", &[g as u64, ids as u64])?; }
    Ok(true)
}
fn tell_button(vm: &mut Vm, g: Ref, k: Ref, yes: bool) -> Done { let id = vw(vm, k).id; for l in vw(vm, g).on.iter().filter(|x| x.0 == "pick").map(|x| x.1).collect::<Vec<_>>() { vm.call(l, "onButtonChecked(Lcom/google/android/material/button/MaterialButtonToggleGroup;IZ)V", &[g as u64, id as u32 as u64, yes as u64])?; } Ok(()) }
fn chosen(vm: &mut Vm, g: Ref) -> Vec<i32> { let mut o = vec![]; for k in vw(vm, g).kids.clone() { let w = vw(vm, k); if w.checked { o.push(w.id) } } o }
fn ids(vm: &mut Vm, v: Vec<i32>) -> Ref { let v: Vec<Ref> = v.into_iter().map(|n| vm.int(n)).collect(); vm.list_of(v) }
const PICKS: &[M] = &[
    ("check", |vm, a, _| { let k = find(vm, r(a[0]), a[1] as i32); if k != 0 { set_checked(vm, k, true)? } NOTHING }), ("uncheck", |vm, a, _| { let k = find(vm, r(a[0]), a[1] as i32); if k != 0 { set_checked(vm, k, false)? } NOTHING }),
    ("clearCheck", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { set_checked(vm, k, false)? } NOTHING }), ("clearChecked", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { set_checked(vm, k, false)? } NOTHING }),
    ("getCheckedChipId", |vm, a, _| { let c = chosen(vm, r(a[0])); i(c.first().copied().unwrap_or(-1)) }), ("getCheckedButtonId", |vm, a, _| { let c = chosen(vm, r(a[0])); i(c.first().copied().unwrap_or(-1)) }), ("getCheckedChipIds", |vm, a, _| { let c = chosen(vm, r(a[0])); o(ids(vm, c)) }), ("getCheckedButtonIds", |vm, a, _| { let c = chosen(vm, r(a[0])); o(ids(vm, c)) }),
    ("setOnCheckedChangeListener", |vm, a, _| { on(vm, r(a[0]), "group", r(a[1])); NOTHING }), ("setOnCheckedStateChangeListener", |vm, a, _| { on(vm, r(a[0]), "groups", r(a[1])); NOTHING }), ("addOnButtonCheckedListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("pick", r(a[1]))); NOTHING }), ("removeOnButtonCheckedListener", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.0 != "pick" || x.1 != r(a[1])); NOTHING }), ("clearOnButtonCheckedListeners", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.0 != "pick"); NOTHING }),
    ("setSingleSelection", |vm, a, _| { vm.set(r(a[0]), "one", (a[1] != 0) as u64); NOTHING }), ("isSingleSelection", |vm, a, _| z(vm.get(r(a[0]), "one") != 0)), ("setSelectionRequired", |vm, a, _| { vm.set(r(a[0]), "must", (a[1] != 0) as u64); NOTHING }),
    ("setChipSpacing", |vm, a, _| { if let Kind::Flow { gx, gy, .. } = &mut vw(vm, r(a[0])).kind { (*gx, *gy) = (a[1] as i32, a[1] as i32) } relayout(vm); NOTHING }), ("setChipSpacingHorizontal", |vm, a, _| { if let Kind::Flow { gx, .. } = &mut vw(vm, r(a[0])).kind { *gx = a[1] as i32 } relayout(vm); NOTHING }), ("setChipSpacingVertical", |vm, a, _| { if let Kind::Flow { gy, .. } = &mut vw(vm, r(a[0])).kind { *gy = a[1] as i32 } relayout(vm); NOTHING }),
    ("setSingleLine", |vm, a, _| { if let Kind::Flow { one, .. } = &mut vw(vm, r(a[0])).kind { *one = a[1] != 0 } relayout(vm); NOTHING }),
];
pub fn group(vm: &mut Vm, v: Ref, s: &Set) {
    let (one, must) = (flag(vm, s, "singleSelection") == Some(true), flag(vm, s, "selectionRequired") == Some(true));
    vm.set(v, "one", one as u64);
    vm.set(v, "must", must as u64);
    let all = dim(vm, s, "chipSpacing");
    let (h, w, l) = (dim(vm, s, "chipSpacingHorizontal").or(all), dim(vm, s, "chipSpacingVertical").or(all), flag(vm, s, "singleLine"));
    if let Kind::Flow { gx, gy, one } = &mut vw(vm, v).kind { if let Some(h) = h { *gx = h } if let Some(w) = w { *gy = w } if let Some(l) = l { *one = l } }
}

// ---- text fields -----------------------------------------------------------------------------

/// The attributes of a TextInputLayout.
pub fn text_input(vm: &mut Vm, v: Ref, s: &Set) -> Done {
    let boxed = num(vm, s, "boxBackgroundMode").unwrap_or(0);
    vm.set(v, "mode", boxed as u32 as u64);
    for (n, f) in [("hint", "hint"), ("helperText", "help"), ("prefixText", "prefix"), ("suffixText", "suffix"), ("placeholderText", "place")] { if let Some(t) = string(vm, s, n) { let t = vm.str(&t); vm.set(v, f, t as u64) } }
    if flag(vm, s, "hintEnabled") == Some(false) { vm.set(v, "plain", 1) }
    if flag(vm, s, "counterEnabled") == Some(true) { vm.set(v, "count", 1) }
    if let Some(n) = num(vm, s, "counterMaxLength") { vm.set(v, "max", n as u32 as u64) }
    let end = num(vm, s, "endIconMode").unwrap_or(if flag(vm, s, "passwordToggleEnabled") == Some(true) { 1 } else { 0 });
    vm.set(v, "end", end as u32 as u64);
    if let Some(d) = drawable(vm, s, "endIconDrawable") { on(vm, v, "endpic", d) }
    if let Some(d) = drawable(vm, s, "startIconDrawable") { on(vm, v, "startpic", d) }
    if let Some(q) = radius(vm, s) { vw(vm, v).corner = q }
    keep(vm, v, s, &["boxStrokeColor", "boxBackgroundColor", "hintTextColor", "endIconTint", "startIconTint", "boxStrokeErrorColor"]);
    message(vm, v)
}
/// The text field inside, if it is there yet.
fn edit_of(vm: &mut Vm, v: Ref) -> Ref { fn go(vm: &mut Vm, v: Ref) -> Ref { if text(vm, v).is_some_and(|t| t.edit) { return v } for k in vw(vm, v).kids.clone() { let f = go(vm, k); if f != 0 { return f } } 0 } go(vm, v) }
/// A child is being added. A text field gets its frame, with the label and the icons; a button in
/// a group can be chosen.
pub fn adopt(vm: &mut Vm, p: Ref, k: Ref, l: Ref) -> Result<bool, Stop> {
    if base_is(vm, p, "MaterialButtonToggleGroup") { if let Some(t) = text(vm, k) { if t.check == 0 { t.check = 5 } } return Ok(false) }
    if base_is(vm, k, "TabItem") {
        let t = vm.new("com/google/android/material/tabs/TabLayout$Tab", Data::None);
        for f in ["text", "icon", "custom"] { let x = vm.get(k, f); vm.set(t, f, x) }
        add_tab(vm, p, t)?;
        return Ok(true);
    }
    if !base_is(vm, p, "TextInputLayout") || vm.get(p, "box") != 0 || !text(vm, k).is_some_and(|t| t.edit) { return Ok(false) }
    let d = vm.ui.density;
    let px = |n: f32| (n * d + 0.5) as i32;
    let ctx = vw(vm, p).ctx;
    let mode = vm.get(p, "mode") as i32;
    let l = if l != 0 { l } else { vw(vm, k).lp };
    let b = vm.new("android/widget/FrameLayout", Data::None);
    (vw(vm, b).ctx, vw(vm, b).field) = (ctx, 1);
    vm.set(p, "box", b as u64);
    add_view(vm, p, b, 0, l)?;
    let h = if l == 0 { -2 } else { geti(vm, l, "height") };
    // The field's own hint becomes the label.
    let mut label = r(vm.get(p, "hint"));
    let plain = vm.get(p, "plain") != 0;
    if !plain { let own: String = text(vm, k).map_or(String::new(), |t| t.hint.iter().collect()); if label == 0 && !own.is_empty() { label = vm.str(&own); vm.set(p, "hint", label as u64) } if label != 0 { if let Some(t) = text(vm, k) { t.hint = Rc::new(vec![]); t.changed() } } }
    let named = label != 0 && !plain;
    if mode != 0 {
        let normal = vw(vm, k).pad == ((4.0 * d + 0.5) as i32, (10.0 * d + 0.5) as i32, (4.0 * d + 0.5) as i32, (11.0 * d + 0.5) as i32);
        let w = vw(vm, k);
        w.bg = 0;
        if normal { w.pad = (px(16.0), if mode == 1 && named { px(24.0) } else { px(16.0) }, px(16.0), if mode == 1 && named { px(8.0) } else { px(16.0) }); w.min_h = px(56.0) }
        if let Some(t) = text(vm, k) { if t.size == 18.0 * d { t.size = 16.0 * d; t.changed() } if t.input & 0x20000 == 0 { t.gravity = t.gravity & !0x70 | 0x10 } }
    }
    vw(vm, b).pad.1 = if !named { 0 } else { match mode { 2 => px(8.0), 1 => 0, _ => px(14.0) } };
    let words = |vm: &Vm, f: &str| -> String { let t = r(vm.get(p, f)); if t == 0 { String::new() } else { vm.s(t) } };
    let wide = |vm: &Vm, s: &str| if s.is_empty() { 0 } else { text_width(&Paint { size: 16.0 * vm.ui.density, ..Default::default() }, s).ceil() as i32 + px(2.0) };
    let (a, z_) = (words(vm, "prefix"), words(vm, "suffix"));
    let (a, z_) = (wide(vm, &a), wide(vm, &z_));
    let (start, end) = (listener(vm, p, "startpic"), vm.get(p, "end") as i32);
    let w = vw(vm, k);
    w.pad.0 += a + if start != 0 { px(32.0) } else { 0 };
    w.pad.2 += z_ + if end != 0 { px(32.0) } else { 0 };
    let q = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, h);
    vm.set(q, "gravity", 0x10);
    add_view(vm, b, k, -1, q)?;
    if start != 0 { icon(vm, p, b, start, false)?; }
    end_icon(vm, p)?;
    Ok(true)
}
fn icon(vm: &mut Vm, p: Ref, b: Ref, d: Ref, end: bool) -> Result<Ref, Stop> {
    let den = vm.ui.density;
    let v = vm.new("android/widget/ImageView", Data::None);
    let ctx = vw(vm, p).ctx;
    let grey = if vm.ui.dark { 0xb3ffffff } else { 0x99000000 };
    let tint = paint(vm, p, if end { "endIconTint" } else { "startIconTint" }).unwrap_or_else(|| dr::plain(grey));
    let w = vw(vm, v);
    (w.ctx, w.click) = (ctx, end);
    if let Kind::Image(i) = &mut w.kind { (i.d, i.scale, i.tint) = (d, 5, Some(tint)) }
    let q = new_lp(vm, "android/widget/FrameLayout$LayoutParams", (48.0 * den) as i32, (48.0 * den) as i32);
    vm.set(q, "gravity", if end { 0x15 } else { 0x13 });
    add_view(vm, b, v, -1, q)?;
    Ok(v)
}
/// The button at the end of a field: show the password, clear, open the list, or the app's own.
fn end_icon(vm: &mut Vm, p: Ref) -> Done {
    let (b, mode) = (r(vm.get(p, "box")), vm.get(p, "end") as i32);
    if b == 0 { return Ok(()) }
    let old = r(vm.get(p, "endview"));
    if old != 0 { remove_view(vm, old)?; vm.set(p, "endview", 0) }
    if mode == 0 { return Ok(()) }
    let mut d = listener(vm, p, "endpic");
    if d == 0 { d = own_picture(vm, match mode { 1 => "design_password_eye", 2 => "mtrl_ic_cancel", 3 => "mtrl_dropdown_arrow", _ => "" }) }
    if d == 0 && mode == 3 { d = dr::make(vm, dr::Kind::Mark(2)) }
    let v = icon(vm, p, b, d, true)?;
    vm.set(p, "endview", v as u64);
    let own = listener(vm, p, "endclick");
    let l = if own != 0 { own } else { let l = vm.new("azz/FieldIcon", Data::None); vm.set(l, "p", p as u64); l };
    on(vm, v, "click", l);
    Ok(())
}
/// The line under a field: the error, else the help.
fn message(vm: &mut Vm, v: Ref) -> Done {
    let (err, help, count) = (r(vm.get(v, "err")), r(vm.get(v, "help")), vm.get(v, "count") != 0);
    let mut t = r(vm.get(v, "row"));
    if t == 0 && err == 0 && help == 0 && !count { return Ok(()) }
    let d = vm.ui.density;
    if t == 0 {
        let ctx = vw(vm, v).ctx;
        t = new_text(vm, ctx, "");
        if let Some(x) = text(vm, t) { x.size = 12.0 * d }
        let side = if vm.get(v, "mode") == 0 { 4.0 } else { 16.0 };
        let w = vw(vm, t);
        (w.pad, w.field) = (((side * d) as i32, (4.0 * d) as i32, (if count { side + 52.0 } else { side } * d) as i32, 0), 2);
        vm.set(v, "row", t as u64);
        add_view(vm, v, t, -1, 0)?;
    }
    let grey = if vm.ui.dark { 0xb3ffffff } else { 0x99000000 };
    let c = if err != 0 { themed(vm, "colorError", 0xffb00020) } else { grey };
    set_text(vm, t, if err != 0 { err } else { help }, false)?;
    if let Some(x) = text(vm, t) { x.color = dr::plain(c) }
    vw(vm, t).vis = if err != 0 || help != 0 || count { 0 } else { 8 };
    relayout(vm);
    Ok(())
}
/// The frame of a text field with its label, or the counter under it.
pub fn draw_field(vm: &mut Vm, b: Ref, canvas: Ref) -> Done {
    let p = vw(vm, b).parent;
    if p == 0 { return Ok(()) }
    let e = edit_of(vm, p);
    if e == 0 { return Ok(()) }
    let d = vm.ui.density;
    let c = vm.canvas(canvas);
    let ink = if vm.ui.dark { 0xffffffffu32 } else { 0xff000000 };
    let err = vm.get(p, "err") != 0;
    let bad = themed(vm, "colorError", 0xffb00020);
    let (w, h, pad) = { let v = vw(vm, b); (v.w() as f32, v.h() as f32, v.pad) };
    let long = text(vm, e).map_or(0, |t| t.s.len());
    if vw(vm, b).field == 2 {
        if vm.get(p, "count") == 0 { return Ok(()) }
        let max = vm.get(p, "max") as i32;
        let s = if max > 0 { format!("{long}/{max}") } else { long.to_string() };
        let q = Paint { size: 12.0 * d, color: if err || max > 0 && long as i32 > max { bad } else { with_alpha(ink, 0.6) }, ..Default::default() };
        let side = if vm.get(p, "mode") == 0 { 4.0 } else { 16.0 } * d;
        let x = w - side - text_width(&q, &s);
        c.borrow_mut().text(&s, x, pad.1 as f32 + 12.0 * d, &q);
        return Ok(());
    }
    let (focus, enabled) = (vw(vm, e).focused, vw(vm, e).enabled);
    let mode = vm.get(p, "mode") as i32;
    let main = if vm.ui.themed("boxStrokeColor").is_some() || mode != 0 { themed(vm, "colorPrimary", vm.ui.accent) } else { vm.ui.accent };
    let have = { let mut s = vec![]; if enabled { s.push(dr::ENABLED) } if focus { s.push(dr::FOCUSED) } s };
    let line = if err { bad } else { paint(vm, p, "boxStrokeColor").map_or(if focus { main } else { with_alpha(ink, 0.42) }, |s| dr::pick(&s, &have)) };
    let label: String = { let l = r(vm.get(p, "hint")); if l == 0 || vm.get(p, "plain") != 0 { String::new() } else { vm.s(l) } };
    let up = focus || long > 0 || vm.get(p, "prefix") != 0;
    let top = pad.1 as f32;
    let ep = vw(vm, e).pad;
    let small = Paint { size: 12.0 * d, ..Default::default() };
    let lw = text_width(&small, &label);
    let mut dc = c.borrow_mut();
    let q = vm.ui.density * 4.0;
    let round = { let k = view(vm, p).map_or(0.0, |v| v.corner); if k > 0.0 { k.min(28.0 * d) } else { q } };
    let thick = if focus || err && focus { 2.0 * d } else { d };
    match mode {
        1 => {
            let fill = { drop(dc); let f = paint(vm, p, "boxBackgroundColor").map_or(with_alpha(ink, 0.06), |s| dr::pick(&s, &have)); dc = c.borrow_mut(); f };
            let mut s = Shape::default();
            s.rrect(0.0, top, w, h, [round, round, 0.0, 0.0]);
            dc.shape(&s, &Paint::fill(fill));
            dc.rect(0.0, h - thick, w, h, &Paint::fill(line));
        }
        2 => {
            let i = thick / 2.0;
            let (l, t, r_, b_, k) = (i, top + i, w - i, h - i, round.min((h - top) / 2.0));
            let mut s = Shape::default();
            // The line leaves room for the label.
            let (from, to) = if up && !label.is_empty() { (12.0 * d, 20.0 * d + lw) } else { (l + k, l + k) };
            const K: f32 = 0.4477;
            s.mv(to.max(l + k), t);
            s.line(r_ - k, t); s.cubic(r_ - k * K, t, r_, t + k * K, r_, t + k);
            s.line(r_, b_ - k); s.cubic(r_, b_ - k * K, r_ - k * K, b_, r_ - k, b_);
            s.line(l + k, b_); s.cubic(l + k * K, b_, l, b_ - k * K, l, b_ - k);
            s.line(l, t + k); s.cubic(l, t + k * K, l + k * K, t, l + k, t);
            s.line(from.max(l + k), t);
            dc.shape(&s, &Paint { color: line, style: 1, width: thick, ..Default::default() });
        }
        _ => {}
    }
    if !label.is_empty() {
        let color = if !enabled { with_alpha(ink, 0.38) } else if err { bad } else if focus { main } else { with_alpha(ink, 0.6) };
        if up {
            let (x, y) = match mode { 2 => (16.0 * d, top + 4.0 * d), 1 => (16.0 * d, top + 17.0 * d), _ => (ep.0 as f32, 11.0 * d) };
            dc.text(&label, x, y, &Paint { color, ..small });
        } else {
            let size = 16.0 * d;
            let y = if mode == 0 { top + ep.1 as f32 + size } else { top + (h - top) / 2.0 + size * 0.36 };
            dc.text(&label, ep.0 as f32, y, &Paint { size, color, ..Default::default() });
        }
    }
    drop(dc);
    // What stands before and after the text.
    for (f, right) in [("prefix", false), ("suffix", true)] {
        let t = r(vm.get(p, f));
        if t == 0 || !up { continue }
        let s = vm.s(t);
        let q = Paint { size: 16.0 * d, color: with_alpha(ink, 0.6), ..Default::default() };
        let n = text_width(&q, &s);
        let x = if right { w - ep.2 as f32 + 2.0 * d } else { ep.0 as f32 - n - 2.0 * d };
        let y = vw(vm, e).t + baseline(vm, e);
        c.borrow_mut().text(&s, x, y as f32, &q);
    }
    Ok(())
}
const FIELD: &[M] = &[
    ("getEditText", |vm, a, _| o(edit_of(vm, r(a[0])))),
    ("setHint", |vm, a, m| { let s = text_arg(vm, a[1], m, 0); vm.set(r(a[0]), "hint", s as u64); dirty(vm); NOTHING }), ("getHint", |vm, a, _| Ok(vm.get(r(a[0]), "hint"))), ("setHintEnabled", |vm, a, _| { vm.set(r(a[0]), "plain", (a[1] == 0) as u64); dirty(vm); NOTHING }),
    ("setError", |vm, a, m| { let mut s = text_arg(vm, a[1], m, 0); if s != 0 && seq(vm, s)?.is_empty() { s = 0 } vm.set(r(a[0]), "err", s as u64); message(vm, r(a[0]))?; NOTHING }), ("getError", |vm, a, _| Ok(vm.get(r(a[0]), "err"))), ("setErrorEnabled", |vm, a, _| { if a[1] == 0 { vm.set(r(a[0]), "err", 0); message(vm, r(a[0]))? } NOTHING }), ("isErrorEnabled", |vm, a, _| z(vm.get(r(a[0]), "err") != 0)),
    ("setHelperText", |vm, a, m| { let s = text_arg(vm, a[1], m, 0); vm.set(r(a[0]), "help", s as u64); message(vm, r(a[0]))?; NOTHING }), ("getHelperText", |vm, a, _| Ok(vm.get(r(a[0]), "help"))), ("setHelperTextEnabled", |vm, a, _| { if a[1] == 0 { vm.set(r(a[0]), "help", 0); message(vm, r(a[0]))? } NOTHING }),
    ("setCounterEnabled", |vm, a, _| { vm.set(r(a[0]), "count", (a[1] != 0) as u64); message(vm, r(a[0]))?; NOTHING }), ("setCounterMaxLength", |vm, a, _| { vm.set(r(a[0]), "max", a[1]); dirty(vm); NOTHING }), ("getCounterMaxLength", |vm, a, _| i(vm.get(r(a[0]), "max") as i32)),
    ("setPrefixText", |vm, a, _| { vm.set(r(a[0]), "prefix", a[1]); relayout(vm); NOTHING }), ("setSuffixText", |vm, a, _| { vm.set(r(a[0]), "suffix", a[1]); relayout(vm); NOTHING }), ("getPrefixText", |vm, a, _| Ok(vm.get(r(a[0]), "prefix"))), ("getSuffixText", |vm, a, _| Ok(vm.get(r(a[0]), "suffix"))),
    ("setEndIconMode", |vm, a, _| { vm.set(r(a[0]), "end", a[1]); end_icon(vm, r(a[0]))?; NOTHING }), ("getEndIconMode", |vm, a, _| i(vm.get(r(a[0]), "end") as i32)), ("setPasswordVisibilityToggleEnabled", |vm, a, _| { vm.set(r(a[0]), "end", (a[1] != 0) as u64); end_icon(vm, r(a[0]))?; NOTHING }),
    ("setEndIconDrawable", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; on(vm, r(a[0]), "endpic", d); if vm.get(r(a[0]), "end") == 0 { vm.set(r(a[0]), "end", -1i32 as u32 as u64) } end_icon(vm, r(a[0]))?; NOTHING }), ("setEndIconOnClickListener", |vm, a, _| { on(vm, r(a[0]), "endclick", r(a[1])); end_icon(vm, r(a[0]))?; NOTHING }),
    ("setEndIconVisible", |vm, a, _| { let v = r(vm.get(r(a[0]), "endview")); if v != 0 { vw(vm, v).vis = if a[1] != 0 { 0 } else { 8 }; relayout(vm) } NOTHING }),
];
fn press_icon(vm: &mut Vm, a: &[u64], _: &Method) -> R {
    let p = r(vm.get(r(a[0]), "p"));
    let e = edit_of(vm, p);
    if e == 0 { return NOTHING }
    match vm.get(p, "end") as i32 {
        1 => { let v = r(a[1]); let shown = !vw(vm, v).checked; vw(vm, v).checked = shown; if let Some(t) = text(vm, e) { t.password = !shown; t.changed() } relayout(vm) }
        2 => { let s = vm.str(""); set_text(vm, e, s, true)? }
        3 => super::list::open_suggestions(vm, e)?,
        _ => {}
    }
    NOTHING
}

pub fn register(g: &mut Registry) {
    g.def("com/google/android/material/textfield/TextInputLayout", "android/widget/LinearLayout", "", "hint help err prefix suffix place mode plain count max end box row endview", FIELD);
    g.def("azz/FieldIcon", "java/lang/Object", "android/view/View$OnClickListener", "p", &[("onClick", press_icon)]);
    g.def("com/google/android/material/chip/ChipGroup", "android/view/ViewGroup", "", "one must busy", PICKS);
    g.def("com/google/android/material/button/MaterialButtonToggleGroup", "android/widget/LinearLayout", "", "one must busy", PICKS);
    g.add("com/google/android/material/button/MaterialButton", BUTTON);
    g.iface("com/google/android/material/button/MaterialButton$OnCheckedChangeListener", "", &[]);
    g.def("com/google/android/material/chip/Chip", "android/widget/CompoundButton", "", "", CHIP);
    g.def("com/google/android/material/chip/ChipGroup$LayoutParams", "android/view/ViewGroup$MarginLayoutParams", "", "", &[]);
    g.def("com/google/android/material/tabs/TabItem", "android/view/View", "", "text icon custom", &[]);
    for c in ["com/google/android/material/chip/ChipGroup$OnCheckedChangeListener", "com/google/android/material/chip/ChipGroup$OnCheckedStateChangeListener", "com/google/android/material/button/MaterialButtonToggleGroup$OnButtonCheckedListener"] { g.iface(c, "", &[]) }
}
