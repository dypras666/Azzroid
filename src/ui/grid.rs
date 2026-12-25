//! GridLayout and TableLayout.
use super::view::*;
use super::*;

type Done = Result<(), Stop>;
struct Cell { k: Ref, row: usize, col: usize, rs: usize, cs: usize, rw: f32, cw: f32, g: i32 }

fn size_all(vm: &mut Vm, r: Ref, cells: &[Cell], cols: usize, rows: usize, stretch: &[bool], shrink: &[bool], ws: i32, hs: i32, fill: bool) -> Done {
    let pad = vw(vm, r).pad;
    let (pw, ph) = (pad.0 + pad.2, pad.1 + pad.3);
    let room = size_of(ws) - pw;
    let mut w = vec![0i32; cols];
    let m = |vm: &Vm, c: &Cell| lp(vm, c.k);
    for c in cells { let p = m(vm, c); let a = if p.w > 0 { spec(EXACT, p.w) } else if mode(ws) == 0 { spec(0, 0) } else { spec(MOST, room) }; measure(vm, c.k, a, child_spec(hs, ph, if p.h == -1 { -2 } else { p.h }))? }
    // Cells of one column first, then those that span several.
    for span in 1..=cols { for c in cells.iter().filter(|c| c.cs == span) { let p = m(vm, c); let want = if p.w == 0 && c.cw > 0.0 { 0 } else { vw(vm, c.k).mw + p.m.0 + p.m.2 }; let have: i32 = w[c.col..c.col + c.cs].iter().sum(); if want > have { let each = (want - have) / c.cs as i32; for x in &mut w[c.col..c.col + c.cs] { *x += each } w[c.col + c.cs - 1] += want - have - each * c.cs as i32 } } }
    let mut weight: Vec<f32> = (0..cols).map(|i| if stretch.get(i) == Some(&true) { 1.0 } else { 0.0 }).collect();
    for c in cells.iter().filter(|c| c.cs == 1) { weight[c.col] = weight[c.col].max(c.cw) }
    let total: i32 = w.iter().sum();
    let sum: f32 = weight.iter().sum();
    let extra = room - total;
    if mode(ws) != 0 && (mode(ws) == EXACT || total > room) { if extra > 0 && sum > 0.0 { let mut left = extra; for i in 0..cols { let a = (extra as f32 * weight[i] / sum) as i32; w[i] += a; left -= a } if let Some(i) = (0..cols).rev().find(|i| weight[*i] > 0.0) { w[i] += left } } else if extra < 0 { let s: Vec<usize> = (0..cols).filter(|i| shrink.get(*i) == Some(&true) || weight[*i] > 0.0).collect(); let sw: i32 = s.iter().map(|i| w[*i]).sum(); for i in &s { w[*i] += (extra as i64 * w[*i] as i64 / sw.max(1) as i64) as i32; w[*i] = w[*i].max(0) } } }
    let mut h = vec![0i32; rows];
    for span in 1..=rows { for c in cells.iter().filter(|c| c.rs == span) { let p = m(vm, c); let cw: i32 = w[c.col..c.col + c.cs].iter().sum::<i32>() - p.m.0 - p.m.2; let g = c.g & 7; let a = if p.w == -1 || fill || g == 7 || c.cw > 0.0 { spec(EXACT, cw.max(0)) } else if p.w > 0 { spec(EXACT, p.w) } else { spec(MOST, cw.max(0)) }; measure(vm, c.k, a, child_spec(hs, ph + p.m.1 + p.m.3, if p.h == -1 || p.h == 0 && c.rw > 0.0 { -2 } else { p.h }))?; let want = if p.h == 0 && c.rw > 0.0 { 0 } else { vw(vm, c.k).mh + p.m.1 + p.m.3 }; let have: i32 = h[c.row..c.row + c.rs].iter().sum(); if want > have { h[c.row + c.rs - 1] += want - have } } }
    let mut rw = vec![0f32; rows];
    for c in cells.iter().filter(|c| c.rs == 1) { rw[c.row] = rw[c.row].max(c.rw) }
    let (th, rsum): (i32, f32) = (h.iter().sum(), rw.iter().sum());
    if mode(hs) == EXACT && rsum > 0.0 { let e = size_of(hs) - ph - th; if e > 0 { for i in 0..rows { h[i] += (e as f32 * rw[i] / rsum) as i32 } } }
    let at = |v: &[i32], i: usize| v[..i].iter().sum::<i32>();
    for c in cells {
        let p = m(vm, c);
        let (cw, ch): (i32, i32) = (w[c.col..c.col + c.cs].iter().sum(), h[c.row..c.row + c.rs].iter().sum());
        let b = (pad.0 + at(&w, c.col) + p.m.0, pad.1 + at(&h, c.row) + p.m.1, pad.0 + at(&w, c.col) + cw - p.m.2, pad.1 + at(&h, c.row) + ch - p.m.3);
        let g = if c.g <= 0 { 0x33 } else { c.g };
        let (fw, fh) = (p.w == -1 || fill || g & 7 == 7 || (p.w == 0 && c.cw > 0.0), p.h == -1 || g & 0x70 == 0x70 || (p.h == 0 && c.rw > 0.0));
        let (mw, mh) = (vw(vm, c.k).mw, vw(vm, c.k).mh);
        if (fw && mw != b.2 - b.0) || (fh && mh != b.3 - b.1) { measure(vm, c.k, spec(EXACT, if fw { b.2 - b.0 } else { mw }), spec(EXACT, if fh { b.3 - b.1 } else { mh }))? }
        let (mw, mh) = (vw(vm, c.k).mw, vw(vm, c.k).mh);
        let q = gravity_box(g, b, mw, mh);
        let v = vw(vm, c.k);
        (v.l, v.t, v.r, v.b) = q;
    }
    let (tw, th): (i32, i32) = (w.iter().sum(), h.iter().sum());
    let v = vw(vm, r);
    (v.mw, v.mh) = (resolve((tw + pw).max(v.min_w), ws), resolve((th + ph).max(v.min_h), hs));
    Ok(())
}
pub fn measure_grid(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Done {
    let (cols, rows, down) = match vw(vm, r).kind { Kind::Grid { cols, rows, down } => (cols, rows, down), _ => return Ok(()) };
    let mut cells: Vec<Cell> = vec![];
    let mut used = std::collections::HashSet::new();
    let (mut a, mut b) = (0usize, 0usize);
    let wrap = (if down { rows } else { cols }).max(0) as usize;
    let wrap = if wrap == 0 { usize::MAX } else { wrap };
    for k in vw(vm, r).kids.clone() {
        if vw(vm, k).vis == 8 { continue }
        let p = vw(vm, k).lp;
        let part = |vm: &Vm, n: &str| { let s = vm.get(p, n) as Ref; if s == 0 { (i32::MIN, 1, 0.0) } else { (geti(vm, s, "start"), geti(vm, s, "span").max(1), f32::from_bits(vm.get(s, "weight") as u32)) } };
        let ((rs, rn, rw), (cs, cn, cw)) = (part(vm, "rowSpec"), part(vm, "columnSpec"));
        let g = lp(vm, k).g;
        let (minor, major) = if down { (rn as usize, cn as usize) } else { (cn as usize, rn as usize) };
        let fixed = if down { (rs, cs) } else { (cs, rs) };
        if fixed.1 >= 0 { a = fixed.1 as usize; if fixed.0 < 0 { b = 0 } }
        if fixed.0 >= 0 { if fixed.1 < 0 && (fixed.0 as usize) < b { a += 1 } b = fixed.0 as usize }
        // The next place where it fits.
        while fixed.0 < 0 && (b + minor > wrap && b > 0 || (0..minor).any(|i| (0..major).any(|j| used.contains(&(a + j, b + i))))) { b += 1; if b >= wrap { b = 0; a += 1 } }
        for i in 0..minor { for j in 0..major { used.insert((a + j, b + i)); } }
        let (row, col) = if down { (b, a) } else { (a, b) };
        cells.push(Cell { k, row, col, rs: rn as usize, cs: cn as usize, rw, cw, g });
        b += minor;
        if b >= wrap { b = 0; a += 1 }
    }
    let nc = cells.iter().map(|c| c.col + c.cs).max().unwrap_or(0).max(cols.max(0) as usize);
    let nr = cells.iter().map(|c| c.row + c.rs).max().unwrap_or(0).max(rows.max(0) as usize);
    if nc > 1000 || nr > 10000 { return Ok(()) }
    size_all(vm, r, &cells, nc, nr, &[], &[], ws, hs, false)
}
pub fn measure_table(vm: &mut Vm, r: Ref, ws: i32, hs: i32) -> Done {
    let (stretch, shrink, all) = match &vw(vm, r).kind { Kind::Table { stretch, shrink, all } => (stretch.clone(), shrink.clone(), *all), _ => return Ok(()) };
    let pad = vw(vm, r).pad;
    let rows: Vec<Ref> = vw(vm, r).kids.clone().into_iter().filter(|k| vw(vm, *k).vis != 8).collect();
    let mut widths: Vec<i32> = vec![];
    let is_row = |vm: &Vm, k: Ref| super::widget::base_is(vm, k, "TableRow");
    let span = |vm: &Vm, k: Ref| { let p = view(vm, k).map_or(0, |v| v.lp); (geti(vm, p, "span").max(1) as usize, geti(vm, p, "column")) };
    // How wide every column wants to be.
    for row in &rows {
        if !is_row(vm, *row) { continue }
        let mut c = 0;
        for k in vw(vm, *row).kids.clone() {
            if vw(vm, k).vis == 8 { continue }
            let (n, at) = span(vm, k);
            if at > 0 { c = at as usize - 1 }
            let p = lp(vm, k);
            measure(vm, k, if p.w > 0 { spec(EXACT, p.w) } else { spec(0, 0) }, spec(0, 0))?;
            let want = vw(vm, k).mw + p.m.0 + p.m.2;
            if widths.len() < c + n { widths.resize(c + n, 0) }
            if n == 1 { widths[c] = widths[c].max(want) }
            c += n;
        }
    }
    let room = size_of(ws) - pad.0 - pad.2;
    let total: i32 = widths.iter().sum();
    let on = |v: &[i32], a: bool, i: usize| a || v.contains(&(i as i32));
    if mode(ws) != 0 && total > room { let s: Vec<usize> = (0..widths.len()).filter(|i| on(&shrink, all.1, *i)).collect(); let sw: i32 = s.iter().map(|i| widths[*i]).sum(); for i in s { widths[i] -= ((total - room) as i64 * widths[i] as i64 / sw.max(1) as i64) as i32; widths[i] = widths[i].max(0) } }
    if mode(ws) == EXACT && total < room { let s: Vec<usize> = (0..widths.len()).filter(|i| on(&stretch, all.0, *i)).collect(); let n = s.len() as i32; for (j, i) in s.iter().enumerate() { widths[*i] += (room - total) / n + if j as i32 == n - 1 { (room - total) % n } else { 0 } } }
    // The rows then measure as ordinary rows whose children have these widths.
    let (mut w, mut h, mut weight) = (widths.iter().sum::<i32>(), 0, 0.0);
    for row in &rows {
        let p = lp(vm, *row);
        weight += p.weight;
        if is_row(vm, *row) {
            let mut c = 0;
            for k in vw(vm, *row).kids.clone() { if vw(vm, k).vis == 8 { continue } let (n, at) = span(vm, k); let mut skip = 0; if at > 0 { let to = at as usize - 1; if to > c { skip = widths[c..to.min(widths.len())].iter().sum::<i32>() } c = to } let q = vw(vm, k).lp; let cw: i32 = widths[c.min(widths.len())..(c + n).min(widths.len())].iter().sum(); let m = lp(vm, k).m; if skip > 0 && m.0 == 0 { vm.set(q, "leftMargin", skip as u64) } if q != 0 { vm.set(q, "width", (cw - if skip > 0 { 0 } else { m.0 } - m.2).max(0) as u64) } c += n }
        }
        measure(vm, *row, if is_row(vm, *row) { spec(EXACT, if mode(ws) == EXACT { room } else { widths.iter().sum() }) } else { child_spec(ws, pad.0 + pad.2 + p.m.0 + p.m.2, p.w) }, child_spec(hs, 0, if p.h == 0 { -2 } else { p.h }))?;
        let v = vw(vm, *row);
        w = w.max(v.mw + p.m.0 + p.m.2);
        h += v.mh + p.m.1 + p.m.3;
    }
    let extra = if mode(hs) == EXACT { size_of(hs) - pad.1 - pad.3 - h } else { 0 };
    let mut y = pad.1;
    for row in &rows {
        let p = lp(vm, *row);
        if extra > 0 && p.weight > 0.0 { let nh = vw(vm, *row).mh + (extra as f32 * p.weight / weight) as i32; let mw = vw(vm, *row).mw; measure(vm, *row, spec(EXACT, mw), spec(EXACT, nh))? }
        y += p.m.1;
        let v = vw(vm, *row);
        (v.l, v.t, v.r, v.b) = (pad.0 + p.m.0, y, pad.0 + p.m.0 + v.mw, y + v.mh);
        y += v.mh + p.m.3;
    }
    let v = vw(vm, r);
    (v.mw, v.mh) = (resolve(w + pad.0 + pad.2, ws), resolve(y + pad.3, hs));
    Ok(())
}
