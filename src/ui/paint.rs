//! Drawing: paints, paths, text and the canvas that views and apps draw on.
use fontdue::{Font, FontSettings};
use std::cell::RefCell;
use std::collections::HashMap;
use std::rc::Rc;
use tiny_skia::{BlendMode, Color, FillRule, GradientStop, LineCap, LineJoin, LinearGradient, Mask, Path, PathBuilder, Pattern, Pixmap, PixmapPaint, Point, RadialGradient, Rect, Shader, SpreadMode, Stroke, StrokeDash, Transform};

pub type Pix = Rc<RefCell<Pixmap>>;

#[derive(Clone, Debug)]
pub enum Fill { Linear([f32; 4]), Radial(f32, f32, f32), Sweep(f32, f32), Image }
#[derive(Clone)]
pub struct Shade { pub fill: Fill, pub colors: Vec<u32>, pub at: Vec<f32>, pub tile: u8, pub pix: Option<Pix>, pub ts: Transform }

#[derive(Clone, Copy, PartialEq, Debug, Default)]
pub struct Face { pub bold: bool, pub mono: bool, pub italic: bool }

#[derive(Clone)]
pub struct Paint {
    pub color: u32, /** 0 fill, 1 stroke, 2 both */ pub style: u8, pub width: f32, pub size: f32, /** 0 left, 1 centre, 2 right */ pub align: u8, pub face: Face, pub spacing: f32, pub underline: bool, pub strike: bool, pub scale_x: f32,
    pub cap: u8, pub join: u8, pub dash: Vec<f32>, pub dash_at: f32, pub shade: Option<Rc<Shade>>, pub mode: BlendMode, pub filter: Option<u32>, pub aa: bool, pub smooth: bool, pub shadow: Option<(f32, f32, f32, u32)>,
}
impl Default for Paint { fn default() -> Paint { Paint { color: 0xff000000, style: 0, width: 0.0, size: 12.0, align: 0, face: Face::default(), spacing: 0.0, underline: false, strike: false, scale_x: 1.0, cap: 0, join: 0, dash: vec![], dash_at: 0.0, shade: None, mode: BlendMode::SourceOver, filter: None, aa: true, smooth: true, shadow: None } } }
impl Paint {
    pub fn fill(color: u32) -> Paint { Paint { color, ..Default::default() } }
    pub fn refs(&self, _: &mut impl FnMut(u32)) {}
}
pub fn color(c: u32) -> Color { Color::from_rgba8((c >> 16) as u8, (c >> 8) as u8, c as u8, (c >> 24) as u8) }
pub fn with_alpha(c: u32, a: f32) -> u32 { (((c >> 24) as f32 * a.clamp(0.0, 1.0) + 0.5) as u32) << 24 | c & 0xff_ffff }
/// Between two colours, 0.0 to 1.0.
pub fn mix(a: u32, b: u32, t: f32) -> u32 { (0..4).fold(0, |o, i| { let (x, y) = ((a >> (8 * i) & 255) as f32, (b >> (8 * i) & 255) as f32); o | ((x + (y - x) * t + 0.5) as u32) << (8 * i) }) }
pub fn is_dark(c: u32) -> bool { ((c >> 16 & 255) * 299 + (c >> 8 & 255) * 587 + (c & 255) * 114) < 128_000 }

/// A path being built, as android.graphics.Path keeps it.
#[derive(Clone, Default)]
pub struct Shape { pub segs: Vec<Seg>, pub even_odd: bool }
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Seg { M(f32, f32), L(f32, f32), Q(f32, f32, f32, f32), C(f32, f32, f32, f32, f32, f32), Z }
impl Shape {
    pub fn last(&self) -> (f32, f32) {
        for (i, s) in self.segs.iter().enumerate().rev() { match *s { Seg::M(x, y) | Seg::L(x, y) | Seg::Q(_, _, x, y) | Seg::C(_, _, _, _, x, y) => return (x, y), Seg::Z => { for t in self.segs[..i].iter().rev() { if let Seg::M(x, y) = t { return (*x, *y) } } } } }
        (0.0, 0.0)
    }
    fn begin(&mut self) { if matches!(self.segs.last(), None | Some(Seg::Z)) { let (x, y) = self.last(); self.segs.push(Seg::M(x, y)) } }
    pub fn mv(&mut self, x: f32, y: f32) { self.segs.push(Seg::M(x, y)) }
    pub fn line(&mut self, x: f32, y: f32) { self.begin(); self.segs.push(Seg::L(x, y)) }
    pub fn quad(&mut self, a: f32, b: f32, x: f32, y: f32) { self.begin(); self.segs.push(Seg::Q(a, b, x, y)) }
    pub fn cubic(&mut self, a: f32, b: f32, c: f32, d: f32, x: f32, y: f32) { self.begin(); self.segs.push(Seg::C(a, b, c, d, x, y)) }
    pub fn rect(&mut self, l: f32, t: f32, r: f32, b: f32) { self.segs.extend([Seg::M(l, t), Seg::L(r, t), Seg::L(r, b), Seg::L(l, b), Seg::Z]) }
    /// Corners in the order top left, top right, bottom right, bottom left.
    pub fn rrect(&mut self, l: f32, t: f32, r: f32, b: f32, c: [f32; 4]) {
        if c == [0.0; 4] { return self.rect(l, t, r, b) }
        let m = ((r - l).min(b - t) / 2.0).max(0.0);
        let [p, q, s, u] = c.map(|x| x.clamp(0.0, m));
        const K: f32 = 0.4477;
        self.segs.push(Seg::M(l + p, t));
        self.segs.push(Seg::L(r - q, t)); self.segs.push(Seg::C(r - q * K, t, r, t + q * K, r, t + q));
        self.segs.push(Seg::L(r, b - s)); self.segs.push(Seg::C(r, b - s * K, r - s * K, b, r - s, b));
        self.segs.push(Seg::L(l + u, b)); self.segs.push(Seg::C(l + u * K, b, l, b - u * K, l, b - u));
        self.segs.push(Seg::L(l, t + p)); self.segs.push(Seg::C(l, t + p * K, l + p * K, t, l + p, t));
        self.segs.push(Seg::Z);
    }
    /// Part of an ellipse, in degrees clockwise from the right.
    pub fn arc(&mut self, l: f32, t: f32, r: f32, b: f32, start: f32, sweep: f32, join: bool) {
        let (cx, cy, rx, ry) = ((l + r) / 2.0, (t + b) / 2.0, (r - l) / 2.0, (b - t) / 2.0);
        let sweep = sweep.clamp(-360.0, 360.0);
        let n = (sweep.abs() / 90.0).ceil().max(1.0) as i32;
        let d = (sweep / n as f32).to_radians();
        let k = 4.0 / 3.0 * (d / 4.0).tan();
        let mut a = start.to_radians();
        let at = |a: f32| (cx + rx * a.cos(), cy + ry * a.sin());
        let (x, y) = at(a);
        if join { self.line(x, y) } else { self.segs.push(Seg::M(x, y)) }
        for _ in 0..n {
            let e = a + d;
            let ((x0, y0), (x1, y1)) = (at(a), at(e));
            self.segs.push(Seg::C(x0 - k * rx * a.sin(), y0 + k * ry * a.cos(), x1 + k * rx * e.sin(), y1 - k * ry * e.cos(), x1, y1));
            a = e;
        }
    }
    pub fn oval(&mut self, l: f32, t: f32, r: f32, b: f32) { self.arc(l, t, r, b, 0.0, 360.0, false); self.segs.push(Seg::Z) }
    pub fn path(&self) -> Option<Path> {
        let mut p = PathBuilder::new();
        for s in &self.segs { match *s { Seg::M(x, y) => p.move_to(x, y), Seg::L(x, y) => p.line_to(x, y), Seg::Q(a, b, x, y) => p.quad_to(a, b, x, y), Seg::C(a, b, c, d, x, y) => p.cubic_to(a, b, c, d, x, y), Seg::Z => p.close() } }
        p.finish()
    }
    pub fn bounds(&self) -> (f32, f32, f32, f32) { self.path().map_or((0.0, 0.0, 0.0, 0.0), |p| { let b = p.compute_tight_bounds().unwrap_or(p.bounds()); (b.left(), b.top(), b.right(), b.bottom()) }) }
    pub fn transform(&mut self, t: Transform) { let f = |x: f32, y: f32| { let mut p = Point { x, y }; t.map_point(&mut p); (p.x, p.y) }; for s in &mut self.segs { *s = match *s { Seg::M(x, y) => { let p = f(x, y); Seg::M(p.0, p.1) } Seg::L(x, y) => { let p = f(x, y); Seg::L(p.0, p.1) } Seg::Q(a, b, x, y) => { let (p, q) = (f(a, b), f(x, y)); Seg::Q(p.0, p.1, q.0, q.1) } Seg::C(a, b, c, d, x, y) => { let (p, q, r) = (f(a, b), f(c, d), f(x, y)); Seg::C(p.0, p.1, q.0, q.1, r.0, r.1) } Seg::Z => Seg::Z } } }

    /// Read SVG path data, the kind vector drawables use.
    pub fn svg(d: &str) -> Shape {
        let b = d.as_bytes();
        let (mut s, mut i, mut cmd, mut last) = (Shape::default(), 0, b' ', (0.0f32, 0.0f32, b' '));
        let num = |i: &mut usize, flag: bool| -> Option<f32> {
            while *i < b.len() && (b[*i].is_ascii_whitespace() || b[*i] == b',') { *i += 1 }
            if flag { let v = match b.get(*i)? { b'0' => 0.0, b'1' => 1.0, _ => return None }; *i += 1; return Some(v) }
            let a = *i;
            if matches!(b.get(*i), Some(b'-' | b'+')) { *i += 1 }
            let mut dot = false;
            while *i < b.len() { match b[*i] { b'0'..=b'9' => {} b'.' if !dot => dot = true, b'e' | b'E' if *i > a => { if matches!(b.get(*i + 1), Some(b'-' | b'+')) { *i += 1 } } _ => break } *i += 1 }
            d.get(a..*i)?.parse().ok()
        };
        loop {
            while i < b.len() && (b[i].is_ascii_whitespace() || b[i] == b',') { i += 1 }
            if i >= b.len() { break }
            if b[i].is_ascii_alphabetic() { cmd = b[i]; i += 1 } else if cmd == b'M' { cmd = b'L' } else if cmd == b'm' { cmd = b'l' } else if matches!(cmd, b'z' | b'Z' | b' ') { break }
            let (cx, cy) = s.last();
            let (ox, oy) = if cmd.is_ascii_lowercase() { (cx, cy) } else { (0.0, 0.0) };
            let up = cmd.to_ascii_uppercase();
            macro_rules! n { () => { match num(&mut i, false) { Some(v) => v, None => return s } } }
            let mut keep = (0.0, 0.0, b' ');
            match up {
                b'M' => { let (x, y) = (n!() + ox, n!() + oy); s.segs.push(Seg::M(x, y)) }
                b'L' => { let (x, y) = (n!() + ox, n!() + oy); s.line(x, y) }
                b'H' => { let x = n!() + ox; s.line(x, cy) }
                b'V' => { let y = n!() + oy; s.line(cx, y) }
                b'C' => { let v = [n!() + ox, n!() + oy, n!() + ox, n!() + oy, n!() + ox, n!() + oy]; s.cubic(v[0], v[1], v[2], v[3], v[4], v[5]); keep = (v[2], v[3], b'C') }
                b'S' => { let v = [n!() + ox, n!() + oy, n!() + ox, n!() + oy]; let (a, c) = if last.2 == b'C' { (2.0 * cx - last.0, 2.0 * cy - last.1) } else { (cx, cy) }; s.cubic(a, c, v[0], v[1], v[2], v[3]); keep = (v[0], v[1], b'C') }
                b'Q' => { let v = [n!() + ox, n!() + oy, n!() + ox, n!() + oy]; s.quad(v[0], v[1], v[2], v[3]); keep = (v[0], v[1], b'Q') }
                b'T' => { let (x, y) = (n!() + ox, n!() + oy); let (a, c) = if last.2 == b'Q' { (2.0 * cx - last.0, 2.0 * cy - last.1) } else { (cx, cy) }; s.quad(a, c, x, y); keep = (a, c, b'Q') }
                b'A' => { let (rx, ry, rot) = (n!(), n!(), n!()); let (Some(large), Some(cw)) = (num(&mut i, true), num(&mut i, true)) else { return s }; let (x, y) = (n!() + ox, n!() + oy); s.svg_arc(cx, cy, rx.abs(), ry.abs(), rot, large > 0.0, cw > 0.0, x, y) }
                b'Z' => s.segs.push(Seg::Z),
                _ => return s,
            }
            last = keep;
        }
        s
    }
    fn svg_arc(&mut self, x0: f32, y0: f32, mut rx: f32, mut ry: f32, rot: f32, large: bool, cw: bool, x: f32, y: f32) {
        if rx == 0.0 || ry == 0.0 || (x0 == x && y0 == y) { return self.line(x, y) }
        let (sn, cs) = rot.to_radians().sin_cos();
        let (dx, dy) = ((x0 - x) / 2.0, (y0 - y) / 2.0);
        let (px, py) = (cs * dx + sn * dy, -sn * dx + cs * dy);
        let l = (px / rx).powi(2) + (py / ry).powi(2);
        if l > 1.0 { rx *= l.sqrt(); ry *= l.sqrt() }
        let q = ((rx * ry).powi(2) - (rx * py).powi(2) - (ry * px).powi(2)) / ((rx * py).powi(2) + (ry * px).powi(2));
        let k = q.max(0.0).sqrt() * if large == cw { -1.0 } else { 1.0 };
        let (ux, uy) = (k * rx * py / ry, -k * ry * px / rx);
        let (cx, cy) = (cs * ux - sn * uy + (x0 + x) / 2.0, sn * ux + cs * uy + (y0 + y) / 2.0);
        let a = ((py - uy) / ry).atan2((px - ux) / rx);
        let mut d = ((-py - uy) / ry).atan2((-px - ux) / rx) - a;
        if cw && d < 0.0 { d += std::f32::consts::TAU } else if !cw && d > 0.0 { d -= std::f32::consts::TAU }
        let mut t = Shape::default();
        t.arc(-rx, -ry, rx, ry, a.to_degrees(), d.to_degrees(), false);
        t.transform(Transform::from_row(cs, sn, -sn, cs, cx, cy));
        self.begin();
        self.segs.extend(&t.segs[1..]);
    }
}

// ---- text ----------------------------------------------------------------------------------

struct Glyph { w: usize, h: usize, x: i32, y: i32, a: Vec<u8> }
type Glyphs = HashMap<(char, u8, u32), Rc<Glyph>>;
thread_local! {
    static FONTS: [Font; 3] = [include_bytes!("../../assets/Inter-Regular.ttf").as_slice(), include_bytes!("../../assets/Inter-SemiBold.ttf"), include_bytes!("../../assets/JetBrainsMono-Regular.ttf")].map(|b| Font::from_bytes(b, FontSettings { scale: 32.0, ..Default::default() }).expect("built-in font"));
    static GLYPHS: RefCell<Glyphs> = RefCell::new(HashMap::new());
}
fn face_index(f: Face) -> usize { if f.mono { 2 } else if f.bold { 1 } else { 0 } }
fn glyph(f: Face, c: char, size: f32) -> Rc<Glyph> {
    let i = face_index(f);
    let k = (c, i as u8, (size * 8.0) as u32);
    if let Some(g) = GLYPHS.with(|g| g.borrow().get(&k).cloned()) { return g }
    let (m, a) = FONTS.with(|t| t[i].rasterize(c, (size * 8.0).floor() / 8.0));
    let g = Rc::new(Glyph { w: m.width, h: m.height, x: m.xmin, y: -(m.height as i32) - m.ymin, a });
    GLYPHS.with(|t| { let mut t = t.borrow_mut(); if t.len() > 4000 { t.clear() } t.insert(k, g.clone()) });
    g
}
pub fn char_width(f: Face, c: char, size: f32) -> f32 { if c == '\t' { return 4.0 * char_width(f, ' ', size) } if c < ' ' || matches!(c, '\u{200b}'..='\u{200f}' | '\u{fe0f}') { return 0.0 } FONTS.with(|t| t[face_index(f)].metrics(c, size).advance_width) }
pub fn text_width(p: &Paint, s: &str) -> f32 { s.chars().map(|c| char_width(p.face, c, p.size) * p.scale_x + p.spacing * p.size).sum() }
/// Ascent (negative) and descent.
pub fn font_metrics(f: Face, size: f32) -> (f32, f32) { if f.mono { (-size * 1.02, size * 0.3) } else { (-size * 0.9277, size * 0.2441) } }

// ---- the canvas ----------------------------------------------------------------------------

#[derive(Clone)]
struct State { ts: Transform, clip: (i32, i32, i32, i32), mask: Option<Rc<Mask>>, /** A clip that is not a plain rectangle. */ shaped: bool, layer: Option<(Pix, u32, BlendMode)> }
pub struct Draw { pub pix: Pix, st: State, stack: Vec<State>, /** The whole view tree draws through this opacity. */ pub alpha: f32 }
/// What a Canvas object holds.
pub struct Target { pub bitmap: u32, pub d: Rc<RefCell<Draw>> }

impl Draw {
    pub fn new(pix: Pix) -> Draw { let (w, h) = { let p = pix.borrow(); (p.width() as i32, p.height() as i32) }; Draw { pix, st: State { ts: Transform::identity(), clip: (0, 0, w, h), mask: None, shaped: false, layer: None }, stack: vec![], alpha: 1.0 } }
    pub fn size(&self) -> (i32, i32) { let p = self.pix.borrow(); (p.width() as i32, p.height() as i32) }
    pub fn ts(&self) -> Transform { self.st.ts }
    pub fn set_ts(&mut self, t: Transform) { self.st.ts = t }
    pub fn concat(&mut self, t: Transform) { self.st.ts = self.st.ts.pre_concat(t) }
    pub fn translate(&mut self, x: f32, y: f32) { self.st.ts = self.st.ts.pre_translate(x, y) }
    pub fn save(&mut self) -> usize { let mut s = self.st.clone(); std::mem::swap(&mut s.layer, &mut self.st.layer); self.st.layer = None; self.stack.push(s); self.stack.len() }
    pub fn depth(&self) -> usize { self.stack.len() + 1 }
    pub fn restore(&mut self) {
        let Some(s) = self.stack.pop() else { return };
        let done = std::mem::replace(&mut self.st, s);
        if let Some((under, a, mode)) = done.layer {
            let over = std::mem::replace(&mut self.pix, under);
            let m = self.mask(&(0.0, 0.0, 1e6, 1e6));
            self.pix.borrow_mut().draw_pixmap(0, 0, over.borrow().as_ref(), &PixmapPaint { opacity: a as f32 / 255.0, blend_mode: mode, quality: tiny_skia::FilterQuality::Nearest }, Transform::identity(), m.as_deref());
        }
    }
    pub fn restore_to(&mut self, n: usize) { while self.stack.len() >= n.max(1) { self.restore() } }
    pub fn layer(&mut self, alpha: u32, mode: BlendMode) -> usize {
        let n = self.save();
        let (w, h) = self.size();
        if let Some(p) = Pixmap::new(w as u32, h as u32) { let under = std::mem::replace(&mut self.pix, Rc::new(RefCell::new(p))); self.st.layer = Some((under, alpha, mode)) }
        n
    }
    fn map(&self, l: f32, t: f32, r: f32, b: f32) -> (f32, f32, f32, f32) {
        let mut p = [Point { x: l, y: t }, Point { x: r, y: t }, Point { x: r, y: b }, Point { x: l, y: b }];
        self.st.ts.map_points(&mut p);
        (p.iter().map(|p| p.x).fold(f32::MAX, f32::min), p.iter().map(|p| p.y).fold(f32::MAX, f32::min), p.iter().map(|p| p.x).fold(f32::MIN, f32::max), p.iter().map(|p| p.y).fold(f32::MIN, f32::max))
    }
    /// Keep only what is inside. Returns false if nothing is left.
    pub fn clip_rect(&mut self, l: f32, t: f32, r: f32, b: f32) -> bool {
        let turned = self.st.ts.kx != 0.0 || self.st.ts.ky != 0.0;
        if turned { let mut s = Shape::default(); s.rect(l, t, r, b); return self.clip_path(&s, false) }
        let m = self.map(l, t, r, b);
        let c = self.st.clip;
        self.st.clip = (c.0.max(m.0.round() as i32), c.1.max(m.1.round() as i32), c.2.min(m.2.round() as i32), c.3.min(m.3.round() as i32));
        if !self.st.shaped { self.st.mask = None }
        !self.empty()
    }
    pub fn empty(&self) -> bool { self.st.clip.0 >= self.st.clip.2 || self.st.clip.1 >= self.st.clip.3 }
    pub fn clip_path(&mut self, s: &Shape, out: bool) -> bool {
        let Some(p) = s.path() else { if !out { self.st.clip = (0, 0, 0, 0) } return out };
        let (w, h) = self.size();
        let Some(mut m) = Mask::new(w as u32, h as u32) else { return false };
        m.fill_path(&p, if s.even_odd { FillRule::EvenOdd } else { FillRule::Winding }, true, self.st.ts);
        if out { m.invert() }
        if self.st.shaped { if let Some(old) = &self.st.mask { for (a, b) in m.data_mut().iter_mut().zip(old.data()) { *a = (*a as u16 * *b as u16 / 255) as u8 } } }
        self.st.mask = Some(Rc::new(m));
        self.st.shaped = true;
        if !out { let b = p.bounds(); let q = self.map(b.left(), b.top(), b.right(), b.bottom()); let c = self.st.clip; self.st.clip = (c.0.max(q.0.floor() as i32), c.1.max(q.1.floor() as i32), c.2.min(q.2.ceil() as i32), c.3.min(q.3.ceil() as i32)) }
        !self.empty()
    }
    pub fn clip_bounds(&self) -> (f32, f32, f32, f32) { let c = self.st.clip; let Some(inv) = self.st.ts.invert() else { return (0.0, 0.0, 0.0, 0.0) }; let mut p = [Point { x: c.0 as f32, y: c.1 as f32 }, Point { x: c.2 as f32, y: c.3 as f32 }]; inv.map_points(&mut p); (p[0].x.min(p[1].x), p[0].y.min(p[1].y), p[0].x.max(p[1].x), p[0].y.max(p[1].y)) }
    /// The mask needed to draw something with these device bounds, if it reaches outside the clip.
    fn mask(&mut self, b: &(f32, f32, f32, f32)) -> Option<Rc<Mask>> {
        let c = self.st.clip;
        let inside = b.0 >= c.0 as f32 && b.1 >= c.1 as f32 && b.2 <= c.2 as f32 && b.3 <= c.3 as f32;
        let (w, h) = self.size();
        if !self.st.shaped && (inside || c == (0, 0, w, h)) { return None }
        if self.st.shaped && inside { return self.st.mask.clone() }
        if self.st.shaped {
            let old = self.st.mask.clone()?;
            let mut m = Mask::new(w as u32, h as u32)?;
            for y in c.1.max(0)..c.3.min(h) { let (a, e) = ((y * w + c.0.max(0)) as usize, (y * w + c.2.min(w)) as usize); if a < e { m.data_mut()[a..e].copy_from_slice(&old.data()[a..e]) } }
            let m = Rc::new(m);
            self.st.mask = Some(m.clone());
            return Some(m);
        }
        if self.st.mask.is_none() { let mut m = Mask::new(w as u32, h as u32)?; for y in c.1.max(0)..c.3.min(h) { let (a, e) = ((y * w + c.0.max(0)) as usize, (y * w + c.2.min(w)) as usize); if a < e { m.data_mut()[a..e].fill(255) } } self.st.mask = Some(Rc::new(m)) }
        self.st.mask.clone()
    }

    pub fn shape(&mut self, s: &Shape, p: &Paint) {
        let Some(path) = s.path() else { return };
        if let Some((r, dx, dy, c)) = p.shadow { if c >> 24 != 0 { self.soft(s, r, dx, dy, c) } }
        let b = path.bounds();
        let w = if p.style == 0 { 0.0 } else { p.width.max(1.0) * 2.0 };
        let dev = self.map(b.left() - w, b.top() - w, b.right() + w, b.bottom() + w);
        let c = self.st.clip;
        if dev.2 < c.0 as f32 || dev.3 < c.1 as f32 || dev.0 > c.2 as f32 || dev.1 > c.3 as f32 { return }
        let mask = self.mask(&(dev.0 - 1.0, dev.1 - 1.0, dev.2 + 1.0, dev.3 + 1.0));
        let mut swept = None; let hold;
        let mut tp = tiny_skia::Paint { anti_alias: p.aa, blend_mode: p.mode, ..Default::default() };
        let col = with_alpha(p.filter.map_or(p.color, |f| f & 0xff_ffff | p.color & 0xff00_0000), self.alpha);
        tp.set_color(color(col));
        if let Some(sh) = &p.shade { hold = sh.pix.as_ref().map(|x| x.borrow()); if matches!(sh.fill, Fill::Sweep(..)) && !sh.colors.is_empty() { swept = Some(sweep(sh)) } if let Some(x) = shader(sh, swept.as_ref().or(hold.as_deref()), self.alpha * (p.color >> 24) as f32 / 255.0) { tp.shader = x } }
        let mut out = self.pix.borrow_mut();
        if p.style != 1 { out.fill_path(&path, &tp, if s.even_odd { FillRule::EvenOdd } else { FillRule::Winding }, self.st.ts, mask.as_deref()) }
        if p.style != 0 {
            let dash = if p.dash.len() >= 2 && p.dash.len() % 2 == 0 { StrokeDash::new(p.dash.clone(), p.dash_at) } else { None };
            // Android's hairline is one pixel wide whatever the scale.
            let k = (self.st.ts.sx.hypot(self.st.ts.ky)).max(0.001);
            let st = Stroke { width: if p.width <= 0.0 { 1.0 / k } else { p.width }, line_cap: [LineCap::Butt, LineCap::Round, LineCap::Square][p.cap.min(2) as usize], line_join: [LineJoin::Miter, LineJoin::Round, LineJoin::Bevel][p.join.min(2) as usize], miter_limit: 4.0, dash };
            out.stroke_path(&path, &tp, &st, self.st.ts, mask.as_deref())
        }
    }
    /// A soft shadow: the shape drawn a few times, each a little larger and fainter.
    pub fn soft(&mut self, s: &Shape, r: f32, dx: f32, dy: f32, c: u32) {
        let n = (r.ceil() as i32).clamp(1, 8);
        self.save();
        self.translate(dx, dy);
        for i in (0..n).rev() { let w = r * 2.0 * i as f32 / n as f32; self.shape(s, &Paint { color: with_alpha(c, 1.0 / n as f32), style: 2, width: w.max(0.1), join: 1, ..Default::default() }) }
        self.restore();
    }
    pub fn rect(&mut self, l: f32, t: f32, r: f32, b: f32, p: &Paint) {
        let ts = self.st.ts;
        if p.style == 0 && p.shade.is_none() && p.shadow.is_none() && p.mode == BlendMode::SourceOver && p.filter.is_none() && ts.kx == 0.0 && ts.ky == 0.0 && !self.st.shaped {
            // Plain rectangles on whole pixels are most of a screen: fill them directly.
            let m = self.map(l, t, r, b);
            let whole = |v: f32| (v - v.round()).abs() < 0.02;
            if whole(m.0) && whole(m.1) && whole(m.2) && whole(m.3) { return self.block(m.0.round() as i32, m.1.round() as i32, m.2.round() as i32, m.3.round() as i32, with_alpha(p.color, self.alpha)) }
        }
        let mut s = Shape::default();
        s.rect(l.min(r), t.min(b), l.max(r), t.max(b));
        self.shape(&s, p)
    }
    fn block(&mut self, l: i32, t: i32, r: i32, b: i32, c: u32) {
        let k = self.st.clip;
        let (l, t, r, b) = (l.max(k.0), t.max(k.1), r.min(k.2), b.min(k.3));
        if l >= r || t >= b || c >> 24 == 0 { return }
        let q = color(c).premultiply().to_color_u8();
        let (px, a) = ([q.red(), q.green(), q.blue(), q.alpha()], 255 - q.alpha() as u32);
        let mut out = self.pix.borrow_mut();
        let w = out.width() as i32;
        for y in t..b {
            let row = &mut out.data_mut()[((y * w + l) * 4) as usize..((y * w + r) * 4) as usize];
            if a == 0 { for d in row.chunks_exact_mut(4) { d.copy_from_slice(&px) } } else { for d in row.chunks_exact_mut(4) { for i in 0..4 { d[i] = (px[i] as u32 + (d[i] as u32 * a + 127) / 255).min(255) as u8 } } }
        }
    }
    pub fn fill_all(&mut self, c: u32, mode: BlendMode) {
        let k = self.st.clip;
        let old = std::mem::replace(&mut self.st.ts, Transform::identity());
        self.rect(k.0 as f32, k.1 as f32, k.2 as f32, k.3 as f32, &Paint { color: c, mode, aa: false, ..Default::default() });
        self.st.ts = old;
    }
    /// Draw part of an image into a rectangle.
    pub fn image(&mut self, img: &Pixmap, src: (f32, f32, f32, f32), dst: (f32, f32, f32, f32), p: &Paint) {
        let (sw, sh) = (src.2 - src.0, src.3 - src.1);
        if sw <= 0.0 || sh <= 0.0 || dst.2 == dst.0 || dst.3 == dst.1 { return }
        let t = Transform::from_translate(-src.0, -src.1).post_scale((dst.2 - dst.0) / sw, (dst.3 - dst.1) / sh).post_translate(dst.0, dst.1);
        // A part that is stretched must not take colour from what is next to it.
        let whole = |v: f32| v.fract() == 0.0;
        let part = ((sw as u32, sh as u32) != (img.width(), img.height()) && whole(src.0) && whole(src.1) && whole(sw) && whole(sh)).then(|| tiny_skia::IntRect::from_xywh(src.0 as i32, src.1 as i32, sw as u32, sh as u32).and_then(|r| img.clone_rect(r))).flatten();
        let (img, t) = match &part { Some(q) => (q, Transform::from_translate(src.0, src.1).post_concat(t)), None => (img, t) };
        let tinted;
        let img = if let Some(f) = p.filter { tinted = tint(img, f); &tinted } else { img };
        let Some(r) = Rect::from_ltrb(dst.0.min(dst.2), dst.1.min(dst.3), dst.0.max(dst.2), dst.1.max(dst.3)) else { return };
        let dev = self.map(r.left(), r.top(), r.right(), r.bottom());
        let c = self.st.clip;
        if dev.2 < c.0 as f32 || dev.3 < c.1 as f32 || dev.0 > c.2 as f32 || dev.1 > c.3 as f32 { return }
        let mask = self.mask(&dev);
        let same = ((dst.2 - dst.0) / sw * self.st.ts.sx - 1.0).abs() < 1e-3 && self.st.ts.kx == 0.0 && self.st.ts.tx.fract() == 0.0;
        let q = if same || !p.smooth { tiny_skia::FilterQuality::Nearest } else { tiny_skia::FilterQuality::Bilinear };
        let tp = tiny_skia::Paint { shader: Pattern::new(img.as_ref(), SpreadMode::Pad, q, (p.color >> 24) as f32 / 255.0 * self.alpha, t), blend_mode: p.mode, anti_alias: !same, ..Default::default() };
        self.pix.borrow_mut().fill_rect(r, &tp, self.st.ts, mask.as_deref());
    }
    /// Text with its baseline at y. Returns its width.
    pub fn text(&mut self, s: &str, x: f32, y: f32, p: &Paint) -> f32 {
        let w = text_width(p, s);
        let mut x = match p.align { 1 => x - w / 2.0, 2 => x - w, _ => x };
        let t = self.st.ts;
        let k = t.sx.hypot(t.ky);
        if p.size * k < 0.5 || self.empty() { return w }
        if let Some((_, dx, dy, c)) = p.shadow { if c >> 24 != 0 { let q = Paint { color: c, shadow: None, align: 0, shade: None, ..p.clone() }; self.text(s, x + dx, y + dy, &q); } }
        if p.underline || p.strike { let th = (p.size / 14.0).max(1.0 / k); let q = Paint { style: 0, shade: None, shadow: None, ..p.clone() }; if p.underline { self.rect(x, (y + p.size * 0.12).round(), x + w, (y + p.size * 0.12).round() + th, &q) } if p.strike { self.rect(x, y - p.size * 0.3, x + w, y - p.size * 0.3 + th, &q) } }
        let col = with_alpha(p.filter.map_or(p.color, |f| f & 0xff_ffff | p.color & 0xff00_0000), self.alpha);
        let turned = t.kx != 0.0 || t.ky != 0.0 || t.sx < 0.0 || t.sy < 0.0 || (t.sx - t.sy).abs() > 0.01 || p.scale_x != 1.0 || p.shade.is_some() || p.mode != BlendMode::SourceOver || p.face.italic;
        for c in s.chars() {
            let adv = char_width(p.face, c, p.size) * p.scale_x + p.spacing * p.size;
            if !c.is_whitespace() && adv > 0.0 {
                let g = glyph(p.face, c, p.size * k);
                if turned { self.glyph_turned(&g, x, y, k, p, col) } else { self.glyph(&g, (x * t.sx + t.tx + 0.25).floor() as i32 + g.x, (y * t.sy + t.ty).round() as i32 + g.y, col) }
            }
            x += adv;
        }
        w
    }
    fn glyph(&mut self, g: &Glyph, x: i32, y: i32, c: u32) {
        let k = self.st.clip;
        let mask = if self.st.shaped { self.st.mask.clone() } else { None };
        let (ca, rgb) = (c >> 24, [c >> 16 & 255, c >> 8 & 255, c & 255]);
        let mut out = self.pix.borrow_mut();
        let w = out.width() as i32;
        let d = out.data_mut();
        for gy in (k.1 - y).max(0)..(k.3 - y).min(g.h as i32) {
            for gx in (k.0 - x).max(0)..(k.2 - x).min(g.w as i32) {
                let mut a = g.a[gy as usize * g.w + gx as usize] as u32 * ca / 255;
                let at = ((y + gy) * w + x + gx) as usize;
                if let Some(m) = &mask { a = a * m.data()[at] as u32 / 255 }
                if a == 0 { continue }
                let q = &mut d[at * 4..at * 4 + 4];
                for i in 0..3 { q[i] = ((rgb[i] * a + q[i] as u32 * (255 - a) + 127) / 255) as u8 }
                q[3] = (a + (q[3] as u32 * (255 - a) + 127) / 255).min(255) as u8;
            }
        }
    }
    fn glyph_turned(&mut self, g: &Glyph, x: f32, y: f32, k: f32, p: &Paint, c: u32) {
        let Some(mut m) = Pixmap::new(g.w.max(1) as u32, g.h.max(1) as u32) else { return };
        for (q, a) in m.data_mut().chunks_exact_mut(4).zip(&g.a) { let a = *a as u32; for (i, s) in [16, 8, 0].iter().enumerate() { q[i] = ((c >> s & 255) * a / 255) as u8 } q[3] = a as u8 }
        let img = Paint { color: c, mode: p.mode, ..Default::default() };
        self.save();
        self.translate(x, y);
        if p.face.italic { self.concat(Transform::from_row(1.0, 0.0, -0.2, 1.0, 0.0, 0.0)) }
        self.concat(Transform::from_scale(p.scale_x / k, 1.0 / k));
        let (l, t) = (g.x as f32, g.y as f32);
        // `image` multiplies by the canvas opacity again.
        let old = std::mem::replace(&mut self.alpha, 1.0);
        if let Some(sh) = &p.shade { let mut s = Shape::default(); let (w, h) = (g.w as f32, g.h as f32); s.rect(l, t, l + w, t + h); if let Some(col) = sh.colors.first() { for (q, a) in m.data_mut().chunks_exact_mut(4).zip(&g.a) { let a = *a as u32; for (i, s) in [16, 8, 0].iter().enumerate() { q[i] = ((*col >> s & 255) * a / 255) as u8 } } } }
        self.image(&m, (0.0, 0.0, g.w as f32, g.h as f32), (l, t, l + g.w as f32, t + g.h as f32), &img);
        self.alpha = old;
        self.restore();
    }
}
const SWEEP: u32 = 512;
const SWEEP_SCALE: f32 = 2.0;
/// Colours around a point, drawn as a picture because the drawing library has no such gradient.
fn sweep(s: &Shade) -> Pixmap {
    let mut p = Pixmap::new(SWEEP, SWEEP).unwrap();
    let n = s.colors.len();
    let at = |i: usize| s.at.get(i).copied().unwrap_or(i as f32 / (n.max(2) - 1) as f32);
    for (i, q) in p.pixels_mut().iter_mut().enumerate() {
        let (x, y) = ((i as u32 % SWEEP) as f32 + 0.5 - SWEEP as f32 / 2.0, (i as u32 / SWEEP) as f32 + 0.5 - SWEEP as f32 / 2.0);
        let t = (y.atan2(x) / std::f32::consts::TAU).rem_euclid(1.0);
        let k = (0..n).position(|k| at(k) >= t).unwrap_or(n.saturating_sub(1));
        let (a, b) = (s.colors[k.saturating_sub(1)], s.colors[k]);
        let (u, v) = (at(k.saturating_sub(1)), at(k));
        let f = if v > u { ((t - u) / (v - u)).clamp(0.0, 1.0) } else { 1.0 };
        let c = |sh: u32| ((a >> sh & 255) as f32 + ((b >> sh & 255) as f32 - (a >> sh & 255) as f32) * f) as u8;
        *q = tiny_skia::ColorU8::from_rgba(c(16), c(8), c(0), c(24)).premultiply();
    }
    p
}
fn shader<'a>(s: &Shade, pix: Option<&'a Pixmap>, alpha: f32) -> Option<Shader<'a>> {
    let mode = [SpreadMode::Pad, SpreadMode::Repeat, SpreadMode::Reflect][s.tile.min(2) as usize];
    let n = s.colors.len();
    let stops: Vec<GradientStop> = s.colors.iter().enumerate().map(|(i, c)| GradientStop::new(s.at.get(i).copied().unwrap_or(i as f32 / (n.max(2) - 1) as f32), color(with_alpha(*c, alpha)))).collect();
    match s.fill {
        Fill::Linear([a, b, c, d]) => LinearGradient::new(Point { x: a, y: b }, Point { x: c, y: d }, stops, mode, s.ts),
        Fill::Radial(x, y, r) => RadialGradient::new(Point { x, y }, Point { x, y }, r.max(0.01), stops, mode, s.ts),
        Fill::Sweep(x, y) => Some(Pattern::new(pix?.as_ref(), SpreadMode::Pad, tiny_skia::FilterQuality::Bilinear, alpha, s.ts.pre_translate(x, y).pre_scale(SWEEP_SCALE, SWEEP_SCALE).pre_translate(-(SWEEP as f32) / 2.0, -(SWEEP as f32) / 2.0))),
        Fill::Image => Some(Pattern::new(pix?.as_ref(), mode, tiny_skia::FilterQuality::Bilinear, alpha, s.ts)),
    }
}
/// The shape of an image in one colour.
fn tint(p: &Pixmap, c: u32) -> Pixmap {
    let mut o = p.clone();
    let (ca, r, g, b) = (c >> 24, c >> 16 & 255, c >> 8 & 255, c & 255);
    for q in o.data_mut().chunks_exact_mut(4) { let a = q[3] as u32 * ca / 255; q[0] = (r * a / 255) as u8; q[1] = (g * a / 255) as u8; q[2] = (b * a / 255) as u8; q[3] = a as u8 }
    o
}
/// Decode a PNG, JPEG, WebP, GIF or BMP file.
pub fn decode(b: &[u8]) -> Option<Pixmap> {
    let mut r = image::ImageReader::new(std::io::Cursor::new(b)).with_guessed_format().ok()?;
    let mut lim = image::Limits::default();
    lim.max_image_width = Some(8192);
    lim.max_image_height = Some(8192);
    lim.max_alloc = Some(256 << 20);
    r.limits(lim);
    let i = r.decode().ok()?.into_rgba8();
    let (w, h) = i.dimensions();
    let mut v = i.into_raw();
    for p in v.chunks_exact_mut(4) { let a = p[3] as u32; if a < 255 { for k in 0..3 { p[k] = ((p[k] as u32 * a + 127) / 255) as u8 } } }
    Pixmap::from_vec(v, tiny_skia::IntSize::from_wh(w, h)?)
}
/// The size of such a picture. The beginning of the file is enough for it.
pub fn dimensions(b: &[u8]) -> Option<(u32, u32)> { image::ImageReader::new(std::io::Cursor::new(b)).with_guessed_format().ok()?.into_dimensions().ok() }
/// One pixel as Android's 0xAARRGGBB, not premultiplied.
pub fn argb(q: &[u8]) -> u32 { let a = q[3] as u32; if a == 0 { return 0 } let f = |v: u8| ((v as u32 * 255 + a / 2) / a).min(255); a << 24 | f(q[0]) << 16 | f(q[1]) << 8 | f(q[2]) }

#[cfg(test)]
mod tests {
    use super::*;
    fn canvas() -> Draw { Draw::new(Rc::new(RefCell::new(Pixmap::new(20, 20).unwrap()))) }
    fn px(d: &Draw, x: u32, y: u32) -> u32 { let p = d.pix.borrow(); let i = ((y * 20 + x) * 4) as usize; argb(&p.data()[i..i + 4]) }
    #[test] fn clips_and_moves() {
        let mut d = canvas();
        d.save();
        d.translate(5.0, 5.0);
        d.clip_rect(0.0, 0.0, 5.0, 5.0);
        d.rect(0.0, 0.0, 15.0, 15.0, &Paint::fill(0xffff0000));
        d.restore();
        assert_eq!((px(&d, 4, 5), px(&d, 5, 5), px(&d, 9, 9), px(&d, 10, 9)), (0, 0xffff0000, 0xffff0000, 0));
    }
    #[test] fn round_clip() {
        let mut d = canvas();
        let mut s = Shape::default();
        s.oval(0.0, 0.0, 20.0, 20.0);
        d.clip_path(&s, false);
        d.rect(0.0, 0.0, 20.0, 20.0, &Paint::fill(0xff00ff00));
        assert_eq!((px(&d, 0, 0), px(&d, 10, 10)), (0, 0xff00ff00));
    }
    #[test] fn svg_paths() {
        let s = Shape::svg("M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2z");
        assert_eq!(s.bounds(), (2.0, 2.0, 22.0, 22.0));
        let a = Shape::svg("M0 10a10 10 0 1 1 20 0").bounds();
        assert!((a.0 - 0.0).abs() < 0.01 && (a.1 - 0.0).abs() < 0.05 && (a.2 - 20.0).abs() < 0.01, "{a:?}");
    }
}
