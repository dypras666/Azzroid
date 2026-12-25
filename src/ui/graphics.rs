//! android.graphics and android.text: canvas, paint, bitmaps, drawables, and text with looks.
use super::drawable as dr;
pub use super::html::html;
use super::paint::*;
use super::view::{Span, Text};
use super::widget::*;
use super::*;
use std::cell::RefCell;
use tiny_skia::{BlendMode, Pixmap, Transform};

fn f(v: u64) -> f32 { gf(v) }

// ---- helpers other modules use -----------------------------------------------------------------

/// A Typeface: 1 bold, 2 monospaced, 4 italic, added together. The same number gives the same object.
pub fn typeface(vm: &mut Vm, k: u64) -> Ref { let n = format!("typeface{k}"); if let Some(t) = vm.ui.singles.get(&n) { return *t } let t = vm.new("android/graphics/Typeface", Data::None); vm.set(t, "k", k); vm.ui.singles.insert(n, t); t }
pub fn bitmap(vm: &mut Vm, p: Pix) -> Ref { let b = vm.new("android/graphics/Bitmap", Data::Bitmap(p)); vm.set(b, "mutable", 1); b }
pub fn new_bitmap(vm: &mut Vm, w: i32, h: i32) -> Ref { let p = Pixmap::new(w.clamp(1, 8192) as u32, h.clamp(1, 8192) as u32).unwrap(); bitmap(vm, Rc::new(RefCell::new(p))) }
pub fn pixels(vm: &mut Vm, b: Ref) -> Result<Pix, Stop> { match vm.d(b) { Data::Bitmap(p) => Ok(p.clone()), _ if b == 0 => Err(vm.npe("bitmap is null")), _ => Err(vm.throw("java/lang/IllegalStateException", "the bitmap is recycled")) } }
/// The bytes that a picture may grow to: what it had at first.
fn room(vm: &mut Vm, b: Ref) -> Result<u64, Stop> { let n = pixels(vm, b)?.borrow().data().len() as u64; Ok(n.max(vm.get(b, "room"))) }
pub fn canvas_on(vm: &mut Vm, b: Ref) -> Ref { let c = vm.new("android/graphics/Canvas", Data::None); if let Data::Bitmap(p) = vm.d(b) { let d = Draw::new(p.clone()); *vm.dm(c) = Data::Canvas(Box::new(Target { bitmap: b, d: Rc::new(RefCell::new(d)) })) } c }
pub fn bitmap_drawable(vm: &mut Vm, b: Ref) -> Ref { if b == 0 { return 0 } let Ok(pix) = pixels(vm, b) else { return 0 }; let d = dr::make(vm, dr::Kind::Image { pix, gravity: 0x77, scale: 1.0, tile: false }); vm.set(d, "bmp", b as u64); d }
pub fn parse_color(s: &str) -> Option<u32> {
    if let Some(h) = s.strip_prefix('#') {
        if !h.is_ascii() { return None }
        let v = u32::from_str_radix(h, 16).ok()?;
        return match h.len() { 6 => Some(v | 0xff000000), 8 => Some(v), 3 => { let g = |k: u32| (v >> k & 15) * 17; Some(0xff000000 | g(8) << 16 | g(4) << 8 | g(0)) } _ => None };
    }
    Some(match s.to_lowercase().as_str() { "black" => 0xff000000, "darkgray" | "darkgrey" => 0xff444444, "gray" | "grey" => 0xff888888, "lightgray" | "lightgrey" => 0xffcccccc, "white" => 0xffffffff, "red" | "maroon" => if s.eq_ignore_ascii_case("red") { 0xffff0000 } else { 0xff800000 }, "green" => 0xff00ff00, "blue" => 0xff0000ff, "yellow" => 0xffffff00, "cyan" | "aqua" => 0xff00ffff, "magenta" | "fuchsia" => 0xffff00ff, "lime" => 0xff00ff00, "navy" => 0xff000080, "olive" => 0xff808000, "purple" => 0xff800080, "silver" => 0xffc0c0c0, "teal" => 0xff008080, "orange" => 0xffffa500, _ => return None })
}

// ---- paint -------------------------------------------------------------------------------------

pub fn pt(vm: &mut Vm, p: u64) -> &mut Paint { let d = vm.dm(r(p)); if !matches!(d, Data::Paint(_)) { *d = Data::Paint(Box::default()) } match d { Data::Paint(p) => p, _ => unreachable!() } }
fn paint(vm: &mut Vm, p: u64) -> Paint { if p == 0 { Paint { smooth: true, ..Default::default() } } else { pt(vm, p).clone() } }
fn blend(n: i32) -> BlendMode { use BlendMode::*; [Clear, Source, Destination, SourceOver, DestinationOver, SourceIn, DestinationIn, SourceOut, DestinationOut, SourceAtop, DestinationAtop, Xor, Darken, Lighten, Modulate, Screen, Plus, Overlay].get(n as usize).copied().unwrap_or(SourceOver) }
fn blend2(n: i32) -> BlendMode { use BlendMode::*; [Clear, Source, Destination, SourceOver, DestinationOver, SourceIn, DestinationIn, SourceOut, DestinationOut, SourceAtop, DestinationAtop, Xor, Plus, Modulate, Screen, Overlay, Darken, Lighten].get(n as usize).copied().unwrap_or(SourceOver) }
/// A chosen part of any text argument: `at` is where the text is, and start and end may follow it.
fn part(vm: &mut Vm, a: &[u64], m: &Method, at: usize) -> Result<(String, usize), Stop> {
    let x = r(a[at]);
    if x == 0 { return Err(vm.npe("text is null")) }
    let t: Vec<u16> = match vm.d(x) { Data::Chars(c) => c.clone(), Data::Str(s) => s.to_vec(), _ => seq(vm, x)?.encode_utf16().collect() };
    let chars = matches!(vm.d(x), Data::Chars(_));
    if m.argc() > at + 1 && m.p(at) == "I" && m.p(at + 1) == "I" { let s = (a[at + 1] as u32 as usize).min(t.len()); let e = if chars { s + a[at + 2] as u32 as usize } else { a[at + 2] as u32 as usize }.clamp(s, t.len()); return Ok((String::from_utf16_lossy(&t[s..e]), at + 3)) }
    Ok((String::from_utf16_lossy(&t), at + 1))
}
macro_rules! setp { ($n:literal, |$p:ident, $a:ident| $b:expr) => { ($n, (|vm, a, _| { let $a = a; let $p = pt(vm, a[0]); $b; NOTHING }) as Native) } }
const PAINT: Methods = &[
    ("<init>", |vm, a, m| { if m.argc() == 1 && m.p(0) != "I" && a[1] != 0 { let p = pt(vm, a[1]).clone(); *pt(vm, a[0]) = p } else { let k = if m.argc() == 1 { a[1] as i32 } else { 0 }; let p = pt(vm, a[0]); p.aa = k & 1 != 0 || m.argc() == 0; p.smooth = k & 2 != 0 } NOTHING }),
    ("set", |vm, a, _| { let p = pt(vm, a[1]).clone(); *pt(vm, a[0]) = p; NOTHING }), ("reset", |vm, a, _| { *pt(vm, a[0]) = Paint::default(); NOTHING }),
    setp!("setColor", |p, a| p.color = a[1] as u32), ("getColor", |vm, a, _| i(pt(vm, a[0]).color as i32)), setp!("setAlpha", |p, a| p.color = p.color & 0xff_ffff | (a[1] as u32 & 255) << 24), ("getAlpha", |vm, a, _| i((pt(vm, a[0]).color >> 24) as i32)), setp!("setARGB", |p, a| p.color = (a[1] as u32 & 255) << 24 | (a[2] as u32 & 255) << 16 | (a[3] as u32 & 255) << 8 | a[4] as u32 & 255),
    ("setStyle", |vm, a, _| { let n = ord(vm, a[1]); pt(vm, a[0]).style = n.max(0) as u8; NOTHING }), ("getStyle", |vm, a, _| { let n = pt(vm, a[0]).style; constant(vm, "android/graphics/Paint$Style", n as i32) }), setp!("setStrokeWidth", |p, a| p.width = f(a[1])), ("getStrokeWidth", |vm, a, _| fl(pt(vm, a[0]).width)),
    ("setStrokeCap", |vm, a, _| { let n = ord(vm, a[1]); pt(vm, a[0]).cap = n.max(0) as u8; NOTHING }), ("setStrokeJoin", |vm, a, _| { let n = ord(vm, a[1]); pt(vm, a[0]).join = n.max(0) as u8; NOTHING }), ("getStrokeCap", |vm, a, _| { let n = pt(vm, a[0]).cap; constant(vm, "android/graphics/Paint$Cap", n as i32) }),
    ("setTextAlign", |vm, a, _| { let n = ord(vm, a[1]); pt(vm, a[0]).align = n.max(0) as u8; NOTHING }), ("getTextAlign", |vm, a, _| { let n = pt(vm, a[0]).align; constant(vm, "android/graphics/Paint$Align", n as i32) }), setp!("setTextSize", |p, a| p.size = f(a[1])), ("getTextSize", |vm, a, _| fl(pt(vm, a[0]).size)), setp!("setTextScaleX", |p, a| p.scale_x = f(a[1])), setp!("setLetterSpacing", |p, a| p.spacing = f(a[1])),
    ("setTypeface", |vm, a, _| { let k = vm.get(r(a[1]), "k") as u8; let k = if a[1] == 0 { 0 } else { k }; pt(vm, a[0]).face = Face { bold: k & 1 != 0, mono: k & 2 != 0, italic: k & 4 != 0 }; Ok(a[1]) }), ("getTypeface", |vm, a, _| { let x = pt(vm, a[0]).face; o(typeface(vm, x.bold as u64 | (x.mono as u64) << 1 | (x.italic as u64) << 2)) }),
    setp!("setFakeBoldText", |p, a| p.face.bold = a[1] != 0), setp!("setUnderlineText", |p, a| p.underline = a[1] != 0), setp!("setStrikeThruText", |p, a| p.strike = a[1] != 0), setp!("setTextSkewX", |p, a| p.face.italic = f(a[1]) != 0.0), setp!("setAntiAlias", |p, a| p.aa = a[1] != 0), ("isAntiAlias", |vm, a, _| z(pt(vm, a[0]).aa)), setp!("setFilterBitmap", |p, a| p.smooth = a[1] != 0),
    ("setFlags", |vm, a, _| { let p = pt(vm, a[0]); let k = a[1]; p.aa = k & 1 != 0; p.smooth = k & 2 != 0; p.underline = k & 8 != 0; p.strike = k & 16 != 0; NOTHING }), ("getFlags", |vm, a, _| { let p = pt(vm, a[0]); i(p.aa as i32 | (p.smooth as i32) << 1 | (p.underline as i32) << 3 | (p.strike as i32) << 4) }),
    ("setShader", |vm, a, _| { let s = if a[1] == 0 { None } else { match vm.d(r(a[1])) { Data::Any(x) => x.downcast_ref::<Shade>().cloned().map(Rc::new), _ => None } }; pt(vm, a[0]).shade = s; vm.set(r(a[0]), "sh", a[1]); Ok(a[1]) }), ("getShader", |vm, a, _| Ok(vm.get(r(a[0]), "sh"))),
    ("setXfermode", |vm, a, _| { let m = if a[1] == 0 { BlendMode::SourceOver } else { let n = ord(vm, vm.get(r(a[1]), "mode")); blend(n) }; pt(vm, a[0]).mode = m; Ok(a[1]) }), ("setBlendMode", |vm, a, _| { let m = if a[1] == 0 { BlendMode::SourceOver } else { let n = ord(vm, a[1]); blend2(n) }; pt(vm, a[0]).mode = m; NOTHING }),
    ("setColorFilter", |vm, a, _| { let c = if a[1] == 0 || vm.slot(r(a[1]), "color") == usize::MAX { None } else { Some(vm.get(r(a[1]), "color") as u32) }; pt(vm, a[0]).filter = c; Ok(a[1]) }), ("setPathEffect", |vm, a, _| { let (d, at) = if a[1] == 0 { (vec![], 0.0) } else { (match vm.d(r(vm.get(r(a[1]), "gaps"))) { Data::Floats(v) => v.clone(), _ => vec![] }, f(vm.get(r(a[1]), "at"))) }; let p = pt(vm, a[0]); p.dash = d; p.dash_at = at; Ok(a[1]) }),
    setp!("setShadowLayer", |p, a| p.shadow = Some((f(a[1]), f(a[2]), f(a[3]), a[4] as u32))), setp!("clearShadowLayer", |p, _a| p.shadow = None),
    ("measureText", |vm, a, m| { let (s, _) = part(vm, a, m, 1)?; fl(text_width(pt(vm, a[0]), &s)) }), ("ascent", |vm, a, _| { let p = pt(vm, a[0]); fl(font_metrics(p.face, p.size).0) }), ("descent", |vm, a, _| { let p = pt(vm, a[0]); fl(font_metrics(p.face, p.size).1) }), ("getFontSpacing", |vm, a, _| { let p = pt(vm, a[0]); let m = font_metrics(p.face, p.size); fl(m.1 - m.0) }),
    ("getFontMetrics", |vm, a, m| { let p = pt(vm, a[0]); let q = font_metrics(p.face, p.size); let x = if m.argc() == 1 { r(a[1]) } else { vm.new("android/graphics/Paint$FontMetrics", Data::None) }; for (n, v) in [("ascent", q.0), ("descent", q.1), ("top", q.0 * 1.1), ("bottom", q.1 * 1.1), ("leading", 0.0)] { vm.set(x, n, v.to_bits() as u64) } if m.argc() == 1 { fl(q.1 - q.0) } else { o(x) } }),
    ("getFontMetricsInt", |vm, a, m| { let p = pt(vm, a[0]); let q = font_metrics(p.face, p.size); let x = if m.argc() == 1 { r(a[1]) } else { vm.new("android/graphics/Paint$FontMetricsInt", Data::None) }; if x != 0 { for (n, v) in [("ascent", q.0), ("descent", q.1), ("top", q.0 * 1.1), ("bottom", q.1 * 1.1), ("leading", 0.0)] { vm.set(x, n, v.round() as i32 as u32 as u64) } } if m.argc() == 1 { i((q.1 - q.0) as i32) } else { o(x) } }),
    ("getTextBounds", |vm, a, m| { let (s, k) = part(vm, a, m, 1)?; let p = pt(vm, a[0]); let (w, h) = (text_width(p, &s), p.size); let low = s.chars().any(|c| "gjpqy,;()[]{}".contains(c)); set_rect(vm, r(a[k]), if s.is_empty() { (0, 0, 0, 0) } else { ((h * 0.05) as i32, -(h * 0.73) as i32, w.ceil() as i32, if low { (h * 0.21) as i32 } else { 0 }) }); NOTHING }),
    ("breakText", |vm, a, m| { let (s, k) = part(vm, a, m, 1)?; let max = f(a[if m.p(k - 1) == "Z" { k + 1 } else { k }]); let p = pt(vm, a[0]).clone(); let (mut w, mut n) = (0.0, 0); for c in s.chars() { let q = text_width(&p, &c.to_string()); if w + q > max { break } w += q; n += c.len_utf16() as i32 } i(n) }),
    ("getTextWidths", |vm, a, m| { let (s, k) = part(vm, a, m, 1)?; let p = pt(vm, a[0]).clone(); let v: Vec<f32> = s.chars().flat_map(|c| { let w = text_width(&p, &c.to_string()); std::iter::once(w).chain((c.len_utf16() == 2).then_some(0.0)) }).collect(); let n = v.len(); if let Data::Floats(o) = vm.dm(r(a[k])) { for (x, y) in o.iter_mut().zip(v) { *x = y } } i(n as i32) }),
    ("getTextPath", |_, _, _| NOTHING), ("hasGlyph", |_, _, _| z(true)), ("getFillPath", |vm, a, _| { let p = shape(vm, a[1]).clone(); *shape(vm, a[2]) = p; z(true) }),
];

// ---- path and matrix ---------------------------------------------------------------------------

fn shape(vm: &mut Vm, p: u64) -> &mut Shape { let d = vm.dm(r(p)); if !matches!(d, Data::Path(_)) { *d = Data::Path(Box::default()) } match d { Data::Path(p) => p, _ => unreachable!() } }
fn mx(vm: &mut Vm, m: u64) -> &mut Transform { let d = vm.dm(r(m)); if !matches!(d, Data::Matrix(_)) { *d = Data::Matrix(Transform::identity()) } match d { Data::Matrix(t) => t, _ => unreachable!() } }
fn four(vm: &Vm, a: &[u64], m: &Method, at: usize) -> ((f32, f32, f32, f32), usize) { if m.p(at - 1) == "F" { ((f(a[at]), f(a[at + 1]), f(a[at + 2]), f(a[at + 3])), at + 4) } else if m.p(at - 1) == "I" { let g = |k: usize| a[k] as i32 as f32; ((g(at), g(at + 1), g(at + 2), g(at + 3)), at + 4) } else { (any_rect(vm, r(a[at])), at + 1) } }
fn any_rect(vm: &Vm, x: Ref) -> (f32, f32, f32, f32) { if x == 0 { return (0.0, 0.0, 0.0, 0.0) } if vm.native_base(vm.class_of(x)).ends_with("RectF") { get_rectf(vm, x) } else { let b = get_rect(vm, x); (b.0 as f32, b.1 as f32, b.2 as f32, b.3 as f32) } }
fn rel(vm: &mut Vm, a: &[u64]) -> (f32, f32) { shape(vm, a[0]).last() }
/// Cut a path into straight pieces.
fn flat(s: &Shape) -> Vec<Vec<(f32, f32)>> {
    let mut o: Vec<Vec<(f32, f32)>> = vec![];
    for q in &s.segs {
        let p = o.last().and_then(|v| v.last()).copied().unwrap_or((0.0, 0.0));
        let n = 24;
        match *q {
            Seg::M(x, y) => { o.push(vec![(x, y)]); continue }
            _ if o.is_empty() => o.push(vec![(0.0, 0.0)]),
            _ => {}
        }
        let v = o.last_mut().unwrap();
        match *q { Seg::L(x, y) => v.push((x, y)), Seg::Q(a, b, x, y) => for i in 1..=n { let t = i as f32 / n as f32; let u = 1.0 - t; v.push((u * u * p.0 + 2.0 * u * t * a + t * t * x, u * u * p.1 + 2.0 * u * t * b + t * t * y)) }, Seg::C(a, b, c, d, x, y) => for i in 1..=n { let t = i as f32 / n as f32; let u = 1.0 - t; let (k0, k1, k2, k3) = (u * u * u, 3.0 * u * u * t, 3.0 * u * t * t, t * t * t); v.push((k0 * p.0 + k1 * a + k2 * c + k3 * x, k0 * p.1 + k1 * b + k2 * d + k3 * y)) }, Seg::Z => { let s = v[0]; v.push(s) } Seg::M(..) => {} }
    }
    o.retain(|v| v.len() > 1);
    o
}
fn length(v: &[(f32, f32)]) -> f32 { v.windows(2).map(|w| (w[1].0 - w[0].0).hypot(w[1].1 - w[0].1)).sum() }
fn at_length(v: &[(f32, f32)], d: f32) -> ((f32, f32), (f32, f32)) { let mut left = d.max(0.0); for (i, w) in v.windows(2).enumerate() { let n = (w[1].0 - w[0].0).hypot(w[1].1 - w[0].1); if (left <= n || i + 2 == v.len()) && n > 0.0 { let t = (left / n).min(1.0); return ((w[0].0 + (w[1].0 - w[0].0) * t, w[0].1 + (w[1].1 - w[0].1) * t), ((w[1].0 - w[0].0) / n, (w[1].1 - w[0].1) / n)) } left -= n } (v.last().copied().unwrap_or_default(), (1.0, 0.0)) }
const PATH: Methods = &[
    ("<init>", |vm, a, m| { let p = if m.argc() == 1 && a[1] != 0 { shape(vm, a[1]).clone() } else { Shape::default() }; *shape(vm, a[0]) = p; NOTHING }), ("reset", |vm, a, _| { *shape(vm, a[0]) = Shape::default(); NOTHING }), ("rewind", |vm, a, _| { shape(vm, a[0]).segs.clear(); NOTHING }), ("set", |vm, a, _| { let p = shape(vm, a[1]).clone(); *shape(vm, a[0]) = p; NOTHING }), ("isEmpty", |vm, a, _| z(shape(vm, a[0]).segs.is_empty())),
    ("moveTo", |vm, a, _| { shape(vm, a[0]).segs.push(Seg::M(f(a[1]), f(a[2]))); NOTHING }), ("lineTo", |vm, a, _| { shape(vm, a[0]).line(f(a[1]), f(a[2])); NOTHING }), ("quadTo", |vm, a, _| { shape(vm, a[0]).quad(f(a[1]), f(a[2]), f(a[3]), f(a[4])); NOTHING }), ("cubicTo", |vm, a, _| { shape(vm, a[0]).cubic(f(a[1]), f(a[2]), f(a[3]), f(a[4]), f(a[5]), f(a[6])); NOTHING }),
    ("rMoveTo", |vm, a, _| { let p = rel(vm, a); shape(vm, a[0]).segs.push(Seg::M(p.0 + f(a[1]), p.1 + f(a[2]))); NOTHING }), ("rLineTo", |vm, a, _| { let p = rel(vm, a); shape(vm, a[0]).line(p.0 + f(a[1]), p.1 + f(a[2])); NOTHING }), ("rQuadTo", |vm, a, _| { let p = rel(vm, a); shape(vm, a[0]).quad(p.0 + f(a[1]), p.1 + f(a[2]), p.0 + f(a[3]), p.1 + f(a[4])); NOTHING }), ("rCubicTo", |vm, a, _| { let p = rel(vm, a); shape(vm, a[0]).cubic(p.0 + f(a[1]), p.1 + f(a[2]), p.0 + f(a[3]), p.1 + f(a[4]), p.0 + f(a[5]), p.1 + f(a[6])); NOTHING }),
    ("close", |vm, a, _| { shape(vm, a[0]).segs.push(Seg::Z); NOTHING }), ("addRect", |vm, a, m| { let (b, _) = four(vm, a, m, 1); shape(vm, a[0]).rect(b.0, b.1, b.2, b.3); NOTHING }), ("addOval", |vm, a, m| { let (b, _) = four(vm, a, m, 1); shape(vm, a[0]).oval(b.0, b.1, b.2, b.3); NOTHING }), ("addCircle", |vm, a, _| { let (x, y, q) = (f(a[1]), f(a[2]), f(a[3])); shape(vm, a[0]).oval(x - q, y - q, x + q, y + q); NOTHING }),
    ("addRoundRect", |vm, a, m| { let (b, k) = four(vm, a, m, 1); let c = if m.p(k - 1) == "F" { [f(a[k]); 4] } else { match vm.d(r(a[k])) { Data::Floats(v) if v.len() >= 8 => [v[0], v[2], v[4], v[6]], _ => [0.0; 4] } }; shape(vm, a[0]).rrect(b.0, b.1, b.2, b.3, c); NOTHING }),
    ("arcTo", |vm, a, m| { let (b, k) = four(vm, a, m, 1); let force = m.argc() > k + 1 && a[k + 2] != 0; let s = shape(vm, a[0]); let join = !force && !s.segs.is_empty(); s.arc(b.0, b.1, b.2, b.3, f(a[k]), f(a[k + 1]), join); NOTHING }), ("addArc", |vm, a, m| { let (b, k) = four(vm, a, m, 1); shape(vm, a[0]).arc(b.0, b.1, b.2, b.3, f(a[k]), f(a[k + 1]), false); NOTHING }),
    ("addPath", |vm, a, m| { let mut p = shape(vm, a[1]).clone(); if m.argc() == 3 { p.transform(Transform::from_translate(f(a[2]), f(a[3]))) } else if m.argc() == 2 { let t = *mx(vm, a[2]); p.transform(t) } shape(vm, a[0]).segs.extend(p.segs); NOTHING }), ("offset", |vm, a, m| { let t = Transform::from_translate(f(a[1]), f(a[2])); if m.argc() == 3 && a[3] != 0 { let mut p = shape(vm, a[0]).clone(); p.transform(t); *shape(vm, a[3]) = p } else { shape(vm, a[0]).transform(t) } NOTHING }),
    ("transform", |vm, a, m| { let t = *mx(vm, a[1]); let mut p = shape(vm, a[0]).clone(); p.transform(t); let to = if m.argc() == 2 && a[2] != 0 { a[2] } else { a[0] }; *shape(vm, to) = p; NOTHING }), ("computeBounds", |vm, a, _| { let b = shape(vm, a[0]).bounds(); set_rectf(vm, r(a[1]), b); NOTHING }), ("setFillType", |vm, a, _| { let n = ord(vm, a[1]); shape(vm, a[0]).even_odd = n & 1 != 0; NOTHING }), ("setLastPoint", |vm, a, _| { let (x, y) = (f(a[1]), f(a[2])); if let Some(Seg::M(p, q) | Seg::L(p, q) | Seg::Q(_, _, p, q) | Seg::C(_, _, _, _, p, q)) = shape(vm, a[0]).segs.last_mut() { (*p, *q) = (x, y) } NOTHING }), ("incReserve", |_, _, _| NOTHING), ("op", |vm, a, _| { let p = shape(vm, a[1]).clone(); shape(vm, a[0]).segs.extend(p.segs); z(true) }),
];
fn turn(a: &[u64], m: &Method, k: usize, t: Transform) -> Transform { if m.argc() >= k + 2 { let (x, y) = (f(a[k + 1]), f(a[k + 2])); Transform::from_translate(-x, -y).post_concat(t).post_translate(x, y) } else { t } }
fn op(vm: &mut Vm, a: &[u64], m: &Method) -> R {
    let n = &*m.info.name;
    let t = if n.ends_with("Translate") { Transform::from_translate(f(a[1]), f(a[2])) } else if n.ends_with("Scale") { turn(a, m, 2, Transform::from_scale(f(a[1]), f(a[2]))) } else if n.ends_with("Rotate") { turn(a, m, 1, Transform::from_rotate(f(a[1]))) } else if n.ends_with("Skew") { turn(a, m, 2, Transform::from_row(1.0, f(a[2]), f(a[1]), 1.0, 0.0, 0.0)) } else { *mx(vm, a[1]) };
    let me = mx(vm, a[0]);
    *me = if n.starts_with("pre") { me.pre_concat(t) } else if n.starts_with("post") { me.post_concat(t) } else { t };
    z(true)
}
fn map_floats(vm: &mut Vm, a: &[u64], m: &Method, vec: bool) -> R { let mut t = *mx(vm, a[0]); if vec { t.tx = 0.0; t.ty = 0.0 } let (to, from) = if m.argc() == 1 { (a[1], a[1]) } else { (a[1], a[2]) }; let v = match vm.d(r(from)) { Data::Floats(v) => v.clone(), _ => vec![] }; if let Data::Floats(o) = vm.dm(r(to)) { for (q, p) in o.chunks_exact_mut(2).zip(v.chunks_exact(2)) { q[0] = p[0] * t.sx + p[1] * t.kx + t.tx; q[1] = p[0] * t.ky + p[1] * t.sy + t.ty } } NOTHING }
const MATRIX: Methods = &[
    ("<init>", |vm, a, m| { let t = if m.argc() == 1 && a[1] != 0 { *mx(vm, a[1]) } else { Transform::identity() }; *mx(vm, a[0]) = t; NOTHING }), ("reset", |vm, a, _| { *mx(vm, a[0]) = Transform::identity(); NOTHING }), ("isIdentity", |vm, a, _| z(mx(vm, a[0]).is_identity())),
    ("set", op), ("setTranslate", op), ("setScale", op), ("setRotate", op), ("setSkew", op), ("preTranslate", op), ("preScale", op), ("preRotate", op), ("preSkew", op), ("preConcat", op), ("postTranslate", op), ("postScale", op), ("postRotate", op), ("postSkew", op), ("postConcat", op),
    ("setConcat", |vm, a, _| { let (x, y) = (*mx(vm, a[1]), *mx(vm, a[2])); *mx(vm, a[0]) = x.pre_concat(y); z(true) }), ("invert", |vm, a, _| match mx(vm, a[0]).invert() { Some(t) => { *mx(vm, a[1]) = t; z(true) } None => z(false) }), ("mapPoints", |vm, a, m| map_floats(vm, a, m, false)), ("mapVectors", |vm, a, m| map_floats(vm, a, m, true)), ("mapRadius", |vm, a, _| { let t = *mx(vm, a[0]); fl(f(a[1]) * (t.sx * t.sy - t.kx * t.ky).abs().sqrt()) }),
    ("mapRect", |vm, a, m| { let t = *mx(vm, a[0]); let b = get_rectf(vm, r(a[m.argc()])); let mut s = Shape::default(); s.rect(b.0, b.1, b.2, b.3); s.transform(t); let b = s.bounds(); set_rectf(vm, r(a[1]), b); z(true) }), ("getValues", |vm, a, _| { let t = *mx(vm, a[0]); if let Data::Floats(v) = vm.dm(r(a[1])) { for (x, y) in v.iter_mut().zip([t.sx, t.kx, t.tx, t.ky, t.sy, t.ty, 0.0, 0.0, 1.0]) { *x = y } } NOTHING }), ("setValues", |vm, a, _| { if let Data::Floats(v) = vm.d(r(a[1])) { if v.len() >= 6 { let t = Transform { sx: v[0], kx: v[1], tx: v[2], ky: v[3], sy: v[4], ty: v[5] }; *mx(vm, a[0]) = t } } NOTHING }),
    ("setRectToRect", |vm, a, _| { let (s, d, k) = (any_rect(vm, r(a[1])), any_rect(vm, r(a[2])), ord(vm, a[3])); let (sw, sh, dw, dh) = (s.2 - s.0, s.3 - s.1, d.2 - d.0, d.3 - d.1); if sw <= 0.0 || sh <= 0.0 { return z(false) } let (mut x, mut y) = (dw / sw, dh / sh); let (mut tx, mut ty) = (d.0, d.1); if k > 0 { let q = x.min(y); let (ex, ey) = (dw - sw * q, dh - sh * q); let part = [0.0, 0.0, 0.5, 1.0][k as usize & 3]; tx += ex * part; ty += ey * part; x = q; y = q } *mx(vm, a[0]) = Transform::from_translate(-s.0, -s.1).post_scale(x, y).post_translate(tx, ty); z(true) }),
];

// ---- canvas ------------------------------------------------------------------------------------

fn with(vm: &mut Vm, a: &[u64], p: u64, go: impl FnOnce(&mut Draw, &Paint)) -> R { let p = paint(vm, p); let c = vm.canvas(r(a[0])); go(&mut c.borrow_mut(), &p); NOTHING }
fn boxed_shape(vm: &mut Vm, a: &[u64], m: &Method, make: impl FnOnce(&mut Shape, (f32, f32, f32, f32), &[u64])) -> R { let (b, k) = four(vm, a, m, 1); let mut s = Shape::default(); make(&mut s, b, &a[k..]); with(vm, a, a[m.argc()], |d, p| d.shape(&s, p)) }
const CANVAS: Methods = &[
    ("<init>", |vm, a, m| { if m.argc() == 1 { let p = pixels(vm, r(a[1]))?; *vm.dm(r(a[0])) = Data::Canvas(Box::new(Target { bitmap: r(a[1]), d: Rc::new(RefCell::new(Draw::new(p))) })) } NOTHING }), ("setBitmap", |vm, a, _| { if a[1] == 0 { *vm.dm(r(a[0])) = Data::None } else { let p = pixels(vm, r(a[1]))?; *vm.dm(r(a[0])) = Data::Canvas(Box::new(Target { bitmap: r(a[1]), d: Rc::new(RefCell::new(Draw::new(p))) })) } NOTHING }),
    ("getWidth", |vm, a, _| i(vm.canvas(r(a[0])).borrow().size().0)), ("getHeight", |vm, a, _| i(vm.canvas(r(a[0])).borrow().size().1)), ("isHardwareAccelerated", |_, _, _| z(false)), ("getDensity", |_, _, _| i(0)), ("setDrawFilter", |_, _, _| NOTHING),
    ("save", |vm, a, _| i(vm.canvas(r(a[0])).borrow_mut().save() as i32)), ("restore", |vm, a, _| { vm.canvas(r(a[0])).borrow_mut().restore(); NOTHING }), ("restoreToCount", |vm, a, _| { vm.canvas(r(a[0])).borrow_mut().restore_to(a[1] as i32 as usize); NOTHING }), ("getSaveCount", |vm, a, _| i(vm.canvas(r(a[0])).borrow().depth() as i32)),
    ("saveLayer", |vm, a, m| { let k = (1..=m.argc()).find(|k| m.p(k - 1).ends_with("Paint;")).unwrap_or(0); let p = paint(vm, if k > 0 { a[k] } else { 0 }); i(vm.canvas(r(a[0])).borrow_mut().layer(p.color >> 24, p.mode) as i32) }), ("saveLayerAlpha", |vm, a, m| { let k = if m.p(0) == "F" { 5 } else { 2 }; i(vm.canvas(r(a[0])).borrow_mut().layer(a[k] as u32 & 255, BlendMode::SourceOver) as i32) }),
    ("translate", |vm, a, _| { vm.canvas(r(a[0])).borrow_mut().translate(f(a[1]), f(a[2])); NOTHING }), ("scale", |vm, a, m| { let t = turn(a, m, 2, Transform::from_scale(f(a[1]), f(a[2]))); vm.canvas(r(a[0])).borrow_mut().concat(t); NOTHING }), ("rotate", |vm, a, m| { let t = turn(a, m, 1, Transform::from_rotate(f(a[1]))); vm.canvas(r(a[0])).borrow_mut().concat(t); NOTHING }), ("skew", |vm, a, _| { vm.canvas(r(a[0])).borrow_mut().concat(Transform::from_row(1.0, f(a[2]), f(a[1]), 1.0, 0.0, 0.0)); NOTHING }), ("concat", |vm, a, _| { if a[1] != 0 { let t = *mx(vm, a[1]); vm.canvas(r(a[0])).borrow_mut().concat(t) } NOTHING }),
    ("setMatrix", |vm, a, _| { let t = if a[1] == 0 { Transform::identity() } else { *mx(vm, a[1]) }; vm.canvas(r(a[0])).borrow_mut().set_ts(t); NOTHING }), ("getMatrix", |vm, a, m| { let t = vm.canvas(r(a[0])).borrow().ts(); if m.argc() == 1 { *mx(vm, a[1]) = t; NOTHING } else { o(vm.new("android/graphics/Matrix", Data::Matrix(t))) } }),
    ("clipRect", |vm, a, m| { let (b, _) = four(vm, a, m, 1); z(vm.canvas(r(a[0])).borrow_mut().clip_rect(b.0, b.1, b.2, b.3)) }), ("clipPath", |vm, a, m| { let s = shape(vm, a[1]).clone(); let out = m.argc() > 1 && ord(vm, a[2]) == 0; z(vm.canvas(r(a[0])).borrow_mut().clip_path(&s, out)) }), ("clipOutPath", |vm, a, _| { let s = shape(vm, a[1]).clone(); z(vm.canvas(r(a[0])).borrow_mut().clip_path(&s, true)) }), ("clipOutRect", |vm, a, m| { let (b, _) = four(vm, a, m, 1); let mut s = Shape::default(); s.rect(b.0, b.1, b.2, b.3); z(vm.canvas(r(a[0])).borrow_mut().clip_path(&s, true)) }),
    ("getClipBounds", |vm, a, m| { let b = vm.canvas(r(a[0])).borrow().clip_bounds(); let b = (b.0.floor() as i32, b.1.floor() as i32, b.2.ceil() as i32, b.3.ceil() as i32); if m.argc() == 1 { set_rect(vm, r(a[1]), b); z(b.0 < b.2) } else { o(rect(vm, b)) } }), ("quickReject", |vm, a, m| { let (b, _) = four(vm, a, m, 1); let c = vm.canvas(r(a[0])).borrow().clip_bounds(); z(b.2 <= c.0 || b.0 >= c.2 || b.3 <= c.1 || b.1 >= c.3) }),
    ("drawColor", |vm, a, m| { let mode = if m.argc() == 2 { let n = ord(vm, a[2]); if m.p(1).contains("PorterDuff") { blend(n) } else { blend2(n) } } else { BlendMode::SourceOver }; vm.canvas(r(a[0])).borrow_mut().fill_all(a[1] as u32, mode); NOTHING }), ("drawARGB", |vm, a, _| { let c = (a[1] as u32 & 255) << 24 | (a[2] as u32 & 255) << 16 | (a[3] as u32 & 255) << 8 | a[4] as u32 & 255; vm.canvas(r(a[0])).borrow_mut().fill_all(c, BlendMode::SourceOver); NOTHING }), ("drawRGB", |vm, a, _| { let c = 0xff000000 | (a[1] as u32 & 255) << 16 | (a[2] as u32 & 255) << 8 | a[3] as u32 & 255; vm.canvas(r(a[0])).borrow_mut().fill_all(c, BlendMode::SourceOver); NOTHING }),
    ("drawPaint", |vm, a, _| with(vm, a, a[1], |d, p| { let b = d.clip_bounds(); d.rect(b.0, b.1, b.2, b.3, &Paint { style: 0, ..p.clone() }) })), ("drawRect", |vm, a, m| { let (b, k) = four(vm, a, m, 1); with(vm, a, a[k], |d, p| d.rect(b.0, b.1, b.2, b.3, p)) }),
    ("drawRoundRect", |vm, a, m| boxed_shape(vm, a, m, |s, b, a| s.rrect(b.0, b.1, b.2, b.3, [f(a[0]); 4]))), ("drawOval", |vm, a, m| boxed_shape(vm, a, m, |s, b, _| s.oval(b.0, b.1, b.2, b.3))), ("drawCircle", |vm, a, _| { let (x, y, q) = (f(a[1]), f(a[2]), f(a[3])); if q <= 0.0 { return NOTHING } let mut s = Shape::default(); s.oval(x - q, y - q, x + q, y + q); with(vm, a, a[4], |d, p| d.shape(&s, p)) }),
    ("drawArc", |vm, a, m| boxed_shape(vm, a, m, |s, b, a| { let pie = a[2] != 0; if pie && f(a[1]).abs() < 360.0 { s.segs.push(Seg::M((b.0 + b.2) / 2.0, (b.1 + b.3) / 2.0)); s.arc(b.0, b.1, b.2, b.3, f(a[0]), f(a[1]), true); s.segs.push(Seg::Z) } else { s.arc(b.0, b.1, b.2, b.3, f(a[0]), f(a[1]), false) } })),
    ("drawLine", |vm, a, _| { let mut s = Shape::default(); s.segs.extend([Seg::M(f(a[1]), f(a[2])), Seg::L(f(a[3]), f(a[4]))]); with(vm, a, a[5], |d, p| d.shape(&s, &Paint { style: 1, ..p.clone() })) }), ("drawLines", |vm, a, m| { let v = floats(vm, a, m); let mut s = Shape::default(); for q in v.chunks_exact(4) { s.segs.extend([Seg::M(q[0], q[1]), Seg::L(q[2], q[3])]) } with(vm, a, a[m.argc()], |d, p| d.shape(&s, &Paint { style: 1, ..p.clone() })) }),
    ("drawPoint", |vm, a, _| { let (x, y) = (f(a[1]), f(a[2])); with(vm, a, a[3], |d, p| dots(d, p, &[x, y])) }), ("drawPoints", |vm, a, m| { let v = floats(vm, a, m); with(vm, a, a[m.argc()], |d, p| dots(d, p, &v)) }), ("drawPath", |vm, a, _| { let s = shape(vm, a[1]).clone(); with(vm, a, a[2], |d, p| d.shape(&s, p)) }),
    ("drawText", |vm, a, m| { let (s, k) = part(vm, a, m, 1)?; let (x, y) = (f(a[k]), f(a[k + 1])); with(vm, a, a[k + 2], |d, p| { if p.style == 1 && p.width > 0.0 { outline_text(d, &s, x, y, p) } else { d.text(&s, x, y, p); } }) }), ("drawTextRun", |vm, a, m| { let (s, _) = part(vm, a, m, 1)?; let k = m.argc(); let (x, y) = (f(a[k - 3]), f(a[k - 2])); with(vm, a, a[k], |d, p| { d.text(&s, x, y, p); }) }),
    ("drawTextOnPath", |vm, a, m| { let (s, k) = part(vm, a, m, 1)?; let sh = shape(vm, a[k]).clone(); let (h, v) = (f(a[k + 1]), f(a[k + 2])); with(vm, a, a[k + 3], |d, p| { let Some(l) = flat(&sh).into_iter().next() else { return }; let all = length(&l); let q = Paint { align: 0, ..p.clone() }; let w = text_width(&q, &s); let mut at = h + match p.align { 1 => (all - w) / 2.0, 2 => all - w, _ => 0.0 }; for c in s.chars() { let t = c.to_string(); let cw = text_width(&q, &t); let (o, n) = at_length(&l, at + cw / 2.0); d.save(); d.translate(o.0, o.1); d.concat(Transform::from_rotate(n.1.atan2(n.0).to_degrees())); d.text(&t, -cw / 2.0, v, &q); d.restore(); at += cw } }) }),
    ("drawBitmap", |vm, a, m| {
        let b = pixels(vm, r(a[1]));
        if m.p(0) != "Landroid/graphics/Bitmap;" { let v = match vm.d(r(a[1])) { Data::Ints(v) => v.clone(), _ => return NOTHING }; let (off, st, w, h) = (a[2] as i32, a[3] as i32, a[6] as i32, a[7] as i32); let g = |k: usize| if m.p(k - 1) == "F" { f(a[k]) } else { a[k] as i32 as f32 }; let (x, y) = (g(4), g(5)); let Some(mut p) = Pixmap::new(w.max(1) as u32, h.max(1) as u32) else { return NOTHING }; for r_ in 0..h { for c in 0..w { if let Some(q) = v.get((off + r_ * st + c) as usize) { put(&mut p, (r_ * w + c) as usize, *q as u32) } } } return with(vm, a, a[9], |d, q| d.image(&p, (0.0, 0.0, w as f32, h as f32), (x, y, x + w as f32, y + h as f32), q)) }
        let b = b?;
        let (w, h) = { let p = b.borrow(); (p.width() as f32, p.height() as f32) };
        let all = (0.0, 0.0, w, h);
        if m.p(1) == "F" { let (x, y) = (f(a[2]), f(a[3])); return with(vm, a, a[4], |d, p| d.image(&b.borrow(), all, (x, y, x + w, y + h), p)) }
        if m.p(1).ends_with("Matrix;") { let t = *mx(vm, a[2]); return with(vm, a, a[3], |d, p| { d.save(); d.concat(t); d.image(&b.borrow(), all, all, p); d.restore() }) }
        let s = if a[2] == 0 { all } else { any_rect(vm, r(a[2])) };
        let t = any_rect(vm, r(a[3]));
        with(vm, a, a[4], |d, p| d.image(&b.borrow(), s, t, p))
    }),
    ("drawPicture", |_, _, _| NOTHING), ("drawVertices", |_, _, _| NOTHING), ("drawBitmapMesh", |_, _, _| NOTHING),
];
fn floats(vm: &mut Vm, a: &[u64], m: &Method) -> Vec<f32> { match vm.d(r(a[1])) { Data::Floats(v) if m.argc() == 4 => { let s = (a[2] as u32 as usize).min(v.len()); v[s..(s + a[3] as u32 as usize).min(v.len())].to_vec() } Data::Floats(v) => v.clone(), _ => vec![] } }
fn dots(d: &mut Draw, p: &Paint, v: &[f32]) { let w = p.width.max(1.0) / 2.0; let q = Paint { style: 0, ..p.clone() }; for c in v.chunks_exact(2) { if p.cap == 1 { let mut s = Shape::default(); s.oval(c[0] - w, c[1] - w, c[0] + w, c[1] + w); d.shape(&s, &q) } else { d.rect(c[0] - w, c[1] - w, c[0] + w, c[1] + w, &q) } } }
/// The edge of letters: the text drawn around itself.
fn outline_text(d: &mut Draw, s: &str, x: f32, y: f32, p: &Paint) { let w = p.width / 2.0; let q = Paint { style: 0, shadow: None, ..p.clone() }; let n = if w > 2.0 { 12 } else { 8 }; for i in 0..n { let t = i as f32 / n as f32 * std::f32::consts::TAU; d.text(s, x + w * t.cos(), y + w * t.sin(), &q); } }

// ---- bitmaps -----------------------------------------------------------------------------------

fn put(p: &mut Pixmap, i: usize, c: u32) { let a = c >> 24; let f = |v: u32| ((v & 255) * a / 255) as u8; if let Some(q) = p.data_mut().get_mut(i * 4..i * 4 + 4) { q.copy_from_slice(&[f(c >> 16), f(c >> 8), f(c), a as u8]) } }
fn scaled(p: &Pixmap, w: i32, h: i32, smooth: bool) -> Option<Pixmap> {
    let (w, h) = (w.clamp(1, 8192) as u32, h.clamp(1, 8192) as u32);
    let mut o = Pixmap::new(w, h)?;
    if w * 2 < p.width() || h * 2 < p.height() {
        // Averaging keeps small pictures of large ones clean.
        let (pw, ph) = (p.width() as u64, p.height() as u64);
        for y in 0..h as u64 { for x in 0..w as u64 { let (x0, x1, y0, y1) = (x * pw / w as u64, ((x + 1) * pw).div_ceil(w as u64).min(pw), y * ph / h as u64, ((y + 1) * ph).div_ceil(h as u64).min(ph)); let mut s = [0u32; 4]; let mut n = 0; for b in y0..y1 { for a in x0..x1 { let i = ((b * pw + a) * 4) as usize; for k in 0..4 { s[k] += p.data()[i + k] as u32 } n += 1 } } let i = ((y * w as u64 + x) * 4) as usize; for k in 0..4 { o.data_mut()[i + k] = (s[k] / n.max(1)) as u8 } } }
        return Some(o);
    }
    let q = tiny_skia::PixmapPaint { quality: if smooth { tiny_skia::FilterQuality::Bilinear } else { tiny_skia::FilterQuality::Nearest }, ..Default::default() };
    o.draw_pixmap(0, 0, p.as_ref(), &q, Transform::from_scale(w as f32 / p.width() as f32, h as f32 / p.height() as f32), None);
    Some(o)
}
fn cut(vm: &mut Vm, p: &Pixmap, b: (i32, i32, i32, i32), t: Option<Transform>) -> Result<Pixmap, Stop> {
    if b.0 < 0 || b.1 < 0 || b.2 <= 0 || b.3 <= 0 || b.0 + b.2 > p.width() as i32 || b.1 + b.3 > p.height() as i32 { return Err(vm.throw("java/lang/IllegalArgumentException", "x + width must be <= bitmap.width()")) }
    let mut o = Pixmap::new(b.2 as u32, b.3 as u32).unwrap();
    for y in 0..b.3 as usize { let s = ((y + b.1 as usize) * p.width() as usize + b.0 as usize) * 4; let n = b.2 as usize * 4; o.data_mut()[y * n..(y + 1) * n].copy_from_slice(&p.data()[s..s + n]) }
    let Some(t) = t.filter(|t| !t.is_identity()) else { return Ok(o) };
    let mut s = Shape::default();
    s.rect(0.0, 0.0, b.2 as f32, b.3 as f32);
    s.transform(t);
    let q = s.bounds();
    let mut n = Pixmap::new((q.2 - q.0).round().clamp(1.0, 8192.0) as u32, (q.3 - q.1).round().clamp(1.0, 8192.0) as u32).unwrap();
    n.draw_pixmap(0, 0, o.as_ref(), &tiny_skia::PixmapPaint { quality: tiny_skia::FilterQuality::Bilinear, ..Default::default() }, t.post_translate(-q.0, -q.1), None);
    Ok(n)
}
fn wrap(vm: &mut Vm, p: Pixmap) -> R { o(bitmap(vm, Rc::new(RefCell::new(p)))) }
fn encode(p: &Pixmap, kind: i32, quality: i32) -> Vec<u8> {
    let mut v = std::io::Cursor::new(vec![]);
    let px: Vec<u8> = p.data().chunks_exact(4).flat_map(|q| { let c = argb(q); [(c >> 16) as u8, (c >> 8) as u8, c as u8, (c >> 24) as u8] }).collect();
    let Some(im) = image::RgbaImage::from_raw(p.width(), p.height(), px) else { return vec![] };
    if kind == 0 { let rgb = image::DynamicImage::ImageRgba8(im).into_rgb8(); let _ = image::codecs::jpeg::JpegEncoder::new_with_quality(&mut v, quality.clamp(1, 100) as u8).encode_image(&rgb); } else { let _ = im.write_to(&mut v, if kind == 1 { image::ImageFormat::Png } else { image::ImageFormat::WebP }); }
    v.into_inner()
}
const BITMAP: Methods = &[
    ("createBitmap", |vm, a, m| match m.p(0) {
        "I" => { if (a[0] as i32) <= 0 || (a[1] as i32) <= 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "width and height must be > 0")) } o(new_bitmap(vm, a[0] as i32, a[1] as i32)) }
        "[I" => { let v = match vm.d(r(a[0])) { Data::Ints(v) => v.clone(), _ => vec![] }; let (off, st, w, h) = if m.argc() == 6 { (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32) } else { (0, a[1] as i32, a[1] as i32, a[2] as i32) }; let b = new_bitmap(vm, w, h); let p = pixels(vm, b)?; for y in 0..h { for x in 0..w { if let Some(c) = v.get((off + y * st + x) as usize) { put(&mut p.borrow_mut(), (y * w + x) as usize, *c as u32) } } } o(b) }
        "Landroid/util/DisplayMetrics;" => o(new_bitmap(vm, a[1] as i32, a[2] as i32)),
        _ => { let p = pixels(vm, r(a[0]))?; let p = p.borrow().clone(); if m.argc() == 1 { return wrap(vm, p) } let t = if m.argc() >= 6 && a[5] != 0 { Some(*mx(vm, a[5])) } else { None }; let q = cut(vm, &p, (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32), t)?; wrap(vm, q) }
    }),
    ("createScaledBitmap", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let q = scaled(&p.borrow(), a[1] as i32, a[2] as i32, a[3] != 0); match q { Some(q) => wrap(vm, q), None => NOTHING } }), ("copy", |vm, a, _| { let p = pixels(vm, r(a[0]))?.borrow().clone(); wrap(vm, p) }), ("extractAlpha", |vm, a, _| { let p = pixels(vm, r(a[0]))?.borrow().clone(); wrap(vm, p) }),
    ("getWidth", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let w = p.borrow().width(); i(w as i32) }), ("getHeight", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let h = p.borrow().height(); i(h as i32) }), ("getScaledWidth", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let w = p.borrow().width(); i(w as i32) }), ("getScaledHeight", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let h = p.borrow().height(); i(h as i32) }),
    ("getPixel", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let p = p.borrow(); let (x, y) = (a[1] as i32, a[2] as i32); if x < 0 || y < 0 || x >= p.width() as i32 || y >= p.height() as i32 { return Err(vm.throw("java/lang/IllegalArgumentException", "x must be < bitmap.width()")) } let k = ((y * p.width() as i32 + x) * 4) as usize; i(argb(&p.data()[k..k + 4]) as i32) }), ("setPixel", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let mut p = p.borrow_mut(); let (x, y, w) = (a[1] as i32, a[2] as i32, p.width() as i32); if x >= 0 && y >= 0 && x < w && y < p.height() as i32 { put(&mut p, (y * w + x) as usize, a[3] as u32) } dirty(vm); NOTHING }),
    ("getPixels", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let p = p.borrow(); let (off, st, x, y, w, h) = (a[2] as i32, a[3] as i32, a[4] as i32, a[5] as i32, a[6] as i32, a[7] as i32); if let Data::Ints(v) = vm.dm(r(a[1])) { for b in 0..h { for c in 0..w { let k = (((y + b) * p.width() as i32 + x + c) * 4) as usize; if let (Some(o), Some(q)) = (v.get_mut((off + b * st + c) as usize), p.data().get(k..k + 4)) { *o = argb(q) as i32 } } } } NOTHING }),
    ("setPixels", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let mut p = p.borrow_mut(); let (off, st, x, y, w, h) = (a[2] as i32, a[3] as i32, a[4] as i32, a[5] as i32, a[6] as i32, a[7] as i32); let pw = p.width() as i32; if let Data::Ints(v) = vm.d(r(a[1])) { for b in 0..h { for c in 0..w { if let Some(q) = v.get((off + b * st + c) as usize) { put(&mut p, ((y + b) * pw + x + c) as usize, *q as u32) } } } } dirty(vm); NOTHING }),
    ("eraseColor", |vm, a, _| { let p = pixels(vm, r(a[0]))?; p.borrow_mut().fill(color(a[1] as u32)); dirty(vm); NOTHING }), ("recycle", |vm, a, _| { *vm.dm(r(a[0])) = Data::None; NOTHING }), ("isRecycled", |vm, a, _| z(!matches!(vm.d(r(a[0])), Data::Bitmap(_)))), ("isMutable", |vm, a, _| z(vm.get(r(a[0]), "mutable") != 0)), ("getConfig", |vm, _, _| constant(vm, "android/graphics/Bitmap$Config", 3)), ("hasAlpha", |_, _, _| z(true)), ("setHasAlpha", |_, _, _| NOTHING), ("setDensity", |_, _, _| NOTHING), ("getDensity", |vm, _, _| i((vm.ui.density * 160.0) as i32)), ("prepareToDraw", |_, _, _| NOTHING),
    ("getByteCount", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let n = p.borrow().data().len(); i(n as i32) }), ("getAllocationByteCount", |vm, a, _| { let n = room(vm, r(a[0]))?; i(n as i32) }),
    ("reconfigure", |vm, a, _| {
        let (w, h) = (a[1] as i32, a[2] as i32);
        if w <= 0 || h <= 0 { return Err(vm.throw("java/lang/IllegalArgumentException", "width and height must be > 0")) }
        let (p, had) = (pixels(vm, r(a[0]))?, room(vm, r(a[0]))?);
        if vm.get(r(a[0]), "mutable") == 0 { return Err(vm.throw("java/lang/IllegalStateException", "only mutable bitmaps may be reconfigured")) }
        let new = if w as u64 * h as u64 * 4 <= had { Pixmap::new(w as u32, h as u32) } else { None };
        let Some(new) = new else { return Err(vm.throw("java/lang/IllegalArgumentException", "Bitmap not large enough to support new configuration")) };
        *p.borrow_mut() = new;
        vm.set(r(a[0]), "room", had);
        dirty(vm);
        NOTHING
    }), ("setPremultiplied", |_, _, _| NOTHING), ("isPremultiplied", |_, _, _| z(true)),
    ("getRowBytes", |vm, a, _| { let p = pixels(vm, r(a[0]))?; let n = p.borrow().width() * 4; i(n as i32) }), ("sameAs", |vm, a, _| { if a[1] == 0 { return z(false) } let (x, y) = (pixels(vm, r(a[0]))?, pixels(vm, r(a[1]))?); let b = Rc::ptr_eq(&x, &y) || (x.borrow().width() == y.borrow().width() && x.borrow().data() == y.borrow().data()); z(b) }),
    ("compress", |vm, a, _| {
        if a[3] == 0 { return Err(vm.npe("stream")) }
        let p = pixels(vm, r(a[0]))?; let k = ord(vm, a[1]); let b = encode(&p.borrow(), k, a[2] as i32); let n = b.len() as u64; let b = vm.new_bytes(&b);
        // Whatever goes wrong in the stream only makes the answer false, as on Android.
        z(vm.call_out(&[r(a[3]), b], |vm| vm.call(r(a[3]), "write([BII)V", &[b as u64, 0, n])).is_ok())
    }),
];
/// The file of a picture from a stream. For the size alone only its beginning, so that the app can still go back to its mark. Where the stream fails it ends, as on Android.
fn picture(vm: &mut Vm, x: Ref, op: u64) -> Vec<u8> {
    let bounds = op != 0 && vm.get(r(op), "inJustDecodeBounds") != 0;
    let (mut v, mut enough) = (vec![], 1024);
    while v.len() < 256 << 20 {
        let Ok(Some(b)) = io::read(vm, x, if bounds { enough - v.len() } else { 1 << 16 }) else { break };
        if b.is_empty() { break }
        v.extend(b);
        if bounds && v.len() >= enough { if dimensions(&v).is_some() { break } enough *= 2 }
    }
    v
}
fn decoded(vm: &mut Vm, b: Option<Vec<u8>>, op: u64, density: f32) -> R {
    let bounds = op != 0 && vm.get(r(op), "inJustDecodeBounds") != 0;
    let kind = match b.as_deref() { Some([0xff, 0xd8, ..]) => "image/jpeg", Some([b'G', b'I', b'F', ..]) => "image/gif", Some([b'R', b'I', b'F', b'F', _, _, _, _, b'W', ..]) => "image/webp", Some([b'B', b'M', ..]) => "image/bmp", _ => "image/png" };
    let whole = if bounds { None } else { b.as_ref().and_then(|b| decode(b)) };
    let size = if bounds { b.and_then(|b| dimensions(&b)) } else { whole.as_ref().map(|p| (p.width(), p.height())) };
    let sample = if op == 0 { 1 } else { (vm.get(r(op), "inSampleSize") as i32).max(1) as u32 };
    let size = size.map(|(w, h)| if sample > 1 { ((w / sample).max(1), (h / sample).max(1)) } else { (w, h) });
    if op != 0 {
        let (w, h) = size.unwrap_or((u32::MAX, u32::MAX));
        let (s, c) = if size.is_some() { (vm.str(kind) as u64, constant(vm, "android/graphics/Bitmap$Config", 3)?) } else { (0, 0) };
        for (n, v) in [("outWidth", w as u64), ("outHeight", h as u64), ("outMimeType", s), ("outConfig", c)] { vm.set(r(op), n, v) }
    }
    let (Some(mut p), Some((w, h))) = (whole, size) else { return NOTHING };
    if sample > 1 { if let Some(q) = scaled(&p, w as i32, h as i32, true) { p = q } }
    // From one density to another, if the app has said both or the picture is a resource.
    let density = if op == 0 { density } else if vm.get(r(op), "inScaled") == 0 { 1.0 } else { match (vm.get(r(op), "inDensity") as i32, vm.get(r(op), "inTargetDensity") as i32) { (a, b) if a > 0 && b > 0 => b as f32 / a as f32, _ => density } };
    if density != 1.0 { let (w, h) = ((w as f32 * density + 0.5) as i32, (h as f32 * density + 0.5) as i32); if let Some(q) = scaled(&p, w, h, true) { p = q } }
    // Into a picture that the app does not need any more.
    let old = if op == 0 { 0 } else { r(vm.get(r(op), "inBitmap")) };
    if old != 0 {
        let to = match vm.d(old) { Data::Bitmap(x) if vm.get(old, "mutable") != 0 => x.clone(), _ => return Err(vm.throw("java/lang/IllegalArgumentException", "Problem decoding into existing bitmap")) };
        let had = room(vm, old)?;
        if had < p.data().len() as u64 { return Err(vm.throw("java/lang/IllegalArgumentException", "Problem decoding into existing bitmap")) }
        *to.borrow_mut() = p;
        vm.set(old, "room", had);
        dirty(vm);
        return o(old);
    }
    let b = bitmap(vm, Rc::new(RefCell::new(p)));
    if op == 0 || vm.get(r(op), "inMutable") == 0 { vm.set(b, "mutable", 0) }
    o(b)
}

// ---- spans -------------------------------------------------------------------------------------

fn spans(vm: &mut Vm, x: Ref) -> Ref { let mut l = r(vm.get(x, "spans")); if l == 0 { l = vm.list_of(vec![]); vm.set(x, "spans", l as u64) } l }
fn add_span(vm: &mut Vm, x: Ref, what: Ref, a: usize, b: usize, flags: u64) { let l = spans(vm, x); let old = vm.items(l).unwrap_or_default(); if let Some(s) = old.into_iter().find(|s| vm.get(*s, "what") == what as u64) { for (n, v) in [("start", a as u64), ("end", b as u64), ("flags", flags)] { vm.set(s, n, v) } return } new_span(vm, x, what, a, b, flags) }
/// Add a span that the text cannot have yet.
pub fn new_span(vm: &mut Vm, x: Ref, what: Ref, a: usize, b: usize, flags: u64) { let l = spans(vm, x); let s = vm.new("azz/Span", Data::None); for (n, v) in [("what", what as u64), ("start", a as u64), ("end", b as u64), ("flags", flags)] { vm.set(s, n, v) } util::list(vm, l as u64).push(s) }
/// Copy the spans of a part of one text into another.
fn copy_spans(vm: &mut Vm, from: Ref, a: usize, b: usize, to: Ref, at: usize) { if from == 0 || matches!(vm.d(from), Data::Str(_)) || vm.slot(from, "spans") == usize::MAX { return } let l = r(vm.get(from, "spans")); if l == 0 { return } for s in vm.items(l).unwrap_or_default() { let (x, y) = ((vm.get(s, "start") as usize).max(a), (vm.get(s, "end") as usize).min(b)); if x < y || (x == y && a == 0) { let (w, fl) = (r(vm.get(s, "what")), vm.get(s, "flags")); add_span(vm, to, w, at + x - a, at + y - a, fl) } } }
fn units(vm: &mut Vm, x: Ref) -> Result<Vec<u16>, Stop> { if x == 0 { return Ok("null".encode_utf16().collect()) } Ok(match vm.d(x) { Data::Buf(b) => b.clone(), Data::Str(s) => s.to_vec(), Data::Chars(c) => c.clone(), _ => seq(vm, x)?.encode_utf16().collect() }) }
/// Put `new` in place of part of an editable text, moving the spans along.
fn replace(vm: &mut Vm, x: Ref, a: usize, b: usize, from: Ref, new: Vec<u16>) -> Result<(), Stop> {
    let n = new.len();
    let len = match vm.dm(x) { Data::Buf(v) => { let l = v.len(); let (a, b) = (a.min(l), b.clamp(a.min(l), l)); v.splice(a..b, new); l } _ => { *vm.dm(x) = Data::Buf(new); 0 } };
    let (a, b) = (a.min(len), b.clamp(a.min(len), len));
    let l = r(vm.get(x, "spans"));
    if l != 0 {
        let d = n as i64 - (b - a) as i64;
        for s in vm.items(l)? {
            let (p, q, fl) = (vm.get(s, "start") as usize, vm.get(s, "end") as usize, vm.get(s, "flags") >> 4 & 3);
            let mv = |v: usize, grow: bool| if v > b || (v == b && (grow || b > a) && !(v == a && !grow)) { (v as i64 + d) as usize } else if v > a { a } else { v };
            let (np, nq) = (mv(p, fl != 1 || p != a), mv(q, fl & 2 == 2 || q > a && b > a || q != a));
            vm.set(s, "start", np as u64);
            vm.set(s, "end", nq.max(np) as u64);
        }
        util::list(vm, l as u64).retain(|_| true);
        let keep: Vec<Ref> = vm.items(l)?.into_iter().filter(|s| vm.get(*s, "start") < vm.get(*s, "end") || b == a).collect();
        *util::list(vm, l as u64) = keep;
    }
    copy_spans(vm, from, 0, n, x, a);
    editable_changed(vm, x)
}
fn len(vm: &Vm, x: Ref) -> usize { match vm.d(x) { Data::Buf(b) => b.len(), _ => 0 } }
fn span_of(vm: &mut Vm, a: &[u64]) -> Ref { let l = spans(vm, r(a[0])); let v = vm.items(l).unwrap_or_default(); v.into_iter().find(|s| vm.get(*s, "what") == a[1]).unwrap_or(0) }
const SPANNED: Methods = &[
    ("<init>", |vm, a, m| { let u = if m.argc() == 0 || m.p(0) == "I" { vec![] } else { units(vm, r(a[1]))? }; let (s, e) = if m.argc() == 3 { (a[2] as usize, a[3] as usize) } else { (0, u.len()) }; *vm.dm(r(a[0])) = Data::Buf(u[s.min(u.len())..e.min(u.len())].to_vec()); if m.argc() > 0 && m.p(0) != "I" { copy_spans(vm, r(a[1]), s, e, r(a[0]), 0) } NOTHING }),
    ("valueOf", |vm, a, m| { let u = units(vm, r(a[0]))?; let c = vm.java_name(m.class).replace('.', "/"); let n = u.len(); let x = vm.new(&c, Data::Buf(u)); copy_spans(vm, r(a[0]), 0, n, x, 0); o(x) }),
    ("length", |vm, a, _| i(len(vm, r(a[0])) as i32)), ("charAt", |vm, a, _| match vm.d(r(a[0])) { Data::Buf(b) if (a[1] as u32 as usize) < b.len() => i(b[a[1] as u32 as usize] as i32), _ => { let e = format!("charAt: {}", a[1] as i32); Err(vm.throw("java/lang/IndexOutOfBoundsException", &e)) } }), ("toString", |vm, a, _| { let s = vm.s(r(a[0])); o(vm.str(&s)) }), ("hashCode", |vm, a, _| i(len(vm, r(a[0])) as i32)), ("isEmpty", |vm, a, _| z(len(vm, r(a[0])) == 0)),
    ("equals", |vm, a, _| { if a[1] == 0 || vm.class_of(r(a[0])) != vm.class_of(r(a[1])) { return z(false) } z(vm.s(r(a[0])) == vm.s(r(a[1]))) }), ("subSequence", |vm, a, _| { let u = units(vm, r(a[0]))?; let (s, e) = (a[1] as u32 as usize, a[2] as u32 as usize); if s > e || e > u.len() { return Err(vm.throw("java/lang/IndexOutOfBoundsException", "subSequence")) } let x = vm.new("android/text/SpannableStringBuilder", Data::Buf(u[s..e].to_vec())); copy_spans(vm, r(a[0]), s, e, x, 0); o(x) }),
    ("setSpan", |vm, a, _| { let n = len(vm, r(a[0])); let (s, e) = (a[2] as i32, a[3] as i32); if s < 0 || e < s || e as usize > n { let t = format!("setSpan ({s} ... {e}) ends beyond length {n}"); return Err(vm.throw("java/lang/IndexOutOfBoundsException", &t)) } add_span(vm, r(a[0]), r(a[1]), s as usize, e as usize, a[4]); refresh(vm, r(a[0])); NOTHING }),
    ("removeSpan", |vm, a, _| { let s = span_of(vm, a); let l = spans(vm, r(a[0])); util::list(vm, l as u64).retain(|x| *x != s); refresh(vm, r(a[0])); NOTHING }), ("clearSpans", |vm, a, _| { vm.set(r(a[0]), "spans", 0); refresh(vm, r(a[0])); NOTHING }), ("getSpanStart", |vm, a, _| { let s = span_of(vm, a); if s == 0 { i(-1) } else { Ok(vm.get(s, "start")) } }), ("getSpanEnd", |vm, a, _| { let s = span_of(vm, a); if s == 0 { i(-1) } else { Ok(vm.get(s, "end")) } }), ("getSpanFlags", |vm, a, _| { let s = span_of(vm, a); if s == 0 { i(0) } else { Ok(vm.get(s, "flags")) } }),
    ("getSpans", |vm, a, _| { let l = spans(vm, r(a[0])); let want = match vm.d(r(a[3])) { Data::Class(c) => *c, _ => 0 }; let mut v = vec![]; for s in vm.items(l)? { let w = r(vm.get(s, "what")); let c = vm.class_of(w); if (want == 0 || vm.is_sub(c, want)) && vm.get(s, "start") <= a[2] && vm.get(s, "end") >= a[1] { v.push(w) } } let n = if want == 0 { "Ljava/lang/Object;".to_string() } else { vm.classes[want as usize].name.to_string() }; o(vm.array(&format!("[{n}"), v)) }),
    ("nextSpanTransition", |vm, a, _| { let l = spans(vm, r(a[0])); let mut to = a[2]; for s in vm.items(l)? { for n in ["start", "end"] { let v = vm.get(s, n); if v > a[1] && v < to { to = v } } } Ok(to) }),
    ("append", |vm, a, m| { let n = len(vm, r(a[0])); let (u, from) = if m.p(0) == "C" { (vec![a[1] as u16], 0) } else { (units(vm, r(a[1]))?, r(a[1])) }; let u = if m.argc() == 3 && m.p(1) == "I" { let e = (a[3] as usize).min(u.len()); u[(a[2] as usize).min(e)..e].to_vec() } else { u }; let k = u.len(); replace(vm, r(a[0]), n, n, from, u)?; if m.argc() == 3 && m.p(1) != "I" { add_span(vm, r(a[0]), r(a[2]), n, n + k, a[3]) } Ok(a[0]) }),
    ("insert", |vm, a, _| { let u = units(vm, r(a[2]))?; replace(vm, r(a[0]), a[1] as usize, a[1] as usize, r(a[2]), u)?; Ok(a[0]) }), ("delete", |vm, a, _| { replace(vm, r(a[0]), a[1] as usize, a[2] as usize, 0, vec![])?; Ok(a[0]) }), ("replace", |vm, a, m| { let u = units(vm, r(a[3]))?; let u = if m.argc() == 5 { u[a[4] as usize..a[5] as usize].to_vec() } else { u }; replace(vm, r(a[0]), a[1] as usize, a[2] as usize, r(a[3]), u)?; Ok(a[0]) }), ("clear", |vm, a, _| { let n = len(vm, r(a[0])); replace(vm, r(a[0]), 0, n, 0, vec![])?; NOTHING }), ("setFilters", |_, _, _| NOTHING), ("getFilters", |vm, _, _| o(vm.array("[Landroid/text/InputFilter;", vec![]))),
];
fn refresh(vm: &mut Vm, x: Ref) { let v = r(vm.get(x, "view")); if v != 0 { let s = spans_of(vm, x); if let Some(t) = super::view::text(vm, v) { t.spans = Rc::new(s); t.changed() } relayout(vm) } }

// ---- text layouts ------------------------------------------------------------------------------

/// A Layout object for a text, a paint and a width.
pub fn text_layout(vm: &mut Vm, s: Ref, p: Ref, w: i32, align: i32, mul: f32, add: f32, most: i32) -> Result<Ref, Stop> {
    let q = paint(vm, p as u64);
    let mut t = Text::new(q.size, q.color);
    t.s = Rc::new(seq(vm, s)?.chars().collect());
    if s != 0 && !matches!(vm.d(s), Data::Str(_)) { let v: Vec<Span> = spans_of(vm, s); t.spans = Rc::new(v) }
    (t.face, t.spacing, t.line_mul, t.line_add, t.max_lines) = (q.face, q.spacing, if mul == 0.0 { 1.0 } else { mul }, add, most);
    if most > 0 { t.ellipsize = 3 }
    let x = vm.new("android/text/StaticLayout", Data::Any(Box::new(t)));
    for (n, v) in [("t", s as u64), ("p", p as u64), ("w", w as u32 as u64), ("align", align as u64)] { vm.set(x, n, v) }
    Ok(x)
}
fn lay(vm: &mut Vm, x: u64) -> Rc<super::view::Lines> { let w = vm.get(r(x), "w") as i32; match vm.dm(r(x)) { Data::Any(t) => match t.downcast_mut::<Text>() { Some(t) => t.layout(w.max(1)), None => Rc::new(super::view::Lines { v: vec![], w: 0.0, lh: 1.0, base: 0.0 }) }, _ => Rc::new(super::view::Lines { v: vec![], w: 0.0, lh: 1.0, base: 0.0 }) } }
fn line_left(vm: &mut Vm, x: u64, w: f32) -> f32 { let full = vm.get(r(x), "w") as i32 as f32; match vm.get(r(x), "align") { 1 => full - w, 2 => (full - w) / 2.0, _ => 0.0 } }
fn draw_layout(vm: &mut Vm, x: u64, c: u64) -> R {
    let l = lay(vm, x);
    let p = r(vm.get(r(x), "p"));
    let q = Paint { align: 0, ..paint(vm, p as u64) };
    let (s, sp) = match vm.d(r(x)) { Data::Any(t) => match t.downcast_ref::<Text>() { Some(t) => (t.s.clone(), t.spans.clone()), None => return NOTHING }, _ => return NOTHING };
    let c = vm.canvas(r(c));
    for (n, ln) in l.v.iter().enumerate() {
        let mut at = line_left(vm, x, ln.2);
        let y = l.lh * n as f32 + l.base;
        let mut d = c.borrow_mut();
        let mut i = ln.0;
        while i < ln.1 {
            // Letters that look the same are drawn together.
            let on = |i: usize| sp.iter().enumerate().filter(|(_, s)| (s.a..s.b).contains(&i)).map(|(k, _)| k).collect::<Vec<_>>();
            let here = on(i);
            let mut e = i + 1;
            while e < ln.1 && on(e) == here { e += 1 }
            let mut k = q.clone();
            for h in here { let s = &sp[h]; if let Some(c) = s.color { k.color = c } k.face.bold |= s.bold; k.face.italic |= s.italic; k.face.mono |= s.mono; k.underline |= s.under; k.strike |= s.strike; if s.scale > 0.0 { k.size *= s.scale } if s.size > 0.0 { k.size = s.size } }
            let t: String = s[i..e].iter().chain(if ln.3 && e == ln.1 { &['…'][..] } else { &[] }).collect();
            if k.style == 1 && k.width > 0.0 { outline_text(&mut d, &t, at, y, &k); at += text_width(&k, &t) } else { at += d.text(&t, at, y, &k) }
            i = e;
        }
    }
    NOTHING
}
fn line(vm: &mut Vm, a: &[u64]) -> (usize, usize, f32, bool) { let l = lay(vm, a[0]); l.v.get(a[1] as u32 as usize).or(l.v.last()).copied().unwrap_or((0, 0, 0.0, false)) }
const LAYOUT: Methods = &[
    ("<init>", |vm, a, m| { let k = (1..=m.argc()).find(|k| m.p(k - 1).ends_with("TextPaint;")).unwrap_or(2); let al = ord(vm, a[k + 2]); let x = text_layout(vm, r(a[1]), r(a[k]), a[k + 1] as i32, al.max(0), f(a[k + 3]), f(a[k + 4]), 0)?; let d = std::mem::replace(vm.dm(x), Data::None); *vm.dm(r(a[0])) = d; for n in ["t", "p", "w", "align"] { let v = vm.get(x, n); vm.set(r(a[0]), n, v) } NOTHING }),
    ("draw", |vm, a, _| draw_layout(vm, a[0], a[1])), ("getHeight", |vm, a, _| { let l = lay(vm, a[0]); i((l.lh * l.v.len() as f32).ceil() as i32) }), ("getWidth", |vm, a, _| Ok(vm.get(r(a[0]), "w"))), ("getLineCount", |vm, a, _| i(lay(vm, a[0]).v.len() as i32)), ("getText", |vm, a, _| Ok(vm.get(r(a[0]), "t"))), ("getPaint", |vm, a, _| Ok(vm.get(r(a[0]), "p"))),
    ("getLineWidth", |vm, a, _| fl(line(vm, a).2)), ("getLineMax", |vm, a, _| fl(line(vm, a).2)), ("getLineLeft", |vm, a, _| { let w = line(vm, a).2; fl(line_left(vm, a[0], w)) }), ("getLineRight", |vm, a, _| { let w = line(vm, a).2; fl(line_left(vm, a[0], w) + w) }), ("getLineStart", |vm, a, _| i(line(vm, a).0 as i32)), ("getLineEnd", |vm, a, _| i(line(vm, a).1 as i32)), ("getLineVisibleEnd", |vm, a, _| i(line(vm, a).1 as i32)),
    ("getLineTop", |vm, a, _| { let l = lay(vm, a[0]); i((l.lh * a[1] as i32 as f32) as i32) }), ("getLineBottom", |vm, a, _| { let l = lay(vm, a[0]); i((l.lh * (a[1] as i32 + 1) as f32) as i32) }), ("getLineBaseline", |vm, a, _| { let l = lay(vm, a[0]); i((l.lh * a[1] as i32 as f32 + l.base) as i32) }), ("getLineForVertical", |vm, a, _| { let l = lay(vm, a[0]); i(((a[1] as i32 as f32 / l.lh) as i32).clamp(0, l.v.len().max(1) as i32 - 1)) }), ("getLineForOffset", |vm, a, _| { let l = lay(vm, a[0]); i(l.v.iter().rposition(|v| v.0 <= a[1] as usize).unwrap_or(0) as i32) }), ("getEllipsisCount", |vm, a, _| i(line(vm, a).3 as i32)),
    ("getDesiredWidth", |vm, a, m| { let (s, k) = part(vm, a, m, 0)?; let p = paint(vm, a[k]); fl(s.split('\n').map(|l| text_width(&p, l)).fold(0.0, f32::max)) }),
];

// ---- drawables ---------------------------------------------------------------------------------

fn info(vm: &mut Vm, d: u64) -> &mut dr::ShapeInfo { let x = dr::dw(vm, r(d)); if !matches!(x.kind, dr::Kind::Shape(_)) { x.kind = dr::Kind::Shape(Box::default()) } match &mut x.kind { dr::Kind::Shape(s) => s, _ => unreachable!() } }
fn color_arg(vm: &Vm, x: u64, m: &Method, k: usize) -> Option<dr::States> { if m.p(k) == "I" { Some(dr::plain(x as u32)) } else if x == 0 { None } else { color_list(vm, r(x)) } }
fn kids_of(vm: &mut Vm, d: u64) -> Vec<Ref> { let mut v = vec![]; dr::dw(vm, r(d)).refs(&mut |r| v.push(r)); v.retain(|r| *r != 0); v }
fn invalidate(vm: &mut Vm, d: Ref) { dirty(vm); let c = dr::dw(vm, d).callback; if c != 0 && !super::view::is_view(vm, c) { let _ = vm.call(c, "invalidateDrawable(Landroid/graphics/drawable/Drawable;)V", &[d as u64]); } }
const DRAWABLE: Methods = &[
    ("draw", |vm, a, _| { let b = dr::dw(vm, r(a[0])).bounds; if !matches!(dr::dw(vm, r(a[0])).kind, dr::Kind::Custom) { dr::draw(vm, r(a[0]), r(a[1]), b)? } NOTHING }),
    ("setBounds", |vm, a, m| { let b = if m.argc() == 1 { get_rect(vm, r(a[1])) } else { (a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32) }; let x = dr::dw(vm, r(a[0])); if x.bounds == b { return NOTHING } x.bounds = b; if vm.overrides(r(a[0]), "onBoundsChange(Landroid/graphics/Rect;)V").is_some() { let q = rect(vm, b); vm.call(r(a[0]), "onBoundsChange(Landroid/graphics/Rect;)V", &[q as u64])?; } NOTHING }), ("getBounds", |vm, a, _| { let b = dr::dw(vm, r(a[0])).bounds; o(rect(vm, b)) }), ("copyBounds", |vm, a, m| { let b = dr::dw(vm, r(a[0])).bounds; if m.argc() == 1 { set_rect(vm, r(a[1]), b); NOTHING } else { o(rect(vm, b)) } }), ("onBoundsChange", |_, _, _| NOTHING), ("getDirtyBounds", |vm, a, _| { let b = dr::dw(vm, r(a[0])).bounds; o(rect(vm, b)) }),
    ("getIntrinsicWidth", |vm, a, _| if matches!(dr::dw(vm, r(a[0])).kind, dr::Kind::Custom) { i(-1) } else { i(dr::size(vm, r(a[0])).0) }), ("getIntrinsicHeight", |vm, a, _| if matches!(dr::dw(vm, r(a[0])).kind, dr::Kind::Custom) { i(-1) } else { i(dr::size(vm, r(a[0])).1) }), ("getMinimumWidth", |vm, a, _| i(dr::size(vm, r(a[0])).0.max(0))), ("getMinimumHeight", |vm, a, _| i(dr::size(vm, r(a[0])).1.max(0))),
    ("setAlpha", |vm, a, _| { dr::dw(vm, r(a[0])).alpha = a[1] as u32 & 255; invalidate(vm, r(a[0])); NOTHING }), ("getAlpha", |vm, a, _| i(dr::dw(vm, r(a[0])).alpha as i32)), ("setTint", |vm, a, _| { dr::dw(vm, r(a[0])).tint = Some(dr::plain(a[1] as u32)); invalidate(vm, r(a[0])); NOTHING }), ("setTintList", |vm, a, _| { let c = if a[1] == 0 { None } else { color_list(vm, r(a[1])) }; dr::dw(vm, r(a[0])).tint = c; invalidate(vm, r(a[0])); NOTHING }), ("setTintMode", |_, _, _| NOTHING), ("clearColorFilter", |vm, a, _| { dr::dw(vm, r(a[0])).tint = None; invalidate(vm, r(a[0])); NOTHING }),
    ("setColorFilter", |vm, a, m| { let c = if m.argc() == 2 { Some(a[1] as u32) } else if a[1] == 0 || vm.slot(r(a[1]), "color") == usize::MAX { None } else { Some(vm.get(r(a[1]), "color") as u32) }; dr::dw(vm, r(a[0])).tint = c.map(dr::plain); invalidate(vm, r(a[0])); NOTHING }),
    ("setLevel", |vm, a, _| { let n = a[1] as i32; let x = dr::dw(vm, r(a[0])); let ch = x.level != n; x.level = n; for k in kids_of(vm, a[0]) { if matches!(vm.d(k), Data::Draw(_)) { dr::dw(vm, k).level = n } } if ch { invalidate(vm, r(a[0])) } z(ch) }), ("getLevel", |vm, a, _| i(dr::dw(vm, r(a[0])).level)), ("setState", |vm, a, _| { let s = match vm.d(r(a[1])) { Data::Ints(v) => v.clone(), _ => vec![] }; dr::set_state(vm, r(a[0]), &s); invalidate(vm, r(a[0])); z(true) }), ("getState", |vm, a, _| { let s = dr::dw(vm, r(a[0])).state.clone(); let c = vm.class("[I"); o(vm.new_of(c, Data::Ints(s))) }), ("isStateful", |vm, a, _| z(matches!(dr::dw(vm, r(a[0])).kind, dr::Kind::Selector(_)))),
    ("setCallback", |vm, a, _| { dr::dw(vm, r(a[0])).callback = r(a[1]); NOTHING }), ("getCallback", |vm, a, _| o(dr::dw(vm, r(a[0])).callback)), ("invalidateSelf", |vm, a, _| { invalidate(vm, r(a[0])); NOTHING }), ("scheduleSelf", |vm, a, _| { let t = a[2] as i64 - touch::now(vm); app::post(vm, 0, 0, r(a[1]), t.max(0)); NOTHING }), ("unscheduleSelf", |_, _, _| NOTHING), ("mutate", |_, a, _| Ok(a[0])), ("getOpacity", |_, _, _| i(-3)), ("setVisible", |_, _, _| z(true)), ("isVisible", |_, _, _| z(true)), ("getCurrent", |_, a, _| Ok(a[0])), ("getPadding", |vm, a, _| { let p = dr::padding(vm, r(a[0])); set_rect(vm, r(a[1]), p.unwrap_or_default()); z(p.is_some()) }), ("setHotspot", |_, _, _| NOTHING), ("jumpToCurrentState", |_, _, _| NOTHING), ("setAutoMirrored", |_, _, _| NOTHING), ("setDither", |_, _, _| NOTHING), ("setFilterBitmap", |_, _, _| NOTHING),
    ("getConstantState", |vm, a, _| { let s = vm.new("android/graphics/drawable/Drawable$ConstantState", Data::None); vm.set(s, "d", a[0]); o(s) }),
    ("createFromPath", |vm, a, _| { let p = vm.s(r(a[0])); let b = io::real(vm, &p).and_then(|p| std::fs::read(p).ok()); let b = decoded(vm, b, 0, 1.0)?; o(bitmap_drawable(vm, r(b))) }), ("createFromStream", |vm, a, _| { if a[0] == 0 { return NOTHING } let b = picture(vm, r(a[0]), 0); let b = decoded(vm, Some(b), 0, 1.0)?; o(bitmap_drawable(vm, r(b))) }),
];
const GRADIENT: Methods = &[
    ("<init>", |vm, a, m| { info(vm, a[0]); if m.argc() == 2 { let v = match vm.d(r(a[2])) { Data::Ints(v) => v.iter().map(|x| *x as u32).collect(), _ => vec![] }; let n = ord(vm, a[1]); let s = info(vm, a[0]); s.grad = v; s.angle = [270, 225, 180, 135, 90, 45, 0, 315][n.clamp(0, 7) as usize] } NOTHING }), ("setColor", |vm, a, m| { let c = color_arg(vm, a[1], m, 0); let s = info(vm, a[0]); s.color = c; s.grad.clear(); invalidate(vm, r(a[0])); NOTHING }), ("setColors", |vm, a, _| { let v = match vm.d(r(a[1])) { Data::Ints(v) => v.iter().map(|x| *x as u32).collect(), _ => vec![] }; info(vm, a[0]).grad = v; invalidate(vm, r(a[0])); NOTHING }), ("setShape", |vm, a, _| { info(vm, a[0]).shape = a[1] as u8; NOTHING }),
    ("setCornerRadius", |vm, a, _| { info(vm, a[0]).radii = [f(a[1]); 4]; invalidate(vm, r(a[0])); NOTHING }), ("setCornerRadii", |vm, a, _| { let v = match vm.d(r(a[1])) { Data::Floats(v) if v.len() >= 8 => [v[0], v[2], v[4], v[6]], _ => [0.0; 4] }; info(vm, a[0]).radii = v; NOTHING }), ("getCornerRadius", |vm, a, _| fl(info(vm, a[0]).radii[0])), ("setStroke", |vm, a, m| { let c = color_arg(vm, a[2], m, 1); let s = info(vm, a[0]); s.stroke = a[1] as i32 as f32; s.stroke_color = c; if m.argc() == 4 { s.dash = (f(a[3]), f(a[4])) } invalidate(vm, r(a[0])); NOTHING }), ("setSize", |vm, a, _| { let s = info(vm, a[0]); (s.w, s.h) = (a[1] as i32, a[2] as i32); NOTHING }), ("setGradientType", |vm, a, _| { info(vm, a[0]).grad_kind = a[1] as u8; NOTHING }), ("setGradientRadius", |vm, a, _| { info(vm, a[0]).grad_r = f(a[1]); NOTHING }), ("setOrientation", |vm, a, _| { let n = ord(vm, a[1]); info(vm, a[0]).angle = [270, 225, 180, 135, 90, 45, 0, 315][n.clamp(0, 7) as usize]; NOTHING }), ("setPadding", |vm, a, _| { info(vm, a[0]).pad = Some((a[1] as i32, a[2] as i32, a[3] as i32, a[4] as i32)); NOTHING }), ("setGradientCenter", |_, _, _| NOTHING), ("setUseLevel", |_, _, _| NOTHING),
];
fn layers(vm: &mut Vm, d: u64) -> &mut Vec<(Ref, super::view::R4, i32, i32, i32)> { let x = dr::dw(vm, r(d)); if !matches!(x.kind, dr::Kind::Layers(_)) { x.kind = dr::Kind::Layers(vec![]) } match &mut x.kind { dr::Kind::Layers(v) => v, _ => unreachable!() } }

fn vals(names: &'static [&'static str]) -> &'static [&'static str] { names }
/// Constructors that only keep numbers in fields.
fn keep(vm: &mut Vm, a: &[u64], names: &[&str]) -> R { for (n, v) in names.iter().zip(&a[1..]) { vm.set(r(a[0]), n, *v) } NOTHING }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let _ = vals;
    // Points and boxes.
    g.def("android/graphics/Point", ob, "", "x y", &[("<init>", |vm, a, m| if m.argc() == 1 { let (x, y) = (vm.get(r(a[1]), "x"), vm.get(r(a[1]), "y")); keep(vm, &[a[0], x, y], &["x", "y"]) } else { keep(vm, a, &["x", "y"]) }), ("set", |vm, a, _| keep(vm, a, &["x", "y"])), ("offset", |vm, a, _| { for (n, d) in [("x", a[1]), ("y", a[2])] { let v = (vm.get(r(a[0]), n) as i32).wrapping_add(d as i32); vm.set(r(a[0]), n, v as u32 as u64) } NOTHING }), ("equals", |vm, a, _| z(a[1] != 0 && vm.is(r(a[1]), "android/graphics/Point") && vm.get(r(a[0]), "x") == vm.get(r(a[1]), "x") && vm.get(r(a[0]), "y") == vm.get(r(a[1]), "y"))), ("hashCode", |vm, a, _| i((vm.get(r(a[0]), "x") as i32).wrapping_mul(31).wrapping_add(vm.get(r(a[0]), "y") as i32))), ("toString", |vm, a, _| { let s = format!("Point({}, {})", vm.get(r(a[0]), "x") as i32, vm.get(r(a[0]), "y") as i32); o(vm.str(&s)) })]);
    g.def("android/graphics/PointF", ob, "", "x y", &[("<init>", |vm, a, _| keep(vm, a, &["x", "y"])), ("set", |vm, a, m| if m.argc() == 1 { let (x, y) = (vm.get(r(a[1]), "x"), vm.get(r(a[1]), "y")); keep(vm, &[a[0], x, y], &["x", "y"]) } else { keep(vm, a, &["x", "y"]) }), ("length", |vm, a, m| { let (x, y) = if m.argc() == 2 { (f(a[0]), f(a[1])) } else { (f(vm.get(r(a[0]), "x")), f(vm.get(r(a[0]), "y"))) }; fl(x.hypot(y)) }), ("equals", |vm, a, _| z(a[1] != 0 && vm.is(r(a[1]), "android/graphics/PointF") && vm.get(r(a[0]), "x") == vm.get(r(a[1]), "x") && vm.get(r(a[0]), "y") == vm.get(r(a[1]), "y"))), ("offset", |vm, a, _| { for (n, d) in [("x", a[1]), ("y", a[2])] { let v = f(vm.get(r(a[0]), n)) + f(d); vm.set(r(a[0]), n, v.to_bits() as u64) } NOTHING })]);
    macro_rules! boxes { ($n:literal, $t:ty, $get:expr, $of:expr, $ret:expr, $set:ident, $at:ident) => { g.def($n, ob, "", "left top right bottom", &[
        ("<init>", |vm, a, m| { if m.argc() == 1 { if a[1] != 0 { let b = $get(vm, r(a[1])); $set(vm, r(a[0]), b) } } else if m.argc() == 4 { return keep(vm, a, &["left", "top", "right", "bottom"]) } NOTHING }), ("set", |vm, a, m| { if m.argc() == 1 { let b = $get(vm, r(a[1])); $set(vm, r(a[0]), b); NOTHING } else { keep(vm, a, &["left", "top", "right", "bottom"]) } }), ("setEmpty", |vm, a, _| keep(vm, &[a[0], 0, 0, 0, 0], &["left", "top", "right", "bottom"])),
        ("width", |vm, a, _| { let b = $at(vm, r(a[0])); $ret(b.2 - b.0) }), ("height", |vm, a, _| { let b = $at(vm, r(a[0])); $ret(b.3 - b.1) }), ("centerX", |vm, a, _| { let b = $at(vm, r(a[0])); $ret((b.0 + b.2) / (2 as $t)) }), ("centerY", |vm, a, _| { let b = $at(vm, r(a[0])); $ret((b.1 + b.3) / (2 as $t)) }), ("exactCenterX", |vm, a, _| { let b = $at(vm, r(a[0])); fl((b.0 + b.2) as f32 / 2.0) }), ("exactCenterY", |vm, a, _| { let b = $at(vm, r(a[0])); fl((b.1 + b.3) as f32 / 2.0) }), ("isEmpty", |vm, a, _| { let b = $at(vm, r(a[0])); z(b.0 >= b.2 || b.1 >= b.3) }),
        ("offset", |vm, a, _| { let b = $at(vm, r(a[0])); let (x, y) = ($of(a[1]), $of(a[2])); $set(vm, r(a[0]), (b.0 + x, b.1 + y, b.2 + x, b.3 + y)); NOTHING }), ("offsetTo", |vm, a, _| { let b = $at(vm, r(a[0])); let (x, y) = ($of(a[1]), $of(a[2])); $set(vm, r(a[0]), (x, y, b.2 - b.0 + x, b.3 - b.1 + y)); NOTHING }), ("inset", |vm, a, _| { let b = $at(vm, r(a[0])); let (x, y) = ($of(a[1]), $of(a[2])); $set(vm, r(a[0]), (b.0 + x, b.1 + y, b.2 - x, b.3 - y)); NOTHING }),
        ("contains", |vm, a, m| { let b = $at(vm, r(a[0])); if m.argc() == 1 { let c = $at(vm, r(a[1])); return z(b.0 <= c.0 && b.1 <= c.1 && b.2 >= c.2 && b.3 >= c.3 && b.0 < b.2 && b.1 < b.3) } let (x, y) = ($of(a[1]), $of(a[2])); if m.argc() == 4 { return z(b.0 <= x && b.1 <= y && b.2 >= $of(a[3]) && b.3 >= $of(a[4])) } z(b.0 < b.2 && b.1 < b.3 && x >= b.0 && x < b.2 && y >= b.1 && y < b.3) }),
        ("intersects", |vm, a, m| { let (b, c) = if m.argc() == 4 { ($at(vm, r(a[0])), ($of(a[1]), $of(a[2]), $of(a[3]), $of(a[4]))) } else { ($at(vm, r(a[0])), $at(vm, r(a[1]))) }; z(b.0 < c.2 && c.0 < b.2 && b.1 < c.3 && c.1 < b.3) }), ("intersect", |vm, a, m| { let (b, c) = if m.argc() == 4 { ($at(vm, r(a[0])), ($of(a[1]), $of(a[2]), $of(a[3]), $of(a[4]))) } else { ($at(vm, r(a[0])), $at(vm, r(a[1]))) }; let y = b.0 < c.2 && c.0 < b.2 && b.1 < c.3 && c.1 < b.3; if y { $set(vm, r(a[0]), (b.0.max(c.0), b.1.max(c.1), b.2.min(c.2), b.3.min(c.3))) } z(y) }),
        ("union", |vm, a, m| { let b = $at(vm, r(a[0])); let c = match m.argc() { 1 => $at(vm, r(a[1])), 2 => ($of(a[1]), $of(a[2]), $of(a[1]), $of(a[2])), _ => ($of(a[1]), $of(a[2]), $of(a[3]), $of(a[4])) }; $set(vm, r(a[0]), if b.0 >= b.2 || b.1 >= b.3 { c } else { (b.0.min(c.0), b.1.min(c.1), b.2.max(c.2), b.3.max(c.3)) }); NOTHING }), ("sort", |vm, a, _| { let b = $at(vm, r(a[0])); $set(vm, r(a[0]), (b.0.min(b.2), b.1.min(b.3), b.0.max(b.2), b.1.max(b.3))); NOTHING }),
        ("equals", |vm, a, _| z(a[1] != 0 && vm.class_of(r(a[0])) == vm.class_of(r(a[1])) && $at(vm, r(a[0])) == $at(vm, r(a[1])))), ("hashCode", |vm, a, _| i(["left", "top", "right", "bottom"].iter().fold(0i32, |h, n| h.wrapping_mul(31).wrapping_add(vm.get(r(a[0]), n) as i32)))), ("toString", |vm, a, _| { let b = $at(vm, r(a[0])); let s = format!("Rect({}, {} - {}, {})", b.0, b.1, b.2, b.3); o(vm.str(&s)) }), ("flattenToString", |vm, a, _| { let b = $at(vm, r(a[0])); let s = format!("{} {} {} {}", b.0, b.1, b.2, b.3); o(vm.str(&s)) }),
        ("round", |vm, a, _| { let b = $at(vm, r(a[0])); set_rect(vm, r(a[1]), ((b.0 as f32).round() as i32, (b.1 as f32).round() as i32, (b.2 as f32).round() as i32, (b.3 as f32).round() as i32)); NOTHING }), ("roundOut", |vm, a, _| { let b = $at(vm, r(a[0])); set_rect(vm, r(a[1]), ((b.0 as f32).floor() as i32, (b.1 as f32).floor() as i32, (b.2 as f32).ceil() as i32, (b.3 as f32).ceil() as i32)); NOTHING }),
    ]) } }
    fn whole(vm: &Vm, x: Ref) -> (i32, i32, i32, i32) { let b = any_rect(vm, x); (b.0 as i32, b.1 as i32, b.2 as i32, b.3 as i32) }
    boxes!("android/graphics/Rect", i32, whole, |v: u64| v as i32, i, set_rect, get_rect);
    boxes!("android/graphics/RectF", f32, any_rect, f, fl, set_rectf, get_rectf);

    g.def("android/graphics/Color", ob, "", "c", &[
        ("parseColor", |vm, a, _| { if a[0] == 0 { return Err(vm.npe("color is null")) } let s = vm.s(r(a[0])); match parse_color(&s) { Some(c) => i(c as i32), None => Err(vm.throw("java/lang/IllegalArgumentException", "Unknown color")) } }),
        ("rgb", |_, a, m| if m.p(0) == "F" { let g = |v: u64| (f(v).clamp(0.0, 1.0) * 255.0 + 0.5) as u32; i((0xff000000 | g(a[0]) << 16 | g(a[1]) << 8 | g(a[2])) as i32) } else { i((0xff000000 | (a[0] as u32 & 255) << 16 | (a[1] as u32 & 255) << 8 | a[2] as u32 & 255) as i32) }), ("argb", |_, a, m| if m.p(0) == "F" { let g = |v: u64| (f(v).clamp(0.0, 1.0) * 255.0 + 0.5) as u32; i((g(a[0]) << 24 | g(a[1]) << 16 | g(a[2]) << 8 | g(a[3])) as i32) } else { i(((a[0] as u32 & 255) << 24 | (a[1] as u32 & 255) << 16 | (a[2] as u32 & 255) << 8 | a[3] as u32 & 255) as i32) }),
        ("alpha", |_, a, _| i((a[0] as u32 >> 24) as i32)), ("red", |_, a, _| i((a[0] as u32 >> 16 & 255) as i32)), ("green", |_, a, _| i((a[0] as u32 >> 8 & 255) as i32)), ("blue", |_, a, _| i((a[0] as u32 & 255) as i32)), ("luminance", |_, a, _| { let c = a[0] as u32; let g = |k: u32| { let v = (c >> k & 255) as f32 / 255.0; if v <= 0.03928 { v / 12.92 } else { ((v + 0.055) / 1.055).powf(2.4) } }; fl(0.2126 * g(16) + 0.7152 * g(8) + 0.0722 * g(0)) }), ("valueOf", |vm, a, _| { let c = vm.new("android/graphics/Color", Data::None); vm.set(c, "c", a[0]); o(c) }), ("toArgb", |vm, a, _| Ok(vm.get(r(a[0]), "c"))),
        ("HSVToColor", |vm, a, m| { let (al, x) = if m.argc() == 2 { (a[0] as u32 & 255, a[1]) } else { (255, a[0]) }; let v = match vm.d(r(x)) { Data::Floats(v) => v.clone(), _ => vec![0.0; 3] }; i((al << 24 | from_hsv(v[0], v[1], v[2])) as i32) }), ("colorToHSV", |vm, a, _| { let v = to_hsv(a[0] as u32); if let Data::Floats(o) = vm.dm(r(a[1])) { o[..3].copy_from_slice(&v) } NOTHING }), ("RGBToHSV", |vm, a, _| { let v = to_hsv((a[0] as u32 & 255) << 16 | (a[1] as u32 & 255) << 8 | a[2] as u32 & 255); if let Data::Floats(o) = vm.dm(r(a[3])) { o[..3].copy_from_slice(&v) } NOTHING }),
    ]);
    g.def("androidx/core/graphics/ColorUtils", ob, "", "", &[("setAlphaComponent", |_, a, _| i((a[0] as u32 & 0xff_ffff | (a[1] as u32 & 255) << 24) as i32)), ("blendARGB", |_, a, _| i(mix(a[0] as u32, a[1] as u32, f(a[2])) as i32)), ("compositeColors", |_, a, _| { let (x, y) = (a[0] as u32, a[1] as u32); let t = (x >> 24) as f32 / 255.0; i((mix(y & 0xff_ffff, x & 0xff_ffff, t) | (255 - (255 - (x >> 24)) * (255 - (y >> 24)) / 255) << 24) as i32) }), ("calculateLuminance", |_, a, _| { let c = a[0] as u32; let g = |k: u32| { let v = (c >> k & 255) as f64 / 255.0; if v <= 0.03928 { v / 12.92 } else { ((v + 0.055) / 1.055).powf(2.4) } }; db(0.2126 * g(16) + 0.7152 * g(8) + 0.0722 * g(0)) })]);
    g.def("android/content/res/ColorStateList", ob, "", "", &[("<init>", |vm, a, _| { let rows = vm.items(r(a[1]))?; let c = match vm.d(r(a[2])) { Data::Ints(v) => v.clone(), _ => vec![] }; let s: Vec<(Vec<i32>, u32)> = rows.iter().zip(c).map(|(q, c)| (match vm.d(*q) { Data::Ints(v) => v.clone(), _ => vec![] }, c as u32)).collect(); *vm.dm(r(a[0])) = Data::Any(Box::new(Rc::new(s) as dr::States)); NOTHING }), ("valueOf", |vm, a, _| o(new_color_list(vm, dr::plain(a[0] as u32)))), ("getDefaultColor", |vm, a, _| { let s = color_list(vm, r(a[0])); i(s.map_or(0, |s| dr::pick(&s, &[])) as i32) }), ("getColorForState", |vm, a, _| { let st = match vm.d(r(a[1])) { Data::Ints(v) => v.clone(), _ => vec![] }; let s = color_list(vm, r(a[0])); i(s.map_or(a[2] as u32, |s| dr::pick(&s, &st)) as i32) }), ("withAlpha", |vm, a, _| { let s = color_list(vm, r(a[0])).unwrap_or_default(); let v = s.iter().map(|(w, c)| (w.clone(), c & 0xff_ffff | (a[1] as u32 & 255) << 24)).collect(); o(new_color_list(vm, Rc::new(v))) }), ("isStateful", |vm, a, _| { let s = color_list(vm, r(a[0])); z(s.is_some_and(|s| s.len() > 1)) })]);
    let tf: Native = |vm, a, m| { let (base, st) = if m.p(0) == "Ljava/lang/String;" { let n = vm.opt(r(a[0])).unwrap_or_default(); ((n.contains("mono") as u64) << 1 | (n.contains("medium") || n.contains("bold") || n.contains("black")) as u64, a[1]) } else { (if a[0] == 0 { 0 } else { vm.get(r(a[0]), "k") & 2 }, if m.argc() == 3 { (a[1] as i32 >= 600) as u64 | (a[2] != 0) as u64 * 2 } else { a[1] }) }; o(typeface(vm, base | st & 1 | (st >> 1 & 1) << 2)) };
    let plain_face: Native = |vm, _, _| o(typeface(vm, 0));
    g.def("android/graphics/Typeface", ob, "", "k", &[("create", tf), ("defaultFromStyle", |vm, a, _| o(typeface(vm, a[0] & 1 | (a[0] >> 1 & 1) << 2))), ("createFromAsset", plain_face), ("createFromFile", plain_face), ("getStyle", |vm, a, _| { let k = vm.get(r(a[0]), "k"); i((k & 1 | (k >> 2 & 1) << 1) as i32) }), ("isBold", |vm, a, _| z(vm.get(r(a[0]), "k") & 1 != 0)), ("isItalic", |vm, a, _| z(vm.get(r(a[0]), "k") & 4 != 0)), ("getWeight", |vm, a, _| i(if vm.get(r(a[0]), "k") & 1 != 0 { 700 } else { 400 }))]);

    g.def("android/graphics/Paint", ob, "", "sh", PAINT);
    g.def("android/text/TextPaint", "android/graphics/Paint", "", "density bgColor linkColor", &[]);
    g.def("android/graphics/Paint$FontMetrics", ob, "", "ascent descent top bottom leading", &[]);
    g.def("android/graphics/Paint$FontMetricsInt", ob, "", "ascent descent top bottom leading", &[]);
    g.def("android/graphics/Path", ob, "", "", PATH);
    g.def("android/graphics/Matrix", ob, "", "", MATRIX);
    g.def("android/graphics/Canvas", ob, "", "", CANVAS);
    g.def("android/graphics/PathMeasure", ob, "", "p at", &[("<init>", |vm, a, m| { if m.argc() == 2 { let s = shape(vm, a[1]).clone(); let p = vm.new("android/graphics/Path", Data::Path(Box::new(s))); vm.set(r(a[0]), "p", p as u64) } NOTHING }), ("setPath", |vm, a, _| { let s = shape(vm, a[1]).clone(); let p = vm.new("android/graphics/Path", Data::Path(Box::new(s))); vm.set(r(a[0]), "p", p as u64); vm.set(r(a[0]), "at", 0); NOTHING }),
        ("getLength", |vm, a, _| { let v = contour(vm, a[0]); fl(length(&v)) }), ("nextContour", |vm, a, _| { let n = vm.get(r(a[0]), "at") + 1; vm.set(r(a[0]), "at", n); z(!contour(vm, a[0]).is_empty()) }), ("isClosed", |vm, a, _| { let v = contour(vm, a[0]); z(v.len() > 2 && v.first() == v.last()) }),
        ("getPosTan", |vm, a, _| { let v = contour(vm, a[0]); if v.is_empty() { return z(false) } let (p, t) = at_length(&v, f(a[1])); for (x, q) in [(a[2], p), (a[3], t)] { if x != 0 { if let Data::Floats(o) = vm.dm(r(x)) { o[0] = q.0; o[1] = q.1 } } } z(true) }),
        ("getSegment", |vm, a, _| { let v = contour(vm, a[0]); let (s, e) = (f(a[1]).max(0.0), f(a[2]).min(length(&v))); if v.is_empty() || s >= e { return z(false) } let mut q = vec![at_length(&v, s).0]; let mut d = 0.0; for w in v.windows(2) { d += (w[1].0 - w[0].0).hypot(w[1].1 - w[0].1); if d > s && d < e { q.push(w[1]) } } q.push(at_length(&v, e).0); let p = shape(vm, a[3]); for (k, x) in q.iter().enumerate() { if k == 0 && (a[4] != 0 || p.segs.is_empty()) { p.segs.push(Seg::M(x.0, x.1)) } else { p.line(x.0, x.1) } } z(true) })]);
    g.def("android/graphics/Bitmap", ob, "android/os/Parcelable", "mutable room", BITMAP);
    g.def("android/graphics/BitmapFactory$Options", ob, "", "inJustDecodeBounds inSampleSize outWidth outHeight outMimeType inPreferredConfig inMutable inScaled inDensity inTargetDensity inScreenDensity inBitmap inDither inPurgeable inInputShareable inPreferQualityOverSpeed inPremultiplied inPreferredColorSpace inTempStorage mCancel outConfig outColorSpace", &[("<init>", |vm, a, _| { let c = constant(vm, "android/graphics/Bitmap$Config", 3)?; for (n, v) in [("inScaled", 1), ("inPremultiplied", 1), ("inPreferredConfig", c)] { vm.set(r(a[0]), n, v) } NOTHING }), ("requestCancelDecode", |vm, a, _| { vm.set(r(a[0]), "mCancel", 1); NOTHING })]);
    g.def("android/graphics/BitmapFactory", ob, "", "", &[
        ("decodeResource", |vm, a, m| { let op = if m.argc() > 2 { a[2] } else { 0 }; let Some(p) = vm.ui.res_text(a[1] as u32) else { return NOTHING }; if p.ends_with(".xml") { return NOTHING } let from = if p.contains("-nodpi") { vm.ui.density } else { [("-xxxhdpi", 4.0), ("-xxhdpi", 3.0), ("-xhdpi", 2.0), ("-tvdpi", 1.33), ("-hdpi", 1.5), ("-ldpi", 0.75)].iter().find(|x| p.contains(x.0)).map_or(1.0, |x| x.1) }; let b = vm.ui.zip.read(&p); let k = vm.ui.density / from; decoded(vm, b, op, k) }),
        ("decodeFileDescriptor", |vm, a, m| { let b = match crate::rt::files::rest(vm, r(a[0])) { Some(b) => b, None => { let c = vm.class("Ljava/io/FileInputStream;"); let s = vm.construct(c, "<init>(Ljava/io/FileDescriptor;)V", &[a[0]])?; match io::read_all(vm, s) { Ok(b) => b, Err(Stop::Throw(_)) => return NOTHING, Err(e) => return Err(e) } } }; decoded(vm, Some(b), if m.argc() > 1 { a[2] } else { 0 }, 1.0) }),
        ("decodeFile", |vm, a, m| { let p = vm.opt(r(a[0])).unwrap_or_default(); let b = io::real(vm, &p).and_then(|p| std::fs::read(p).ok()); decoded(vm, b, if m.argc() > 1 { a[1] } else { 0 }, 1.0) }), ("decodeStream", |vm, a, m| { if a[0] == 0 { return NOTHING } let op = if m.argc() > 1 { a[2] } else { 0 }; let b = picture(vm, r(a[0]), op); decoded(vm, Some(b), op, 1.0) }), ("decodeByteArray", |vm, a, m| { let b = vm.bytes(r(a[0])); let (s, n) = (a[1] as usize, a[2] as usize); let b = b.get(s..(s + n).min(b.len())).map(|b| b.to_vec()); decoded(vm, b, if m.argc() > 3 { a[3] } else { 0 }, 1.0) }),
    ]);

    // Shaders and effects.
    g.def("android/graphics/Shader", ob, "", "", &[("setLocalMatrix", |vm, a, _| { let t = if a[1] == 0 { Transform::identity() } else { *mx(vm, a[1]) }; if let Data::Any(x) = vm.dm(r(a[0])) { if let Some(s) = x.downcast_mut::<Shade>() { s.ts = t } } NOTHING })]);
    fn stops(vm: &mut Vm, a: &[u64], m: &Method, k: usize) -> (Vec<u32>, Vec<f32>, u8) { let (c, p) = if m.p(k - 1) == "I" { (vec![a[k] as u32, a[k + 1] as u32], vec![]) } else { (match vm.d(r(a[k])) { Data::Ints(v) => v.iter().map(|x| *x as u32).collect(), Data::Longs(v) => v.iter().map(|x| (*x >> 32) as u32).collect(), _ => vec![] }, if a[k + 1] == 0 { vec![] } else { match vm.d(r(a[k + 1])) { Data::Floats(v) => v.clone(), _ => vec![] } }) }; let t = a.get(k + 2).map_or(0, |t| ord(vm, *t).max(0)); (c, p, t as u8) }
    g.def("android/graphics/LinearGradient", "android/graphics/Shader", "", "", &[("<init>", |vm, a, m| { let (colors, at, tile) = stops(vm, a, m, 5); *vm.dm(r(a[0])) = Data::Any(Box::new(Shade { fill: Fill::Linear([f(a[1]), f(a[2]), f(a[3]), f(a[4])]), colors, at, tile, pix: None, ts: Transform::identity() })); NOTHING })]);
    g.def("android/graphics/RadialGradient", "android/graphics/Shader", "", "", &[("<init>", |vm, a, m| { let (colors, at, tile) = stops(vm, a, m, 4); *vm.dm(r(a[0])) = Data::Any(Box::new(Shade { fill: Fill::Radial(f(a[1]), f(a[2]), f(a[3])), colors, at, tile, pix: None, ts: Transform::identity() })); NOTHING })]);
    g.def("android/graphics/SweepGradient", "android/graphics/Shader", "", "", &[("<init>", |vm, a, m| { let (colors, at, _) = stops(vm, a, m, 3); *vm.dm(r(a[0])) = Data::Any(Box::new(Shade { fill: Fill::Sweep(f(a[1]), f(a[2])), colors, at, tile: 0, pix: None, ts: Transform::identity() })); NOTHING })]);
    g.def("android/graphics/BitmapShader", "android/graphics/Shader", "", "", &[("<init>", |vm, a, _| { let p = pixels(vm, r(a[1]))?; let tile = ord(vm, a[2]).max(0) as u8; *vm.dm(r(a[0])) = Data::Any(Box::new(Shade { fill: Fill::Image, colors: vec![], at: vec![], tile, pix: Some(p), ts: Transform::identity() })); NOTHING })]);
    g.same("android/graphics/PathEffect android/graphics/Xfermode android/graphics/ColorFilter android/graphics/MaskFilter android/graphics/PaintFlagsDrawFilter android/graphics/DrawFilter", ob, "");
    g.def("android/graphics/DashPathEffect", "android/graphics/PathEffect", "", "gaps at", &[("<init>", |vm, a, _| keep(vm, a, &["gaps", "at"]))]);
    g.def("android/graphics/CornerPathEffect", "android/graphics/PathEffect", "", "gaps at", &[]);
    g.def("android/graphics/BlurMaskFilter", "android/graphics/MaskFilter", "", "", &[]);
    g.def("android/graphics/PorterDuffXfermode", "android/graphics/Xfermode", "", "mode", &[("<init>", |vm, a, _| keep(vm, a, &["mode"]))]);
    g.def("android/graphics/PorterDuffColorFilter", "android/graphics/ColorFilter", "", "color mode", &[("<init>", |vm, a, _| keep(vm, a, &["color", "mode"]))]);
    g.def("android/graphics/BlendModeColorFilter", "android/graphics/ColorFilter", "", "color mode", &[("<init>", |vm, a, _| keep(vm, a, &["color", "mode"]))]);
    g.def("android/graphics/LightingColorFilter", "android/graphics/ColorFilter", "", "", &[]);
    g.def("android/graphics/ColorMatrixColorFilter", "android/graphics/ColorFilter", "", "", &[]);
    g.def("android/graphics/ColorMatrix", ob, "", "", &[]);
    g.def("androidx/core/graphics/BlendModeColorFilterCompat", ob, "", "", &[("createBlendModeColorFilterCompat", |vm, a, _| { let c = vm.new("android/graphics/PorterDuffColorFilter", Data::None); vm.set(c, "color", a[0]); o(c) })]);
    g.def("android/graphics/Region", ob, "", "left top right bottom", &[("set", |vm, a, m| if m.argc() == 4 { keep(vm, a, &["left", "top", "right", "bottom"]) } else { NOTHING }), ("setPath", |vm, a, _| { let b = shape(vm, a[1]).bounds(); set_rect(vm, r(a[0]), (b.0 as i32, b.1 as i32, b.2 as i32, b.3 as i32)); z(true) }), ("contains", |vm, a, _| { let b = get_rect(vm, r(a[0])); let (x, y) = (a[1] as i32, a[2] as i32); z(x >= b.0 && x < b.2 && y >= b.1 && y < b.3) }), ("getBounds", |vm, a, _| { let b = get_rect(vm, r(a[0])); o(rect(vm, b)) })]);

    // Drawables.
    g.iface("android/graphics/drawable/Drawable$Callback", "", &[]);
    g.iface("android/graphics/drawable/Animatable", "", &[]);
    g.def("android/graphics/drawable/Drawable", ob, "", "bmp", DRAWABLE);
    g.def("android/graphics/drawable/Drawable$ConstantState", ob, "", "d", &[("newDrawable", |vm, a, _| { let d = r(vm.get(r(a[0]), "d")); let (k, b, al, t, lv) = { let x = dr::dw(vm, d); (x.kind.clone(), x.bounds, x.alpha, x.tint.clone(), x.level) }; if matches!(k, dr::Kind::Custom) { return o(d) } let n = dr::make(vm, k); let x = dr::dw(vm, n); (x.bounds, x.alpha, x.tint, x.level) = (b, al, t, lv); o(n) })]);
    const D: &str = "android/graphics/drawable/Drawable";
    g.def("android/graphics/drawable/ColorDrawable", D, "", "", &[("<init>", |vm, a, m| { dr::dw(vm, r(a[0])).kind = dr::Kind::Color(if m.argc() == 1 { a[1] as u32 } else { 0 }); NOTHING }), ("setColor", |vm, a, _| { dr::dw(vm, r(a[0])).kind = dr::Kind::Color(a[1] as u32); invalidate(vm, r(a[0])); NOTHING }), ("getColor", |vm, a, _| i(match dr::dw(vm, r(a[0])).kind { dr::Kind::Color(c) => c as i32, _ => 0 }))]);
    g.def("android/graphics/drawable/GradientDrawable", D, "", "", GRADIENT);
    g.def("android/graphics/drawable/ShapeDrawable", D, "", "paint", &[("<init>", |vm, a, m| { let k = if m.argc() == 1 && a[1] != 0 && vm.is(r(a[1]), "android/graphics/drawable/shapes/OvalShape") { 1 } else { 0 }; let rad = if m.argc() == 1 && a[1] != 0 && vm.slot(r(a[1]), "radii") != usize::MAX { match vm.d(r(vm.get(r(a[1]), "radii"))) { Data::Floats(v) if v.len() >= 8 => [v[0], v[2], v[4], v[6]], _ => [0.0; 4] } } else { [0.0; 4] }; let s = info(vm, a[0]); s.shape = k; s.radii = rad; s.color = Some(dr::plain(0xff000000)); NOTHING }), ("getPaint", |vm, a, _| { let mut p = r(vm.get(r(a[0]), "paint")); if p == 0 { p = vm.new("azz/ShapePaint", Data::None); vm.set(p, "d", a[0]); vm.set(r(a[0]), "paint", p as u64) } o(p) }), ("setIntrinsicWidth", |vm, a, _| { info(vm, a[0]).w = a[1] as i32; NOTHING }), ("setIntrinsicHeight", |vm, a, _| { info(vm, a[0]).h = a[1] as i32; NOTHING })]);
    g.def("azz/ShapePaint", "android/graphics/Paint", "", "d", &[("setColor", |vm, a, _| { pt(vm, a[0]).color = a[1] as u32; let d = vm.get(r(a[0]), "d"); info(vm, d).color = Some(dr::plain(a[1] as u32)); dirty(vm); NOTHING })]);
    g.def("android/graphics/drawable/shapes/Shape", ob, "", "", &[]);
    g.def("android/graphics/drawable/shapes/RectShape", "android/graphics/drawable/shapes/Shape", "", "", &[]);
    g.def("android/graphics/drawable/shapes/OvalShape", "android/graphics/drawable/shapes/RectShape", "", "", &[]);
    g.def("android/graphics/drawable/shapes/RoundRectShape", "android/graphics/drawable/shapes/RectShape", "", "radii", &[("<init>", |vm, a, _| keep(vm, a, &["radii"]))]);
    let bd: Native = |vm, a, m| { let k = (1..=m.argc()).find(|k| m.p(k - 1).ends_with("Bitmap;")).unwrap_or(0); if k > 0 && a[k] != 0 { let pix = pixels(vm, r(a[k]))?; dr::dw(vm, r(a[0])).kind = dr::Kind::Image { pix, gravity: 0x77, scale: 1.0, tile: false }; vm.set(r(a[0]), "bmp", a[k]) } NOTHING };
    let gb: Native = |vm, a, _| { let b = vm.get(r(a[0]), "bmp"); if b != 0 { return Ok(b) } let p = match &dr::dw(vm, r(a[0])).kind { dr::Kind::Image { pix, .. } => pix.clone(), _ => return NOTHING }; let b = bitmap(vm, p); vm.set(b, "mutable", 0); vm.set(r(a[0]), "bmp", b as u64); o(b) };
    g.def("android/graphics/drawable/BitmapDrawable", D, "", "", &[("<init>", bd), ("getBitmap", gb), ("setGravity", |vm, a, _| { if let dr::Kind::Image { gravity, .. } = &mut dr::dw(vm, r(a[0])).kind { *gravity = a[1] as i32 } NOTHING }), ("setTileModeXY", |vm, a, _| { if let dr::Kind::Image { tile, .. } = &mut dr::dw(vm, r(a[0])).kind { *tile = true } NOTHING }), ("setAntiAlias", |_, _, _| NOTHING), ("getPaint", |vm, _, _| o(vm.new("android/graphics/Paint", Data::None)))]);
    g.def("androidx/core/graphics/drawable/RoundedBitmapDrawable", "android/graphics/drawable/BitmapDrawable", "", "", &[("setCornerRadius", |_, _, _| NOTHING), ("setCircular", |vm, a, _| { round_picture(vm, r(a[0])); NOTHING })]);
    g.def("androidx/core/graphics/drawable/RoundedBitmapDrawableFactory", ob, "", "", &[("create", |vm, a, _| { let d = bitmap_drawable(vm, r(a[1])); if d == 0 { return NOTHING } let k = dr::dw(vm, d).kind.clone(); let n = vm.new("androidx/core/graphics/drawable/RoundedBitmapDrawable", Data::Draw(Box::new(dr::Drawable::new(k)))); vm.set(n, "bmp", a[1]); o(n) })]);
    g.def("android/graphics/drawable/NinePatchDrawable", D, "", "", &[]);
    g.def("android/graphics/drawable/LayerDrawable", D, "", "", &[("<init>", |vm, a, _| { let v = vm.items(r(a[1]))?; *layers(vm, a[0]) = v.into_iter().map(|d| (d, (0, 0, 0, 0), 0, 0, 0)).collect(); NOTHING }), ("getDrawable", |vm, a, _| { let x = layers(vm, a[0]).get(a[1] as usize).map_or(0, |x| x.0); o(x) }), ("getNumberOfLayers", |vm, a, _| i(layers(vm, a[0]).len() as i32)), ("setLayerInset", |vm, a, _| { if let Some(x) = layers(vm, a[0]).get_mut(a[1] as usize) { x.1 = (a[2] as i32, a[3] as i32, a[4] as i32, a[5] as i32) } NOTHING }), ("setLayerSize", |vm, a, _| { if let Some(x) = layers(vm, a[0]).get_mut(a[1] as usize) { x.2 = a[2] as i32; x.3 = a[3] as i32 } NOTHING }), ("setLayerGravity", |vm, a, _| { if let Some(x) = layers(vm, a[0]).get_mut(a[1] as usize) { x.4 = a[2] as i32 } NOTHING }),
        ("findDrawableByLayerId", |vm, a, _| { let v: Vec<Ref> = layers(vm, a[0]).iter().map(|x| x.0).collect(); o(v.into_iter().find(|d| vm.ui.layer_ids.get(d) == Some(&(a[1] as u32))).unwrap_or(0)) }), ("setId", |vm, a, _| { let d = layers(vm, a[0]).get(a[1] as usize).map_or(0, |x| x.0); vm.ui.layer_ids.insert(d, a[2] as u32); NOTHING }), ("setDrawable", |vm, a, _| { if let Some(x) = layers(vm, a[0]).get_mut(a[1] as usize) { x.0 = r(a[2]) } NOTHING }), ("setDrawableByLayerId", |vm, a, _| { let v: Vec<Ref> = layers(vm, a[0]).iter().map(|x| x.0).collect(); if let Some(k) = v.iter().position(|d| vm.ui.layer_ids.get(d) == Some(&(a[1] as u32))) { layers(vm, a[0])[k].0 = r(a[2]); vm.ui.layer_ids.insert(r(a[2]), a[1] as u32); return z(true) } z(false) })]);
    g.def("android/graphics/drawable/StateListDrawable", D, "", "", &[("<init>", |vm, a, _| { dr::dw(vm, r(a[0])).kind = dr::Kind::Selector(vec![]); NOTHING }), ("addState", |vm, a, _| { let s = match vm.d(r(a[1])) { Data::Ints(v) => v.clone(), _ => vec![] }; let x = dr::dw(vm, r(a[0])); if let dr::Kind::Selector(v) = &mut x.kind { v.push((s, r(a[2]))) } else { x.kind = dr::Kind::Selector(vec![(s, r(a[2]))]) } NOTHING })]);
    g.def("android/graphics/drawable/LevelListDrawable", D, "", "", &[("addLevel", |vm, a, _| { let e = (a[1] as i32, a[2] as i32, r(a[3])); let x = dr::dw(vm, r(a[0])); if let dr::Kind::Levels(v) = &mut x.kind { v.push(e) } else { x.kind = dr::Kind::Levels(vec![e]) } NOTHING })]);
    g.def("android/graphics/drawable/TransitionDrawable", "android/graphics/drawable/LayerDrawable", "", "", &[("startTransition", |_, _, _| NOTHING), ("setCrossFadeEnabled", |_, _, _| NOTHING), ("reverseTransition", |_, _, _| NOTHING)]);
    g.def("android/graphics/drawable/AdaptiveIconDrawable", D, "", "", &[("<init>", |vm, a, _| { dr::dw(vm, r(a[0])).kind = dr::Kind::Adaptive(vec![r(a[1]), r(a[2])]); NOTHING }), ("getBackground", |vm, a, _| adaptive(vm, a, 0)), ("getForeground", |vm, a, _| adaptive(vm, a, 1))]);
    fn adaptive(vm: &mut Vm, a: &[u64], i: usize) -> R { let d = match &dr::dw(vm, r(a[0])).kind { dr::Kind::Adaptive(v) => v.get(i).copied().unwrap_or(0), _ => 0 }; o(d) }
    g.def("android/graphics/drawable/InsetDrawable", D, "", "", &[("<init>", |vm, a, m| { let b = if m.argc() == 5 { (a[2] as i32, a[3] as i32, a[4] as i32, a[5] as i32) } else { let v = a[2] as i32; (v, v, v, v) }; dr::dw(vm, r(a[0])).kind = dr::Kind::Inset(r(a[1]), b); NOTHING })]);
    g.def("android/graphics/drawable/RippleDrawable", "android/graphics/drawable/LayerDrawable", "", "", &[("<init>", |vm, a, _| { let c = color_list(vm, r(a[1])).map_or(0x33000000, |c| dr::pick(&c, &[])); dr::dw(vm, r(a[0])).kind = dr::Kind::Ripple { color: c, inner: r(a[2]) }; NOTHING }), ("setColor", |vm, a, _| { let c = color_list(vm, r(a[1])).map_or(0, |c| dr::pick(&c, &[])); if let dr::Kind::Ripple { color, .. } = &mut dr::dw(vm, r(a[0])).kind { *color = c } NOTHING }), ("getDrawable", |vm, a, _| o(match dr::dw(vm, r(a[0])).kind { dr::Kind::Ripple { inner, .. } => inner, _ => 0 }))]);
    g.def("android/graphics/drawable/ClipDrawable", D, "", "", &[("<init>", |vm, a, _| { dr::dw(vm, r(a[0])).kind = dr::Kind::Clip(r(a[1]), a[3] as i32); NOTHING })]);
    g.def("android/graphics/drawable/ScaleDrawable", D, "", "", &[("<init>", |vm, a, _| { dr::dw(vm, r(a[0])).kind = dr::Kind::Clip(r(a[1]), 1); NOTHING }), ("getDrawable", |vm, a, _| o(match dr::dw(vm, r(a[0])).kind { dr::Kind::Clip(d, _) => d, _ => 0 }))]);
    g.def("android/graphics/drawable/RotateDrawable", D, "", "", &[]);
    g.def("android/graphics/drawable/VectorDrawable", D, "", "", &[]);
    g.def("androidx/vectordrawable/graphics/drawable/VectorDrawableCompat", "android/graphics/drawable/VectorDrawable", "", "", &[("create", |vm, a, _| o(res_drawable(vm, a[1])))]);
    g.def("android/graphics/drawable/AnimationDrawable", "android/graphics/drawable/LevelListDrawable", "android/graphics/drawable/Animatable", "", &[("start", |_, _, _| NOTHING), ("stop", |_, _, _| NOTHING), ("isRunning", |_, _, _| z(false)), ("setOneShot", |_, _, _| NOTHING), ("addFrame", |vm, a, _| { let x = dr::dw(vm, r(a[0])); if !matches!(x.kind, dr::Kind::Levels(_)) { x.kind = dr::Kind::Levels(vec![(0, 0, r(a[1]))]) } NOTHING })]);
    g.def("android/graphics/drawable/AnimatedVectorDrawable", "android/graphics/drawable/VectorDrawable", "android/graphics/drawable/Animatable", "", &[("start", |_, _, _| NOTHING), ("stop", |_, _, _| NOTHING), ("isRunning", |_, _, _| z(false))]);
    g.def("android/graphics/drawable/Icon", ob, "", "id", &[("createWithResource", |vm, a, _| { let x = vm.new("android/graphics/drawable/Icon", Data::None); vm.set(x, "id", a[1]); o(x) })]);
    g.def("androidx/core/graphics/drawable/DrawableCompat", ob, "", "", &[("wrap", |_, a, _| Ok(a[0])), ("unwrap", |_, a, _| Ok(a[0])), ("setTint", |vm, a, _| vm.call(r(a[0]), "setTint(I)V", &[a[1]])), ("setTintList", |vm, a, _| vm.call(r(a[0]), "setTintList(Landroid/content/res/ColorStateList;)V", &[a[1]])), ("setTintMode", |_, _, _| NOTHING), ("getAlpha", |vm, a, _| i(dr::dw(vm, r(a[0])).alpha as i32))]);

    // Text with looks.
    g.iface("android/text/Spanned", "java/lang/CharSequence", &[]);
    g.iface("android/text/Spannable", "android/text/Spanned", &[]);
    g.iface("android/text/Editable", "android/text/Spannable java/lang/Appendable", &[]);
    g.iface("android/text/GetChars", "java/lang/CharSequence", &[]);
    g.iface("android/text/ParcelableSpan", "", &[]);
    g.iface("android/text/TextWatcher", "", &[]);
    g.def("azz/Span", ob, "", "what start end flags", &[]);
    g.def("android/text/SpannableStringBuilder", ob, "android/text/Editable", "spans view", SPANNED);
    g.def("android/text/SpannableString", ob, "android/text/Spannable", "spans view", SPANNED);
    g.def("android/text/SpannedString", ob, "android/text/Spanned", "spans view", SPANNED);
    let fac: Native = |vm, a, _| { let u = units(vm, r(a[1]))?; o(vm.new("android/text/SpannableStringBuilder", Data::Buf(u))) };
    g.def("android/text/Editable$Factory", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "android/text/Editable$Factory"))), ("newEditable", fac)]);
    g.def("android/text/Spannable$Factory", ob, "", "", &[("getInstance", |vm, _, _| o(single(vm, "android/text/Spannable$Factory"))), ("newSpannable", fac)]);
    g.same("android/text/style/CharacterStyle android/view/TouchDelegate", ob, "");
    g.def("android/text/style/MetricAffectingSpan", "android/text/style/CharacterStyle", "", "v", &[]);
    let one: Native = |vm, a, m| { if m.argc() > 0 { vm.set(r(a[0]), "v", a[1]) } NOTHING };
    let getv: Native = |vm, a, _| Ok(vm.get(r(a[0]), "v"));
    for (n, get) in [("android/text/style/ForegroundColorSpan", "getForegroundColor"), ("android/text/style/BackgroundColorSpan", "getBackgroundColor"), ("android/text/style/StyleSpan", "getStyle"), ("android/text/style/RelativeSizeSpan", "getSizeChange"), ("android/text/style/UnderlineSpan", "getV"), ("android/text/style/StrikethroughSpan", "getV"), ("android/text/style/SuperscriptSpan", "getV"), ("android/text/style/SubscriptSpan", "getV"), ("android/text/style/ScaleXSpan", "getScaleX")] { g.def(n, "android/text/style/MetricAffectingSpan", "android/text/ParcelableSpan", "", &[("<init>", one), (get, getv)]) }
    g.def("android/text/style/AbsoluteSizeSpan", "android/text/style/MetricAffectingSpan", "", "dip", &[("<init>", |vm, a, _| keep(vm, a, &["v", "dip"])), ("getSize", getv)]);
    g.def("android/text/style/TypefaceSpan", "android/text/style/MetricAffectingSpan", "", "family", &[("<init>", |vm, a, m| { if m.p(0) == "Ljava/lang/String;" { vm.set(r(a[0]), "family", a[1]) } else { let k = vm.get(r(a[1]), "k"); let s = vm.str(if k & 2 != 0 { "monospace" } else if k & 1 != 0 { "sans-bold" } else { "sans" }); vm.set(r(a[0]), "family", s as u64) } NOTHING }), ("getFamily", |vm, a, _| Ok(vm.get(r(a[0]), "family")))]);
    g.def("android/text/style/ClickableSpan", "android/text/style/CharacterStyle", "", "", &[("updateDrawState", |_, _, _| NOTHING)]);
    g.def("android/text/style/URLSpan", "android/text/style/ClickableSpan", "", "url v", &[("<init>", |vm, a, _| keep(vm, a, &["url"])), ("getURL", |vm, a, _| Ok(vm.get(r(a[0]), "url"))), ("onClick", |vm, a, _| { let u = vm.s(r(vm.get(r(a[0]), "url"))); let c = view::view(vm, r(a[1])).map_or(0, |v| v.ctx); if c == 0 { app::open_link(vm, &u); return NOTHING } let (x, act, d) = (vm.new("android/content/Intent", Data::None), vm.str("android.intent.action.VIEW"), content::uri(vm, &u)); vm.set(x, "act", act as u64); vm.set(x, "data", d as u64); vm.call(c, "startActivity(Landroid/content/Intent;)V", &[x as u64]) })]);
    g.same("android/text/style/ImageSpan android/text/style/BulletSpan android/text/style/LeadingMarginSpan$Standard android/text/style/AlignmentSpan$Standard android/text/style/QuoteSpan android/text/style/ReplacementSpan", "android/text/style/CharacterStyle", "");
    let fromhtml: Native = |vm, a, _| { if a[0] == 0 { return Err(vm.npe("html is null")) } let s = vm.s(r(a[0])); o(html(vm, &s)) };
    let tohtml: Native = |vm, a, _| { let s = seq(vm, r(a[0]))?; let t = escape(&s).replace('\n', "<br>\n"); o(vm.str(&t)) };
    let esc: Native = |vm, a, _| { let s = seq(vm, r(a[0]))?; let t = escape(&s); o(vm.str(&t)) };
    g.def("android/text/Html", ob, "", "", &[("fromHtml", fromhtml), ("toHtml", tohtml), ("escapeHtml", esc)]);
    g.def("androidx/core/text/HtmlCompat", ob, "", "", &[("fromHtml", fromhtml), ("toHtml", tohtml)]);
    g.def("android/text/Layout", ob, "", "t p w align", LAYOUT);
    g.def("android/text/StaticLayout", "android/text/Layout", "", "", &[]);
    g.def("android/text/DynamicLayout", "android/text/Layout", "", "", &[]);
    g.def("android/text/StaticLayout$Builder", ob, "", "t p w align mul add most", &[("obtain", |vm, a, _| { let b = vm.new("android/text/StaticLayout$Builder", Data::None); let t = if a[1] == 0 && a[2] as i32 as usize >= vm.text16(r(a[0])).len() { a[0] } else { vm.call(r(a[0]), "subSequence(II)Ljava/lang/CharSequence;", &[a[1], a[2]])? }; for (n, v) in [("t", t), ("p", a[3]), ("w", a[4])] { vm.set(b, n, v) } o(b) }), ("setAlignment", |vm, a, _| { let n = ord(vm, a[1]); vm.set(r(a[0]), "align", n.max(0) as u64); Ok(a[0]) }), ("setLineSpacing", |vm, a, _| { vm.set(r(a[0]), "add", a[1]); vm.set(r(a[0]), "mul", a[2]); Ok(a[0]) }), ("setMaxLines", |vm, a, _| { vm.set(r(a[0]), "most", a[1]); Ok(a[0]) }), ("setIncludePad", |_, a, _| Ok(a[0])), ("setEllipsize", |_, a, _| Ok(a[0])), ("setEllipsizedWidth", |_, a, _| Ok(a[0])), ("setBreakStrategy", |_, a, _| Ok(a[0])), ("setHyphenationFrequency", |_, a, _| Ok(a[0])),
        ("build", |vm, a, _| { let b = r(a[0]); let g = |vm: &Vm, n: &str| vm.get(b, n); let most = g(vm, "most") as i32; let x = text_layout(vm, r(vm.get(b, "t")), r(vm.get(b, "p")), g(vm, "w") as i32, g(vm, "align") as i32, f(g(vm, "mul")), f(g(vm, "add")), if most == i32::MAX { 0 } else { most })?; o(x) })]);
    g.iface("android/text/InputFilter", "", &[]);
    g.def("android/text/InputFilter$LengthFilter", ob, "android/text/InputFilter", "max", &[("<init>", |vm, a, _| keep(vm, a, &["max"])), ("getMax", |vm, a, _| Ok(vm.get(r(a[0]), "max"))), ("filter", |vm, a, _| { let have = seq(vm, r(a[4]))?.encode_utf16().count() as i32 - (a[6] as i32 - a[5] as i32); let keep = (vm.get(r(a[0]), "max") as i32 - have).max(0); let n = a[3] as i32 - a[2] as i32; if keep >= n { return NOTHING } let u = units(vm, r(a[1]))?; let s = String::from_utf16_lossy(&u[a[2] as usize..(a[2] as usize + keep as usize).min(u.len())]); o(vm.str(&s)) })]);
    g.def("android/text/InputFilter$AllCaps", ob, "android/text/InputFilter", "", &[("filter", |vm, a, _| { let u = units(vm, r(a[1]))?; let s = String::from_utf16_lossy(&u[(a[2] as usize).min(u.len())..(a[3] as usize).min(u.len())]).to_uppercase(); o(vm.str(&s)) })]);
    g.same("android/text/method/LinkMovementMethod android/text/method/ScrollingMovementMethod android/text/method/ArrowKeyMovementMethod android/text/method/PasswordTransformationMethod android/text/method/HideReturnsTransformationMethod android/text/method/SingleLineTransformationMethod", "android/text/method/BaseMovementMethod", "");
    for n in ["LinkMovementMethod", "ScrollingMovementMethod", "ArrowKeyMovementMethod", "PasswordTransformationMethod", "HideReturnsTransformationMethod", "SingleLineTransformationMethod"] { let full: &'static str = Box::leak(format!("android/text/method/{n}").into_boxed_str()); g.add(full, &[("getInstance", |vm, _, m| { let c = vm.java_name(m.class).replace('.', "/"); o(single(vm, &c)) })]) }
    g.def("android/text/method/BaseMovementMethod", ob, "", "", &[]);
    g.def("android/text/method/DigitsKeyListener", ob, "", "", &[("getInstance", |vm, _, _| o(vm.new("android/text/method/DigitsKeyListener", Data::None)))]);
    g.def("android/text/util/Linkify", ob, "", "", &[("addLinks", |_, _, _| z(false))]);
}
fn escape(s: &str) -> String { s.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;") }
fn contour(vm: &mut Vm, m: u64) -> Vec<(f32, f32)> { let (p, n) = (vm.get(r(m), "p"), vm.get(r(m), "at") as usize); if p == 0 { return vec![] } flat(shape(vm, p)).into_iter().nth(n).unwrap_or_default() }
/// Cut a picture to a circle.
fn round_picture(vm: &mut Vm, d: Ref) {
    let p = match &dr::dw(vm, d).kind { dr::Kind::Image { pix, .. } => pix.clone(), _ => return };
    let (w, h) = { let q = p.borrow(); (q.width() as f32, q.height() as f32) };
    let Some(n) = Pixmap::new(w as u32, h as u32) else { return };
    let n = Rc::new(RefCell::new(n));
    let mut t = Draw::new(n.clone());
    let mut s = Shape::default();
    let q = w.min(h) / 2.0;
    s.oval(w / 2.0 - q, h / 2.0 - q, w / 2.0 + q, h / 2.0 + q);
    t.clip_path(&s, false);
    t.image(&p.borrow(), (0.0, 0.0, w, h), (0.0, 0.0, w, h), &Paint::default());
    if let dr::Kind::Image { pix, .. } = &mut dr::dw(vm, d).kind { *pix = n }
}
pub fn to_hsv(c: u32) -> [f32; 3] { let (q, g, b) = ((c >> 16 & 255) as f32 / 255.0, (c >> 8 & 255) as f32 / 255.0, (c & 255) as f32 / 255.0); let (mx, mn) = (q.max(g).max(b), q.min(g).min(b)); let d = mx - mn; let h = if d == 0.0 { 0.0 } else if mx == q { 60.0 * ((g - b) / d).rem_euclid(6.0) } else if mx == g { 60.0 * ((b - q) / d + 2.0) } else { 60.0 * ((q - g) / d + 4.0) }; [h, if mx == 0.0 { 0.0 } else { d / mx }, mx] }
pub fn from_hsv(h: f32, s: f32, v: f32) -> u32 { let (s, v) = (s.clamp(0.0, 1.0), v.clamp(0.0, 1.0)); let c = v * s; let k = h.rem_euclid(360.0) / 60.0; let x = c * (1.0 - (k % 2.0 - 1.0).abs()); let (q, g, b) = match k as i32 { 0 => (c, x, 0.0), 1 => (x, c, 0.0), 2 => (0.0, c, x), 3 => (0.0, x, c), 4 => (x, 0.0, c), _ => (c, 0.0, x) }; let m = v - c; let f = |t: f32| ((t + m) * 255.0 + 0.5) as u32; f(q) << 16 | f(g) << 8 | f(b) }
