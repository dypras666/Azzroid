//! The view tree: what a view is, and how the tree is measured, placed and drawn.
use super::drawable as dr;
use super::paint::*;
use crate::heap::*;
use crate::vm::*;
use std::rc::Rc;

pub type R4 = (i32, i32, i32, i32);
pub type Done = Result<(), Stop>;

/// Looks of part of a text.
#[derive(Clone, Debug, Default, PartialEq)]
pub struct Span { pub a: usize, pub b: usize, pub color: Option<u32>, pub back: Option<u32>, pub bold: bool, pub italic: bool, pub mono: bool, pub under: bool, pub strike: bool, pub scale: f32, pub size: f32, pub click: Ref }
pub struct Text {
    /** The CharSequence object that getText returns. */ pub obj: Ref, pub s: Rc<Vec<char>>, pub spans: Rc<Vec<Span>>, pub hint: Rc<Vec<char>>, pub size: f32, pub color: dr::States, pub hint_color: u32, pub gravity: i32, pub face: Face, pub spacing: f32, pub line_add: f32, pub line_mul: f32,
    pub lines: i32, pub max_lines: i32, pub min_lines: i32, pub single: bool, /** 0 none, 1 start, 2 middle, 3 end, 4 marquee */ pub ellipsize: u8, pub caps: bool, pub edit: bool, pub input: i32, pub cursor: usize, pub anchor: usize, pub max_len: usize, pub password: bool,
    /** Drawables left, top, right, bottom. */ pub around: [Ref; 4], pub around_pad: i32, /** 0 plain, 1 check box, 2 radio button, 3 switch, 4 toggle button */ pub check: u8, pub mark: Ref, pub on_text: Option<String>, pub off_text: Option<String>, pub ems: i32, pub max_w: i32, pub max_h: i32, pub shadow: Option<(f32, f32, f32, u32)>, pub flags: i32, pub ime: i32, pub links: bool,
    cache: Option<(i32, Rc<Lines>)>, pub scroll: i32,
}
pub struct Lines { pub v: Vec<(usize, usize, f32, bool)>, pub w: f32, pub lh: f32, pub base: f32 }
pub struct Image { pub d: Ref, /** ScaleType by number: 0 matrix, 1 fitXY, 2 fitStart, 3 fitCenter, 4 fitEnd, 5 center, 6 centerCrop, 7 centerInside */ pub scale: u8, pub ts: tiny_skia::Transform, pub adjust: bool, pub tint: Option<dr::States>, pub max_w: i32, pub max_h: i32, pub alpha: u32, pub round: f32 }
pub struct Bar { pub min: i32, pub max: i32, pub val: i32, pub second: i32, /** The circle that goes round. */ pub spin: bool, pub wide: bool, pub seek: bool, /** Number of stars of a rating bar. */ pub stars: i32, pub step: f32, pub tint: Option<u32>, pub back: Option<u32>, pub d: Ref, pub thumb: Ref }
#[derive(Default)]
pub struct List {
    pub adapter: Ref, pub observer: Ref, pub recycler: bool, pub across: bool, pub spans: i32, pub first: i32, pub off: i32, /** Position, view, holder. */ pub shown: Vec<(i32, Ref, Ref)>, pub pool: Vec<(i32, Ref, Ref)>, pub divider: i32, pub divider_d: Ref, pub count: i32,
    pub heads: Vec<Ref>, pub feet: Vec<Ref>, /** 0 none, 1 one, 2 many */ pub choice: u8, pub checked: Vec<i32>, pub sel: i32, pub manager: Ref, pub deco: Vec<Ref>, pub empty: Ref, pub fresh: bool, pub columns: i32, pub gap: (i32, i32), pub col_w: i32, pub state: i32, pub span_lookup: Ref, pub reverse: bool,
}
pub enum Kind {
    Plain, Frame, Linear { down: bool, gravity: i32, sum: f32, divider: Ref, show: i32 }, /** Children in rows, with gaps between them; or all in one row. */ Flow { gx: i32, gy: i32, one: bool }, Relative { gravity: i32 }, Constraint, Grid { cols: i32, rows: i32, down: bool }, Table { stretch: Vec<i32>, shrink: Vec<i32>, all: (bool, bool) }, Scroll { across: bool, fill: bool },
    List(Box<List>), Text(Box<Text>), Image(Box<Image>), Bar(Box<Bar>), /** A drop-down: its adapter, the chosen item, its view. */ Spinner { adapter: Ref, sel: i32 }, /** Pages: adapter, page, drag, the pages that exist, ViewPager2. */ Pager { adapter: Ref, page: i32, drag: f32, pages: Vec<(i32, Ref, Ref)>, two: bool, down: bool }, Surface(Option<Pix>), Drawer { open: bool }, Coordinator,
}
pub struct View {
    pub id: i32, pub parent: Ref, pub kids: Vec<Ref>, pub lp: Ref, pub ctx: Ref, pub l: i32, pub t: i32, pub r: i32, pub b: i32, pub mw: i32, pub mh: i32, pub min_w: i32, pub min_h: i32, pub pad: R4, /** 0 visible, 4 invisible, 8 gone */ pub vis: u8,
    pub enabled: bool, pub click: bool, pub long: bool, pub focus: bool, pub focused: bool, pub pressed: bool, pub selected: bool, pub checked: bool, pub activated: bool, pub bg: Ref, pub bg_tint: Option<dr::States>, pub fg: Ref, pub tag: Ref, pub tags: Vec<(i32, Ref)>, pub on: Vec<(&'static str, Ref)>, pub desc: Ref,
    pub alpha: f32, pub tx: f32, pub ty: f32, pub tz: f32, pub sx: f32, pub sy: f32, pub rot: f32, pub rot_x: f32, pub rot_y: f32, pub pivot: Option<(f32, f32)>, pub scx: i32, pub scy: i32, pub elev: f32, /** Cut children to the background's outline. */ pub outline: bool, pub clip: bool, pub corner: f32, pub kind: Kind, pub target: Ref, pub attached: bool, pub no_draw: bool, pub fresh: bool, pub fits: bool, /** A theme that this view lays over its activity's. */ pub over: u32, /** Part of a text field: 1 its frame, 2 the line under it. */ pub field: u8, /** Colours that a style gives. */ pub paints: Vec<(&'static str, dr::States)>,
}
impl View {
    pub fn new(kind: Kind) -> View { View { id: -1, parent: 0, kids: vec![], lp: 0, ctx: 0, l: 0, t: 0, r: 0, b: 0, mw: 0, mh: 0, min_w: 0, min_h: 0, pad: (0, 0, 0, 0), vis: 0, enabled: true, click: false, long: false, focus: false, focused: false, pressed: false, selected: false, checked: false, activated: false, bg: 0, bg_tint: None, fg: 0, tag: 0, tags: vec![], on: vec![], desc: 0, alpha: 1.0, tx: 0.0, ty: 0.0, tz: 0.0, sx: 1.0, sy: 1.0, rot: 0.0, rot_x: 0.0, rot_y: 0.0, pivot: None, scx: 0, scy: 0, elev: 0.0, outline: false, clip: true, corner: 0.0, kind, target: 0, attached: false, no_draw: true, fresh: true, fits: false, over: 0, field: 0, paints: vec![] } }
    pub fn refs(&self, add: &mut impl FnMut(Ref)) {
        for r in [self.parent, self.lp, self.ctx, self.bg, self.fg, self.tag, self.desc, self.target] { add(r) }
        self.kids.iter().chain(self.tags.iter().map(|t| &t.1)).chain(self.on.iter().map(|t| &t.1)).for_each(|r| add(*r));
        match &self.kind {
            Kind::Text(t) => { add(t.obj); add(t.mark); t.around.iter().for_each(|r| add(*r)); t.spans.iter().for_each(|s| add(s.click)) }
            Kind::Image(i) => add(i.d), Kind::Bar(b) => { add(b.d); add(b.thumb) } Kind::Linear { divider, .. } => add(*divider), Kind::Spinner { adapter, .. } => add(*adapter), Kind::Pager { adapter, pages, .. } => { add(*adapter); for p in pages { add(p.1); add(p.2) } }
            Kind::List(l) => { for r in [l.adapter, l.observer, l.divider_d, l.manager, l.empty, l.span_lookup] { add(r) } for x in l.shown.iter().chain(&l.pool) { add(x.1); add(x.2) } l.heads.iter().chain(&l.feet).chain(&l.deco).for_each(|r| add(*r)) }
            _ => {}
        }
    }
    pub fn w(&self) -> i32 { self.r - self.l }
    pub fn h(&self) -> i32 { self.b - self.t }
    pub fn states(&self) -> Vec<i32> { let mut s = vec![]; for (b, v) in [(self.enabled, dr::ENABLED), (self.pressed, dr::PRESSED), (self.focused, dr::FOCUSED), (self.selected, dr::SELECTED), (self.checked, dr::CHECKED), (self.activated, dr::ACTIVATED), (self.click && self.checked, 0x0101009f)] { if b { s.push(v) } } s }
}
impl Text {
    pub fn new(size: f32, color: u32) -> Text { Text { obj: 0, s: Rc::new(vec![]), spans: Rc::new(vec![]), hint: Rc::new(vec![]), size, color: dr::plain(color), hint_color: with_alpha(color, 0.5), gravity: 0x33, face: Face::default(), spacing: 0.0, line_add: 0.0, line_mul: 1.0, lines: 0, max_lines: 0, min_lines: 0, single: false, ellipsize: 0, caps: false, edit: false, input: 1, cursor: 0, anchor: 0, max_len: 0, password: false, around: [0; 4], around_pad: 0, check: 0, mark: 0, on_text: None, off_text: None, ems: 0, max_w: 0, max_h: 0, shadow: None, flags: 0, ime: 0, links: false, cache: None, scroll: 0 } }
    pub fn changed(&mut self) { self.cache = None }
    pub fn paint(&self) -> Paint { Paint { size: self.size, face: self.face, spacing: self.spacing, shadow: self.shadow, underline: self.flags & 8 != 0, strike: self.flags & 16 != 0, ..Default::default() } }
    /// What is on the screen: the text, dots for a password, or the hint.
    pub fn shown(&self) -> Rc<Vec<char>> { if self.s.is_empty() { self.hint.clone() } else if self.password { Rc::new(vec!['•'; self.s.len()]) } else if self.caps { Rc::new(self.s.iter().flat_map(|c| c.to_uppercase().take(1)).collect()) } else { self.s.clone() } }
    pub fn style(&self, i: usize, base: &Paint) -> (Paint, Option<u32>) { let mut p = base.clone(); let mut back = None; if !self.s.is_empty() { for s in self.spans.iter().filter(|s| (s.a..s.b).contains(&i)) { if let Some(c) = s.color { p.color = c } if s.back.is_some() { back = s.back } p.face.bold |= s.bold; p.face.italic |= s.italic; p.face.mono |= s.mono; p.underline |= s.under; p.strike |= s.strike; if s.scale > 0.0 { p.size *= s.scale } if s.size > 0.0 { p.size = s.size } } } (p, back) }
    pub fn layout(&mut self, w: i32) -> Rc<Lines> {
        if let Some((k, l)) = &self.cache { if *k == w { return l.clone() } }
        let l = Rc::new(self.wrap(w));
        self.cache = Some((w, l.clone()));
        l
    }
    fn wrap(&self, w: i32) -> Lines {
        let s = self.shown();
        let p = self.paint();
        let max = if w <= 0 || (self.single && self.edit) { f32::MAX } else { w as f32 + 0.5 };
        let big = if self.s.is_empty() { p.size } else { self.spans.iter().fold(p.size, |m, x| m.max(if x.size > 0.0 { x.size } else if x.scale > 0.0 { p.size * x.scale } else { 0.0 })) };
        let (a, d) = font_metrics(self.face, big);
        let lh = (((d - a) * self.line_mul + self.line_add).round()).max(1.0);
        let widths: Vec<f32> = if self.spans.is_empty() || self.s.is_empty() { s.iter().map(|c| char_width(p.face, *c, p.size) + p.spacing * p.size).collect() } else { s.iter().enumerate().map(|(i, c)| { let q = self.style(i, &p).0; char_width(q.face, *c, q.size) + q.spacing * q.size }).collect() };
        let mut v: Vec<(usize, usize, f32, bool)> = vec![];
        let (mut a0, mut x, mut brk) = (0, 0.0, None::<(usize, f32)>);
        let mut i = 0;
        let one = self.single || (self.max_lines == 1 && self.ellipsize > 0);
        while i < s.len() {
            if s[i] == '\n' && !self.single { v.push((a0, i, x, false)); a0 = i + 1; x = 0.0; brk = None; i += 1; continue }
            if x + widths[i] > max && !one && i > a0 && !s[i].is_whitespace() {
                match brk { Some((b, bx)) => { v.push((a0, b, bx, false)); a0 = b; while a0 < s.len() && s[a0] == ' ' { a0 += 1 } i = a0.max(b) } None => { v.push((a0, i, x, false)); a0 = i } }
                x = 0.0;
                brk = None;
                continue;
            }
            // A line may end before a space or after a hyphen.
            if s[i] == ' ' && i > a0 { if !(brk.is_some_and(|b| s[b.0..i].iter().all(|c| *c == ' '))) { brk = Some((i, x)) } }
            x += widths[i];
            if matches!(s[i], '-' | '/' | '\u{200b}') || s[i] as u32 >= 0x2e80 { brk = Some((i + 1, x)) }
            i += 1;
        }
        v.push((a0, s.len(), x, false));
        let most = if one { 1 } else if self.max_lines > 0 { self.max_lines as usize } else { usize::MAX };
        let cut = v.len() > most;
        if cut { v.truncate(most) }
        if self.ellipsize > 0 && self.ellipsize < 4 && !self.edit { if let Some(l) = v.last_mut() { if cut || l.2 > max { let dots = char_width(p.face, '…', p.size); if cut { l.1 = s.len().min(l.1) } let mut lw: f32 = widths[l.0..l.1].iter().sum(); while l.1 > l.0 && lw + dots > max { l.1 -= 1; lw -= widths[l.1] } while l.1 > l.0 && s[l.1 - 1] == ' ' { l.1 -= 1; lw -= widths[l.1] } l.2 = lw + dots; l.3 = true } } }
        Lines { w: v.iter().map(|l| l.2).fold(0.0, f32::max), v, lh, base: (-a + (lh - (d - a)) / 2.0).round() }
    }
}

pub fn is_view(vm: &Vm, r: Ref) -> bool { matches!(vm.d(r), Data::View(_)) }
/// The view behind an object. The first use gives it the kind that fits its class.
pub fn vw(vm: &mut Vm, r: Ref) -> &mut View {
    if !is_view(vm, r) { let b = vm.native_base(vm.class_of(r)); let v = super::widget::default_view(vm, b); *vm.dm(r) = Data::View(Box::new(v)) }
    match vm.dm(r) { Data::View(v) => v, _ => unreachable!() }
}
pub fn view(vm: &Vm, r: Ref) -> Option<&View> { match vm.d(r) { Data::View(v) => Some(v), _ => None } }
pub fn text(vm: &mut Vm, r: Ref) -> Option<&mut Text> { match &mut vw(vm, r).kind { Kind::Text(t) => Some(t), _ => None } }
pub fn list(vm: &mut Vm, r: Ref) -> Option<&mut List> { match &mut vw(vm, r).kind { Kind::List(l) => Some(l), _ => None } }
pub fn listener(vm: &Vm, r: Ref, n: &str) -> Ref { view(vm, r).and_then(|v| v.on.iter().find(|x| x.0 == n)).map_or(0, |x| x.1) }

pub const EXACT: i32 = 1 << 30; pub const MOST: i32 = i32::MIN;
pub fn spec(mode: i32, size: i32) -> i32 { mode | size.clamp(0, (1 << 30) - 1) }
pub fn mode(s: i32) -> i32 { s & (3 << 30) }
pub fn size_of(s: i32) -> i32 { s & !(3 << 30) }
/// The size for a view that wants `want`, within a spec.
pub fn resolve(want: i32, s: i32) -> i32 { match mode(s) { EXACT => size_of(s), MOST => want.min(size_of(s)), _ => want } }
pub fn child_spec(s: i32, used: i32, dim: i32) -> i32 { let n = (size_of(s) - used).max(0); match (mode(s), dim) { (_, d) if d >= 0 => spec(EXACT, d), (EXACT, -1) => spec(EXACT, n), (EXACT, _) | (MOST, _) => spec(MOST, n), _ => spec(0, n) } }
pub fn gravity_box(g: i32, b: R4, w: i32, h: i32) -> R4 {
    let (bw, bh) = (b.2 - b.0, b.3 - b.1);
    let (l, w) = match g & 7 { 7 => (b.0, bw), 5 => (b.2 - w, w), 1 => (b.0 + (bw - w) / 2, w), _ => (b.0, w) };
    let (t, h) = match g & 0x70 { 0x70 => (b.1, bh), 0x50 => (b.3 - h, h), 0x10 => (b.1 + (bh - h) / 2, h), _ => (b.1, h) };
    (l, t, l + w, t + h)
}

/// A child's layout parameters as numbers.
#[derive(Clone, Copy, Debug, Default)]
pub struct Lp { pub w: i32, pub h: i32, pub m: R4, pub g: i32, pub weight: f32 }
pub fn geti(vm: &Vm, lp: Ref, n: &str) -> i32 { vm.get(lp, n) as i32 }
pub fn lp(vm: &Vm, r: Ref) -> Lp { let p = view(vm, r).map_or(0, |v| v.lp); if p == 0 { return Lp { w: -2, h: -2, g: -1, ..Default::default() } } let g = if vm.slot(p, "gravity") == usize::MAX { -1 } else { geti(vm, p, "gravity") }; Lp { w: geti(vm, p, "width"), h: geti(vm, p, "height"), m: (geti(vm, p, "leftMargin"), geti(vm, p, "topMargin"), geti(vm, p, "rightMargin"), geti(vm, p, "bottomMargin")), g, weight: f32::from_bits(vm.get(p, "weight") as u32) } }
fn shown_kids(vm: &mut Vm, r: Ref) -> Vec<Ref> { vw(vm, r).kids.clone().into_iter().filter(|k| vw(vm, *k).vis != 8).collect() }

// ---- measuring -----------------------------------------------------------------------------

pub fn measure(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Done {
    if r == 0 { return Ok(()) }
    vw(vm, r);
    if let Some(m) = vm.overrides(r, "onMeasure(II)V") { vm.invoke(&m, &[r as u64, ws as u32 as u64, hs as u32 as u64])?; Ok(()) } else { on_measure(vm, r, ws, hs) }
}
pub fn measure_child(vm: &mut Vm, k: Ref, ws: i32, used_w: i32, hs: i32, used_h: i32) -> Done { let p = lp(vm, k); measure(vm, k, child_spec(ws, used_w + p.m.0 + p.m.2, p.w), child_spec(hs, used_h + p.m.1 + p.m.3, p.h)) }
fn set_size(vm: &mut Vm, r: Ref, w: i32, h: i32) { let v = vw(vm, r); v.mw = w; v.mh = h }
/// The least size, from minWidth and the background.
fn least(vm: &mut Vm, r: Ref) -> (i32, i32) { let (w, h, bg) = { let v = vw(vm, r); (v.min_w, v.min_h, v.bg) }; let s = if bg == 0 { (0, 0) } else { dr::size(vm, bg) }; (w.max(s.0), h.max(s.1)) }
fn finish(vm: &mut Vm, r: Ref, w: i32, h: i32, ws: i32, hs: i32) { let m = least(vm, r); set_size(vm, r, resolve(w.max(m.0), ws), resolve(h.max(m.1), hs)) }

/// What a View does when it is asked to measure itself.
pub fn on_measure(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Done {
    let pad = vw(vm, r).pad;
    let (pw, ph) = (pad.0 + pad.2, pad.1 + pad.3);
    match &vw(vm, r).kind {
        Kind::Plain | Kind::Surface(_) => { let m = least(vm, r); let f = |s, d| if mode(s) == 0 { d } else { size_of(s) }; set_size(vm, r, f(ws, m.0), f(hs, m.1)) }
        Kind::Frame | Kind::Coordinator | Kind::Drawer { .. } => {
            let co = matches!(vw(vm, r).kind, Kind::Coordinator);
            let (mut w, mut h, mut again) = (0, 0, vec![]);
            let mut bar = 0;
            for k in shown_kids(vm, r) {
                // Content under an app bar is that much shorter.
                let used = if co && scrolls_under_bar(vm, k) { bar } else { 0 };
                measure_child(vm, k, ws, pw, hs, ph + used)?;
                let p = lp(vm, k);
                if co && used == 0 && super::widget::is_app_bar(vm, k) { bar = vw(vm, k).mh }
                let v = vw(vm, k);
                w = w.max(v.mw + p.m.0 + p.m.2);
                h = h.max(v.mh + p.m.1 + p.m.3 + used);
                if (mode(ws) != EXACT && p.w == -1) || (mode(hs) != EXACT && p.h == -1) { again.push(k) }
            }
            finish(vm, r, w + pw, h + ph, ws, hs);
            let (mw, mh) = { let v = vw(vm, r); (v.mw, v.mh) };
            for k in again { let p = lp(vm, k); let a = if p.w == -1 { spec(EXACT, mw - pw - p.m.0 - p.m.2) } else { child_spec(ws, pw + p.m.0 + p.m.2, p.w) }; let b = if p.h == -1 { spec(EXACT, mh - ph - p.m.1 - p.m.3) } else { child_spec(hs, ph + p.m.1 + p.m.3, p.h) }; measure(vm, k, a, b)? }
        }
        Kind::Linear { down, sum, .. } => { let (d, s) = (*down, *sum); linear(vm, r, ws, hs, d, s)? }
        Kind::Relative { .. } => relative(vm, r, ws, hs)?,
        Kind::Constraint => super::constraint::measure(vm, r, ws, hs)?,
        Kind::Grid { .. } => super::grid::measure_grid(vm, r, ws, hs)?,
        Kind::Table { .. } => super::grid::measure_table(vm, r, ws, hs)?,
        Kind::Flow { one, .. } => {
            let one = *one;
            for k in shown_kids(vm, r) { measure_child(vm, k, if one { spec(0, 0) } else { ws }, pw, hs, ph)? }
            let (_, w, h) = super::material::flow(vm, r, if mode(ws) == 0 || one { i32::MAX / 2 } else { size_of(ws) });
            finish(vm, r, w, h, ws, hs)
        }
        Kind::Scroll { across, fill } => {
            let (across, fill) = (*across, *fill);
            let (mut w, mut h) = (0, 0);
            if let Some(k) = shown_kids(vm, r).first().copied() {
                let p = lp(vm, k);
                let (mx, my) = (p.m.0 + p.m.2 + pw, p.m.1 + p.m.3 + ph);
                let (a, b) = if across { (spec(0, size_of(ws)), child_spec(hs, my, p.h)) } else { (child_spec(ws, mx, p.w), spec(0, size_of(hs))) };
                measure(vm, k, a, b)?;
                if fill { let v = vw(vm, k); if across && mode(ws) != 0 && v.mw < size_of(ws) - mx { measure(vm, k, spec(EXACT, size_of(ws) - mx), b)? } else if !across && mode(hs) != 0 && v.mh < size_of(hs) - my { measure(vm, k, a, spec(EXACT, size_of(hs) - my))? } }
                let v = vw(vm, k);
                (w, h) = (v.mw + mx, v.mh + my);
            }
            finish(vm, r, w, h, ws, hs)
        }
        Kind::List(_) => super::list::measure(vm, r, ws, hs)?,
        Kind::Pager { .. } => { let f = |s| if mode(s) == 0 { 0 } else { size_of(s) }; set_size(vm, r, f(ws), f(hs)); super::list::pager_measure(vm, r)?; if mode(hs) != EXACT { let h = vw(vm, r).kids.clone().into_iter().map(|k| vw(vm, k).mh).max().unwrap_or(0); let v = vw(vm, r); v.mh = resolve(h, hs) } }
        Kind::Text(_) => measure_text(vm, r, ws, hs),
        Kind::Image(i) => {
            let (d, adjust, mxw, mxh) = (i.d, i.adjust, i.max_w, i.max_h);
            let s = if d == 0 { (0, 0) } else { dr::size(vm, d) };
            let (dw, dh) = (s.0.max(0), s.1.max(0));
            let lim = |v: i32, m: i32| if m > 0 { v.min(m) } else { v };
            finish(vm, r, lim(dw + pw, mxw), lim(dh + ph, mxh), ws, hs);
            if adjust && dw > 0 && dh > 0 { let v = vw(vm, r); let k = dw as f32 / dh as f32; if mode(hs) != EXACT { v.mh = resolve(lim(((v.mw - pw) as f32 / k) as i32 + ph, mxh), hs) } if mode(ws) != EXACT { v.mw = resolve(lim(((v.mh - ph) as f32 * k) as i32 + pw, mxw), ws) } }
        }
        Kind::Bar(b) => {
            let (wide, seek, stars, d) = (b.wide, b.seek, b.stars, b.d);
            let u = vm.ui.density;
            let px = |v: f32| (v * u) as i32;
            let ds = if d != 0 { dr::size(vm, d) } else { (-1, -1) };
            let (w, h) = if stars > 0 { (stars * px(40.0), px(40.0)) } else if seek { (px(120.0), px(32.0)) } else if wide { (px(120.0), if ds.1 > 0 { ds.1 } else { px(16.0) }) } else { (px(48.0), px(48.0)) };
            finish(vm, r, w + pw, h + ph, ws, hs)
        }
        Kind::Spinner { .. } => {
            super::list::spinner_view(vm, r)?;
            let arrow = (28.0 * vm.ui.density) as i32;
            let (mut w, mut h) = (0, 0);
            if let Some(k) = vw(vm, r).kids.first().copied() { let hs2 = if mode(hs) == EXACT { spec(MOST, size_of(hs) - ph) } else { child_spec(hs, ph, -2) }; measure(vm, k, if mode(ws) == EXACT { spec(EXACT, size_of(ws) - pw - arrow) } else { spec(MOST, size_of(ws) - pw - arrow) }, hs2)?; let v = vw(vm, k); (w, h) = (v.mw, v.mh) }
            finish(vm, r, w + pw + arrow, h + ph, ws, hs)
        }
    }
    Ok(())
}
pub fn scrolls_under_bar(vm: &Vm, k: Ref) -> bool { let p = view(vm, k).map_or(0, |v| v.lp); p != 0 && vm.get(p, "under") != 0 }

fn measure_text(vm: &mut Vm, r: Ref, ws: i32, hs: i32) {
    let den = vm.ui.density;
    let m = text_marks(vm, r);
    let v = vw(vm, r);
    let (pw, ph) = (v.pad.0 + v.pad.2 + m.0 + m.2, v.pad.1 + v.pad.3 + m.1 + m.3);
    let min = m.4;
    let Kind::Text(t) = &mut v.kind else { return };
    let mut room = if mode(ws) == 0 { 0 } else { (size_of(ws) - pw).max(1) };
    if t.max_w > 0 && (room == 0 || room > t.max_w - pw) { room = (t.max_w - pw).max(1) }
    let l = t.layout(room);
    let mut n = l.v.len() as i32;
    if t.lines > 0 { n = t.lines }
    if t.min_lines > n { n = t.min_lines }
    if t.max_lines > 0 && n > t.max_lines { n = t.max_lines }
    let mut w = l.w.ceil() as i32 + if t.edit { (2.0 * den) as i32 } else { 0 };
    if t.ems > 0 { w = w.max((t.ems as f32 * t.size * 0.6) as i32) }
    let mut h = ((n as f32 * l.lh).ceil() as i32).max(min);
    if t.max_h > 0 { h = h.min(t.max_h - ph) }
    finish(vm, r, w + pw, h + ph, ws, hs);
    // Now that the width is known, the lines may be longer than first thought.
    let v = vw(vm, r);
    let (mw, exact) = (v.mw, mode(hs) == EXACT);
    if let Kind::Text(t) = &mut v.kind { let k = t.layout((mw - pw).max(1)); if k.v.len() as i32 > n && t.lines == 0 && !exact && t.max_lines == 0 { let h = (k.v.len() as f32 * k.lh).ceil() as i32 + ph; v.mh = resolve(h.max(v.min_h), hs) } }
}
/// Room taken by check marks and the drawables around a text, and the height they need.
fn text_marks(vm: &mut Vm, r: Ref) -> (i32, i32, i32, i32, i32) {
    let den = vm.ui.density;
    let (around, gap, check, mark) = match &vw(vm, r).kind { Kind::Text(t) => (t.around, t.around_pad, t.check, t.mark), _ => return (0, 0, 0, 0, 0) };
    let mut o = [0; 4];
    let mut min = 0;
    for (i, d) in around.iter().enumerate() { if *d != 0 { let b = dr::dw(vm, *d).bounds; let s = if b.2 > b.0 { (b.2 - b.0, b.3 - b.1) } else { dr::size(vm, *d) }; o[i] = if i % 2 == 0 { s.0 } else { s.1 }.max(0) + gap; if i % 2 == 0 { min = min.max(s.1) } } }
    match check { 1 | 2 => { let s = if mark != 0 { dr::size(vm, mark) } else { ((32.0 * den) as i32, (32.0 * den) as i32) }; o[0] += s.0.max(0); min = min.max(s.1) } 3 => { o[2] += (52.0 * den) as i32; min = min.max((28.0 * den) as i32) } _ => {} }
    (o[0], o[1], o[2], o[3], min)
}

fn linear(vm: &mut Vm, r: Ref, ws: i32, hs: i32, down: bool, sum: f32) -> Done {
    let pad = vw(vm, r).pad;
    let (pw, ph) = (pad.0 + pad.2, pad.1 + pad.3);
    let kids = shown_kids(vm, r);
    let main = if down { hs } else { ws };
    let (mut total, mut cross, mut weights) = (0, 0, 0.0);
    let gaps = divider_size(vm, r, down) * dividers(vm, r, kids.len());
    total += gaps;
    for k in &kids {
        let p = lp(vm, *k);
        let (along, m) = if down { (p.h, p.m.1 + p.m.3) } else { (p.w, p.m.0 + p.m.2) };
        total += m;
        if p.weight > 0.0 { weights += p.weight; if along == 0 && mode(main) == EXACT { continue } }
        if along == 0 && p.weight > 0.0 {
            // It will be stretched, but must first say how large it is.
            let (a, b) = if down { (child_spec(ws, pw + p.m.0 + p.m.2, p.w), child_spec(hs, total + ph, -2)) } else { (child_spec(ws, total + pw, -2), child_spec(hs, ph + p.m.1 + p.m.3, p.h)) };
            measure(vm, *k, a, b)?
        } else if down { measure_child(vm, *k, ws, pw, hs, ph + if weights > 0.0 { 0 } else { total - m })? } else { measure_child(vm, *k, ws, pw + if weights > 0.0 { 0 } else { total - m }, hs, ph)? }
        let v = vw(vm, *k);
        total += if down { v.mh } else { v.mw };
        cross = cross.max(if down { v.mw + p.m.0 + p.m.2 } else { v.mh + p.m.1 + p.m.3 });
    }
    let least = least(vm, r);
    let (pm, lm) = if down { (ph, least.1) } else { (pw, least.0) };
    let size = resolve((total + pm).max(lm), main);
    let mut left = size - pm - total;
    if weights > 0.0 && (left != 0 || mode(main) == EXACT) {
        let mut sum = if sum > 0.0 { sum } else { weights };
        total = gaps;
        cross = 0;
        for k in &kids {
            let p = lp(vm, *k);
            let along = if down { p.h } else { p.w };
            if p.weight > 0.0 {
                let share = (p.weight / sum * left as f32) as i32;
                left -= share;
                sum -= p.weight;
                let v = vw(vm, *k);
                let base = if along == 0 && mode(main) == EXACT { 0 } else if down { v.mh } else { v.mw };
                let n = spec(EXACT, (base + share).max(0));
                let (a, b) = if down { (child_spec(ws, pw + p.m.0 + p.m.2, p.w), n) } else { (n, child_spec(hs, ph + p.m.1 + p.m.3, p.h)) };
                measure(vm, *k, a, b)?
            }
            let v = vw(vm, *k);
            total += if down { v.mh + p.m.1 + p.m.3 } else { v.mw + p.m.0 + p.m.2 };
            cross = cross.max(if down { v.mw + p.m.0 + p.m.2 } else { v.mh + p.m.1 + p.m.3 });
        }
    }
    let (w, h) = if down { (cross + pw, total + ph) } else { (total + pw, cross + ph) };
    let (mw, mh) = if down { (resolve(w.max(least.0), ws), size) } else { (size, resolve(h.max(least.1), hs)) };
    let v = vw(vm, r);
    (v.mw, v.mh) = (mw, mh);
    // Children as wide as the parent, when the parent's width came from the children.
    for k in kids {
        let p = lp(vm, k);
        if down && p.w == -1 && mode(ws) != EXACT { let h = vw(vm, k).mh; measure(vm, k, spec(EXACT, mw - pw - p.m.0 - p.m.2), spec(EXACT, h))? }
        if !down && p.h == -1 && mode(hs) != EXACT { let w = vw(vm, k).mw; measure(vm, k, spec(EXACT, w), spec(EXACT, mh - ph - p.m.1 - p.m.3))? }
    }
    Ok(())
}
fn dividers(vm: &mut Vm, r: Ref, n: usize) -> i32 { match vw(vm, r).kind { Kind::Linear { show, .. } if n > 0 => (show & 1) + (if show & 2 != 0 { n as i32 - 1 } else { 0 }) + (show >> 2 & 1), _ => 0 } }
fn divider_size(vm: &mut Vm, r: Ref, down: bool) -> i32 { let d = match vw(vm, r).kind { Kind::Linear { divider, show, .. } if show != 0 => divider, _ => 0 }; if d == 0 { 0 } else { let s = dr::size(vm, d); (if down { s.1 } else { s.0 }).max(0) } }

/// The rules of a RelativeLayout child, by their numbers in Java.
fn rules(vm: &Vm, k: Ref) -> Vec<i32> { let p = view(vm, k).map_or(0, |v| v.lp); let r = vm.get(p, "rules") as Ref; match vm.d(r) { Data::Ints(v) => { let mut v = v.clone(); v.resize(22, 0); for (s, a) in [(16, 0), (17, 1), (18, 5), (19, 7), (20, 9), (21, 11)] { if v[s] != 0 { v[a] = v[s] } } v } _ => vec![0; 22] } }
fn relative(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Done {
    let pad = vw(vm, r).pad;
    let kids = shown_kids(vm, r);
    let ids: Vec<i32> = kids.iter().map(|k| vw(vm, *k).id).collect();
    let rs: Vec<Vec<i32>> = kids.iter().map(|k| rules(vm, *k)).collect();
    let dep = |i: usize, n: usize| -> Option<usize> { let t = rs[i][n]; if t == 0 || t == -1 { None } else { ids.iter().position(|x| *x == t) } };
    // A child comes after everything it refers to.
    let order = |which: &[usize]| { let (mut o, mut seen) = (vec![], vec![0u8; kids.len()]); fn go(i: usize, which: &[usize], dep: &dyn Fn(usize, usize) -> Option<usize>, seen: &mut [u8], o: &mut Vec<usize>) { if seen[i] != 0 { return } seen[i] = 1; for w in which { if let Some(d) = dep(i, *w) { go(d, which, dep, seen, o) } } o.push(i) } for i in 0..kids.len() { go(i, which, &dep, &mut seen, &mut o) } o };
    let (oh, ov) = (order(&[0, 1, 5, 7]), order(&[2, 3, 4, 6, 8]));
    let (wrap_w, wrap_h) = (mode(ws) != EXACT, mode(hs) != EXACT);
    let (mut w, mut h) = (if mode(ws) == 0 { 1 << 20 } else { size_of(ws) }, if mode(hs) == 0 { 1 << 20 } else { size_of(hs) });
    for round in 0..2 {
        const NO: i32 = i32::MIN;
        let mut b = vec![(NO, NO, NO, NO); kids.len()];
        for &i in &oh {
            let (p, q) = (lp(vm, kids[i]), &rs[i]);
            let e = &mut (NO, NO);
            if let Some(d) = dep(i, 0) { e.1 = b[d].0 - lp(vm, kids[d]).m.0 - p.m.2 }
            if let Some(d) = dep(i, 1) { e.0 = b[d].2 + lp(vm, kids[d]).m.2 + p.m.0 }
            if let Some(d) = dep(i, 5) { e.0 = b[d].0 + p.m.0 }
            if let Some(d) = dep(i, 7) { e.1 = b[d].2 - p.m.2 }
            if q[9] != 0 { e.0 = pad.0 + p.m.0 }
            if q[11] != 0 && (!wrap_w || round == 1) { e.1 = w - pad.2 - p.m.2 }
            (b[i].0, b[i].2) = *e;
            let a = rel_spec(b[i].0, b[i].2, p.w, p.m.0 + pad.0, p.m.2 + pad.2, w, mode(ws) == 0 && round == 0);
            measure(vm, kids[i], a, if mode(hs) == 0 { spec(0, 0) } else { spec(if p.h == -1 && !wrap_h { EXACT } else { MOST }, if p.h >= 0 { p.h } else { (h - pad.1 - pad.3 - p.m.1 - p.m.3).max(0) }) })?;
            let cw = vw(vm, kids[i]).mw;
            let e = &mut b[i];
            if e.0 == NO && e.2 == NO { e.0 = if q[13] != 0 || q[14] != 0 { if wrap_w && round == 0 { pad.0 + p.m.0 } else { (w - cw) / 2 } } else { pad.0 + p.m.0 } }
            if e.0 == NO { e.0 = e.2 - cw } else if e.2 == NO { e.2 = e.0 + cw }
        }
        for &i in &ov {
            let (p, q) = (lp(vm, kids[i]), &rs[i]);
            let e = &mut (NO, NO);
            if let Some(d) = dep(i, 2) { e.1 = b[d].1 - lp(vm, kids[d]).m.1 - p.m.3 }
            if let Some(d) = dep(i, 3) { e.0 = b[d].3 + lp(vm, kids[d]).m.3 + p.m.1 }
            if let Some(d) = dep(i, 6) { e.0 = b[d].1 + p.m.1 }
            if let Some(d) = dep(i, 8) { e.1 = b[d].3 - p.m.3 }
            if q[10] != 0 { e.0 = pad.1 + p.m.1 }
            if q[12] != 0 && (!wrap_h || round == 1) { e.1 = h - pad.3 - p.m.3 }
            let a = rel_spec(e.0, e.1, p.h, p.m.1 + pad.1, p.m.3 + pad.3, h, mode(hs) == 0 && round == 0);
            let cw = b[i].2 - b[i].0;
            measure(vm, kids[i], spec(EXACT, cw), a)?;
            let ch = vw(vm, kids[i]).mh;
            let (mut t, mut bt) = *e;
            if let Some(d) = dep(i, 4) { let f = baseline(vm, kids[d]) - baseline(vm, kids[i]); t = b[d].1 + f; bt = NO }
            if t == NO && bt == NO { t = if q[13] != 0 || q[15] != 0 { if wrap_h && round == 0 { pad.1 + p.m.1 } else { (h - ch) / 2 } } else { pad.1 + p.m.1 } }
            if t == NO { t = bt - ch } else if bt == NO { bt = t + ch }
            (b[i].1, b[i].3) = (t, bt);
        }
        for (i, k) in kids.iter().enumerate() { let v = vw(vm, *k); (v.l, v.t, v.r, v.b) = b[i] }
        if round == 1 || (!wrap_w && !wrap_h) { break }
        let m = least(vm, r);
        let ext = |f: &dyn Fn(&Vm, usize) -> i32, vm: &Vm| (0..kids.len()).map(|i| f(vm, i)).max().unwrap_or(0);
        if wrap_w { w = resolve((ext(&|vm, i| b[i].2 + lp(vm, kids[i]).m.2, vm) + pad.2).max(m.0), ws) }
        if wrap_h { h = resolve((ext(&|vm, i| b[i].3 + lp(vm, kids[i]).m.3, vm) + pad.3).max(m.1), hs) }
    }
    set_size(vm, r, w, h);
    Ok(())
}
fn rel_spec(a: i32, b: i32, dim: i32, before: i32, after: i32, size: i32, free: bool) -> i32 {
    const NO: i32 = i32::MIN;
    if a != NO && b != NO { return spec(EXACT, b - a) }
    if dim >= 0 { return spec(EXACT, dim) }
    let room = (if b != NO { b } else { size - after }) - if a != NO { a } else { before };
    if free { spec(0, 0) } else { spec(if dim == -1 { EXACT } else { MOST }, room.max(0)) }
}
pub fn baseline(vm: &mut Vm, r: Ref) -> i32 { let m = text_marks(vm, r); let v = vw(vm, r); let (pad, mw, mh) = (v.pad, v.mw, v.mh); match &mut v.kind { Kind::Text(t) => { let l = t.layout((mw - pad.0 - pad.2 - m.0 - m.2).max(1)); let room = mh - pad.1 - pad.3 - m.1 - m.3; let th = l.v.len() as f32 * l.lh; pad.1 + m.1 + l.base as i32 + if t.gravity & 0x70 == 0x10 { ((room as f32 - th) / 2.0).max(0.0) as i32 } else { 0 } } _ => mh } }

// ---- placing -------------------------------------------------------------------------------

pub fn layout(vm: &mut Vm, r: Ref, l: i32, t: i32, rt: i32, b: i32) -> Done {
    let v = vw(vm, r);
    let old = (v.w(), v.h());
    let first = std::mem::replace(&mut v.fresh, false);
    let moved = (v.l, v.t, v.r, v.b) != (l, t, rt, b);
    (v.l, v.t, v.r, v.b) = (l, t, rt, b);
    let new = (rt - l, b - t);
    if (old != new || first) && vm.overrides(r, "onSizeChanged(IIII)V").is_some() { vm.call(r, "onSizeChanged(IIII)V", &[new.0, new.1, if first { 0 } else { old.0 }, if first { 0 } else { old.1 }].map(|x| x as u32 as u64))?; }
    if old != new { if let Kind::Surface(_) = vw(vm, r).kind { super::app::surface_changed(vm, r)? } }
    let c = moved || first;
    if let Some(m) = vm.overrides(r, "onLayout(ZIIII)V") { vm.invoke(&m, &[r as u64, c as u64, l as u32 as u64, t as u32 as u64, rt as u32 as u64, b as u32 as u64])?; } else { on_layout(vm, r)? }
    if c && listener(vm, r, "layoutchange") != 0 { let a: Vec<u64> = std::iter::once(r as u64).chain([l, t, rt, b, 0, 0, old.0, old.1].map(|x| x as u32 as u64)).collect(); let o = listener(vm, r, "layoutchange"); vm.call(o, "onLayoutChange(Landroid/view/View;IIIIIIII)V", &a)?; }
    Ok(())
}
/// Give a child its measured size at a place.
fn put(vm: &mut Vm, k: Ref, x: i32, y: i32) -> Done { let v = vw(vm, k); let (w, h) = (v.mw, v.mh); layout(vm, k, x, y, x + w, y + h) }

pub fn on_layout(vm: &mut Vm, r: Ref) -> Done {
    let v = vw(vm, r);
    let (w, h, pad) = (v.w(), v.h(), v.pad);
    match &v.kind {
        Kind::Frame | Kind::Coordinator => {
            let co = matches!(v.kind, Kind::Coordinator);
            let mut bar = 0;
            let kids = shown_kids(vm, r);
            for k in &kids {
                let p = lp(vm, *k);
                let v = vw(vm, *k);
                let top = if co && p.g <= 0 { 0 } else { 0 };
                let _ = top;
                let g = if p.g <= 0 { 0x33 } else { p.g };
                let b = gravity_box(g & !0x44 | (g & 7 == 7) as i32 * 7 & 0, (pad.0 + p.m.0, pad.1 + p.m.1, w - pad.2 - p.m.2, h - pad.3 - p.m.3), v.mw, v.mh);
                let (mut x, mut y) = (b.0, b.1);
                (x, y) = place(g, (pad.0 + p.m.0, pad.1 + p.m.1, w - pad.2 - p.m.2, h - pad.3 - p.m.3), v.mw, v.mh, (x, y));
                if co { if super::widget::is_app_bar(vm, *k) { bar = vw(vm, *k).mh } else if scrolls_under_bar(vm, *k) { y += bar } else if let Some(a) = anchor(vm, *k, &kids) { let q = vw(vm, a); let (al, at, ar, ab) = (q.l, q.t, q.r, q.b); let q = vw(vm, *k).lp; let ag = geti(vm, q, "anchorGravity"); let v = vw(vm, *k); let e = |lo: i32, hi: i32, n: i32, g: i32, end: i32, mid: i32| if g == end { hi - n / 2 } else if g == mid { (lo + hi - n) / 2 } else { lo - n / 2 }; x = e(al, ar, v.mw, ag & 7, 5, 1).min(w - v.mw - p.m.2); y = e(at, ab, v.mh, ag & 0x70, 0x50, 0x10) } }
                put(vm, *k, x, y)?
            }
        }
        Kind::Drawer { open, .. } => { let open = *open; for k in shown_kids(vm, r) { let p = lp(vm, k); let mw = vw(vm, k).mw; let x = match p.g & 7 { _ if p.g <= 0 => p.m.0, 5 => if open { w - mw } else { w }, _ => if open { 0 } else { -mw } }; put(vm, k, x, p.m.1)? } }
        Kind::Linear { down, gravity, .. } => {
            let (down, g) = (*down, *gravity);
            let kids = shown_kids(vm, r);
            let (gap, show) = (divider_size(vm, r, down), match vw(vm, r).kind { Kind::Linear { show, .. } => show, _ => 0 });
            let mut total = gap * dividers(vm, r, kids.len());
            for k in &kids { let p = lp(vm, *k); let v = vw(vm, *k); total += if down { v.mh + p.m.1 + p.m.3 } else { v.mw + p.m.0 + p.m.2 } }
            let mut at = if down { match g & 0x70 { 0x50 => h - pad.3 - total, 0x10 => pad.1 + (h - pad.1 - pad.3 - total) / 2, _ => pad.1 } } else { match g & 7 { 5 => w - pad.2 - total, 1 => pad.0 + (w - pad.0 - pad.2 - total) / 2, _ => pad.0 } };
            if show & 1 != 0 { at += gap }
            // Texts in a row stand on one line.
            let mut base = 0;
            if !down { for k in &kids { let p = lp(vm, *k); let kg = if p.g > 0 { p.g } else { g }; if p.h != -1 && matches!(kg & 0x70, 0x30 | 0) && matches!(vw(vm, *k).kind, Kind::Text(_)) { base = base.max(baseline(vm, *k) + p.m.1) } } }
            for k in kids {
                let p = lp(vm, k);
                let kg = if p.g > 0 { p.g } else { g };
                let v = vw(vm, k);
                let (mw, mh, tx) = (v.mw, v.mh, matches!(v.kind, Kind::Text(_)));
                if down {
                    let x = match kg & 7 { 1 => pad.0 + (w - pad.0 - pad.2 - mw) / 2 + (p.m.0 - p.m.2) / 2, 5 => w - pad.2 - mw - p.m.2, _ => pad.0 + p.m.0 };
                    at += p.m.1;
                    put(vm, k, x, at)?;
                    at += mh + p.m.3 + if show & 2 != 0 { gap } else { 0 };
                } else {
                    let mut y = match kg & 0x70 { 0x10 => pad.1 + (h - pad.1 - pad.3 - mh) / 2 + (p.m.1 - p.m.3) / 2, 0x50 => h - pad.3 - mh - p.m.3, _ => pad.1 + p.m.1 };
                    if base > 0 && tx && p.h != -1 && matches!(kg & 0x70, 0x30 | 0) { y = pad.1 + base - baseline(vm, k) }
                    at += p.m.0;
                    put(vm, k, at, y)?;
                    at += mw + p.m.2 + if show & 2 != 0 { gap } else { 0 };
                }
            }
        }
        Kind::Relative { .. } | Kind::Constraint | Kind::Grid { .. } | Kind::Table { .. } => for k in shown_kids(vm, r) { let v = vw(vm, k); let (l, t, rt, b) = (v.l, v.t, v.r, v.b); layout(vm, k, l, t, rt, b)? },
        Kind::Flow { .. } => { let (places, ..) = super::material::flow(vm, r, w); for (k, x, y) in places { put(vm, k, x, y)? } }
        Kind::Scroll { .. } => { if let Some(k) = shown_kids(vm, r).first().copied() { let p = lp(vm, k); put(vm, k, pad.0 + p.m.0, pad.1 + p.m.1)? } clamp_scroll(vm, r) }
        Kind::List(_) => super::list::fill(vm, r)?,
        Kind::Pager { .. } => super::list::pager_layout(vm, r)?,
        Kind::Spinner { .. } => if let Some(k) = vw(vm, r).kids.first().copied() { let mh = vw(vm, k).mh; put(vm, k, pad.0, (h - mh) / 2)? },
        // Children of a plain group that is app code are placed by the app.
        _ => {}
    }
    Ok(())
}
fn place(g: i32, b: R4, w: i32, h: i32, _: (i32, i32)) -> (i32, i32) { (match g & 7 { 1 => b.0 + (b.2 - b.0 - w) / 2, 5 => b.2 - w, _ => b.0 }, match g & 0x70 { 0x10 => b.1 + (b.3 - b.1 - h) / 2, 0x50 => b.3 - h, _ => b.1 }) }
fn anchor(vm: &mut Vm, k: Ref, kids: &[Ref]) -> Option<Ref> { let p = vw(vm, k).lp; if p == 0 { return None } let id = geti(vm, p, "anchorId"); if id == 0 { return None } kids.iter().copied().find(|x| vw(vm, *x).id == id) }

/// How far a scrolling view can go, across and down.
pub fn scroll_range(vm: &mut Vm, r: Ref) -> (i32, i32) { let v = vw(vm, r); let (w, h, pad) = (v.w(), v.h(), v.pad); let across = match v.kind { Kind::Scroll { across, .. } => across, _ => return (0, 0) }; let Some(k) = v.kids.first().copied() else { return (0, 0) }; let p = lp(vm, k); let k = vw(vm, k); if across { ((k.w() + p.m.0 + p.m.2 + pad.0 + pad.2 - w).max(0), 0) } else { (0, (k.h() + p.m.1 + p.m.3 + pad.1 + pad.3 - h).max(0)) } }
pub fn clamp_scroll(vm: &mut Vm, r: Ref) { let m = scroll_range(vm, r); let v = vw(vm, r); v.scx = v.scx.clamp(0, m.0); v.scy = v.scy.clamp(0, m.1) }

// ---- drawing -------------------------------------------------------------------------------

/// Draw a child inside its parent: move, turn, fade, then the view itself.
pub fn draw_child(vm: &mut Vm, k: Ref, canvas: Ref) -> Done {
    let v = vw(vm, k);
    if v.vis != 0 || v.alpha <= 0.0 { return Ok(()) }
    let (l, t, w, h) = (v.l as f32, v.t as f32, v.w() as f32, v.h() as f32);
    let (tx, ty, sx, sy, rot, alpha) = (v.tx, v.ty, v.sx * v.rot_y.to_radians().cos(), v.sy * v.rot_x.to_radians().cos(), v.rot, v.alpha);
    let (px, py) = v.pivot.unwrap_or((w / 2.0, h / 2.0));
    let (clip, corner, elev, outline, bg) = (v.clip, v.corner, v.elev + v.tz, v.outline, v.bg);
    let tween = super::anim::tween_of(vm, k);
    let c = vm.canvas(canvas);
    let mut d = c.borrow_mut();
    let depth = d.save();
    d.translate(l + tx, t + ty);
    if sx != 1.0 || sy != 1.0 || rot != 0.0 { d.concat(tiny_skia::Transform::from_translate(px, py).pre_rotate(rot).pre_scale(sx, sy).pre_translate(-px, -py)) }
    let mut fade = alpha;
    if let Some((m, a)) = tween { d.concat(m); fade *= a }
    let old = d.alpha;
    d.alpha *= fade;
    let turned = d.ts().kx != 0.0 || d.ts().ky != 0.0;
    // A shadow under raised views with a background.
    if elev > 0.0 && bg != 0 { drop(d); shadow(vm, k, bg, canvas, w, h, elev); d = c.borrow_mut() }
    let mut seen = true;
    if outline || corner > 0.0 { let rad = if corner > 0.0 { [corner; 4] } else { drop(d); let r = corners(vm, bg, w, h); d = c.borrow_mut(); r }; let mut s = Shape::default(); s.rrect(0.0, 0.0, w, h, rad); seen = d.clip_path(&s, false) } else if clip && !turned { seen = d.clip_rect(0.0, 0.0, w, h) } else if d.empty() { seen = false }
    drop(d);
    let r = if seen { if let Some(m) = vm.overrides(k, "draw(Landroid/graphics/Canvas;)V") { vm.invoke(&m, &[k as u64, canvas as u64]).map(|_| ()) } else { draw(vm, k, canvas) } } else { Ok(()) };
    let mut d = c.borrow_mut();
    d.alpha = old;
    d.restore_to(depth);
    r
}
fn corners(vm: &Vm, bg: Ref, w: f32, h: f32) -> [f32; 4] { match vm.d(bg) { Data::Draw(d) => match &d.kind { dr::Kind::Shape(s) if s.shape == 1 => [w.min(h) / 2.0; 4], dr::Kind::Shape(s) => s.radii, dr::Kind::Ripple { inner, .. } | dr::Kind::Inset(inner, _) => corners(vm, *inner, w, h), dr::Kind::Layers(v) => v.first().map_or([0.0; 4], |x| corners(vm, x.0, w, h)), _ => [0.0; 4] }, _ => [0.0; 4] } }
/// How far inside its view a background stays.
fn inset(vm: &Vm, bg: Ref) -> R4 { match vm.d(bg) { Data::Draw(d) => match &d.kind { dr::Kind::Ripple { inner, .. } => inset(vm, *inner), dr::Kind::Inset(_, i) => *i, _ => (0, 0, 0, 0) }, _ => (0, 0, 0, 0) } }
fn shadow(vm: &mut Vm, _k: Ref, bg: Ref, canvas: Ref, w: f32, h: f32, elev: f32) {
    if let Data::Draw(d) = vm.d(bg) { if matches!(d.kind, dr::Kind::Color(c) if c >> 24 < 250) { return } }
    let r = corners(vm, bg, w, h);
    let i = inset(vm, bg);
    let mut s = Shape::default();
    s.rrect(i.0 as f32, i.1 as f32, w - i.2 as f32, h - i.3 as f32, r);
    let e = elev.min(12.0 * vm.ui.density);
    vm.canvas(canvas).borrow_mut().soft(&s, e * 0.6, 0.0, e * 0.4, 0x30000000);
}

/// What View.draw does: background, content, children, foreground.
pub fn draw(vm: &mut Vm, r: Ref, canvas: Ref) -> Done {
    let v = vw(vm, r);
    let (bg, fg, w, h, st, sx, sy, focused) = (v.bg, v.fg, v.w(), v.h(), v.states(), v.scx, v.scy, v.focused);
    let tint = v.bg_tint.clone();
    if bg != 0 { dr::set_state(vm, bg, &st); if tint.is_some() { dr::dw(vm, bg).tint = tint } dr::draw(vm, bg, canvas, (0, 0, w, h))? }
    let c = vm.canvas(canvas);
    let depth = c.borrow_mut().save();
    if vw(vm, r).field != 0 { super::material::draw_field(vm, r, canvas)? }
    c.borrow_mut().translate(-sx as f32, -sy as f32);
    let res = (|| -> Done {
        if let Some(m) = vm.overrides(r, "onDraw(Landroid/graphics/Canvas;)V") { vm.invoke(&m, &[r as u64, canvas as u64])?; } else { on_draw(vm, r, canvas)? }
        if let Some(m) = vm.overrides(r, "dispatchDraw(Landroid/graphics/Canvas;)V") { vm.invoke(&m, &[r as u64, canvas as u64])?; } else { draw_kids(vm, r, canvas)? }
        Ok(())
    })();
    c.borrow_mut().restore_to(depth);
    res?;
    if fg != 0 { dr::set_state(vm, fg, &st); dr::draw(vm, fg, canvas, (0, 0, w, h))? }
    // On a television the focus has to be seen.
    if focused && vm.ui.keys && !matches!(vw(vm, r).kind, Kind::Text(ref t) if t.edit) && vm.overrides(r, "onDraw(Landroid/graphics/Canvas;)V").is_none() {
        let mut s = Shape::default();
        let u = vm.ui.density;
        s.rrect(u, u, w as f32 - u, h as f32 - u, [4.0 * u; 4]);
        c.borrow_mut().shape(&s, &Paint { color: vm.ui.accent, style: 1, width: 2.0 * u, ..Default::default() });
    }
    Ok(())
}
pub fn draw_kids(vm: &mut Vm, r: Ref, canvas: Ref) -> Done {
    let v = vw(vm, r);
    let (pad, w, h, sx, sy) = (v.pad, v.w(), v.h(), v.scx, v.scy);
    let mut kids = v.kids.clone();
    let scrolls = matches!(v.kind, Kind::Scroll { .. } | Kind::List(_) | Kind::Pager { .. });
    let drawer = match v.kind { Kind::Drawer { open, .. } => Some(open), _ => None };
    // Raised children are drawn last.
    if kids.iter().any(|k| view(vm, *k).is_some_and(|v| v.elev + v.tz != 0.0)) { let z = |k: &Ref| view(vm, *k).map_or(0.0, |v| v.elev + v.tz); kids.sort_by(|a, b| z(a).total_cmp(&z(b))) }
    if kids.is_empty() { return Ok(()) }
    let c = vm.canvas(canvas);
    let depth = c.borrow_mut().save();
    if scrolls { c.borrow_mut().clip_rect((sx + if pad.0 > 0 { 0 } else { pad.0 }) as f32, sy as f32, (sx + w) as f32, (sy + h) as f32); }
    let mut res = Ok(());
    for k in kids {
        if drawer == Some(true) && lp(vm, k).g > 0 { c.borrow_mut().rect(0.0, 0.0, w as f32, h as f32, &Paint::fill(0x80000000)) }
        // What is scrolled away needs no work.
        if scrolls && !matches!(vw(vm, r).kind, Kind::Scroll { .. }) { let v = vw(vm, k); if v.b < sy || v.t > sy + h || v.r < sx || v.l > sx + w { continue } }
        res = draw_child(vm, k, canvas);
        if res.is_err() { break }
    }
    c.borrow_mut().restore_to(depth);
    res
}

/// The content of the built-in widgets.
pub fn on_draw(vm: &mut Vm, r: Ref, canvas: Ref) -> Done {
    let v = vw(vm, r);
    let (w, h, pad, st) = (v.w(), v.h(), v.pad, v.states());
    let den = vm.ui.density;
    match &vw(vm, r).kind {
        Kind::Text(_) => draw_text(vm, r, canvas)?,
        Kind::Image(i) => {
            let (d, k, ts, tint, a, round) = (i.d, i.scale, i.ts, i.tint.clone(), i.alpha, i.round);
            if d == 0 { return Ok(()) }
            let s = dr::size(vm, d);
            let b = (pad.0, pad.1, w - pad.2, h - pad.3);
            let (vw_, vh) = ((b.2 - b.0) as f32, (b.3 - b.1) as f32);
            let (iw, ih) = (if s.0 > 0 { s.0 as f32 } else { vw_ }, if s.1 > 0 { s.1 as f32 } else { vh });
            dr::set_state(vm, d, &st);
            let x = dr::dw(vm, d);
            let old = (x.tint.clone(), x.alpha);
            if tint.is_some() { x.tint = tint }
            x.alpha = x.alpha * a / 255;
            let c = vm.canvas(canvas);
            let depth = c.borrow_mut().save();
            c.borrow_mut().clip_rect(b.0 as f32, b.1 as f32, b.2 as f32, b.3 as f32);
            if round > 0.0 { let mut s = Shape::default(); s.rrect(b.0 as f32, b.1 as f32, b.2 as f32, b.3 as f32, [round; 4]); c.borrow_mut().clip_path(&s, false); }
            let fit = (vw_ / iw).min(vh / ih);
            let (scale, gx, gy) = match k { 2 => (fit, 0.0, 0.0), 3 => (fit, 0.5, 0.5), 4 => (fit, 1.0, 1.0), 6 => ((vw_ / iw).max(vh / ih), 0.5, 0.5), 7 => (fit.min(1.0), 0.5, 0.5), _ => (1.0, 0.5, 0.5) };
            let res = if k == 1 { dr::draw(vm, d, canvas, b) } else if k == 0 { c.borrow_mut().translate(b.0 as f32, b.1 as f32); c.borrow_mut().concat(ts); dr::draw(vm, d, canvas, (0, 0, iw as i32, ih as i32)) } else { let (x, y) = (b.0 as f32 + (vw_ - iw * scale) * gx, b.1 as f32 + (vh - ih * scale) * gy); dr::draw(vm, d, canvas, (x.round() as i32, y.round() as i32, (x + iw * scale).round() as i32, (y + ih * scale).round() as i32)) };
            c.borrow_mut().restore_to(depth);
            let x = dr::dw(vm, d);
            (x.tint, x.alpha) = old;
            res?
        }
        Kind::Bar(b) => {
            let (min, max, val, second, spin, wide, seek, stars, d, thumb) = (b.min, b.max, b.val, b.second, b.spin, b.wide, b.seek, b.stars, b.d, b.thumb);
            let (tint, back) = (b.tint, b.back);
            let col = with_alpha(tint.unwrap_or(vm.ui.accent), if st.contains(&dr::ENABLED) { 1.0 } else { 0.4 });
            let back = back.unwrap_or(if stars > 0 { if vm.ui.dark { 0x40ffffff } else { 0x30000000 } } else { with_alpha(col, 0.25) });
            let f = ((val - min) as f32 / (max - min).max(1) as f32).clamp(0.0, 1.0);
            let f2 = ((second - min) as f32 / (max - min).max(1) as f32).clamp(0.0, 1.0);
            let t0 = vm.t0.elapsed().as_millis() as f32;
            let c = vm.canvas(canvas);
            let (cx, cy) = ((pad.0 + w - pad.2) as f32 / 2.0, (pad.1 + h - pad.3) as f32 / 2.0);
            if stars > 0 {
                let s = ((h - pad.1 - pad.3) as f32).min((w - pad.0 - pad.2) as f32 / stars as f32);
                let mut star = Shape::default();
                for i in 0..10 { let a = std::f32::consts::PI * (i as f32 / 5.0 - 0.5); let q = if i % 2 == 0 { 0.42 } else { 0.18 }; let p = (0.5 + q * a.cos(), 0.52 + q * a.sin()); star.segs.push(if i == 0 { Seg::M(p.0, p.1) } else { Seg::L(p.0, p.1) }) }
                star.segs.push(Seg::Z);
                let full = f * stars as f32;
                let mut c = c.borrow_mut();
                for i in 0..stars { c.save(); c.translate(pad.0 as f32 + i as f32 * s, cy - s / 2.0); c.concat(tiny_skia::Transform::from_scale(s, s)); c.shape(&star, &Paint::fill(back)); c.clip_rect(0.0, 0.0, (full - i as f32).clamp(0.0, 1.0), 1.0); if full > i as f32 { c.shape(&star, &Paint::fill(col)) } c.restore() }
            } else if wide {
                let (l, rt) = (pad.0 as f32 + if seek { 10.0 * den } else { 0.0 }, (w - pad.2) as f32 - if seek { 10.0 * den } else { 0.0 });
                if d != 0 && !spin { let hh = dr::size(vm, d).1; let (t, b) = if hh > 0 && seek { (cy as i32 - hh / 2, cy as i32 + hh / 2) } else { (pad.1, h - pad.3) }; layers_level(vm, d, (f * 10000.0) as i32, (f2 * 10000.0) as i32); dr::draw(vm, d, canvas, (l as i32, t, rt as i32, b))? }
                else {
                    let t = (if seek { 1.5 } else { 2.0 }) * den;
                    let mut c = c.borrow_mut();
                    let mut bar = |a: f32, b: f32, col: u32| { let mut s = Shape::default(); s.rrect(a, cy - t, b.max(a), cy + t, [t; 4]); c.shape(&s, &Paint::fill(col)) };
                    bar(l, rt, back);
                    if spin { let p = (t0 / 1600.0).fract() * 1.4 - 0.4; bar(l + (rt - l) * p.max(0.0), l + (rt - l) * (p + 0.4).min(1.0), col) } else { if f2 > f { bar(l, l + (rt - l) * f2, with_alpha(col, 0.4)) } bar(l, l + (rt - l) * f, col) }
                }
                if seek { let x = l + (rt - l) * f; if thumb != 0 { let s = dr::size(vm, thumb); let (tw, th) = (s.0.max(1), s.1.max(1)); dr::set_state(vm, thumb, &st); dr::draw(vm, thumb, canvas, (x as i32 - tw / 2, cy as i32 - th / 2, x as i32 + tw / 2, cy as i32 + th / 2))? } else { let q = if st.contains(&dr::PRESSED) { 9.0 } else { 7.0 } * den; let mut s = Shape::default(); s.oval(x - q, cy - q, x + q, cy + q); c.borrow_mut().shape(&s, &Paint::fill(col)) } }
                if spin { vm.ui.moving = true }
            } else {
                let q = ((w - pad.0 - pad.2).min(h - pad.1 - pad.3)) as f32 / 2.0 * 0.8;
                let line = (q * 0.2).max(1.5);
                let mut s = Shape::default();
                let (a, sweep) = if spin { (t0 / 1400.0 * 360.0 % 360.0 + 60.0 * (t0 / 700.0).sin(), 150.0 + 110.0 * (t0 / 500.0).sin()) } else { (-90.0, 360.0 * f) };
                s.arc(cx - q, cy - q, cx + q, cy + q, a, sweep, false);
                c.borrow_mut().shape(&s, &Paint { color: col, style: 1, width: line, cap: 1, ..Default::default() });
                if spin { vm.ui.moving = true }
            }
        }
        Kind::Linear { divider, show, down, .. } if *divider != 0 && *show != 0 => {
            let (d, show, down) = (*divider, *show, *down);
            let s = dr::size(vm, d);
            let kids = shown_kids(vm, r);
            for (i, k) in kids.iter().enumerate() {
                let p = lp(vm, *k);
                let v = vw(vm, *k);
                let (l, t, rt, b) = (v.l, v.t, v.r, v.b);
                if (i == 0 && show & 1 != 0) || (i > 0 && show & 2 != 0) { let q = if down { (pad.0, t - p.m.1 - s.1, w - pad.2, t - p.m.1) } else { (l - p.m.0 - s.0, pad.1, l - p.m.0, h - pad.3) }; dr::draw(vm, d, canvas, q)? }
                if i + 1 == kids.len() && show & 4 != 0 { let q = if down { (pad.0, b + p.m.3, w - pad.2, b + p.m.3 + s.1) } else { (rt + p.m.2, pad.1, rt + p.m.2 + s.0, h - pad.3) }; dr::draw(vm, d, canvas, q)? }
            }
        }
        Kind::List(_) => super::list::decorate(vm, r, canvas)?,
        Kind::Spinner { .. } => { let s = (24.0 * den) as i32; let d = vm.ui.mark(2); let d = if d == 0 { let x = dr::make(vm, dr::Kind::Mark(2)); vm.ui.set_mark(2, x); x } else { d }; dr::draw(vm, d, canvas, (w - pad.2 - s, (h - s) / 2, w - pad.2, (h + s) / 2))? }
        Kind::Surface(Some(p)) => { let p = p.clone(); let p = p.borrow(); let (pw, ph) = (p.width() as f32, p.height() as f32); vm.canvas(canvas).borrow_mut().image(&p, (0.0, 0.0, pw, ph), (0.0, 0.0, w as f32, h as f32), &Paint::default()) }
        _ => {}
    }
    Ok(())
}
/// Tell the progress layer and the secondary one of a layered bar how far they go.
fn layers_level(vm: &mut Vm, d: Ref, level: i32, second: i32) {
    let k = dr::dw(vm, d).kind.clone();
    if let dr::Kind::Layers(v) = k { for (i, l) in v.iter().enumerate() { let id = vm.ui.layer_ids.get(&l.0).copied(); let lv = match id { Some(0x0102000d) => level, Some(0x0102000f) => second, _ if i + 1 == v.len() => level, _ => 10000 }; let x = dr::dw(vm, l.0); if !matches!(x.kind, dr::Kind::Clip(..)) && lv != 10000 { let inner = std::mem::replace(&mut x.kind, dr::Kind::Color(0)); let n = dr::make(vm, inner); dr::dw(vm, l.0).kind = dr::Kind::Clip(n, 3) } dr::dw(vm, l.0).level = lv } }
    dr::dw(vm, d).level = level;
}
fn draw_text(vm: &mut Vm, r: Ref, canvas: Ref) -> Done {
    let den = vm.ui.density;
    let blink = vm.t0.elapsed().as_millis() / 500 % 2 == 0;
    let m = text_marks(vm, r);
    let accent = vm.ui.accent;
    let v = vw(vm, r);
    let (w, h, pad, st, focused) = (v.w(), v.h(), v.pad, v.states(), v.focused);
    let Kind::Text(t) = &mut v.kind else { return Ok(()) };
    let (around, gap, check, mark, checked) = (t.around, t.around_pad, t.check, t.mark, st.contains(&dr::CHECKED));
    let l = t.layout((w - pad.0 - pad.2 - m.0 - m.2).max(1));
    let (bl, bt, br, bb) = (pad.0 + m.0, pad.1 + m.1, w - pad.2 - m.2, h - pad.3 - m.3);
    let s = t.shown();
    let hint = t.s.is_empty();
    let base = Paint { color: if hint { t.hint_color } else { dr::pick(&t.color, &st) }, ..t.paint() };
    let th = l.v.len() as f32 * l.lh;
    let y0 = bt as f32 + match t.gravity & 0x70 { 0x10 => ((bb - bt) as f32 - th).max(0.0) / 2.0, 0x50 => ((bb - bt) as f32 - th).max(0.0), _ => 0.0 };
    let x_of = |g: i32, lw: f32| bl as f32 + match g & 7 { 1 => ((br - bl) as f32 - lw) / 2.0, 5 => (br - bl) as f32 - lw, _ => 0.0 };
    let c = vm.canvas(canvas);
    let v = vw(vm, r);
    let Kind::Text(t) = &mut v.kind else { return Ok(()) };
    let wide = |t: &Text, a: usize, b: usize| -> f32 { (a..b).map(|i| { let q = t.style(i, &base).0; char_width(q.face, s[i], q.size) + q.spacing * q.size }).sum() };
    // Keep the cursor in sight.
    let mut caret = None;
    if t.edit && focused {
        let k = if hint { 0 } else { t.cursor.min(s.len()) };
        let li = l.v.iter().rposition(|x| k >= x.0).unwrap_or(0);
        let x = x_of(t.gravity, l.v[li].2) + if hint { 0.0 } else { wide(t, l.v[li].0, k) };
        if t.single { let room = (br - bl) as f32; if x - bl as f32 - t.scroll as f32 > room - 2.0 * den { t.scroll = (x - bl as f32 - room + 2.0 * den) as i32 } if x - bl as f32 <= t.scroll as f32 { t.scroll = (x - bl as f32) as i32 } } else { let y = li as f32 * l.lh; let room = (bb - bt) as f32; if y + l.lh - t.scroll as f32 > room { t.scroll = (y + l.lh - room) as i32 } if y < t.scroll as f32 { t.scroll = y as i32 } }
        caret = Some((x, y0 + li as f32 * l.lh));
    } else if t.edit { t.scroll = 0 }
    let (ox, oy) = if t.single { (t.scroll as f32, 0.0) } else { (0.0, t.scroll as f32) };
    let mut d = c.borrow_mut();
    let depth = d.save();
    if t.edit || th > (bb - bt) as f32 || t.ellipsize == 4 { d.clip_rect(bl as f32, 0f32.max(bt as f32 - 2.0), br as f32 + 1.0, bb as f32 + 2.0); }
    let sel = (t.cursor.min(t.anchor), t.cursor.max(t.anchor));
    for (i, (a, b, lw, dots)) in l.v.iter().enumerate() {
        let y = y0 + i as f32 * l.lh - oy;
        let mut x = x_of(t.gravity, *lw) - ox;
        if t.edit && focused && sel.0 < sel.1 && !hint { let (p, q) = (sel.0.clamp(*a, *b), sel.1.clamp(*a, *b)); if p < q { let (xa, xb) = (x + wide(t, *a, p), x + wide(t, *a, q)); d.rect(xa, y, xb, y + l.lh, &Paint::fill(with_alpha(accent, 0.3))) } }
        if t.spans.is_empty() || hint { let line: String = s[*a..*b].iter().collect(); x += d.text(&line, x, y + l.base, &base) } else {
            let mut j = *a;
            while j < *b {
                let (q, back) = t.style(j, &base);
                let mut e = j + 1;
                while e < *b && !t.spans.iter().any(|s| s.a == e || s.b == e) { e += 1 }
                let part: String = s[j..e].iter().collect();
                if let Some(k) = back { let pw = text_width(&q, &part); d.rect(x, y, x + pw, y + l.lh, &Paint::fill(k)) }
                x += d.text(&part, x, y + l.base, &q);
                j = e;
            }
        }
        if *dots { d.text("…", x, y + l.base, &base); }
    }
    if let Some((x, y)) = caret { if blink && sel.0 == sel.1 { d.rect((x - ox).round(), y - oy + 1.0, (x - ox).round() + (1.5 * den).max(1.0).round(), y - oy + l.lh - 1.0, &Paint::fill(accent)) } }
    d.restore_to(depth);
    drop(d);
    let color = base.color;
    if caret.is_some() { vm.ui.blinking = true }
    // The drawables stand next to the text, not at the edge, when it is centred in a button.
    for (i, k) in around.iter().enumerate() {
        if *k == 0 { continue }
        let q = dr::dw(vm, *k).bounds;
        let s = if q.2 > q.0 { (q.2 - q.0, q.3 - q.1) } else { dr::size(vm, *k) };
        let (sw, sh) = (s.0.max(0), s.1.max(0));
        let (cx, cy) = ((bl + br - sw) / 2, (bt + bb - sh) / 2);
        let (x, y) = match i { 0 => (bl - gap - sw, cy), 1 => (cx, bt - gap - sh), 2 => (br + gap, cy), _ => (cx, bb + gap) };
        dr::set_state(vm, *k, &st);
        let keep = dr::dw(vm, *k).bounds;
        dr::draw(vm, *k, canvas, (x, y, x + sw, y + sh))?;
        dr::dw(vm, *k).bounds = keep;
    }
    match check {
        1 | 2 => { let d = if mark != 0 { mark } else { let n = check - 1; let d = vm.ui.mark(n); if d == 0 { let x = dr::make(vm, dr::Kind::Mark(n)); vm.ui.set_mark(n, x); x } else { d } }; let s = dr::size(vm, d); let y = if h < s.1 { 0 } else { (h - s.1) / 2 }; dr::set_state(vm, d, &st); dr::draw(vm, d, canvas, (pad.0, y, pad.0 + s.0.max(0), y + s.1.max(0)))? }
        3 => {
            let (sw, sh, x) = (36.0 * den, 14.0 * den, (w - pad.2) as f32 - 42.0 * den);
            let y = h as f32 / 2.0;
            let on = if vm.ui.dark { 0xffe0e0e0 } else { 0xfffafafa };
            let a = if st.contains(&dr::ENABLED) { 1.0 } else { 0.5 };
            let (tr, th) = if checked { (with_alpha(accent, 0.5 * a), with_alpha(accent, a)) } else { (with_alpha(color, 0.3 * a), on) };
            let mut s = Shape::default();
            s.rrect(x, y - sh / 2.0, x + sw, y + sh / 2.0, [sh / 2.0; 4]);
            let q = 10.0 * den;
            let cx = if checked { x + sw - q * 0.8 } else { x + q * 0.8 };
            let mut k = Shape::default();
            k.oval(cx - q, y - q, cx + q, y + q);
            let mut d = c.borrow_mut();
            d.shape(&s, &Paint::fill(tr));
            d.soft(&k, 1.5 * den, 0.0, 1.0 * den, 0x40000000);
            d.shape(&k, &Paint::fill(th))
        }
        _ => {}
    }
    Ok(())
}
/// The character at a point inside a text view.
pub fn char_at(vm: &mut Vm, r: Ref, x: f32, y: f32) -> usize {
    let m = text_marks(vm, r);
    let v = vw(vm, r);
    let (w, h, pad) = (v.w(), v.h(), v.pad);
    let Kind::Text(t) = &mut v.kind else { return 0 };
    if t.s.is_empty() { return 0 }
    let l = t.layout((w - pad.0 - pad.2 - m.0 - m.2).max(1));
    let (bl, bt, br, bb) = (pad.0 + m.0, pad.1 + m.1, w - pad.2 - m.2, h - pad.3 - m.3);
    let th = l.v.len() as f32 * l.lh;
    let y0 = bt as f32 + match t.gravity & 0x70 { 0x10 => ((bb - bt) as f32 - th).max(0.0) / 2.0, 0x50 => ((bb - bt) as f32 - th).max(0.0), _ => 0.0 };
    let (ox, oy) = if t.single { (t.scroll as f32, 0.0) } else { (0.0, t.scroll as f32) };
    let i = (((y - y0 + oy) / l.lh).floor().max(0.0) as usize).min(l.v.len() - 1);
    let (a, b, lw, _) = l.v[i];
    let mut at = bl as f32 - ox + match t.gravity & 7 { 1 => ((br - bl) as f32 - lw) / 2.0, 5 => (br - bl) as f32 - lw, _ => 0.0 };
    let (s, p) = (t.shown(), t.paint());
    for k in a..b { let q = t.style(k, &p).0; let cw = char_width(q.face, s[k], q.size) + q.spacing * q.size; if x < at + cw / 2.0 { return k } at += cw }
    b
}
/// Where a view is in its window.
pub fn origin(vm: &Vm, mut r: Ref) -> (i32, i32) { let (mut x, mut y) = (0, 0); while let Some(v) = view(vm, r) { x += v.l + v.tx as i32; y += v.t + v.ty as i32; r = v.parent; if let Some(p) = view(vm, r) { x -= p.scx; y -= p.scy } } (x, y) }
pub fn find(vm: &mut Vm, r: Ref, id: i32) -> Ref { if r == 0 { return 0 } if vw(vm, r).id == id { return r } for k in vw(vm, r).kids.clone() { let f = find(vm, k, id); if f != 0 { return f } } 0 }
pub fn root(vm: &Vm, mut r: Ref) -> Ref { while let Some(v) = view(vm, r) { if v.parent == 0 { break } r = v.parent } r }
