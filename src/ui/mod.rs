//! Android's framework: resources, views, activities. Everything an app sees above the Java library.
pub mod anim;
pub mod app;
pub mod constraint;
pub mod content;
pub mod dialog;
pub mod device;
pub mod drawable;
pub mod fragment;
pub mod graphics;
pub mod grid;
pub mod html;
pub mod inflate;
pub mod leanback;
pub mod list;
pub mod material;
pub mod paint;
pub mod touch;
pub mod view;
pub mod widget;
use crate::heap::*;
use crate::res::*;
use crate::rt::*;
use crate::vm::*;
use crate::words::tr;
use crate::zip::Zip;
use std::collections::HashMap;
use std::path::PathBuf;
use std::rc::Rc;

pub type Theme = Rc<HashMap<u32, Raw>>;

/// Names that Android takes for a package: at least two parts, each a letter with letters, digits and underscores after it.
fn is_package(s: &str) -> bool { s.len() < 224 && s.contains('.') && s.split('.').all(|p| p.starts_with(|c: char| c.is_ascii_alphabetic()) && p.bytes().all(|c| c.is_ascii_alphanumeric() || c == b'_')) }

/// Something on the screen with a view tree of its own: an activity, a dialog, a menu.
pub struct Window { pub owner: Ref, pub root: Ref, pub x: i32, pub y: i32, pub w: i32, pub h: i32, /** Covers the whole screen. */ pub full: bool, pub dim: bool, /** Closes by touching beside it, and with Back. */ pub cancel: bool, pub theme: Theme, pub dark: bool, pub accent: u32, pub fresh: bool, /** Takes keys: a list of suggestions does not. */ pub keys: bool }

/// A message waiting for its time. `looper` is 0 for the main thread.
pub struct Msg { pub at: i64, pub seq: u64, pub looper: Ref, pub handler: Ref, pub msg: Ref, pub run: Ref, pub token: Ref }

pub struct Ui {
    /** The activity to start with, if not the one that the app names. */ pub first: Option<String>, pub crash: Option<String>, pub quit: bool, /** What the app may do in the network. */ pub rules: Option<Rc<crate::net::policy::Rules>>, pub lang: String, pub package: String, pub home: PathBuf, pub zip: Rc<Zip>, pub table: Rc<Table>, pub manifest: Rc<Node>,
    pub w: i32, pub h: i32, pub density: f32, pub tv: bool, /** Used with a keyboard or remote: show the focus. */ pub keys: bool, pub dark: bool, pub accent: u32, /** Apps may only reach this computer. */ pub offline: bool, pub theme: Theme, pub night: bool,
    pub pictures: HashMap<String, drawable::Kind>, pub layer_ids: HashMap<Ref, u32>, marks: [Ref; 6], xmls: HashMap<String, Option<Rc<Node>>>, styles: HashMap<u32, Rc<Vec<(u32, Raw)>>>, names: HashMap<u32, Rc<str>>, /** What a theme gives each kind of widget. */ pub defaults: HashMap<(usize, &'static str), (Theme, Rc<Vec<(u32, Raw)>>)>,
    /** Something is moving by itself: draw again soon. */ pub moving: bool, pub blinking: bool, /** The picture is out of date. */ pub dirty: bool, /** Sizes have changed. */ pub relayout: bool,
    pub windows: Vec<Window>, pub stack: Vec<Ref>, pub queue: Vec<Msg>, pub seq: u64, pub looper: Ref, pub app: Ref, pub focus: Ref, pub touch: touch::Touch, pub anims: Vec<anim::Running>, pub toast: Option<(String, i64)>, pub receivers: Vec<(Ref, Ref)>, pub services: Vec<Ref>, pub title: String, pub prefs: HashMap<String, Ref>, pub clip: Option<String>, pub wide: Option<bool>, /** The window is wider than high, unless a screen asks for the opposite. */ pub lying: bool, pub singles: HashMap<String, Ref>, pub channels: Vec<Ref>,
}
impl Ui {
    /// Read an APK. The error is a sentence for the person using it.
    pub fn open(zip: Zip, home: PathBuf, lang: &str, density: f32, night: bool) -> Result<Ui, String> {
        let m = zip.read("AndroidManifest.xml").ok_or("This file is not an Android app.")?;
        let manifest = parse_xml(&m).ok_or(crate::zip::BROKEN)?;
        let table = zip.read("resources.arsc").and_then(|b| Table::parse(&b)).unwrap_or_default();
        let package = manifest.attr("package").and_then(|a| a.text.as_deref()).unwrap_or("").to_string();
        // It names the folder with the app's files, so it must not lead anywhere else.
        if !is_package(&package) { return Err(crate::zip::BROKEN.into()) }
        let mut u = Ui {
            first: None, crash: None, quit: false, rules: None, lang: lang.into(), home: home.join(&package), package, zip: Rc::new(zip), table: Rc::new(table), manifest: Rc::new(manifest), w: 360, h: 640, density, tv: false, keys: false, dark: false, accent: 0xff6200ee, offline: false, theme: Rc::default(), night,
            pictures: HashMap::new(), layer_ids: HashMap::new(), marks: [0; 6], xmls: HashMap::new(), styles: HashMap::new(), names: HashMap::new(), defaults: HashMap::new(), moving: false, blinking: false, dirty: true, relayout: true, windows: vec![], stack: vec![], queue: vec![], seq: 0, looper: 0, app: 0, focus: 0,
            touch: Default::default(), anims: vec![], toast: None, receivers: vec![], services: vec![], title: String::new(), prefs: HashMap::new(), clip: None, wide: None, lying: false, singles: HashMap::new(), channels: vec![],
        };
        u.tv = u.activities().iter().any(|a| a.tv) && !u.activities().iter().any(|a| a.launcher && !a.tv);
        u.title = u.label();
        Ok(u)
    }
    pub fn px(&self, dp: f32) -> i32 { (dp * self.density + 0.5) as i32 }
    pub fn device(&self) -> Device { Device { w: self.w, h: self.h, density: self.density, tv: self.tv, night: self.night, lang: crate::res::packed(&self.lang), region: crate::res::packed(crate::locale::region(&self.lang)) } }
    pub fn mark(&self, i: u8) -> Ref { self.marks[i as usize] }
    pub fn set_mark(&mut self, i: u8, r: Ref) { self.marks[i as usize] = r }
    pub fn roots(&self, o: &mut Vec<u64>) {
        let mut add = |r: Ref| o.push(r as u64);
        self.marks.iter().chain(&self.stack).chain(self.layer_ids.keys()).chain(self.prefs.values()).chain(self.singles.values()).chain(&self.services).chain(&self.channels).for_each(|r| add(*r));
        for w in &self.windows { add(w.owner); add(w.root) }
        for m in &self.queue { for r in [m.looper, m.handler, m.msg, m.run, m.token] { add(r) } }
        for r in &self.receivers { add(r.0); add(r.1) }
        for r in [self.looper, self.app, self.focus] { add(r) }
        self.touch.refs(&mut add);
        for a in &self.anims { a.refs(&mut add) }
    }

    // ---- resources -------------------------------------------------------------------------

    pub fn xml(&mut self, path: &str) -> Option<Rc<Node>> {
        if let Some(n) = self.xmls.get(path) { return n.clone() }
        let n = self.zip.read(path).and_then(|b| parse_xml(&b)).map(Rc::new);
        self.xmls.insert(path.into(), n.clone());
        n
    }
    /// Follow references and theme attributes to a plain value.
    pub fn deref(&self, mut v: Raw) -> Option<Raw> {
        for _ in 0..24 {
            match v.ty {
                REF | 7 if v.data == 0 => return None,
                REF | 7 => v = if v.data >> 24 == 1 { framework(v.data, self.dark, self.accent)? } else { match self.table.lookup(v.data, &self.device())? { Item::One(r) => *r, Item::Bag { .. } => return Some(v) } },
                ATTR | 8 => v = match self.theme.get(&v.data) { Some(t) => *t, None => framework_attr(v.data, self.dark, self.accent)? },
                0 => return None,
                _ => return Some(v),
            }
        }
        None
    }
    pub fn text_of(&self, v: Raw) -> Option<String> {
        Some(match v.ty {
            STR if v.data >= 0xff00_0000 => tr(&self.lang, SYSTEM_TEXT.get((v.data & 0xffff) as usize)?).to_string(),
            STR => self.table.string(v.data)?.to_string(),
            FLOAT => crate::rt::num::float_text(f32::from_bits(v.data)), BOOL => (v.data != 0).to_string(), DEC => (v.data as i32).to_string(),
            DIMEN => format!("{}{}", crate::rt::num::float_text(v.complex()), ["px", "dip", "sp", "pt", "in", "mm"].get((v.data & 15) as usize).unwrap_or(&"")),
            _ if v.is_color() => format!("#{:08x}", v.data), _ if v.is_int() => (v.data as i32).to_string(), _ => return None,
        })
    }
    pub fn attr_text(&self, a: &Attr) -> Option<String> { if a.val.ty == STR { return a.text.as_ref().map(|t| t.to_string()) } self.deref(a.val).and_then(|v| self.text_of(v)) }
    pub fn res_text(&self, id: u32) -> Option<String> { self.deref(Raw { ty: REF, data: id }).and_then(|v| self.text_of(v)) }
    pub fn bag(&self, id: u32) -> Option<(u32, &Vec<(u32, Raw)>)> { let mut id = id; for _ in 0..8 { match self.table.lookup(id, &self.device())? { Item::Bag { parent, items } => return Some((*parent, items)), Item::One(r) if r.ty == REF => id = r.data, _ => return None } } None }
    /// The style that a value stands for: itself, or through theme attributes and Material's macros.
    pub fn style_id(&self, v: Raw) -> u32 {
        let mut v = v;
        for _ in 0..12 {
            match v.ty {
                ATTR | 8 => match self.theme.get(&v.data) { Some(t) => v = *t, None => return 0 },
                REF | 7 => match self.table.lookup(v.data, &self.device()) { Some(Item::One(r)) => v = *r, _ => return v.data },
                _ => return 0,
            }
        }
        0
    }
    /// The values of a style and everything it inherits, its own first.
    pub fn style(&mut self, id: u32) -> Rc<Vec<(u32, Raw)>> {
        if let Some(s) = self.styles.get(&id) { return s.clone() }
        let mut seen = std::collections::HashSet::new();
        let (mut o, mut at) = (vec![], id);
        for _ in 0..40 { let Some((parent, items)) = self.bag(at) else { break }; for (k, v) in items { if seen.insert(*k) { o.push((*k, *v)) } } at = parent; if at == 0 { break } }
        let o = Rc::new(o);
        self.styles.insert(id, o.clone());
        o
    }
    /// The name of Android's own style that a style is built on.
    pub fn base_style(&self, id: u32) -> String { let mut at = id; for _ in 0..40 { if at >> 24 == 1 { return system_style(at).unwrap_or("").into() } let Some((p, _)) = self.bag(at) else { break }; at = p } String::new() }
    pub fn attr_name(&mut self, id: u32) -> Rc<str> {
        if let Some(n) = self.names.get(&id) { return n.clone() }
        let n: Rc<str> = if id >> 24 == 1 { attr_names().get(&id).copied().unwrap_or("").into() } else { self.table.name(id).map_or("".into(), |n| n.split('/').nth(1).unwrap_or("").into()) };
        self.names.insert(id, n.clone());
        n
    }
    pub fn attr_id(&self, name: &str) -> u32 { self.table.id(&format!("attr/{name}")).unwrap_or(0) }
    /// An attribute of the current theme by name, the app's own before Android's.
    pub fn themed(&self, name: &str) -> Option<Raw> {
        let own = self.attr_id(name);
        if let Some(v) = self.theme.get(&own) { return self.deref(*v) }
        let sys = system_attr(name)?;
        self.deref(Raw { ty: ATTR, data: sys })
    }
    /// Use the theme with this number, on top of what is there if `over`.
    pub fn use_theme(&mut self, id: u32, over: bool) {
        let s = self.style(id);
        let base = self.base_style(id);
        let mut m: HashMap<u32, Raw> = if over { (*self.theme).clone() } else { HashMap::new() };
        for (k, v) in s.iter() { m.insert(*k, *v); }
        if !over { self.dark = !(base.contains("Light") || base.is_empty() && id != 0) || (base.contains("DayNight") && self.night); if id == 0 { self.dark = self.night } }
        self.theme = Rc::new(m);
        // Themes that say so themselves are right about being light.
        if let Some(v) = self.table.id("attr/isLightTheme").and_then(|a| self.theme.get(&a)).and_then(|v| self.deref(*v)) { self.dark = v.data == 0 }
        self.accent = ["colorAccent", "colorSecondary", "colorPrimary"].iter().find_map(|n| self.table.id(&format!("attr/{n}")).and_then(|a| self.theme.get(&a)).copied().and_then(|v| self.deref(v)).filter(|v| v.is_color()).map(|v| v.data)).or_else(|| self.theme.get(&0x01010435).and_then(|v| self.deref(*v)).filter(|v| v.is_color()).map(|v| v.data)).unwrap_or(if self.dark { 0xff80cbc4 } else { 0xff008577 });
    }
    pub fn theme_flag(&self, name: &str) -> Option<bool> { self.themed(name).map(|v| v.data != 0) }

    // ---- the manifest ----------------------------------------------------------------------

    pub fn application(&self) -> Option<&Node> { self.manifest.find("application").next() }
    pub fn full_name(&self, n: &str) -> String { if n.starts_with('.') { format!("{}{n}", self.package) } else if !n.contains('.') { format!("{}.{n}", self.package) } else { n.into() } }
    pub fn label(&self) -> String { let a = self.application(); a.and_then(|a| a.attr("label")).and_then(|a| self.attr_text(a)).unwrap_or_else(|| self.package.clone()) }
    pub fn activities(&self) -> Vec<ActivityInfo> {
        let Some(app) = self.application() else { return vec![] };
        let name = |n: &Node, a: &str| n.attr(a).and_then(|a| self.attr_text(a));
        app.kids.iter().filter(|k| matches!(&*k.name, "activity" | "activity-alias")).map(|k| {
            let mut a = ActivityInfo { name: self.full_name(&name(k, "name").unwrap_or_default()), target: self.full_name(&name(k, "targetActivity").or(name(k, "name")).unwrap_or_default()), theme: k.attr("theme").map_or(0, |a| a.val.data), label: name(k, "label"), launcher: false, tv: false, actions: vec![], wide: match k.attr("screenOrientation").map(|a| a.val.data) { Some(0 | 6 | 8 | 11) => Some(true), Some(1 | 7 | 9 | 12) => Some(false), _ => None } };
            for f in k.find("intent-filter") {
                let acts: Vec<String> = f.find("action").filter_map(|x| name(x, "name")).collect();
                if acts.iter().any(|x| x == "android.intent.action.MAIN") { for c in f.find("category").filter_map(|x| name(x, "name")) { a.launcher |= c == "android.intent.category.LAUNCHER"; a.tv |= c == "android.intent.category.LEANBACK_LAUNCHER" } }
                a.actions.extend(acts);
            }
            a
        }).collect()
    }
}
pub struct ActivityInfo { pub name: String, /** The class, which an alias does not share. */ pub target: String, pub theme: u32, pub label: Option<String>, pub launcher: bool, pub tv: bool, pub actions: Vec<String>, pub wide: Option<bool> }

/// Texts that Android itself provides. Their translations are in `words.rs`.
pub const SYSTEM_TEXT: [&str; 10] = ["OK", "Cancel", "Yes", "No", "Copy", "Paste", "Cut", "Select all", "Unknown", "Search"];
pub fn say(vm: &Vm, i: usize) -> &'static str { tr(&vm.ui.lang, SYSTEM_TEXT[i]) }

/// Values of Android's own resources that apps refer to.
fn framework(id: u32, dark: bool, accent: u32) -> Option<Raw> {
    let c = |c: u32| Some(Raw { ty: COLOR, data: c });
    let t = |i: u32| Some(Raw { ty: STR, data: 0xff00_0000 | i });
    match id {
        0x01060000 => c(0xffaaaaaa), 0x0106000b => c(0xffffffff), 0x0106000c => c(0xff000000), 0x0106000d => c(0), 0x0106000e => c(0xff000000), 0x0106000f => c(0xffffffff),
        0x01060001..=0x0106000a => c(match id & 15 { 1 | 5 | 6 | 9 => 0xffffffff, _ => 0xff000000 }),
        0x01060012 => c(0xff33b5e5), 0x01060013 => c(0xff0099cc), 0x01060014 => c(0xff99cc00), 0x01060015 => c(0xff669900), 0x01060016 => c(0xffff4444), 0x01060017 => c(0xffcc0000), 0x01060018 => c(0xffffbb33), 0x01060019 => c(0xffff8800), 0x0106001a => c(0xffaa66cc), 0x0106001b => c(0xff00ddff),
        0x0106001c..=0x01060080 => c(if dark { 0xff80a0ff } else { accent }),
        0x0104000a => t(0), 0x01040000 => t(1), 0x01040013 => t(2), 0x01040009 => t(3), 0x01040001 => t(4), 0x0104000b => t(5), 0x01040003 => t(6), 0x0104000d => t(7), 0x0104000e => t(8), 0x0104000c => t(9),
        0x010e0000 => Some(Raw { ty: DEC, data: 200 }), 0x010e0001 => Some(Raw { ty: DEC, data: 400 }), 0x010e0002 => Some(Raw { ty: DEC, data: 500 }),
        0x01050000..=0x0105ffff => Some(Raw { ty: DIMEN, data: 48 << 8 | 1 }),
        _ => None,
    }
}
fn framework_attr(id: u32, dark: bool, accent: u32) -> Option<Raw> {
    let c = |l: u32, d: u32| Some(Raw { ty: COLOR, data: if dark { d } else { l } });
    let dp = |v: u32| Some(Raw { ty: DIMEN, data: v << 8 | 1 });
    match *attr_names().get(&id)? {
        "textColorPrimary" | "textColor" => c(0xde000000, 0xffffffff), "textColorPrimaryInverse" => c(0xffffffff, 0xde000000), "textColorSecondary" => c(0x8a000000, 0xb3ffffff), "textColorTertiary" => c(0x61000000, 0x80ffffff), "textColorHint" => c(0x61000000, 0x80ffffff),
        "colorBackground" | "windowBackground" => c(0xfffafafa, 0xff303030), "colorForeground" => c(0xff000000, 0xffffffff), "colorBackgroundFloating" => c(0xffffffff, 0xff424242),
        "colorPrimary" => c(0xfff5f5f5, 0xff212121), "colorPrimaryDark" | "statusBarColor" => c(0xff757575, 0xff000000), "colorAccent" | "colorControlActivated" | "textColorLink" | "colorActivatedHighlight" => Some(Raw { ty: COLOR, data: accent }),
        "colorControlNormal" => c(0x8a000000, 0xb3ffffff), "colorControlHighlight" => c(0x1f000000, 0x33ffffff), "colorButtonNormal" => c(0xffd6d7d7, 0xff5a595b), "colorError" => c(0xffff5722, 0xffff7043), "divider" | "listDivider" | "dividerHorizontal" | "dividerVertical" => c(0x1f000000, 0x1fffffff),
        "selectableItemBackground" | "selectableItemBackgroundBorderless" | "listChoiceBackgroundIndicator" | "actionBarItemBackground" => c(0, 0),
        "actionBarSize" => dp(56), "listPreferredItemHeight" => dp(64), "listPreferredItemHeightSmall" => dp(48), "listPreferredItemHeightLarge" => dp(80), "listPreferredItemPaddingLeft" | "listPreferredItemPaddingRight" | "listPreferredItemPaddingStart" | "listPreferredItemPaddingEnd" => dp(16), "dialogPreferredPadding" => dp(24),
        "disabledAlpha" => Some(Raw { ty: FLOAT, data: 0.3f32.to_bits() }),
        _ => None,
    }
}

// ---- small objects ---------------------------------------------------------------------------

pub fn rect(vm: &mut Vm, b: view::R4) -> Ref { let r = vm.new("android/graphics/Rect", Data::None); set_rect(vm, r, b); r }
pub fn set_rect(vm: &mut Vm, r: Ref, b: view::R4) { for (n, v) in [("left", b.0), ("top", b.1), ("right", b.2), ("bottom", b.3)] { vm.set(r, n, v as u32 as u64) } }
pub fn get_rect(vm: &Vm, r: Ref) -> view::R4 { let f = |n| vm.get(r, n) as i32; (f("left"), f("top"), f("right"), f("bottom")) }
pub fn get_rectf(vm: &Vm, r: Ref) -> (f32, f32, f32, f32) { let f = |n| gf(vm.get(r, n)); (f("left"), f("top"), f("right"), f("bottom")) }
pub fn set_rectf(vm: &mut Vm, r: Ref, b: (f32, f32, f32, f32)) { for (n, v) in [("left", b.0), ("top", b.1), ("right", b.2), ("bottom", b.3)] { vm.set(r, n, v.to_bits() as u64) } }
/// One object for the whole app, made when it is first wanted.
pub fn single(vm: &mut Vm, class: &str) -> Ref { if let Some(r) = vm.ui.singles.get(class) { return *r } let r = vm.new(class, Data::None); vm.ui.singles.insert(class.into(), r); r }
/// Call app code from the event loop. An exception ends the app.
pub fn fire(vm: &mut Vm, r: Ref, sig: &str, args: &[u64]) -> u64 { if r == 0 || vm.ui.crash.is_some() { return 0 } let v = vm.call(r, sig, args); done(vm, v) }
pub fn done<T: Default>(vm: &mut Vm, r: Result<T, Stop>) -> T { match r { Ok(v) => v, Err(Stop::Throw(e)) => {
    // The main thread's handler, its group's or the default one has the last word. If the app is not over then, it stops here.
    let t = crate::rt::conc::main_thread(vm).unwrap_or(0);
    let _ = vm.call(t, "dispatchUncaughtException(Ljava/lang/Throwable;)V", &[e as u64]);
    if !vm.ui.quit && vm.ui.crash.is_none() { vm.uncaught(e) }
    T::default()
} Err(Stop::Block) => T::default() } }
/// An enum's place in its list, from an object or null.
pub fn ord(vm: &Vm, r: u64) -> i32 { if r == 0 { -1 } else { vm.get(r as Ref, "ordinal") as i32 } }

const ENUMS: &[(&str, &str)] = &[
    ("android/graphics/Paint$Style", "FILL STROKE FILL_AND_STROKE"), ("android/graphics/Paint$Align", "LEFT CENTER RIGHT"), ("android/graphics/Paint$Cap", "BUTT ROUND SQUARE"), ("android/graphics/Paint$Join", "MITER ROUND BEVEL"),
    ("android/graphics/PorterDuff$Mode", "CLEAR SRC DST SRC_OVER DST_OVER SRC_IN DST_IN SRC_OUT DST_OUT SRC_ATOP DST_ATOP XOR DARKEN LIGHTEN MULTIPLY SCREEN ADD OVERLAY"), ("android/graphics/BlendMode", "CLEAR SRC DST SRC_OVER DST_OVER SRC_IN DST_IN SRC_OUT DST_OUT SRC_ATOP DST_ATOP XOR PLUS MODULATE SCREEN OVERLAY DARKEN LIGHTEN"),
    ("android/graphics/Shader$TileMode", "CLAMP REPEAT MIRROR DECAL"), ("android/graphics/Bitmap$Config", "ALPHA_8 RGB_565 ARGB_4444 ARGB_8888 RGBA_F16 HARDWARE"), ("android/graphics/Bitmap$CompressFormat", "JPEG PNG WEBP WEBP_LOSSY WEBP_LOSSLESS"),
    ("android/graphics/Path$Direction", "CW CCW"), ("android/graphics/Path$FillType", "WINDING EVEN_ODD INVERSE_WINDING INVERSE_EVEN_ODD"), ("android/graphics/Path$Op", "DIFFERENCE INTERSECT UNION XOR REVERSE_DIFFERENCE"), ("android/graphics/Region$Op", "DIFFERENCE INTERSECT UNION XOR REVERSE_DIFFERENCE REPLACE"), ("android/graphics/Matrix$ScaleToFit", "FILL START CENTER END"), ("android/graphics/BlurMaskFilter$Blur", "NORMAL SOLID OUTER INNER"),
    ("android/widget/ImageView$ScaleType", "MATRIX FIT_XY FIT_START FIT_CENTER FIT_END CENTER CENTER_CROP CENTER_INSIDE"), ("android/text/TextUtils$TruncateAt", "START MIDDLE END MARQUEE END_SMALL"), ("android/widget/TextView$BufferType", "NORMAL SPANNABLE EDITABLE"), ("android/text/Layout$Alignment", "ALIGN_NORMAL ALIGN_OPPOSITE ALIGN_CENTER"),
    ("android/graphics/drawable/GradientDrawable$Orientation", "TOP_BOTTOM TR_BL RIGHT_LEFT BR_TL BOTTOM_TOP BL_TR LEFT_RIGHT TL_BR"),
];
pub fn enum_names(class: &str) -> Option<Vec<&'static str>> { ENUMS.iter().find(|e| e.0 == class).map(|e| e.1.split(' ').collect()) }
/// The enum constant with a number.
pub fn constant(vm: &mut Vm, class: &'static str, i: i32) -> R { let Some(n) = enum_names(class).and_then(|n| n.get(i as usize).copied()) else { return Ok(0) }; vm.get_static(&format!("L{class};"), n) }

pub fn static_value(vm: &mut Vm, class: &'static str, name: &str) -> Result<Option<u64>, Stop> {
    if let Some(n) = enum_names(class) { return Ok(enum_value(vm, class, &n, name)) }
    Ok(match (class, name) {
        ("android/os/Build$VERSION", "SDK_INT") => Some(SDK as u64),
        ("android/os/Build$VERSION", _) => { let s = match name { "RELEASE" | "RELEASE_OR_CODENAME" => "14", "CODENAME" => "REL", "SDK" => "34", _ => "" }; Some(vm.str(s) as u64) }
        ("android/os/Build", "SUPPORTED_ABIS" | "SUPPORTED_64_BIT_ABIS") => { let s = vm.str("arm64-v8a"); Some(vm.array("[Ljava/lang/String;", vec![s]) as u64) }
        ("android/os/Build", "SUPPORTED_32_BIT_ABIS") => Some(vm.array("[Ljava/lang/String;", vec![]) as u64),
        ("android/os/Build", "TIME") => Some(1_700_000_000_000),
        ("android/os/Build", _) => { let s = match name { "MODEL" | "PRODUCT" | "DEVICE" => "Azzroid", "MANUFACTURER" | "BRAND" => "Azzura", "CPU_ABI" => "arm64-v8a", "TYPE" => "user", "TAGS" => "release-keys", _ => "azzroid" }; Some(vm.str(s) as u64) }
        ("android/graphics/Typeface", _) => { let i = match name { "DEFAULT_BOLD" => 1, "MONOSPACE" => 2, _ => 0 }; Some(graphics::typeface(vm, i) as u64) }
        ("android/os/Bundle", "EMPTY") => Some(vm.new("android/os/Bundle", Data::None) as u64),
        ("android/view/View", "ALPHA" | "TRANSLATION_X" | "TRANSLATION_Y" | "TRANSLATION_Z" | "SCALE_X" | "SCALE_Y" | "ROTATION" | "ROTATION_X" | "ROTATION_Y" | "X" | "Y" | "Z") => { let p = vm.new("android/util/Property", Data::None); let n = name.to_lowercase().split('_').enumerate().map(|(i, w)| if i == 0 { w.to_string() } else { w.to_uppercase() }).collect::<String>(); let s = vm.str(&n); vm.set(p, "name", s as u64); Some(p as u64) }
        ("android/content/Intent", "CREATOR") => Some(0),
        ("android/view/View", s) if s.ends_with("STATE_SET") => {
            let v = [("PRESSED_", drawable::PRESSED), ("ENABLED_", drawable::ENABLED), ("FOCUSED_", drawable::FOCUSED), ("SELECTED_", drawable::SELECTED)].iter().filter(|x| s.contains(x.0)).map(|x| x.1).collect();
            let c = vm.class("[I");
            Some(vm.new_of(c, Data::Ints(v)) as u64)
        }
        _ if name == "CREATOR" => Some(0),
        _ => content::static_value(vm, class, name),
    })
}

/// The number of one of Android's own attributes.
pub fn system_attr(name: &str) -> Option<u32> {
    thread_local! { static IDS: HashMap<&'static str, u32> = attr_names().iter().map(|(k, v)| (*v, *k)).collect() }
    IDS.with(|m| m.get(name).copied())
}

pub fn register(g: &mut Registry) {
    for c in ["android/os/Build", "android/os/Build$VERSION", "android/os/Build$VERSION_CODES"] { g.def(c, "java/lang/Object", "", "", &[]) }
    for (c, _) in ENUMS { g.def(c, "java/lang/Enum", "", "", &[]) }
    content::register(g);
    graphics::register(g);
    html::register(g);
    widget::register(g);
    material::register(g);
    list::register(g);
    anim::register(g);
    app::register(g);
    dialog::register(g);
    fragment::register(g);
    leanback::register(g);
    device::register(g);
    inflate::register(g);
    touch::register(g);
}

#[cfg(test)]
mod tests {
    #[test] fn packages_are_plain_folders() {
        for s in ["a.b", "id.azzura.test.same", "com.Example_1.app2"] { assert!(super::is_package(s), "{s}") }
        for s in ["", "app", ".a.b", "a..b", "a.b.", "a.1b", "a._b", "../a.b", "/a.b", "a/b.c", "a.b\0", "a.\u{e9}", "a.b c", &format!("a.{}", "b".repeat(300))] { assert!(!super::is_package(s), "{s}") }
    }
}
