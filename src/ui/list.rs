//! ListView, GridView, RecyclerView, ViewPager, Spinner, and their adapters.
use super::drawable as dr;
use super::paint::*;
use super::view::*;
use super::widget::*;
use super::*;

type Done = Result<(), Stop>;
const GET_VIEW: &str = "getView(ILandroid/view/View;Landroid/view/ViewGroup;)Landroid/view/View;";
const HOLDER: &str = "androidx/recyclerview/widget/RecyclerView$ViewHolder";

pub fn adapter(vm: &mut Vm, v: Ref) -> Ref { match &vw(vm, v).kind { Kind::List(l) => l.adapter, Kind::Spinner { adapter, .. } | Kind::Pager { adapter, .. } => *adapter, _ => 0 } }
fn count(vm: &mut Vm, a: Ref) -> Result<i32, Stop> { if a == 0 { return Ok(0) } let s = if vm.is(a, "androidx/recyclerview/widget/RecyclerView$Adapter") { "getItemCount()I" } else { "getCount()I" }; Ok(vm.call(a, s, &[])? as i32) }
pub fn page_count(vm: &mut Vm, v: Ref) -> Result<i32, Stop> { let a = adapter(vm, v); count(vm, a) }

/// The app says its data has changed.
pub fn changed(vm: &mut Vm, v: Ref) {
    match &mut vw(vm, v).kind { Kind::List(l) => l.fresh = true, Kind::Pager { .. } => { let _ = reset_pages(vm, v); } _ => {} }
    relayout(vm)
}
fn notify(vm: &mut Vm, a: Ref) -> R {
    let h = r(vm.get(a, "hosts"));
    for v in if h != 0 { vm.items(h)? } else { vec![] } { changed(vm, v); let bars: Vec<Ref> = vw(vm, v).on.iter().filter(|x| x.0 == "tabs").map(|x| x.1).collect(); let _ = bars; }
    let obs = r(vm.get(a, "obs"));
    for x in if obs != 0 { vm.items(obs)? } else { vec![] } { vm.call(x, "onChanged()V", &[])?; }
    NOTHING
}
fn push(vm: &mut Vm, a: Ref, f: &str, x: Ref) { let mut l = r(vm.get(a, f)); if l == 0 { l = vm.list_of(vec![]); vm.set(a, f, l as u64) } util::list(vm, l as u64).push(x) }
fn unpush(vm: &mut Vm, a: Ref, f: &str, x: Ref) { let l = r(vm.get(a, f)); if l != 0 { util::list(vm, l as u64).retain(|y| *y != x) } }

pub fn set_adapter(vm: &mut Vm, v: Ref, a: Ref) -> Done {
    let old = adapter(vm, v);
    if old != 0 { if vm.slot(old, "hosts") != usize::MAX { unpush(vm, old, "hosts", v) } }
    if a != 0 {
        if vm.slot(a, "hosts") != usize::MAX { push(vm, a, "hosts", v) } else { let o_ = vm.new("azz/Observer", Data::None); vm.set(o_, "view", v as u64); vm.call(a, "registerDataSetObserver(Landroid/database/DataSetObserver;)V", &[o_ as u64])?; }
    }
    let shown: Vec<Ref> = match &mut vw(vm, v).kind { Kind::List(l) => { l.adapter = a; l.fresh = true; l.first = 0; l.off = 0; l.pool.clear(); l.sel = -1; l.checked.clear(); std::mem::take(&mut l.shown).into_iter().map(|x| x.1).collect() } _ => vec![] };
    for k in shown { remove_view(vm, k)? }
    match &mut vw(vm, v).kind { Kind::Spinner { adapter, sel, .. } => { *adapter = a; *sel = 0; let k = vw(vm, v).kids.clone(); for k in k { remove_view(vm, k)? } tell_selected(vm, v) } Kind::Pager { adapter, page, .. } => { *adapter = a; *page = 0; reset_pages(vm, v)? } _ => {} }
    if a != 0 && vm.is(a, "androidx/recyclerview/widget/RecyclerView$Adapter") && vm.overrides(a, "onAttachedToRecyclerView(Landroidx/recyclerview/widget/RecyclerView;)V").is_some() { vm.call(a, "onAttachedToRecyclerView(Landroidx/recyclerview/widget/RecyclerView;)V", &[v as u64])?; }
    relayout(vm);
    Ok(())
}
pub fn set_manager(vm: &mut Vm, v: Ref, m: Ref) {
    let (spans, across, rev) = (vm.get(m, "spans").max(1) as i32, vm.get(m, "across") != 0, vm.get(m, "reverse") != 0);
    let look = r(vm.get(m, "lookup"));
    vm.set(m, "view", v as u64);
    if let Some(l) = list(vm, v) { l.manager = m; l.spans = spans; l.across = across; l.reverse = rev; l.span_lookup = look; l.fresh = true }
    relayout(vm)
}
/// An adapter for a fixed list of texts, as android:entries makes.
pub fn simple_adapter(vm: &mut Vm, v: Ref, items: Vec<Ref>) -> Done {
    let a = vm.new("android/widget/ArrayAdapter", Data::None);
    let ctx = vw(vm, v).ctx;
    let l = vm.list_of(items);
    let sp = matches!(vw(vm, v).kind, Kind::Spinner { .. });
    for (n, x) in [("ctx", ctx as u64), ("items", l as u64), ("layout", if sp { 0x01090008 } else { 0x01090003 }), ("drop", 0x01090009)] { vm.set(a, n, x) }
    set_adapter(vm, v, a)
}

// ---- lists -----------------------------------------------------------------------------------

fn item_type(vm: &mut Vm, a: Ref, p: i32) -> Result<i32, Stop> { Ok(vm.call(a, "getItemViewType(I)I", &[p as u64])? as i32) }
/// The view for a position: the same one as before, a used one with new content, or a new one.
fn obtain(vm: &mut Vm, v: Ref, old: &mut Vec<(i32, Ref, Ref)>, p: i32, fresh: bool) -> Result<(i32, Ref, Ref), Stop> {
    let l = match list(vm, v) { Some(l) => l, None => return Ok((p, 0, 0)) };
    let (heads, n, a, rec) = (l.heads.clone(), l.count, l.adapter, l.recycler);
    let q = p - heads.len() as i32;
    let fixed = if q < 0 { Some(heads[p as usize]) } else if q >= n { list(vm, v).and_then(|l| l.feet.get((q - n) as usize).copied()) } else { None };
    let same = old.iter().position(|x| x.0 == p);
    if let Some(k) = fixed { if let Some(i) = same { return Ok(old.remove(i)) } if vw(vm, k).parent != 0 { remove_view(vm, k)? } add_view(vm, v, k, -1, 0)?; return Ok((p, k, 0)) }
    if let (Some(i), false) = (same, fresh) { return Ok(old.remove(i)) }
    let ty = item_type(vm, a, q)?;
    let mut used = None;
    if let Some(i) = same { if type_of(vm, old[i].1) == ty { used = Some(old.remove(i)) } }
    if used.is_none() { if let Some(l) = list(vm, v) { if let Some(i) = l.pool.iter().position(|x| x.0 == ty) { used = Some(l.pool.swap_remove(i)) } } }
    if rec {
        let h = match used { Some(u) => u.2, None => { let h = r(vm.call(a, &format!("onCreateViewHolder(Landroid/view/ViewGroup;I)L{HOLDER};"), &[v as u64, ty as u32 as u64])?); if h == 0 { return Err(vm.npe("onCreateViewHolder returned null")) } h } };
        vm.set(h, "pos", q as u64);
        vm.set(h, "type", ty as u32 as u64);
        vm.set(h, "list", v as u64);
        let k = r(vm.get(h, "itemView"));
        if vw(vm, k).parent != v { if vw(vm, k).parent != 0 { remove_view(vm, k)? } add_view(vm, v, k, -1, 0)? }
        set_type(vm, k, ty, h);
        vm.call(a, &format!("onBindViewHolder(L{HOLDER};ILjava/util/List;)V"), &[h as u64, q as u64, 0])?;
        return Ok((p, k, h));
    }
    let conv = used.map_or(0, |u| u.1);
    let k = r(vm.call(a, GET_VIEW, &[q as u64, conv as u64, v as u64])?);
    if k == 0 { return Err(vm.npe("getView returned null")) }
    if conv != 0 && k != conv { remove_view(vm, conv)? }
    if vw(vm, k).parent != v { if vw(vm, k).parent != 0 { remove_view(vm, k)? } add_view(vm, v, k, -1, 0)? }
    set_type(vm, k, ty, 0);
    let (choice, sel) = list(vm, v).map_or((0, false), |l| (l.choice, l.checked.contains(&q)));
    if choice > 0 { let w = vw(vm, k); w.checked = sel; w.activated = sel }
    Ok((p, k, 0))
}
fn set_type(vm: &mut Vm, k: Ref, ty: i32, h: Ref) { let w = vw(vm, k); w.tags.retain(|t| t.0 != -71); w.tags.push((-71, h)); TYPES.with(|t| { t.borrow_mut().insert(k, ty); }) }
thread_local!(static TYPES: std::cell::RefCell<HashMap<Ref, i32>> = Default::default());
fn type_of(_: &Vm, k: Ref) -> i32 { TYPES.with(|t| t.borrow().get(&k).copied().unwrap_or(0)) }

fn columns(l: &List, w: i32) -> i32 { if l.recycler { l.spans.max(1) } else if l.columns == -1 { let c = if l.col_w > 0 { l.col_w } else { w.max(1) / 2 }; ((w + l.gap.0) / (c + l.gap.0).max(1)).max(1) } else { l.columns.max(1) } }
/// The positions that share a row, starting at `p`, with how many columns each takes.
fn row(vm: &mut Vm, look: Ref, cols: i32, p: i32, n: i32) -> Result<Vec<(i32, i32)>, Stop> {
    let (mut o_, mut used) = (vec![], 0);
    let mut i = p;
    while i < n { let s = if look != 0 { (vm.call(look, "getSpanSize(I)I", &[i as u64])? as i32).clamp(1, cols) } else { 1 }; if used + s > cols { break } o_.push((i, s)); used += s; i += 1; if used == cols { break } }
    Ok(o_)
}
fn row_start(vm: &mut Vm, look: Ref, cols: i32, p: i32, n: i32, heads: i32) -> Result<i32, Stop> { if look == 0 { return Ok(if heads > 0 && p < heads { p } else { (p - heads).max(0) / cols * cols + heads }) } let mut a = 0; loop { let k = row(vm, look, cols, a, n)?.len() as i32; if k == 0 || a + k > p { return Ok(a) } a += k } }

/// Put the rows that can be seen in place. Returns how long and how wide they are together.
fn run(vm: &mut Vm, v: Ref, w: i32, h: i32) -> Result<(i32, i32), Stop> {
    let (dirty_, lay) = (vm.ui.dirty, vm.ui.relayout);
    let a = adapter(vm, v);
    let c = count(vm, a)?;
    let pad = vw(vm, v).pad;
    let Some(l) = list(vm, v) else { return Ok((0, 0)) };
    let fresh = std::mem::replace(&mut l.fresh, false) || l.count != c;
    l.count = c;
    let (across, look, gap, rec, divider) = (l.across, l.span_lookup, l.gap, l.recycler, l.divider);
    let n = c + (l.heads.len() + l.feet.len()) as i32;
    let heads = l.heads.len() as i32;
    let cols = columns(l, if across { h } else { w } - pad.0 - pad.2);
    let mut old = std::mem::take(&mut l.shown);
    let (mut first, mut off) = (l.first.clamp(0, (n - 1).max(0)), l.off);
    let deco = l.deco.clone();
    first = row_start(vm, look, cols, first, n, heads)?;
    let (from, to, cross) = if across { (pad.0, w - pad.2, h - pad.1 - pad.3) } else { (pad.1, h - pad.3, w - pad.0 - pad.2) };
    let (gm, gc) = if across { (gap.0, gap.1) } else { (gap.1 + if rec { 0 } else { divider }, gap.0) };
    let cell = (cross - gc * (cols - 1)) / cols;
    let mut rows: Vec<(i32, i32, Vec<(i32, Ref, Ref)>)> = vec![];
    let mut wide = 0;
    // Make one row and measure it; it lies at 0 until its place is known.
    let build = |vm: &mut Vm, p: i32, old: &mut Vec<(i32, Ref, Ref)>, wide: &mut i32| -> Result<(i32, Vec<(i32, Ref, Ref)>), Stop> {
        let (mut out, mut len, mut col) = (vec![], 0, 0);
        for (q, span) in if q_fixed(p, heads, c) { vec![(p, cols)] } else { row(vm, look, cols, p, if heads > 0 { heads + c } else { n })? } {
            let it = obtain(vm, v, old, q, fresh)?;
            let k = it.1;
            let m = lp(vm, k);
            let cw = cell * span + gc * (span - 1);
            let mut ins = (0, 0, 0, 0);
            for d in &deco { if vm.overrides(*d, "getItemOffsets(Landroid/graphics/Rect;Landroid/view/View;Landroidx/recyclerview/widget/RecyclerView;Landroidx/recyclerview/widget/RecyclerView$State;)V").is_some() { let q = rect(vm, (0, 0, 0, 0)); let st = single(vm, "androidx/recyclerview/widget/RecyclerView$State"); vm.call(*d, "getItemOffsets(Landroid/graphics/Rect;Landroid/view/View;Landroidx/recyclerview/widget/RecyclerView;Landroidx/recyclerview/widget/RecyclerView$State;)V", &[q as u64, k as u64, v as u64, st as u64])?; let b = get_rect(vm, q); ins = (ins.0 + b.0, ins.1 + b.1, ins.2 + b.2, ins.3 + b.3) } else if base_is(vm, *d, "DividerItemDecoration") { if across { ins.2 += 1 } else { ins.3 += 1 } } }
            let (mx, my) = (m.m.0 + m.m.2 + ins.0 + ins.2, m.m.1 + m.m.3 + ins.1 + ins.3);
            let main = |dim: i32, room: i32| if dim >= 0 { spec(EXACT, dim) } else if dim == -1 && rec && room > 0 && room < 1 << 19 { spec(EXACT, room) } else { spec(0, room.max(0)) };
            let side = |dim: i32, room: i32| if dim > 0 { spec(EXACT, dim) } else if dim == -1 || !rec || dim == 0 { spec(EXACT, room.max(0)) } else { spec(MOST, room.max(0)) };
            let (ws, hs) = if across { (main(m.w, w - pad.0 - pad.2 - mx), if cross >= 1 << 19 && m.h < 0 { spec(0, 0) } else { side(m.h, cw - my) }) } else { (side(m.w, cw - mx), main(m.h, h - pad.1 - pad.3 - my)) };
            super::view::measure(vm, k, ws, hs)?;
            let x = vw(vm, k);
            let (kw, kh) = (x.mw, x.mh);
            let (al, ac) = if across { (kw + mx, kh + my) } else { (kh + my, kw + mx) };
            len = len.max(al);
            *wide = (*wide).max(col * (cell + gc) + ac);
            let o_ = col * (cell + gc);
            let (x0, y0) = if across { (m.m.0 + ins.0, pad.1 + o_ + m.m.1 + ins.1) } else { (pad.0 + o_ + m.m.0 + ins.0, m.m.1 + ins.1) };
            let x = vw(vm, k);
            (x.l, x.t, x.r, x.b) = (x0, y0, x0 + kw, y0 + kh);
            col += span;
            out.push(it);
        }
        Ok((len, out))
    };
    let mut at = from + off;
    if n > 0 {
        // Rows before the first one, if there is room above it.
        let mut p = first;
        let mut front = vec![];
        while at > from && p > 0 { p = row_start(vm, look, cols, p - 1, n, heads)?; let (len, it) = build(vm, p, &mut old, &mut wide)?; at -= len + gm; front.push((p, len, it)) }
        let top = at;
        let mut y = at;
        for (p, len, it) in front.into_iter().rev() { rows.push((p, y, it)); y += len + gm }
        let mut q = first;
        while y < to && q < n { let (len, it) = build(vm, q, &mut old, &mut wide)?; let k = it.len() as i32; if k == 0 { break } rows.push((q, y, it)); y += len + gm; q += k }
        // Room left below the last row: pull everything down.
        if q >= n && y - gm < to {
            let mut lack = to - (y - gm);
            let mut head = rows.first().map_or(0, |x| x.0);
            let mut top = top;
            let mut more = vec![];
            while top + lack > from && head > 0 { head = row_start(vm, look, cols, head - 1, n, heads)?; let (len, it) = build(vm, head, &mut old, &mut wide)?; top -= len + gm; more.push((head, top, it)) }
            for m in more { rows.insert(0, m) }
            if head == 0 { lack = lack.min((from - top).max(0)) }
            if head == 0 && top > from { lack = from - top }
            for x in &mut rows { x.1 += lack }
            y += lack;
        } else if rows.first().is_some_and(|x| x.0 == 0 && x.1 > from) { let d = rows[0].1 - from; for x in &mut rows { x.1 -= d } y -= d }
        at = y - gm;
    }
    let len = rows.first().map_or(0, |f| at - f.1);
    // The first row that can be seen carries the place of all others.
    let mut shown = vec![];
    if let Some(i) = rows.iter().position(|x| x.1 >= from).map(|i| i.saturating_sub(1)) { let f = rows.get(i + 1).filter(|x| x.1 <= from).unwrap_or(&rows[i]); (first, off) = (f.0, f.1 - from) } else if let Some(f) = rows.last() { (first, off) = (f.0, f.1 - from) }
    for (_, y, it) in rows { for x in it { let k = vw(vm, x.1); if across { k.l += y; k.r += y } else { k.t += y; k.b += y } shown.push(x) } }
    // What is no longer seen can be used again.
    for (p, k, h_) in old { let q = p - heads; remove_view(vm, k)?; if q >= 0 && q < c.max(1 << 30) { if h_ != 0 && vm.overrides(a, &format!("onViewRecycled(L{HOLDER};)V")).is_some() { vm.call(a, &format!("onViewRecycled(L{HOLDER};)V"), &[h_ as u64])?; } let ty = type_of(vm, k); if let Some(l) = list(vm, v) { if !l.heads.contains(&k) && !l.feet.contains(&k) && l.pool.len() < 40 { l.pool.push((ty, k, h_)) } } } }
    // Children are in the order of their positions.
    let order: Vec<Ref> = shown.iter().map(|x| x.1).collect();
    let extra: Vec<Ref> = vw(vm, v).kids.iter().copied().filter(|k| !order.contains(k)).collect();
    vw(vm, v).kids = order.into_iter().chain(extra).collect();
    if let Some(l) = list(vm, v) { l.shown = shown; l.first = first; l.off = off }
    let empty = list(vm, v).map_or(0, |l| l.empty);
    if empty != 0 { let e = c == 0; vw(vm, empty).vis = if e { 0 } else { 8 }; vw(vm, v).vis = if e { 8 } else { 0 } }
    (vm.ui.dirty, vm.ui.relayout) = (dirty_, lay);
    Ok((len, wide))
}
fn q_fixed(p: i32, heads: i32, c: i32) -> bool { p < heads || p >= heads + c }

pub fn measure(vm: &mut Vm, v: Ref, ws: i32, hs: i32) -> Done {
    let (across, rec) = list(vm, v).map_or((false, false), |l| (l.across, l.recycler));
    let pad = vw(vm, v).pad;
    let far = 1 << 20;
    let lim = |s: i32| if mode(s) == 0 { far } else { size_of(s) };
    let (mut w, mut h) = (lim(ws), lim(hs));
    if mode(ws) != EXACT || mode(hs) != EXACT {
        let keep = list(vm, v).map(|l| (l.first, l.off));
        let one = !rec && mode(hs) == 0;
        let (len, wide) = run(vm, v, if w == far && !across { vm.ui.w } else { w }, if one { 1 + pad.1 + pad.3 } else { h })?;
        if let (Some(l), Some(k)) = (list(vm, v), keep) { (l.first, l.off) = k }
        if mode(ws) != EXACT { w = resolve(if across { len + pad.0 + pad.2 } else { wide + pad.0 + pad.2 }, ws) }
        if mode(hs) != EXACT { h = resolve(if across { wide + pad.1 + pad.3 } else { len + pad.1 + pad.3 }, hs) }
    }
    let x = vw(vm, v);
    (x.mw, x.mh) = (w.max(x.min_w), h.max(x.min_h));
    Ok(())
}
pub fn fill(vm: &mut Vm, v: Ref) -> Done {
    let (w, h) = (vw(vm, v).w(), vw(vm, v).h());
    if vm.ui.touch.bottom == v { vm.ui.touch.bottom = 0; }
    run(vm, v, w, h)?;
    for x in list(vm, v).map_or(vec![], |l| l.shown.clone()) { let k = vw(vm, x.1); let b = (k.l, k.t, k.r, k.b); layout(vm, x.1, b.0, b.1, b.2, b.3)? }
    Ok(())
}
/// Move the content by some pixels. Returns whether it moved.
pub fn scroll(vm: &mut Vm, v: Ref, d: i32) -> Result<bool, Stop> {
    let Some(l) = list(vm, v) else { return Ok(false) };
    if d == 0 || l.shown.is_empty() { return Ok(false) }
    let (f, o_) = (l.first, l.off);
    l.off -= d;
    let across = l.across;
    fill(vm, v)?;
    dirty(vm);
    let l = list(vm, v).unwrap();
    let moved = (l.first, l.off) != (f, o_);
    if moved {
        let (first, n, total) = (l.first, l.shown.len(), l.count);
        let ls: Vec<Ref> = vw(vm, v).on.iter().filter(|x| x.0 == "scroll").map(|x| x.1).collect();
        for s in ls { if vm.is(s, "android/widget/AbsListView$OnScrollListener") { vm.call(s, "onScroll(Landroid/widget/AbsListView;III)V", &[v as u64, first as u64, n as u64, total as u64])?; } else { vm.call(s, "onScrolled(Landroidx/recyclerview/widget/RecyclerView;II)V", &[v as u64, if across { d as u32 as u64 } else { 0 }, if across { 0 } else { d as u32 as u64 }])?; } }
    }
    Ok(moved)
}
pub fn scroll_state(vm: &mut Vm, v: Ref, s: i32) -> Done {
    let Some(l) = list(vm, v) else { return Ok(()) };
    if l.state == s { return Ok(()) }
    l.state = s;
    let ls: Vec<Ref> = vw(vm, v).on.iter().filter(|x| x.0 == "scroll").map(|x| x.1).collect();
    for x in ls { if vm.is(x, "android/widget/AbsListView$OnScrollListener") { vm.call(x, "onScrollStateChanged(Landroid/widget/AbsListView;I)V", &[v as u64, s as u64])?; } else { vm.call(x, "onScrollStateChanged(Landroidx/recyclerview/widget/RecyclerView;I)V", &[v as u64, s as u64])?; } }
    Ok(())
}
pub fn can_scroll(vm: &mut Vm, v: Ref, d: i32) -> bool {
    let (w, h, pad) = { let x = vw(vm, v); (x.w(), x.h(), x.pad) };
    let Some(l) = list(vm, v) else { return false };
    let (first, off, across, n) = (l.first, l.off, l.across, l.count + (l.heads.len() + l.feet.len()) as i32);
    if d < 0 { return first > 0 || off < 0 }
    let Some(last) = l.shown.last().copied() else { return false };
    let k = vw(vm, last.1);
    last.0 + 1 < n || if across { k.r > w - pad.2 } else { k.b > h - pad.3 }
}
pub fn go_to(vm: &mut Vm, v: Ref, p: i32, off: i32) { if let Some(l) = list(vm, v) { l.first = p.max(0); l.off = off } relayout(vm) }
/// Bring a row into view, moving no further than needed.
pub fn show_row(vm: &mut Vm, v: Ref, k: Ref) -> Done { let (w, h) = (vw(vm, v).w(), vw(vm, v).h()); let across = list(vm, v).is_some_and(|l| l.across); let x = vw(vm, k); let (a, b, s) = if across { (x.l, x.r, w) } else { (x.t, x.b, h) }; if a < 0 { scroll(vm, v, a)?; } else if b > s { scroll(vm, v, b - s)?; } Ok(()) }

pub fn decorate(vm: &mut Vm, v: Ref, c: Ref) -> Done {
    let w = vw(vm, v).w();
    let pad = vw(vm, v).pad;
    let Some(l) = list(vm, v) else { return Ok(()) };
    let (d, h, shown, sel, deco, across, press) = (l.divider_d, l.divider, l.shown.clone(), l.sel, l.deco.clone(), l.across, l.state);
    let _ = press;
    let n = shown.len();
    for (i, x) in shown.iter().enumerate() {
        let k = vw(vm, x.1);
        let b = (k.l, k.t, k.r, k.b);
        if d != 0 && h > 0 && i + 1 < n && !across { dr::draw(vm, d, c, (pad.0, b.3, w - pad.2, b.3 + h))? }
        // The row under a finger or the focus.
        if sel == x.0 { let col = if vm.ui.dark { 0x20ffffff } else { 0x18000000 }; vm.canvas(c).borrow_mut().rect(b.0 as f32, b.1 as f32, b.2 as f32, b.3 as f32, &Paint::fill(col)) }
        for q in &deco { if base_is(vm, *q, "DividerItemDecoration") { let col = if vm.ui.dark { 0x1fffffff } else { 0x1f000000 }; let t = vm.canvas(c); if across { t.borrow_mut().rect(b.2 as f32, b.1 as f32, b.2 as f32 + 1.0, b.3 as f32, &Paint::fill(col)) } else { t.borrow_mut().rect(b.0 as f32, b.3 as f32, b.2 as f32, b.3 as f32 + 1.0, &Paint::fill(col)) } } }
    }
    for q in deco { for s in ["onDraw(Landroid/graphics/Canvas;Landroidx/recyclerview/widget/RecyclerView;Landroidx/recyclerview/widget/RecyclerView$State;)V", "onDrawOver(Landroid/graphics/Canvas;Landroidx/recyclerview/widget/RecyclerView;Landroidx/recyclerview/widget/RecyclerView$State;)V"] { if vm.overrides(q, s).is_some() { let st = single(vm, "androidx/recyclerview/widget/RecyclerView$State"); vm.call(q, s, &[c as u64, v as u64, st as u64])?; } } }
    Ok(())
}
pub fn row_at(vm: &mut Vm, v: Ref, x: i32, y: i32) -> Option<(i32, Ref)> { for s in list(vm, v)?.shown.clone() { let k = vw(vm, s.1); if x >= k.l && x < k.r && y >= k.t && y < k.b { return Some((s.0, s.1)) } } None }
/// A row was chosen: with `long`, by holding it.
pub fn item_click(vm: &mut Vm, v: Ref, p: i32, k: Ref, long: bool) -> Result<bool, Stop> {
    let Some(l) = list(vm, v) else { return Ok(false) };
    let (a, heads, n) = (l.adapter, l.heads.len() as i32, l.count);
    let q = p - heads;
    if q >= 0 && q < n && vm.call(a, "isEnabled(I)Z", &[q as u64])? == 0 { return Ok(false) }
    let choice = list(vm, v).map_or(0, |l| l.choice);
    if choice > 0 && !long { let l = list(vm, v).unwrap(); if choice == 1 { l.checked = vec![q] } else if let Some(i) = l.checked.iter().position(|x| *x == q) { l.checked.remove(i); } else { l.checked.push(q) } let set = l.checked.clone(); for s in list(vm, v).unwrap().shown.clone() { let w = vw(vm, s.1); w.checked = set.contains(&(s.0 - heads)); w.activated = w.checked } dirty(vm) }
    let id = if q >= 0 && q < n { vm.call(a, "getItemId(I)J", &[q as u64])? } else { u64::MAX };
    let l = listener(vm, v, if long { "itemlong" } else { "item" });
    let b = [v as u64, k as u64, p as u32 as u64, id];
    if long && listener(vm, v, "context") != 0 && (l == 0 || vm.call(l, "onItemLongClick(Landroid/widget/AdapterView;Landroid/view/View;IJ)Z", &b)? == 0) {
        let info = vm.new("android/widget/AdapterView$AdapterContextMenuInfo", Data::None);
        for (n, x) in [("targetView", k as u64), ("position", p as u32 as u64), ("id", id)] { vm.set(info, n, x) }
        vm.globals.insert("menu info".into(), info);
        let r = dialog::context_menu(vm, v);
        vm.globals.remove("menu info");
        return r;
    }
    if l == 0 { return Ok(false) }
    if long { return Ok(vm.call(l, "onItemLongClick(Landroid/widget/AdapterView;Landroid/view/View;IJ)Z", &b)? != 0) }
    vm.call(l, "onItemClick(Landroid/widget/AdapterView;Landroid/view/View;IJ)V", &b)?;
    Ok(true)
}

// ---- spinners ----------------------------------------------------------------------------------

pub fn spinner_view(vm: &mut Vm, v: Ref) -> Done {
    let (a, sel) = match vw(vm, v).kind { Kind::Spinner { adapter, sel, .. } => (adapter, sel), _ => return Ok(()) };
    if a == 0 || !vw(vm, v).kids.is_empty() || count(vm, a)? <= sel || sel < 0 { return Ok(()) }
    let lay = vm.ui.relayout;
    let k = r(vm.call(a, GET_VIEW, &[sel as u64, 0, v as u64])?);
    if k != 0 { if vw(vm, k).parent != 0 { remove_view(vm, k)? } add_view(vm, v, k, -1, 0)? }
    vm.ui.relayout = lay;
    Ok(())
}
/// Tell the listener which item is chosen, after the current code has finished.
fn tell_selected(vm: &mut Vm, v: Ref) { let p = vm.new("azz/Selected", Data::None); vm.set(p, "v", v as u64); app::post(vm, 0, 0, p, 0) }
pub fn choose(vm: &mut Vm, v: Ref, i: i32) -> Done {
    let same = match &mut vw(vm, v).kind { Kind::Spinner { sel, .. } => { let s = *sel == i; *sel = i; s } _ => return Ok(()) };
    for k in vw(vm, v).kids.clone() { remove_view(vm, k)? }
    relayout(vm);
    if !same { tell_selected(vm, v) }
    Ok(())
}
pub fn open_spinner(vm: &mut Vm, v: Ref) -> Done {
    let (a, sel) = match vw(vm, v).kind { Kind::Spinner { adapter, sel, .. } => (adapter, sel), _ => return Ok(()) };
    let n = count(vm, a)?;
    let mut rows = vec![];
    for i in 0..n { let k = r(vm.call(a, "getDropDownView(ILandroid/view/View;Landroid/view/ViewGroup;)Landroid/view/View;", &[i as u64, 0, v as u64])?); if k != 0 { if i == sel { let c = if vm.ui.dark { 0x20ffffff } else { 0x12000000 }; if vw(vm, k).bg == 0 { set_color(vm, k, c) } } rows.push(k) } }
    dialog::drop_down(vm, v, rows, "spinner")
}
pub fn open_suggestions(vm: &mut Vm, v: Ref) -> Done {
    let a = vw(vm, v).tags.iter().find(|t| t.0 == -9).map_or(0, |t| t.1);
    dialog::close_drops(vm)?;
    if a == 0 { return Ok(()) }
    let typed: String = text(vm, v).map_or(String::new(), |t| t.s.iter().collect::<String>().to_lowercase());
    let n = count(vm, a)?;
    let mut rows = vec![];
    for i in 0..n { let it = r(vm.call(a, "getItem(I)Ljava/lang/Object;", &[i as u64])?); let s = vm.to_s(it)?; if (typed.is_empty() || s.to_lowercase().split_whitespace().any(|w| w.starts_with(&typed)) || s.to_lowercase().starts_with(&typed)) && s.to_lowercase() != typed { let k = r(vm.call(a, GET_VIEW, &[i as u64, 0, v as u64])?); vw(vm, k).tags.push((-72, i as u32)); rows.push(k); if rows.len() >= 6 { break } } }
    if rows.is_empty() { return Ok(()) }
    dialog::drop_down(vm, v, rows, "suggest")
}

// ---- pages -------------------------------------------------------------------------------------

fn reset_pages(vm: &mut Vm, v: Ref) -> Done { let ps = match &mut vw(vm, v).kind { Kind::Pager { pages, .. } => std::mem::take(pages), _ => return Ok(()) }; let a = adapter(vm, v); for p in ps { drop_page(vm, v, a, p)? } relayout(vm); Ok(()) }
fn drop_page(vm: &mut Vm, v: Ref, a: Ref, p: (i32, Ref, Ref)) -> Done {
    let two = matches!(vw(vm, v).kind, Kind::Pager { two: true, .. });
    if two { if vm.is(p.2, "androidx/fragment/app/Fragment") { dialog::remove_fragment(vm, p.2)? } if vw(vm, p.1).parent != 0 { remove_view(vm, p.1)? } }
    else if a != 0 { vm.call(a, "destroyItem(Landroid/view/ViewGroup;ILjava/lang/Object;)V", &[v as u64, p.0 as u64, p.2 as u64])?; }
    Ok(())
}
/// Make sure that the page in view and its neighbours exist.
fn ensure(vm: &mut Vm, v: Ref) -> Done {
    let (a, page, two) = match vw(vm, v).kind { Kind::Pager { adapter, page, two, .. } => (adapter, page, two), _ => return Ok(()) };
    if a == 0 { return Ok(()) }
    let lay = (vm.ui.relayout, vm.ui.dirty);
    let n = count(vm, a)?;
    let page = page.clamp(0, (n - 1).max(0));
    if let Kind::Pager { page: p, .. } = &mut vw(vm, v).kind { *p = page }
    let far = if two { vec![page - 1, page, page + 1] } else { vec![page, page - 1, page + 1] };
    let have = match &mut vw(vm, v).kind { Kind::Pager { pages, .. } => { let (keep, gone): (Vec<_>, Vec<_>) = pages.drain(..).partition(|p| (p.0 - page).abs() <= 1); *pages = keep; gone } _ => vec![] };
    for p in have { drop_page(vm, v, a, p)? }
    for i in far {
        if i < 0 || i >= n || matches!(&vw(vm, v).kind, Kind::Pager { pages, .. } if pages.iter().any(|p| p.0 == i)) { continue }
        let (k, ob) = if vm.is(a, "androidx/viewpager2/adapter/FragmentStateAdapter") {
            let f = r(vm.call(a, "createFragment(I)Landroidx/fragment/app/Fragment;", &[i as u64])?);
            let ctx = r(vm.get(a, "ctx"));
            (dialog::show_fragment(vm, ctx, f, v)?, f)
        } else if two {
            let ty = item_type(vm, a, i)?;
            let h = r(vm.call(a, &format!("onCreateViewHolder(Landroid/view/ViewGroup;I)L{HOLDER};"), &[v as u64, ty as u32 as u64])?);
            vm.set(h, "pos", i as u64);
            vm.call(a, &format!("onBindViewHolder(L{HOLDER};ILjava/util/List;)V"), &[h as u64, i as u64, 0])?;
            let k = r(vm.get(h, "itemView"));
            if vw(vm, k).parent == 0 { add_view(vm, v, k, -1, 0)? }
            (k, h)
        } else {
            let ob = r(vm.call(a, "instantiateItem(Landroid/view/ViewGroup;I)Ljava/lang/Object;", &[v as u64, i as u64])?);
            let mut k = 0;
            for x in vw(vm, v).kids.clone() { if vm.call(a, "isViewFromObject(Landroid/view/View;Ljava/lang/Object;)Z", &[x as u64, ob as u64])? != 0 { k = x } }
            (k, ob)
        };
        if let Kind::Pager { pages, .. } = &mut vw(vm, v).kind { pages.push((i, k, ob)) }
    }
    (vm.ui.relayout, vm.ui.dirty) = lay;
    Ok(())
}
pub fn pager_measure(vm: &mut Vm, v: Ref) -> Done { ensure(vm, v)?; let x = vw(vm, v); let (w, h, p) = (x.mw, x.mh, x.pad); for k in x.kids.clone() { let b = if h == 0 { spec(0, 0) } else { spec(EXACT, h - p.1 - p.3) }; super::view::measure(vm, k, spec(EXACT, w - p.0 - p.2), b)? } Ok(()) }
pub fn pager_layout(vm: &mut Vm, v: Ref) -> Done {
    ensure(vm, v)?;
    let x = vw(vm, v);
    let (w, h, pad) = (x.w(), x.h(), x.pad);
    let (page, drag, pages, down) = match &x.kind { Kind::Pager { page, drag, pages, down, .. } => (*page, *drag, pages.clone(), *down), _ => return Ok(()) };
    let (pw, ph) = (w - pad.0 - pad.2, h - pad.1 - pad.3);
    for p in pages { if p.1 == 0 { continue } if vw(vm, p.1).mw != pw || vw(vm, p.1).mh != ph { super::view::measure(vm, p.1, spec(EXACT, pw), spec(EXACT, ph))? } let d = ((p.0 - page) as f32 * if down { ph } else { pw } as f32 - drag) as i32; let (x, y) = if down { (pad.0, pad.1 + d) } else { (pad.0 + d, pad.1) }; layout(vm, p.1, x, y, x + pw, y + ph)? }
    Ok(())
}
pub fn set_page(vm: &mut Vm, v: Ref, n: i32, _user: bool) -> Done {
    let c = page_count(vm, v)?;
    let n = n.clamp(0, (c - 1).max(0));
    let Kind::Pager { page, drag, .. } = &mut vw(vm, v).kind else { return Ok(()) };
    let same = *page == n;
    let _ = std::mem::replace(drag, 0.0);
    *page = n;
    relayout(vm);
    if same { return Ok(()) }
    let ls: Vec<(&'static str, Ref)> = vw(vm, v).on.clone();
    for (k, l) in ls { if k == "page" { vm.call(l, "onPageSelected(I)V", &[n as u64])?; } else if k == "tabs" { page_changed(vm, l, n)? } }
    Ok(())
}

// ---- adapters ----------------------------------------------------------------------------------

/// The row that an ArrayAdapter makes.
fn array_row(vm: &mut Vm, a: &[u64], drop: bool) -> R {
    let ad = r(a[0]);
    let (ctx, field) = (r(vm.get(ad, "ctx")), vm.get(ad, "field") as i32);
    let lay = vm.get(ad, if drop && vm.get(ad, "drop") != 0 { "drop" } else { "layout" }) as u32;
    let v = if a[2] != 0 { r(a[2]) } else { inflate::layout(vm, ctx, lay, r(a[3]), false)? };
    let t = if field != 0 { find(vm, v, field) } else { v };
    let it = r(vm.call(ad, "getItem(I)Ljava/lang/Object;", &[a[1]])?);
    let s = if it != 0 && matches!(vm.d(it), Data::Buf(_)) { it } else { let s = vm.to_s(it)?; vm.str(&s) };
    set_text(vm, t, s, false)?;
    o(v)
}
fn items_of(vm: &mut Vm, a: u64) -> Result<Vec<Ref>, Stop> { let l = r(vm.get(r(a), "items")); if l == 0 { return Ok(vec![]) } vm.items(l) }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    for n in ["android/widget/Adapter", "android/widget/ListAdapter", "android/widget/SpinnerAdapter", "android/widget/Filterable", "android/widget/AdapterView$OnItemClickListener", "android/widget/AdapterView$OnItemLongClickListener", "android/widget/AdapterView$OnItemSelectedListener", "android/widget/AbsListView$OnScrollListener", "androidx/viewpager/widget/ViewPager$OnPageChangeListener", "androidx/viewpager2/widget/ViewPager2$PageTransformer", "androidx/viewpager/widget/ViewPager$PageTransformer", "android/widget/SimpleAdapter$ViewBinder", "androidx/recyclerview/widget/RecyclerView$OnItemTouchListener"] { g.iface(n, "", &[]) }
    g.def("android/widget/BaseAdapter", ob, "android/widget/ListAdapter android/widget/SpinnerAdapter", "hosts obs", &[
        ("notifyDataSetChanged", |vm, a, _| notify(vm, r(a[0]))), ("notifyDataSetInvalidated", |vm, a, _| notify(vm, r(a[0]))), ("registerDataSetObserver", |vm, a, _| { push(vm, r(a[0]), "obs", r(a[1])); NOTHING }), ("unregisterDataSetObserver", |vm, a, _| { unpush(vm, r(a[0]), "obs", r(a[1])); NOTHING }), ("hasStableIds", |_, _, _| z(false)), ("getItemViewType", |_, _, _| i(0)), ("getViewTypeCount", |_, _, _| i(1)), ("isEnabled", |_, _, _| z(true)), ("areAllItemsEnabled", |_, _, _| z(true)), ("isEmpty", |vm, a, _| z(count(vm, r(a[0]))? == 0)), ("getDropDownView", |vm, a, _| vm.call(r(a[0]), GET_VIEW, &a[1..])),
    ]);
    g.def("android/widget/ArrayAdapter", "android/widget/BaseAdapter", "android/widget/Filterable", "ctx items layout drop field", &[
        ("<init>", |vm, a, m| {
            let me = r(a[0]);
            vm.set(me, "ctx", a[1]);
            vm.set(me, "layout", a[2]);
            if m.p(2) == "I" { vm.set(me, "field", a[3]) }
            let l = a[m.argc()];
            let items = if m.argc() > 2 && m.p(m.argc() - 1) != "I" { if let Data::Refs(v) = vm.d(r(l)) { let v = v.clone(); vm.list_of(v) } else { r(l) } } else { vm.list_of(vec![]) };
            vm.set(me, "items", items as u64);
            NOTHING
        }),
        ("createFromResource", |vm, a, _| { let s = content::string_array(vm, a[1] as u32); let l = vm.list_of(s); let n = vm.new("android/widget/ArrayAdapter", Data::None); for (f, x) in [("ctx", a[0]), ("layout", a[2]), ("items", l as u64)] { vm.set(n, f, x) } o(n) }),
        ("getCount", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); i(util::size(vm, l)? as i32) }), ("getItem", |vm, a, _| { let v = items_of(vm, a[0])?; match v.get(a[1] as i32 as usize) { Some(x) => o(*x), None => Err(vm.throw("java/lang/IndexOutOfBoundsException", &format!("Index: {}, Size: {}", a[1] as i32, v.len()))) } }), ("getItemId", |_, a, _| l(a[1] as i32 as i64)), ("getContext", |vm, a, _| Ok(vm.get(r(a[0]), "ctx"))), ("getView", |vm, a, _| array_row(vm, a, false)), ("getDropDownView", |vm, a, _| array_row(vm, a, true)), ("setDropDownViewResource", |vm, a, _| { vm.set(r(a[0]), "drop", a[1]); NOTHING }),
        ("add", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); vm.call(l, "add(Ljava/lang/Object;)Z", &[a[1]])?; notify(vm, r(a[0])) }), ("addAll", |vm, a, m| { let l = r(vm.get(r(a[0]), "items")); let _ = m; for x in vm.items(r(a[1]))? { vm.call(l, "add(Ljava/lang/Object;)Z", &[x as u64])?; } notify(vm, r(a[0])) }), ("insert", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); vm.call(l, "add(ILjava/lang/Object;)V", &[a[2], a[1]])?; notify(vm, r(a[0])) }), ("remove", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); vm.call(l, "remove(Ljava/lang/Object;)Z", &[a[1]])?; notify(vm, r(a[0])) }), ("clear", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); vm.call(l, "clear()V", &[])?; notify(vm, r(a[0])) }), ("getPosition", |vm, a, _| { for (k, x) in items_of(vm, a[0])?.into_iter().enumerate() { if vm.equals(x, r(a[1]))? { return i(k as i32) } } i(-1) }), ("sort", |vm, a, _| { let l = r(vm.get(r(a[0]), "items")); let mut v = vm.items(l)?; vm.sort(&mut v, r(a[1]))?; *util::list(vm, l as u64) = v; notify(vm, r(a[0])) }), ("setNotifyOnChange", |_, _, _| NOTHING),
        ("getFilter", |vm, a, _| { let f = vm.new("azz/ArrayFilter", Data::None); vm.set(f, "ad", a[0]); o(f) }),
    ]);
    g.def("android/widget/Filter", ob, "", "", &[("filter", |vm, a, m| { let f = r(a[0]); let res = r(vm.call(f, "performFiltering(Ljava/lang/CharSequence;)Landroid/widget/Filter$FilterResults;", &[a[1]])?); vm.call(f, "publishResults(Ljava/lang/CharSequence;Landroid/widget/Filter$FilterResults;)V", &[a[1], res as u64])?; if m.argc() > 1 && a[2] != 0 { let n = vm.get(res, "count"); vm.call(r(a[2]), "onFilterComplete(I)V", &[n])?; } NOTHING }), ("convertResultToString", |vm, a, _| { let s = vm.to_s(r(a[1]))?; o(vm.str(&s)) })]);
    g.def("android/widget/Filter$FilterResults", ob, "", "values count", &[]);
    g.def("azz/ArrayFilter", "android/widget/Filter", "", "ad all", &[("filter", |vm, a, _| { let ad = r(vm.get(r(a[0]), "ad")); let l = r(vm.get(ad, "items")); let mut all = r(vm.get(r(a[0]), "all")); if all == 0 { let k = vm.items(l)?; all = vm.list_of(k); vm.set(r(a[0]), "all", all as u64) } let q = seq(vm, r(a[1]))?.to_lowercase(); let mut v = vec![]; for x in vm.items(all)? { if vm.to_s(x)?.to_lowercase().contains(&q) { v.push(x) } } *util::list(vm, l as u64) = v; notify(vm, ad) })]);
    g.def("android/widget/SimpleAdapter", "android/widget/BaseAdapter", "", "ctx items layout from to binder", &[
        ("<init>", |vm, a, _| { for (k, n) in ["ctx", "items", "layout", "from", "to"].iter().enumerate() { vm.set(r(a[0]), n, a[k + 1]) } NOTHING }), ("getCount", |vm, a, _| i(items_of(vm, a[0])?.len() as i32)), ("getItem", |vm, a, _| o(items_of(vm, a[0])?[a[1] as usize])), ("getItemId", |_, a, _| l(a[1] as i32 as i64)), ("setViewBinder", |vm, a, _| { vm.set(r(a[0]), "binder", a[1]); NOTHING }),
        ("getView", |vm, a, _| {
            let me = r(a[0]);
            let (ctx, lay, from, to, b) = (r(vm.get(me, "ctx")), vm.get(me, "layout") as u32, r(vm.get(me, "from")), r(vm.get(me, "to")), r(vm.get(me, "binder")));
            let v = if a[2] != 0 { r(a[2]) } else { inflate::layout(vm, ctx, lay, r(a[3]), false)? };
            let row = items_of(vm, a[0])?[a[1] as usize];
            let ids = match vm.d(to) { Data::Ints(x) => x.clone(), _ => vec![] };
            for (k, id) in vm.items(from)?.into_iter().zip(ids) {
                let t = find(vm, v, id);
                if t == 0 { continue }
                let x = util::map_get(vm, row, k)?.unwrap_or(0);
                let s = if x == 0 { String::new() } else { vm.to_s(x)? };
                if b != 0 { let q = vm.str(&s); if vm.call(b, "setViewValue(Landroid/view/View;Ljava/lang/Object;Ljava/lang/String;)Z", &[t as u64, x as u64, q as u64])? != 0 { continue } }
                if matches!(vw(vm, t).kind, Kind::Image(_)) { let id = num::number(vm, x).i32(); vm.call(t, "setImageResource(I)V", &[id as u32 as u64])?; } else { let q = vm.str(&s); set_text(vm, t, q, false)? }
            }
            o(v)
        }),
    ]);
    g.def("android/database/DataSetObserver", ob, "", "", &[("onChanged", |_, _, _| NOTHING), ("onInvalidated", |_, _, _| NOTHING)]);
    g.def("azz/Observer", "android/database/DataSetObserver", "", "view", &[("onChanged", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); changed(vm, v); NOTHING })]);
    g.def("azz/Selected", ob, "java/lang/Runnable", "v", &[("run", |vm, a, _| { let v = r(vm.get(r(a[0]), "v")); let (ad, sel) = match vw(vm, v).kind { Kind::Spinner { adapter, sel, .. } => (adapter, sel), _ => return NOTHING }; let lst = listener(vm, v, "select"); if lst == 0 { return NOTHING } if count(vm, ad)? == 0 || sel < 0 { vm.call(lst, "onNothingSelected(Landroid/widget/AdapterView;)V", &[v as u64])?; return NOTHING } spinner_view(vm, v)?; let k = vw(vm, v).kids.first().copied().unwrap_or(0); let id = vm.call(ad, "getItemId(I)J", &[sel as u64])?; vm.call(lst, "onItemSelected(Landroid/widget/AdapterView;Landroid/view/View;IJ)V", &[v as u64, k as u64, sel as u64, id])?; NOTHING })]);

    // Views with an adapter.
    g.def("android/widget/AdapterView", "android/view/ViewGroup", "", "", &[
        ("setAdapter", |vm, a, _| { set_adapter(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getAdapter", |vm, a, _| o(adapter(vm, r(a[0])))), ("getCount", |vm, a, _| i(page_count(vm, r(a[0]))?)),
        ("setOnItemClickListener", |vm, a, _| { on(vm, r(a[0]), "item", r(a[1])); NOTHING }), ("setOnItemLongClickListener", |vm, a, _| { on(vm, r(a[0]), "itemlong", r(a[1])); NOTHING }), ("setOnItemSelectedListener", |vm, a, _| { on(vm, r(a[0]), "select", r(a[1])); if matches!(vw(vm, r(a[0])).kind, Kind::Spinner { adapter, .. } if adapter != 0) { tell_selected(vm, r(a[0])) } NOTHING }), ("getOnItemClickListener", |vm, a, _| o(listener(vm, r(a[0]), "item"))),
        ("setSelection", |vm, a, _| { let v = r(a[0]); if matches!(vw(vm, v).kind, Kind::Spinner { .. }) { choose(vm, v, a[1] as i32)? } else { go_to(vm, v, a[1] as i32, 0) } NOTHING }), ("getSelectedItemPosition", |vm, a, _| i(match &vw(vm, r(a[0])).kind { Kind::Spinner { sel, .. } => *sel, Kind::List(l) => l.sel, _ => -1 })), ("getSelectedItem", |vm, a, _| { let v = r(a[0]); let (ad, s) = match &vw(vm, v).kind { Kind::Spinner { adapter, sel, .. } => (*adapter, *sel), Kind::List(l) => (l.adapter, l.sel), _ => (0, -1) }; if ad == 0 || s < 0 || s >= count(vm, ad)? { return NOTHING } vm.call(ad, "getItem(I)Ljava/lang/Object;", &[s as u64]) }), ("getSelectedItemId", |vm, a, _| l(match &vw(vm, r(a[0])).kind { Kind::Spinner { sel, .. } => *sel as i64, _ => -1 })), ("getSelectedView", |vm, a, _| o(vw(vm, r(a[0])).kids.first().copied().unwrap_or(0))),
        ("getItemAtPosition", |vm, a, _| { let v = r(a[0]); let ad = adapter(vm, v); let h = list(vm, v).map_or(0, |l| l.heads.len() as i32); if ad == 0 || (a[1] as i32) < h { return NOTHING } vm.call(ad, "getItem(I)Ljava/lang/Object;", &[(a[1] as i32 - h) as u64]) }), ("getItemIdAtPosition", |vm, a, _| { let ad = adapter(vm, r(a[0])); vm.call(ad, "getItemId(I)J", &[a[1]]) }),
        ("getFirstVisiblePosition", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.shown.first().map_or(0, |x| x.0)))), ("getLastVisiblePosition", |vm, a, _| i(list(vm, r(a[0])).map_or(-1, |l| l.shown.last().map_or(-1, |x| x.0)))), ("getPositionForView", |vm, a, _| { let v = r(a[0]); let k = r(a[1]); for s in list(vm, v).map_or(vec![], |l| l.shown.clone()) { if inside(vm, k, s.1) { return i(s.0) } } i(-1) }), ("setEmptyView", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.empty = r(a[1]) } relayout(vm); NOTHING }), ("performItemClick", |vm, a, _| z(item_click(vm, r(a[0]), a[2] as i32, r(a[1]), false)?)),
        ("setPrompt", |_, _, _| NOTHING), ("setDropDownWidth", |_, _, _| NOTHING),
    ]);
    g.def("android/widget/AbsListView", "android/widget/AdapterView", "", "", &[
        ("setChoiceMode", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.choice = a[1] as u8 } NOTHING }), ("setItemChecked", |vm, a, _| { let v = r(a[0]); let p = a[1] as i32; if let Some(l) = list(vm, v) { if l.choice == 1 { l.checked.clear() } l.checked.retain(|x| *x != p); if a[2] != 0 { l.checked.push(p) } l.fresh = true } relayout(vm); NOTHING }), ("isItemChecked", |vm, a, _| z(list(vm, r(a[0])).is_some_and(|l| l.checked.contains(&(a[1] as i32))))), ("getCheckedItemPosition", |vm, a, _| i(list(vm, r(a[0])).and_then(|l| l.checked.last().copied()).unwrap_or(-1))), ("getCheckedItemCount", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.checked.len() as i32))), ("clearChoices", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.checked.clear(); l.fresh = true } relayout(vm); NOTHING }), ("getCheckedItemPositions", |vm, a, _| { let mut v = list(vm, r(a[0])).map_or(vec![], |l| l.checked.clone()); v.sort(); let s = vm.new("android/util/SparseBooleanArray", Data::None); for p in v { vm.call(s, "put(IZ)V", &[p as u64, 1])?; } o(s) }),
        ("setOnScrollListener", |vm, a, _| { on(vm, r(a[0]), "scroll", r(a[1])); NOTHING }), ("smoothScrollToPosition", |vm, a, _| { go_to(vm, r(a[0]), a[1] as i32, 0); NOTHING }), ("setSelectionFromTop", |vm, a, _| { go_to(vm, r(a[0]), a[1] as i32, a[2] as i32); NOTHING }), ("invalidateViews", |vm, a, _| { changed(vm, r(a[0])); NOTHING }), ("setStackFromBottom", |_, _, _| NOTHING), ("setTranscriptMode", |_, _, _| NOTHING), ("setFastScrollEnabled", |_, _, _| NOTHING), ("setSelector", |_, _, _| NOTHING), ("setCacheColorHint", |_, _, _| NOTHING), ("setTextFilterEnabled", |_, _, _| NOTHING), ("pointToPosition", |vm, a, _| i(row_at(vm, r(a[0]), a[1] as i32, a[2] as i32).map_or(-1, |x| x.0))),
    ]);
    g.def("android/widget/ListView", "android/widget/AbsListView", "", "", &[
        ("addHeaderView", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.heads.push(r(a[1])); l.fresh = true } relayout(vm); NOTHING }), ("addFooterView", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.feet.push(r(a[1])); l.fresh = true } relayout(vm); NOTHING }), ("removeHeaderView", |vm, a, _| { let k = r(a[1]); let had = list(vm, r(a[0])).is_some_and(|l| { let n = l.heads.len(); l.heads.retain(|x| *x != k); l.shown.retain(|x| x.1 != k); l.fresh = true; n != l.heads.len() }); if had && vw(vm, k).parent != 0 { remove_view(vm, k)? } relayout(vm); z(had) }), ("removeFooterView", |vm, a, _| { let k = r(a[1]); let had = list(vm, r(a[0])).is_some_and(|l| { let n = l.feet.len(); l.feet.retain(|x| *x != k); l.shown.retain(|x| x.1 != k); l.fresh = true; n != l.feet.len() }); if had && vw(vm, k).parent != 0 { remove_view(vm, k)? } relayout(vm); z(had) }), ("getHeaderViewsCount", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.heads.len() as i32))), ("getFooterViewsCount", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.feet.len() as i32))),
        ("setDivider", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.divider_d = r(a[1]); if a[1] == 0 { l.divider = 0 } } relayout(vm); NOTHING }), ("setDividerHeight", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.divider = a[1] as i32 } relayout(vm); NOTHING }), ("getDividerHeight", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.divider))),
    ]);
    g.same("android/widget/ExpandableListView", "android/widget/ListView", "");
    g.def("android/widget/GridView", "android/widget/AbsListView", "", "", &[("setNumColumns", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.columns = a[1] as i32; l.fresh = true } relayout(vm); NOTHING }), ("getNumColumns", |vm, a, _| { let w = vw(vm, r(a[0])).w(); i(list(vm, r(a[0])).map_or(1, |l| columns(l, w))) }), ("setColumnWidth", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.col_w = a[1] as i32 } relayout(vm); NOTHING }), ("setHorizontalSpacing", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.gap.0 = a[1] as i32 } relayout(vm); NOTHING }), ("setVerticalSpacing", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.gap.1 = a[1] as i32 } relayout(vm); NOTHING }), ("setStretchMode", |_, _, _| NOTHING)]);
    g.same("android/widget/AbsSpinner", "android/widget/AdapterView", "");
    g.same("android/widget/Spinner androidx/appcompat/widget/AppCompatSpinner", "android/widget/AbsSpinner", "");

    // RecyclerView.
    let rv = "androidx/recyclerview/widget/RecyclerView";
    g.def(rv, "android/view/ViewGroup", "", "", &[
        ("setAdapter", |vm, a, _| { set_adapter(vm, r(a[0]), r(a[1]))?; NOTHING }), ("swapAdapter", |vm, a, _| { set_adapter(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getAdapter", |vm, a, _| o(adapter(vm, r(a[0])))), ("setLayoutManager", |vm, a, _| { if a[1] != 0 { set_manager(vm, r(a[0]), r(a[1])) } NOTHING }), ("getLayoutManager", |vm, a, _| o(list(vm, r(a[0])).map_or(0, |l| l.manager))), ("setHasFixedSize", |_, _, _| NOTHING), ("setItemAnimator", |_, _, _| NOTHING), ("getItemAnimator", |_, _, _| NOTHING), ("setItemViewCacheSize", |_, _, _| NOTHING), ("setNestedScrollingEnabled", |_, _, _| NOTHING), ("setRecycledViewPool", |_, _, _| NOTHING), ("getRecycledViewPool", |vm, _, _| o(single(vm, "androidx/recyclerview/widget/RecyclerView$RecycledViewPool"))),
        ("addItemDecoration", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.deco.push(r(a[1])); l.fresh = true } relayout(vm); NOTHING }), ("removeItemDecoration", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.deco.retain(|x| *x != r(a[1])); l.fresh = true } relayout(vm); NOTHING }), ("getItemDecorationCount", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.deco.len() as i32))),
        ("addOnScrollListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("scroll", r(a[1]))); NOTHING }), ("setOnScrollListener", |vm, a, _| { on(vm, r(a[0]), "scroll", r(a[1])); NOTHING }), ("removeOnScrollListener", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.1 != r(a[1])); NOTHING }), ("clearOnScrollListeners", |vm, a, _| { on(vm, r(a[0]), "scroll", 0); NOTHING }), ("addOnItemTouchListener", |vm, a, _| { on(vm, r(a[0]), "itemtouch", r(a[1])); NOTHING }),
        ("scrollToPosition", |vm, a, _| { go_to(vm, r(a[0]), a[1] as i32, 0); NOTHING }), ("smoothScrollToPosition", |vm, a, _| { go_to(vm, r(a[0]), a[1] as i32, 0); NOTHING }), ("scrollBy", |vm, a, _| { let ac = list(vm, r(a[0])).is_some_and(|l| l.across); scroll(vm, r(a[0]), if ac { a[1] } else { a[2] } as i32)?; NOTHING }), ("smoothScrollBy", |vm, a, _| { let ac = list(vm, r(a[0])).is_some_and(|l| l.across); scroll(vm, r(a[0]), if ac { a[1] } else { a[2] } as i32)?; NOTHING }), ("getScrollState", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.state))), ("stopScroll", |vm, a, _| { vm.ui.touch.stop(r(a[0])); NOTHING }),
        ("getChildAdapterPosition", |vm, a, _| i(pos_of(vm, r(a[0]), r(a[1])))), ("getChildLayoutPosition", |vm, a, _| i(pos_of(vm, r(a[0]), r(a[1])))), ("getChildViewHolder", |vm, a, _| o(holder_of(vm, r(a[1])))), ("findViewHolderForAdapterPosition", |vm, a, _| o(list(vm, r(a[0])).and_then(|l| l.shown.iter().find(|x| x.0 == a[1] as i32)).map_or(0, |x| x.2))), ("findViewHolderForLayoutPosition", |vm, a, _| o(list(vm, r(a[0])).and_then(|l| l.shown.iter().find(|x| x.0 == a[1] as i32)).map_or(0, |x| x.2))), ("findChildViewUnder", |vm, a, _| o(row_at(vm, r(a[0]), gf(a[1]) as i32, gf(a[2]) as i32).map_or(0, |x| x.1))), ("findContainingItemView", |vm, a, _| { let k = r(a[1]); for s in list(vm, r(a[0])).map_or(vec![], |l| l.shown.clone()) { if inside(vm, k, s.1) { return o(s.1) } } NOTHING }), ("computeVerticalScrollOffset", |vm, a, _| i(list(vm, r(a[0])).map_or(0, |l| l.first * 48 - l.off))), ("isComputingLayout", |_, _, _| z(false)), ("invalidateItemDecorations", |vm, a, _| { changed(vm, r(a[0])); NOTHING }),
        ("setNumColumns", |vm, a, _| { if let Some(l) = list(vm, r(a[0])) { l.spans = a[1] as i32; l.fresh = true } relayout(vm); NOTHING }),
    ]);
    g.same("androidx/leanback/widget/BaseGridView", "androidx/recyclerview/widget/RecyclerView", "");
    g.same("androidx/leanback/widget/VerticalGridView androidx/leanback/widget/HorizontalGridView", "androidx/leanback/widget/BaseGridView", "");
    g.def("androidx/recyclerview/widget/RecyclerView$Adapter", ob, "", "hosts obs", &[
        ("notifyDataSetChanged", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemChanged", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemInserted", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemRemoved", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemMoved", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemRangeChanged", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemRangeInserted", |vm, a, _| notify(vm, r(a[0]))), ("notifyItemRangeRemoved", |vm, a, _| notify(vm, r(a[0]))),
        ("onBindViewHolder(Landroidx/recyclerview/widget/RecyclerView$ViewHolder;ILjava/util/List;)", |vm, a, _| vm.call(r(a[0]), "onBindViewHolder(Landroidx/recyclerview/widget/RecyclerView$ViewHolder;I)V", &[a[1], a[2]])), ("createViewHolder", |vm, a, _| vm.call(r(a[0]), "onCreateViewHolder(Landroid/view/ViewGroup;I)Landroidx/recyclerview/widget/RecyclerView$ViewHolder;", &a[1..])), ("bindViewHolder", |vm, a, _| { vm.set(r(a[1]), "pos", a[2]); vm.call(r(a[0]), "onBindViewHolder(Landroidx/recyclerview/widget/RecyclerView$ViewHolder;I)V", &a[1..]) }),
        ("getItemViewType", |_, _, _| i(0)), ("getItemId", |_, _, _| l(-1)), ("setHasStableIds", |_, _, _| NOTHING), ("hasStableIds", |_, _, _| z(false)), ("registerAdapterDataObserver", |vm, a, _| { push(vm, r(a[0]), "obs", r(a[1])); NOTHING }), ("unregisterAdapterDataObserver", |vm, a, _| { unpush(vm, r(a[0]), "obs", r(a[1])); NOTHING }), ("onAttachedToRecyclerView", |_, _, _| NOTHING), ("onDetachedFromRecyclerView", |_, _, _| NOTHING), ("onViewRecycled", |_, _, _| NOTHING), ("onViewAttachedToWindow", |_, _, _| NOTHING), ("onViewDetachedFromWindow", |_, _, _| NOTHING), ("onFailedToRecycleView", |_, _, _| z(false)), ("setStateRestorationPolicy", |_, _, _| NOTHING), ("hasObservers", |_, _, _| z(true)),
    ]);
    let vh: &[(&'static str, Native)] = &[("<init>", |vm, a, _| { vm.set(r(a[0]), "itemView", a[1]); vm.set(r(a[0]), "pos", u32::MAX as u64); NOTHING }), ("getAdapterPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("getBindingAdapterPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("getAbsoluteAdapterPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("getLayoutPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("getPosition", |vm, a, _| Ok(vm.get(r(a[0]), "pos"))), ("getItemViewType", |vm, a, _| Ok(vm.get(r(a[0]), "type"))), ("getItemId", |_, _, _| l(-1)), ("setIsRecyclable", |_, _, _| NOTHING), ("getBindingAdapter", |vm, a, _| { let v = r(vm.get(r(a[0]), "list")); o(if v == 0 { 0 } else { adapter(vm, v) }) })];
    g.def(HOLDER, ob, "", "itemView pos type list", vh);
    g.def("androidx/recyclerview/widget/RecyclerView$LayoutManager", ob, "", "spans across reverse lookup view", &[
        ("getItemCount", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); i(if v == 0 { 0 } else { page_count(vm, v)? }) }), ("getChildCount", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); i(if v == 0 { 0 } else { vw(vm, v).kids.len() as i32 }) }), ("getChildAt", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); o(if v == 0 { 0 } else { vw(vm, v).kids.get(a[1] as usize).copied().unwrap_or(0) }) }), ("scrollToPosition", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); if v != 0 { go_to(vm, v, a[1] as i32, 0) } NOTHING }), ("scrollToPositionWithOffset", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); if v != 0 { go_to(vm, v, a[1] as i32, a[2] as i32) } NOTHING }), ("smoothScrollToPosition", |_, _, _| NOTHING),
        ("findFirstVisibleItemPosition", |vm, a, _| edge(vm, a[0], false)), ("findFirstCompletelyVisibleItemPosition", |vm, a, _| edge(vm, a[0], false)), ("findLastVisibleItemPosition", |vm, a, _| edge(vm, a[0], true)), ("findLastCompletelyVisibleItemPosition", |vm, a, _| edge(vm, a[0], true)), ("findViewByPosition", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); o(if v == 0 { 0 } else { list(vm, v).and_then(|l| l.shown.iter().find(|x| x.0 == a[1] as i32)).map_or(0, |x| x.1) }) }), ("getPosition", |vm, a, _| { let v = r(vm.get(r(a[0]), "view")); i(pos_of(vm, v, r(a[1]))) }),
        ("setOrientation", |vm, a, _| { vm.set(r(a[0]), "across", (a[1] == 0) as u64); again(vm, r(a[0])) }), ("getOrientation", |vm, a, _| i((vm.get(r(a[0]), "across") == 0) as i32)), ("setReverseLayout", |vm, a, _| { vm.set(r(a[0]), "reverse", a[1]); again(vm, r(a[0])) }), ("setStackFromEnd", |_, _, _| NOTHING), ("setSpanCount", |vm, a, _| { vm.set(r(a[0]), "spans", a[1]); again(vm, r(a[0])) }), ("getSpanCount", |vm, a, _| Ok(vm.get(r(a[0]), "spans").max(1))), ("setSpanSizeLookup", |vm, a, _| { vm.set(r(a[0]), "lookup", a[1]); again(vm, r(a[0])) }), ("getSpanSizeLookup", |vm, a, _| Ok(vm.get(r(a[0]), "lookup"))), ("setGapStrategy", |_, _, _| NOTHING), ("requestLayout", |vm, _, _| { relayout(vm); NOTHING }), ("canScrollVertically", |vm, a, _| z(vm.get(r(a[0]), "across") == 0)), ("canScrollHorizontally", |vm, a, _| z(vm.get(r(a[0]), "across") != 0)),
    ]);
    g.def("androidx/recyclerview/widget/LinearLayoutManager", "androidx/recyclerview/widget/RecyclerView$LayoutManager", "", "", &[("<init>", |vm, a, m| { if m.argc() == 3 { vm.set(r(a[0]), "across", (a[2] == 0) as u64); vm.set(r(a[0]), "reverse", a[3]) } NOTHING })]);
    g.def("androidx/recyclerview/widget/GridLayoutManager", "androidx/recyclerview/widget/LinearLayoutManager", "", "", &[("<init>", |vm, a, m| { if m.argc() == 4 && m.p(1) != "I" { return NOTHING } vm.set(r(a[0]), "spans", a[2]); if m.argc() == 4 { vm.set(r(a[0]), "across", (a[3] == 0) as u64) } NOTHING })]);
    g.def("androidx/recyclerview/widget/GridLayoutManager$SpanSizeLookup", ob, "", "", &[("setSpanIndexCacheEnabled", |_, _, _| NOTHING), ("getSpanSize", |_, _, _| i(1))]);
    g.def("androidx/recyclerview/widget/StaggeredGridLayoutManager", "androidx/recyclerview/widget/RecyclerView$LayoutManager", "", "", &[("<init>", |vm, a, m| { if m.argc() == 2 { vm.set(r(a[0]), "spans", a[1]); vm.set(r(a[0]), "across", (a[2] == 0) as u64) } NOTHING })]);
    g.def("androidx/recyclerview/widget/RecyclerView$ItemDecoration", ob, "", "", &[("getItemOffsets", |_, _, _| NOTHING), ("onDraw", |_, _, _| NOTHING), ("onDrawOver", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/DividerItemDecoration", "androidx/recyclerview/widget/RecyclerView$ItemDecoration", "", "", &[("setDrawable", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/RecyclerView$OnScrollListener", ob, "", "", &[("onScrolled", |_, _, _| NOTHING), ("onScrollStateChanged", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/RecyclerView$AdapterDataObserver", ob, "", "", &[("onChanged", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/RecyclerView$State", ob, "", "", &[("getItemCount", |_, _, _| i(0)), ("isPreLayout", |_, _, _| z(false))]);
    g.same("androidx/recyclerview/widget/RecyclerView$ItemAnimator androidx/recyclerview/widget/RecyclerView$RecycledViewPool", ob, "");
    g.same("androidx/recyclerview/widget/SimpleItemAnimator", "androidx/recyclerview/widget/RecyclerView$ItemAnimator", "");
    g.same("androidx/recyclerview/widget/DefaultItemAnimator", "androidx/recyclerview/widget/SimpleItemAnimator", "");
    g.def("androidx/recyclerview/widget/ItemTouchHelper", ob, "", "", &[("attachToRecyclerView", |_, _, _| NOTHING), ("startDrag", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/ItemTouchHelper$Callback", ob, "", "", &[("makeMovementFlags", |_, _, _| i(0))]);
    g.same("androidx/recyclerview/widget/ItemTouchHelper$SimpleCallback", "androidx/recyclerview/widget/ItemTouchHelper$Callback", "");
    g.def("androidx/recyclerview/widget/PagerSnapHelper", ob, "", "", &[("attachToRecyclerView", |_, _, _| NOTHING)]);
    g.same("androidx/recyclerview/widget/LinearSnapHelper", "androidx/recyclerview/widget/PagerSnapHelper", "");
    // Lists that work out their own differences.
    g.def("androidx/recyclerview/widget/DiffUtil$ItemCallback", ob, "", "", &[("getChangePayload", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/DiffUtil$Callback", ob, "", "", &[("getChangePayload", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/DiffUtil", ob, "", "", &[("calculateDiff", |vm, _, _| o(vm.new("androidx/recyclerview/widget/DiffUtil$DiffResult", Data::None)))]);
    g.def("androidx/recyclerview/widget/DiffUtil$DiffResult", ob, "", "", &[("dispatchUpdatesTo", |vm, a, _| if vm.is(r(a[1]), "androidx/recyclerview/widget/RecyclerView$Adapter") { notify(vm, r(a[1])) } else { NOTHING })]);
    g.def("androidx/recyclerview/widget/ListAdapter", "androidx/recyclerview/widget/RecyclerView$Adapter", "", "items", &[("submitList", |vm, a, m| { vm.set(r(a[0]), "items", a[1]); notify(vm, r(a[0]))?; if m.argc() == 2 && a[2] != 0 { app::post(vm, 0, 0, r(a[2]), 0) } NOTHING }), ("getCurrentList", |vm, a, _| { let l = vm.get(r(a[0]), "items"); if l == 0 { o(vm.list_of(vec![])) } else { Ok(l) } }), ("getItem", |vm, a, _| o(items_of(vm, a[0])?[a[1] as usize])), ("getItemCount", |vm, a, _| i(items_of(vm, a[0])?.len() as i32)), ("onCurrentListChanged", |_, _, _| NOTHING)]);
    g.def("androidx/recyclerview/widget/AsyncListDiffer", ob, "", "ad items", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "ad", a[1]); NOTHING }), ("submitList", |vm, a, m| { vm.set(r(a[0]), "items", a[1]); let ad = r(vm.get(r(a[0]), "ad")); notify(vm, ad)?; if m.argc() == 2 && a[2] != 0 { app::post(vm, 0, 0, r(a[2]), 0) } NOTHING }), ("getCurrentList", |vm, a, _| { let l = vm.get(r(a[0]), "items"); if l == 0 { o(vm.list_of(vec![])) } else { Ok(l) } })]);

    // Pagers.
    let pager: &[(&'static str, Native)] = &[
        ("setAdapter", |vm, a, _| { set_adapter(vm, r(a[0]), r(a[1]))?; NOTHING }), ("getAdapter", |vm, a, _| o(adapter(vm, r(a[0])))), ("setCurrentItem", |vm, a, _| { set_page(vm, r(a[0]), a[1] as i32, false)?; NOTHING }), ("getCurrentItem", |vm, a, _| i(match vw(vm, r(a[0])).kind { Kind::Pager { page, .. } => page, _ => 0 })), ("setOffscreenPageLimit", |_, _, _| NOTHING), ("getOffscreenPageLimit", |_, _, _| i(1)), ("setPageMargin", |_, _, _| NOTHING), ("setPageTransformer", |_, _, _| NOTHING), ("setUserInputEnabled", |vm, a, _| { vw(vm, r(a[0])).enabled = a[1] != 0; NOTHING }), ("setOrientation", |vm, a, _| { if let Kind::Pager { down, .. } = &mut vw(vm, r(a[0])).kind { *down = a[1] == 1 } relayout(vm); NOTHING }),
        ("addOnPageChangeListener", |vm, a, _| { vw(vm, r(a[0])).on.push(("page", r(a[1]))); NOTHING }), ("setOnPageChangeListener", |vm, a, _| { on(vm, r(a[0]), "page", r(a[1])); NOTHING }), ("removeOnPageChangeListener", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.1 != r(a[1])); NOTHING }), ("registerOnPageChangeCallback", |vm, a, _| { vw(vm, r(a[0])).on.push(("page", r(a[1]))); NOTHING }), ("unregisterOnPageChangeCallback", |vm, a, _| { vw(vm, r(a[0])).on.retain(|x| x.1 != r(a[1])); NOTHING }),
    ];
    g.def("androidx/viewpager/widget/ViewPager", "android/view/ViewGroup", "", "", pager);
    g.def("androidx/viewpager2/widget/ViewPager2", "android/view/ViewGroup", "", "", pager);
    g.def("androidx/viewpager2/widget/ViewPager2$OnPageChangeCallback", ob, "", "", &[("onPageSelected", |_, _, _| NOTHING), ("onPageScrolled", |_, _, _| NOTHING), ("onPageScrollStateChanged", |_, _, _| NOTHING)]);
    g.def("androidx/viewpager/widget/ViewPager$SimpleOnPageChangeListener", ob, "androidx/viewpager/widget/ViewPager$OnPageChangeListener", "", &[("onPageSelected", |_, _, _| NOTHING), ("onPageScrolled", |_, _, _| NOTHING), ("onPageScrollStateChanged", |_, _, _| NOTHING)]);
    g.def("androidx/viewpager/widget/PagerAdapter", ob, "", "hosts obs", &[("notifyDataSetChanged", |vm, a, _| notify(vm, r(a[0]))), ("getPageTitle", |_, _, _| NOTHING), ("getItemPosition", |_, _, _| i(-1)), ("startUpdate", |_, _, _| NOTHING), ("finishUpdate", |_, _, _| NOTHING), ("getPageWidth", |_, _, _| fl(1.0)), ("destroyItem", |vm, a, _| { if is_view(vm, r(a[3])) { remove_view(vm, r(a[3]))? } NOTHING }), ("isViewFromObject", |_, a, _| z(a[1] == a[2])), ("instantiateItem", |_, _, _| NOTHING)]);
    g.def("androidx/fragment/app/FragmentPagerAdapter", "androidx/viewpager/widget/PagerAdapter", "", "fm", &[("<init>", |vm, a, _| { vm.set(r(a[0]), "fm", a[1]); NOTHING }), ("instantiateItem", |vm, a, _| { let f = r(vm.call(r(a[0]), "getItem(I)Landroidx/fragment/app/Fragment;", &[a[2]])?); let c = r(vm.get(r(a[0]), "fm")); dialog::show_fragment(vm, c, f, r(a[1]))?; o(f) }), ("destroyItem", |vm, a, _| { dialog::remove_fragment(vm, r(a[3]))?; NOTHING }), ("isViewFromObject", |vm, a, _| z(vm.get(r(a[2]), "view") == a[1]))]);
    g.same("androidx/fragment/app/FragmentStatePagerAdapter", "androidx/fragment/app/FragmentPagerAdapter", "");
    g.def("androidx/viewpager2/adapter/FragmentStateAdapter", "androidx/recyclerview/widget/RecyclerView$Adapter", "", "ctx", &[("<init>", |vm, a, m| { let _ = m; let c = a[1]; vm.set(r(a[0]), "ctx", c); NOTHING }), ("containsItem", |_, _, _| z(true))]);
}
fn again(vm: &mut Vm, m: Ref) -> R { let v = r(vm.get(m, "view")); if v != 0 { set_manager(vm, v, m) } NOTHING }
fn edge(vm: &mut Vm, m: u64, last: bool) -> R { let v = r(vm.get(r(m), "view")); i(if v == 0 { -1 } else { list(vm, v).and_then(|l| if last { l.shown.last() } else { l.shown.first() }).map_or(-1, |x| x.0) }) }
fn pos_of(vm: &mut Vm, v: Ref, k: Ref) -> i32 { if v == 0 { return -1 } list(vm, v).and_then(|l| l.shown.iter().find(|x| x.1 == k)).map_or(-1, |x| x.0) }
fn holder_of(vm: &mut Vm, k: Ref) -> Ref { if k == 0 { 0 } else { vw(vm, k).tags.iter().find(|t| t.0 == -71).map_or(0, |t| t.1) } }
