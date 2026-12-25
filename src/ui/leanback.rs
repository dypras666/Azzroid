//! Android TV's leanback library: rows of cards, used with a remote control.
use super::app::{later, Job};
use super::dialog::{ink, label, lin, linear};
use super::drawable as dr;
use super::view::*;
use super::widget::*;
use super::*;

type Done = Result<(), Stop>;
type M = (&'static str, Native);
const NO: Native = |_, _, _| NOTHING;
macro_rules! sf { ($f:literal) => { |vm, a, _| { vm.set(r(a[0]), $f, a[1]); NOTHING } } }
macro_rules! gf_ { ($f:literal) => { |vm, a, _| Ok(vm.get(r(a[0]), $f)) } }

fn items(vm: &mut Vm, ad: Ref) -> &mut Vec<Ref> { let mut l = vm.get(ad, "list"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(ad, "list", l) } util::list(vm, l) }
/// The adapter's content has changed: every screen that shows it draws its rows again, once.
fn changed(vm: &mut Vm, ad: u64) -> Done { let l = r(vm.get(r(ad), "seen")); if l != 0 { for f in vm.items(l)? { if vm.get(f, "again") == 0 { vm.set(f, "again", 1); let s = vm.str("azzRows()V"); later(vm, Job::Call, [f as u64, s as u64, 0, 0], 0); } } } Ok(()) }
fn see(vm: &mut Vm, ad: Ref, f: Ref) { let mut l = vm.get(ad, "seen"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(ad, "seen", l) } let l = util::list(vm, l); if !l.contains(&f) { l.push(f) } }
fn presenter(vm: &mut Vm, ad: Ref, item: Ref) -> Result<Ref, Stop> { let p = r(vm.get(ad, "one")); if p != 0 { return Ok(p) } let s = r(vm.get(ad, "sel")); if s == 0 { return Ok(0) } Ok(r(vm.call(s, "getPresenter(Ljava/lang/Object;)Landroidx/leanback/widget/Presenter;", &[item as u64])?)) }
fn class_presenter(vm: &mut Vm, s: Ref, item: Ref) -> Result<Ref, Stop> { let l = r(vm.get(s, "l")); if l == 0 || item == 0 { return Ok(0) } let l = vm.items(l)?; let c = vm.class_of(item); for p in l.chunks(2) { if let Data::Class(k) = vm.d(p[0]) { let k = *k; if vm.is_sub(c, k) { let q = p[1]; if vm.is(q, "androidx/leanback/widget/PresenterSelector") { return Ok(r(vm.call(q, "getPresenter(Ljava/lang/Object;)Landroidx/leanback/widget/Presenter;", &[item as u64])?)) } return Ok(q) } } } Ok(0) }

fn rows(vm: &mut Vm, f: Ref) -> Done {
    vm.set(f, "again", 0);
    let b = r(vm.get(f, "rows"));
    if b == 0 { return Ok(()) }
    let ctx = vw(vm, b).ctx;
    // Remember where the remote was: row and card.
    let mut at = None;
    let foc = vm.ui.focus;
    if foc != 0 && inside(vm, foc, b) { at = vw(vm, foc).tags.iter().find(|t| t.0 == -90).map(|t| t.1) }
    for k in vw(vm, b).kids.clone() { remove_view(vm, k)? }
    let ad = r(vm.get(f, "adapter"));
    if ad == 0 { return Ok(()) }
    see(vm, ad, f);
    let grid = r(vm.get(f, "grid"));
    let mut n = 0u32;
    if grid != 0 {
        let cols = (vm.get(grid, "cols") as usize).max(1);
        let l = items(vm, ad).clone();
        for c in l.chunks(cols) { let line = linear(vm, ctx, false); for it in c { card(vm, f, ad, *it, 0, line, &mut n)? } add_view(vm, b, line, -1, 0)? }
    } else {
        for row in items(vm, ad).clone() {
            let head = r(vm.get(row, "head"));
            if head != 0 { let s = r(vm.get(head, "name")); let c = ink(vm, false); let t = label(vm, ctx, s, 18.0, c)?; let d = vm.ui.density; vw(vm, t).pad = ((8.0 * d) as i32, (14.0 * d) as i32, 0, (6.0 * d) as i32); add_view(vm, b, t, -1, 0)? }
            if vm.is(row, "androidx/leanback/widget/DetailsOverviewRow") { details(vm, f, ad, row, b, &mut n)?; continue }
            let inner = r(vm.get(row, "adapter"));
            if inner == 0 { continue }
            see(vm, inner, f);
            let sc = vm.new("android/widget/HorizontalScrollView", Data::None);
            vw(vm, sc).ctx = ctx;
            let line = linear(vm, ctx, false);
            for it in items(vm, inner).clone() { card(vm, f, inner, it, row, line, &mut n)? }
            add_view(vm, sc, line, -1, 0)?;
            let p = lin(vm, -1, -2, 0.0);
            add_view(vm, b, sc, -1, p)?;
        }
    }
    if vm.ui.tv || vm.ui.keys || at.is_some() { let l = touch::focusables(vm, b); let k = l.iter().copied().find(|v| vw(vm, *v).tags.iter().any(|t| t.0 == -90 && Some(t.1) == at)).or(l.first().copied()).unwrap_or(0); if k != 0 && (vm.ui.focus == 0 || at.is_some()) { set_focus(vm, k)?; } }
    Ok(())
}
fn card(vm: &mut Vm, f: Ref, ad: Ref, it: Ref, row: Ref, line: Ref, n: &mut u32) -> Done {
    let p = presenter(vm, ad, it)?;
    if p == 0 { return Ok(()) }
    let h = r(vm.call(p, "onCreateViewHolder(Landroid/view/ViewGroup;)Landroidx/leanback/widget/Presenter$ViewHolder;", &[line as u64])?);
    if h == 0 { return Ok(()) }
    vm.call(p, "onBindViewHolder(Landroidx/leanback/widget/Presenter$ViewHolder;Ljava/lang/Object;)V", &[h as u64, it as u64])?;
    let v = r(vm.get(h, "view"));
    if v == 0 { return Ok(()) }
    let l = vm.new("azz/Card", Data::None);
    for (k, x) in [("f", f), ("it", it), ("h", h), ("row", row)] { vm.set(l, k, x as u64) }
    let w = vw(vm, v);
    w.focus = true;
    w.click = true;
    w.tags.retain(|t| t.0 != -90);
    w.tags.push((-90, *n));
    *n += 1;
    if listener(vm, v, "click") == 0 { on(vm, v, "click", l) }
    if listener(vm, v, "focus") == 0 { on(vm, v, "focus", l) }
    if vw(vm, v).parent != 0 { return Ok(()) }
    let old = vw(vm, v).lp;
    let (pw, ph) = if old != 0 { (vm.get(old, "width") as i32, vm.get(old, "height") as i32) } else { (-2, -2) };
    let q = lin(vm, pw, ph, 0.0);
    let m = vm.ui.px(8.0) as u64;
    for e in ["leftMargin", "topMargin", "rightMargin", "bottomMargin"] { vm.set(q, e, m) }
    add_view(vm, line, v, -1, q)
}
/// The top of a details screen: picture, description, buttons.
fn details(vm: &mut Vm, f: Ref, ad: Ref, row: Ref, b: Ref, n: &mut u32) -> Done {
    let ctx = vw(vm, b).ctx;
    let d = vm.ui.density;
    let line = linear(vm, ctx, false);
    let pic = r(vm.get(row, "pic"));
    if pic != 0 { let v = vm.new("android/widget/ImageView", Data::None); vw(vm, v).ctx = ctx; if let Kind::Image(i) = &mut vw(vm, v).kind { i.d = pic } let (w, h) = dr::size(vm, pic); let q = 200.0 * d; let k = if h > 0 { (q / h as f32).min(1.0) } else { 1.0 }; let p = lin(vm, if w > 0 { (w as f32 * k) as i32 } else { q as i32 }, if h > 0 { (h as f32 * k) as i32 } else { q as i32 }, 0.0); vm.set(p, "rightMargin", (16.0 * d) as u64); add_view(vm, line, v, -1, p)? }
    let col = linear(vm, ctx, true);
    let p = presenter(vm, ad, row)?;
    let sub = if p != 0 { r(vm.get(p, "p")) } else { 0 };
    let it = vm.get(row, "item");
    if sub != 0 { let h = vm.call(sub, "onCreateViewHolder(Landroid/view/ViewGroup;)Landroidx/leanback/widget/Presenter$ViewHolder;", &[col as u64])?; let it = if vm.is(sub, "androidx/leanback/widget/AbstractDetailsDescriptionPresenter") { row as u64 } else { it }; vm.call(sub, "onBindViewHolder(Landroidx/leanback/widget/Presenter$ViewHolder;Ljava/lang/Object;)V", &[h, it])?; let v = r(vm.get(r(h), "view")); if v != 0 && vw(vm, v).parent == 0 { add_view(vm, col, v, -1, 0)? } }
    let acts = r(vm.get(row, "acts"));
    if acts != 0 {
        see(vm, acts, f);
        let bar = linear(vm, ctx, false);
        let l = r(vm.get(p, "l"));
        for a in items(vm, acts).clone() {
            let v = vm.new("android/widget/Button", Data::None);
            vw(vm, v).ctx = ctx;
            let (x, y) = (r(vm.get(a, "l1")), r(vm.get(a, "l2")));
            let (x, y) = (seq(vm, x)?, seq(vm, y)?);
            let s = vm.str(&if y.is_empty() { x } else { format!("{x}\n{y}") });
            set_text(vm, v, s, false)?;
            let k = vm.new("azz/ActionTap", Data::None);
            vm.set(k, "a", a as u64);
            vm.set(k, "l", l as u64);
            on(vm, v, "click", k);
            vw(vm, v).tags.push((-90, *n));
            *n += 1;
            let q = lin(vm, -2, -2, 0.0);
            vm.set(q, "rightMargin", (8.0 * d) as u64);
            add_view(vm, bar, v, -1, q)?;
        }
        add_view(vm, col, bar, -1, 0)?;
    }
    let q = lin(vm, 0, -2, 1.0);
    add_view(vm, line, col, -1, q)?;
    let q = lin(vm, -1, -2, 0.0);
    add_view(vm, b, line, -1, q)
}
fn screen(vm: &mut Vm, f: Ref, inf: u64) -> Result<Ref, Stop> {
    let ctx = r(vm.get(r(inf), "ctx"));
    let d = vm.ui.density;
    let col = linear(vm, ctx, true);
    vw(vm, col).pad = ((40.0 * d) as i32, (20.0 * d) as i32, (24.0 * d) as i32, 0);
    let (c, s) = (ink(vm, false), r(vm.get(f, "title")));
    let t = label(vm, ctx, s, 26.0, c)?;
    if let Some(x) = text(vm, t) { x.gravity = 5 }
    vm.set(f, "titleV", t as u64);
    let badge = r(vm.get(f, "badge"));
    if badge != 0 { if let Some(x) = text(vm, t) { x.around[2] = badge; x.s = Rc::new(vec![]) } dr::dw(vm, badge).bounds = { let (w, h) = dr::size(vm, badge); let k = (40.0 * d / h.max(1) as f32).min(1.0); (0, 0, (w as f32 * k) as i32, (h as f32 * k) as i32) } } else if s == 0 { vw(vm, t).vis = 8 }
    let p = lin(vm, -1, -2, 0.0);
    add_view(vm, col, t, -1, p)?;
    let sc = vm.new("android/widget/ScrollView", Data::None);
    vw(vm, sc).ctx = ctx;
    let b = linear(vm, ctx, true);
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -2);
    add_view(vm, sc, b, -1, p)?;
    let p = lin(vm, -1, 0, 1.0);
    add_view(vm, col, sc, -1, p)?;
    vm.set(f, "rows", b as u64);
    rows(vm, f)?;
    Ok(col)
}
const SCREEN: &[M] = &[
    ("onCreateView", |vm, a, _| o(screen(vm, r(a[0]), a[1])?)), ("azzRows", |vm, a, _| { rows(vm, r(a[0]))?; NOTHING }), ("onDestroyView", |vm, a, _| { vm.set(r(a[0]), "rows", 0); vm.set(r(a[0]), "titleV", 0); NOTHING }), ("setAdapter", |vm, a, _| { vm.set(r(a[0]), "adapter", a[1]); rows(vm, r(a[0]))?; NOTHING }), ("getAdapter", gf_!("adapter")), ("setTitle", |vm, a, _| { vm.set(r(a[0]), "title", a[1]); let t = r(vm.get(r(a[0]), "titleV")); if t != 0 { set_text(vm, t, r(a[1]), false)?; vw(vm, t).vis = 0; relayout(vm) } NOTHING }), ("getTitle", gf_!("title")), ("setBadgeDrawable", sf!("badge")), ("setOnItemViewClickedListener", sf!("clickL")), ("setOnItemViewSelectedListener", sf!("selL")), ("setGridPresenter", sf!("grid")), ("getGridPresenter", gf_!("grid")),
    ("setOnSearchClickedListener", NO), ("setHeadersState", NO), ("setHeadersTransitionOnBackEnabled", NO), ("setBrandColor", NO), ("setSearchAffordanceColor", NO), ("setSearchAffordanceColors", NO), ("setHeaderPresenterSelector", NO), ("prepareEntranceTransition", NO), ("startEntranceTransition", NO), ("showTitle", NO), ("setSelectedPosition", NO), ("startHeadersTransition", NO), ("isShowingHeaders", |_, _, _| z(false)), ("getSelectedPosition", |_, _, _| i(0)),
];
/// A picture, a sentence and a button: what an error screen shows.
fn error_view(vm: &mut Vm, f: Ref, ctx: Ref) -> Result<Ref, Stop> {
    let col = linear(vm, ctx, true);
    if let Kind::Linear { gravity, .. } = &mut vw(vm, col).kind { *gravity = 0x11 }
    let pic = r(vm.get(f, "pic"));
    if pic != 0 { let v = vm.new("android/widget/ImageView", Data::None); vw(vm, v).ctx = ctx; if let Kind::Image(i) = &mut vw(vm, v).kind { i.d = pic } add_view(vm, col, v, -1, 0)? }
    let (c, s) = (ink(vm, true), r(vm.get(f, "msg")));
    let t = label(vm, ctx, s, 18.0, c)?;
    let d = vm.ui.density;
    vw(vm, t).pad = (0, (16.0 * d) as i32, 0, (16.0 * d) as i32);
    add_view(vm, col, t, -1, 0)?;
    let s = r(vm.get(f, "btn"));
    if s != 0 { let b = vm.new("android/widget/Button", Data::None); vw(vm, b).ctx = ctx; set_text(vm, b, s, false)?; let l = r(vm.get(f, "btnL")); on(vm, b, "click", l); add_view(vm, col, b, -1, 0)? }
    Ok(col)
}
fn index(vm: &mut Vm, a: &[u64]) -> Result<usize, Stop> { let n = items(vm, r(a[0])).len(); let i = a[1] as i32; if i < 0 || i as usize >= n { return Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("Index: {i}, Size: {n}"))) } Ok(i as usize) }
fn act_on(vm: &mut Vm, c: Ref, l: &str, click: bool) -> Done {
    let f = r(vm.get(c, "f"));
    let l = r(vm.get(f, l));
    if l == 0 { return Ok(()) }
    let (h, it, row) = (vm.get(c, "h"), vm.get(c, "it"), vm.get(c, "row"));
    vm.call(l, if click { "onItemClicked(Landroidx/leanback/widget/Presenter$ViewHolder;Ljava/lang/Object;Landroidx/leanback/widget/RowPresenter$ViewHolder;Landroidx/leanback/widget/Row;)V" } else { "onItemSelected(Landroidx/leanback/widget/Presenter$ViewHolder;Ljava/lang/Object;Landroidx/leanback/widget/RowPresenter$ViewHolder;Landroidx/leanback/widget/Row;)V" }, &[h, it, 0, row])?;
    // The interface is generic: the app may have the version with Object in its place.
    Ok(())
}

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let w = |s: &'static str| -> &'static str { s };
    g.def("androidx/leanback/widget/PresenterSelector", ob, "", "", &[("<init>", NO), ("getPresenters", NO)]);
    g.def("androidx/leanback/widget/SinglePresenterSelector", "androidx/leanback/widget/PresenterSelector", "", "p", &[("<init>", sf!("p")), ("getPresenter", gf_!("p"))]);
    g.def("androidx/leanback/widget/ClassPresenterSelector", "androidx/leanback/widget/PresenterSelector", "", "l", &[("addClassPresenter", |vm, a, _| { let mut l = vm.get(r(a[0]), "l"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "l", l) } let l = util::list(vm, l); l.push(r(a[1])); l.push(r(a[2])); Ok(a[0]) }), ("addClassPresenterSelector", |vm, a, _| { let mut l = vm.get(r(a[0]), "l"); if l == 0 { l = vm.list_of(vec![]) as u64; vm.set(r(a[0]), "l", l) } let l = util::list(vm, l); l.push(r(a[1])); l.push(r(a[2])); Ok(a[0]) }), ("getPresenter", |vm, a, _| o(class_presenter(vm, r(a[0]), r(a[1]))?))]);
    g.def("androidx/leanback/widget/Presenter", ob, "", "", &[("<init>", NO), ("onUnbindViewHolder", NO), ("onViewAttachedToWindow", NO), ("onViewDetachedFromWindow", NO), ("setOnClickListener", |vm, a, _| { let v = r(vm.get(r(a[1]), "view")); on(vm, v, "click", r(a[2])); NOTHING })]);
    g.def("androidx/leanback/widget/Presenter$ViewHolder", ob, "", "view", &[("<init>", sf!("view"))]);
    g.def("androidx/leanback/widget/ObjectAdapter", ob, "", "one sel list seen", &[("<init>", |vm, a, m| { if m.argc() == 1 { vm.set(r(a[0]), if m.p(0).ends_with("Selector;") { "sel" } else { "one" }, a[1]) } NOTHING }), ("setPresenterSelector", |vm, a, _| { vm.set(r(a[0]), "sel", a[1]); vm.set(r(a[0]), "one", 0); NOTHING }), ("getPresenterSelector", gf_!("sel")), ("getPresenter", |vm, a, _| { let l = r(a[1]); o(presenter(vm, r(a[0]), l)?) }), ("notifyChanged", |vm, a, _| { changed(vm, a[0])?; NOTHING }), ("notifyItemRangeChanged", |vm, a, _| { changed(vm, a[0])?; NOTHING }), ("setHasStableIds", NO)]);
    g.def("androidx/leanback/widget/ArrayObjectAdapter", "androidx/leanback/widget/ObjectAdapter", "", "", &[
        ("add", |vm, a, m| { if m.argc() == 1 { items(vm, r(a[0])).push(r(a[1])) } else { let l = items(vm, r(a[0])); let k = (a[1] as usize).min(l.len()); l.insert(k, r(a[2])) } changed(vm, a[0])?; NOTHING }), ("addAll", |vm, a, _| { let n = vm.items(r(a[2]))?; let l = items(vm, r(a[0])); let k = (a[1] as usize).min(l.len()); l.splice(k..k, n); changed(vm, a[0])?; NOTHING }), ("setItems", |vm, a, _| { let n = vm.items(r(a[1]))?; *items(vm, r(a[0])) = n; changed(vm, a[0])?; NOTHING }), ("clear", |vm, a, _| { items(vm, r(a[0])).clear(); changed(vm, a[0])?; NOTHING }), ("remove", |vm, a, _| { let l = items(vm, r(a[0])); let k = l.iter().position(|x| *x == r(a[1])); if let Some(k) = k { l.remove(k); } changed(vm, a[0])?; z(k.is_some()) }), ("removeItems", |vm, a, _| { let l = items(vm, r(a[0])); let (s, n) = ((a[1] as usize).min(l.len()), a[2] as usize); let e = (s + n).min(l.len()); l.drain(s..e); changed(vm, a[0])?; i((e - s) as i32) }), ("replace", |vm, a, _| { let k = index(vm, a)?; items(vm, r(a[0]))[k] = r(a[2]); changed(vm, a[0])?; NOTHING }), ("move", |vm, a, _| { let k = index(vm, a)?; let l = items(vm, r(a[0])); let x = l.remove(k); let t = (a[2] as usize).min(l.len()); l.insert(t, x); changed(vm, a[0])?; NOTHING }),
        ("size", |vm, a, _| i(items(vm, r(a[0])).len() as i32)), ("get", |vm, a, _| { let k = index(vm, a)?; o(items(vm, r(a[0]))[k]) }), ("indexOf", |vm, a, _| i(items(vm, r(a[0])).iter().position(|x| *x == r(a[1])).map_or(-1, |x| x as i32))), ("unmodifiableList", |vm, a, _| { let l = items(vm, r(a[0])).clone(); o(vm.list_of(l)) }), ("notifyArrayItemRangeChanged", |vm, a, _| { changed(vm, a[0])?; NOTHING }), ("isImmediateNotifySupported", |_, _, _| z(true)),
    ]);
    g.def("androidx/leanback/widget/HeaderItem", ob, "", "id name", &[("<init>", |vm, a, m| { if m.argc() == 2 { vm.set(r(a[0]), "id", a[1]) } vm.set(r(a[0]), "name", a[m.argc()]); NOTHING }), ("getName", gf_!("name")), ("getId", gf_!("id"))]);
    g.def("androidx/leanback/widget/Row", ob, "", "id head", &[("<init>", NO), ("getHeaderItem", gf_!("head")), ("setHeaderItem", sf!("head")), ("getId", gf_!("id")), ("setId", sf!("id"))]);
    g.def("androidx/leanback/widget/ListRow", "androidx/leanback/widget/Row", "", "adapter", &[("<init>", |vm, a, m| { let k = m.argc(); vm.set(r(a[0]), "adapter", a[k]); if k >= 2 { vm.set(r(a[0]), "head", a[k - 1]) } NOTHING }), ("getAdapter", gf_!("adapter")), ("getContentDescription", NO), ("setContentDescription", NO)]);
    g.def("androidx/leanback/widget/DetailsOverviewRow", "androidx/leanback/widget/Row", "", "item pic acts", &[("<init>", sf!("item")), ("getItem", gf_!("item")), ("setItem", sf!("item")), ("setImageDrawable", sf!("pic")), ("setImageBitmap", |vm, a, _| { let d = graphics::bitmap_drawable(vm, r(a[2])); vm.set(r(a[0]), "pic", d as u64); NOTHING }), ("setActionsAdapter", sf!("acts")), ("getActionsAdapter", gf_!("acts"))]);
    g.def("androidx/leanback/widget/Action", ob, "", "id l1 l2 icon", &[("<init>", |vm, a, m| { for (k, n) in ["id", "l1", "l2", "icon"].iter().enumerate().take(m.argc()) { vm.set(r(a[0]), n, a[k + 1]) } NOTHING }), ("getId", gf_!("id")), ("getLabel1", gf_!("l1")), ("getLabel2", gf_!("l2")), ("setLabel1", sf!("l1")), ("setLabel2", sf!("l2")), ("getIcon", gf_!("icon")), ("setIcon", sf!("icon")), ("toString", |vm, a, _| { let (x, y) = (r(vm.get(r(a[0]), "l1")), r(vm.get(r(a[0]), "l2"))); let (x, y) = (seq(vm, x)?, seq(vm, y)?); o(vm.str(&[x, y].iter().filter(|s| !s.is_empty()).cloned().collect::<Vec<_>>().join(" "))) })]);
    let rp: &[M] = &[("<init>", |vm, a, m| { if m.argc() >= 1 && m.p(0).ends_with("Presenter;") { vm.set(r(a[0]), "p", a[1]) } NOTHING }), ("setOnActionClickedListener", sf!("l")), ("setListener", NO), ("setParticipatingEntranceTransition", NO), ("setBackgroundColor", NO), ("setActionsBackgroundColor", NO), ("setInitialState", NO), ("setShadowEnabled", NO), ("setSelectEffectEnabled", NO), ("setHeaderPresenter", NO), ("setRowHeight", NO), ("setExpandedRowHeight", NO), ("setKeepChildForeground", NO), ("setRecycledPoolSize", NO), ("setNumRows", NO), ("onBindRowViewHolder", NO)];
    g.def("androidx/leanback/widget/RowPresenter", "androidx/leanback/widget/Presenter", "", "p l", rp);
    g.same("androidx/leanback/widget/ListRowPresenter androidx/leanback/widget/FullWidthDetailsOverviewRowPresenter androidx/leanback/widget/DetailsOverviewRowPresenter androidx/leanback/widget/PageRow", "androidx/leanback/widget/RowPresenter", "");
    g.same("androidx/leanback/widget/RowPresenter$ViewHolder", "androidx/leanback/widget/Presenter$ViewHolder", "");
    g.def("androidx/leanback/widget/VerticalGridPresenter", "androidx/leanback/widget/Presenter", "", "cols", &[("<init>", |vm, _, _| { let _ = vm; NOTHING }), ("setNumberOfColumns", sf!("cols")), ("getNumberOfColumns", gf_!("cols")), ("setShadowEnabled", NO)]);
    g.def("androidx/leanback/widget/FullWidthDetailsOverviewSharedElementHelper", ob, "", "", &[("<init>", NO), ("setSharedElementEnterTransition", NO), ("startPostponedEnterTransition", NO)]);
    g.def("androidx/leanback/widget/AbstractDetailsDescriptionPresenter", "androidx/leanback/widget/Presenter", "", "", &[("onCreateViewHolder", |vm, a, _| {
        let ctx = vw(vm, r(a[1])).ctx;
        let col = linear(vm, ctx, true);
        let h = vm.new("androidx/leanback/widget/AbstractDetailsDescriptionPresenter$ViewHolder", Data::None);
        vm.set(h, "view", col as u64);
        for (n, s, soft) in [("title", 28.0, false), ("sub", 16.0, true), ("body", 14.0, true)] { let c = ink(vm, soft); let t = label(vm, ctx, 0, s, c)?; vm.set(h, n, t as u64); add_view(vm, col, t, -1, 0)? }
        o(h)
    }), ("onBindViewHolder", |vm, a, _| { let it = if vm.is(r(a[2]), "androidx/leanback/widget/DetailsOverviewRow") { vm.get(r(a[2]), "item") } else { a[2] }; vm.call(r(a[0]), "onBindDescription(Landroidx/leanback/widget/AbstractDetailsDescriptionPresenter$ViewHolder;Ljava/lang/Object;)V", &[a[1], it])?; NOTHING })]);
    g.def("androidx/leanback/widget/AbstractDetailsDescriptionPresenter$ViewHolder", "androidx/leanback/widget/Presenter$ViewHolder", "", "title sub body", &[("getTitle", gf_!("title")), ("getSubtitle", gf_!("sub")), ("getBody", gf_!("body"))]);
    g.def("azz/Card", ob, "android/view/View$OnClickListener android/view/View$OnFocusChangeListener", "f it h row", &[("onClick", |vm, a, _| { act_on(vm, r(a[0]), "clickL", true)?; NOTHING }), ("onFocusChange", |vm, a, _| { let v = r(a[1]); let on_ = a[2] != 0; let k = if on_ { 1.08 } else { 1.0 }; let w = vw(vm, v); (w.sx, w.sy, w.selected) = (k, k, on_); vm.call(v, "setSelected(Z)V", &a[2..3])?; dirty(vm); if on_ { act_on(vm, r(a[0]), "selL", false)? } NOTHING })]);
    g.def("azz/ActionTap", ob, "android/view/View$OnClickListener", "a l", &[("onClick", |vm, a, _| { let (x, l) = (vm.get(r(a[0]), "a"), r(vm.get(r(a[0]), "l"))); if l != 0 { vm.call(l, "onActionClicked(Landroidx/leanback/widget/Action;)V", &[x])?; } NOTHING })]);

    // Screens.
    let _ = w;
    g.def("androidx/leanback/app/BaseSupportFragment", "androidx/fragment/app/Fragment", "", "adapter title badge titleV rows clickL selL grid again", SCREEN);
    g.same("androidx/leanback/app/BrowseSupportFragment androidx/leanback/app/RowsSupportFragment androidx/leanback/app/DetailsSupportFragment androidx/leanback/app/VerticalGridSupportFragment androidx/leanback/app/HeadersSupportFragment androidx/leanback/app/SearchSupportFragment", "androidx/leanback/app/BaseSupportFragment", "");
    g.def("androidx/leanback/app/DetailsSupportFragmentBackgroundController", ob, "", "", &[("<init>", NO), ("enableParallax", NO), ("setCoverBitmap", NO), ("setSolidColor", NO)]);
    g.def("androidx/leanback/app/ErrorSupportFragment", "androidx/leanback/app/BaseSupportFragment", "", "pic msg btn btnL box_", &[("onCreateView", |vm, a, _| { let c = r(vm.get(r(a[1]), "ctx")); let b = vm.new("android/widget/FrameLayout", Data::None); vw(vm, b).ctx = c; vm.set(r(a[0]), "box_", b as u64); let v = error_view(vm, r(a[0]), c)?; let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -1); add_view(vm, b, v, -1, p)?; o(b) }), ("setImageDrawable", |vm, a, _| error_set(vm, a, "pic")), ("setMessage", |vm, a, _| error_set(vm, a, "msg")), ("setButtonText", |vm, a, _| error_set(vm, a, "btn")), ("setButtonClickListener", |vm, a, _| error_set(vm, a, "btnL")), ("setDefaultBackground", NO), ("setBackgroundDrawable", NO)]);
    g.def("androidx/leanback/app/VideoSupportFragment", "androidx/leanback/app/BaseSupportFragment", "", "", &[("onCreateView", |vm, a, _| { let c = r(vm.get(r(a[1]), "ctx")); let s = tr(&vm.ui.lang, "Azzroid cannot play videos yet"); let t = new_text(vm, c, s); if let Some(x) = text(vm, t) { x.gravity = 0x11; x.color = dr::plain(0xffffffff) } set_color(vm, t, 0xff000000); let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -1); vw(vm, t).lp = p; o(t) }), ("getSurfaceView", NO), ("setSurfaceHolderCallback", NO), ("setBackgroundType", NO), ("setControlsOverlayAutoHideEnabled", NO), ("tickle", NO)]);
    g.same("androidx/leanback/app/PlaybackSupportFragment", "androidx/leanback/app/VideoSupportFragment", "");
    g.def("androidx/leanback/app/VideoSupportFragmentGlueHost", ob, "", "", &[("<init>", NO)]);
    g.def("androidx/leanback/media/MediaPlayerAdapter", ob, "", "", &[("<init>", NO), ("setRepeatAction", NO), ("setDataSource", |_, _, _| z(true)), ("play", NO), ("pause", NO), ("release", NO), ("reset", NO)]);
    let glue: &[M] = &[("<init>", NO), ("setTitle", NO), ("setSubtitle", NO), ("setHost", NO), ("playWhenPrepared", NO), ("play", NO), ("pause", NO), ("setSeekEnabled", NO), ("isPlaying", |_, _, _| z(false)), ("isPrepared", |_, _, _| z(false)), ("addPlayerCallback", NO), ("getHost", NO)];
    g.def("androidx/leanback/media/PlaybackGlue", ob, "", "", glue);
    g.same("androidx/leanback/media/PlaybackBaseControlGlue androidx/leanback/media/PlaybackTransportControlGlue androidx/leanback/media/PlaybackBannerControlGlue", "androidx/leanback/media/PlaybackGlue", "");
    g.def("androidx/leanback/app/BackgroundManager", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "androidx/leanback/app/BackgroundManager"))), ("attach", NO), ("isAttached", |_, _, _| z(true)), ("setDrawable", NO), ("setColor", NO), ("setBitmap", NO), ("setAutoReleaseOnStop", NO), ("release", NO), ("clearDrawable", NO)]);
}
fn error_set(vm: &mut Vm, a: &[u64], f: &str) -> R { let me = r(a[0]); vm.set(me, f, a[1]); let b = r(vm.get(me, "box_")); if b != 0 { for k in vw(vm, b).kids.clone() { remove_view(vm, k)? } let c = vw(vm, b).ctx; let v = error_view(vm, me, c)?; let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -1, -1); add_view(vm, b, v, -1, p)? } NOTHING }
