//! Drawables: colours, shapes, pictures, and the ones made of other drawables.
use super::paint::*;
use super::view::R4;
use super::Ui;
use crate::heap::*;
use crate::res::*;
use crate::vm::*;
use std::rc::Rc;

/// A colour, or a colour for each state: pairs of wanted states and colour, first match wins.
pub type States = Rc<Vec<(Vec<i32>, u32)>>;
pub fn plain(c: u32) -> States { Rc::new(vec![(vec![], c)]) }

// The numbers of android.R.attr.state_*.
pub const PRESSED: i32 = 0x010100a7; pub const FOCUSED: i32 = 0x0101009c; pub const ENABLED: i32 = 0x0101009e; pub const CHECKED: i32 = 0x010100a0; pub const SELECTED: i32 = 0x010100a1; pub const ACTIVATED: i32 = 0x010102fe;
pub fn matches(want: &[i32], have: &[i32]) -> bool { want.iter().all(|w| if *w < 0 { !have.contains(&-w) } else { have.contains(w) }) }
pub fn pick(s: &States, have: &[i32]) -> u32 { s.iter().find(|(w, _)| matches(w, have)).or(s.first()).map_or(0, |x| x.1) }

#[derive(Clone, Default)]
pub struct ShapeInfo { /** 0 rectangle, 1 oval, 2 line, 3 ring */ pub shape: u8, pub color: Option<States>, pub grad: Vec<u32>, pub grad_kind: u8, pub angle: i32, pub grad_r: f32, pub stroke: f32, pub stroke_color: Option<States>, pub dash: (f32, f32), pub radii: [f32; 4], pub w: i32, pub h: i32, pub pad: Option<R4>, pub ring: f32 }
#[derive(Clone)]
pub struct VPath { pub shape: Shape, pub fill: Option<States>, pub grad: Option<Rc<Shade>>, pub stroke: Option<States>, pub width: f32, pub fill_a: f32, pub stroke_a: f32, pub cap: u8, pub join: u8 }
#[derive(Clone)]
pub enum Kind {
    Color(u32), Shape(Box<ShapeInfo>), Image { pix: Pix, gravity: i32, scale: f32, tile: bool }, Nine { pix: Pix, x: Vec<(i32, i32)>, y: Vec<(i32, i32)>, pad: R4, scale: f32 },
    Layers(Vec<(Ref, R4, i32, i32, i32)>), Selector(Vec<(Vec<i32>, Ref)>), Levels(Vec<(i32, i32, Ref)>), Inset(Ref, R4), Vector { w: f32, h: f32, vw: f32, vh: f32, paths: Rc<Vec<VPath>> },
    /** An icon that its phone gives a shape: the background and what is on it. */ Adaptive(Vec<Ref>), Ripple { color: u32, inner: Ref }, /** A part of `inner` as large as the level says: clip and scale. */ Clip(Ref, i32), Rotate(Ref, f32),
    /** The check marks, radio buttons and switches of the default look: 0 check box, 1 radio, 2 arrow down, 3 arrow back, 4 menu dots, 5 hamburger. */ Mark(u8), /** Drawn by the app. */ Custom,
}
pub struct Drawable { pub kind: Kind, pub bounds: R4, pub alpha: u32, pub tint: Option<States>, pub level: i32, pub state: Vec<i32>, pub callback: Ref }
impl Drawable {
    pub fn new(kind: Kind) -> Drawable { Drawable { kind, bounds: (0, 0, 0, 0), alpha: 255, tint: None, level: 0, state: vec![ENABLED], callback: 0 } }
    pub fn refs(&self, add: &mut impl FnMut(Ref)) {
        add(self.callback);
        match &self.kind { Kind::Layers(v) => v.iter().for_each(|x| add(x.0)), Kind::Selector(v) => v.iter().for_each(|x| add(x.1)), Kind::Levels(v) => v.iter().for_each(|x| add(x.2)), Kind::Adaptive(v) => v.iter().for_each(|x| add(*x)), Kind::Inset(r, _) | Kind::Ripple { inner: r, .. } | Kind::Clip(r, _) | Kind::Rotate(r, _) => add(*r), _ => {} }
    }
}
pub fn class_for(k: &Kind) -> &'static str { match k { Kind::Color(_) => "android/graphics/drawable/ColorDrawable", Kind::Shape(_) => "android/graphics/drawable/GradientDrawable", Kind::Image { .. } => "android/graphics/drawable/BitmapDrawable", Kind::Nine { .. } => "android/graphics/drawable/NinePatchDrawable", Kind::Layers(_) => "android/graphics/drawable/LayerDrawable", Kind::Adaptive(_) => "android/graphics/drawable/AdaptiveIconDrawable", Kind::Selector(_) => "android/graphics/drawable/StateListDrawable", Kind::Levels(_) => "android/graphics/drawable/LevelListDrawable", Kind::Inset(..) => "android/graphics/drawable/InsetDrawable", Kind::Vector { .. } => "android/graphics/drawable/VectorDrawable", Kind::Ripple { .. } => "android/graphics/drawable/RippleDrawable", Kind::Clip(..) => "android/graphics/drawable/ClipDrawable", Kind::Rotate(..) => "android/graphics/drawable/RotateDrawable", _ => "android/graphics/drawable/Drawable" } }

fn get(vm: &Vm, d: Ref) -> Option<&Drawable> { match vm.d(d) { Data::Draw(d) => Some(d), _ => None } }
pub fn dw(vm: &mut Vm, d: Ref) -> &mut Drawable { let x = vm.dm(d); if !matches!(x, Data::Draw(_)) { *x = Data::Draw(Box::new(Drawable::new(Kind::Custom))) } match x { Data::Draw(d) => d, _ => unreachable!() } }
pub fn make(vm: &mut Vm, k: Kind) -> Ref { let c = class_for(&k); vm.new(c, Data::Draw(Box::new(Drawable::new(k)))) }

/// The size a drawable wants, -1 if it does not care.
pub fn size(vm: &mut Vm, d: Ref) -> (i32, i32) {
    let Some(x) = get(vm, d) else { return (-1, -1) };
    let den = vm.ui.density;
    match x.kind.clone() {
        Kind::Image { pix, scale, .. } | Kind::Nine { pix, scale, .. } => { let p = pix.borrow(); ((p.width() as f32 * scale + 0.5) as i32, (p.height() as f32 * scale + 0.5) as i32) }
        Kind::Shape(s) => (if s.w > 0 { s.w } else { -1 }, if s.h > 0 { s.h } else { -1 }),
        Kind::Vector { w, h, .. } => ((w + 0.5) as i32, (h + 0.5) as i32),
        Kind::Mark(k) => { let s = ((if k < 2 { 32.0 } else { 24.0 }) * den) as i32; (s, s) }
        Kind::Layers(v) => v.iter().fold((-1, -1), |m, l| { let s = size(vm, l.0); let (w, h) = (if l.2 > 0 { l.2 } else { s.0 }, if l.3 > 0 { l.3 } else { s.1 }); (m.0.max(if w < 0 { -1 } else { w + l.1 .0 + l.1 .2 }), m.1.max(if h < 0 { -1 } else { h + l.1 .1 + l.1 .3 })) }),
        Kind::Adaptive(v) => v.iter().fold((-1, -1), |m, d| { let s = size(vm, *d); (m.0.max(s.0 * 2 / 3), m.1.max(s.1 * 2 / 3)) }),
        Kind::Selector(v) => { let st = x.state.clone(); v.iter().find(|(w, _)| matches(w, &st)).map_or((-1, -1), |x| size(vm, x.1)) }
        Kind::Levels(v) => { let l = x.level; v.iter().find(|x| (x.0..=x.1).contains(&l)).map_or((-1, -1), |x| size(vm, x.2)) }
        Kind::Inset(r, i) => { let s = size(vm, r); (if s.0 < 0 { -1 } else { s.0 + i.0 + i.2 }, if s.1 < 0 { -1 } else { s.1 + i.1 + i.3 }) }
        Kind::Ripple { inner, .. } | Kind::Clip(inner, _) | Kind::Rotate(inner, _) if inner != 0 => size(vm, inner),
        Kind::Custom => { let f = |vm: &mut Vm, s| if vm.overrides(d, s).is_some() { vm.call(d, s, &[]).map_or(-1, |v| v as i32) } else { -1 }; (f(vm, "getIntrinsicWidth()I"), f(vm, "getIntrinsicHeight()I")) }
        _ => (-1, -1),
    }
}
/// The padding a background gives to its view.
pub fn padding(vm: &Vm, d: Ref) -> Option<R4> {
    match &get(vm, d)?.kind { Kind::Nine { pad, scale, .. } => { let f = |v: i32| (v as f32 * scale + 0.5) as i32; Some((f(pad.0), f(pad.1), f(pad.2), f(pad.3))) } Kind::Shape(s) => s.pad, Kind::Inset(r, i) => { let p = padding(vm, *r).unwrap_or_default(); Some((p.0 + i.0, p.1 + i.1, p.2 + i.2, p.3 + i.3)) } Kind::Ripple { inner, .. } => padding(vm, *inner), Kind::Selector(v) => v.iter().find_map(|x| padding(vm, x.1)), Kind::Layers(v) => v.iter().find_map(|x| padding(vm, x.0)), _ => None }
}
pub fn set_state(vm: &mut Vm, d: Ref, st: &[i32]) { if d == 0 { return } let x = dw(vm, d); if x.state == st { return } x.state = st.to_vec(); if matches!(x.kind, Kind::Custom) && vm.overrides(d, "onStateChange([I)Z").is_some() { let c = vm.class("[I"); let a = vm.new_of(c, Data::Ints(st.to_vec())); let _ = vm.call(d, "onStateChange([I)Z", &[a as u64]); } }

fn border(s: &ShapeInfo, st: &[i32]) -> Option<Paint> { let c = s.stroke_color.as_ref().map(|c| pick(c, st))?; (s.stroke > 0.0 && c >> 24 != 0).then(|| Paint { color: c, style: 1, width: s.stroke, dash: if s.dash.0 > 0.0 { vec![s.dash.0, s.dash.1] } else { vec![] }, ..Default::default() }) }

/// Draw into a rectangle. `canvas` is the Canvas object, for drawables that are app code.
pub fn draw(vm: &mut Vm, d: Ref, canvas: Ref, b: R4) -> Result<(), Stop> {
    if d == 0 || b.2 <= b.0 && b.3 <= b.1 { return Ok(()) }
    let x = dw(vm, d);
    let (kind, alpha, st, level) = (x.kind.clone(), x.alpha, x.state.clone(), x.level);
    let tint = x.tint.as_ref().map(|t| pick(t, &st));
    let own = std::mem::replace(&mut x.bounds, b);
    let t = vm.canvas(canvas);
    let (l, tp, r, bt) = (b.0 as f32, b.1 as f32, b.2 as f32, b.3 as f32);
    let fade = |c: u32| with_alpha(tint.unwrap_or(c), alpha as f32 / 255.0);
    let kid = |vm: &mut Vm, k: Ref, b: R4| -> Result<(), Stop> {
        if k == 0 { return Ok(()) }
        set_state(vm, k, &st);
        let x = dw(vm, k);
        x.level = level;
        let old = (x.alpha, x.tint.clone());
        x.alpha = x.alpha * alpha / 255;
        if let Some(c) = tint { x.tint = Some(plain(c)) }
        let r = draw(vm, k, canvas, b);
        let x = dw(vm, k);
        (x.alpha, x.tint) = old;
        r
    };
    match kind {
        Kind::Color(c) => t.borrow_mut().rect(l, tp, r, bt, &Paint::fill(fade(c))),
        Kind::Shape(s) => {
            let h = s.stroke / 2.0;
            let (l, tp, r, bt) = (l + h, tp + h, r - h, bt - h);
            let mut p = Shape::default();
            match s.shape { 1 => p.oval(l, tp, r, bt), 2 => { let y = (tp + bt) / 2.0; p.segs.extend([Seg::M(l, y), Seg::L(r, y)]) } 3 => { let w = if s.ring > 0.0 { s.ring } else { (r - l) / 9.0 }; p.oval(l, tp, r, bt); p.oval(l + w, tp + w, r - w, bt - w); p.even_odd = true } _ => p.rrect(l, tp, r, bt, s.radii.map(|x| (x - h).max(if x > 0.0 { 0.5 } else { 0.0 }))) }
            let mut c = Paint::fill(fade(s.color.as_ref().map_or(0, |c| pick(c, &st))));
            if s.grad.len() > 1 && tint.is_none() {
                let (cx, cy, w, hh) = ((l + r) / 2.0, (tp + bt) / 2.0, (r - l) / 2.0, (bt - tp) / 2.0);
                let fill = match s.grad_kind { 1 => Fill::Radial(cx, cy, if s.grad_r > 0.0 { s.grad_r } else { w.min(hh) }), 2 => Fill::Sweep(cx, cy), _ => { let (dx, dy) = match s.angle.rem_euclid(360) { 0 => (w, 0.0), 45 => (w, -hh), 90 => (0.0, -hh), 135 => (-w, -hh), 180 => (-w, 0.0), 225 => (-w, hh), 270 => (0.0, hh), _ => (w, hh) }; Fill::Linear([cx - dx, cy - dy, cx + dx, cy + dy]) } };
                c = Paint { color: alpha << 24, shade: Some(Rc::new(Shade { fill, colors: s.grad.clone(), at: vec![], tile: 0, pix: None, ts: Default::default() })), ..Default::default() };
            }
            let mut t = t.borrow_mut();
            if s.shape != 2 && (c.color >> 24 != 0 || c.shade.is_some()) { t.shape(&p, &c) }
            if let Some(mut q) = border(&s, &st) { q.color = with_alpha(q.color, alpha as f32 / 255.0); t.shape(&p, &q) }
        }
        Kind::Image { pix, gravity, scale, tile } => {
            let p = pix.borrow();
            let (w, h) = (p.width() as f32, p.height() as f32);
            let paint = Paint { color: alpha << 24, filter: tint, ..Default::default() };
            let mut t = t.borrow_mut();
            if tile { let (mut y, sw, sh) = (tp, w * scale, h * scale); t.save(); t.clip_rect(l, tp, r, bt); while y < bt { let mut x = l; while x < r { t.image(&p, (0.0, 0.0, w, h), (x, y, x + sw, y + sh), &paint); x += sw } y += sh } t.restore() }
            else if gravity == 0x77 || gravity == 0 { t.image(&p, (0.0, 0.0, w, h), (l, tp, r, bt), &paint) }
            else { let q = super::view::gravity_box(gravity, b, (w * scale) as i32, (h * scale) as i32); t.image(&p, (0.0, 0.0, w, h), (q.0 as f32, q.1 as f32, q.2 as f32, q.3 as f32), &paint) }
        }
        Kind::Nine { pix, x, y, scale, .. } => {
            let p = pix.borrow();
            let paint = Paint { color: alpha << 24, filter: tint, ..Default::default() };
            // Columns and rows as (from, to, stretches), then where each lands.
            let cut = |n: i32, s: &[(i32, i32)], len: f32| -> Vec<(f32, f32, f32, f32)> {
                let mut v = vec![]; let mut at = 0;
                for (a, b) in s { if *a > at { v.push((at, *a, false)) } v.push((*a, *b, true)); at = *b }
                if at < n { v.push((at, n, false)) }
                let fixed: f32 = v.iter().filter(|x| !x.2).map(|x| (x.1 - x.0) as f32 * scale).sum();
                let st: f32 = v.iter().filter(|x| x.2).map(|x| (x.1 - x.0) as f32).sum::<f32>().max(1.0);
                let (k, f) = (((len - fixed).max(0.0)) / st, if fixed > len { len / fixed } else { 1.0 });
                let mut o = 0.0;
                v.into_iter().map(|(a, b, s)| { let w = (b - a) as f32 * if s { k } else { scale * f }; let q = (a as f32, b as f32, o, o + w); o += w; q }).collect()
            };
            let (cx, cy) = (cut(p.width() as i32, &x, r - l), cut(p.height() as i32, &y, bt - tp));
            let mut t = t.borrow_mut();
            for j in &cy { for i in &cx { t.image(&p, (i.0, j.0, i.1, j.1), (l + i.2.round(), tp + j.2.round(), l + i.3.round(), tp + j.3.round()), &paint) } }
        }
        Kind::Layers(v) => for (k, i, w, h, g) in v {
            let mut q = (b.0 + i.0, b.1 + i.1, b.2 - i.2, b.3 - i.3);
            if w > 0 || h > 0 || g != 0 { let s = size(vm, k); let g = if g == 0 { 0x33 } else { g }; q = super::view::gravity_box(g, q, if w > 0 { w } else if s.0 > 0 { s.0 } else { q.2 - q.0 }, if h > 0 { h } else if s.1 > 0 { s.1 } else { q.3 - q.1 }) }
            kid(vm, k, q)?
        },
        // Each layer reaches a quarter of the icon's size past every edge, and a rounded square of them is seen.
        Kind::Adaptive(v) => {
            let (x, y) = ((b.2 - b.0) / 4, (b.3 - b.1) / 4);
            let n = t.borrow_mut().save();
            let mut s = Shape::default();
            s.rrect(l, tp, r, bt, [(r - l).min(bt - tp) * 0.225; 4]);
            t.borrow_mut().clip_path(&s, false);
            let mut done = Ok(());
            for k in v { done = done.and_then(|_| kid(vm, k, (b.0 - x, b.1 - y, b.2 + x, b.3 + y))) }
            t.borrow_mut().restore_to(n);
            done?
        }
        Kind::Selector(v) => if let Some(k) = v.iter().find(|(w, _)| matches(w, &st)) { kid(vm, k.1, b)? },
        Kind::Levels(v) => if let Some(k) = v.iter().find(|x| (x.0..=x.1).contains(&level)) { kid(vm, k.2, b)? },
        Kind::Inset(k, i) => kid(vm, k, (b.0 + i.0, b.1 + i.1, b.2 - i.2, b.3 - i.3))?,
        Kind::Clip(k, g) => { let f = level as f32 / 10000.0; let mut q = (l, tp, r, bt); if g & 7 == 5 { q.0 = r - (r - l) * f } else if g & 0x70 == 0x50 && g & 7 == 0 { q.1 = bt - (bt - tp) * f } else { q.2 = l + (r - l) * f } t.borrow_mut().save(); if t.borrow_mut().clip_rect(q.0, q.1, q.2, q.3) { kid(vm, k, b)? } t.borrow_mut().restore() }
        Kind::Rotate(k, a) => { let mut q = t.borrow_mut(); q.save(); q.concat(tiny_skia::Transform::from_rotate_at(a, (l + r) / 2.0, (tp + bt) / 2.0)); drop(q); kid(vm, k, b)?; t.borrow_mut().restore() }
        Kind::Ripple { color, inner } => {
            kid(vm, inner, b)?;
            if st.contains(&PRESSED) { let mut p = Shape::default(); let rad = match get(vm, inner).map(|x| &x.kind) { Some(Kind::Shape(s)) => s.radii, Some(Kind::Inset(k, _)) => match get(vm, *k).map(|x| &x.kind) { Some(Kind::Shape(s)) => s.radii, _ => [0.0; 4] }, _ => [0.0; 4] }; let i = match get(vm, inner).map(|x| &x.kind) { Some(Kind::Inset(_, i)) => *i, _ => (0, 0, 0, 0) }; p.rrect(l + i.0 as f32, tp + i.1 as f32, r - i.2 as f32, bt - i.3 as f32, rad); t.borrow_mut().shape(&p, &Paint::fill(if color >> 24 > 96 { with_alpha(color, 0.35) } else { color })) }
        }
        Kind::Vector { vw, vh, paths, .. } => {
            let mut t = t.borrow_mut();
            t.save();
            t.translate(l, tp);
            t.concat(tiny_skia::Transform::from_scale((r - l) / vw, (bt - tp) / vh));
            for p in paths.iter() {
                let a = alpha as f32 / 255.0;
                if let Some(g) = &p.grad { t.shape(&p.shape, &Paint { color: ((a * p.fill_a * 255.0) as u32) << 24, shade: Some(g.clone()), ..Default::default() }) }
                else if let Some(c) = &p.fill { let c = pick(c, &st); t.shape(&p.shape, &Paint::fill(with_alpha(tint.map_or(c, |x| if c >> 24 == 0 { 0 } else { x }), a * p.fill_a))) }
                if let Some(c) = &p.stroke { if p.width > 0.0 { let c = pick(c, &st); t.shape(&p.shape, &Paint { color: with_alpha(tint.unwrap_or(c), a * p.stroke_a), style: 1, width: p.width, cap: p.cap, join: p.join, ..Default::default() }) } }
            }
            t.restore();
        }
        Kind::Mark(k) => mark(&mut t.borrow_mut(), k, l, tp, r, bt, tint, &st, vm.ui.accent, vm.ui.dark),
        Kind::Custom => { dw(vm, d).bounds = b; if own != b && vm.overrides(d, "onBoundsChange(Landroid/graphics/Rect;)V").is_some() { let q = super::rect(vm, b); vm.call(d, "onBoundsChange(Landroid/graphics/Rect;)V", &[q as u64])?; } vm.call(d, "draw(Landroid/graphics/Canvas;)V", &[canvas as u64])?; }
    }
    Ok(())
}
fn mark(t: &mut Draw, k: u8, l: f32, tp: f32, r: f32, b: f32, tint: Option<u32>, st: &[i32], accent: u32, dark: bool) {
    let u = (r - l).min(b - tp) / 24.0;
    let on = st.contains(&CHECKED);
    let grey = if dark { 0xffb0b0b0 } else { 0xff6b6b6b };
    let c = tint.unwrap_or(if k < 2 && on { accent } else { grey });
    let c = if st.contains(&ENABLED) { c } else { with_alpha(c, 0.4) };
    t.save();
    t.translate((l + r) / 2.0 - 12.0 * u, (tp + b) / 2.0 - 12.0 * u);
    t.concat(tiny_skia::Transform::from_scale(u, u));
    let mut s = Shape::default();
    let line = Paint { color: c, style: 1, width: 2.0, cap: 1, join: 1, ..Default::default() };
    match (k, on) {
        (0, true) => { s.rrect(4.0, 4.0, 20.0, 20.0, [2.5; 4]); t.shape(&s, &Paint::fill(c)); let mut v = Shape::default(); v.segs.extend([Seg::M(7.8, 12.2), Seg::L(10.8, 15.2), Seg::L(16.4, 9.2)]); t.shape(&v, &Paint { color: if is_dark(c) { 0xffffffff } else { 0xff000000 }, ..line }) }
        (0, false) => { s.rrect(5.0, 5.0, 19.0, 19.0, [2.0; 4]); t.shape(&s, &line) }
        (1, _) => { s.oval(4.0, 4.0, 20.0, 20.0); t.shape(&s, &line); if on { let mut v = Shape::default(); v.oval(7.5, 7.5, 16.5, 16.5); t.shape(&v, &Paint::fill(c)) } }
        (2, _) => { s.segs.extend([Seg::M(7.0, 10.0), Seg::L(12.0, 15.0), Seg::L(17.0, 10.0), Seg::Z]); t.shape(&s, &Paint::fill(c)) }
        (3, _) => { s.segs.extend([Seg::M(20.0, 12.0), Seg::L(5.0, 12.0), Seg::M(11.5, 5.5), Seg::L(5.0, 12.0), Seg::L(11.5, 18.5)]); t.shape(&s, &line) }
        (4, _) => { for y in [6.0, 12.0, 18.0] { s.oval(10.3, y - 1.7, 13.7, y + 1.7) } t.shape(&s, &Paint::fill(c)) }
        _ => { for y in [6.5, 12.0, 17.5] { s.segs.extend([Seg::M(4.0, y), Seg::L(20.0, y)]) } t.shape(&s, &line) }
    }
    t.restore();
}

// ---- from resources ------------------------------------------------------------------------

fn state_ids(n: &Node) -> Vec<i32> { n.attrs.iter().filter(|a| a.name.starts_with("state_")).map(|a| if a.val.data != 0 { a.id as i32 } else { -(a.id as i32) }).collect() }

impl Vm {
    pub fn canvas(&mut self, c: Ref) -> Rc<std::cell::RefCell<Draw>> {
        if !matches!(self.d(c), Data::Canvas(_)) { let p = Rc::new(std::cell::RefCell::new(tiny_skia::Pixmap::new(1, 1).unwrap())); *self.dm(c) = Data::Canvas(Box::new(Target { bitmap: 0, d: Rc::new(std::cell::RefCell::new(Draw::new(p))) })) }
        match self.d(c) { Data::Canvas(t) => t.d.clone(), _ => unreachable!() }
    }
    /// The colour, or colours by state, of an attribute's value.
    pub fn states(&mut self, v: Raw) -> Option<States> {
        let v = self.ui.deref(v)?;
        if v.is_color() || v.is_int() { return Some(plain(v.data)) }
        let p = self.ui.text_of(v)?;
        let n = self.ui.xml(&p)?;
        let mut o = vec![];
        for k in &n.kids {
            let c = k.attr("color").map(|a| a.val).and_then(|c| self.states(c));
            let a = k.attr("alpha").and_then(|a| self.ui.deref(a.val)).map_or(1.0, |v| if v.ty == FLOAT { f32::from_bits(v.data) } else { v.data as f32 });
            if let Some(c) = c { let c = pick(&c, &[]); o.push((state_ids(k), with_alpha(c, a))) }
        }
        (!o.is_empty()).then(|| Rc::new(o))
    }
    /// A drawable from an attribute's value: a colour or a reference to a file. 0 if there is none.
    pub fn drawable(&mut self, v: Raw) -> Ref {
        let Some(d) = self.ui.deref(v) else { return 0 };
        if d.is_color() { return make(self, Kind::Color(d.data)) }
        let Some(p) = self.ui.text_of(d) else { return 0 };
        self.drawable_file(&p, v.data)
    }
    pub fn drawable_file(&mut self, p: &str, id: u32) -> Ref {
        if p.ends_with(".xml") { return match self.ui.xml(p) { Some(n) => self.drawable_node(&n), None => 0 } }
        let Some(k) = self.ui.picture(p) else { self.report(format!("picture {p}")); return 0 };
        let d = make(self, k);
        // AppCompat's own pictures are only shapes: it colours them from the theme.
        let paint = match self.ui.table.name(id).as_deref().and_then(|n| n.strip_prefix("drawable/abc_")) {
            Some("textfield_search_activated_mtrl_alpha" | "textfield_activated_mtrl_alpha" | "cab_background_top_mtrl_alpha") => "colorControlActivated",
            Some("textfield_search_default_mtrl_alpha" | "textfield_default_mtrl_alpha") => "colorControlNormal",
            _ => return d,
        };
        let c = super::widget::theme_color(self, paint);
        if let Data::Draw(d) = self.dm(d) { d.tint = c.map(plain) }
        d
    }
    fn px(&mut self, n: &Node, a: &str) -> f32 { n.attr(a).and_then(|a| self.ui.deref(a.val)).map_or(0.0, |v| v.pixels(self.ui.density)) }
    fn child_drawable(&mut self, n: &Node, attr: &str) -> Ref { if let Some(a) = n.attr(attr) { let v = a.val; let d = self.drawable(v); if d != 0 { return d } } n.kids.first().map_or(0, |k| self.drawable_node(k)) }
    pub fn drawable_node(&mut self, n: &Node) -> Ref {
        let num = |vm: &mut Vm, a: &str, def: f32| n.attr(a).and_then(|a| vm.ui.deref(a.val)).map_or(def, |v| if v.ty == FLOAT { f32::from_bits(v.data) } else if v.ty == FRACTION || v.ty == DIMEN { v.complex() } else { v.data as i32 as f32 });
        let k = match &*n.name {
            "shape" => {
                let mut s = ShapeInfo { shape: num(self, "shape", 0.0) as u8, ring: self.px(n, "thickness"), ..Default::default() };
                for k in &n.kids { match &*k.name {
                    "solid" => s.color = k.attr("color").map(|a| a.val).and_then(|c| self.states(c)),
                    "stroke" => { s.stroke = self.px(k, "width"); s.stroke_color = k.attr("color").map(|a| a.val).and_then(|c| self.states(c)); s.dash = (self.px(k, "dashWidth"), self.px(k, "dashGap")) }
                    "corners" => { let r = self.px(k, "radius"); s.radii = ["topLeftRadius", "topRightRadius", "bottomRightRadius", "bottomLeftRadius"].map(|a| if k.attr(a).is_some() { self.px(k, a) } else { r }) }
                    "size" => { s.w = self.px(k, "width") as i32; s.h = self.px(k, "height") as i32 }
                    "padding" => s.pad = Some((self.px(k, "left") as i32, self.px(k, "top") as i32, self.px(k, "right") as i32, self.px(k, "bottom") as i32)),
                    "gradient" => { for a in ["startColor", "centerColor", "endColor"] { if let Some(c) = k.attr(a).map(|a| a.val).and_then(|c| self.states(c)) { s.grad.push(pick(&c, &[])) } } s.grad_kind = k.attr("type").map_or(0, |a| a.val.data as u8); s.angle = k.attr("angle").map_or(0, |a| if a.val.ty == FLOAT { f32::from_bits(a.val.data) as i32 } else { a.val.data as i32 }); s.grad_r = self.px(k, "gradientRadius") }
                    _ => {}
                } }
                Kind::Shape(Box::new(s))
            }
            "selector" | "animated-selector" => Kind::Selector(n.kids.iter().filter(|k| &*k.name == "item").map(|k| (state_ids(k), self.child_drawable(k, "drawable"))).collect()),
            "layer-list" | "transition" => { let mut v = vec![]; for k in &n.kids { let d = self.child_drawable(k, "drawable"); let i = (self.px(k, "left").max(self.px(k, "start")) as i32, self.px(k, "top") as i32, self.px(k, "right").max(self.px(k, "end")) as i32, self.px(k, "bottom") as i32); v.push((d, i, self.px(k, "width") as i32, self.px(k, "height") as i32, k.attr("gravity").map_or(0, |a| a.val.data as i32))); if let Some(id) = k.attr("id") { self.ui.layer_ids.insert(d, id.val.data); } } Kind::Layers(v) }
            "level-list" => { let mut v = vec![]; for k in &n.kids { let d = self.child_drawable(k, "drawable"); let g = |a: &str| k.attr(a).map_or(0, |a| a.val.data as i32); v.push((g("minLevel"), g("maxLevel"), d)) } Kind::Levels(v) }
            "inset" => { let a = self.px(n, "inset") as i32; let f = |vm: &mut Vm, s: &str| if n.attr(s).is_some() { vm.px(n, s) as i32 } else { a }; let i = (f(self, "insetLeft"), f(self, "insetTop"), f(self, "insetRight"), f(self, "insetBottom")); Kind::Inset(self.child_drawable(n, "drawable"), i) }
            "ripple" => { let c = n.attr("color").map(|a| a.val).and_then(|c| self.states(c)).map_or(0x33000000, |c| pick(&c, &[PRESSED, ENABLED])); let mut inner = 0; for k in &n.kids { if k.attr("id").is_none_or(|a| a.val.data != 0x0102002e) { inner = self.child_drawable(k, "drawable") } } Kind::Ripple { color: c, inner } }
            "clip" | "scale" => Kind::Clip(self.child_drawable(n, "drawable"), n.attr("clipOrientation").map_or(3, |a| if a.val.data == 2 { 0x50 } else { 3 })),
            "rotate" | "animated-rotate" => { let a = num(self, "fromDegrees", 0.0); Kind::Rotate(self.child_drawable(n, "drawable"), a) }
            "color" => Kind::Color(n.attr("color").map(|a| a.val).and_then(|c| self.states(c)).map_or(0, |c| pick(&c, &[]))),
            "bitmap" | "nine-patch" => { let Some(a) = n.attr("src") else { return 0 }; let v = a.val; let d = self.drawable(v); if d == 0 { return 0 } let g = n.attr("gravity").map(|a| a.val.data as i32); let tile = n.attr("tileMode").is_some_and(|a| a.val.data == 1); let tint = n.attr("tint").map(|a| a.val).and_then(|c| self.states(c)); let x = dw(self, d); if let Kind::Image { gravity, tile: t, .. } = &mut x.kind { if let Some(g) = g { *gravity = g } *t = tile } if tint.is_some() { x.tint = tint } return d }
            "vector" => self.vector(n),
            "animated-vector" => return n.attr("drawable").map(|a| a.val).map_or(0, |v| self.drawable(v)),
            "animation-list" => return n.kids.first().map_or(0, |k| self.child_drawable(k, "drawable")),
            "adaptive-icon" => Kind::Adaptive(["background", "foreground"].iter().map(|s| n.kids.iter().find(|k| *k.name == **s).map_or(0, |k| self.child_drawable(k, "drawable"))).collect()),
            other => { self.report(format!("drawable <{other}>")); return 0 }
        };
        let alpha = n.attr("alpha").and_then(|a| self.ui.deref(a.val)).filter(|v| v.ty == FLOAT).map(|v| f32::from_bits(v.data));
        let tint = n.attr("tint").map(|a| a.val).and_then(|c| self.states(c));
        let d = make(self, k);
        let x = dw(self, d);
        x.tint = tint;
        if let Some(a) = alpha { x.alpha = (a * 255.0) as u32 }
        d
    }
    fn vector(&mut self, n: &Node) -> Kind {
        fn walk(vm: &mut Vm, n: &Node, ts: tiny_skia::Transform, out: &mut Vec<VPath>) {
            for k in &n.kids {
                let f = |vm: &mut Vm, a: &str, d: f32| k.attr(a).and_then(|a| vm.ui.deref(a.val)).map_or(d, |v| if v.ty == FLOAT { f32::from_bits(v.data) } else { v.data as i32 as f32 });
                if &*k.name == "group" {
                    let (px, py) = (f(vm, "pivotX", 0.0), f(vm, "pivotY", 0.0));
                    let g = tiny_skia::Transform::from_translate(-px, -py).post_scale(f(vm, "scaleX", 1.0), f(vm, "scaleY", 1.0)).post_rotate(f(vm, "rotation", 0.0)).post_translate(f(vm, "translateX", 0.0) + px, f(vm, "translateY", 0.0) + py);
                    walk(vm, k, ts.pre_concat(g), out);
                } else if &*k.name == "path" {
                    let d = k.attr("pathData").and_then(|a| a.text.clone().or_else(|| vm.ui.deref(a.val).and_then(|v| vm.ui.text_of(v)).map(Into::into))).unwrap_or_default();
                    let mut shape = Shape::svg(&d);
                    shape.even_odd = f(vm, "fillType", 0.0) == 1.0;
                    shape.transform(ts);
                    let fc = k.attr("fillColor").map(|a| a.val);
                    // A gradient lives in a file of its own.
                    let grad = fc.and_then(|v| vm.ui.deref(v)).filter(|v| v.ty == STR).and_then(|v| vm.ui.text_of(v)).and_then(|p| vm.ui.xml(&p)).filter(|g| &*g.name == "gradient").map(|g| {
                        let num = |a: &str| g.attr(a).map_or(0.0, |a| f32::from_bits(a.val.data));
                        let (mut colors, mut at) = (vec![], vec![]);
                        for i in &g.kids { if let Some(c) = i.attr("color").map(|a| a.val).and_then(|c| vm.states(c)) { colors.push(pick(&c, &[])); at.push(i.attr("offset").map_or(0.0, |a| f32::from_bits(a.val.data))) } }
                        if colors.is_empty() { for a in ["startColor", "centerColor", "endColor"] { if let Some(c) = g.attr(a).map(|a| a.val).and_then(|c| vm.states(c)) { colors.push(pick(&c, &[])) } } }
                        let fill = match g.attr("type").map_or(0, |a| a.val.data) { 1 => Fill::Radial(num("centerX"), num("centerY"), num("gradientRadius")), 2 => Fill::Sweep(num("centerX"), num("centerY")), _ => Fill::Linear([num("startX"), num("startY"), num("endX"), num("endY")]) };
                        Rc::new(Shade { fill, colors, at, tile: 0, pix: None, ts })
                    });
                    let scale = ts.sx.hypot(ts.ky);
                    let fill = if grad.is_some() { None } else { fc.and_then(|v| vm.states(v)) };
                    out.push(VPath { shape, fill, grad, stroke: k.attr("strokeColor").map(|a| a.val).and_then(|v| vm.states(v)), width: f(vm, "strokeWidth", 0.0) * scale, fill_a: f(vm, "fillAlpha", 1.0), stroke_a: f(vm, "strokeAlpha", 1.0), cap: f(vm, "strokeLineCap", 0.0) as u8, join: f(vm, "strokeLineJoin", 0.0) as u8 });
                }
            }
        }
        let mut v = vec![];
        walk(self, n, Default::default(), &mut v);
        let f = |a: &str| n.attr(a).map_or(24.0, |a| if a.val.ty == FLOAT { f32::from_bits(a.val.data) } else { a.val.data as f32 });
        Kind::Vector { w: self.px(n, "width"), h: self.px(n, "height"), vw: f("viewportWidth").max(0.01), vh: f("viewportHeight").max(0.01), paths: Rc::new(v) }
    }
}
impl Ui {
    /// A picture file from the APK, scaled for the density it was made for.
    pub fn picture(&mut self, p: &str) -> Option<Kind> {
        if let Some(k) = self.pictures.get(p) { return Some(k.clone()) }
        let b = self.zip.read(p)?;
        let from = if p.contains("-nodpi") { self.density } else { [("-xxxhdpi", 4.0), ("-xxhdpi", 3.0), ("-xhdpi", 2.0), ("-tvdpi", 1.33), ("-hdpi", 1.5), ("-ldpi", 0.75)].iter().find(|x| p.contains(x.0)).map_or(1.0, |x| x.1) };
        let scale = self.density / from;
        let nine = if p.ends_with(".9.png") { nine_patch(&b) } else { None };
        let pix = Rc::new(std::cell::RefCell::new(decode(&b)?));
        let k = match nine { Some((x, y, pad)) => Kind::Nine { pix, x, y, pad, scale }, None => Kind::Image { pix, gravity: 0x77, scale, tile: false } };
        if self.pictures.len() > 300 { self.pictures.clear() }
        self.pictures.insert(p.into(), k.clone());
        Some(k)
    }
}
/// The "npTc" chunk that aapt puts in compiled nine-patches: which columns and rows stretch, and the padding.
fn nine_patch(b: &[u8]) -> Option<(Vec<(i32, i32)>, Vec<(i32, i32)>, R4)> {
    let be = |i: usize| b.get(i..i + 4).map(|x| u32::from_be_bytes(x.try_into().unwrap()) as i32);
    let mut i = 8;
    loop {
        let n = be(i)? as usize;
        if b.get(i + 4..i + 8)? == b"npTc" {
            let d = i + 8;
            let (nx, ny) = (*b.get(d + 1)? as usize, *b.get(d + 2)? as usize);
            let pad = (be(d + 12)?, be(d + 20)?, be(d + 16)?, be(d + 24)?);
            let divs = |at: usize, n: usize| (0..n / 2).map(|k| Some((be(at + k * 8)?, be(at + k * 8 + 4)?))).collect::<Option<Vec<_>>>();
            return Some((divs(d + 32, nx)?, divs(d + 32 + nx * 4, ny)?, pad));
        }
        i = i.checked_add(n)?.checked_add(12)?;
    }
}
