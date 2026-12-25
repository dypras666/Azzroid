//! ConstraintLayout: each side of a view is tied to a side of another view or of the parent.
use super::view::*;
use super::*;

pub const FIELDS: &str = "leftToLeft leftToRight rightToLeft rightToRight topToTop topToBottom bottomToTop bottomToBottom baselineToBaseline startToStart startToEnd endToStart endToEnd horizontalBias verticalBias dimensionRatio horizontalWeight verticalWeight horizontalChainStyle verticalChainStyle constrainedWidth constrainedHeight matchConstraintMinWidth matchConstraintMaxWidth matchConstraintMinHeight matchConstraintMaxHeight matchConstraintPercentWidth matchConstraintPercentHeight guideBegin guideEnd guidePercent orientation goneLeftMargin goneTopMargin goneRightMargin goneBottomMargin";
/// The value of one attribute.
pub enum V { Id(i32), Text(String), Px(f32), Num(f32), Int(i32) }

pub fn defaults(vm: &mut Vm, p: Ref) {
    for f in FIELDS.split(' ').take(13).chain(["guideBegin", "guideEnd", "orientation"]) { vm.set(p, f, u32::MAX as u64) }
    for (f, v) in [("horizontalBias", 0.5f32), ("verticalBias", 0.5), ("horizontalWeight", -1.0), ("verticalWeight", -1.0), ("matchConstraintPercentWidth", 1.0), ("matchConstraintPercentHeight", 1.0), ("guidePercent", -1.0)] { vm.set(p, f, v.to_bits() as u64) }
}
pub fn attrs(vm: &mut Vm, p: Ref, get: &dyn Fn(&Vm, &str) -> Option<V>) {
    const SIDES: [(&str, &str); 13] = [("layout_constraintLeft_toLeftOf", "leftToLeft"), ("layout_constraintLeft_toRightOf", "leftToRight"), ("layout_constraintRight_toLeftOf", "rightToLeft"), ("layout_constraintRight_toRightOf", "rightToRight"), ("layout_constraintTop_toTopOf", "topToTop"), ("layout_constraintTop_toBottomOf", "topToBottom"), ("layout_constraintBottom_toTopOf", "bottomToTop"), ("layout_constraintBottom_toBottomOf", "bottomToBottom"), ("layout_constraintBaseline_toBaselineOf", "baselineToBaseline"), ("layout_constraintStart_toStartOf", "startToStart"), ("layout_constraintStart_toEndOf", "startToEnd"), ("layout_constraintEnd_toStartOf", "endToStart"), ("layout_constraintEnd_toEndOf", "endToEnd")];
    for (a, f) in SIDES { if let Some(v) = get(vm, a) { let id = match v { V::Id(i) => i, V::Int(i) => i.max(0), _ => 0 }; vm.set(p, f, id as u32 as u64) } }
    const FL: [(&str, &str); 9] = [("layout_constraintHorizontal_bias", "horizontalBias"), ("layout_constraintVertical_bias", "verticalBias"), ("layout_constraintHorizontal_weight", "horizontalWeight"), ("layout_constraintVertical_weight", "verticalWeight"), ("layout_constraintWidth_percent", "matchConstraintPercentWidth"), ("layout_constraintHeight_percent", "matchConstraintPercentHeight"), ("layout_constraintGuide_percent", "guidePercent"), ("", ""), ("", "")];
    for (a, f) in FL { if a.is_empty() { continue } if let Some(v) = get(vm, a) { let x = match v { V::Num(x) | V::Px(x) => x, V::Int(i) => i as f32, _ => continue }; vm.set(p, f, x.to_bits() as u64) } }
    const INTS: [(&str, &str); 17] = [("layout_constraintHorizontal_chainStyle", "horizontalChainStyle"), ("layout_constraintVertical_chainStyle", "verticalChainStyle"), ("layout_constrainedWidth", "constrainedWidth"), ("layout_constrainedHeight", "constrainedHeight"), ("layout_constraintWidth_min", "matchConstraintMinWidth"), ("layout_constraintWidth_max", "matchConstraintMaxWidth"), ("layout_constraintHeight_min", "matchConstraintMinHeight"), ("layout_constraintHeight_max", "matchConstraintMaxHeight"), ("layout_constraintGuide_begin", "guideBegin"), ("layout_constraintGuide_end", "guideEnd"), ("orientation", "orientation"), ("layout_goneMarginStart", "goneLeftMargin"), ("layout_goneMarginLeft", "goneLeftMargin"), ("layout_goneMarginTop", "goneTopMargin"), ("layout_goneMarginEnd", "goneRightMargin"), ("layout_goneMarginRight", "goneRightMargin"), ("layout_goneMarginBottom", "goneBottomMargin")];
    for (a, f) in INTS { if let Some(v) = get(vm, a) { let x = match v { V::Int(i) => i, V::Px(x) => (x + 0.5) as i32, V::Num(x) => x as i32, _ => continue }; vm.set(p, f, x as u32 as u64) } }
    if let Some(V::Text(t)) = get(vm, "layout_constraintDimensionRatio") { let s = vm.str(&t); vm.set(p, "dimensionRatio", s as u64) } else if let Some(V::Num(x)) = get(vm, "layout_constraintDimensionRatio") { let s = vm.str(&x.to_string()); vm.set(p, "dimensionRatio", s as u64) }
}
/// Views that a Barrier or Group speaks of, kept as a tag.
pub fn set_refs(vm: &mut Vm, v: Ref, ids: Vec<i32>) { let c = vm.class("[I"); let a = vm.new_of(c, Data::Ints(ids)); let w = vw(vm, v); w.tags.retain(|t| t.0 != -61); w.tags.push((-61, a)); vm.ui.relayout = true; vm.ui.dirty = true }
fn refs_of(vm: &mut Vm, v: Ref) -> Vec<i32> { let a = vw(vm, v).tags.iter().find(|t| t.0 == -61).map_or(0, |t| t.1); match vm.d(a) { Data::Ints(v) => v.clone(), _ => vec![] } }

/// One axis of one child. Positions are relative to the layout.
#[derive(Clone, Default, Debug)]
struct Side { /** Tied to (child or parent, its end). */ a: Option<(usize, bool)>, b: Option<(usize, bool)>, ma: i32, mb: i32, bias: f32, weight: f32, /** The size that was asked for: fixed, 0 for between the ties, -2 for its content. */ dim: i32, min: i32, max: i32, pct: f32, wrap_max: bool, chain: i32, pos: i32, len: i32, done: bool }
const PARENT: usize = usize::MAX;

struct Kid { r: Ref, x: Side, y: Side, base: Option<usize>, ratio: Option<(f32, u8)>, gone: bool, guide: Option<(bool, i32, i32, f32)>, barrier: Option<(i32, Vec<usize>)> }

fn read(vm: &mut Vm, r: Ref) -> Vec<Kid> {
    let kids: Vec<Ref> = vw(vm, r).kids.clone();
    // A Group hides or shows the views it names.
    for g in &kids { if widget::base_is(vm, *g, "Group") { let vis = vw(vm, *g).vis; for id in refs_of(vm, *g) { if let Some(k) = kids.iter().find(|k| view(vm, **k).is_some_and(|v| v.id == id)) { vw(vm, *k).vis = vis } } } }
    let ids: Vec<i32> = kids.iter().map(|k| vw(vm, *k).id).collect();
    let at = |id: i32| -> Option<usize> { if id == 0 { Some(PARENT) } else if id == -1 { None } else { ids.iter().position(|x| *x == id) } };
    let me = vw(vm, r).id;
    let at = |id: i32| if id == me && id > 0 { Some(PARENT) } else { at(id) };
    kids.iter().map(|k| {
        let q = lp(vm, *k);
        let gone = vw(vm, *k).vis == 8;
        let p = vw(vm, *k).lp;
        let has = vm.slot(p, "leftToLeft") != usize::MAX;
        let id = |n: &str| if has && !n.is_empty() { at(geti(vm, p, n)) } else { None };
        let f = |n: &str, d: f32| if has { f32::from_bits(vm.get(p, n) as u32) } else { d };
        let n = |n: &str| if has { geti(vm, p, n) } else { 0 };
        let tie = |a: &str, b: &str, c: &str, d: &str| id(a).or(id(c)).map(|i| (i, false)).or(id(b).or(id(d)).map(|i| (i, true)));
        let side = |a, b, ma, mb, bias, weight, dim, min, max, pct, cap, chain| Side { a, b, ma, mb, bias, weight, dim, min, max, pct, wrap_max: cap, chain, ..Default::default() };
        let mut x = side(tie("startToStart", "startToEnd", "leftToLeft", "leftToRight"), tie("endToStart", "endToEnd", "rightToLeft", "rightToRight"), q.m.0, q.m.2, f("horizontalBias", 0.5), f("horizontalWeight", -1.0), q.w, n("matchConstraintMinWidth"), n("matchConstraintMaxWidth"), f("matchConstraintPercentWidth", 1.0), n("constrainedWidth") != 0, n("horizontalChainStyle"));
        let mut y = side(tie("topToTop", "topToBottom", "", ""), tie("bottomToTop", "bottomToBottom", "", ""), q.m.1, q.m.3, f("verticalBias", 0.5), f("verticalWeight", -1.0), q.h, n("matchConstraintMinHeight"), n("matchConstraintMaxHeight"), f("matchConstraintPercentHeight", 1.0), n("constrainedHeight") != 0, n("verticalChainStyle"));
        // match_parent is a pair of ties.
        for s in [&mut x, &mut y] { if s.dim == -1 { s.a = Some((PARENT, false)); s.b = Some((PARENT, true)); s.dim = 0 } }
        // Margins towards a view that is gone may have a value of their own.
        let hidden = |s: &Option<(usize, bool)>| s.is_some_and(|(i, _)| i != PARENT && vm_gone(vm, kids[i]));
        for (s, m, g) in [(x.a, &mut x.ma, "goneLeftMargin"), (x.b, &mut x.mb, "goneRightMargin"), (y.a, &mut y.ma, "goneTopMargin"), (y.b, &mut y.mb, "goneBottomMargin")] { if hidden(&s) && n(g) > 0 { *m = n(g) } }
        if gone { for s in [&mut x, &mut y] { s.ma = 0; s.mb = 0; s.dim = -2 } }
        let ratio = if has { vm.opt(vm.get(p, "dimensionRatio") as Ref) } else { None }.and_then(|t| { let (side, t) = match t.split_once(',') { Some((s, t)) => (if s.trim().eq_ignore_ascii_case("w") { 1 } else { 2 }, t.to_string()), None => (0, t) }; let v = match t.split_once(':') { Some((a, b)) => a.trim().parse::<f32>().ok()? / b.trim().parse::<f32>().ok()?, None => t.trim().parse().ok()? }; (v > 0.0).then_some((v, side)) });
        let guide = widget::base_is(vm, *k, "Guideline").then(|| (n("orientation") == 1, n("guideBegin"), n("guideEnd"), f("guidePercent", -1.0)));
        (x, y, id("baselineToBaseline"), ratio, guide, gone)
    }).collect::<Vec<_>>().into_iter().enumerate().map(|(i, (x, y, base, ratio, guide, gone))| {
        let k = kids[i];
        let barrier = widget::base_is(vm, k, "Barrier").then(|| { let d = vw(vm, k).tags.iter().find(|t| t.0 == -60).map_or(0, |t| t.1 as i32); let r = refs_of(vm, k).iter().filter_map(|id| ids.iter().position(|x| x == id)).collect(); (d, r) });
        Kid { r: k, x, y, base: base.filter(|b| *b != PARENT), ratio, gone, guide, barrier }
    }).collect()
}
fn vm_gone(vm: &Vm, k: Ref) -> bool { view(vm, k).is_some_and(|v| v.vis == 8) }

/// Place all children along one axis. `wrap` means the size of the parent is not known yet.
fn solve(vm: &mut Vm, ks: &mut [Kid], down: bool, size: i32, wrap: bool, pad: (i32, i32), other: i32) -> Result<(), Stop> {
    macro_rules! s { ($i:expr) => { if down { &mut ks[$i].y } else { &mut ks[$i].x } } }
    let n = ks.len();
    for i in 0..n { let s = s!(i); s.done = false }
    // Chains: neighbours tied to each other.
    let sides: Vec<Side> = ks.iter().map(|k| if down { k.y.clone() } else { k.x.clone() }).collect();
    let next = |i: usize| sides[i].b.filter(|b| b.0 != PARENT && !b.1 && sides[b.0].a == Some((i, true))).map(|b| b.0);
    let prev = |i: usize| sides[i].a.filter(|a| a.0 != PARENT && a.1 && sides[a.0].b == Some((i, false))).map(|a| a.0);
    let mut chain_of = vec![usize::MAX; n];
    let mut chains: Vec<Vec<usize>> = vec![];
    for i in 0..n { if prev(i).is_none() && next(i).is_some() { let mut c = vec![i]; while let Some(j) = next(*c.last().unwrap()) { if c.contains(&j) { break } c.push(j) } for j in &c { chain_of[*j] = chains.len() } chains.push(c) } }
    let mut chain_done = vec![false; chains.len()];

    for _ in 0..n + 2 {
        let mut moved = false;
        for i in 0..n {
            if s!(i).done { continue }
            let edge = |ks: &[Kid], t: Option<(usize, bool)>| -> Option<Option<i32>> {
                match t { None => Some(None), Some((PARENT, e)) => Some(Some(if e { size - pad.1 } else { pad.0 })), Some((j, e)) => { let o = if down { &ks[j].y } else { &ks[j].x }; if o.done { Some(Some(o.pos + if e { o.len } else { 0 })) } else { None } } }
            };
            if let Some((upright, a, b, pct)) = ks[i].guide {
                let v = if upright == down { 0 } else if pct >= 0.0 { (pct * if wrap { 0 } else { size } as f32) as i32 } else if a >= 0 { a } else { size - b.max(0) };
                let s = s!(i);
                (s.pos, s.len, s.done) = (v, 0, true);
                moved = true;
                continue;
            }
            if let Some((d, refs)) = ks[i].barrier.clone() {
                let mine = if down { d == 2 || d == 3 } else { matches!(d, 0 | 1 | 5 | 6) };
                let end = matches!(d, 1 | 3 | 6);
                if mine && !refs.iter().all(|j| if down { ks[*j].y.done } else { ks[*j].x.done }) { continue }
                let v = refs.iter().filter(|j| !ks[**j].gone).map(|j| { let o = if down { &ks[*j].y } else { &ks[*j].x }; o.pos + if end { o.len } else { 0 } }).fold(None, |m: Option<i32>, v| Some(m.map_or(v, |m| if end { m.max(v) } else { m.min(v) }))).unwrap_or(0);
                let s = s!(i);
                (s.pos, s.len, s.done) = (if mine { v } else { 0 }, 0, true);
                moved = true;
                continue;
            }
            if down { if let Some(j) = ks[i].base { if !ks[j].y.done { continue } let h = content(vm, ks, i, down, 0, other)?; let (bi, bj) = (baseline(vm, ks[i].r), baseline(vm, ks[j].r)); let y = ks[j].y.pos + bj - bi; let s = s!(i); (s.pos, s.len, s.done) = (y, h, true); moved = true; continue } }
            if chain_of[i] != usize::MAX {
                let c = chain_of[i];
                if chain_done[c] { continue }
                let l = &chains[c];
                let (first, last) = (l[0], *l.last().unwrap());
                let (Some(a), Some(b)) = (edge(ks, sides[first].a), edge(ks, sides[last].b)) else { continue };
                let (a, b) = (a.unwrap_or(pad.0), b.unwrap_or(size - pad.1));
                let (mut fixed, mut weight, mut open) = (0, 0.0, 0);
                for j in l { let q = &sides[*j]; fixed += q.ma + q.mb; if q.dim == 0 && !ks[*j].gone && ks[*j].ratio.is_none() && !wrap { open += 1; weight += if q.weight >= 0.0 { q.weight } else { 1.0 } } else { let len = if ks[*j].gone { 0 } else { content(vm, ks, *j, down, (b - a).max(0), other)? }; s!(*j).len = len; fixed += len } }
                let left = (b - a - fixed).max(0);
                if open > 0 { for j in l { let q = &sides[*j]; if q.dim == 0 && !ks[*j].gone && ks[*j].ratio.is_none() { let w = if q.weight >= 0.0 { q.weight } else { 1.0 }; s!(*j).len = if weight > 0.0 { (left as f32 * w / weight) as i32 } else { 0 } } } }
                let shown = l.iter().filter(|j| !ks[**j].gone).count() as i32;
                let free = if open > 0 || wrap { 0 } else { b - a - fixed };
                let (mut at, gap) = match sides[first].chain { _ if wrap => (a, 0), 1 => (a, if shown > 1 { free / (shown - 1) } else { 0 }), 2 => (a + (free as f32 * sides[first].bias) as i32, 0), _ => (a + free / (shown + 1), free / (shown + 1)) };
                for j in l { at += sides[*j].ma; let g = ks[*j].gone; let s = s!(*j); s.pos = at; s.done = true; at += s.len + sides[*j].mb + if g { 0 } else { gap } }
                chain_done[c] = true;
                moved = true;
                continue;
            }
            let (Some(a), Some(b)) = (edge(ks, sides[i].a), edge(ks, sides[i].b)) else { continue };
            let q = &sides[i];
            let room = match (a, b) { (Some(a), Some(b)) => b - a - q.ma - q.mb, (Some(a), None) => size - pad.1 - a - q.ma, (None, Some(b)) => b - pad.0 - q.mb, _ => size - pad.0 - pad.1 - q.ma - q.mb };
            let len = if ks[i].gone { 0 } else if q.dim == 0 && a.is_some() && b.is_some() && !wrap && (ks[i].ratio.is_none() || !by_ratio(&ks[i], down)) { let mut l = (if q.pct != 1.0 && q.pct > 0.0 { (size as f32 * q.pct) as i32 } else { room }).max(q.min); if q.max > 0 { l = l.min(q.max) } l.max(0) } else { content(vm, ks, i, down, room, other)? };
            let pos = match (a, b) { (Some(a), Some(b)) => if wrap && sides[i].a.is_some_and(|x| x.0 == PARENT) { a + q.ma } else { a + q.ma + ((b - a - q.ma - q.mb - len) as f32 * q.bias).round() as i32 }, (Some(a), None) => a + q.ma, (None, Some(b)) => b - q.mb - len, _ => pad.0 + q.ma };
            let s = s!(i);
            (s.pos, s.len, s.done) = (pos, len, true);
            moved = true;
        }
        if !moved { break }
    }
    // Ties that go round in a circle: leave those at the start.
    for i in 0..n { if !s!(i).done { let l = content(vm, ks, i, down, size, other)?; let s = s!(i); (s.pos, s.len, s.done) = (pad.0 + s.ma, l, true) } }
    Ok(())
}
/// Whether this axis gets its size from the other one.
fn by_ratio(k: &Kid, down: bool) -> bool { match k.ratio { Some((_, 1)) => !down, Some((_, 2)) => down, Some(_) => if down { k.y.dim == 0 } else { k.x.dim == 0 && k.y.dim != 0 }, None => false } }
/// How long a child wants to be.
fn content(vm: &mut Vm, ks: &[Kid], i: usize, down: bool, room: i32, other: i32) -> Result<i32, Stop> {
    let k = &ks[i];
    if k.gone { return Ok(0) }
    let s = if down { &k.y } else { &k.x };
    if s.dim > 0 { return Ok(s.dim) }
    if let (Some((v, _)), true) = (k.ratio, by_ratio(k, down)) { return Ok(if down { (k.x.len as f32 / v) as i32 } else { (if k.y.dim > 0 { k.y.dim } else { k.y.len } as f32 * v) as i32 }) }
    let cap = if (s.wrap_max || (!down && s.a.is_some() && s.b.is_some() && s.dim == -2 && room > 0)) && room > 0 { room } else { other.max(room).max(0) };
    let (a, b) = if down { (spec(EXACT, k.x.len), if other >= 1 << 20 { spec(0, 0) } else { spec(MOST, cap) }) } else { (if other >= 1 << 20 { spec(0, 0) } else { spec(MOST, cap) }, if k.y.dim > 0 { spec(EXACT, k.y.dim) } else { spec(0, 0) }) };
    super::view::measure(vm, k.r, a, b)?;
    let v = vw(vm, k.r);
    let mut l = if down { v.mh } else { v.mw };
    l = l.max(s.min);
    if s.max > 0 { l = l.min(s.max) }
    Ok(l)
}

pub fn measure(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Result<(), Stop> { place(vm, r, ws, hs) }
fn place(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Result<(), Stop> {
    use super::view::measure;
    let pad = vw(vm, r).pad;
    let (mw, mh) = (vw(vm, r).min_w, vw(vm, r).min_h);
    let mut ks = read(vm, r);
    let far = 1 << 20;
    let lim = |s: i32| if mode(s) == 0 { far } else { size_of(s) };
    let mut w = lim(ws);
    if mode(ws) != EXACT { solve(vm, &mut ks, false, w, true, (pad.0, pad.2), w)?; w = resolve(ks.iter().filter(|k| !k.gone).map(|k| if k.x.a.is_none() && k.x.b.is_some() { k.x.len + k.x.ma + k.x.mb + pad.0 } else { k.x.pos + k.x.len + k.x.mb }).filter(|v| *v < far / 2).max().unwrap_or(0).max(mw - pad.2) + pad.2, ws) }
    // Heights that decide widths, by a ratio.
    if ks.iter().any(|k| k.ratio.is_some() && by_ratio(k, false)) { for k in ks.iter_mut() { k.x.len = 0 } let h = lim(hs); solve(vm, &mut ks, true, h, mode(hs) != EXACT, (pad.1, pad.3), h)? }
    solve(vm, &mut ks, false, w, false, (pad.0, pad.2), lim(ws))?;
    let mut h = lim(hs);
    if mode(hs) != EXACT { solve(vm, &mut ks, true, h, true, (pad.1, pad.3), h)?; h = resolve(ks.iter().filter(|k| !k.gone).map(|k| if k.y.a.is_none() && k.y.b.is_some() { k.y.len + k.y.ma + k.y.mb + pad.1 } else { k.y.pos + k.y.len + k.y.mb }).filter(|v| *v < far / 2).max().unwrap_or(0).max(mh - pad.3) + pad.3, hs) }
    solve(vm, &mut ks, true, h, false, (pad.1, pad.3), lim(hs))?;
    for k in &ks {
        if !k.gone { let v = vw(vm, k.r); if v.mw != k.x.len || v.mh != k.y.len || true { measure(vm, k.r, spec(EXACT, k.x.len), spec(EXACT, k.y.len))? } }
        let v = vw(vm, k.r);
        (v.l, v.t, v.r, v.b) = (k.x.pos, k.y.pos, k.x.pos + k.x.len, k.y.pos + k.y.len);
    }
    let v = vw(vm, r);
    (v.mw, v.mh) = (w, h);
    Ok(())
}
