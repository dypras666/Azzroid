//! Layout files: making views from XML, and reading attributes and styles.
use super::drawable as dr;
use super::view::*;
use super::widget::*;
use super::*;

/// A TypedArray: the values of the asked attributes, in the order they were asked for.
pub struct Typed { pub vals: Vec<Option<Attr>> }
impl Typed { pub fn refs(&self, _: &mut impl FnMut(Ref)) {} }

pub type Set = HashMap<Rc<str>, Attr>;

/// Where Android's widgets live when a layout names them without a package.
fn full_class(vm: &mut Vm, tag: &str) -> String {
    if tag.contains('.') { return tag.replace('.', "/") }
    if tag == "WebView" { return "android/webkit/WebView".into() }
    for p in ["android/widget/", "android/view/", "android/webkit/"] { if vm.reg.map.contains_key(format!("{p}{tag}").as_str()) { return format!("{p}{tag}") } }
    format!("android/widget/{tag}")
}

/// Make the views of a layout. With `add` the result is put into `parent`, which is then returned.
pub fn layout(vm: &mut Vm, ctx: Ref, id: u32, parent: Ref, add: bool) -> Result<Ref, Stop> {
    if id >> 24 == 1 { return system_layout(vm, ctx, id, parent, add) }
    let n = vm.ui.deref(Raw { ty: REF, data: id }).and_then(|v| vm.ui.text_of(v)).and_then(|p| vm.ui.xml(&p));
    let Some(n) = n else { return Err(vm.throw("android/content/res/Resources$NotFoundException", &format!("Resource ID #0x{id:x}"))) };
    // <layout> wraps the views of data binding.
    let n = if n.name.as_ref() == "layout" { match n.kids.iter().find(|k| &*k.name != "data") { Some(k) => Rc::new(k.clone()), None => n } } else { n };
    if n.name.as_ref() == "merge" { for k in &n.kids { node(vm, ctx, k, parent)?; } return Ok(parent) }
    let v = make(vm, ctx, &n, parent)?;
    if parent != 0 && add { add_view(vm, parent, v, -1, 0)?; return Ok(parent) }
    Ok(v)
}
fn node(vm: &mut Vm, ctx: Ref, n: &Node, parent: Ref) -> Result<(), Stop> {
    match &*n.name {
        "requestFocus" => { vm.ui.focus = parent; vw(vm, parent).focused = true; return Ok(()) }
        "tag" | "data" => return Ok(()),
        "include" => {
            let id = n.attr("layout").map(|a| a.val).and_then(|v| if v.ty == ATTR { vm.ui.theme.get(&v.data).copied() } else { Some(v) }).map_or(0, |v| v.data);
            let before = vw(vm, parent).kids.len();
            let v = layout(vm, ctx, id, parent, false)?;
            if v == parent { return Ok(()) }
            let _ = before;
            let set = collect(vm, &n.attrs);
            if let Some(a) = set.get("id") { vw(vm, v).id = a.val.data as i32 }
            if let Some(a) = set.get("visibility") { vw(vm, v).vis = [0, 4, 8][(a.val.data as usize).min(2)] }
            if set.contains_key("layout_width") && set.contains_key("layout_height") { let p = params(vm, parent, &n.attrs)?; vw(vm, v).lp = p }
            return add_view(vm, parent, v, -1, 0);
        }
        "fragment" => return dialog::layout_fragment(vm, ctx, n, parent),
        _ => {}
    }
    let v = make(vm, ctx, n, parent)?;
    if material::adopt(vm, parent, v, 0)? { return Ok(()) }
    add_view(vm, parent, v, -1, 0)
}
/// The theme that an element, or its style, lays over the one in use.
fn overlay(vm: &mut Vm, n: &Node) -> u32 {
    if let Some(a) = n.attr("theme") { return vm.ui.style_id(a.val) }
    let Some(st) = n.attr("style").map(|a| vm.ui.style_id(a.val)).filter(|i| *i != 0) else { return 0 };
    let own = vm.ui.attr_id("theme");
    let v = vm.ui.style(st).iter().find(|x| x.0 == 0x0101_0000 || own != 0 && x.0 == own).map(|x| x.1);
    v.map_or(0, |v| vm.ui.style_id(v))
}
fn make(vm: &mut Vm, ctx: Ref, n: &Node, parent: Ref) -> Result<Ref, Stop> {
    let over = overlay(vm, n);
    if over == 0 { return build(vm, ctx, n, parent) }
    let v = material::under(vm, over, |vm| build(vm, ctx, n, parent))?;
    if vw(vm, v).over == 0 { vw(vm, v).over = over }
    Ok(v)
}
fn build(vm: &mut Vm, ctx: Ref, n: &Node, parent: Ref) -> Result<Ref, Stop> {
    let tag = if &*n.name == "view" { n.attr("class").and_then(|a| a.text.clone()).unwrap_or("View".into()) } else { n.name.clone() };
    let class = full_class(vm, &tag);
    let c = vm.class(&format!("L{class};"));
    let set = vm.new("azz/Attrs", Data::Attrs(n.attrs.clone()));
    vm.pins.push(set);
    let made = if vm.classes[c as usize].stub { vm.report(format!("view {class}")); let v = vm.new("android/widget/FrameLayout", Data::None); vw(vm, v).ctx = ctx; apply(vm, v, set).map(|_| v) } else { vm.construct(c, "<init>(Landroid/content/Context;Landroid/util/AttributeSet;)V", &[ctx as u64, set as u64]) };
    vm.pins.pop();
    let v = made?;
    vm.pins.push(v);
    let r = (|| -> Result<(), Stop> {
        if vw(vm, v).ctx == 0 { vw(vm, v).ctx = ctx }
        if parent != 0 { let p = params(vm, parent, &n.attrs)?; vw(vm, v).lp = p }
        // Children see the theme that their parent's style brings with it.
        let over = vw(vm, v).over;
        material::under(vm, over, |vm| -> Result<(), Stop> { for k in &n.kids { node(vm, ctx, k, v)? } Ok(()) })?;
        if vm.overrides(v, "onFinishInflate()V").is_some() { vm.call(v, "onFinishInflate()V", &[])?; }
        // A RadioGroup's first choice can come from its attributes.
        if let Some(a) = n.attr("checkedButton") { let k = find(vm, v, a.val.data as i32); if k != 0 { set_checked(vm, k, true)? } }
        Ok(())
    })();
    vm.pins.pop();
    r.map(|_| v)
}
pub fn params(vm: &mut Vm, parent: Ref, attrs: &Rc<Vec<Attr>>) -> Result<Ref, Stop> {
    const G: &str = "generateLayoutParams(Landroid/util/AttributeSet;)Landroid/view/ViewGroup$LayoutParams;";
    if vm.overrides(parent, G).is_some() { let s = vm.new("azz/Attrs", Data::Attrs(attrs.clone())); return Ok(r(vm.call(parent, G, &[s as u64])?)) }
    let c = lp_class(vm, parent);
    let p = new_lp(vm, c, -2, -2);
    let s = vm.new("azz/Attrs", Data::Attrs(attrs.clone()));
    lp_attrs(vm, p, s);
    Ok(p)
}

/// All attributes of an element by name: its own, then its style's, which can inherit.
pub fn collect(vm: &mut Vm, attrs: &[Attr]) -> Set {
    let mut s = Set::new();
    if let Some(st) = attrs.iter().find(|a| &*a.name == "style") {
        let id = vm.ui.style_id(st.val);
        add_style(vm, &mut s, id);
    }
    // A name can belong to Android and to the app; Android's wins, as the app's is often the same thing for old versions.
    for a in attrs { if a.id >> 24 != 1 { s.insert(a.name.clone(), a.clone()); } }
    for a in attrs { if a.id >> 24 == 1 { s.insert(a.name.clone(), a.clone()); } }
    s
}
fn add_style(vm: &mut Vm, s: &mut Set, id: u32) {
    let base = vm.ui.base_style(id);
    for (k, v) in vm.ui.style(id).iter() { let n = vm.ui.attr_name(*k); if !n.is_empty() { s.entry(n.clone()).or_insert(Attr { name: n, id: *k, text: None, val: *v }); } }
    if base.contains("Horizontal") { s.entry("azz_horizontal".into()).or_insert(Attr { name: "".into(), id: 0, text: None, val: Raw { ty: BOOL, data: 1 } }); }
    if base.contains("Borderless") || base.contains("ButtonBar") { s.entry("azz_borderless".into()).or_insert(Attr { name: "".into(), id: 0, text: None, val: Raw { ty: BOOL, data: 1 } }); }
}
pub fn num(vm: &Vm, s: &Set, n: &str) -> Option<i32> { let v = vm.ui.deref(s.get(n)?.val)?; Some(if v.ty == FLOAT { f32::from_bits(v.data) as i32 } else { v.data as i32 }) }
pub fn flt(vm: &Vm, s: &Set, n: &str) -> Option<f32> { let v = vm.ui.deref(s.get(n)?.val)?; Some(match v.ty { FLOAT => f32::from_bits(v.data), DIMEN => v.pixels(vm.ui.density), FRACTION => v.complex(), _ => v.data as i32 as f32 }) }
/// A size in pixels, or -1 and -2 for match_parent and wrap_content.
pub fn dim(vm: &Vm, s: &Set, n: &str) -> Option<i32> { let v = vm.ui.deref(s.get(n)?.val)?; Some(match v.ty { DIMEN => { let p = v.pixels(vm.ui.density); if p != 0.0 && p.abs() < 1.0 { p.signum() as i32 } else { (p + 0.5f32.copysign(p)) as i32 } } FLOAT => f32::from_bits(v.data) as i32, _ => v.data as i32 }) }
pub fn flag(vm: &Vm, s: &Set, n: &str) -> Option<bool> { Some(vm.ui.deref(s.get(n)?.val)?.data != 0) }
pub fn string(vm: &Vm, s: &Set, n: &str) -> Option<String> { vm.ui.attr_text(s.get(n)?) }
pub fn states(vm: &mut Vm, s: &Set, n: &str) -> Option<dr::States> { let v = s.get(n)?.val; vm.states(v) }
pub fn drawable(vm: &mut Vm, s: &Set, n: &str) -> Option<Ref> { let a = s.get(n)?; if a.val.ty == REF && a.val.data == 0 { return Some(0) } let v = a.val; let d = vm.drawable(v); if d == 0 { None } else { Some(d) } }

/// The attributes that a parent reads: layout_width and the like.
pub fn lp_attrs(vm: &mut Vm, p: Ref, set: Ref) {
    let Data::Attrs(at) = vm.d(set) else { return };
    let at = at.clone();
    let s = collect(vm, &at);
    let put = |vm: &mut Vm, f: &str, v: Option<i32>| if let Some(v) = v { vm.set(p, f, v as u32 as u64) };
    put(vm, "width", dim(vm, &s, "layout_width"));
    put(vm, "height", dim(vm, &s, "layout_height"));
    let all = dim(vm, &s, "layout_margin");
    let (h, v) = (dim(vm, &s, "layout_marginHorizontal").or(all), dim(vm, &s, "layout_marginVertical").or(all));
    put(vm, "leftMargin", dim(vm, &s, "layout_marginStart").or(dim(vm, &s, "layout_marginLeft")).or(h));
    put(vm, "rightMargin", dim(vm, &s, "layout_marginEnd").or(dim(vm, &s, "layout_marginRight")).or(h));
    put(vm, "topMargin", dim(vm, &s, "layout_marginTop").or(v));
    put(vm, "bottomMargin", dim(vm, &s, "layout_marginBottom").or(v));
    if let Some(w) = flt(vm, &s, "layout_weight") { vm.set(p, "weight", w.to_bits() as u64) }
    put(vm, "gravity", num(vm, &s, "layout_gravity").map(|g| start(g)));
    put(vm, "span", num(vm, &s, "layout_span"));
    put(vm, "column", num(vm, &s, "layout_column").map(|c| c + 1));
    put(vm, "anchorId", s.get("layout_anchor").map(|a| a.val.data as i32));
    put(vm, "anchorGravity", num(vm, &s, "layout_anchorGravity").map(start));
    if let Some(b) = string(vm, &s, "layout_behavior") { put(vm, "under", Some(b.contains("ScrollingViewBehavior") as i32)); if vm.slot(p, "behavior") != usize::MAX { let c = if b.contains("BottomSheet") { "com/google/android/material/bottomsheet/BottomSheetBehavior" } else { "androidx/coordinatorlayout/widget/CoordinatorLayout$Behavior" }; let b = vm.new(c, Data::None); vm.set(p, "behavior", b as u64) } }
    if vm.slot(p, "rules") != usize::MAX {
        const R: [(&str, i32); 22] = [("layout_toLeftOf", 0), ("layout_toStartOf", 0), ("layout_toRightOf", 1), ("layout_toEndOf", 1), ("layout_above", 2), ("layout_below", 3), ("layout_alignBaseline", 4), ("layout_alignLeft", 5), ("layout_alignStart", 5), ("layout_alignTop", 6), ("layout_alignRight", 7), ("layout_alignEnd", 7), ("layout_alignBottom", 8), ("layout_alignParentLeft", 9), ("layout_alignParentStart", 9), ("layout_alignParentTop", 10), ("layout_alignParentRight", 11), ("layout_alignParentEnd", 11), ("layout_alignParentBottom", 12), ("layout_centerInParent", 13), ("layout_centerHorizontal", 14), ("layout_centerVertical", 15)];
        for (n, k) in R { if let Some(a) = s.get(n) { let v = if k >= 9 { vm.ui.deref(a.val).map_or(0, |v| if v.data != 0 { -1 } else { 0 }) } else { a.val.data as i32 }; if v != 0 { set_rule(vm, p, k, v) } } }
    }
    if vm.slot(p, "rowSpec") != usize::MAX {
        for (f, a, b, c) in [("rowSpec", "layout_row", "layout_rowSpan", "layout_rowWeight"), ("columnSpec", "layout_column", "layout_columnSpan", "layout_columnWeight")] {
            let q = vm.new("android/widget/GridLayout$Spec", Data::None);
            vm.set(q, "start", num(vm, &s, a).unwrap_or(i32::MIN) as u32 as u64);
            vm.set(q, "span", num(vm, &s, b).unwrap_or(1) as u64);
            vm.set(q, "weight", flt(vm, &s, c).unwrap_or(0.0).to_bits() as u64);
            vm.set(p, f, q as u64);
        }
    }
    if vm.slot(p, "leftToLeft") != usize::MAX { super::constraint::attrs(vm, p, &|vm, n| s.get(n).map(|a| if a.val.ty == REF && vm.ui.table.name(a.val.data).is_some_and(|x| x.starts_with("id/")) { constraint::V::Id(a.val.data as i32) } else if a.val.ty == STR { constraint::V::Text(a.text.as_ref().map(|t| t.to_string()).or_else(|| vm.ui.text_of(a.val)).unwrap_or_default()) } else { match vm.ui.deref(a.val) { Some(v) if v.ty == DIMEN => constraint::V::Px(v.pixels(vm.ui.density)), Some(v) if v.ty == FLOAT => constraint::V::Num(f32::from_bits(v.data)), Some(v) if v.ty == STR => constraint::V::Text(vm.ui.text_of(v).unwrap_or_default()), Some(v) => constraint::V::Int(v.data as i32), None => constraint::V::Id(a.val.data as i32) } })) }
}
/// Start and end are left and right: Azzroid has no right-to-left layouts.
pub fn start(g: i32) -> i32 { let g = if g & 0x800000 != 0 { g & !0x800000 } else { g }; g }

pub fn input_type(vm: &mut Vm, v: Ref, n: i32) {
    if let Some(t) = text(vm, v) { t.input = n; t.password = matches!((n & 15, n & 0xff0), (1, 0x80 | 0xe0) | (2, 0x10)); if n & 15 == 1 && n & 0x20000 == 0 && t.edit { t.single = true } else if n & 15 != 1 && t.edit { t.single = true } else { t.single = false } }
}
/// Size, colour and weight of a text by a TextAppearance style.
pub fn text_appearance(vm: &mut Vm, v: Ref, id: u32) {
    let mut s = Set::new();
    if id >> 24 == 1 { let n = vm.ui.base_style(id); known(vm, v, &n) } else { let b = vm.ui.base_style(id); known(vm, v, &b); add_style(vm, &mut s, id) }
    text_attrs(vm, v, &s)
}
fn known(vm: &mut Vm, v: Ref, n: &str) {
    let d = vm.ui.density;
    let (dark, inv) = (vm.ui.dark, n.contains("Inverse"));
    let ink = |a: u32| Some(if dark != inv { 0xffffff | a.max(0x99) << 24 } else { a << 24 });
    let (size, color, bold) = if n.contains("Display4") { (112.0, ink(0x8a), false) } else if n.contains("Display3") { (56.0, ink(0x8a), false) } else if n.contains("Display2") { (45.0, ink(0x8a), false) } else if n.contains("Display1") { (34.0, ink(0x8a), false) } else if n.contains("Headline") { (24.0, ink(0xde), false) } else if n.contains("Title") { (20.0, ink(0xde), true) } else if n.contains("Subhead") { (16.0, ink(0xde), false) } else if n.contains("Large") { (22.0, ink(0xde), false) } else if n.contains("Medium") { (18.0, ink(0x8a), false) } else if n.contains("Small") { (14.0, ink(0x8a), false) } else if n.contains("Caption") { (12.0, ink(0x8a), false) } else if n.contains("Body2") { (14.0, ink(0xde), true) } else if n.contains("Body1") { (14.0, ink(0xde), false) } else { return };
    if let Some(t) = text(vm, v) { t.size = size * d; if let Some(c) = color { t.color = dr::plain(c) } t.face.bold = bold; t.changed() }
}
fn text_attrs(vm: &mut Vm, v: Ref, s: &Set) {
    let size = flt(vm, s, "textSize");
    let (color, hint, link) = (states(vm, s, "textColor"), states(vm, s, "textColorHint"), states(vm, s, "textColorLink"));
    let style = num(vm, s, "textStyle");
    let family = string(vm, s, "fontFamily").or(string(vm, s, "typeface")).unwrap_or_default().to_lowercase();
    let weight = num(vm, s, "textFontWeight");
    let (caps, space) = (flag(vm, s, "textAllCaps"), flt(vm, s, "letterSpacing"));
    let shadow = states(vm, s, "shadowColor").map(|c| dr::pick(&c, &[]));
    let sh = (flt(vm, s, "shadowRadius").unwrap_or(0.0), flt(vm, s, "shadowDx").unwrap_or(0.0), flt(vm, s, "shadowDy").unwrap_or(0.0));
    let _ = link;
    let Some(t) = text(vm, v) else { return };
    if let Some(x) = size { t.size = x }
    if let Some(c) = color { t.color = c }
    if let Some(c) = hint { t.hint_color = dr::pick(&c, &[]) }
    if let Some(x) = style { t.face.bold = x & 1 != 0; t.face.italic = x & 2 != 0 }
    if family.contains("mono") || family == "3" { t.face.mono = true }
    if family.contains("medium") || family.contains("bold") || family.contains("black") || weight.is_some_and(|w| w >= 500) { t.face.bold = true } else if style.is_none() && (family == "sans-serif" || family.contains("light") || family.contains("thin")) { t.face.bold = false }
    if let Some(c) = caps { t.caps = c }
    if let Some(x) = space { t.spacing = x }
    if let Some(c) = shadow { t.shadow = Some((sh.0, sh.1, sh.2, c)) }
    t.changed();
}

/// Set a view up from its AttributeSet.
pub fn apply(vm: &mut Vm, v: Ref, set: Ref) -> Result<(), Stop> {
    let Data::Attrs(at) = vm.d(set) else { return Ok(()) };
    let at = at.clone();
    let mut s = collect(vm, &at);
    vw(vm, v);
    let button = base_is(vm, v, "Button") && !base_is(vm, v, "CompoundButton");
    let material = matches!(vw(vm, v).kind, Kind::Text(_)) && button && vm.ui.table.id("attr/materialButtonStyle").is_some_and(|a| vm.ui.theme.contains_key(&a));
    if material && !base_is(vm, v, "MaterialButton") {
        // A Material theme turns every Button into a MaterialButton.
        let m = default_view(vm, "com/google/android/material/button/MaterialButton");
        let w = vw(vm, v);
        (w.kind, w.bg, w.min_h, w.pad) = (m.kind, m.bg, m.min_h, m.pad);
    }
    // What the theme says about this kind of widget counts for less than anything said here.
    for (k, x) in material::defaults(vm, v, material).iter() { let n = vm.ui.attr_name(*k); if !n.is_empty() { s.entry(n.clone()).or_insert(Attr { name: n, id: *k, text: None, val: *x }); } }
    // Some of Material's styles come with colours of their own, which hold for this widget.
    let over = s.get("materialThemeOverlay").map_or(0, |a| vm.ui.style_id(a.val));
    if over != 0 { vw(vm, v).over = over }
    material::under(vm, over, |vm| set_up(vm, v, &at, s, button, material))
}
fn set_up(vm: &mut Vm, v: Ref, at: &[Attr], s: Set, button: bool, material: bool) -> Result<(), Stop> {
    let den = vm.ui.density;
    let st = at.iter().find(|a| &*a.name == "style").map(|a| a.val.data).and_then(|i| vm.ui.table.name(i)).unwrap_or_default();
    let flat = button && (st.contains("TextButton") || st.contains("Borderless") || st.contains("OutlinedButton") || s.contains_key("azz_borderless"));
    let shaped = button && !base_is(vm, v, "FloatingActionButton") && (material || base_is(vm, v, "MaterialButton") || base_is(vm, v, "ExtendedFloatingActionButton"));
    if shaped && (s.contains_key("backgroundTint") || !flat) { material::button(vm, v, &s) }
    else if flat {
        let c = vm.ui.accent;
        if let Some(t) = text(vm, v) { t.color = dr::plain(c) }
        let sh = dr::ShapeInfo { color: Some(dr::plain(0)), stroke: if st.contains("Outlined") { den } else { 0.0 }, stroke_color: Some(dr::plain(if vm.ui.dark { 0x40ffffff } else { 0x30000000 })), radii: [4.0 * den; 4], ..Default::default() };
        let sh = dr::make(vm, dr::Kind::Shape(Box::new(sh)));
        let i = (6.0 * den) as i32;
        let sh = dr::make(vm, dr::Kind::Inset(sh, (0, i, 0, i)));
        vw(vm, v).bg = dr::make(vm, dr::Kind::Ripple { color: 0x24000000 | c & 0xffffff, inner: sh });
    }
    // Kinds that depend on attributes come first.
    if let Kind::Bar(b) = &vw(vm, v).kind { if !b.seek && b.stars == 0 { let wide = b.wide || s.contains_key("azz_horizontal") || st.contains("Horizontal"); let ind = flag(vm, &s, "indeterminate").or(flag(vm, &s, "indeterminateOnly")).unwrap_or(!wide || base_is(vm, v, "LinearProgressIndicator") && false); if let Kind::Bar(b) = &mut vw(vm, v).kind { b.wide = wide; b.spin = ind } } }
    if let Some(a) = s.get("id") { vw(vm, v).id = a.val.data as i32 }
    if let Some(n) = num(vm, &s, "visibility") { vw(vm, v).vis = [0, 4, 8][(n as usize).min(2)] }
    if let Some(d) = drawable(vm, &s, "background") { if d != 0 || at.iter().any(|a| &*a.name == "background") { set_bg(vm, v, d) } }
    if let Some(c) = states(vm, &s, "backgroundTint").filter(|_| !shaped || s.contains_key("background")) {
        let bg = vw(vm, v).bg;
        // The tint colours the button's shape; its text then has to stand out from it.
        if let Data::Draw(d) = vm.d(bg) { if let dr::Kind::Ripple { inner, .. } = d.kind { let mut k = inner; if let Data::Draw(d) = vm.d(k) { if let dr::Kind::Inset(j, _) = d.kind { k = j } } if let dr::Kind::Shape(q) = &mut dr::dw(vm, k).kind { q.color = Some(c.clone()) } } else { vw(vm, v).bg_tint = Some(c) } }
    }
    if let Some(d) = drawable(vm, &s, "foreground") { if matches!(vw(vm, v).kind, Kind::Frame) || true { vw(vm, v).fg = d } }
    let all = dim(vm, &s, "padding");
    let (ph, pv) = (dim(vm, &s, "paddingHorizontal").or(all), dim(vm, &s, "paddingVertical").or(all));
    let pads = [dim(vm, &s, "paddingStart").or(dim(vm, &s, "paddingLeft")).or(ph), dim(vm, &s, "paddingTop").or(pv), dim(vm, &s, "paddingEnd").or(dim(vm, &s, "paddingRight")).or(ph), dim(vm, &s, "paddingBottom").or(pv)];
    let w = vw(vm, v);
    if let Some(x) = pads[0] { w.pad.0 = x } if let Some(x) = pads[1] { w.pad.1 = x } if let Some(x) = pads[2] { w.pad.2 = x } if let Some(x) = pads[3] { w.pad.3 = x }
    macro_rules! set { ($n:literal, $f:ident, $x:ident => $b:expr) => { if let Some($x) = $f(vm, &s, $n) { let w = vw(vm, v); let _ = &w; $b(w) } } }
    set!("minWidth", dim, x => |w: &mut View| w.min_w = x);
    set!("minHeight", dim, x => |w: &mut View| w.min_h = x);
    set!("clickable", flag, x => |w: &mut View| w.click = x);
    set!("longClickable", flag, x => |w: &mut View| w.long = x);
    set!("focusable", num, x => |w: &mut View| if x != 0x10 { w.focus = x != 0 });
    set!("focusableInTouchMode", flag, x => |w: &mut View| if x { w.focus = true });
    set!("enabled", flag, x => |w: &mut View| w.enabled = x);
    set!("selected", flag, x => |w: &mut View| w.selected = x);
    set!("alpha", flt, x => |w: &mut View| w.alpha = x);
    set!("rotation", flt, x => |w: &mut View| w.rot = x);
    set!("scaleX", flt, x => |w: &mut View| w.sx = x);
    set!("scaleY", flt, x => |w: &mut View| w.sy = x);
    set!("translationX", flt, x => |w: &mut View| w.tx = x);
    set!("translationY", flt, x => |w: &mut View| w.ty = x);
    set!("translationZ", flt, x => |w: &mut View| w.tz = x);
    set!("elevation", flt, x => |w: &mut View| w.elev = x);
    set!("cardElevation", flt, x => |w: &mut View| w.elev = x);
    set!("clipToOutline", flag, x => |w: &mut View| w.outline = x);
    set!("fitsSystemWindows", flag, x => |w: &mut View| w.fits = x);
    if let Some(t) = string(vm, &s, "tag") { let t = vm.str(&t); vw(vm, v).tag = t }
    if let Some(t) = string(vm, &s, "contentDescription") { let t = vm.str(&t); vw(vm, v).desc = t }
    if let Some(t) = string(vm, &s, "onClick") { let t = vm.str(&t); on(vm, v, "clickname", t); vw(vm, v).click = true }
    if let Some(c) = states(vm, &s, "cardBackgroundColor") { set_color(vm, v, dr::pick(&c, &[])) }
    if !shaped && (base_is(vm, v, "CardView") || base_is(vm, v, "FloatingActionButton") || s.contains_key("cornerRadius")) { if let Some(q) = material::radius(vm, &s) { corner(vm, v, q) } }
    if base_is(vm, v, "CardView") { let all = dim(vm, &s, "contentPadding"); let g = |n: &str| dim(vm, &s, n).or(all); let p = [g("contentPaddingLeft"), g("contentPaddingTop"), g("contentPaddingRight"), g("contentPaddingBottom")]; let w = vw(vm, v); if let Some(x) = p[0] { w.pad.0 = x } if let Some(x) = p[1] { w.pad.1 = x } if let Some(x) = p[2] { w.pad.2 = x } if let Some(x) = p[3] { w.pad.3 = x } }

    let g = num(vm, &s, "gravity").map(start);
    let tabs = base_is(vm, v, "TabLayout");
    match &vw(vm, v).kind {
        Kind::Text(_) => { text_view(vm, v, &s)?; if base_is(vm, v, "Chip") { material::chip(vm, v, &s) } }
        Kind::Flow { .. } => material::group(vm, v, &s),
        Kind::Image(_) => {
            let d = drawable(vm, &s, "src").or_else(|| drawable(vm, &s, "srcCompat"));
            let (scale, adj, tint, mw, mh) = (num(vm, &s, "scaleType"), flag(vm, &s, "adjustViewBounds"), states(vm, &s, "tint"), dim(vm, &s, "maxWidth"), dim(vm, &s, "maxHeight"));
            let shape = string(vm, &s, "shapeAppearanceOverlay").or(string(vm, &s, "shapeAppearance"));
            if let Kind::Image(i) = &mut vw(vm, v).kind { if let Some(d) = d { i.d = d } if let Some(x) = scale { i.scale = x as u8 } if let Some(a) = adj { i.adjust = a; if a && scale.is_none() { i.scale = 3 } } if tint.is_some() { i.tint = tint } i.max_w = mw.unwrap_or(0); i.max_h = mh.unwrap_or(0) }
            let _ = shape;
            if base_is(vm, v, "FloatingActionButton") && num(vm, &s, "fabSize") == Some(1) { let w = vw(vm, v); w.min_w = (40.0 * den) as i32; w.min_h = w.min_w; w.pad = ((8.0 * den) as i32, (8.0 * den) as i32, (8.0 * den) as i32, (8.0 * den) as i32) }
        }
        Kind::Bar(_) => {
            let (max, min, val, sec, stars, rating, step) = (num(vm, &s, "max").or(flt(vm, &s, "valueTo").map(|x| x as i32)), num(vm, &s, "min").or(flt(vm, &s, "valueFrom").map(|x| x as i32)), num(vm, &s, "progress").or(flt(vm, &s, "value").map(|x| x as i32)), num(vm, &s, "secondaryProgress"), num(vm, &s, "numStars"), flt(vm, &s, "rating"), flt(vm, &s, "stepSize"));
            let tint = ["progressTint", "indeterminateTint", "indicatorColor"].iter().find_map(|n| states(vm, &s, n)).map(|c| dr::pick(&c, &[]));
            let back = ["progressBackgroundTint", "trackColor"].iter().find_map(|n| states(vm, &s, n)).map(|c| dr::pick(&c, &[]));
            let (d, th) = (drawable(vm, &s, "progressDrawable"), drawable(vm, &s, "thumb"));
            let ind = flag(vm, &s, "isIndicator");
            if let Kind::Bar(b) = &mut vw(vm, v).kind { if let Some(x) = max { b.max = x } if let Some(x) = min { b.min = x } if let Some(x) = val { b.val = x } if let Some(x) = sec { b.second = x } if let (Some(x), true) = (stars, b.stars > 0) { b.stars = x } if b.stars > 0 { if let Some(x) = step { b.step = x.max(0.01) } b.max = (b.stars as f32 / b.step) as i32; if let Some(x) = rating { b.val = (x / b.step).round() as i32 } } if tint.is_some() { b.tint = tint } if back.is_some() { b.back = back } b.d = d.unwrap_or(0); b.thumb = th.unwrap_or(0) }
            if ind == Some(true) { vw(vm, v).click = false }
        }
        Kind::Linear { .. } => {
            let (o, sum, show, d) = (num(vm, &s, "orientation"), flt(vm, &s, "weightSum"), num(vm, &s, "showDividers"), drawable(vm, &s, "divider"));
            if let Kind::Linear { down, gravity, sum: q, divider, show: sh } = &mut vw(vm, v).kind { if let Some(o) = o { *down = o == 1 } if let Some(g) = g { *gravity = g } if let Some(x) = sum { *q = x } if let Some(x) = show { *sh = x } if let Some(x) = d { *divider = x } }
            if base_is(vm, v, "MaterialButtonToggleGroup") { material::group(vm, v, &s) }
            if base_is(vm, v, "Toolbar") { toolbar_colors(vm, v, &s)?; if let Some(t) = string(vm, &s, "title") { let t = vm.str(&t); set_title(vm, v, t, false)? } if let Some(t) = string(vm, &s, "subtitle") { let t = vm.str(&t); set_title(vm, v, t, true)? } if let Some(d) = drawable(vm, &s, "navigationIcon") { set_nav(vm, v, d)?; } if let Some(m) = s.get("menu") { let id = m.val.data; vm.call(v, "inflateMenu(I)V", &[id as u64])?; } }
            else if base_is(vm, v, "NavigationBarView") { material::keep(vm, v, &s, &["itemIconTint", "itemTextColor"]); material::indicator(vm, v, &s); if let Some(h) = s.get("headerLayout") { let id = h.val.data; let c = vw(vm, v).ctx; layout(vm, c, id, v, true)?; } if let Some(m) = s.get("menu") { let id = m.val.data; vm.call(v, "inflateMenu(I)V", &[id as u64])?; } }
            else if base_is(vm, v, "TextInputLayout") { material::text_input(vm, v, &s)? }
        }
        Kind::Relative { .. } => if let (Some(g), Kind::Relative { gravity }) = (g, &mut vw(vm, v).kind) { *gravity = g },
        Kind::Grid { .. } => { let (c, w, o) = (num(vm, &s, "columnCount"), num(vm, &s, "rowCount"), num(vm, &s, "orientation")); if let Kind::Grid { cols, rows, down } = &mut vw(vm, v).kind { *cols = c.unwrap_or(0); *rows = w.unwrap_or(0); *down = o == Some(1) } }
        Kind::Table { .. } => { let cols = |x: Option<String>| -> (Vec<i32>, bool) { let x = x.unwrap_or_default(); (x.split(',').filter_map(|p| p.trim().parse().ok()).collect(), x.contains('*')) }; let (a, b) = (cols(string(vm, &s, "stretchColumns")), cols(string(vm, &s, "shrinkColumns"))); if let Kind::Table { stretch, shrink, all } = &mut vw(vm, v).kind { (*stretch, *shrink, *all) = (a.0, b.0, (a.1, b.1)) } }
        Kind::Scroll { .. } if tabs => {
            material::keep(vm, v, &s, &["tabTextColor", "tabSelectedTextColor", "tabIndicatorColor", "tabIconTint"]);
            let (m, look) = (num(vm, &s, "tabMode"), s.get("tabTextAppearance").map(|a| a.val));
            if let Some(m) = m { vm.set(v, "mode", m as u32 as u64) }
            if let Some(a) = look { let id = vm.ui.style_id(a); vm.set(v, "look", id as u64) }
        }
        Kind::Scroll { .. } => if let Some(f) = flag(vm, &s, "fillViewport") { if let Kind::Scroll { fill, .. } = &mut vw(vm, v).kind { *fill = f } },
        Kind::List(_) => {
            let (cols, h, vs, dh, cw, choice, span, o) = (num(vm, &s, "numColumns"), dim(vm, &s, "horizontalSpacing"), dim(vm, &s, "verticalSpacing"), dim(vm, &s, "dividerHeight"), dim(vm, &s, "columnWidth"), num(vm, &s, "choiceMode"), num(vm, &s, "spanCount"), num(vm, &s, "orientation"));
            let null = s.get("divider").is_some_and(|a| a.val.ty == REF && a.val.data == 0 || a.val.ty == 0);
            let d = drawable(vm, &s, "divider");
            let lm = string(vm, &s, "layoutManager");
            if let Some(l) = list(vm, v) { if let Some(c) = cols { l.columns = c } l.gap = (h.unwrap_or(0), vs.unwrap_or(0)); l.col_w = cw.unwrap_or(0); if null { l.divider = 0; l.divider_d = 0 } if let Some(d) = d { l.divider_d = d } if let Some(x) = dh { l.divider = x } if let Some(c) = choice { l.choice = c as u8 } if o == Some(0) && l.recycler { l.across = true } if let Some(n) = span { l.spans = n } }
            if let Some(m) = lm { let c = if m.contains("Grid") { "androidx/recyclerview/widget/GridLayoutManager" } else { "androidx/recyclerview/widget/LinearLayoutManager" }; let m = vm.new(c, Data::None); vm.set(m, "spans", span.unwrap_or(1) as u64); vm.set(m, "across", (o == Some(0)) as u64); super::list::set_manager(vm, v, m) }
            if let Some(e) = s.get("entries") { let id = e.val.data; let a = content::string_array(vm, id); super::list::simple_adapter(vm, v, a)? }
        }
        Kind::Spinner { .. } => if let Some(e) = s.get("entries") { let id = e.val.data; let a = content::string_array(vm, id); super::list::simple_adapter(vm, v, a)? },
        _ => {
            if base_is(vm, v, "TabItem") {
                if let Some(t) = string(vm, &s, "text") { let t = vm.str(&t); vm.set(v, "text", t as u64) }
                if let Some(d) = drawable(vm, &s, "icon") { vm.set(v, "icon", d as u64) }
                if let Some(l) = s.get("layout").map(|a| a.val.data) { let c = vw(vm, v).ctx; let k = layout(vm, c, l, 0, false)?; vm.set(v, "custom", k as u64) }
            }
            if base_is(vm, v, "ViewStub") { let l = s.get("layout").map_or(0, |a| a.val.data); let own = s.get("inflatedId").map_or(0, |a| a.val.data); let w = vw(vm, v); w.vis = 8; w.tags.push((-50, l)); w.tags.push((-51, own)) }
            if base_is(vm, v, "FragmentContainerView") { if let Some(n) = string(vm, &s, "name") { let c = vw(vm, v).ctx; dialog::fragment_in(vm, c, &n, v)? } }
            if let Some(ids) = string(vm, &s, "constraint_referenced_ids") { let v2: Vec<i32> = ids.split(',').filter_map(|n| vm.ui.table.id(&format!("id/{}", n.trim()))).map(|x| x as i32).collect(); super::constraint::set_refs(vm, v, v2) }
            if let Some(d) = num(vm, &s, "barrierDirection") { vw(vm, v).tags.push((-60, d as u32)) }
        }
    }
    Ok(())
}
fn toolbar_colors(vm: &mut Vm, v: Ref, s: &Set) -> Result<(), Stop> {
    for (n, look, sub) in [("titleTextColor", "titleTextAppearance", false), ("subtitleTextColor", "subtitleTextAppearance", true)] {
        let c = states(vm, s, n);
        let id = s.get(look).map_or(0, |a| vm.ui.style_id(a.val));
        if c.is_none() && (id == 0 || id >> 24 == 1) { continue }
        let t = title_view(vm, v, sub)?;
        if id != 0 && id >> 24 != 1 { text_appearance(vm, t, id) }
        if let (Some(c), Some(t)) = (c, text(vm, t)) { t.color = dr::plain(dr::pick(&c, &[dr::ENABLED])) }
    }
    material::keep(vm, v, s, &["navigationIconTint"]);
    Ok(())
}
fn text_view(vm: &mut Vm, v: Ref, s: &Set) -> Result<(), Stop> {
    if let Some(a) = s.get("textAppearance") { let id = vm.ui.style_id(a.val); if id != 0 { text_appearance(vm, v, id) } }
    text_attrs(vm, v, s);
    let (hint, words, on_, off) = (string(vm, s, "hint"), string(vm, s, "text"), string(vm, s, "textOn"), string(vm, s, "textOff"));
    let (g, lines, max, min, single, ell) = (num(vm, s, "gravity").map(start), num(vm, s, "lines"), num(vm, s, "maxLines"), num(vm, s, "minLines"), flag(vm, s, "singleLine"), num(vm, s, "ellipsize"));
    let (add, mul, len, ems, mw, mh, ime) = (flt(vm, s, "lineSpacingExtra"), flt(vm, s, "lineSpacingMultiplier"), num(vm, s, "maxLength"), num(vm, s, "ems").or(num(vm, s, "minEms")), dim(vm, s, "maxWidth"), dim(vm, s, "maxHeight"), num(vm, s, "imeOptions"));
    let (pw, input) = (flag(vm, s, "password"), num(vm, s, "inputType"));
    let mut around = [0; 4];
    for (i, n) in [["drawableStart", "drawableLeft"], ["drawableTop", "drawableTop"], ["drawableEnd", "drawableRight"], ["drawableBottom", "drawableBottom"]].iter().enumerate() { for n in n { for n in [n.to_string(), format!("{n}Compat")] { if around[i] == 0 { around[i] = drawable(vm, s, &n).unwrap_or(0) } } } }
    if let Some(i) = drawable(vm, s, "icon") { around[0] = i; let q = (18.0 * vm.ui.density) as i32; dr::dw(vm, i).bounds = (0, 0, q, q); if let Some(t) = text(vm, v) { let c = t.color.clone(); t.around_pad = 8; dr::dw(vm, i).tint = Some(c) } }
    let (pad, tint) = (dim(vm, s, "drawablePadding").or(dim(vm, s, "iconPadding")), states(vm, s, "drawableTint").or_else(|| states(vm, s, "iconTint")));
    if let Some(c) = tint { for d in around { if d != 0 { dr::dw(vm, d).tint = Some(c.clone()) } } }
    let mark = s.get("button").filter(|a| a.val.data != 0).map(|a| a.val).map_or(0, |a| vm.drawable(a));
    let checked = flag(vm, s, "checked");
    // Buttons of a Material theme are in capitals unless it is a Material 3 one, which says so itself.
    if let Some(n) = input { input_type(vm, v, n) }
    if let Some(t) = text(vm, v) {
        if let Some(h) = hint { t.hint = Rc::new(h.chars().collect()) }
        if let Some(mut g) = g { if g & 7 == 0 { g |= 3 } if g & 0x70 == 0 { g |= 0x30 } t.gravity = g }
        if let Some(n) = lines { t.lines = n } if let Some(n) = max { t.max_lines = n; if n > 1 { t.single = false } } if let Some(n) = min { t.min_lines = n } if let Some(b) = single { t.single = b } if let Some(e) = ell { t.ellipsize = e as u8 }
        if let Some(x) = add { t.line_add = x } if let Some(x) = mul { t.line_mul = x } if let Some(n) = len { t.max_len = n.max(0) as usize } if let Some(n) = ems { t.ems = n } if let Some(n) = mw { t.max_w = n } if let Some(n) = mh { t.max_h = n } if let Some(n) = ime { t.ime = n }
        if pw == Some(true) { t.password = true }
        t.around = around;
        if let Some(p) = pad { t.around_pad = p }
        if mark != 0 { t.mark = mark }
        if on_.is_some() { t.on_text = on_ } if off.is_some() { t.off_text = off.clone(); if t.check == 4 { t.s = Rc::new(off.unwrap().chars().collect()) } }
        t.changed();
    }
    if let Some(w) = words { let w = vm.str(&w); set_text(vm, v, w, false)?; if let Some(t) = text(vm, v) { t.cursor = 0; t.anchor = 0 } }
    if checked == Some(true) { vw(vm, v).checked = true; if let Some(t) = text(vm, v) { if t.check == 4 { if let Some(s) = &t.on_text { t.s = Rc::new(s.chars().collect()) } } } }
    Ok(())
}

/// The layouts for list rows that Android ships.
fn system_layout(vm: &mut Vm, ctx: Ref, id: u32, parent: Ref, add: bool) -> Result<Ref, Stop> {
    let d = vm.ui.density;
    let px = |v: f32| (v * d) as i32;
    let row = |vm: &mut Vm, class: &str, size: f32, id: i32| { let v = vm.new(class, Data::None); let c = if vm.ui.dark { 0xffffffff } else { 0xde000000 }; let w = vw(vm, v); (w.ctx, w.id, w.min_h, w.pad) = (ctx, id, px(48.0), (px(16.0), 0, px(16.0), 0)); if let Some(t) = text(vm, v) { t.size = size * d; t.color = dr::plain(c); t.gravity = 0x13 } let w = vw(vm, v); (w.click, w.focus) = (false, false); v };
    let v = match id & 0xffff {
        4 => { let b = vm.new("android/widget/LinearLayout", Data::None); let w = vw(vm, b); (w.ctx, w.min_h, w.pad) = (ctx, px(64.0), (px(16.0), px(8.0), px(16.0), px(8.0))); if let Kind::Linear { down, gravity, .. } = &mut w.kind { *down = true; *gravity = 0x13 } for (id, s) in [(0x01020014, 16.0), (0x01020015, 14.0)] { let t = row(vm, "android/widget/TextView", s, id); vw(vm, t).min_h = 0; vw(vm, t).pad = (0, 0, 0, 0); if s < 16.0 { let c = if vm.ui.dark { 0xb3ffffff } else { 0x8a000000 }; if let Some(t) = text(vm, t) { t.color = dr::plain(c) } } add_view(vm, b, t, -1, 0)? } b }
        8 => { let v = row(vm, "android/widget/TextView", 16.0, 0x01020014); vw(vm, v).min_h = 0; vw(vm, v).pad = (px(8.0), 0, px(8.0), 0); if let Some(t) = text(vm, v) { t.single = true; t.ellipsize = 3 } v }
        9 | 0xa => row(vm, "android/widget/TextView", 16.0, 0x01020014),
        5 | 0xf => row(vm, "android/widget/RadioButton", 16.0, 0x01020014),
        0x10 => row(vm, "android/widget/CheckBox", 16.0, 0x01020014),
        _ => row(vm, "android/widget/TextView", 16.0, 0x01020014),
    };
    let c = if parent != 0 { lp_class(vm, parent) } else { "android/view/ViewGroup$LayoutParams" };
    vw(vm, v).lp = new_lp(vm, c, -1, -2);
    if parent != 0 && add { add_view(vm, parent, v, -1, 0)?; return Ok(parent) }
    Ok(v)
}

// ---- styled attributes -----------------------------------------------------------------------

/// Look attributes up the way obtainStyledAttributes does.
pub fn styled(vm: &mut Vm, set: Ref, want: &[i32], def_attr: u32, def_style: u32) -> Ref {
    let at = match vm.d(set) { Data::Attrs(a) => a.clone(), _ => Rc::new(vec![]) };
    let mut styles = vec![];
    if let Some(a) = at.iter().find(|a| &*a.name == "style") { styles.push(if a.val.ty == ATTR { vm.ui.theme.get(&a.val.data).map_or(0, |v| v.data) } else { a.val.data }) }
    if def_attr != 0 { if let Some(v) = vm.ui.theme.get(&def_attr) { styles.push(v.data) } }
    if def_style != 0 { styles.push(def_style) }
    let maps: Vec<_> = styles.into_iter().map(|s| vm.ui.style(s)).collect();
    let vals = want.iter().map(|w| {
        let w = *w as u32;
        if let Some(a) = at.iter().find(|a| a.id == w) { return Some(a.clone()) }
        let v = maps.iter().find_map(|m| m.iter().find(|x| x.0 == w).map(|x| x.1)).or_else(|| vm.ui.theme.get(&w).copied()).or_else(|| if w >> 24 == 1 && want.len() < 6 { vm.ui.deref(Raw { ty: ATTR, data: w }) } else { None })?;
        Some(Attr { name: "".into(), id: w, text: None, val: v })
    }).filter(|_| true).map(|a: Option<Attr>| a.filter(|a| !(a.val.ty == 0 || a.val.ty == REF && a.val.data == 0))).collect();
    vm.new("android/content/res/TypedArray", Data::Typed(Box::new(Typed { vals })))
}
fn val(vm: &Vm, t: u64, i: u64) -> Option<Attr> { match vm.d(r(t)) { Data::Typed(t) => t.vals.get(i as usize).cloned().flatten(), _ => None } }
fn solved(vm: &Vm, t: u64, i: u64) -> Option<Raw> { val(vm, t, i).and_then(|a| vm.ui.deref(a.val)) }
fn chars_of(vm: &mut Vm, a: &[u64]) -> R { match val(vm, a[0], a[1]).and_then(|x| vm.ui.attr_text(&x)) { Some(s) => o(vm.str(&s)), None => NOTHING } }
fn as_dim(vm: &Vm, v: Raw) -> f32 { match v.ty { DIMEN => v.pixels(vm.ui.density), FLOAT => f32::from_bits(v.data), _ => v.data as i32 as f32 } }
fn res_id(vm: &Vm, x: Option<Attr>) -> Option<u32> { let mut v = x?.val; for _ in 0..8 { if v.ty == ATTR { v = *vm.ui.theme.get(&v.data)? } else { break } } (v.ty == REF).then_some(v.data) }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    g.def("android/view/LayoutInflater", ob, "", "ctx", &[
        ("from", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); vm.set(l, "ctx", a[0]); o(l) }), ("cloneInContext", |vm, a, _| { let l = vm.new("android/view/LayoutInflater", Data::None); vm.set(l, "ctx", a[1]); o(l) }), ("getContext", |vm, a, _| Ok(vm.get(r(a[0]), "ctx"))),
        ("inflate", |vm, a, m| { let c = r(vm.get(r(a[0]), "ctx")); let p = r(a[2]); o(layout(vm, c, a[1] as u32, p, if m.argc() == 3 { a[3] != 0 } else { p != 0 })?) }), ("setFactory2", |_, _, _| NOTHING), ("setFactory", |_, _, _| NOTHING),
    ]);
    g.def("android/view/ContextThemeWrapper", "android/content/ContextWrapper", "", "", &[]);
    g.same("androidx/appcompat/view/ContextThemeWrapper", "android/view/ContextThemeWrapper", "");
    g.iface("android/util/AttributeSet", "", &[]);
    g.def("azz/Attrs", ob, "android/util/AttributeSet", "", &[
        ("getAttributeCount", |vm, a, _| i(match vm.d(r(a[0])) { Data::Attrs(x) => x.len() as i32, _ => 0 })), ("getAttributeName", |vm, a, _| { let n = match vm.d(r(a[0])) { Data::Attrs(x) => x.get(a[1] as usize).map(|a| a.name.clone()), _ => None }; match n { Some(n) => o(vm.str(&n)), None => NOTHING } }), ("getAttributeValue", |vm, a, m| { let x = match vm.d(r(a[0])) { Data::Attrs(x) => if m.argc() == 1 { x.get(a[1] as usize).cloned() } else { let n = vm.s(r(a[2])); x.iter().find(|a| *a.name == n).cloned() }, _ => None }; match x.and_then(|x| vm.ui.attr_text(&x)) { Some(s) => o(vm.str(&s)), None => NOTHING } }),
        ("getAttributeResourceValue", |vm, a, m| { let n = if m.argc() == 3 { vm.s(r(a[2])) } else { String::new() }; let x = match vm.d(r(a[0])) { Data::Attrs(x) => if m.argc() == 2 { x.get(a[1] as usize).cloned() } else { x.iter().find(|a| *a.name == n).cloned() }, _ => None }; i(x.filter(|x| x.val.ty == REF).map_or(a[m.argc()] as i32, |x| x.val.data as i32)) }),
        ("getAttributeIntValue", |vm, a, m| { let n = vm.s(r(a[2])); let x = match vm.d(r(a[0])) { Data::Attrs(x) => x.iter().find(|a| *a.name == n).cloned(), _ => None }; i(x.and_then(|x| vm.ui.deref(x.val)).map_or(a[m.argc()] as i32, |v| v.data as i32)) }), ("getAttributeBooleanValue", |vm, a, m| { let n = vm.s(r(a[2])); let x = match vm.d(r(a[0])) { Data::Attrs(x) => x.iter().find(|a| *a.name == n).cloned(), _ => None }; z(x.and_then(|x| vm.ui.deref(x.val)).map_or(a[m.argc()] != 0, |v| v.data != 0)) }),
    ]);
    g.def("android/content/res/TypedArray", ob, "java/lang/AutoCloseable", "", &[
        ("length", |vm, a, _| i(match vm.d(r(a[0])) { Data::Typed(t) => t.vals.len() as i32, _ => 0 })), ("getIndexCount", |vm, a, _| i(match vm.d(r(a[0])) { Data::Typed(t) => t.vals.iter().flatten().count() as i32, _ => 0 })), ("getIndex", |vm, a, _| i(match vm.d(r(a[0])) { Data::Typed(t) => t.vals.iter().enumerate().filter(|x| x.1.is_some()).nth(a[1] as usize).map_or(-1, |x| x.0 as i32), _ => 0 })), ("hasValue", |vm, a, _| z(val(vm, a[0], a[1]).is_some())), ("hasValueOrEmpty", |vm, a, _| z(val(vm, a[0], a[1]).is_some())), ("recycle", |_, _, _| NOTHING), ("close", |_, _, _| NOTHING),
        ("getString", |vm, a, _| chars_of(vm, a)), ("getText", |vm, a, _| chars_of(vm, a)), ("getNonResourceString", |vm, a, _| chars_of(vm, a)),
        ("getInt", |vm, a, _| i(solved(vm, a[0], a[1]).map_or(a[2] as i32, |v| v.data as i32))), ("getInteger", |vm, a, _| i(solved(vm, a[0], a[1]).map_or(a[2] as i32, |v| v.data as i32))), ("getBoolean", |vm, a, _| z(solved(vm, a[0], a[1]).map_or(a[2] != 0, |v| v.data != 0))), ("getFloat", |vm, a, _| fl(solved(vm, a[0], a[1]).map_or(gf(a[2]), |v| if v.ty == FLOAT { f32::from_bits(v.data) } else if v.ty == DIMEN { v.complex() } else { v.data as i32 as f32 }))), ("getFraction", |vm, a, _| fl(solved(vm, a[0], a[1]).map_or(gf(a[4]), |v| v.complex() * a[2] as i32 as f32))),
        ("getDimension", |vm, a, _| fl(solved(vm, a[0], a[1]).map_or(gf(a[2]), |v| as_dim(vm, v)))), ("getDimensionPixelSize", |vm, a, _| i(solved(vm, a[0], a[1]).map_or(a[2] as i32, |v| if v.ty == DIMEN { (as_dim(vm, v) + 0.5) as i32 } else { v.data as i32 }))), ("getDimensionPixelOffset", |vm, a, _| i(solved(vm, a[0], a[1]).map_or(a[2] as i32, |v| as_dim(vm, v) as i32))), ("getLayoutDimension", |vm, a, m| i(solved(vm, a[0], a[1]).map_or(if m.p(1) == "I" { a[2] as i32 } else { 0 }, |v| if v.ty == DIMEN { (as_dim(vm, v) + 0.5) as i32 } else { v.data as i32 }))),
        ("getColor", |vm, a, _| { let v = val(vm, a[0], a[1]); i(v.and_then(|v| vm.states(v.val)).map_or(a[2] as i32, |c| dr::pick(&c, &[dr::ENABLED]) as i32)) }), ("getColorStateList", |vm, a, _| { let v = val(vm, a[0], a[1]); match v.and_then(|v| vm.states(v.val)) { Some(c) => o(new_color_list(vm, c)), None => NOTHING } }), ("getDrawable", |vm, a, _| { let v = val(vm, a[0], a[1]); o(v.map_or(0, |v| vm.drawable(v.val))) }), ("getResourceId", |vm, a, _| { let v = val(vm, a[0], a[1]); i(res_id(vm, v).map_or(a[2] as i32, |v| v as i32)) }), ("peekValue", |vm, a, _| { match solved(vm, a[0], a[1]) { Some(v) => { let t = vm.new("android/util/TypedValue", Data::None); fill_value(vm, t, v, 0); o(t) } None => NOTHING } }), ("getType", |vm, a, _| i(solved(vm, a[0], a[1]).map_or(0, |v| v.ty as i32))), ("getValue", |vm, a, _| { match solved(vm, a[0], a[1]) { Some(v) => { fill_value(vm, r(a[2]), v, 0); z(true) } None => z(false) } }), ("getTextArray", |vm, a, _| { let v = val(vm, a[0], a[1]); let id = res_id(vm, v).unwrap_or(0); let s = content::string_array(vm, id); o(vm.array("[Ljava/lang/CharSequence;", s)) }), ("getResources", |vm, _, _| o(content::resources(vm))),
    ]);
}
pub fn fill_value(vm: &mut Vm, t: Ref, v: Raw, id: u32) { vm.set(t, "type", v.ty as u64); vm.set(t, "data", v.data as u64); vm.set(t, "resourceId", id as u64); if v.ty == STR { if let Some(s) = vm.ui.text_of(v) { let s = vm.str(&s); vm.set(t, "string", s as u64) } } }
