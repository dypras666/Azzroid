//! Views as apps use them: the methods of View, ViewGroup and the standard widgets.
use super::drawable as dr;
use super::paint::*;
use super::view::*;
use super::*;

pub fn r(x: u64) -> Ref { x as Ref }
const NOTHING_SET: i32 = i32::MIN;

/// A text colour that the theme sets, for a view that is enabled.
pub fn theme_color(vm: &mut Vm, name: &str) -> Option<u32> {
    let own = vm.ui.attr_id(name);
    let v = vm.ui.theme.get(&own).filter(|_| own != 0).or_else(|| system_attr(name).and_then(|a| vm.ui.theme.get(&a))).copied()?;
    vm.states(v).map(|s| dr::pick(&s, &[dr::ENABLED]))
}
/// What a widget is before its attributes: `base` is the nearest class that Azzroid provides.
pub fn default_view(vm: &mut Vm, base: &str) -> View {
    let d = vm.ui.density;
    let px = |v: f32| (v * d + 0.5) as i32;
    let ink = theme_color(vm, "textColorPrimary").unwrap_or(if vm.ui.dark { 0xffffffff } else { 0xde000000 });
    let soft = theme_color(vm, "textColorSecondary").unwrap_or(if vm.ui.dark { 0xb3ffffff } else { 0x8a000000 });
    let accent = vm.ui.accent;
    let hint = theme_color(vm, "textColorHint").unwrap_or(if vm.ui.dark { 0x80ffffff } else { 0x61000000 });
    let mut name = base.to_string();
    let label = |size: f32, c: u32| { let mut t = Text::new(size * d, c); t.hint_color = hint; t };
    let states = |on: u32, off: u32| Rc::new(vec![(vec![-dr::ENABLED], off), (vec![], on)]);
    loop {
        let short = name.rsplit(['/', '$']).next().unwrap_or("").to_string();
        let mut v = match &*short {
            "TextView" | "Chronometer" | "TextClock" => { View::new(Kind::Text(Box::new(label(14.0, soft)))) }
            "CheckedTextView" => { let mut t = label(16.0, ink); t.gravity = 0x13; View::new(Kind::Text(Box::new(t))) }
            "Button" => {
                let mut t = label(14.0, ink);
                t.face.bold = true;
                t.gravity = 0x11;
                t.color = states(ink, with_alpha(ink, 0.4));
                let mut v = View::new(Kind::Text(Box::new(t)));
                (v.click, v.focus, v.min_w, v.min_h, v.pad) = (true, true, px(88.0), px(48.0), (px(12.0), px(10.0), px(12.0), px(10.0)));
                v.bg = button(vm, if vm.ui.dark { 0xff5a595b } else { 0xffd6d7d7 }, 2.0, 6.0);
                v
            }
            "MaterialButton" | "ExtendedFloatingActionButton" => {
                let on = if is_dark(accent) { 0xffffffff } else { 0xff000000 };
                let mut t = label(14.0, on);
                t.face.bold = true;
                t.gravity = 0x11;
                t.color = states(on, with_alpha(ink, 0.4));
                let mut v = View::new(Kind::Text(Box::new(t)));
                (v.click, v.focus, v.min_w, v.min_h, v.pad) = (true, true, px(64.0), px(48.0), (px(16.0), px(8.0), px(16.0), px(8.0)));
                v.bg = button(vm, accent, 4.0, 6.0);
                v
            }
            "Chip" => { let mut t = label(14.0, ink); t.gravity = 0x10; let mut v = View::new(Kind::Text(Box::new(t))); (v.click, v.min_h, v.pad) = (true, px(32.0), (px(12.0), px(6.0), px(12.0), px(6.0))); let s = dr::ShapeInfo { color: Some(Rc::new(vec![(vec![dr::CHECKED], with_alpha(accent, 0.25)), (vec![], if vm.ui.dark { 0xff505050 } else { 0xffe4e4e4 })])), radii: [16.0 * d; 4], ..Default::default() }; v.bg = dr::make(vm, dr::Kind::Shape(Box::new(s))); v }
            "EditText" | "AutoCompleteTextView" => {
                let mut t = label(18.0, ink);
                (t.edit, t.gravity) = (true, 0x33);
                let mut v = View::new(Kind::Text(Box::new(t)));
                (v.click, v.focus, v.min_h, v.pad) = (true, true, px(45.0), (px(4.0), px(10.0), px(4.0), px(11.0)));
                v.bg = field(vm);
                v
            }
            "CheckBox" | "RadioButton" | "Switch" | "SwitchCompat" | "ToggleButton" => {
                let mut t = label(14.0, ink);
                t.gravity = 0x13;
                t.check = match &*short { "CheckBox" => 1, "RadioButton" => 2, "ToggleButton" => 4, _ => 3 };
                t.color = states(ink, with_alpha(ink, 0.4));
                let tog = t.check == 4;
                let mut v = View::new(Kind::Text(Box::new(t)));
                (v.click, v.focus) = (true, true);
                if tog { if let Kind::Text(t) = &mut v.kind { (t.on_text, t.off_text, t.gravity) = (Some("ON".into()), Some("OFF".into()), 0x11); t.s = Rc::new("OFF".chars().collect()) } (v.min_w, v.min_h, v.pad) = (px(88.0), px(48.0), (px(12.0), px(10.0), px(12.0), px(10.0))); v.bg = button(vm, if vm.ui.dark { 0xff5a595b } else { 0xffd6d7d7 }, 2.0, 6.0) }
                v
            }
            "ImageView" | "ImageButton" | "FloatingActionButton" | "ShapeableImageView" => {
                let mut v = View::new(Kind::Image(Box::new(Image { d: 0, scale: 3, ts: Default::default(), adjust: false, tint: None, max_w: 0, max_h: 0, alpha: 255, round: 0.0 })));
                if short == "ImageButton" { (v.click, v.focus, v.pad) = (true, true, (px(12.0), px(12.0), px(12.0), px(12.0))); v.bg = button(vm, if vm.ui.dark { 0xff5a595b } else { 0xffd6d7d7 }, 2.0, 6.0); if let Kind::Image(i) = &mut v.kind { i.scale = 5 } }
                if short == "FloatingActionButton" {
                    (v.click, v.focus, v.min_w, v.min_h, v.elev, v.pad) = (true, true, px(56.0), px(56.0), 6.0 * d, (px(16.0), px(16.0), px(16.0), px(16.0)));
                    v.bg = button(vm, accent, 28.0, 0.0);
                    if let Kind::Image(i) = &mut v.kind { i.tint = Some(dr::plain(if is_dark(accent) { 0xffffffff } else { 0xff000000 })) }
                }
                v
            }
            "ProgressBar" | "SeekBar" | "RatingBar" | "Slider" | "LinearProgressIndicator" | "CircularProgressIndicator" => {
                let seek = matches!(&*short, "SeekBar" | "Slider");
                let stars = if short == "RatingBar" { 5 } else { 0 };
                let mut v = View::new(Kind::Bar(Box::new(Bar { min: 0, max: if stars > 0 { 10 } else { 100 }, val: 0, second: 0, spin: !seek && stars == 0, wide: seek || short.starts_with("Linear"), seek, stars, step: 0.5, tint: None, back: None, d: 0, thumb: 0 })));
                if seek { v.focus = true; v.pad = (px(6.0), 0, px(6.0), 0) }
                if stars > 0 { v.click = true }
                v
            }
            "LinearLayout" | "RadioGroup" | "TableRow" | "Toolbar" | "MaterialToolbar" | "BottomNavigationView" | "AppBarLayout" | "TextInputLayout" | "SearchView" | "NumberPicker" | "ButtonBarLayout" | "LinearLayoutCompat" | "NavigationView" | "ImageCardView" | "DatePicker" | "TimePicker" | "MaterialButtonToggleGroup" => {
                let down = matches!(&*short, "RadioGroup" | "AppBarLayout" | "TextInputLayout" | "NumberPicker" | "NavigationView" | "ImageCardView" | "DatePicker" | "TimePicker");
                let mut v = View::new(Kind::Linear { down, gravity: 0x33, sum: 0.0, divider: 0, show: 0 });
                match &*short {
                    "Toolbar" | "MaterialToolbar" => { if let Kind::Linear { gravity, .. } = &mut v.kind { *gravity = 0x13 } v.min_h = px(56.0); v.pad = (px(4.0), 0, px(4.0), 0) }
                    "BottomNavigationView" => { v.min_h = px(56.0); v.elev = 8.0 * d; v.bg = dr::make(vm, dr::Kind::Color(if vm.ui.dark { 0xff303030 } else { 0xffffffff })) }
                    "NavigationView" => v.bg = dr::make(vm, dr::Kind::Color(if vm.ui.dark { 0xff303030 } else { 0xffffffff })),
                    "AppBarLayout" => { v.elev = 4.0 * d; let c = bar_color(vm); v.bg = dr::make(vm, dr::Kind::Color(c)) }
                    "ImageCardView" => { (v.focus, v.click, v.outline) = (true, true, true); let s = dr::ShapeInfo { color: Some(dr::plain(0xff37474f)), radii: [2.0 * d; 4], ..Default::default() }; v.bg = dr::make(vm, dr::Kind::Shape(Box::new(s))) }
                    _ => {}
                }
                v
            }
            "CardView" | "MaterialCardView" => { let mut v = View::new(Kind::Frame); (v.elev, v.corner) = (2.0 * d, 2.0 * d); let s = dr::ShapeInfo { color: Some(dr::plain(if vm.ui.dark { 0xff424242 } else { 0xffffffff })), radii: [2.0 * d; 4], ..Default::default() }; v.bg = dr::make(vm, dr::Kind::Shape(Box::new(s))); v }
            "ScrollView" | "NestedScrollView" => { let mut v = View::new(Kind::Scroll { across: false, fill: false }); v.focus = false; v }
            "HorizontalScrollView" => View::new(Kind::Scroll { across: true, fill: false }),
            "TabLayout" => { let mut v = View::new(Kind::Scroll { across: true, fill: true }); v.min_h = px(48.0); v }
            "ChipGroup" => View::new(Kind::Flow { gx: px(8.0), gy: px(8.0), one: false }),
            "ListView" | "ExpandableListView" | "GridView" | "RecyclerView" | "VerticalGridView" | "HorizontalGridView" => {
                let mut l = List { recycler: matches!(&*short, "RecyclerView" | "VerticalGridView" | "HorizontalGridView"), across: short == "HorizontalGridView", spans: 1, sel: -1, fresh: true, ..Default::default() };
                if matches!(&*short, "ListView" | "ExpandableListView") { l.divider = 1.max(px(1.0)); l.divider_d = dr::make(vm, dr::Kind::Color(if vm.ui.dark { 0x1fffffff } else { 0x1f000000 })) }
                if short == "GridView" { l.columns = 1 }
                View::new(Kind::List(Box::new(l)))
            }
            "Spinner" => { let mut v = View::new(Kind::Spinner { adapter: 0, sel: 0 }); (v.click, v.focus, v.min_h, v.pad) = (true, true, px(48.0), (px(8.0), 0, 0, 0)); v }
            "ViewPager" => View::new(Kind::Pager { adapter: 0, page: 0, drag: 0.0, pages: vec![], two: false, down: false }),
            "ViewPager2" => View::new(Kind::Pager { adapter: 0, page: 0, drag: 0.0, pages: vec![], two: true, down: false }),
            "RelativeLayout" => View::new(Kind::Relative { gravity: 0x33 }),
            "ConstraintLayout" | "MotionLayout" => View::new(Kind::Constraint),
            "GridLayout" => View::new(Kind::Grid { cols: 0, rows: 0, down: false }),
            "TableLayout" => View::new(Kind::Table { stretch: vec![], shrink: vec![], all: (false, false) }),
            "SurfaceView" | "GLSurfaceView" | "TextureView" => View::new(Kind::Surface(None)),
            "DrawerLayout" => View::new(Kind::Drawer { open: false }),
            "CoordinatorLayout" => View::new(Kind::Coordinator),
            "FrameLayout" | "SwipeRefreshLayout" | "ViewFlipper" | "ViewSwitcher" | "ViewAnimator" | "TabHost" | "FragmentContainerView" | "Flow" | "CollapsingToolbarLayout" | "VideoView" | "AbsoluteLayout" => View::new(Kind::Frame),
            _ => match vm.reg.map.get(&*name).map(|d| d.sup) { Some(s) if s != "java/lang/Object" && !s.is_empty() => { name = s.into(); continue } _ => View::new(Kind::Plain) },
        };
        v.no_draw = !matches!(v.kind, Kind::Plain);
        return v;
    }
}
fn bar_color(vm: &Vm) -> u32 { vm.ui.themed("colorPrimary").filter(|c| c.is_color()).map_or(0xff6200ee, |c| c.data) }
/// The rounded, inset background of a button.
fn button(vm: &mut Vm, c: u32, radius: f32, inset: f32) -> Ref {
    let d = vm.ui.density;
    let off = if vm.ui.dark { 0x1fffffff } else { 0x1f000000 };
    let s = dr::ShapeInfo { color: Some(Rc::new(vec![(vec![-dr::ENABLED], off), (vec![], c)])), radii: [radius * d; 4], ..Default::default() };
    let s = dr::make(vm, dr::Kind::Shape(Box::new(s)));
    let i = if inset > 0.0 { let n = (inset * d) as i32; dr::make(vm, dr::Kind::Inset(s, ((4.0 * d) as i32, n, (4.0 * d) as i32, n))) } else { s };
    dr::make(vm, dr::Kind::Ripple { color: if is_dark(c) { 0x40ffffff } else { 0x24000000 }, inner: i })
}
/// The line under a text field.
fn field(vm: &mut Vm) -> Ref {
    let d = vm.ui.density;
    let (a, idle) = (vm.ui.accent, if vm.ui.dark { 0xb3ffffff } else { 0x6b000000 });
    let line = |vm: &mut Vm, c: u32, h: f32| { let s = dr::ShapeInfo { color: Some(dr::plain(c)), h: (h * d).max(1.0) as i32, ..Default::default() }; let s = dr::make(vm, dr::Kind::Shape(Box::new(s))); dr::make(vm, dr::Kind::Layers(vec![(s, ((4.0 * d) as i32, 0, (4.0 * d) as i32, (7.0 * d) as i32), 0, (h * d).max(1.0) as i32, 0x57)])) };
    let (on, off) = (line(vm, a, 2.0), line(vm, idle, 1.0));
    dr::make(vm, dr::Kind::Selector(vec![(vec![dr::FOCUSED], on), (vec![], off)]))
}
pub fn is_app_bar(vm: &Vm, k: Ref) -> bool { vm.native_base(vm.class_of(k)).ends_with("AppBarLayout") }
pub fn base_is(vm: &Vm, k: Ref, n: &str) -> bool { let mut b = vm.native_base(vm.class_of(k)); loop { if b.rsplit('/').next() == Some(n) { return true } match vm.reg.map.get(b) { Some(d) if !d.sup.is_empty() => b = d.sup, _ => return false } } }

pub fn dirty(vm: &mut Vm) { vm.ui.dirty = true }
pub fn relayout(vm: &mut Vm) { vm.ui.dirty = true; vm.ui.relayout = true }
/// Remember a listener, or forget it if `l` is null.
pub fn on(vm: &mut Vm, v: Ref, n: &'static str, l: Ref) { let w = vw(vm, v); w.on.retain(|x| x.0 != n); if l != 0 { w.on.push((n, l)) } }
pub fn chars(vm: &Vm, r: Ref) -> Vec<char> { if r == 0 { vec![] } else { vm.s(r).chars().collect() } }
/// The plain text of any CharSequence, also one that is app code.
pub fn seq(vm: &mut Vm, x: Ref) -> Result<String, Stop> { if x == 0 { Ok(String::new()) } else { vm.to_s(x) } }

// ---- text ----------------------------------------------------------------------------------

/// The looks that a text's spans give it.
pub fn spans_of(vm: &mut Vm, x: Ref) -> Vec<Span> {
    let list = if x == 0 { 0 } else { r(vm.get(x, "spans")) };
    if list == 0 { return vec![] }
    let t = vm.text16(x);
    // Spans count UTF-16 units, the view counts characters: the second half of a pair is none.
    let mut n = 0;
    let chars: Vec<usize> = std::iter::once(0).chain(t.iter().enumerate().map(|(i, c)| { n += !(i > 0 && c & 0xfc00 == 0xdc00 && t[i - 1] & 0xfc00 == 0xd800) as usize; n })).collect();
    let at = |i: u64| chars[(i as usize).min(t.len())];
    let den = vm.ui.density;
    let accent = vm.ui.accent;
    let mut o = vec![];
    for s in vm.items(list).unwrap_or_default() {
        let w = r(vm.get(s, "what"));
        let mut p = Span { a: at(vm.get(s, "start")), b: at(vm.get(s, "end")), ..Default::default() };
        if vm.is(w, "android/text/style/ClickableSpan") { p.click = w; p.color = Some(accent); p.under = true }
        let v = vm.get(w, "v");
        match vm.native_base(vm.class_of(w)).rsplit('/').next().unwrap_or("") {
            "ForegroundColorSpan" => p.color = Some(v as u32), "BackgroundColorSpan" => p.back = Some(v as u32), "StyleSpan" => { p.bold = v & 1 != 0; p.italic = v & 2 != 0 } "UnderlineSpan" => p.under = true, "StrikethroughSpan" => p.strike = true,
            "RelativeSizeSpan" => p.scale = gf(v), "AbsoluteSizeSpan" => p.size = v as i32 as f32 * if vm.get(w, "dip") != 0 { den } else { 1.0 }, "SuperscriptSpan" | "SubscriptSpan" => p.scale = 0.7,
            "TypefaceSpan" => { let f = vm.opt(r(vm.get(w, "family"))).unwrap_or_default(); p.mono = f.contains("mono"); p.bold = f.contains("medium") || f.contains("bold") }
            _ => if p.click == 0 { continue },
        }
        if p.a < p.b { o.push(p) }
    }
    o
}
pub fn set_text(vm: &mut Vm, v: Ref, x: Ref, tell: bool) -> Result<(), Stop> {
    let s: Vec<char> = seq(vm, x)?.chars().collect();
    let sp = if x != 0 && !matches!(vm.d(x), Data::Str(_)) { spans_of(vm, x) } else { vec![] };
    let Some(t) = text(vm, v) else { return Ok(()) };
    let old = t.s.clone();
    let s = if t.max_len > 0 && t.edit && s.len() > t.max_len { s[..t.max_len].to_vec() } else { s };
    if *old == s && t.spans.is_empty() && sp.is_empty() && !tell { return Ok(()) }
    let edit = t.edit;
    let n = s.len();
    let same = old.len() == s.len();
    (t.s, t.spans) = (Rc::new(s), Rc::new(sp));
    if edit { t.obj = 0; t.cursor = if t.cursor == old.len() { n } else { t.cursor.min(n) }; t.cursor = if tell { n.min(t.cursor) } else { t.cursor }; t.anchor = t.cursor } else { t.obj = x }
    t.changed();
    // A text that keeps its length in a fixed box needs no new layout, but most boxes are not fixed.
    let _ = same;
    relayout(vm);
    if tell { watch(vm, v, &old, 0, old.len(), n)? }
    Ok(())
}
/// Tell the TextWatchers what changed: `a` is where, `gone` and `came` how many characters.
pub fn watch(vm: &mut Vm, v: Ref, old: &[char], a: usize, gone: usize, came: usize) -> Result<(), Stop> {
    let ls: Vec<Ref> = vw(vm, v).on.iter().filter(|x| x.0 == "text").map(|x| x.1).collect();
    let own = vm.overrides(v, "onTextChanged(Ljava/lang/CharSequence;III)V").is_some();
    if ls.is_empty() && !own { return Ok(()) }
    let o: String = old.iter().collect();
    let before = vm.str(&o);
    vm.pins.push(before);
    let res = (|| {
        for l in &ls { vm.call(*l, "beforeTextChanged(Ljava/lang/CharSequence;III)V", &[before as u64, a as u64, gone as u64, came as u64])?; }
        let now = get_text(vm, v);
        if own { vm.call(v, "onTextChanged(Ljava/lang/CharSequence;III)V", &[now as u64, a as u64, gone as u64, came as u64])?; }
        for l in &ls { vm.call(*l, "onTextChanged(Ljava/lang/CharSequence;III)V", &[now as u64, a as u64, gone as u64, came as u64])?; }
        for l in &ls { let now = get_text(vm, v); vm.call(*l, "afterTextChanged(Landroid/text/Editable;)V", &[now as u64])?; }
        Ok(())
    })();
    vm.pins.pop();
    res
}
/// The object that getText returns.
pub fn get_text(vm: &mut Vm, v: Ref) -> Ref {
    let Some(t) = text(vm, v) else { return vm.str("") };
    if t.obj != 0 { return t.obj }
    let (s, edit): (String, bool) = (t.s.iter().collect(), t.edit);
    let o = if edit { let o = vm.new("android/text/SpannableStringBuilder", Data::Buf(s.encode_utf16().collect())); vm.set(o, "view", v as u64); o } else { vm.str(&s) };
    if let Some(t) = text(vm, v) { t.obj = o }
    o
}
/// An Editable was changed by the app: show it in its field.
pub fn editable_changed(vm: &mut Vm, x: Ref) -> Result<(), Stop> {
    let v = r(vm.get(x, "view"));
    if v == 0 { return Ok(()) }
    let s: Vec<char> = vm.s(x).chars().collect();
    let Some(t) = text(vm, v) else { return Ok(()) };
    if t.obj != x || *t.s == s { return Ok(()) }
    let (old, n) = (t.s.clone(), s.len());
    t.cursor = if t.cursor >= old.len() { n } else { t.cursor.min(n) };
    t.anchor = t.cursor;
    t.s = Rc::new(s);
    t.changed();
    relayout(vm);
    watch(vm, v, &old, 0, old.len(), n)
}
/// Typing: replace what is selected, or `gone` characters before the cursor, with `s`.
pub fn type_text(vm: &mut Vm, v: Ref, s: &str, back: usize, ahead: usize) -> Result<(), Stop> {
    let filters = view(vm, v).and_then(|w| w.tags.iter().find(|t| t.0 == -7)).map_or(0, |t| t.1);
    let Some(t) = text(vm, v) else { return Ok(()) };
    let (mut a, mut b) = (t.cursor.min(t.anchor), t.cursor.max(t.anchor));
    if a == b { a = a.saturating_sub(back); b = (b + ahead).min(t.s.len()) }
    let class = t.input & 15;
    let (signed, dec, var) = (t.input & 0x1000 != 0, t.input & 0x2000 != 0, t.input & 0xff0);
    let single = t.single;
    let mut add: Vec<char> = s.chars().filter(|c| match class { 2 if var == 0 || var == 0x10 => c.is_ascii_digit() || (signed && *c == '-') || (dec && *c == '.'), 3 => c.is_ascii_digit() || "+*#() -.,/N;".contains(*c), 4 => c.is_ascii_digit() || " :/-.apm".contains(*c), _ => (*c != '\n' || !single) && (*c >= ' ' || *c == '\n') }).collect();
    if class == 2 && add.contains(&'.') && t.s.iter().enumerate().any(|(i, c)| *c == '.' && !(a..b).contains(&i)) { return Ok(()) }
    if class == 1 && !t.password { let cap = t.input & 0x7000; let start = match a { 0 => true, _ => match cap { 0x2000 => t.s[a - 1].is_whitespace(), 0x4000 => a > 1 && t.s[a - 1] == ' ' && matches!(t.s[a - 2], '.' | '!' | '?') || t.s[a - 1] == '\n', _ => false } }; if (cap == 0x1000 || (cap != 0 && start)) && add.len() == 1 { add = add[0].to_uppercase().collect() } }
    if t.max_len > 0 { let room = (t.max_len + (b - a)).saturating_sub(t.s.len()); add.truncate(room) }
    if filters != 0 && !add.is_empty() {
        let dest = get_text(vm, v);
        for f in vm.items(filters)? { if vm.class_of(f) != 0 && vm.overrides(f, "filter(Ljava/lang/CharSequence;IILandroid/text/Spanned;II)Ljava/lang/CharSequence;").is_some() { let q: String = add.iter().collect(); let src = vm.str(&q); let n = q.encode_utf16().count() as u64; let o = r(vm.call(f, "filter(Ljava/lang/CharSequence;IILandroid/text/Spanned;II)Ljava/lang/CharSequence;", &[src as u64, 0, n, dest as u64, a as u64, b as u64])?); if o != 0 { add = seq(vm, o)?.chars().collect() } } else if base_is(vm, f, "InputFilter$AllCaps") { add = add.iter().flat_map(|c| c.to_uppercase()).collect() } }
    }
    if a == b && add.is_empty() { return Ok(()) }
    let Some(t) = text(vm, v) else { return Ok(()) };
    let old = t.s.clone();
    let mut n = (*old).clone();
    let came = add.len();
    n.splice(a..b, add);
    (t.s, t.spans, t.obj, t.cursor, t.anchor) = (Rc::new(n), Rc::new(vec![]), 0, a + came, a + came);
    t.changed();
    relayout(vm);
    watch(vm, v, &old, a, b - a, came)
}
/// Copy or cut what is selected.
pub fn selected(vm: &mut Vm, v: Ref) -> String { text(vm, v).filter(|t| !t.password).map_or(String::new(), |t| t.s[t.cursor.min(t.anchor)..t.cursor.max(t.anchor)].iter().collect()) }

// ---- the tree ------------------------------------------------------------------------------

/// The layout parameters class for children of a view.
pub fn lp_class(vm: &mut Vm, p: Ref) -> &'static str {
    if base_is(vm, p, "RecyclerView") { return "androidx/recyclerview/widget/RecyclerView$LayoutParams" }
    if base_is(vm, p, "TableRow") { return "android/widget/TableRow$LayoutParams" }
    if base_is(vm, p, "Toolbar") { return "androidx/appcompat/widget/Toolbar$LayoutParams" }
    if base_is(vm, p, "AppBarLayout") { return "com/google/android/material/appbar/AppBarLayout$LayoutParams" }
    match vw(vm, p).kind { Kind::Linear { .. } => "android/widget/LinearLayout$LayoutParams", Kind::Frame | Kind::Scroll { .. } => "android/widget/FrameLayout$LayoutParams", Kind::Relative { .. } => "android/widget/RelativeLayout$LayoutParams", Kind::Constraint => "androidx/constraintlayout/widget/ConstraintLayout$LayoutParams", Kind::Grid { .. } => "android/widget/GridLayout$LayoutParams", Kind::Table { .. } => "android/widget/TableLayout$LayoutParams", Kind::Coordinator => "androidx/coordinatorlayout/widget/CoordinatorLayout$LayoutParams", Kind::Drawer { .. } => "androidx/drawerlayout/widget/DrawerLayout$LayoutParams", Kind::List(_) => "android/widget/AbsListView$LayoutParams", Kind::Pager { .. } => "androidx/viewpager/widget/ViewPager$LayoutParams", _ => "android/view/ViewGroup$MarginLayoutParams" }
}
pub fn new_lp(vm: &mut Vm, class: &'static str, w: i32, h: i32) -> Ref { let p = vm.new(class, Data::None); vm.set(p, "width", w as u32 as u64); vm.set(p, "height", h as u32 as u64); if class.ends_with("ConstraintLayout$LayoutParams") { super::constraint::defaults(vm, p) } p }
pub fn add_view(vm: &mut Vm, p: Ref, k: Ref, at: i32, mut lpr: Ref) -> Result<(), Stop> {
    if k == 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "Cannot add a null child view to a ViewGroup")) }
    if vw(vm, k).parent != 0 { return Err(vm.throw("java/lang/IllegalStateException", "The specified child already has a parent. You must call removeView() on the child's parent first.")) }
    if lpr == 0 { lpr = vw(vm, k).lp }
    if lpr == 0 && vm.overrides(p, "generateDefaultLayoutParams()Landroid/view/ViewGroup$LayoutParams;").is_some() { lpr = r(vm.call(p, "generateDefaultLayoutParams()Landroid/view/ViewGroup$LayoutParams;", &[])?) }
    let class = lp_class(vm, p);
    if lpr == 0 { let fill = matches!(vw(vm, p).kind, Kind::Frame | Kind::Scroll { .. } | Kind::Coordinator); let down = matches!(vw(vm, p).kind, Kind::Linear { down: true, .. } | Kind::Table { .. }); lpr = new_lp(vm, class, if fill || down { -1 } else { -2 }, if fill { -1 } else { -2 }) }
    else if !vm.is(lpr, class) && vm.classes[vm.class_of(lpr) as usize].native.is_some() && vm.overrides(p, "checkLayoutParams(Landroid/view/ViewGroup$LayoutParams;)Z").is_none() {
        // Android makes parameters of the right class from what it was given.
        let n = new_lp(vm, class, geti(vm, lpr, "width"), geti(vm, lpr, "height"));
        for f in ["leftMargin", "topMargin", "rightMargin", "bottomMargin", "gravity", "weight"] { let v = vm.get(lpr, f); if v != 0 { vm.set(n, f, v) } }
        lpr = n;
    }
    let n = vw(vm, p).kids.len();
    let i = if at < 0 { n } else { (at as usize).min(n) };
    let attached = vw(vm, p).attached;
    vw(vm, p).kids.insert(i, k);
    let v = vw(vm, k);
    (v.parent, v.lp) = (p, lpr);
    relayout(vm);
    if attached { attach(vm, k, true)? }
    if vm.overrides(p, "onViewAdded(Landroid/view/View;)V").is_some() { vm.call(p, "onViewAdded(Landroid/view/View;)V", &[k as u64])?; }
    let l = listener(vm, p, "hierarchy");
    if l != 0 { vm.call(l, "onChildViewAdded(Landroid/view/View;Landroid/view/View;)V", &[p as u64, k as u64])?; }
    Ok(())
}
pub fn remove_view(vm: &mut Vm, k: Ref) -> Result<(), Stop> {
    let p = vw(vm, k).parent;
    if p == 0 { return Ok(()) }
    if vw(vm, k).attached { attach(vm, k, false)? }
    if vm.ui.focus != 0 && (vm.ui.focus == k || inside(vm, vm.ui.focus, k)) { set_focus(vm, 0)?; }
    let v = vw(vm, p);
    v.kids.retain(|x| *x != k);
    if v.target == k { v.target = 0 }
    vw(vm, k).parent = 0;
    relayout(vm);
    if vm.overrides(p, "onViewRemoved(Landroid/view/View;)V").is_some() { vm.call(p, "onViewRemoved(Landroid/view/View;)V", &[k as u64])?; }
    Ok(())
}
pub fn inside(vm: &Vm, mut k: Ref, p: Ref) -> bool { while k != 0 { if k == p { return true } k = view(vm, k).map_or(0, |v| v.parent) } false }
/// Tell a tree that it is now on the screen, or no longer.
pub fn attach(vm: &mut Vm, k: Ref, yes: bool) -> Result<(), Stop> {
    let v = vw(vm, k);
    if v.attached == yes { return Ok(()) }
    v.attached = yes;
    let ls: Vec<Ref> = v.on.iter().filter(|x| x.0 == "attach").map(|x| x.1).collect();
    let n = if yes { "onAttachedToWindow()V" } else { "onDetachedFromWindow()V" };
    if !yes { let post: Vec<Ref> = vec![]; let _ = post; if matches!(vw(vm, k).kind, Kind::Surface(Some(_))) { super::app::surface_gone(vm, k)? } }
    if vm.overrides(k, n).is_some() { vm.call(k, n, &[])?; }
    for l in ls { vm.call(l, if yes { "onViewAttachedToWindow(Landroid/view/View;)V" } else { "onViewDetachedFromWindow(Landroid/view/View;)V" }, &[k as u64])?; }
    for c in vw(vm, k).kids.clone() { attach(vm, c, yes)? }
    Ok(())
}
pub fn set_focus(vm: &mut Vm, v: Ref) -> Result<bool, Stop> {
    let old = vm.ui.focus;
    if old == v { return Ok(true) }
    vm.ui.focus = v;
    dirty(vm);
    for (x, yes) in [(old, false), (v, true)] {
        if x == 0 || !is_view(vm, x) { continue }
        vw(vm, x).focused = yes;
        if vm.overrides(x, "onFocusChanged(ZILandroid/graphics/Rect;)V").is_some() { vm.call(x, "onFocusChanged(ZILandroid/graphics/Rect;)V", &[yes as u64, 130, 0])?; }
        let l = listener(vm, x, "focus");
        if l != 0 { vm.call(l, "onFocusChange(Landroid/view/View;Z)V", &[x as u64, yes as u64])?; }
    }
    if v != 0 { super::touch::reveal(vm, v) }
    Ok(true)
}

// ---- pressing ------------------------------------------------------------------------------

pub fn click(vm: &mut Vm, v: Ref) -> Result<bool, Stop> { if vm.overrides(v, "performClick()Z").is_some() { Ok(vm.call(v, "performClick()Z", &[])? != 0) } else { perform_click(vm, v) } }
pub fn perform_click(vm: &mut Vm, v: Ref) -> Result<bool, Stop> {
    if base_is(vm, v, "Chip") && material::chip_cross(vm, v)? { return Ok(true) }
    let check = match &vw(vm, v).kind { Kind::Text(t) => t.check, _ => 0 };
    if check > 0 { let on = vw(vm, v).checked; if check != 2 || !on { set_checked(vm, v, !on)? } }
    let l = listener(vm, v, "click");
    if l != 0 { vm.call(l, "onClick(Landroid/view/View;)V", &[v as u64])?; return Ok(true) }
    let n = listener(vm, v, "clickname");
    if n != 0 {
        // android:onClick="name" calls the activity.
        let name = vm.s(n);
        let mut c = vw(vm, v).ctx;
        while c != 0 { let s = format!("{name}(Landroid/view/View;)V"); if vm.overrides(c, &s).is_some() { vm.call(c, &s, &[v as u64])?; return Ok(true) } c = r(vm.get(c, "base")) }
        return Err(vm.throw("java/lang/IllegalStateException", &format!("Could not find method {name}(View) in a parent or ancestor Context")));
    }
    if matches!(vw(vm, v).kind, Kind::Spinner { .. }) { super::list::open_spinner(vm, v)?; return Ok(true) }
    Ok(check > 0)
}
pub fn set_checked(vm: &mut Vm, v: Ref, on_: bool) -> Result<(), Stop> {
    let w = vw(vm, v);
    if w.checked == on_ { return Ok(()) }
    w.checked = on_;
    if let Kind::Text(t) = &mut w.kind { if t.check == 4 { if let Some(s) = if on_ { &t.on_text } else { &t.off_text } { t.s = Rc::new(s.chars().collect()); t.obj = 0; t.changed() } } }
    dirty(vm);
    let l = listener(vm, v, "check");
    if l != 0 { vm.call(l, "onCheckedChanged(Landroid/widget/CompoundButton;Z)V", &[v as u64, on_ as u64])?; }
    let p = vw(vm, v).parent;
    if check5(vm, v) { material::chip_icons(vm, v) }
    let l = listener(vm, v, "picked");
    if l != 0 { vm.call(l, "onCheckedChanged(Lcom/google/android/material/button/MaterialButton;Z)V", &[v as u64, on_ as u64])?; }
    if p != 0 && !material::group_changed(vm, p, v, on_)? && base_is(vm, p, "RadioGroup") { group_changed(vm, p, v, on_)? }
    Ok(())
}
/// Whether a view is a chip that can be chosen.
fn check5(vm: &mut Vm, v: Ref) -> bool { base_is(vm, v, "Chip") && text(vm, v).is_some_and(|t| t.check == 5) }
fn group_changed(vm: &mut Vm, g: Ref, v: Ref, on_: bool) -> Result<(), Stop> {
    if !on_ { return Ok(()) }
    for k in vw(vm, g).kids.clone() { if k != v && vw(vm, k).checked { set_checked(vm, k, false)? } }
    let id = vw(vm, v).id;
    let l = listener(vm, g, "group");
    if l != 0 { vm.call(l, "onCheckedChanged(Landroid/widget/RadioGroup;I)V", &[g as u64, id as u32 as u64])?; }
    Ok(())
}
pub fn set_progress(vm: &mut Vm, v: Ref, n: i32, user: bool) -> Result<(), Stop> {
    let Kind::Bar(b) = &mut vw(vm, v).kind else { return Ok(()) };
    let n = n.clamp(b.min, b.max);
    if b.val == n { return Ok(()) }
    b.val = n;
    let (stars, step, seek) = (b.stars, b.step, b.seek);
    dirty(vm);
    let l = listener(vm, v, "seek");
    if l != 0 { if stars > 0 { vm.call(l, "onRatingChanged(Landroid/widget/RatingBar;FZ)V", &[v as u64, (n as f32 * step).to_bits() as u64, user as u64])?; } else if seek { vm.call(l, "onProgressChanged(Landroid/widget/SeekBar;IZ)V", &[v as u64, n as u32 as u64, user as u64])?; } }
    Ok(())
}
/// A colour, or ColorStateList, given by the app.
pub fn color_list(vm: &Vm, x: Ref) -> Option<dr::States> { match vm.d(x) { Data::Any(a) if x != 0 => a.downcast_ref::<dr::States>().cloned(), _ => None } }
pub fn new_color_list(vm: &mut Vm, s: dr::States) -> Ref { vm.new("android/content/res/ColorStateList", Data::Any(Box::new(s))) }
pub fn set_bg(vm: &mut Vm, v: Ref, d: Ref) { vw(vm, v).bg = d; if d != 0 { if let Some(p) = dr::padding(vm, d) { vw(vm, v).pad = p } } relayout(vm) }
pub fn res_drawable(vm: &mut Vm, id: u64) -> Ref { if id as u32 == 0 { 0 } else { vm.drawable(Raw { ty: REF, data: id as u32 }) } }
pub fn set_color(vm: &mut Vm, v: Ref, c: u32) { let d = vw(vm, v).bg; if d != 0 && matches!(dr::dw(vm, d).kind, dr::Kind::Color(_)) { dr::dw(vm, d).kind = dr::Kind::Color(c); return dirty(vm) } let card = base_is(vm, v, "CardView"); if card && d != 0 { if let dr::Kind::Shape(s) = &mut dr::dw(vm, d).kind { s.color = Some(dr::plain(c)) } return dirty(vm) } let d = dr::make(vm, dr::Kind::Color(c)); let p = vw(vm, v).pad; vw(vm, v).bg = d; vw(vm, v).pad = p; dirty(vm) }
/// The TextPaint of a text view. The app may change how it strokes and shades; colour and size follow the view.
pub fn view_paint(vm: &mut Vm, v: Ref) -> Ref {
    let s = vw(vm, v).states();
    let q = text(vm, v).map(|t| Paint { color: dr::pick(&t.color, &s), ..t.paint() }).unwrap_or_default();
    if let Some(p) = vw(vm, v).tags.iter().find(|t| t.0 == -90).map(|t| t.1) { let k = graphics::pt(vm, p as u64); (k.color, k.size, k.face, k.spacing) = (q.color, q.size, q.face, q.spacing); return p }
    let p = vm.new("android/text/TextPaint", Data::Paint(Box::new(q)));
    vw(vm, v).tags.push((-90, p));
    p
}
/// A text argument: a CharSequence, or the number of a string.
pub fn text_arg(vm: &mut Vm, x: u64, m: &Method, i: usize) -> Ref { if m.p(i) == "I" { let s = vm.ui.res_text(x as u32).unwrap_or_default(); vm.str(&s) } else { r(x) } }
fn face_of(vm: &Vm, t: Ref) -> Face { if t == 0 { Face::default() } else { let k = vm.get(t, "k") as u8; Face { bold: k & 1 != 0, mono: k & 2 != 0, italic: k & 4 != 0 } } }
pub fn new_text(vm: &mut Vm, ctx: Ref, s: &str) -> Ref { let v = vm.new("android/widget/TextView", Data::None); vw(vm, v).ctx = ctx; let s = vm.str(s); let _ = set_text(vm, v, s, false); v }

type M = (&'static str, Native);

const VIEW: &[M] = &[
    ("<init>", |vm, a, m| { let v = r(a[0]); vw(vm, v).ctx = r(a.get(1).copied().unwrap_or(0)); if m.p(1) == "Landroid/util/AttributeSet;" && a[2] != 0 { inflate::apply(vm, v, r(a[2]))? } NOTHING }),
    ("getContext", |vm, a, _| o(vw(vm, r(a[0])).ctx)), ("getId", |vm, a, _| i(vw(vm, r(a[0])).id)), ("setId", |vm, a, _| { vw(vm, r(a[0])).id = a[1] as i32; NOTHING }),
    ("getResources", |vm, _, _| o(content::resources(vm))),
    ("getParent", |vm, a, _| o(vw(vm, r(a[0])).parent)), ("getRootView", |vm, a, _| o(root(vm, r(a[0])))),
    ("findViewById", |vm, a, _| { let id = a[1] as i32; if id == -1 || id == 0 { return NOTHING } o(find(vm, r(a[0]), id)) }),
    ("requireViewById", |vm, a, _| { let f = find(vm, r(a[0]), a[1] as i32); if f == 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "ID does not reference a View inside this View")) } o(f) }),
    ("findViewWithTag", |vm, a, _| { fn go(vm: &mut Vm, v: Ref, t: Ref) -> R { let g = vw(vm, v).tag; if g != 0 && vm.equals(g, t)? { return o(v) } for k in vw(vm, v).kids.clone() { let f = go(vm, k, t)?; if f != 0 { return Ok(f) } } NOTHING } go(vm, r(a[0]), r(a[1])) }),
    ("setTag", |vm, a, m| { let v = vw(vm, r(a[0])); if m.argc() == 2 { v.tags.retain(|t| t.0 != a[1] as i32); v.tags.push((a[1] as i32, r(a[2]))) } else { v.tag = r(a[1]) } NOTHING }),
    ("getTag", |vm, a, m| { let v = vw(vm, r(a[0])); o(if m.argc() == 1 { v.tags.iter().find(|t| t.0 == a[1] as i32).map_or(0, |t| t.1) } else { v.tag }) }),
    ("setVisibility", |vm, a, _| { let v = vw(vm, r(a[0])); let n = a[1] as u8; if v.vis != n { let gone = v.vis == 8 || n == 8; v.vis = n; if gone { relayout(vm) } else { dirty(vm) } if vm.ui.focus != 0 && n != 0 && inside(vm, vm.ui.focus, r(a[0])) { set_focus(vm, 0)?; } if vm.overrides(r(a[0]), "onVisibilityChanged(Landroid/view/View;I)V").is_some() { vm.call(r(a[0]), "onVisibilityChanged(Landroid/view/View;I)V", &[a[0], n as u64])?; } } NOTHING }),
    ("getVisibility", |vm, a, _| i(vw(vm, r(a[0])).vis as i32)), ("isShown", |vm, a, _| { let mut k = r(a[0]); while k != 0 { if vw(vm, k).vis != 0 { return z(false) } k = vw(vm, k).parent } z(true) }),
    ("getWindowVisibility", |vm, a, _| i(if vw(vm, r(a[0])).attached { 0 } else { 8 })),
    ("setEnabled", |vm, a, _| { vw(vm, r(a[0])).enabled = a[1] != 0; dirty(vm); NOTHING }), ("isEnabled", |vm, a, _| z(vw(vm, r(a[0])).enabled)),
    ("setClickable", |vm, a, _| { vw(vm, r(a[0])).click = a[1] != 0; NOTHING }), ("isClickable", |vm, a, _| z(vw(vm, r(a[0])).click)), ("setLongClickable", |vm, a, _| { vw(vm, r(a[0])).long = a[1] != 0; NOTHING }), ("isLongClickable", |vm, a, _| z(vw(vm, r(a[0])).long)),
    ("setFocusable", |vm, a, _| { vw(vm, r(a[0])).focus = a[1] != 0; NOTHING }), ("setFocusableInTouchMode", |vm, a, _| { if a[1] != 0 { vw(vm, r(a[0])).focus = true } NOTHING }), ("isFocusable", |vm, a, _| z(vw(vm, r(a[0])).focus)), ("isFocused", |vm, a, _| z(vm.ui.focus == r(a[0]))),
    ("hasFocus", |vm, a, _| z(vm.ui.focus != 0 && inside(vm, vm.ui.focus, r(a[0])))), ("requestFocus", |vm, a, _| { let v = r(a[0]); let t = if vw(vm, v).focus { v } else { touch::first_focus(vm, v) }; if t == 0 { return z(false) } z(set_focus(vm, t)?) }), ("requestFocusFromTouch", |vm, a, _| z(set_focus(vm, r(a[0]))?)), ("clearFocus", |vm, a, _| { if vm.ui.focus != 0 && inside(vm, vm.ui.focus, r(a[0])) { set_focus(vm, 0)?; } NOTHING }), ("findFocus", |vm, a, _| o(if inside(vm, vm.ui.focus, r(a[0])) { vm.ui.focus } else { 0 })),
    ("setSelected", |vm, a, _| { fn go(vm: &mut Vm, v: Ref, on: bool) { vw(vm, v).selected = on; for k in vw(vm, v).kids.clone() { go(vm, k, on) } } go(vm, r(a[0]), a[1] != 0); dirty(vm); NOTHING }), ("isSelected", |vm, a, _| z(vw(vm, r(a[0])).selected)), ("setActivated", |vm, a, _| { vw(vm, r(a[0])).activated = a[1] != 0; dirty(vm); NOTHING }), ("isActivated", |vm, a, _| z(vw(vm, r(a[0])).activated)), ("setPressed", |vm, a, _| { vw(vm, r(a[0])).pressed = a[1] != 0; dirty(vm); NOTHING }), ("isPressed", |vm, a, _| z(vw(vm, r(a[0])).pressed)),
    ("setOnClickListener", |vm, a, _| { on(vm, r(a[0]), "click", r(a[1])); vw(vm, r(a[0])).click = true; NOTHING }), ("hasOnClickListeners", |vm, a, _| z(listener(vm, r(a[0]), "click") != 0)), ("setOnLongClickListener", |vm, a, _| { on(vm, r(a[0]), "long", r(a[1])); vw(vm, r(a[0])).long = true; NOTHING }), ("setOnTouchListener", |vm, a, _| { on(vm, r(a[0]), "touch", r(a[1])); NOTHING }), ("setOnKeyListener", |vm, a, _| { on(vm, r(a[0]), "key", r(a[1])); NOTHING }), ("setOnFocusChangeListener", |vm, a, _| { on(vm, r(a[0]), "focus", r(a[1])); NOTHING }), ("getOnFocusChangeListener", |vm, a, _| o(listener(vm, r(a[0]), "focus"))),
    ("addOnLayoutChangeListener", |vm, a, _| { on(vm, r(a[0]), "layoutchange", r(a[1])); NOTHING }), ("removeOnLayoutChangeListener", |vm, a, _| { on(vm, r(a[0]), "layoutchange", 0); NOTHING }), ("addOnAttachStateChangeListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("attach", r(a[1]))); NOTHING }), ("removeOnAttachStateChangeListener", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.1 != r(a[1])); NOTHING }), ("setOnScrollChangeListener", |vm, a, _| { on(vm, r(a[0]), "scrollchange", r(a[1])); NOTHING }),
    ("performClick", |vm, a, _| z(perform_click(vm, r(a[0]))?)), ("callOnClick", |vm, a, _| z(perform_click(vm, r(a[0]))?)), ("performLongClick", |vm, a, _| z(touch::long_click(vm, r(a[0]))?)), ("performHapticFeedback", |_, _, _| z(true)), ("playSoundEffect", |_, _, _| NOTHING),
    ("onTouchEvent", |vm, a, _| z(touch::on_touch(vm, r(a[0]), r(a[1]))?)), ("dispatchTouchEvent", |vm, a, _| z(touch::dispatch(vm, r(a[0]), r(a[1]), true)?)), ("onInterceptTouchEvent", |vm, a, _| z(touch::intercept(vm, r(a[0]), r(a[1])))), ("requestDisallowInterceptTouchEvent", |vm, a, _| { vm.ui.touch.no_intercept = a[1] != 0; NOTHING }), ("onKeyDown", |vm, a, _| z(touch::key_default(vm, r(a[0]), a[1] as i32, true)?)), ("onKeyUp", |vm, a, _| z(touch::key_default(vm, r(a[0]), a[1] as i32, false)?)), ("dispatchKeyEvent", |vm, a, _| z(touch::view_key(vm, r(a[0]), r(a[1]))?)), ("onGenericMotionEvent", |_, _, _| z(false)), ("onHoverEvent", |_, _, _| z(false)), ("onCheckIsTextEditor", |_, _, _| z(false)),
    ("getWidth", |vm, a, _| i(vw(vm, r(a[0])).w())), ("getHeight", |vm, a, _| i(vw(vm, r(a[0])).h())), ("getMeasuredWidth", |vm, a, _| i(vw(vm, r(a[0])).mw)), ("getMeasuredHeight", |vm, a, _| i(vw(vm, r(a[0])).mh)), ("getMeasuredWidthAndState", |vm, a, _| i(vw(vm, r(a[0])).mw)), ("getMeasuredHeightAndState", |vm, a, _| i(vw(vm, r(a[0])).mh)), ("getMeasuredState", |_, _, _| i(0)),
    ("getLeft", |vm, a, _| i(vw(vm, r(a[0])).l)), ("getTop", |vm, a, _| i(vw(vm, r(a[0])).t)), ("getRight", |vm, a, _| i(vw(vm, r(a[0])).r)), ("getBottom", |vm, a, _| i(vw(vm, r(a[0])).b)),
    ("setLeft", |vm, a, _| { vw(vm, r(a[0])).l = a[1] as i32; dirty(vm); NOTHING }), ("setTop", |vm, a, _| { vw(vm, r(a[0])).t = a[1] as i32; dirty(vm); NOTHING }), ("setRight", |vm, a, _| { vw(vm, r(a[0])).r = a[1] as i32; dirty(vm); NOTHING }), ("setBottom", |vm, a, _| { vw(vm, r(a[0])).b = a[1] as i32; dirty(vm); NOTHING }),
    ("getX", |vm, a, _| { let v = vw(vm, r(a[0])); fl(v.l as f32 + v.tx) }), ("getY", |vm, a, _| { let v = vw(vm, r(a[0])); fl(v.t as f32 + v.ty) }), ("setX", |vm, a, _| { let v = vw(vm, r(a[0])); v.tx = gf(a[1]) - v.l as f32; dirty(vm); NOTHING }), ("setY", |vm, a, _| { let v = vw(vm, r(a[0])); v.ty = gf(a[1]) - v.t as f32; dirty(vm); NOTHING }), ("getZ", |vm, a, _| { let v = vw(vm, r(a[0])); fl(v.elev + v.tz) }), ("setZ", |vm, a, _| { let v = vw(vm, r(a[0])); v.tz = gf(a[1]) - v.elev; dirty(vm); NOTHING }),
    ("setTranslationX", |vm, a, _| { vw(vm, r(a[0])).tx = gf(a[1]); dirty(vm); NOTHING }), ("setTranslationY", |vm, a, _| { vw(vm, r(a[0])).ty = gf(a[1]); dirty(vm); NOTHING }), ("setTranslationZ", |vm, a, _| { vw(vm, r(a[0])).tz = gf(a[1]); dirty(vm); NOTHING }), ("setScaleX", |vm, a, _| { vw(vm, r(a[0])).sx = gf(a[1]); dirty(vm); NOTHING }), ("setScaleY", |vm, a, _| { vw(vm, r(a[0])).sy = gf(a[1]); dirty(vm); NOTHING }), ("setRotation", |vm, a, _| { vw(vm, r(a[0])).rot = gf(a[1]); dirty(vm); NOTHING }), ("setRotationX", |vm, a, _| { vw(vm, r(a[0])).rot_x = gf(a[1]); dirty(vm); NOTHING }), ("setRotationY", |vm, a, _| { vw(vm, r(a[0])).rot_y = gf(a[1]); dirty(vm); NOTHING }), ("setAlpha", |vm, a, m| { if m.p(0) == "F" { vw(vm, r(a[0])).alpha = gf(a[1]) } else if let Kind::Image(x) = &mut vw(vm, r(a[0])).kind { x.alpha = a[1] as u32 & 255 } dirty(vm); NOTHING }),
    ("getTranslationX", |vm, a, _| fl(vw(vm, r(a[0])).tx)), ("getTranslationY", |vm, a, _| fl(vw(vm, r(a[0])).ty)), ("getTranslationZ", |vm, a, _| fl(vw(vm, r(a[0])).tz)), ("getScaleX", |vm, a, _| fl(vw(vm, r(a[0])).sx)), ("getScaleY", |vm, a, _| fl(vw(vm, r(a[0])).sy)), ("getRotation", |vm, a, _| fl(vw(vm, r(a[0])).rot)), ("getRotationX", |vm, a, _| fl(vw(vm, r(a[0])).rot_x)), ("getRotationY", |vm, a, _| fl(vw(vm, r(a[0])).rot_y)), ("getAlpha", |vm, a, _| fl(vw(vm, r(a[0])).alpha)),
    ("setPivotX", |vm, a, _| { let v = vw(vm, r(a[0])); let y = v.pivot.map_or(v.h() as f32 / 2.0, |p| p.1); v.pivot = Some((gf(a[1]), y)); dirty(vm); NOTHING }), ("setPivotY", |vm, a, _| { let v = vw(vm, r(a[0])); let x = v.pivot.map_or(v.w() as f32 / 2.0, |p| p.0); v.pivot = Some((x, gf(a[1]))); dirty(vm); NOTHING }), ("getPivotX", |vm, a, _| { let v = vw(vm, r(a[0])); fl(v.pivot.map_or(v.w() as f32 / 2.0, |p| p.0)) }), ("getPivotY", |vm, a, _| { let v = vw(vm, r(a[0])); fl(v.pivot.map_or(v.h() as f32 / 2.0, |p| p.1)) }),
    ("setElevation", |vm, a, _| { vw(vm, r(a[0])).elev = gf(a[1]); dirty(vm); NOTHING }), ("getElevation", |vm, a, _| fl(vw(vm, r(a[0])).elev)), ("setClipToOutline", |vm, a, _| { vw(vm, r(a[0])).outline = a[1] != 0; dirty(vm); NOTHING }), ("offsetLeftAndRight", |vm, a, _| { let v = vw(vm, r(a[0])); v.l += a[1] as i32; v.r += a[1] as i32; dirty(vm); NOTHING }), ("offsetTopAndBottom", |vm, a, _| { let v = vw(vm, r(a[0])); v.t += a[1] as i32; v.b += a[1] as i32; dirty(vm); NOTHING }),
    ("setPadding", |vm, a, _| { vw(vm, r(a[0])).pad = (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32); relayout(vm); NOTHING }), ("setPaddingRelative", |vm, a, _| { vw(vm, r(a[0])).pad = (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32); relayout(vm); NOTHING }),
    ("getPaddingLeft", |vm, a, _| i(vw(vm, r(a[0])).pad.0)), ("getPaddingTop", |vm, a, _| i(vw(vm, r(a[0])).pad.1)), ("getPaddingRight", |vm, a, _| i(vw(vm, r(a[0])).pad.2)), ("getPaddingBottom", |vm, a, _| i(vw(vm, r(a[0])).pad.3)), ("getPaddingStart", |vm, a, _| i(vw(vm, r(a[0])).pad.0)), ("getPaddingEnd", |vm, a, _| i(vw(vm, r(a[0])).pad.2)),
    ("setMinimumWidth", |vm, a, _| { vw(vm, r(a[0])).min_w = a[1] as i32; relayout(vm); NOTHING }), ("setMinimumHeight", |vm, a, _| { vw(vm, r(a[0])).min_h = a[1] as i32; relayout(vm); NOTHING }), ("getMinimumWidth", |vm, a, _| i(vw(vm, r(a[0])).min_w)), ("getMinimumHeight", |vm, a, _| i(vw(vm, r(a[0])).min_h)), ("getSuggestedMinimumWidth", |vm, a, _| i(vw(vm, r(a[0])).min_w)), ("getSuggestedMinimumHeight", |vm, a, _| i(vw(vm, r(a[0])).min_h)),
    ("setBackgroundColor", |vm, a, _| { set_color(vm, r(a[0]), a[1] as u32); NOTHING }), ("setBackground", |vm, a, _| { set_bg(vm, r(a[0]), r(a[1])); NOTHING }), ("setBackgroundDrawable", |vm, a, _| { set_bg(vm, r(a[0]), r(a[1])); NOTHING }), ("setBackgroundResource", |vm, a, _| { let d = res_drawable(vm, a[1]); set_bg(vm, r(a[0]), d); NOTHING }), ("getBackground", |vm, a, _| o(vw(vm, r(a[0])).bg)), ("setBackgroundTintList", |vm, a, _| { let c = color_list(vm, r(a[1])); vw(vm, r(a[0])).bg_tint = c; dirty(vm); NOTHING }), ("setForeground", |vm, a, _| { vw(vm, r(a[0])).fg = r(a[1]); dirty(vm); NOTHING }), ("getForeground", |vm, a, _| o(vw(vm, r(a[0])).fg)),
    ("setLayoutParams", |vm, a, _| { if a[1] == 0 { return Err(vm.npe("Layout parameters cannot be null")) } vw(vm, r(a[0])).lp = r(a[1]); relayout(vm); NOTHING }), ("getLayoutParams", |vm, a, _| o(vw(vm, r(a[0])).lp)),
    ("invalidate", |vm, _, _| { dirty(vm); NOTHING }), ("postInvalidate", |vm, _, _| { dirty(vm); NOTHING }), ("postInvalidateOnAnimation", |vm, _, _| { dirty(vm); NOTHING }), ("postInvalidateDelayed", |vm, _, _| { dirty(vm); NOTHING }), ("invalidateDrawable", |vm, _, _| { dirty(vm); NOTHING }), ("requestLayout", |vm, _, _| { relayout(vm); NOTHING }), ("forceLayout", |vm, _, _| { relayout(vm); NOTHING }), ("invalidateOutline", |vm, _, _| { dirty(vm); NOTHING }),
    ("measure", |vm, a, _| { measure(vm, r(a[0]), a[1] as i32, a[2] as i32)?; NOTHING }), ("layout", |vm, a, _| { layout(vm, r(a[0]), a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32)?; NOTHING }), ("onMeasure", |vm, a, _| { on_measure(vm, r(a[0]), a[1] as i32, a[2] as i32)?; NOTHING }), ("onLayout", |vm, a, _| { on_layout(vm, r(a[0]))?; NOTHING }), ("setMeasuredDimension", |vm, a, _| { let v = vw(vm, r(a[0])); v.mw = a[1] as i32; v.mh = a[2] as i32; NOTHING }), ("onSizeChanged", |_, _, _| NOTHING), ("onFinishInflate", |_, _, _| NOTHING), ("onAttachedToWindow", |_, _, _| NOTHING), ("onDetachedFromWindow", |_, _, _| NOTHING), ("onWindowFocusChanged", |_, _, _| NOTHING), ("onVisibilityChanged", |_, _, _| NOTHING), ("onFocusChanged", |_, _, _| NOTHING),
    ("getDefaultSize", |_, a, _| i(if mode(a[1] as i32) == 0 { a[0] as i32 } else { size_of(a[1] as i32) })), ("resolveSize", |_, a, _| i(resolve(a[0] as i32, a[1] as i32))), ("resolveSizeAndState", |_, a, _| i(resolve(a[0] as i32, a[1] as i32))), ("combineMeasuredStates", |_, a, _| i((a[0] | a[1]) as i32)),
    ("draw", |vm, a, _| { draw(vm, r(a[0]), r(a[1]))?; NOTHING }), ("onDraw", |vm, a, _| { on_draw(vm, r(a[0]), r(a[1]))?; NOTHING }), ("dispatchDraw", |vm, a, _| { draw_kids(vm, r(a[0]), r(a[1]))?; NOTHING }), ("onDrawForeground", |_, _, _| NOTHING), ("setWillNotDraw", |vm, a, _| { vw(vm, r(a[0])).no_draw = a[1] != 0; NOTHING }), ("getDrawableState", |vm, a, _| { let s = vw(vm, r(a[0])).states(); let c = vm.class("[I"); o(vm.new_of(c, Data::Ints(s))) }), ("refreshDrawableState", |vm, _, _| { dirty(vm); NOTHING }), ("drawableStateChanged", |_, _, _| NOTHING), ("jumpDrawablesToCurrentState", |_, _, _| NOTHING),
    ("scrollTo", |vm, a, _| { touch::scroll_to(vm, r(a[0]), a[1] as i32, a[2] as i32)?; NOTHING }), ("smoothScrollTo", |vm, a, _| { touch::scroll_to(vm, r(a[0]), a[1] as i32, a[2] as i32)?; NOTHING }), ("scrollBy", |vm, a, _| { let v = vw(vm, r(a[0])); let (x, y) = (v.scx + a[1] as i32, v.scy + a[2] as i32); touch::scroll_to(vm, r(a[0]), x, y)?; NOTHING }), ("smoothScrollBy", |vm, a, _| { let v = vw(vm, r(a[0])); let (x, y) = (v.scx + a[1] as i32, v.scy + a[2] as i32); touch::scroll_to(vm, r(a[0]), x, y)?; NOTHING }), ("getScrollX", |vm, a, _| i(vw(vm, r(a[0])).scx)), ("getScrollY", |vm, a, _| i(vw(vm, r(a[0])).scy)), ("setScrollX", |vm, a, _| { vw(vm, r(a[0])).scx = a[1] as i32; dirty(vm); NOTHING }), ("setScrollY", |vm, a, _| { vw(vm, r(a[0])).scy = a[1] as i32; dirty(vm); NOTHING }), ("onScrollChanged", |_, _, _| NOTHING), ("canScrollVertically", |vm, a, _| { let v = r(a[0]); if matches!(vw(vm, v).kind, Kind::List(_)) { return z(list::can_scroll(vm, v, a[1] as i32)) } let m = scroll_range(vm, v).1; let y = vw(vm, v).scy; z(if (a[1] as i32) < 0 { y > 0 } else { y < m }) }),
    ("fullScroll", |vm, a, _| { let v = r(a[0]); let m = scroll_range(vm, v); let (x, y) = match a[1] as i32 { 33 => (0, 0), 130 => (0, 1 << 24), 17 => (0, 0), _ => (m.0, 0) }; if y == 1 << 24 { let h = vw(vm, v).kids.first().map_or(0, |k| *k); let hh = if h != 0 { vw(vm, h).h() } else { 0 }; vm.ui.touch.bottom = v; let _ = hh; relayout(vm) } else { touch::scroll_to(vm, v, x, y)? } z(true) }),
    ("post", |vm, a, _| { app::post(vm, 0, 0, r(a[1]), 0); z(true) }), ("postDelayed", |vm, a, _| { app::post(vm, 0, 0, r(a[1]), a[2] as i64); z(true) }), ("postOnAnimation", |vm, a, _| { app::post(vm, 0, 0, r(a[1]), 16); NOTHING }), ("postOnAnimationDelayed", |vm, a, _| { app::post(vm, 0, 0, r(a[1]), 16 + a[2] as i64); NOTHING }), ("removeCallbacks", |vm, a, _| { let x = r(a[1]); vm.ui.queue.retain(|m| m.run != x || m.run == 0); z(true) }), ("getHandler", |vm, _, _| o(app::main_handler(vm))),
    ("getViewTreeObserver", |vm, _, _| o(single(vm, "android/view/ViewTreeObserver"))), ("isAttachedToWindow", |vm, a, _| z(vw(vm, r(a[0])).attached)), ("isLaidOut", |vm, a, _| z(!vw(vm, r(a[0])).fresh)), ("isInLayout", |_, _, _| z(false)), ("isLayoutRequested", |vm, _, _| z(vm.ui.relayout)), ("isInEditMode", |_, _, _| z(false)), ("isInTouchMode", |vm, _, _| z(!vm.ui.keys)), ("isHardwareAccelerated", |_, _, _| z(false)), ("getLayoutDirection", |_, _, _| i(0)), ("getSystemUiVisibility", |_, _, _| i(0)), ("getOverScrollMode", |_, _, _| i(0)), ("getImportantForAccessibility", |_, _, _| i(0)),
    ("getLocationOnScreen", |vm, a, _| { let mut p = origin(vm, r(a[0])); let t = root(vm, r(a[0])); if let Some(w) = vm.ui.windows.iter().find(|w| w.root == t) { p = (p.0 + w.x, p.1 + w.y) } if let Data::Ints(v) = vm.dm(r(a[1])) { if v.len() > 1 { v[0] = p.0; v[1] = p.1 } } NOTHING }), ("getLocationInWindow", |vm, a, _| { let p = origin(vm, r(a[0])); if let Data::Ints(v) = vm.dm(r(a[1])) { if v.len() > 1 { v[0] = p.0; v[1] = p.1 } } NOTHING }),
    ("getGlobalVisibleRect", |vm, a, _| { let v = r(a[0]); let p = origin(vm, v); let (w, h) = (vw(vm, v).w(), vw(vm, v).h()); let s = (vm.ui.w, vm.ui.h); let b = (p.0.max(0), p.1.max(0), (p.0 + w).min(s.0), (p.1 + h).min(s.1)); set_rect(vm, r(a[1]), b); z(b.0 < b.2 && b.1 < b.3) }), ("getHitRect", |vm, a, _| { let v = vw(vm, r(a[0])); let b = (v.l, v.t, v.r, v.b); set_rect(vm, r(a[1]), b); NOTHING }), ("getDrawingRect", |vm, a, _| { let v = vw(vm, r(a[0])); let b = (v.scx, v.scy, v.scx + v.w(), v.scy + v.h()); set_rect(vm, r(a[1]), b); NOTHING }), ("getWindowVisibleDisplayFrame", |vm, a, _| { let b = (0, 0, vm.ui.w, vm.ui.h); set_rect(vm, r(a[1]), b); NOTHING }),
    ("setContentDescription", |vm, a, _| { vw(vm, r(a[0])).desc = r(a[1]); NOTHING }), ("getContentDescription", |vm, a, _| o(vw(vm, r(a[0])).desc)), ("getDisplay", |vm, _, _| o(single(vm, "android/view/Display"))),
    ("startAnimation", |vm, a, _| { anim::start_tween(vm, r(a[0]), r(a[1])); NOTHING }), ("setAnimation", |vm, a, _| { anim::start_tween(vm, r(a[0]), r(a[1])); NOTHING }), ("clearAnimation", |vm, a, _| { anim::stop_tween(vm, r(a[0])); NOTHING }), ("getAnimation", |vm, a, _| o(anim::tween(vm, r(a[0])))), ("animate", |vm, a, _| o(anim::property_animator(vm, r(a[0])))),
    ("generateViewId", |vm, _, _| { vm.ui.seq += 1; i(vm.ui.seq as i32 & 0xff_ffff) }), ("inflate", |vm, a, _| { let n = inflate::layout(vm, r(a[0]), a[1] as u32, r(a[2]), a[2] != 0)?; o(n) }), ("onSaveInstanceState", |_, _, _| NOTHING), ("onRestoreInstanceState", |_, _, _| NOTHING), ("showContextMenu", |_, _, _| z(false)), ("bringToFront", |vm, a, _| { let v = r(a[0]); let p = vw(vm, v).parent; if p != 0 { let k = &mut vw(vm, p).kids; k.retain(|x| *x != v); k.push(v); dirty(vm) } NOTHING }), ("getWindowToken", |vm, a, _| o(root(vm, r(a[0])))), ("getApplicationWindowToken", |vm, a, _| o(root(vm, r(a[0])))), ("focusSearch", |vm, a, m| { let d = a[m.argc()] as i32; let f = r(a[1]); let from = if m.argc() == 2 { f } else { r(a[0]) }; o(touch::next_focus(vm, from, d)) }),
    // These help assistive programs, or make drawing faster; there is nothing to do for them here.
    ("setTooltipText", |_, _, _| NOTHING), ("setTouchDelegate", |_, _, _| NOTHING), ("setLayerType", |_, _, _| NOTHING), ("setSystemUiVisibility", |_, _, _| NOTHING), ("setCameraDistance", |_, _, _| NOTHING), ("setHapticFeedbackEnabled", |_, _, _| NOTHING),
    ("saveAttributeDataForStyleable", |_, _, _| NOTHING), ("setImportantForAccessibility", |_, _, _| NOTHING), ("setLabelFor", |_, _, _| NOTHING), ("announceForAccessibility", |_, _, _| NOTHING), ("setSoundEffectsEnabled", |_, _, _| NOTHING), ("setFilterTouchesWhenObscured", |_, _, _| NOTHING),
    ("buildDrawingCache", |_, _, _| NOTHING), ("getDrawingCache", |vm, a, _| { let v = r(a[0]); let (w, h) = (vw(vm, v).w().max(1), vw(vm, v).h().max(1)); let b = graphics::new_bitmap(vm, w, h); let c = graphics::canvas_on(vm, b); draw(vm, v, c)?; o(b) }), ("getAutofillHints", |_, _, _| NOTHING), ("getFocusables", |vm, a, _| { let v = touch::focusables(vm, r(a[0])); o(vm.list_of(v)) }), ("getClipBounds", |_, _, _| NOTHING), ("getWindowId", |_, _, _| NOTHING), ("getMatrix", |vm, _, _| o(vm.new("android/graphics/Matrix", Data::Matrix(Default::default())))), ("setKeepScreenOn", |_, _, _| NOTHING), ("getStateListAnimator", |_, _, _| NOTHING), ("getOutlineProvider", |_, _, _| NOTHING), ("getRootWindowInsets", |vm, _, _| o(single(vm, "android/view/WindowInsets"))),
];
const GROUP: &[M] = &[
    ("addView", |vm, a, m| { let (at, p) = match m.info.params.len() { 1 => (-1, 0), 2 if m.p(1) == "I" => (a[2] as i32, 0), 2 => (-1, r(a[2])), 3 if m.p(1) == "I" && m.p(2) == "I" => { let c = lp_class(vm, r(a[0])); (-1, new_lp(vm, c, a[2] as i32, a[3] as i32)) } _ => (a[2] as i32, r(a[3])) }; host_add(vm, r(a[0]), r(a[1]), at, p)?; NOTHING }),
    ("addViewInLayout", |vm, a, _| { add_view(vm, r(a[0]), r(a[1]), a[2] as i32, r(a[3]))?; z(true) }), ("attachViewToParent", |vm, a, _| { add_view(vm, r(a[0]), r(a[1]), a[2] as i32, r(a[3]))?; NOTHING }),
    ("removeView", |vm, a, _| { if a[1] != 0 && vw(vm, r(a[1])).parent == r(a[0]) { remove_view(vm, r(a[1]))? } NOTHING }), ("removeViewInLayout", |vm, a, _| { if a[1] != 0 && vw(vm, r(a[1])).parent == r(a[0]) { remove_view(vm, r(a[1]))? } NOTHING }), ("removeViewAt", |vm, a, _| { if let Some(k) = vw(vm, r(a[0])).kids.get(a[1] as usize).copied() { remove_view(vm, k)? } NOTHING }), ("removeAllViews", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { remove_view(vm, k)? } NOTHING }), ("removeAllViewsInLayout", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { remove_view(vm, k)? } NOTHING }), ("removeViews", |vm, a, _| { let k = vw(vm, r(a[0])).kids.clone(); for x in k.into_iter().skip(a[1] as usize).take(a[2] as usize) { remove_view(vm, x)? } NOTHING }),
    ("getChildCount", |vm, a, _| i(vw(vm, r(a[0])).kids.len() as i32)), ("getChildAt", |vm, a, _| o(vw(vm, r(a[0])).kids.get(a[1] as i32 as usize).copied().unwrap_or(0))), ("indexOfChild", |vm, a, _| i(vw(vm, r(a[0])).kids.iter().position(|k| *k == r(a[1])).map_or(-1, |x| x as i32))),
    ("measureChild", |vm, a, _| { let v = vw(vm, r(a[0])).pad; let p = lp(vm, r(a[1])); measure(vm, r(a[1]), child_spec(a[2] as i32, v.0 + v.2, p.w), child_spec(a[3] as i32, v.1 + v.3, p.h))?; NOTHING }), ("measureChildren", |vm, a, _| { let v = vw(vm, r(a[0])).pad; for k in vw(vm, r(a[0])).kids.clone() { if vw(vm, k).vis != 8 { let p = lp(vm, k); measure(vm, k, child_spec(a[1] as i32, v.0 + v.2, p.w), child_spec(a[2] as i32, v.1 + v.3, p.h))? } } NOTHING }), ("measureChildWithMargins", |vm, a, _| { let v = vw(vm, r(a[0])).pad; measure_child(vm, r(a[1]), a[2] as i32, v.0 + v.2 + a[3] as i32, a[4] as i32, v.1 + v.3 + a[5] as i32)?; NOTHING }), ("getChildMeasureSpec", |_, a, _| i(child_spec(a[0] as i32, a[1] as i32, a[2] as i32))),
    ("drawChild", |vm, a, _| { draw_child(vm, r(a[2]), r(a[1]))?; z(false) }), ("setClipChildren", |vm, a, _| { let on = a[1] != 0; for k in vw(vm, r(a[0])).kids.clone() { vw(vm, k).clip = on } NOTHING }), ("setClipToPadding", |_, _, _| NOTHING), ("getClipToPadding", |_, _, _| z(true)),
    ("generateLayoutParams", |vm, a, m| { if m.p(0) == "Landroid/util/AttributeSet;" { let c = lp_class(vm, r(a[0])); let p = new_lp(vm, c, -2, -2); inflate::lp_attrs(vm, p, r(a[1])); o(p) } else { o(r(a[1])) } }), ("generateDefaultLayoutParams", |vm, a, _| { let c = lp_class(vm, r(a[0])); o(new_lp(vm, c, -2, -2)) }), ("checkLayoutParams", |_, a, _| z(a[1] != 0)), ("setDescendantFocusability", |_, _, _| NOTHING), ("getDescendantFocusability", |_, _, _| i(0x20000)), ("setOnHierarchyChangeListener", |vm, a, _| { on(vm, r(a[0]), "hierarchy", r(a[1])); NOTHING }), ("getFocusedChild", |vm, a, _| { let p = r(a[0]); let f = vm.ui.focus; for k in vw(vm, p).kids.clone() { if f != 0 && inside(vm, f, k) { return o(k) } } NOTHING }), ("shouldDelayChildPressedState", |_, _, _| z(true)), ("offsetDescendantRectToMyCoords", |vm, a, _| { let (p, q) = (origin(vm, r(a[0])), origin(vm, r(a[1]))); let b = get_rect(vm, r(a[2])); let (x, y) = (q.0 - p.0, q.1 - p.1); set_rect(vm, r(a[2]), (b.0 + x, b.1 + y, b.2 + x, b.3 + y)); NOTHING }), ("getLayoutTransition", |_, _, _| NOTHING), ("startViewTransition", |_, _, _| NOTHING), ("endViewTransition", |_, _, _| NOTHING), ("onViewAdded", |_, _, _| NOTHING), ("onViewRemoved", |_, _, _| NOTHING), ("onRequestFocusInDescendants", |_, _, _| z(false)),
];
/// Some containers do more with a new child than hold it.
fn host_add(vm: &mut Vm, p: Ref, k: Ref, at: i32, l: Ref) -> Result<(), Stop> { if material::adopt(vm, p, k, l)? { return Ok(()) } add_view(vm, p, k, at, l) }

macro_rules! tx { ($vm:ident, $a:ident, $t:ident, $b:block) => {{ if let Some($t) = text($vm, r($a[0])) { $b; $t.changed() } relayout($vm); NOTHING }} }
const TEXT: &[M] = &[
    ("setText", |vm, a, m| { let t = if m.p(0) == "[C" { let s = match vm.d(r(a[1])) { Data::Chars(c) => String::from_utf16_lossy(&c[(a[2] as usize).min(c.len())..((a[2] + a[3]) as usize).min(c.len())]), _ => String::new() }; vm.str(&s) } else { text_arg(vm, a[1], m, 0) }; set_text(vm, r(a[0]), t, true)?; NOTHING }), ("setTextKeepState", |vm, a, _| { set_text(vm, r(a[0]), r(a[1]), true)?; NOTHING }),
    ("getText", |vm, a, _| o(get_text(vm, r(a[0])))), ("getEditableText", |vm, a, _| o(get_text(vm, r(a[0])))), ("length", |vm, a, _| { let t = get_text(vm, r(a[0])); i(vm.text16(t).len() as i32) }), ("append", |vm, a, _| { let t = get_text(vm, r(a[0])); let s = vm.s(t) + &seq(vm, r(a[1]))?; let s = vm.str(&s); set_text(vm, r(a[0]), s, true)?; NOTHING }),
    ("setHint", |vm, a, m| { let t = text_arg(vm, a[1], m, 0); let s = chars(vm, t); tx!(vm, a, t, { t.hint = Rc::new(s) }) }), ("getHint", |vm, a, _| { let s: String = text(vm, r(a[0])).map_or(String::new(), |t| t.hint.iter().collect()); if s.is_empty() { NOTHING } else { o(vm.str(&s)) } }),
    ("setTextColor", |vm, a, m| { let c = if m.p(0) == "I" { dr::plain(a[1] as u32) } else { match color_list(vm, r(a[1])) { Some(c) => c, None => return Err(vm.npe("setTextColor")) } }; if let Some(t) = text(vm, r(a[0])) { t.color = c } dirty(vm); NOTHING }), ("getCurrentTextColor", |vm, a, _| { let s = vw(vm, r(a[0])).states(); i(text(vm, r(a[0])).map_or(0, |t| dr::pick(&t.color, &s)) as i32) }), ("getTextColors", |vm, a, _| { let c = text(vm, r(a[0])).map_or(dr::plain(0), |t| t.color.clone()); o(new_color_list(vm, c)) }), ("setHintTextColor", |vm, a, m| { let c = if m.p(0) == "I" { a[1] as u32 } else { color_list(vm, r(a[1])).map_or(0, |c| dr::pick(&c, &[])) }; if let Some(t) = text(vm, r(a[0])) { t.hint_color = c } dirty(vm); NOTHING }), ("setLinkTextColor", |_, _, _| NOTHING),
    ("setTextSize", |vm, a, m| { let d = vm.ui.density; let s = if m.argc() == 1 { gf(a[1]) * d } else { let v = gf(a[2]); match a[1] { 0 => v, 1 | 2 => v * d, 3 => v * d * 160.0 / 72.0, _ => v * d } }; tx!(vm, a, t, { t.size = s }) }), ("getTextSize", |vm, a, _| fl(text(vm, r(a[0])).map_or(14.0, |t| t.size))), ("getLineHeight", |vm, a, _| { i(text(vm, r(a[0])).map_or(0, |t| t.layout(0).lh as i32)) }), ("getLineCount", |vm, a, _| { let v = vw(vm, r(a[0])); let w = v.w() - v.pad.0 - v.pad.2; i(text(vm, r(a[0])).map_or(0, |t| t.layout(w.max(1)).v.len() as i32)) }),
    ("setTypeface", |vm, a, m| { let mut f = face_of(vm, r(a[1])); if m.argc() == 2 { f.bold |= a[2] & 1 != 0; f.italic |= a[2] & 2 != 0 } tx!(vm, a, t, { t.face = f }) }), ("getTypeface", |vm, a, _| { let f = text(vm, r(a[0])).map(|t| t.face).unwrap_or_default(); o(graphics::typeface(vm, f.bold as u64 | (f.mono as u64) << 1 | (f.italic as u64) << 2)) }), ("setTextAppearance", |vm, a, m| { let id = a[m.argc()] as u32; inflate::text_appearance(vm, r(a[0]), id); relayout(vm); NOTHING }),
    ("setGravity", |vm, a, _| tx!(vm, a, t, { let mut g = a[1] as i32; if g & 0x800007 == 0 { g |= 3 } if g & 0x70 == 0 { g |= 0x30 } t.gravity = g })), ("getGravity", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.gravity))), ("setTextAlignment", |vm, a, _| tx!(vm, a, t, { let h = match a[1] { 4 => 1, 3 | 6 => 5, _ => 3 }; t.gravity = t.gravity & !7 | h })),
    ("setLines", |vm, a, _| tx!(vm, a, t, { t.lines = a[1] as i32 })), ("setMaxLines", |vm, a, _| tx!(vm, a, t, { t.max_lines = a[1] as i32; if a[1] as i32 == i32::MAX { t.max_lines = 0 } })), ("getMaxLines", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| if t.max_lines == 0 { i32::MAX } else { t.max_lines }))), ("setMinLines", |vm, a, _| tx!(vm, a, t, { t.min_lines = a[1] as i32 })), ("setSingleLine", |vm, a, m| tx!(vm, a, t, { t.single = m.argc() == 0 || a[1] != 0; if !t.single { t.max_lines = 0 } })), ("setEllipsize", |vm, a, _| { let e = (ord(vm, a[1]) + 1) as u8; tx!(vm, a, t, { t.ellipsize = e }) }), ("getEllipsize", |vm, a, _| { let e = text(vm, r(a[0])).map_or(0, |t| t.ellipsize); constant(vm, "android/text/TextUtils$TruncateAt", e as i32 - 1) }), ("setHorizontallyScrolling", |_, _, _| NOTHING), ("setEms", |vm, a, _| tx!(vm, a, t, { t.ems = a[1] as i32 })), ("setMinEms", |vm, a, _| tx!(vm, a, t, { t.ems = a[1] as i32 })), ("setMaxEms", |vm, a, _| tx!(vm, a, t, { t.max_w = (a[1] as f32 * t.size * 0.6) as i32 })),
    ("setMaxWidth", |vm, a, _| tx!(vm, a, t, { t.max_w = a[1] as i32 })), ("setMaxHeight", |vm, a, _| tx!(vm, a, t, { t.max_h = a[1] as i32 })), ("setMinWidth", |vm, a, _| { vw(vm, r(a[0])).min_w = a[1] as i32; relayout(vm); NOTHING }), ("setMinHeight", |vm, a, _| { vw(vm, r(a[0])).min_h = a[1] as i32; relayout(vm); NOTHING }), ("setWidth", |vm, a, _| { vw(vm, r(a[0])).min_w = a[1] as i32; tx!(vm, a, t, { t.max_w = a[1] as i32 }) }), ("setHeight", |vm, a, _| { vw(vm, r(a[0])).min_h = a[1] as i32; tx!(vm, a, t, { t.max_h = a[1] as i32 }) }),
    ("setLineSpacing", |vm, a, _| tx!(vm, a, t, { t.line_add = gf(a[1]); t.line_mul = gf(a[2]) })), ("setLetterSpacing", |vm, a, _| tx!(vm, a, t, { t.spacing = gf(a[1]) })), ("setIncludeFontPadding", |_, _, _| NOTHING), ("setAllCaps", |vm, a, _| tx!(vm, a, t, { t.caps = a[1] != 0 })), ("setPaintFlags", |vm, a, _| tx!(vm, a, t, { t.flags = a[1] as i32 })), ("getPaintFlags", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.flags))), ("setShadowLayer", |vm, a, _| tx!(vm, a, t, { t.shadow = Some((gf(a[1]), gf(a[2]), gf(a[3]), a[4] as u32)) })), ("getPaint", |vm, a, _| o(view_paint(vm, r(a[0])))),
    ("setInputType", |vm, a, _| { inflate::input_type(vm, r(a[0]), a[1] as i32); relayout(vm); NOTHING }), ("setRawInputType", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.input = a[1] as i32 } NOTHING }), ("getInputType", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.input))), ("setImeOptions", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.ime = a[1] as i32 } NOTHING }), ("getImeOptions", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.ime))), ("setTransformationMethod", |vm, a, _| { let pw = a[1] != 0 && base_is(vm, r(a[1]), "PasswordTransformationMethod"); let caps = a[1] != 0 && base_is(vm, r(a[1]), "AllCapsTransformationMethod"); tx!(vm, a, t, { t.password = pw; if caps { t.caps = true } }) }), ("getTransformationMethod", |vm, a, _| { if text(vm, r(a[0])).is_some_and(|t| t.password) { o(single(vm, "android/text/method/PasswordTransformationMethod")) } else { NOTHING } }),
    ("addTextChangedListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("text", r(a[1]))); NOTHING }), ("removeTextChangedListener", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.0 != "text" || x.1 != r(a[1])); NOTHING }), ("setOnEditorActionListener", |vm, a, _| { on(vm, r(a[0]), "editor", r(a[1])); NOTHING }), ("setFilters", |vm, a, _| { let v = vw(vm, r(a[0])); v.tags.retain(|t| t.0 != -7); v.tags.push((-7, r(a[1]))); let mut n = 0; for f in vm.items(r(a[1]))? { if base_is(vm, f, "InputFilter$LengthFilter") { n = vm.get(f, "max") as usize } } if let Some(t) = text(vm, r(a[0])) { t.max_len = n } NOTHING }), ("getFilters", |vm, a, _| { let f = vw(vm, r(a[0])).tags.iter().find(|t| t.0 == -7).map_or(0, |t| t.1); if f != 0 { o(f) } else { o(vm.array("[Landroid/text/InputFilter;", vec![])) } }),
    ("setSelection", |vm, a, m| { if let Some(t) = text(vm, r(a[0])) { let n = t.s.len(); t.anchor = (a[1] as i32).max(0).min(n as i32) as usize; t.cursor = if m.argc() == 2 { (a[2] as i32).max(0).min(n as i32) as usize } else { t.anchor } } dirty(vm); NOTHING }), ("selectAll", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.anchor = 0; t.cursor = t.s.len() } dirty(vm); NOTHING }), ("getSelectionStart", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.cursor.min(t.anchor) as i32))), ("getSelectionEnd", |vm, a, _| i(text(vm, r(a[0])).map_or(0, |t| t.cursor.max(t.anchor) as i32))), ("setCursorVisible", |_, _, _| NOTHING), ("hasSelection", |vm, a, _| z(text(vm, r(a[0])).is_some_and(|t| t.cursor != t.anchor))),
    ("setCompoundDrawables", |vm, a, _| tx!(vm, a, t, { t.around = [r(a[1]), r(a[2]), r(a[3]), r(a[4])] })), ("setCompoundDrawablesRelative", |vm, a, _| tx!(vm, a, t, { t.around = [r(a[1]), r(a[2]), r(a[3]), r(a[4])] })), ("setCompoundDrawablesWithIntrinsicBounds", around), ("setCompoundDrawablesRelativeWithIntrinsicBounds", around), ("getCompoundDrawables", |vm, a, _| { let d = text(vm, r(a[0])).map_or([0; 4], |t| t.around); o(vm.array("[Landroid/graphics/drawable/Drawable;", d.to_vec())) }), ("getCompoundDrawablesRelative", |vm, a, _| { let d = text(vm, r(a[0])).map_or([0; 4], |t| t.around); o(vm.array("[Landroid/graphics/drawable/Drawable;", d.to_vec())) }), ("setCompoundDrawablePadding", |vm, a, _| tx!(vm, a, t, { t.around_pad = a[1] as i32 })), ("setCompoundDrawableTintList", |vm, a, _| { let c = color_list(vm, r(a[1])); for d in text(vm, r(a[0])).map_or([0; 4], |t| t.around) { if d != 0 { dr::dw(vm, d).tint = c.clone() } } dirty(vm); NOTHING }),
    ("setError", |vm, a, _| { let c = seq(vm, r(a[1]))?; vw(vm, r(a[0])).tags.retain(|t| t.0 != -8); if a[1] != 0 { vw(vm, r(a[0])).tags.push((-8, r(a[1]))); app::toast(vm, &c, false) } NOTHING }), ("getError", |vm, a, _| o(vw(vm, r(a[0])).tags.iter().find(|t| t.0 == -8).map_or(0, |t| t.1))), ("setMovementMethod", |vm, a, _| { if let Some(t) = text(vm, r(a[0])) { t.links = a[1] != 0 } NOTHING }), ("getMovementMethod", |_, _, _| NOTHING), ("setTextIsSelectable", |_, _, _| NOTHING), ("onTextChanged", |_, _, _| NOTHING), ("getLayout", |vm, a, _| { let v = r(a[0]); let p = view_paint(vm, v); let t = get_text(vm, v); let (w, g, mul, add, most) = { let w = vw(vm, v); let n = w.w() - w.pad.0 - w.pad.2; match &w.kind { Kind::Text(t) => (n, t.gravity, t.line_mul, t.line_add, t.max_lines), _ => (n, 0, 1.0, 0.0, 0) } }; if w <= 0 { return NOTHING } o(graphics::text_layout(vm, t, p, w, match g & 7 { 1 => 2, 5 => 1, _ => 0 }, mul, add, most)?) }), ("onEditorAction", |vm, a, _| { touch::editor_action(vm, r(a[0]), a[1] as i32)?; NOTHING }), ("getBaseline", |vm, a, _| i(baseline(vm, r(a[0])))), ("setFontFeatureSettings", |_, _, _| NOTHING), ("getUrls", |vm, _, _| o(vm.array("[Landroid/text/style/URLSpan;", vec![]))), ("bringPointIntoView", |_, _, _| z(false)), ("isInputMethodTarget", |_, _, _| z(false)),
    // Chronometer and TextClock.
    ("start", |vm, a, _| { vm.set(r(a[0]), "running", 1); app::tick_chronometer(vm, r(a[0])); NOTHING }), ("stop", |vm, a, _| { vm.set(r(a[0]), "running", 0); NOTHING }), ("setBase", |vm, a, _| { vm.set(r(a[0]), "at", a[1]); app::show_chronometer(vm, r(a[0])); NOTHING }), ("getBase", |vm, a, _| Ok(vm.get(r(a[0]), "at"))), ("setOnChronometerTickListener", |vm, a, _| { on(vm, r(a[0]), "tick", r(a[1])); NOTHING }), ("setFormat", |_, _, _| NOTHING),
    // Buttons that can be on.
    ("setChecked", |vm, a, _| { let v = r(a[0]); if matches!(&vw(vm, v).kind, Kind::Text(t) if t.check > 0) { set_checked(vm, v, a[1] != 0)? } else { vw(vm, v).checked = a[1] != 0; dirty(vm); let l = listener(vm, v, "check"); if l != 0 { vm.call(l, "onCheckedChanged(Landroid/widget/CompoundButton;Z)V", &[a[0], a[1]])?; } } NOTHING }), ("isChecked", |vm, a, _| z(vw(vm, r(a[0])).checked)), ("toggle", |vm, a, _| { let c = vw(vm, r(a[0])).checked; set_checked(vm, r(a[0]), !c)?; NOTHING }), ("setOnCheckedChangeListener", |vm, a, _| { on(vm, r(a[0]), "check", r(a[1])); NOTHING }), ("setButtonDrawable", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; tx!(vm, a, t, { t.mark = d }) }), ("setTextOn", |vm, a, _| { let s = seq(vm, r(a[1]))?; if let Some(t) = text(vm, r(a[0])) { t.on_text = Some(s) } NOTHING }), ("setTextOff", |vm, a, _| { let s = seq(vm, r(a[1]))?; if let Some(t) = text(vm, r(a[0])) { t.off_text = Some(s) } NOTHING }), ("setButtonTintList", |_, _, _| NOTHING), ("setCheckMarkDrawable", |_, _, _| NOTHING),
    // AutoCompleteTextView.
    ("setAdapter", |vm, a, _| { let v = vw(vm, r(a[0])); v.tags.retain(|t| t.0 != -9); v.tags.push((-9, r(a[1]))); NOTHING }), ("getAdapter", |vm, a, _| o(vw(vm, r(a[0])).tags.iter().find(|t| t.0 == -9).map_or(0, |t| t.1))), ("setOnItemClickListener", |vm, a, _| { on(vm, r(a[0]), "item", r(a[1])); NOTHING }), ("showDropDown", |vm, a, _| { list::open_suggestions(vm, r(a[0]))?; NOTHING }), ("setThreshold", |_, _, _| NOTHING), ("dismissDropDown", |vm, _, _| { dialog::close_drops(vm)?; NOTHING }), ("getThreshold", |_, _, _| i(1)), ("getDropDownAnchor", |_, _, _| i(-1)), ("setOnItemSelectedListener", |_, _, _| NOTHING), ("setDropDownBackgroundResource", |_, _, _| NOTHING), ("refreshAutoCompleteResults", |_, _, _| NOTHING), ("isPopupShowing", |_, _, _| z(false)), ("enoughToFilter", |vm, a, _| z(text(vm, r(a[0])).is_some_and(|t| !t.s.is_empty()))),
    // MaterialButton, Chip.
    ("setCornerRadius", |vm, a, _| { corner(vm, r(a[0]), a[1] as i32 as f32); NOTHING }), ("setIcon", |vm, a, _| { let d = r(a[1]); tx!(vm, a, t, { t.around[0] = d; t.around_pad = 8 }) }), ("setIconResource", |vm, a, _| { let d = res_drawable(vm, a[1]); tx!(vm, a, t, { t.around[0] = d; t.around_pad = 8 }) }), 
];
fn around(vm: &mut Vm, a: &[u64], m: &Method) -> R { let mut d = [0; 4]; for k in 0..4 { d[k] = if m.p(0) == "I" { res_drawable(vm, a[k + 1]) } else { r(a[k + 1]) } } tx!(vm, a, t, { t.around = d }) }
/// Give a view's own background rounder corners.
pub fn corner(vm: &mut Vm, v: Ref, q: f32) {
    fn go(vm: &mut Vm, d: Ref, q: f32) { if d == 0 { return } match &mut dr::dw(vm, d).kind { dr::Kind::Shape(s) => s.radii = [q; 4], dr::Kind::Ripple { inner, .. } | dr::Kind::Inset(inner, _) => { let k = *inner; go(vm, k, q) } _ => {} } }
    let b = vw(vm, v).bg;
    if base_is(vm, v, "CardView") { vw(vm, v).corner = q }
    go(vm, b, q);
    dirty(vm)
}
macro_rules! im { ($vm:ident, $a:ident, $t:ident, $b:block) => {{ if let Kind::Image($t) = &mut vw($vm, r($a[0])).kind { $b } relayout($vm); NOTHING }} }
const IMAGE: &[M] = &[
    ("setImageResource", |vm, a, _| { let d = res_drawable(vm, a[1]); im!(vm, a, t, { t.d = d }) }), ("setImageDrawable", |vm, a, _| im!(vm, a, t, { t.d = r(a[1]) })), ("setImageBitmap", |vm, a, _| { let d = graphics::bitmap_drawable(vm, r(a[1])); im!(vm, a, t, { t.d = d }) }), ("setImageURI", |vm, a, _| { let p = content::uri_bytes(vm, r(a[1])); let d = p.and_then(|b| decode(&b)).map_or(0, |p| dr::make(vm, dr::Kind::Image { pix: Rc::new(std::cell::RefCell::new(p)), gravity: 0x77, scale: 1.0, tile: false })); im!(vm, a, t, { t.d = d }) }), ("getDrawable", |vm, a, _| o(match &vw(vm, r(a[0])).kind { Kind::Image(x) => x.d, _ => 0 })),
    ("setScaleType", |vm, a, _| { let s = ord(vm, a[1]) as u8; im!(vm, a, t, { t.scale = s }) }), ("getScaleType", |vm, a, _| { let s = match &vw(vm, r(a[0])).kind { Kind::Image(x) => x.scale, _ => 3 }; constant(vm, "android/widget/ImageView$ScaleType", s as i32) }), ("setAdjustViewBounds", |vm, a, _| im!(vm, a, t, { t.adjust = a[1] != 0 })), ("setMaxWidth", |vm, a, _| im!(vm, a, t, { t.max_w = a[1] as i32 })), ("setMaxHeight", |vm, a, _| im!(vm, a, t, { t.max_h = a[1] as i32 })), ("setImageAlpha", |vm, a, _| im!(vm, a, t, { t.alpha = a[1] as u32 })), ("getImageAlpha", |vm, a, _| i(match &vw(vm, r(a[0])).kind { Kind::Image(x) => x.alpha as i32, _ => 255 })),
    ("setImageTintList", |vm, a, _| { let c = color_list(vm, r(a[1])); im!(vm, a, t, { t.tint = c }) }), ("setColorFilter", |vm, a, m| { let c = if m.p(0) == "I" { Some(a[1] as u32) } else if a[1] == 0 { None } else { Some(vm.get(r(a[1]), "color") as u32) }; im!(vm, a, t, { t.tint = c.map(dr::plain) }) }), ("clearColorFilter", |vm, a, _| im!(vm, a, t, { t.tint = None })), ("setImageMatrix", |vm, a, _| { let m = match vm.d(r(a[1])) { Data::Matrix(m) => *m, _ => Default::default() }; im!(vm, a, t, { t.ts = m }) }), ("getImageMatrix", |vm, a, _| { let m = match &vw(vm, r(a[0])).kind { Kind::Image(x) => x.ts, _ => Default::default() }; o(vm.new("android/graphics/Matrix", Data::Matrix(m))) }), ("setImageLevel", |vm, a, _| { let d = match &vw(vm, r(a[0])).kind { Kind::Image(x) => x.d, _ => 0 }; if d != 0 { dr::dw(vm, d).level = a[1] as i32 } dirty(vm); NOTHING }), ("show", |vm, a, _| { vw(vm, r(a[0])).vis = 0; dirty(vm); NOTHING }), ("hide", |vm, a, _| { vw(vm, r(a[0])).vis = 4; dirty(vm); NOTHING }),
];
macro_rules! bar { ($vm:ident, $a:ident, $t:ident, $b:block) => {{ if let Kind::Bar($t) = &mut vw($vm, r($a[0])).kind { $b } dirty($vm); NOTHING }} }
macro_rules! gbar { ($vm:ident, $a:ident, $t:ident, $e:expr, $d:expr) => { match &vw($vm, r($a[0])).kind { Kind::Bar($t) => $e, _ => $d } } }
const BAR: &[M] = &[
    ("setProgress", |vm, a, _| { set_progress(vm, r(a[0]), a[1] as i32, false)?; NOTHING }), ("setProgressCompat", |vm, a, _| { if let Kind::Bar(b) = &mut vw(vm, r(a[0])).kind { b.spin = false } set_progress(vm, r(a[0]), a[1] as i32, false)?; NOTHING }), ("getProgress", |vm, a, _| i(gbar!(vm, a, t, t.val, 0))), ("setMax", |vm, a, _| bar!(vm, a, t, { t.max = a[1] as i32; t.val = t.val.min(t.max) })), ("getMax", |vm, a, _| i(gbar!(vm, a, t, t.max, 0))), ("setMin", |vm, a, _| bar!(vm, a, t, { t.min = a[1] as i32; t.val = t.val.max(t.min) })), ("getMin", |vm, a, _| i(gbar!(vm, a, t, t.min, 0))), ("setSecondaryProgress", |vm, a, _| bar!(vm, a, t, { t.second = a[1] as i32 })), ("getSecondaryProgress", |vm, a, _| i(gbar!(vm, a, t, t.second, 0))), ("incrementProgressBy", |vm, a, _| { let v = gbar!(vm, a, t, t.val, 0); set_progress(vm, r(a[0]), v + a[1] as i32, false)?; NOTHING }), ("setIndeterminate", |vm, a, _| bar!(vm, a, t, { t.spin = a[1] != 0 })), ("isIndeterminate", |vm, a, _| z(gbar!(vm, a, t, t.spin, false))),
    ("setProgressDrawable", |vm, a, _| bar!(vm, a, t, { t.d = r(a[1]) })), ("getProgressDrawable", |vm, a, _| { let d = gbar!(vm, a, t, t.d, 0); if d != 0 { return o(d) } o(dr::make(vm, dr::Kind::Color(0))) }), ("getIndeterminateDrawable", |vm, _, _| o(dr::make(vm, dr::Kind::Color(0)))), ("setIndeterminateDrawable", |_, _, _| NOTHING), ("setProgressTintList", |vm, a, _| { let c = color_list(vm, r(a[1])).map(|c| dr::pick(&c, &[])); bar!(vm, a, t, { t.tint = c }) }), ("setIndeterminateTintList", |vm, a, _| { let c = color_list(vm, r(a[1])).map(|c| dr::pick(&c, &[])); bar!(vm, a, t, { t.tint = c }) }), ("setProgressBackgroundTintList", |vm, a, _| { let c = color_list(vm, r(a[1])).map(|c| dr::pick(&c, &[])); bar!(vm, a, t, { t.back = c }) }), ("setThumb", |vm, a, _| bar!(vm, a, t, { t.thumb = r(a[1]) })), ("getThumb", |vm, a, _| o(gbar!(vm, a, t, t.thumb, 0))), ("setThumbTintList", |_, _, _| NOTHING),
    ("setOnSeekBarChangeListener", |vm, a, _| { on(vm, r(a[0]), "seek", r(a[1])); NOTHING }), ("setOnRatingBarChangeListener", |vm, a, _| { on(vm, r(a[0]), "seek", r(a[1])); NOTHING }), ("setRating", |vm, a, _| { let s = gbar!(vm, a, t, t.step, 0.5); set_progress(vm, r(a[0]), (gf(a[1]) / s).round() as i32, false)?; NOTHING }), ("getRating", |vm, a, _| fl(gbar!(vm, a, t, t.val as f32 * t.step, 0.0))), ("setNumStars", |vm, a, _| bar!(vm, a, t, { t.stars = a[1] as i32; t.max = (t.stars as f32 / t.step) as i32 })), ("getNumStars", |vm, a, _| i(gbar!(vm, a, t, t.stars, 0))), ("setStepSize", |vm, a, _| bar!(vm, a, t, { let f = t.val as f32 * t.step; t.step = gf(a[1]).max(0.01); t.max = (t.stars as f32 / t.step) as i32; t.val = (f / t.step) as i32 })), ("setIsIndicator", |vm, a, _| { vw(vm, r(a[0])).click = a[1] == 0; NOTHING }), ("show", |vm, a, _| { vw(vm, r(a[0])).vis = 0; relayout(vm); NOTHING }), ("hide", |vm, a, _| { vw(vm, r(a[0])).vis = 8; relayout(vm); NOTHING }),
];
const LINEAR: &[M] = &[
    ("setOrientation", |vm, a, _| { let d = a[1] == 1; match &mut vw(vm, r(a[0])).kind { Kind::Linear { down, .. } => *down = d, Kind::Grid { down, .. } | Kind::Pager { down, .. } => *down = d, _ => {} } relayout(vm); NOTHING }), ("getOrientation", |vm, a, _| i(match vw(vm, r(a[0])).kind { Kind::Linear { down, .. } | Kind::Pager { down, .. } => down as i32, _ => 0 })),
    ("setGravity", |vm, a, _| { if let Kind::Linear { gravity, .. } | Kind::Relative { gravity } = &mut vw(vm, r(a[0])).kind { *gravity = a[1] as i32 } relayout(vm); NOTHING }), ("getGravity", |vm, a, _| i(match vw(vm, r(a[0])).kind { Kind::Linear { gravity, .. } => gravity, _ => 0 })), ("setHorizontalGravity", |vm, a, _| { if let Kind::Linear { gravity, .. } = &mut vw(vm, r(a[0])).kind { *gravity = *gravity & !7 | a[1] as i32 & 7 } relayout(vm); NOTHING }), ("setVerticalGravity", |vm, a, _| { if let Kind::Linear { gravity, .. } = &mut vw(vm, r(a[0])).kind { *gravity = *gravity & !0x70 | a[1] as i32 & 0x70 } relayout(vm); NOTHING }), ("setWeightSum", |vm, a, _| { if let Kind::Linear { sum, .. } = &mut vw(vm, r(a[0])).kind { *sum = gf(a[1]) } relayout(vm); NOTHING }),
    ("setDividerDrawable", |vm, a, _| { if let Kind::Linear { divider, .. } = &mut vw(vm, r(a[0])).kind { *divider = r(a[1]) } relayout(vm); NOTHING }), ("setShowDividers", |vm, a, _| { if let Kind::Linear { show, .. } = &mut vw(vm, r(a[0])).kind { *show = a[1] as i32 } relayout(vm); NOTHING }), ("setBaselineAligned", |_, _, _| NOTHING),
    // RadioGroup.
    ("check", |vm, a, _| { let id = a[1] as i32; if id == -1 { for k in vw(vm, r(a[0])).kids.clone() { set_checked(vm, k, false)? } return NOTHING } let k = find(vm, r(a[0]), id); if k != 0 { set_checked(vm, k, true)? } NOTHING }), ("clearCheck", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { set_checked(vm, k, false)? } NOTHING }), ("getCheckedRadioButtonId", |vm, a, _| { for k in vw(vm, r(a[0])).kids.clone() { if vw(vm, k).checked { return i(vw(vm, k).id) } } i(-1) }), ("setOnCheckedChangeListener", |vm, a, _| { on(vm, r(a[0]), "group", r(a[1])); NOTHING }),
];

// ---- toolbars, tabs, navigation bars ---------------------------------------------------------

/// The parts of a Toolbar: button, titles.
fn bar_part(vm: &mut Vm, t: Ref, part: i32) -> Result<Ref, Stop> {
    if let Some(p) = vw(vm, t).tags.iter().find(|x| x.0 == -part) { return Ok(p.1) }
    let d = vm.ui.density;
    let ctx = vw(vm, t).ctx;
    let bg = { let mut p = t; let mut c = 0; while p != 0 && c == 0 { c = vw(vm, p).bg; p = vw(vm, p).parent } match (c != 0).then(|| dr::dw(vm, c).kind.clone()) { Some(dr::Kind::Color(c)) if c >> 24 > 100 => c, _ => if vm.ui.dark { 0xff000000 } else { 0xffffffff } } };
    let ink = if is_dark(bg) { 0xffffffff } else { 0xde000000 };
    let v = match part {
        20 => { let v = vm.new("android/widget/ImageView", Data::None); let w = vw(vm, v); (w.ctx, w.click, w.focus) = (ctx, true, true); if let Kind::Image(i) = &mut w.kind { i.scale = 5 } let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", (48.0 * d) as i32, (56.0 * d) as i32); vw(vm, v).lp = p; add_view(vm, t, v, 0, p)?; v }
        21 => { let b = vm.new("android/widget/LinearLayout", Data::None); vw(vm, b).ctx = ctx; if let Kind::Linear { down, gravity, .. } = &mut vw(vm, b).kind { *down = true; *gravity = 0x13 } vw(vm, b).pad = ((12.0 * d) as i32, 0, 0, 0); let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", 0, -2); vm.set(p, "weight", 1f32.to_bits() as u64); vm.set(p, "gravity", 0x10); let at = vw(vm, t).tags.iter().any(|x| x.0 == -20) as i32; add_view(vm, t, b, at, p)?; b }
        _ => { let b = bar_part(vm, t, 21)?; let v = new_text(vm, ctx, ""); vw(vm, v).vis = 8; if let Some(x) = text(vm, v) { x.single = true; x.ellipsize = 3; x.size = if part == 22 { 20.0 } else { 14.0 } * d; x.face.bold = part == 22; x.color = dr::plain(if part == 22 { ink } else { with_alpha(ink, 0.7) }) } add_view(vm, b, v, -1, 0)?; v }
    };
    vw(vm, t).tags.push((-part, v));
    Ok(v)
}
pub fn title_view(vm: &mut Vm, t: Ref, sub: bool) -> Result<Ref, Stop> { bar_part(vm, t, if sub { 23 } else { 22 }) }
pub fn set_title(vm: &mut Vm, t: Ref, s: Ref, sub: bool) -> Result<(), Stop> { let v = bar_part(vm, t, if sub { 23 } else { 22 })?; set_text(vm, v, s, false)?; let e = seq(vm, s)?.is_empty(); vw(vm, v).vis = if e { 8 } else { 0 }; Ok(()) }
pub fn set_nav(vm: &mut Vm, t: Ref, d: Ref) -> Result<Ref, Stop> { let v = bar_part(vm, t, 20)?; let ink = match material::paint(vm, t, "navigationIconTint") { Some(c) => Some(c), None => { let x = bar_part(vm, t, 22)?; text(vm, x).map(|t| t.color.clone()) } }; if let Kind::Image(i) = &mut vw(vm, v).kind { i.d = d; if d != 0 { i.tint = ink } } vw(vm, v).vis = if d == 0 { 8 } else { 0 }; relayout(vm); Ok(v) }
/// Put a menu's items on a toolbar: some as buttons, the rest behind the dots.
pub fn show_menu(vm: &mut Vm, t: Ref, menu: Ref, owner: Ref) -> Result<(), Stop> {
    for v in vw(vm, t).kids.clone() { if vw(vm, v).tags.iter().any(|x| x.0 == -30) { remove_view(vm, v)? } }
    let d = vm.ui.density;
    let ctx = vw(vm, t).ctx;
    let ink = { let x = bar_part(vm, t, 22)?; text(vm, x).map_or(0xff000000, |t| dr::pick(&t.color, &[])) };
    let items = dialog::visible_items(vm, menu);
    let (mut more, mut n) = (vec![], 0);
    for it in items {
        let (show, icon, act) = (vm.get(it, "show") as i32, r(vm.get(it, "icon")), r(vm.get(it, "actionView")));
        if show & 11 == 0 || (show & 2 == 0 && n >= 3) { more.push(it); continue }
        n += 1;
        let v = if act != 0 { if vw(vm, act).parent != 0 { remove_view(vm, act)? } act } else if icon != 0 && show & 4 == 0 { let v = vm.new("android/widget/ImageView", Data::None); let w = vw(vm, v); (w.ctx, w.click, w.focus) = (ctx, true, true); if let Kind::Image(i) = &mut w.kind { i.d = icon; i.scale = 5; i.tint = Some(dr::plain(ink)) } v } else { let s = seq(vm, r(vm.get(it, "title")))?; let v = new_text(vm, ctx, &s); if let Some(x) = text(vm, v) { x.color = dr::plain(ink); x.gravity = 0x11; x.face.bold = true } let w = vw(vm, v); (w.click, w.focus, w.pad) = (true, true, ((12.0 * d) as i32, 0, (12.0 * d) as i32, 0)); v };
        let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", if icon != 0 && act == 0 { (44.0 * d) as i32 } else { -2 }, (56.0 * d) as i32);
        vw(vm, v).lp = p;
        vw(vm, v).tags.retain(|x| x.0 != -30);
        vw(vm, v).tags.push((-30, it));
        if vm.get(it, "off") != 0 { vw(vm, v).enabled = false; vw(vm, v).alpha = 0.4 }
        if act == 0 { let l = vm.new("azz/MenuClick", Data::None); vm.set(l, "item", it as u64); vm.set(l, "owner", owner as u64); on(vm, v, "click", l) }
        add_view(vm, t, v, -1, p)?;
    }
    if !more.is_empty() {
        let v = vm.new("android/widget/ImageView", Data::None);
        let m = dr::make(vm, dr::Kind::Mark(4));
        dr::dw(vm, m).tint = Some(dr::plain(ink));
        let w = vw(vm, v);
        (w.ctx, w.click, w.focus) = (ctx, true, true);
        if let Kind::Image(i) = &mut w.kind { i.d = m; i.scale = 5 }
        let l = vm.new("azz/MenuClick", Data::None);
        let all = vm.list_of(more);
        vm.set(l, "more", all as u64);
        vm.set(l, "owner", owner as u64);
        on(vm, v, "click", l);
        vw(vm, v).tags.push((-30, l));
        let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", (40.0 * d) as i32, (56.0 * d) as i32);
        add_view(vm, t, v, -1, p)?;
    }
    Ok(())
}
fn menu_of(vm: &mut Vm, v: Ref) -> Ref { if let Some(m) = vw(vm, v).tags.iter().find(|x| x.0 == -31) { return m.1 } let m = dialog::new_menu(vm); vm.set(m, "bar", v as u64); vw(vm, v).tags.push((-31, m)); m }
/// Show a menu again after the app has changed it.
pub fn menu_changed(vm: &mut Vm, m: Ref) -> Result<(), Stop> { let v = r(vm.get(m, "bar")); if v == 0 { return Ok(()) } if base_is(vm, v, "Toolbar") { show_menu(vm, v, m, v) } else if base_is(vm, v, "BottomNavigationView") || base_is(vm, v, "NavigationView") { nav_items(vm, v, m) } else { Ok(()) } }
const TOOLBAR: &[M] = &[
    ("setTitle", |vm, a, m| { let s = text_arg(vm, a[1], m, 0); set_title(vm, r(a[0]), s, false)?; NOTHING }), ("setSubtitle", |vm, a, m| { let s = text_arg(vm, a[1], m, 0); set_title(vm, r(a[0]), s, true)?; NOTHING }), ("getTitle", |vm, a, _| { let v = bar_part(vm, r(a[0]), 22)?; o(get_text(vm, v)) }), ("setTitleTextColor", |vm, a, _| { let v = bar_part(vm, r(a[0]), 22)?; if let Some(t) = text(vm, v) { t.color = dr::plain(a[1] as u32) } dirty(vm); NOTHING }),
    ("setNavigationIcon", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; set_nav(vm, r(a[0]), d)?; NOTHING }), ("setNavigationOnClickListener", |vm, a, _| { let v = bar_part(vm, r(a[0]), 20)?; on(vm, v, "click", r(a[1])); if matches!(&vw(vm, v).kind, Kind::Image(i) if i.d == 0) { let d = dr::make(vm, dr::Kind::Mark(3)); set_nav(vm, r(a[0]), d)?; } NOTHING }), ("getNavigationIcon", |vm, a, _| { let v = bar_part(vm, r(a[0]), 20)?; o(match &vw(vm, v).kind { Kind::Image(i) => i.d, _ => 0 }) }), ("setLogo", |_, _, _| NOTHING),
    ("getMenu", |vm, a, _| o(menu_of(vm, r(a[0])))), ("inflateMenu", |vm, a, _| { let m = menu_of(vm, r(a[0])); dialog::inflate_menu(vm, a[1] as u32, m)?; menu_changed(vm, m)?; NOTHING }), ("setOnMenuItemClickListener", |vm, a, _| { on(vm, r(a[0]), "menu", r(a[1])); NOTHING }),
];
fn nav_items(vm: &mut Vm, v: Ref, m: Ref) -> Result<(), Stop> {
    let d = vm.ui.density;
    let side = base_is(vm, v, "NavigationView");
    let ctx = vw(vm, v).ctx;
    for k in vw(vm, v).kids.clone() { if vw(vm, k).tags.iter().any(|x| x.0 == -30) { remove_view(vm, k)? } }
    let items = dialog::visible_items(vm, m);
    let sel = vw(vm, v).tags.iter().find(|x| x.0 == -32).map_or(0, |x| x.1);
    let grey = if vm.ui.dark { 0xb3ffffff } else { 0x99000000 };
    if sel == 0 && !side { if let Some(f) = items.first() { vw(vm, v).tags.push((-32, *f)) } }
    let sel = vw(vm, v).tags.iter().find(|x| x.0 == -32).map_or(0, |x| x.1);
    for it in items {
        let s = seq(vm, r(vm.get(it, "title")))?;
        let icon = r(vm.get(it, "icon"));
        let state = if it == sel { vec![dr::ENABLED, dr::CHECKED, dr::SELECTED] } else { vec![dr::ENABLED] };
        let plain = if it == sel { vm.ui.accent } else { grey };
        let c = material::paint(vm, v, "itemTextColor").map_or(plain, |s| dr::pick(&s, &state));
        let ic = material::paint(vm, v, "itemIconTint").map_or(plain, |s| dr::pick(&s, &state));
        let icon = if icon != 0 && !side { dr::dw(vm, icon).tint = Some(dr::plain(ic)); material::pill(vm, v, icon, it == sel) } else { icon };
        let t = new_text(vm, ctx, &s);
        if let Some(x) = text(vm, t) { x.size = if side { 14.0 } else { 12.0 } * d; x.color = dr::plain(c); x.single = true; x.gravity = if side { 0x13 } else { 0x11 }; x.around[if side { 0 } else { 1 }] = icon; x.around_pad = if side { (24.0 * d) as i32 } else { (2.0 * d) as i32 } }
        if !side { vw(vm, t).pad = if vm.get(v, "pill") != 0 { (0, (12.0 * d) as i32, 0, (14.0 * d) as i32) } else { (0, (7.0 * d) as i32, 0, (5.0 * d) as i32) } }
        if icon != 0 && (side || dr::dw(vm, icon).bounds.2 == 0) { dr::dw(vm, icon).tint = Some(dr::plain(ic)); dr::dw(vm, icon).bounds = (0, 0, (24.0 * d) as i32, (24.0 * d) as i32) }
        let w = vw(vm, t);
        (w.click, w.focus, w.selected) = (true, true, it == sel);
        if side { w.pad = ((16.0 * d) as i32, 0, (16.0 * d) as i32, 0) }
        w.tags.push((-30, it));
        let l = vm.new("azz/MenuClick", Data::None);
        vm.set(l, "item", it as u64);
        vm.set(l, "owner", v as u64);
        on(vm, t, "click", l);
        let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", if side { -1 } else { 0 }, if side { (48.0 * d) as i32 } else if vm.get(v, "pill") != 0 { (80.0 * d) as i32 } else { (56.0 * d) as i32 });
        if !side { vm.set(p, "weight", 1f32.to_bits() as u64) }
        add_view(vm, v, t, -1, p)?;
    }
    Ok(())
}
pub fn select_nav(vm: &mut Vm, v: Ref, it: Ref, tell: bool) -> Result<bool, Stop> {
    let l = listener(vm, v, "nav");
    let again = vw(vm, v).tags.iter().any(|x| x.0 == -32 && x.1 == it);
    if tell && l != 0 {
        let side = base_is(vm, v, "NavigationView");
        let sig = if side { "onNavigationItemSelected(Landroid/view/MenuItem;)Z" } else if again && listener(vm, v, "renav") != 0 { let q = listener(vm, v, "renav"); vm.call(q, "onNavigationItemReselected(Landroid/view/MenuItem;)V", &[it as u64])?; return Ok(true) } else { "onNavigationItemSelected(Landroid/view/MenuItem;)Z" };
        if vm.call(l, sig, &[it as u64])? == 0 { return Ok(false) }
    }
    vw(vm, v).tags.retain(|x| x.0 != -32);
    vw(vm, v).tags.push((-32, it));
    let m = menu_of(vm, v);
    nav_items(vm, v, m)?;
    Ok(true)
}
const NAVBAR: &[M] = &[
    ("getMenu", |vm, a, _| o(menu_of(vm, r(a[0])))), ("inflateMenu", |vm, a, _| { let m = menu_of(vm, r(a[0])); dialog::inflate_menu(vm, a[1] as u32, m)?; menu_changed(vm, m)?; NOTHING }), ("setOnItemSelectedListener", |vm, a, _| { on(vm, r(a[0]), "nav", r(a[1])); NOTHING }), ("setOnNavigationItemSelectedListener", |vm, a, _| { on(vm, r(a[0]), "nav", r(a[1])); NOTHING }), ("setNavigationItemSelectedListener", |vm, a, _| { on(vm, r(a[0]), "nav", r(a[1])); NOTHING }), ("setOnItemReselectedListener", |vm, a, _| { on(vm, r(a[0]), "renav", r(a[1])); NOTHING }),
    ("setSelectedItemId", |vm, a, _| { let m = menu_of(vm, r(a[0])); let it = dialog::find_item(vm, m, a[1] as i32); if it != 0 { select_nav(vm, r(a[0]), it, true)?; } NOTHING }), ("getSelectedItemId", |vm, a, _| { let s = vw(vm, r(a[0])).tags.iter().find(|x| x.0 == -32).map_or(0, |x| x.1); i(if s == 0 { 0 } else { vm.get(s, "id") as i32 }) }), ("setCheckedItem", |vm, a, m| { let menu = menu_of(vm, r(a[0])); let it = if m.p(0) == "I" { dialog::find_item(vm, menu, a[1] as i32) } else { r(a[1]) }; if it != 0 { select_nav(vm, r(a[0]), it, false)?; } NOTHING }), ("getHeaderView", |vm, a, _| o(vw(vm, r(a[0])).kids.first().copied().unwrap_or(0))),
];
/// Draw a tab's label again.
fn show_tab(vm: &mut Vm, t: Ref) -> Result<(), Stop> {
    let (bar, v) = (r(vm.get(t, "bar")), r(vm.get(t, "view")));
    if v == 0 || bar == 0 || vm.get(t, "custom") != 0 { return Ok(()) }
    let on_ = vm.get(bar, "tab") as Ref == t;
    let state = if on_ { vec![dr::ENABLED, dr::SELECTED] } else { vec![dr::ENABLED] };
    let plain = if on_ { vm.ui.accent } else if vm.ui.dark { 0xb3ffffff } else { 0x99000000 };
    let color = |vm: &mut Vm, n: &str| material::paint(vm, bar, n).map(|s| dr::pick(&s, &state));
    let c = if on_ { color(vm, "tabSelectedTextColor") } else { None }.or_else(|| color(vm, "tabTextColor")).unwrap_or(plain);
    let (ic, lc) = (color(vm, "tabIconTint").unwrap_or(c), color(vm, "tabIndicatorColor").unwrap_or(vm.ui.accent));
    let (s, icon, d) = (r(vm.get(t, "text")), r(vm.get(t, "icon")), vm.ui.density);
    set_text(vm, v, s, false)?;
    if let Some(x) = text(vm, v) { (x.caps, x.face.bold, x.gravity) = (true, true, 0x11); x.around[1] = icon }
    let look = vm.get(bar, "look") as u32;
    if look != 0 { if let Some(x) = text(vm, v) { x.caps = false } inflate::text_appearance(vm, v, look) }
    if let Some(x) = text(vm, v) { x.color = dr::plain(c) }
    if icon != 0 { let w = dr::dw(vm, icon); (w.tint, w.bounds) = (Some(dr::plain(ic)), (0, 0, (24.0 * d) as i32, (24.0 * d) as i32)) }
    vw(vm, v).bg = if on_ { let s = dr::ShapeInfo { color: Some(dr::plain(lc)), ..Default::default() }; let s = dr::make(vm, dr::Kind::Shape(Box::new(s))); dr::make(vm, dr::Kind::Layers(vec![(s, (0, 0, 0, 0), 0, (2.0 * d) as i32, 0x57)])) } else { 0 };
    dirty(vm);
    Ok(())
}
/// The row that holds a TabLayout's tabs.
fn strip(vm: &mut Vm, bar: Ref) -> Result<Ref, Stop> {
    if let Some(k) = vw(vm, bar).kids.first() { return Ok(*k) }
    let k = vm.new("android/widget/LinearLayout", Data::None);
    vw(vm, k).ctx = vw(vm, bar).ctx;
    let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -2, -1);
    add_view(vm, bar, k, -1, p)?;
    Ok(k)
}
/// Scroll a row of tabs so that this one can be seen.
fn reveal_tab(vm: &mut Vm, bar: Ref, t: Ref) {
    let v = r(vm.get(t, "view"));
    if v == 0 { return }
    let ((l, e), w, x) = { let k = vw(vm, v); ((k.l, k.r), vw(vm, bar).w(), vw(vm, bar).scx) };
    if w > 0 && (l < x || e > x + w) { let far = vw(vm, bar).kids.first().copied().map_or(0, |k| vw(vm, k).r - w).max(0); vw(vm, bar).scx = ((l + e - w) / 2).clamp(0, far); dirty(vm) }
}
pub fn select_tab(vm: &mut Vm, bar: Ref, t: Ref) -> Result<(), Stop> {
    let old = r(vm.get(bar, "tab"));
    let ls: Vec<Ref> = vw(vm, bar).on.iter().filter(|x| x.0 == "tab").map(|x| x.1).collect();
    const T: &str = "(Lcom/google/android/material/tabs/TabLayout$Tab;)V";
    if old == t { for l in ls { vm.call(l, &format!("onTabReselected{T}"), &[t as u64])?; } return Ok(()) }
    vm.set(bar, "tab", t as u64);
    if old != 0 { show_tab(vm, old)?; for l in &ls { vm.call(*l, &format!("onTabUnselected{T}"), &[old as u64])?; } }
    if t != 0 { show_tab(vm, t)?; reveal_tab(vm, bar, t); let pager = r(vm.get(bar, "pager")); if pager != 0 { let n = vm.get(t, "pos") as i32; list::set_page(vm, pager, n, false)? } for l in &ls { vm.call(*l, &format!("onTabSelected{T}"), &[t as u64])?; } }
    Ok(())
}
fn tabs(vm: &mut Vm, bar: Ref) -> Vec<Ref> { let l = r(vm.get(bar, "tabs")); if l == 0 { let l = vm.list_of(vec![]); vm.set(bar, "tabs", l as u64); return vec![] } util::list(vm, l as u64).clone() }
pub fn add_tab(vm: &mut Vm, bar: Ref, t: Ref) -> Result<(), Stop> {
    let n = tabs(vm, bar).len();
    let l = vm.get(bar, "tabs");
    util::list(vm, l).push(t);
    vm.set(t, "bar", bar as u64);
    vm.set(t, "pos", n as u64);
    let ctx = vw(vm, bar).ctx;
    let d = vm.ui.density;
    let own = r(vm.get(t, "custom"));
    let v = if own != 0 { let f = vm.new("android/widget/FrameLayout", Data::None); vw(vm, f).ctx = ctx; if vw(vm, own).parent != 0 { remove_view(vm, own)? } let p = new_lp(vm, "android/widget/FrameLayout$LayoutParams", -2, -2); vm.set(p, "gravity", 0x11); add_view(vm, f, own, -1, p)?; f } else { new_text(vm, ctx, "") };
    let w = vw(vm, v);
    (w.click, w.focus, w.min_h, w.pad) = (true, true, (48.0 * d) as i32, ((12.0 * d) as i32, 0, (12.0 * d) as i32, 0));
    vm.set(t, "view", v as u64);
    on(vm, v, "click", t);
    // Mode 0 scrolls; in the others the tabs share the width.
    let scrolls = vm.get(bar, "mode") == 0 && vm.ui.attr_id("tabMode") != 0 || vm.get(bar, "mode") == 2;
    let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", if scrolls { -2 } else { 0 }, -1);
    if !scrolls { vm.set(p, "weight", 1f32.to_bits() as u64) } else { vw(vm, v).min_w = (90.0 * d) as i32 }
    let row = strip(vm, bar)?;
    add_view(vm, row, v, -1, p)?;
    if n == 0 { vm.set(bar, "tab", t as u64) }
    show_tab(vm, t)
}
fn no_tabs(vm: &mut Vm, bar: Ref) -> Result<(), Stop> { let row = strip(vm, bar)?; for k in vw(vm, row).kids.clone() { remove_view(vm, k)? } let l = vm.list_of(vec![]); vm.set(bar, "tabs", l as u64); vm.set(bar, "tab", 0); Ok(()) }
fn fill_tabs(vm: &mut Vm, bar: Ref, pager: Ref, conf: Ref) -> Result<(), Stop> {
    vm.set(bar, "pager", pager as u64);
    on(vm, pager, "tabs", bar);
    let n = list::page_count(vm, pager)?;
    no_tabs(vm, bar)?;
    for i in 0..n {
        let t = vm.new("com/google/android/material/tabs/TabLayout$Tab", Data::None);
        if conf != 0 { vm.call(conf, "onConfigureTab(Lcom/google/android/material/tabs/TabLayout$Tab;I)V", &[t as u64, i as u64])?; }
        else { let ad = list::adapter(vm, pager); let s = vm.call(ad, "getPageTitle(I)Ljava/lang/CharSequence;", &[i as u64])?; vm.set(t, "text", s) }
        add_tab(vm, bar, t)?;
    }
    Ok(())
}
pub fn page_changed(vm: &mut Vm, bar: Ref, n: i32) -> Result<(), Stop> { let t = tabs(vm, bar).get(n as usize).copied().unwrap_or(0); if t != 0 && r(vm.get(bar, "tab")) != t { select_tab(vm, bar, t)? } Ok(()) }
const TABS: &[M] = &[
    ("newTab", |vm, _, _| o(vm.new("com/google/android/material/tabs/TabLayout$Tab", Data::None))), ("addTab", |vm, a, _| { add_tab(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getTabCount", |vm, a, _| i(tabs(vm, r(a[0])).len() as i32)), ("getTabAt", |vm, a, _| o(tabs(vm, r(a[0])).get(a[1] as i32 as usize).copied().unwrap_or(0))), ("selectTab", |vm, a, _| { select_tab(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getSelectedTabPosition", |vm, a, _| { let t = r(vm.get(r(a[0]), "tab")); i(if t == 0 { -1 } else { vm.get(t, "pos") as i32 }) }), ("addOnTabSelectedListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("tab", r(a[1]))); NOTHING }), ("setOnTabSelectedListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("tab", r(a[1]))); NOTHING }), ("setupWithViewPager", |vm, a, _| { fill_tabs(vm, r(a[0]), r(a[1]), 0)?; NOTHING }), ("removeAllTabs", |vm, a, _| { no_tabs(vm, r(a[0]))?; NOTHING }), ("setTabMode", |vm, a, _| { vm.set(r(a[0]), "mode", a[1]); NOTHING }), ("getTabMode", |vm, a, _| Ok(vm.get(r(a[0]), "mode"))), ("setTabTextColors", |vm, a, m| { let v = r(a[0]); let c = if m.p(0) == "I" { Some(Rc::new(vec![(vec![dr::SELECTED], a[2] as u32), (vec![], a[1] as u32)])) } else { color_list(vm, r(a[1])) }; if let Some(c) = c { let w = vw(vm, v); w.paints.retain(|p| !matches!(p.0, "tabTextColor" | "tabSelectedTextColor")); w.paints.push(("tabTextColor", c)) } for t in tabs(vm, v) { show_tab(vm, t)? } NOTHING }), ("setSelectedTabIndicatorColor", |vm, a, _| { let v = r(a[0]); let w = vw(vm, v); w.paints.retain(|p| p.0 != "tabIndicatorColor"); w.paints.push(("tabIndicatorColor", dr::plain(a[1] as u32))); for t in tabs(vm, v) { show_tab(vm, t)? } NOTHING }),
];
fn card(vm: &mut Vm, v: Ref, part: i32) -> Result<Ref, Stop> {
    // The picture, title and text of leanback's ImageCardView.
    if let Some(p) = vw(vm, v).tags.iter().find(|x| x.0 == -part) { return Ok(p.1) }
    let d = vm.ui.density;
    let ctx = vw(vm, v).ctx;
    let k = if part == 40 { let k = vm.new("android/widget/ImageView", Data::None); vw(vm, k).ctx = ctx; if let Kind::Image(i) = &mut vw(vm, k).kind { i.scale = 6 } let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", (160.0 * d) as i32, (110.0 * d) as i32); add_view(vm, v, k, 0, p)?; k } else { card(vm, v, 40)?; if part == 42 { card(vm, v, 41)?; } let k = new_text(vm, ctx, ""); if let Some(t) = text(vm, k) { t.single = true; t.ellipsize = 3; t.color = dr::plain(if part == 41 { 0xffeeeeee } else { 0xffb0b0b0 }); t.size = if part == 41 { 14.0 } else { 12.0 } * d } vw(vm, k).pad = ((8.0 * d) as i32, (3.0 * d) as i32, (8.0 * d) as i32, (3.0 * d) as i32); let p = new_lp(vm, "android/widget/LinearLayout$LayoutParams", -1, -2); add_view(vm, v, k, -1, p)?; k };
    vw(vm, v).tags.push((-part, k));
    Ok(k)
}

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    g.def("android/view/View", ob, "", "", VIEW);
    g.def("android/view/ViewGroup", "android/view/View", "android/view/ViewParent android/view/ViewManager", "", GROUP);
    for n in ["android/view/ViewParent", "android/view/ViewManager", "android/widget/Checkable", "android/view/View$OnClickListener", "android/view/View$OnTouchListener", "android/view/View$OnLongClickListener", "android/view/View$OnKeyListener", "android/view/View$OnFocusChangeListener", "android/view/View$OnLayoutChangeListener", "android/view/View$OnAttachStateChangeListener", "android/view/View$OnScrollChangeListener", "android/widget/CompoundButton$OnCheckedChangeListener", "android/widget/RadioGroup$OnCheckedChangeListener", "android/widget/SeekBar$OnSeekBarChangeListener", "android/widget/RatingBar$OnRatingBarChangeListener", "android/widget/TextView$OnEditorActionListener", "android/widget/Chronometer$OnChronometerTickListener", "android/view/ViewGroup$OnHierarchyChangeListener", "androidx/core/view/OnApplyWindowInsetsListener", "android/view/View$OnApplyWindowInsetsListener", "android/view/View$OnCreateContextMenuListener",
        "com/google/android/material/tabs/TabLayout$BaseOnTabSelectedListener", "com/google/android/material/navigation/NavigationBarView$OnItemReselectedListener", "com/google/android/material/navigation/NavigationBarView$OnItemSelectedListener", "com/google/android/material/navigation/NavigationView$OnNavigationItemSelectedListener", "com/google/android/material/bottomnavigation/BottomNavigationView$OnNavigationItemSelectedListener", "com/google/android/material/tabs/TabLayoutMediator$TabConfigurationStrategy", "androidx/appcompat/widget/Toolbar$OnMenuItemClickListener", "androidx/swiperefreshlayout/widget/SwipeRefreshLayout$OnRefreshListener", "androidx/appcompat/widget/SearchView$OnQueryTextListener", "android/widget/SearchView$OnQueryTextListener", "android/widget/NumberPicker$OnValueChangeListener"] { g.iface(n, "", &[]) }
    g.iface("com/google/android/material/tabs/TabLayout$OnTabSelectedListener", "com/google/android/material/tabs/TabLayout$BaseOnTabSelectedListener", &[]);
    g.def("android/widget/TextView", "android/view/View", "", "at running", TEXT);
    g.same("android/widget/Button android/widget/CheckedTextView android/widget/EditText android/widget/Chronometer android/widget/TextClock androidx/appcompat/widget/AppCompatTextView com/google/android/material/textview/MaterialTextView", "android/widget/TextView", "");
    g.same("android/widget/CompoundButton androidx/appcompat/widget/AppCompatButton com/google/android/material/button/MaterialButton com/google/android/material/floatingactionbutton/ExtendedFloatingActionButton", "android/widget/Button", "android/widget/Checkable");
    g.same("android/widget/CheckBox android/widget/RadioButton android/widget/Switch android/widget/ToggleButton androidx/appcompat/widget/SwitchCompat", "android/widget/CompoundButton", "");
    g.same("com/google/android/material/switchmaterial/SwitchMaterial com/google/android/material/materialswitch/MaterialSwitch", "androidx/appcompat/widget/SwitchCompat", "");
    g.same("androidx/appcompat/widget/AppCompatCheckBox com/google/android/material/checkbox/MaterialCheckBox", "android/widget/CheckBox", "");
    g.same("androidx/appcompat/widget/AppCompatRadioButton com/google/android/material/radiobutton/MaterialRadioButton", "android/widget/RadioButton", "");
    g.same("android/widget/AutoCompleteTextView androidx/appcompat/widget/AppCompatEditText com/google/android/material/textfield/TextInputEditText", "android/widget/EditText", "");
    g.same("android/widget/MultiAutoCompleteTextView androidx/appcompat/widget/AppCompatAutoCompleteTextView com/google/android/material/textfield/MaterialAutoCompleteTextView", "android/widget/AutoCompleteTextView", "");
    g.def("android/widget/ImageView", "android/view/View", "", "", IMAGE);
    g.same("android/widget/ImageButton androidx/appcompat/widget/AppCompatImageView com/google/android/material/imageview/ShapeableImageView", "android/widget/ImageView", "");
    g.same("androidx/appcompat/widget/AppCompatImageButton com/google/android/material/floatingactionbutton/FloatingActionButton", "android/widget/ImageButton", "");
    g.def("android/widget/ProgressBar", "android/view/View", "", "", BAR);
    g.same("android/widget/AbsSeekBar androidx/core/widget/ContentLoadingProgressBar com/google/android/material/progressindicator/LinearProgressIndicator com/google/android/material/progressindicator/CircularProgressIndicator", "android/widget/ProgressBar", "");
    g.same("android/widget/SeekBar android/widget/RatingBar com/google/android/material/slider/Slider", "android/widget/AbsSeekBar", "");
    g.same("androidx/appcompat/widget/AppCompatSeekBar", "android/widget/SeekBar", "");
    g.same("androidx/appcompat/widget/AppCompatRatingBar", "android/widget/RatingBar", "");
    g.def("android/widget/LinearLayout", "android/view/ViewGroup", "", "", LINEAR);
    g.same("android/widget/RadioGroup android/widget/TableRow androidx/appcompat/widget/LinearLayoutCompat", "android/widget/LinearLayout", "");
    g.def("android/widget/FrameLayout", "android/view/ViewGroup", "", "", &[]);
    g.def("androidx/appcompat/widget/Toolbar", "android/widget/LinearLayout", "", "", TOOLBAR);
    g.same("android/widget/Toolbar com/google/android/material/appbar/MaterialToolbar", "androidx/appcompat/widget/Toolbar", "");
    g.def("com/google/android/material/navigation/NavigationBarView", "android/widget/LinearLayout", "", "pill", NAVBAR);
    g.same("com/google/android/material/bottomnavigation/BottomNavigationView com/google/android/material/navigation/NavigationView", "com/google/android/material/navigation/NavigationBarView", "");
    g.def("com/google/android/material/tabs/TabLayout", "android/widget/HorizontalScrollView", "", "tabs tab pager mode look", TABS);
    g.def("com/google/android/material/tabs/TabLayout$Tab", ob, "android/view/View$OnClickListener", "text icon bar view pos tag custom", &[
        ("setText", |vm, a, m| { let s = text_arg(vm, a[1], m, 0); vm.set(r(a[0]), "text", s as u64); show_tab(vm, r(a[0]))?; Ok(a[0]) }), ("getText", |vm, a, _| Ok(vm.get(r(a[0]), "text"))), ("setIcon", |vm, a, m| { let d = if m.p(0) == "I" { res_drawable(vm, a[1]) } else { r(a[1]) }; vm.set(r(a[0]), "icon", d as u64); show_tab(vm, r(a[0]))?; Ok(a[0]) }), ("getIcon", |vm, a, _| Ok(vm.get(r(a[0]), "icon"))), ("getPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("select", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); if b != 0 { select_tab(vm, b, r(a[0]))? } NOTHING }), ("isSelected", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); z(b != 0 && vm.get(b, "tab") == a[0]) }), ("setTag", |vm, a, _| { vm.set(r(a[0]), "tag", a[1]); Ok(a[0]) }), ("getTag", |vm, a, _| Ok(vm.get(r(a[0]), "tag"))), ("onClick", |vm, a, _| { let b = r(vm.get(r(a[0]), "bar")); select_tab(vm, b, r(a[0]))?; NOTHING }), ("getCustomView", |vm, a, _| Ok(vm.get(r(a[0]), "custom"))),
    ]);
    g.def("com/google/android/material/tabs/TabLayoutMediator", ob, "", "bar pager conf", &[("<init>", |vm, a, m| { vm.set(r(a[0]), "bar", a[1]); vm.set(r(a[0]), "pager", a[2]); vm.set(r(a[0]), "conf", a[m.argc()]); NOTHING }), ("attach", |vm, a, _| { let f = |n| r(vm.get(r(a[0]), n)); let (b, p, c) = (f("bar"), f("pager"), f("conf")); fill_tabs(vm, b, p, c)?; NOTHING }), ("detach", |_, _, _| NOTHING)]);
    g.def("com/google/android/material/appbar/AppBarLayout", "android/widget/LinearLayout", "", "", &[("addOnOffsetChangedListener", |_, _, _| NOTHING), ("setExpanded", |_, _, _| NOTHING)]);
    g.def("androidx/leanback/widget/BaseCardView", "android/widget/LinearLayout", "", "", &[]);
    g.def("androidx/leanback/widget/ImageCardView", "androidx/leanback/widget/BaseCardView", "", "", &[("setTitleText", |vm, a, _| { let v = card(vm, r(a[0]), 41)?; set_text(vm, v, r(a[1]), false)?; NOTHING }), ("setContentText", |vm, a, _| { let v = card(vm, r(a[0]), 42)?; set_text(vm, v, r(a[1]), false)?; NOTHING }), ("setMainImage", |vm, a, _| { let v = card(vm, r(a[0]), 40)?; if let Kind::Image(i) = &mut vw(vm, v).kind { i.d = r(a[1]) } dirty(vm); NOTHING }), ("getMainImageView", |vm, a, _| o(card(vm, r(a[0]), 40)?)), ("setMainImageDimensions", |vm, a, _| { let v = card(vm, r(a[0]), 40)?; let p = vw(vm, v).lp; vm.set(p, "width", a[1]); vm.set(p, "height", a[2]); let q = new_lp(vm, "android/widget/LinearLayout$LayoutParams", a[1] as i32, -2); if vw(vm, r(a[0])).lp == 0 { vw(vm, r(a[0])).lp = q } relayout(vm); NOTHING }), ("setInfoAreaBackgroundColor", |vm, a, _| { set_color(vm, r(a[0]), a[1] as u32); NOTHING }), ("setBadgeImage", |_, _, _| NOTHING), ("getBadgeImage", |_, _, _| NOTHING), ("getMainImage", |vm, a, _| { let v = card(vm, r(a[0]), 40)?; o(match &vw(vm, v).kind { Kind::Image(i) => i.d, _ => 0 }) })]);
    g.def("androidx/cardview/widget/CardView", "android/widget/FrameLayout", "", "", &[("setCardBackgroundColor", |vm, a, m| { let c = if m.p(0) == "I" { a[1] as u32 } else { color_list(vm, r(a[1])).map_or(0, |c| dr::pick(&c, &[])) }; set_color(vm, r(a[0]), c); NOTHING }), ("setRadius", |vm, a, _| { corner(vm, r(a[0]), gf(a[1])); NOTHING }), ("getRadius", |vm, a, _| fl(vw(vm, r(a[0])).corner)), ("setCardElevation", |vm, a, _| { vw(vm, r(a[0])).elev = gf(a[1]); dirty(vm); NOTHING }), ("getCardElevation", |vm, a, _| fl(vw(vm, r(a[0])).elev)), ("setContentPadding", |vm, a, _| { vw(vm, r(a[0])).pad = (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32); relayout(vm); NOTHING }), ("setMaxCardElevation", |_, _, _| NOTHING), ("setUseCompatPadding", |_, _, _| NOTHING), ("setPreventCornerOverlap", |_, _, _| NOTHING), ("setStrokeColor", |_, _, _| NOTHING), ("setStrokeWidth", |_, _, _| NOTHING), ("setChecked", |vm, a, _| { vw(vm, r(a[0])).checked = a[1] != 0; dirty(vm); NOTHING }), ("isChecked", |vm, a, _| z(vw(vm, r(a[0])).checked))]);
    g.same("com/google/android/material/card/MaterialCardView", "androidx/cardview/widget/CardView", "android/widget/Checkable");
    g.def("android/widget/ScrollView", "android/widget/FrameLayout", "", "", &[("setFillViewport", |vm, a, _| { if let Kind::Scroll { fill, .. } = &mut vw(vm, r(a[0])).kind { *fill = a[1] != 0 } relayout(vm); NOTHING }), ("fling", |vm, a, _| { touch::fling(vm, r(a[0]), 0.0, a[1] as i32 as f32); NOTHING }), ("computeVerticalScrollRange", |vm, a, _| { let m = scroll_range(vm, r(a[0])).1; let h = vw(vm, r(a[0])).h(); i(m + h) }), ("getMaxScrollAmount", |vm, a, _| i(vw(vm, r(a[0])).h() / 2))]);
    g.same("android/widget/HorizontalScrollView androidx/core/widget/NestedScrollView", "android/widget/ScrollView", "");
    g.def("android/widget/RelativeLayout", "android/view/ViewGroup", "", "", &[("setGravity", |_, _, _| NOTHING)]);
    g.def("android/widget/TableLayout", "android/widget/LinearLayout", "", "", &[("setStretchAllColumns", |vm, a, _| { if let Kind::Table { all, .. } = &mut vw(vm, r(a[0])).kind { all.0 = a[1] != 0 } relayout(vm); NOTHING }), ("setShrinkAllColumns", |vm, a, _| { if let Kind::Table { all, .. } = &mut vw(vm, r(a[0])).kind { all.1 = a[1] != 0 } relayout(vm); NOTHING }), ("setColumnStretchable", |vm, a, _| { if let Kind::Table { stretch, .. } = &mut vw(vm, r(a[0])).kind { stretch.push(a[1] as i32) } relayout(vm); NOTHING })]);
    g.def("android/widget/GridLayout", "android/view/ViewGroup", "", "", &[("setColumnCount", |vm, a, _| { if let Kind::Grid { cols, .. } = &mut vw(vm, r(a[0])).kind { *cols = a[1] as i32 } relayout(vm); NOTHING }), ("setRowCount", |vm, a, _| { if let Kind::Grid { rows, .. } = &mut vw(vm, r(a[0])).kind { *rows = a[1] as i32 } relayout(vm); NOTHING }), ("getColumnCount", |vm, a, _| i(match vw(vm, r(a[0])).kind { Kind::Grid { cols, .. } => cols, _ => 0 })), ("getRowCount", |vm, a, _| { let n = vw(vm, r(a[0])).kids.len() as i32; i(match vw(vm, r(a[0])).kind { Kind::Grid { rows, cols, .. } => if rows > 0 { rows } else { (n + cols.max(1) - 1) / cols.max(1) }, _ => 0 }) }), ("setOrientation", |vm, a, _| { if let Kind::Grid { down, .. } = &mut vw(vm, r(a[0])).kind { *down = a[1] == 1 } relayout(vm); NOTHING }),
        ("spec", |vm, a, m| { let s = vm.new("android/widget/GridLayout$Spec", Data::None); vm.set(s, "start", a[0]); vm.set(s, "span", if m.p(1) == "I" { a[1] } else { 1 }); let w = if m.info.params.last().is_some_and(|p| &**p == "F") { a[a.len() - 1] } else { 0 }; vm.set(s, "weight", w); o(s) })]);
    g.same("androidx/gridlayout/widget/GridLayout", "android/widget/GridLayout", "");
    g.def("android/widget/GridLayout$Spec", ob, "", "start span weight", &[]);
    g.def("androidx/constraintlayout/widget/ConstraintLayout", "android/view/ViewGroup", "", "", &[]);
    g.def("androidx/constraintlayout/widget/ConstraintHelper", "android/view/View", "", "", &[("setReferencedIds", |vm, a, _| { if let Data::Ints(v) = vm.d(r(a[1])) { let v = v.clone(); super::constraint::set_refs(vm, r(a[0]), v) } NOTHING })]);
    g.def("androidx/constraintlayout/widget/Guideline", "android/view/View", "", "", &[("setGuidelinePercent", |vm, a, _| { let p = vw(vm, r(a[0])).lp; vm.set(p, "guidePercent", a[1]); relayout(vm); NOTHING }), ("setGuidelineBegin", |vm, a, _| { let p = vw(vm, r(a[0])).lp; vm.set(p, "guideBegin", a[1]); relayout(vm); NOTHING })]);
    g.same("androidx/constraintlayout/widget/Barrier androidx/constraintlayout/widget/Group androidx/constraintlayout/helper/widget/Flow", "androidx/constraintlayout/widget/ConstraintHelper", "");
    g.def("androidx/coordinatorlayout/widget/CoordinatorLayout", "android/view/ViewGroup", "", "", &[]);
    g.same("androidx/coordinatorlayout/widget/CoordinatorLayout$Behavior", ob, "");
    g.same("com/google/android/material/appbar/AppBarLayout$ScrollingViewBehavior com/google/android/material/bottomsheet/BottomSheetBehavior", "androidx/coordinatorlayout/widget/CoordinatorLayout$Behavior", "");
    g.same("com/google/android/material/appbar/CollapsingToolbarLayout androidx/fragment/app/FragmentContainerView", "android/widget/FrameLayout", "");
    g.def("androidx/drawerlayout/widget/DrawerLayout", "android/view/ViewGroup", "", "", &[("openDrawer", |vm, a, _| { if let Kind::Drawer { open, .. } = &mut vw(vm, r(a[0])).kind { *open = true } relayout(vm); NOTHING }), ("closeDrawer", |vm, a, _| { if let Kind::Drawer { open, .. } = &mut vw(vm, r(a[0])).kind { *open = false } relayout(vm); NOTHING }), ("closeDrawers", |vm, a, _| { if let Kind::Drawer { open, .. } = &mut vw(vm, r(a[0])).kind { *open = false } relayout(vm); NOTHING }), ("isDrawerOpen", |vm, a, _| z(matches!(vw(vm, r(a[0])).kind, Kind::Drawer { open: true, .. }))), ("addDrawerListener", |_, _, _| NOTHING), ("setDrawerLockMode", |_, _, _| NOTHING)]);
    g.def("androidx/swiperefreshlayout/widget/SwipeRefreshLayout", "android/widget/FrameLayout", "", "busy", &[("setOnRefreshListener", |vm, a, _| { on(vm, r(a[0]), "refresh", r(a[1])); NOTHING }), ("setRefreshing", |vm, a, _| { vm.set(r(a[0]), "busy", a[1]); NOTHING }), ("isRefreshing", |vm, a, _| Ok(vm.get(r(a[0]), "busy"))), ("setColorSchemeResources", |_, _, _| NOTHING), ("setColorSchemeColors", |_, _, _| NOTHING)]);
    g.def("android/widget/ViewAnimator", "android/widget/FrameLayout", "", "shown", &[("setDisplayedChild", |vm, a, _| { flip(vm, r(a[0]), a[1] as i32); NOTHING }), ("getDisplayedChild", |vm, a, _| Ok(vm.get(r(a[0]), "shown"))), ("showNext", |vm, a, _| { let n = vm.get(r(a[0]), "shown") as i32; flip(vm, r(a[0]), n + 1); NOTHING }), ("showPrevious", |vm, a, _| { let n = vm.get(r(a[0]), "shown") as i32; flip(vm, r(a[0]), n - 1); NOTHING }), ("getCurrentView", |vm, a, _| { let n = vm.get(r(a[0]), "shown") as usize; o(vw(vm, r(a[0])).kids.get(n).copied().unwrap_or(0)) }), ("addView", |vm, a, m| { let v = r(a[0]); let n = vw(vm, v).kids.len(); let p = if m.argc() > 1 && m.p(m.argc() - 1) != "I" { r(a[m.argc()]) } else { 0 }; add_view(vm, v, r(a[1]), -1, p)?; if n > 0 { vw(vm, r(a[1])).vis = 8 } NOTHING })]);
    g.same("android/widget/ViewFlipper android/widget/ViewSwitcher", "android/widget/ViewAnimator", "");
    g.same("android/widget/Space android/view/ViewStub androidx/legacy/widget/Space", "android/view/View", "");
    g.add("android/view/ViewStub", &[("inflate", |vm, a, _| { let v = r(a[0]); let id = vw(vm, v).tags.iter().find(|t| t.0 == -50).map_or(0, |t| t.1); let (p, l, own, ctx) = (vw(vm, v).parent, vw(vm, v).lp, vw(vm, v).tags.iter().find(|t| t.0 == -51).map_or(0, |t| t.1), vw(vm, v).ctx); if p == 0 { return NOTHING } let at = vw(vm, p).kids.iter().position(|k| *k == v).unwrap_or(0) as i32; let n = inflate::layout(vm, ctx, id, p, false)?; if own != 0 { vw(vm, n).id = own as i32 } remove_view(vm, v)?; add_view(vm, p, n, at, l)?; o(n) }), ("setVisibility", |vm, a, _| { if a[1] == 0 { vm.call(r(a[0]), "inflate()Landroid/view/View;", &[])?; } NOTHING }), ("setLayoutResource", |vm, a, _| { vw(vm, r(a[0])).tags.push((-50, r(a[1]))); NOTHING })]);
    g.def("android/widget/NumberPicker", "android/widget/LinearLayout", "", "val min max box", &[("<init>", |vm, a, m| { let v = r(a[0]); vw(vm, v).ctx = r(a[1]); if m.argc() > 1 && a[2] != 0 { inflate::apply(vm, v, r(a[2]))? } let d = vm.ui.density; for (k, s) in ["▲", "0", "▼"].iter().enumerate() { let t = new_text(vm, r(a[1]), s); if let Some(x) = text(vm, t) { x.gravity = 0x11; x.size = if k == 1 { 20.0 } else { 12.0 } * d } vw(vm, t).min_w = (64.0 * d) as i32; vw(vm, t).min_h = (36.0 * d) as i32; if k != 1 { let l = vm.new("azz/Step", Data::None); vm.set(l, "v", v as u64); vm.set(l, "by", if k == 0 { 1 } else { u64::MAX }); on(vm, t, "click", l); vw(vm, t).click = true; vw(vm, t).focus = true } else { vm.set(v, "box", t as u64) } add_view(vm, v, t, -1, 0)? } NOTHING }), ("setValue", |vm, a, _| { pick_number(vm, r(a[0]), a[1] as i32, false)?; NOTHING }), ("getValue", |vm, a, _| Ok(vm.get(r(a[0]), "val"))), ("setMinValue", |vm, a, _| { vm.set(r(a[0]), "min", a[1]); let v = vm.get(r(a[0]), "val") as i32; pick_number(vm, r(a[0]), v, false)?; NOTHING }), ("setMaxValue", |vm, a, _| { vm.set(r(a[0]), "max", a[1]); NOTHING }), ("getMinValue", |vm, a, _| Ok(vm.get(r(a[0]), "min"))), ("getMaxValue", |vm, a, _| Ok(vm.get(r(a[0]), "max"))), ("setDisplayedValues", |vm, a, _| { on(vm, r(a[0]), "names", r(a[1])); let v = vm.get(r(a[0]), "val") as i32; pick_number(vm, r(a[0]), v, false)?; NOTHING }), ("setOnValueChangedListener", |vm, a, _| { on(vm, r(a[0]), "value", r(a[1])); NOTHING }), ("setWrapSelectorWheel", |_, _, _| NOTHING)]);
    g.def("azz/Step", ob, "android/view/View$OnClickListener", "v by", &[("onClick", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let (n, lo, hi) = (vm.get(v, "val") as i32 + vm.get(r(a[0]), "by") as i32, vm.get(v, "min") as i32, vm.get(v, "max") as i32); pick_number(vm, v, if n < lo { hi } else if n > hi { lo } else { n }, true)?; NOTHING })]);
    // Layout parameters.
    let init: Native = |vm, a, m| { let p = r(a[0]); if m.p(0) == "I" { vm.set(p, "width", a[1]); vm.set(p, "height", a[2]); if m.argc() == 3 { if m.p(2) == "F" { vm.set(p, "weight", a[3]) } else { vm.set(p, "gravity", a[3]) } } } else if m.p(1) == "Landroid/util/AttributeSet;" { inflate::lp_attrs(vm, p, r(a[2])) } else if m.argc() == 1 && a[1] != 0 { let q = r(a[1]); let names: Vec<Rc<str>> = vm.classes[vm.class_of(q) as usize].ifield.keys().cloned().collect(); for n in names { let v = vm.get(q, &n); vm.set(p, &n, v) } } else { for n in ["width", "height"] { vm.set(p, n, -2i32 as u32 as u64) } } if vm.native_base(vm.class_of(p)).ends_with("ConstraintLayout$LayoutParams") && !vm.is(r(a.get(1).copied().filter(|_| m.argc() == 1).unwrap_or(0)), "androidx/constraintlayout/widget/ConstraintLayout$LayoutParams") && m.argc() != 2 || (m.p(0) == "I" && vm.slot(p, "leftToLeft") != usize::MAX) { super::constraint::defaults(vm, p) } NOTHING };
    g.def("android/view/ViewGroup$LayoutParams", ob, "", "width height", &[("<init>", init)]);
    g.def("android/view/ViewGroup$MarginLayoutParams", "android/view/ViewGroup$LayoutParams", "", "leftMargin topMargin rightMargin bottomMargin", &[("setMargins", |vm, a, _| { for (k, n) in ["leftMargin", "topMargin", "rightMargin", "bottomMargin"].iter().enumerate() { vm.set(r(a[0]), n, a[k + 1]) } relayout(vm); NOTHING }), ("setMarginsRelative", |vm, a, _| { for (k, n) in ["leftMargin", "topMargin", "rightMargin", "bottomMargin"].iter().enumerate() { vm.set(r(a[0]), n, a[k + 1]) } relayout(vm); NOTHING }), ("setMarginStart", |vm, a, _| { vm.set(r(a[0]), "leftMargin", a[1]); NOTHING }), ("setMarginEnd", |vm, a, _| { vm.set(r(a[0]), "rightMargin", a[1]); NOTHING }), ("getMarginStart", |vm, a, _| Ok(vm.get(r(a[0]), "leftMargin"))), ("getMarginEnd", |vm, a, _| Ok(vm.get(r(a[0]), "rightMargin"))), ("resolveLayoutDirection", |_, _, _| NOTHING)]);
    let mlp = "android/view/ViewGroup$MarginLayoutParams";
    g.def("android/widget/LinearLayout$LayoutParams", mlp, "", "gravity weight", &[]);
    g.def("android/widget/FrameLayout$LayoutParams", mlp, "", "gravity", &[]);
    g.def("android/widget/RelativeLayout$LayoutParams", mlp, "", "rules", &[("addRule", |vm, a, m| { rule(vm, r(a[0]), a[1] as i32, if m.argc() == 2 { a[2] as i32 } else { -1 }); NOTHING }), ("removeRule", |vm, a, _| { rule(vm, r(a[0]), a[1] as i32, 0); NOTHING }), ("getRule", |vm, a, _| { let q = r(vm.get(r(a[0]), "rules")); i(match vm.d(q) { Data::Ints(v) => v.get(a[1] as usize).copied().unwrap_or(0), _ => 0 }) })]);
    g.def("android/widget/TableRow$LayoutParams", "android/widget/LinearLayout$LayoutParams", "", "span column", &[]);
    g.def("android/widget/GridLayout$LayoutParams", mlp, "", "rowSpec columnSpec gravity", &[("<init>", |vm, a, m| { for n in ["width", "height"] { vm.set(r(a[0]), n, -2i32 as u32 as u64) } if m.p(1) == "Landroid/util/AttributeSet;" { inflate::lp_attrs(vm, r(a[0]), r(a[2])) } else if m.argc() == 2 && m.p(0).contains("Spec") { vm.set(r(a[0]), "rowSpec", a[1]); vm.set(r(a[0]), "columnSpec", a[2]) } NOTHING }), ("setGravity", |vm, a, _| { vm.set(r(a[0]), "gravity", a[1]); NOTHING })]);
    g.def("androidx/coordinatorlayout/widget/CoordinatorLayout$LayoutParams", mlp, "", "gravity anchorId anchorGravity under behavior", &[("setBehavior", |vm, a, _| { vm.set(r(a[0]), "behavior", a[1]); let u = a[1] != 0 && base_is(vm, r(a[1]), "AppBarLayout$ScrollingViewBehavior"); vm.set(r(a[0]), "under", u as u64); NOTHING }), ("getBehavior", |vm, a, _| Ok(vm.get(r(a[0]), "behavior")))]);
    g.def("androidx/constraintlayout/widget/ConstraintLayout$LayoutParams", mlp, "", super::constraint::FIELDS, &[]);
    g.def("androidx/recyclerview/widget/RecyclerView$LayoutParams", mlp, "", "gravity spanCount", &[("getViewLayoutPosition", |_, _, _| i(0)), ("setFullSpan", |vm, a, _| { vm.set(r(a[0]), "spanCount", if a[1] != 0 { 99 } else { 1 }); NOTHING })]);
    g.same("androidx/recyclerview/widget/GridLayoutManager$LayoutParams androidx/recyclerview/widget/StaggeredGridLayoutManager$LayoutParams", "androidx/recyclerview/widget/RecyclerView$LayoutParams", "");
    g.def("androidx/drawerlayout/widget/DrawerLayout$LayoutParams", mlp, "", "gravity", &[]);
    g.def("androidx/appcompat/widget/Toolbar$LayoutParams", "android/widget/LinearLayout$LayoutParams", "", "", &[]);
    g.def("com/google/android/material/appbar/AppBarLayout$LayoutParams", "android/widget/LinearLayout$LayoutParams", "", "", &[("setScrollFlags", |_, _, _| NOTHING), ("getScrollFlags", |_, _, _| i(0))]);
    g.same("android/widget/TableLayout$LayoutParams androidx/appcompat/widget/LinearLayoutCompat$LayoutParams android/widget/RadioGroup$LayoutParams", "android/widget/LinearLayout$LayoutParams", "");
    g.def("android/widget/AbsListView$LayoutParams", "android/view/ViewGroup$LayoutParams", "", "", &[]);
    g.def("androidx/viewpager/widget/ViewPager$LayoutParams", "android/view/ViewGroup$LayoutParams", "", "isDecor gravity", &[]);
    g.def("android/view/View$MeasureSpec", ob, "", "", &[("makeMeasureSpec", |_, a, _| i(spec(a[1] as i32, a[0] as i32))), ("getMode", |_, a, _| i(mode(a[0] as i32))), ("getSize", |_, a, _| i(size_of(a[0] as i32)))]);
    // Compatibility helpers that only pass things on.
    g.def("androidx/core/view/ViewCompat", ob, "", "", &[("saveAttributeDataForStyleable", |_, _, _| NOTHING), ("setElevation", |vm, a, _| { vw(vm, r(a[0])).elev = gf(a[1]); NOTHING }), ("setBackground", |vm, a, _| { set_bg(vm, r(a[0]), r(a[1])); NOTHING }), ("setBackgroundTintList", |vm, a, _| { let c = color_list(vm, r(a[1])); vw(vm, r(a[0])).bg_tint = c; dirty(vm); NOTHING }), ("getLayoutDirection", |_, _, _| i(0)), ("isAttachedToWindow", |vm, a, _| z(vw(vm, r(a[0])).attached)), ("isLaidOut", |vm, a, _| z(!vw(vm, r(a[0])).fresh)), ("generateViewId", |vm, _, _| { vm.ui.seq += 1; i(vm.ui.seq as i32 & 0xff_ffff) }), ("postInvalidateOnAnimation", |vm, _, _| { dirty(vm); NOTHING }), ("postOnAnimation", |vm, a, _| { app::post(vm, 0, 0, r(a[1]), 16); NOTHING }), ("animate", |vm, a, _| o(anim::property_animator(vm, r(a[0])))), ("getPaddingStart", |vm, a, _| i(vw(vm, r(a[0])).pad.0)), ("getPaddingEnd", |vm, a, _| i(vw(vm, r(a[0])).pad.2)), ("getMinimumHeight", |vm, a, _| i(vw(vm, r(a[0])).min_h)), ("canScrollVertically", |vm, a, _| vm.call(r(a[0]), "canScrollVertically(I)Z", &[a[1]]))]);
}
fn rule(vm: &mut Vm, p: Ref, n: i32, v: i32) { let mut q = r(vm.get(p, "rules")); if q == 0 { let c = vm.class("[I"); q = vm.new_of(c, Data::Ints(vec![0; 22])); vm.set(p, "rules", q as u64) } if let Data::Ints(x) = vm.dm(q) { if let Some(x) = x.get_mut(n as usize) { *x = v } } relayout(vm) }
pub fn set_rule(vm: &mut Vm, p: Ref, n: i32, v: i32) { rule(vm, p, n, v) }
fn flip(vm: &mut Vm, v: Ref, n: i32) { let k = vw(vm, v).kids.clone(); if k.is_empty() { return } let n = n.rem_euclid(k.len() as i32); for (i, x) in k.iter().enumerate() { vw(vm, *x).vis = if i as i32 == n { 0 } else { 8 } } vm.set(v, "shown", n as u64); relayout(vm) }
fn pick_number(vm: &mut Vm, v: Ref, n: i32, tell: bool) -> Result<(), Stop> { let old = vm.get(v, "val"); vm.set(v, "val", n as u32 as u64); let names = listener(vm, v, "names"); let s = if names != 0 { let i = (n - vm.get(v, "min") as i32) as usize; match vm.d(names) { Data::Refs(x) => x.get(i).copied().unwrap_or(0), _ => 0 } } else { vm.str(&n.to_string()) }; let b = r(vm.get(v, "box")); if b != 0 { set_text(vm, b, s, false)? } let l = listener(vm, v, "value"); if tell && l != 0 { vm.call(l, "onValueChange(Landroid/widget/NumberPicker;II)V", &[v as u64, old, n as u32 as u64])?; } Ok(()) }
#[allow(dead_code)]
const _: i32 = NOTHING_SET;
