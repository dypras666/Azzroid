//! Fingers and keys: who gets an event, scrolling, long presses, and moving the focus.
use super::view::*;
use super::widget::*;
use super::*;

type Done = Result<(), Stop>;
pub struct Fling { v: Ref, vx: f32, vy: f32, at: i64 }
#[derive(Default)]
pub struct Touch {
    pub no_intercept: bool, /** A view to scroll to its end once it is laid out. */ pub bottom: Ref, event: Ref, root: Ref, down: (f32, f32), prev: (f32, f32), pub now: (f32, f32), down_at: i64, moved: bool, trail: Vec<(i64, f32, f32)>,
    drag: Ref, /** A press that becomes a long one at this time. */ hold: Option<(i64, Ref)>, held: bool, pressed: Ref, row: Option<(Ref, i32, Ref)>, flings: Vec<Fling>, pager: Vec<Ref>, last_tap: (i64, f32, f32),
}
impl Touch {
    pub fn refs(&self, add: &mut impl FnMut(Ref)) { for r in [self.bottom, self.event, self.root, self.drag, self.pressed] { add(r) } if let Some(h) = self.hold { add(h.1) } if let Some(x) = self.row { add(x.0); add(x.2) } self.flings.iter().for_each(|f| add(f.v)); self.pager.iter().for_each(|p| add(*p)) }
    pub fn stop(&mut self, v: Ref) { self.flings.retain(|f| f.v != v) }
    pub fn busy(&self) -> bool { !self.flings.is_empty() || !self.pager.is_empty() }
    pub fn deadline(&self) -> Option<i64> { self.hold.map(|h| h.0) }
}
pub fn now(vm: &Vm) -> i64 { vm.t0.elapsed().as_millis() as i64 + 1 }

// ---- a pointer from the host -------------------------------------------------------------------

/// The pointer went down (0), up (1) or moved (2), in pixels of the screen.
pub fn pointer(vm: &mut Vm, action: i32, x: f32, y: f32) {
    let t = now(vm);
    if action == 0 {
        vm.ui.keys = false;
        // The topmost window that is there gets the touch.
        let Some(i) = vm.ui.windows.iter().rposition(|w| w.root != 0 && (w.full || w.dim || w.cancel || (x as i32 >= w.x && (x as i32) < w.x + w.w && y as i32 >= w.y && (y as i32) < w.y + w.h))) else { return };
        let w = &vm.ui.windows[i];
        let out = !(x as i32 >= w.x && (x as i32) < w.x + w.w && y as i32 >= w.y && (y as i32) < w.y + w.h);
        let (root, owner, cancel) = (w.root, w.owner, w.cancel);
        if out { vm.ui.touch.root = 0; if cancel { let r = dialog::cancel_window(vm, root, owner); done(vm, r) } return }
        let e = vm.new("android/view/MotionEvent", Data::None);
        let k = &mut vm.ui.touch;
        (k.event, k.root, k.down, k.prev, k.now, k.down_at, k.moved, k.no_intercept, k.drag, k.held) = (e, root, (x, y), (x, y), (x, y), t, false, false, 0, false);
        k.trail = vec![(t, x, y)];
    }
    let k = &mut vm.ui.touch;
    if k.root == 0 { return }
    k.prev = k.now;
    k.now = (x, y);
    if action == 2 { if k.prev == k.now { return } k.trail.push((t, x, y)); if k.trail.len() > 20 { k.trail.remove(0); } }
    let slop = 8.0 * vm.ui.density;
    let k = &mut vm.ui.touch;
    if (x - k.down.0).hypot(y - k.down.1) > slop { k.moved = true; k.hold = None }
    let (root, e, down_at) = (k.root, k.event, k.down_at);
    let (wx, wy, owner) = vm.ui.windows.iter().find(|w| w.root == root).map_or((0, 0, 0), |w| (w.x, w.y, w.owner));
    set_event(vm, e, action, x - wx as f32, y - wy as f32, (x, y), t, down_at);
    let r = if owner != 0 { vm.call(owner, DISPATCH, &[e as u64]).map(|_| ()) } else { dispatch(vm, root, e, false).map(|_| ()) };
    done(vm, r);
    if owner != 0 && action == 0 && vm.overrides(owner, "onUserInteraction()V").is_some() { fire(vm, owner, "onUserInteraction()V", &[]); }
    if action == 1 { let k = &mut vm.ui.touch; k.root = 0; k.hold = None; k.drag = 0; k.row = None; let p = std::mem::replace(&mut k.pressed, 0); if p != 0 { vw(vm, p).pressed = false; dirty(vm) } }
}
/// The wheel or a trackpad: `dy` pixels down.
pub fn wheel(vm: &mut Vm, x: f32, y: f32, dx: f32, dy: f32) {
    let Some(w) = vm.ui.windows.iter().rev().find(|w| w.root != 0 && x as i32 >= w.x && (x as i32) < w.x + w.w && y as i32 >= w.y && (y as i32) < w.y + w.h) else { return };
    let (root, px, py) = (w.root, x - w.x as f32, y - w.y as f32);
    let mut path = vec![];
    hit(vm, root, px, py, &mut path);
    for v in path.into_iter().rev() { let r = scroll_by(vm, v, dx, dy); if done(vm, r) { return } }
}
fn hit(vm: &mut Vm, v: Ref, x: f32, y: f32, path: &mut Vec<Ref>) { path.push(v); for k in order(vm, v).into_iter().rev() { if let Some((a, b)) = local(vm, v, k, x, y) { return hit(vm, k, a, b, path) } } }

const DISPATCH: &str = "dispatchTouchEvent(Landroid/view/MotionEvent;)Z";
fn set_event(vm: &mut Vm, e: Ref, action: i32, x: f32, y: f32, raw: (f32, f32), t: i64, down: i64) { for (n, v) in [("action", action as u64), ("x", x.to_bits() as u64), ("y", y.to_bits() as u64), ("rx", raw.0.to_bits() as u64), ("ry", raw.1.to_bits() as u64), ("time", t as u64), ("down", down as u64)] { vm.set(e, n, v) } }
/// Children in the order they are drawn.
fn order(vm: &mut Vm, v: Ref) -> Vec<Ref> { let mut k = vw(vm, v).kids.clone(); let z = |vm: &Vm, k: Ref| view(vm, k).map_or(0.0, |v| v.elev + v.tz); if k.iter().any(|k| z(vm, *k) != 0.0) { k.sort_by(|a, b| z(vm, *a).total_cmp(&z(vm, *b))) } k }
/// A point of the parent inside the child, if it is there.
fn local(vm: &mut Vm, p: Ref, k: Ref, x: f32, y: f32) -> Option<(f32, f32)> {
    let (sx, sy) = { let v = vw(vm, p); (v.scx as f32, v.scy as f32) };
    let v = vw(vm, k);
    if v.vis != 0 { return None }
    let (mut a, mut b) = (x + sx - v.l as f32 - v.tx, y + sy - v.t as f32 - v.ty);
    let (w, h) = (v.w() as f32, v.h() as f32);
    if v.sx != 1.0 || v.sy != 1.0 || v.rot != 0.0 {
        let (px, py) = v.pivot.unwrap_or((w / 2.0, h / 2.0));
        let (dx, dy, q) = (a - px, b - py, -v.rot.to_radians());
        a = (dx * q.cos() - dy * q.sin()) / if v.sx == 0.0 { 1.0 } else { v.sx } + px;
        b = (dx * q.sin() + dy * q.cos()) / if v.sy == 0.0 { 1.0 } else { v.sy } + py;
    }
    (a >= 0.0 && b >= 0.0 && a < w && b < h).then_some((a, b))
}
fn child_point(vm: &mut Vm, p: Ref, k: Ref, x: f32, y: f32) -> (f32, f32) { let (sx, sy) = { let v = vw(vm, p); (v.scx as f32, v.scy as f32) }; let v = vw(vm, k); let (px, py) = v.pivot.unwrap_or((v.w() as f32 / 2.0, v.h() as f32 / 2.0)); let (a, b) = (x + sx - v.l as f32 - v.tx, y + sy - v.t as f32 - v.ty); if v.sx != 1.0 || v.sy != 1.0 { ((a - px) / v.sx.max(0.01) + px, (b - py) / v.sy.max(0.01) + py) } else { (a, b) } }

/// Offer an event to a view and what is in it. `from_super` skips the app's own dispatchTouchEvent.
pub fn dispatch(vm: &mut Vm, v: Ref, e: Ref, from_super: bool) -> Result<bool, Stop> {
    if !from_super { if let Some(m) = vm.overrides(v, DISPATCH) { return Ok(vm.invoke(&m, &[v as u64, e as u64])? != 0) } }
    let action = vm.get(e, "action") as i32;
    let (x, y) = (gf(vm.get(e, "x")), gf(vm.get(e, "y")));
    let group = !vw(vm, v).kids.is_empty();
    if action == 0 { vw(vm, v).target = 0 }
    if group {
        let t = vw(vm, v).target;
        let stop = if action != 0 && t == 0 { true } else if vm.ui.touch.no_intercept && action != 0 { false } else if let Some(m) = vm.overrides(v, "onInterceptTouchEvent(Landroid/view/MotionEvent;)Z") { vm.invoke(&m, &[v as u64, e as u64])? != 0 } else { intercept(vm, v, e) };
        let send = |vm: &mut Vm, k: Ref, act: i32| -> Result<bool, Stop> { let p = child_point(vm, v, k, x, y); vm.set(e, "x", p.0.to_bits() as u64); vm.set(e, "y", p.1.to_bits() as u64); vm.set(e, "action", act as u64); let r = dispatch(vm, k, e, false); vm.set(e, "x", x.to_bits() as u64); vm.set(e, "y", y.to_bits() as u64); vm.set(e, "action", action as u64); r };
        if action == 0 && !stop {
            for k in order(vm, v).into_iter().rev() { if vw(vm, k).parent != v || local(vm, v, k, x, y).is_none() { continue } if send(vm, k, action)? { if vw(vm, k).parent == v { vw(vm, v).target = k } return Ok(true) } }
        } else if t != 0 {
            if stop { vw(vm, v).target = 0; send(vm, t, 3)?; vm.ui.touch.drag = v; return Ok(true) }
            if action == 1 || action == 3 { vw(vm, v).target = 0 }
            return send(vm, t, action);
        }
    }
    let l = listener(vm, v, "touch");
    if l != 0 && vw(vm, v).enabled && vm.call(l, "onTouch(Landroid/view/View;Landroid/view/MotionEvent;)Z", &[v as u64, e as u64])? != 0 { return Ok(true) }
    if let Some(m) = vm.overrides(v, "onTouchEvent(Landroid/view/MotionEvent;)Z") { return Ok(vm.invoke(&m, &[v as u64, e as u64])? != 0) }
    on_touch(vm, v, e)
}

/// Which way a view scrolls: across, down.
fn ways(vm: &mut Vm, v: Ref) -> (bool, bool) { match &vw(vm, v).kind { Kind::Scroll { across, .. } => (*across, !*across), Kind::List(l) => (l.across, !l.across), Kind::Pager { down, .. } => (!*down, *down), _ => (false, false) } }
fn can(vm: &mut Vm, v: Ref, dir: i32) -> bool {
    match vw(vm, v).kind {
        Kind::List(_) => list::can_scroll(vm, v, dir),
        Kind::Scroll { across, .. } => { let m = scroll_range(vm, v); let w = vw(vm, v); let (at, max) = if across { (w.scx, m.0) } else { (w.scy, m.1) }; if dir < 0 { at > 0 } else { at < max } }
        Kind::Pager { page, .. } => { if !vw(vm, v).enabled { return false } if dir < 0 { page > 0 } else { let n = list::page_count(vm, v); page + 1 < done(vm, n) } }
        _ => false,
    }
}
/// Does a scrolling view take a drag away from its child?
pub fn intercept(vm: &mut Vm, v: Ref, e: Ref) -> bool {
    let action = vm.get(e, "action") as i32;
    if let Kind::Drawer { open: true, .. } = vw(vm, v).kind { if action == 0 { let x = gf(vm.get(e, "x")) as i32; let out = !vw(vm, v).kids.clone().into_iter().any(|k| lp(vm, k).g > 0 && { let w = vw(vm, k); x >= w.l && x < w.r }); return out } }
    if base_is(vm, v, "SwipeRefreshLayout") { let k = &vm.ui.touch; if action == 2 && k.moved && k.now.1 - k.down.1 > (k.now.0 - k.down.0).abs() { let c = vw(vm, v).kids.first().copied().unwrap_or(0); return c == 0 || !inner_up(vm, c) } return false }
    let (h, d) = ways(vm, v);
    if !h && !d { return false }
    // Touching something that still moves stops it.
    if action == 0 { let moving = vm.ui.touch.flings.iter().any(|f| f.v == v && f.vx.hypot(f.vy) > 200.0); vm.ui.touch.stop(v); if moving { vm.ui.touch.drag = v } return moving }
    if action != 2 { return false }
    let k = &vm.ui.touch;
    if !k.moved { return false }
    let (dx, dy) = (k.now.0 - k.down.0, k.now.1 - k.down.1);
    let (main, cross) = if h { (dx, dy) } else { (dy, dx) };
    main.abs() > cross.abs() && can(vm, v, if main > 0.0 { -1 } else { 1 })
}
fn inner_up(vm: &mut Vm, v: Ref) -> bool { can(vm, v, -1) || vw(vm, v).kids.clone().into_iter().any(|k| ways(vm, k).1 && can(vm, k, -1)) }

/// What View.onTouchEvent does.
pub fn on_touch(vm: &mut Vm, v: Ref, e: Ref) -> Result<bool, Stop> {
    let action = vm.get(e, "action") as i32;
    let (x, y) = (gf(vm.get(e, "x")), gf(vm.get(e, "y")));
    let w = vw(vm, v);
    let (en, click_, long, focus, width, height, pad) = (w.enabled, w.click, w.long, w.focus, w.w() as f32, w.h() as f32, w.pad);
    if let Kind::Drawer { open: true, .. } = w.kind { if action == 1 { set_drawer(vm, v, false)? } return Ok(true) }
    if base_is(vm, v, "SwipeRefreshLayout") { if action == 1 { let k = &vm.ui.touch; if k.drag == v && k.now.1 - k.down.1 > 64.0 * vm.ui.density { let l = listener(vm, v, "refresh"); if l != 0 { vm.call(l, "onRefresh()V", &[])?; } } } return Ok(true) }
    // Seek bars and stars follow the finger.
    if let Kind::Bar(b) = &vw(vm, v).kind {
        let (seek, stars, min, max) = (b.seek, b.stars, b.min, b.max);
        if (!seek && stars == 0) || !en || (stars > 0 && !click_) { return Ok(click_) }
        let l = listener(vm, v, "seek");
        if action == 0 { vw(vm, v).pressed = true; if seek { vm.ui.touch.no_intercept = true; if l != 0 { vm.call(l, "onStartTrackingTouch(Landroid/widget/SeekBar;)V", &[v as u64])?; } } dirty(vm) }
        if action != 3 { let edge = if seek { 10.0 * vm.ui.density } else { 0.0 }; let (a, room) = (pad.0 as f32 + edge, width - pad.0 as f32 - pad.2 as f32 - 2.0 * edge); let f = ((x - a) / room.max(1.0)).clamp(0.0, 1.0); let n = min as f32 + f * (max - min) as f32; if seek || action == 1 { set_progress(vm, v, if stars > 0 { n.ceil() as i32 } else { n.round() as i32 }, true)? } }
        if action == 1 || action == 3 { vw(vm, v).pressed = false; dirty(vm); if seek && l != 0 { vm.call(l, "onStopTrackingTouch(Landroid/widget/SeekBar;)V", &[v as u64])?; } }
        return Ok(true);
    }
    let (h, d) = ways(vm, v);
    if h || d {
        let k = &vm.ui.touch;
        let (dx, dy) = (k.prev.0 - k.now.0, k.prev.1 - k.now.1);
        match action {
            0 => { vm.ui.touch.stop(v); if let Kind::List(_) = vw(vm, v).kind { if let Some((p, k)) = list::row_at(vm, v, x as i32, y as i32) { if !vw(vm, v).on.iter().any(|x| x.0 == "item" || x.0 == "itemlong") && list(vm, v).is_some_and(|l| l.choice == 0) { return Ok(true) } vm.ui.touch.row = Some((v, p, k)); vw(vm, k).pressed = true; dirty(vm); if listener(vm, v, "itemlong") != 0 { let t = now(vm); vm.ui.touch.hold = Some((t + 500, v)) } } } }
            2 => {
                if vm.ui.touch.drag != v && vm.ui.touch.moved { vm.ui.touch.drag = v; vm.ui.touch.no_intercept = false }
                if vm.ui.touch.drag == v { release_row(vm); if let Kind::Pager { drag, .. } = &mut vw(vm, v).kind { let _ = drag; page_drag(vm, v, if h { dx } else { dy }) } else { scroll_by(vm, v, if h { dx } else { 0.0 }, if d { dy } else { 0.0 })?; if list(vm, v).is_some() { list::scroll_state(vm, v, 1)? } } }
            }
            1 if vm.ui.touch.drag == v => { let (vx, vy) = speed(vm); if let Kind::Pager { .. } = vw(vm, v).kind { page_drop(vm, v, if h { -vx } else { -vy })? } else { fling(vm, v, if h { -vx } else { 0.0 }, if d { -vy } else { 0.0 }); if vm.ui.touch.flings.iter().all(|f| f.v != v) { list::scroll_state(vm, v, 0)? } } }
            1 => { let row = vm.ui.touch.row.take(); if let Some((l, p, k)) = row { vw(vm, k).pressed = false; dirty(vm); if l == v && !vm.ui.touch.held { list::item_click(vm, v, p, k, false)?; } } }
            _ => release_row(vm),
        }
        return Ok(true);
    }
    if let Some(t) = text(vm, v) {
        let (edit, links) = (t.edit, !t.edit && t.spans.iter().any(|s| s.click != 0));
        if edit && en {
            let i = char_at(vm, v, x, y);
            match action {
                0 => { let t = now(vm); vm.ui.touch.hold = Some((t + 500, v)) }
                2 => if vm.ui.touch.moved && vm.ui.focus == v && !vm.ui.touch.held { vm.ui.touch.no_intercept = true; if let Some(t) = text(vm, v) { t.cursor = i } dirty(vm) }
                1 => {
                    if vm.ui.touch.held { return Ok(true) }
                    let t = now(vm);
                    let double = t - vm.ui.touch.last_tap.0 < 300;
                    let (moved, down) = (vm.ui.touch.moved, vm.ui.touch.down);
                    vm.ui.touch.last_tap = (t, x, y);
                    let _ = down;
                    set_focus(vm, v)?;
                    if let Some(t) = text(vm, v) { if double { word(t, i) } else if !moved { t.cursor = i; t.anchor = i } }
                    dirty(vm);
                    let l = listener(vm, v, "click");
                    if l != 0 && !moved { click(vm, v)?; }
                    if base_is(vm, v, "AutoCompleteTextView") { list::open_suggestions(vm, v)? }
                }
                _ => {}
            }
            if action == 0 && vm.ui.focus == v { if let Some(t) = text(vm, v) { t.anchor = i; t.cursor = i } }
            return Ok(true);
        }
        if links { let i = char_at(vm, v, x, y); let s = text(vm, v).and_then(|t| t.spans.iter().find(|s| s.click != 0 && s.a <= i && i < s.b).map(|s| s.click)); if let Some(s) = s { if action == 1 && !vm.ui.touch.moved { vm.call(s, "onClick(Landroid/view/View;)V", &[v as u64])?; } return Ok(true) } }
    }
    if !(click_ || long) { return Ok(false) }
    if !en { return Ok(true) }
    match action {
        0 => { vw(vm, v).pressed = true; vm.ui.touch.pressed = v; if long || listener(vm, v, "long") != 0 { let t = now(vm); vm.ui.touch.hold = Some((t + 500, v)) } dirty(vm) }
        2 => { let s = 8.0 * vm.ui.density; if x < -s || y < -s || x > width + s || y > height + s { if vw(vm, v).pressed { vw(vm, v).pressed = false; vm.ui.touch.hold = None; dirty(vm) } } }
        1 => { let on = std::mem::replace(&mut vw(vm, v).pressed, false); dirty(vm); vm.ui.touch.pressed = 0; if on && !vm.ui.touch.held { if focus && matches!(vw(vm, v).kind, Kind::Text(ref t) if t.edit) { set_focus(vm, v)?; } click(vm, v)?; } }
        _ => { vw(vm, v).pressed = false; vm.ui.touch.pressed = 0; vm.ui.touch.hold = None; dirty(vm) }
    }
    Ok(true)
}
fn word(t: &mut Text, i: usize) { let n = t.s.len(); let ok = |c: char| c.is_alphanumeric() || c == '_'; let (mut a, mut b) = (i.min(n), i.min(n)); while a > 0 && ok(t.s[a - 1]) { a -= 1 } while b < n && ok(t.s[b]) { b += 1 } t.anchor = a; t.cursor = b }
fn release_row(vm: &mut Vm) { vm.ui.touch.hold = None; if let Some((_, _, k)) = vm.ui.touch.row.take() { vw(vm, k).pressed = false; dirty(vm) } }
/// How fast the finger was at the end, in pixels a second.
fn speed(vm: &Vm) -> (f32, f32) { let t = &vm.ui.touch.trail; let Some(l) = t.last() else { return (0.0, 0.0) }; let n = now(vm); if n - l.0 > 60 { return (0.0, 0.0) } let Some(f) = t.iter().find(|p| l.0 - p.0 <= 100) else { return (0.0, 0.0) }; let dt = (l.0 - f.0).max(1) as f32 / 1000.0; if l.0 - f.0 < 8 { return (0.0, 0.0) } ((l.1 - f.1) / dt, (l.2 - f.2) / dt) }
pub fn set_drawer(vm: &mut Vm, v: Ref, on_: bool) -> Done { if let Kind::Drawer { open, .. } = &mut vw(vm, v).kind { if *open == on_ { return Ok(()) } *open = on_ } relayout(vm); let l = listener(vm, v, "drawer"); if l != 0 { let k = vw(vm, v).kids.last().copied().unwrap_or(0); vm.call(l, if on_ { "onDrawerOpened(Landroid/view/View;)V" } else { "onDrawerClosed(Landroid/view/View;)V" }, &[k as u64])?; } Ok(()) }

// ---- long presses ------------------------------------------------------------------------------

pub fn long_click(vm: &mut Vm, v: Ref) -> Result<bool, Stop> {
    let l = listener(vm, v, "long");
    if l != 0 && vm.call(l, "onLongClick(Landroid/view/View;)Z", &[v as u64])? != 0 { return Ok(true) }
    if vw(vm, v).on.iter().any(|x| x.0 == "context") { return dialog::context_menu(vm, v) }
    Ok(false)
}
/// Things that happen by the clock: long presses, flings, pages coming to rest.
pub fn tick(vm: &mut Vm) {
    let t = now(vm);
    if let Some((at, v)) = vm.ui.touch.hold { if t >= at {
        vm.ui.touch.hold = None;
        let row = vm.ui.touch.row;
        let r = (|| -> Result<bool, Stop> {
            if let Some((l, p, k)) = row { if l == v { return list::item_click(vm, l, p, k, true) } }
            if text(vm, v).is_some_and(|t| t.edit) { let n = vm.ui.touch.now; let o_ = origin(vm, v); let i = char_at(vm, v, n.0 - o_.0 as f32, n.1 - o_.1 as f32); set_focus(vm, v)?; if let Some(t) = text(vm, v) { word(t, i) } dirty(vm); return Ok(true) }
            if vm.overrides(v, "performLongClick()Z").is_some() { Ok(vm.call(v, "performLongClick()Z", &[])? != 0) } else { long_click(vm, v) }
        })();
        if done(vm, r) { vm.ui.touch.held = true; vw(vm, v).pressed = false; dirty(vm) }
    } }
    let fs = std::mem::take(&mut vm.ui.touch.flings);
    let den = vm.ui.density;
    for mut f in fs {
        if !is_view(vm, f.v) || !vw(vm, f.v).attached { continue }
        let dt = (t - f.at).clamp(0, 64) as f32 / 1000.0;
        if dt <= 0.0 { vm.ui.touch.flings.push(f); continue }
        f.at = t;
        let r = scroll_by(vm, f.v, f.vx * dt, f.vy * dt);
        let moved = done(vm, r);
        let k = 0.12f32.powf(dt);
        f.vx *= k;
        f.vy *= k;
        if moved && f.vx.hypot(f.vy) > 30.0 * den { vm.ui.touch.flings.push(f) } else { let r = list::scroll_state(vm, f.v, 0); done(vm, r) }
    }
    let ps = std::mem::take(&mut vm.ui.touch.pager);
    for v in ps { if let Kind::Pager { drag, .. } = &mut vw(vm, v).kind { *drag *= 0.72; if drag.abs() < 1.0 { *drag = 0.0 } else { vm.ui.touch.pager.push(v) } relayout(vm) } }
}

// ---- scrolling ---------------------------------------------------------------------------------

fn scroll_by(vm: &mut Vm, v: Ref, dx: f32, dy: f32) -> Result<bool, Stop> {
    let round = |f: f32| if f.abs() < 1.0 && f != 0.0 { f.signum() as i32 } else { f.round() as i32 };
    match vw(vm, v).kind {
        Kind::List(ref l) => { let d = if l.across { if dx != 0.0 { dx } else { dy } } else { dy }; let r = list::scroll(vm, v, round(d))?; Ok(r) }
        Kind::Scroll { across, .. } => { let (x, y) = { let w = vw(vm, v); (w.scx, w.scy) }; let (nx, ny) = if across { (x + round(if dx != 0.0 { dx } else { dy }), y) } else { (x, y + round(dy)) }; scroll_to(vm, v, nx, ny)?; let w = vw(vm, v); Ok((w.scx, w.scy) != (x, y)) }
        Kind::Text(ref t) if t.edit && !t.single => { let th = { let w = vw(vm, v); let (ww, hh, p) = (w.w(), w.h(), w.pad); let Kind::Text(t) = &mut w.kind else { return Ok(false) }; let l = t.layout((ww - p.0 - p.2).max(1)); (l.v.len() as f32 * l.lh) as i32 - (hh - p.1 - p.3) }; let Some(t) = text(vm, v) else { return Ok(false) }; let old = t.scroll; t.scroll = (old + round(dy)).clamp(0, th.max(0)); let m = t.scroll != old; if m { dirty(vm) } Ok(m) }
        _ => Ok(false),
    }
}
pub fn scroll_to(vm: &mut Vm, v: Ref, x: i32, y: i32) -> Done {
    let (ox, oy) = { let w = vw(vm, v); (w.scx, w.scy) };
    let w = vw(vm, v);
    (w.scx, w.scy) = (x, y);
    if matches!(w.kind, Kind::Scroll { .. }) && !w.fresh && !vm.ui.relayout { clamp_scroll(vm, v) }
    let (nx, ny) = { let w = vw(vm, v); (w.scx, w.scy) };
    if (nx, ny) == (ox, oy) { return Ok(()) }
    dirty(vm);
    let a = [nx, ny, ox, oy].map(|x| x as u32 as u64);
    if vm.overrides(v, "onScrollChanged(IIII)V").is_some() { vm.call(v, "onScrollChanged(IIII)V", &a)?; }
    let l = listener(vm, v, "scrollchange");
    if l != 0 { let s = if vm.is(l, "androidx/core/widget/NestedScrollView$OnScrollChangeListener") { "onScrollChange(Landroidx/core/widget/NestedScrollView;IIII)V" } else { "onScrollChange(Landroid/view/View;IIII)V" }; vm.call(l, s, &[v as u64, a[0], a[1], a[2], a[3]])?; }
    Ok(())
}
/// Keep scrolling by itself, at so many pixels a second.
pub fn fling(vm: &mut Vm, v: Ref, vx: f32, vy: f32) { let max = 8000.0 * vm.ui.density; let (vx, vy) = (vx.clamp(-max, max), vy.clamp(-max, max)); vm.ui.touch.stop(v); if vx.hypot(vy) > 50.0 * vm.ui.density { let at = now(vm); vm.ui.touch.flings.push(Fling { v, vx, vy, at }) } }
fn page_drag(vm: &mut Vm, v: Ref, d: f32) { let (back, on_) = (can(vm, v, -1), can(vm, v, 1)); if let Kind::Pager { drag, .. } = &mut vw(vm, v).kind { *drag = (*drag + d).clamp(if back { f32::MIN } else { 0.0 }, if on_ { f32::MAX } else { 0.0 }) } relayout(vm) }
fn page_drop(vm: &mut Vm, v: Ref, speed: f32) -> Done {
    let (page, drag, down) = match vw(vm, v).kind { Kind::Pager { page, drag, down, .. } => (page, drag, down), _ => return Ok(()) };
    let size = { let w = vw(vm, v); if down { w.h() } else { w.w() } } as f32;
    let fast = 400.0 * vm.ui.density;
    let n = page + if speed > fast || drag > size / 2.0 { 1 } else if speed < -fast || drag < -size / 2.0 { -1 } else { 0 };
    list::set_page(vm, v, n, true)?;
    if let Kind::Pager { page: p, drag: d, .. } = &mut vw(vm, v).kind { *d = drag - (*p - page) as f32 * size }
    vm.ui.touch.pager.retain(|x| *x != v);
    vm.ui.touch.pager.push(v);
    Ok(())
}
/// Scroll whatever contains a view so that the view can be seen.
pub fn reveal(vm: &mut Vm, v: Ref) {
    let mut k = v;
    let (mut t, mut b, mut l, mut r_) = { let w = vw(vm, v); (0, w.h(), 0, w.w()) };
    while k != 0 {
        let p = vw(vm, k).parent;
        if p == 0 { break }
        let w = vw(vm, k);
        t += w.t; b += w.t; l += w.l; r_ += w.l;
        let w = vw(vm, p);
        let (ph, pw, sx, sy) = (w.h(), w.w(), w.scx, w.scy);
        match w.kind {
            Kind::Scroll { across, .. } => { let n = if across { if l < sx { l } else if r_ > sx + pw { r_ - pw } else { sx } } else if t < sy { t } else if b > sy + ph { b - ph } else { sy }; let res = if across { scroll_to(vm, p, n, sy) } else { scroll_to(vm, p, sx, n) }; done(vm, res) }
            Kind::List(_) => { let res = list::show_row(vm, p, k); done(vm, res) }
            _ => {}
        }
        let w = vw(vm, p);
        let (sx, sy) = (w.scx, w.scy);
        t -= sy; b -= sy; l -= sx; r_ -= sx;
        k = p;
    }
}

// ---- keys --------------------------------------------------------------------------------------

pub const BACK: i32 = 4;
const KEY: &str = "dispatchKeyEvent(Landroid/view/KeyEvent;)Z";
/// A key from the host, as an Android key code.
pub fn key(vm: &mut Vm, code: i32, down: bool, meta: i32) {
    let Some(w) = vm.ui.windows.iter().rev().find(|w| w.root != 0 && (w.keys || (code == BACK && w.cancel))) else { return };
    let (root, owner, cancel) = (w.root, w.owner, w.cancel);
    if (19..=23).contains(&code) || code == 61 || code == 66 { if down && !vm.ui.keys { vm.ui.keys = true; dirty(vm) } }
    let e = key_event(vm, if down { 0 } else { 1 }, code, meta);
    let r = (|| -> Done {
        let used = if owner != 0 && vm.overrides(owner, KEY).is_some() { vm.call(owner, KEY, &[e as u64])? != 0 } else { window_key(vm, root, owner, e)? };
        if !used && down { let dir = match code { 19 => 33, 20 => 130, 21 => 17, 22 => 66, 61 => if meta & 1 != 0 { 1 } else { 2 }, _ => 0 }; if dir != 0 { move_focus(vm, root, dir)? } }
        if !used && !down && code == BACK { if cancel { dialog::cancel_window(vm, root, owner)? } }
        Ok(())
    })();
    done(vm, r)
}
pub fn key_event(vm: &mut Vm, action: i32, code: i32, meta: i32) -> Ref { let e = vm.new("android/view/KeyEvent", Data::None); let t = now(vm); for (n, v) in [("action", action as u64), ("code", code as u64), ("meta", meta as u64), ("time", t as u64)] { vm.set(e, n, v) } e }
/// The way of a key through a window: the focused view first, then the activity.
pub fn window_key(vm: &mut Vm, root: Ref, owner: Ref, e: Ref) -> Result<bool, Stop> {
    let (code, up) = (vm.get(e, "code") as i32, vm.get(e, "action") == 1);
    if root != 0 && vm.ui.focus != 0 && inside(vm, vm.ui.focus, root) && send_key(vm, root, e)? { return Ok(true) }
    if owner == 0 { return Ok(false) }
    let s = if up { "onKeyUp(ILandroid/view/KeyEvent;)Z" } else { "onKeyDown(ILandroid/view/KeyEvent;)Z" };
    if dialog::key_listener(vm, owner, code, e)? { return Ok(true) }
    Ok(vm.call(owner, s, &[code as u64, e as u64])? != 0)
}
fn send_key(vm: &mut Vm, v: Ref, e: Ref) -> Result<bool, Stop> { if let Some(m) = vm.overrides(v, KEY) { Ok(vm.invoke(&m, &[v as u64, e as u64])? != 0) } else { view_key(vm, v, e) } }
/// What View.dispatchKeyEvent does.
pub fn view_key(vm: &mut Vm, v: Ref, e: Ref) -> Result<bool, Stop> {
    let f = vm.ui.focus;
    if v != f && f != 0 && inside(vm, f, v) { let mut k = f; while vw(vm, k).parent != v { k = vw(vm, k).parent } return send_key(vm, k, e) }
    let (code, up) = (vm.get(e, "code"), vm.get(e, "action") == 1);
    let l = listener(vm, v, "key");
    if l != 0 && vw(vm, v).enabled && vm.call(l, "onKey(Landroid/view/View;ILandroid/view/KeyEvent;)Z", &[v as u64, code, e as u64])? != 0 { return Ok(true) }
    let s = if up { "onKeyUp(ILandroid/view/KeyEvent;)Z" } else { "onKeyDown(ILandroid/view/KeyEvent;)Z" };
    if vm.overrides(v, s).is_some() { return Ok(vm.call(v, s, &[code, e as u64])? != 0) }
    key_with(vm, v, code as i32, !up, vm.get(e, "meta") as i32)
}
pub fn key_default(vm: &mut Vm, v: Ref, code: i32, down: bool) -> Result<bool, Stop> { key_with(vm, v, code, down, 0) }
fn key_with(vm: &mut Vm, v: Ref, code: i32, down: bool, meta: i32) -> Result<bool, Stop> {
    let ok = matches!(code, 23 | 66 | 160);
    if text(vm, v).is_some_and(|t| t.edit) {
        if !down { return Ok(ok || matches!(code, 67 | 112)) }
        let shift = meta & 1 != 0;
        let t = text(vm, v).unwrap();
        let (n, c, single) = (t.s.len(), t.cursor, t.single);
        let line = |t: &Text, c: usize| (t.s[..c].iter().rposition(|x| *x == '\n').map_or(0, |i| i + 1), t.s[c..].iter().position(|x| *x == '\n').map_or(t.s.len(), |i| c + i));
        let (a, b) = line(t, c.min(n));
        let to = match code {
            21 if c > 0 || shift => c.saturating_sub(1), 22 if c < n || shift => (c + 1).min(n), 122 => a, 123 => b,
            19 if !single && a > 0 => { let (pa, pb) = line(t, a - 1); (pa + c - a).min(pb) } 20 if !single && b < n => { let (na, nb) = line(t, b + 1); (na + c - a).min(nb) }
            67 => { type_text(vm, v, "", 1, 0)?; return Ok(true) } 112 => { type_text(vm, v, "", 0, 1)?; return Ok(true) }
            66 | 160 => { if single { editor_action(vm, v, 0)? } else { type_text(vm, v, "\n", 0, 0)? } return Ok(true) }
            _ => return Ok(false),
        };
        t.cursor = to;
        if !shift { t.anchor = to }
        dirty(vm);
        return Ok(true);
    }
    match &vw(vm, v).kind {
        Kind::Bar(b) if b.seek && matches!(code, 21 | 22) => { let (s, n) = (((b.max - b.min) / 20).max(1), b.val); if down { set_progress(vm, v, if code == 21 { n - s } else { n + s }, true)? } return Ok(true) }
        Kind::List(l) if !l.recycler && (matches!(code, 19 | 20) || ok) => {
            let (sel, n, first) = (l.sel, l.count + (l.heads.len() + l.feet.len()) as i32, l.first);
            let cols = l.columns.max(1);
            if ok { if !down { if let Some((p, k, _)) = list(vm, v).and_then(|l| l.shown.iter().find(|x| x.0 == sel).copied()) { list::item_click(vm, v, p, k, false)?; } } return Ok(true) }
            let to = if sel < 0 { first } else if code == 19 { sel - cols } else { sel + cols };
            if to < 0 || to >= n { return Ok(false) }
            if down { if let Some(l) = list(vm, v) { l.sel = to } if let Some((_, k, _)) = list(vm, v).and_then(|l| l.shown.iter().find(|x| x.0 == to).copied()) { list::show_row(vm, v, k)? } else { list::go_to(vm, v, to, 0) } dirty(vm) }
            return Ok(true);
        }
        _ => {}
    }
    if ok && vw(vm, v).click && vw(vm, v).enabled {
        if down { vw(vm, v).pressed = true } else if std::mem::replace(&mut vw(vm, v).pressed, false) { click(vm, v)?; }
        dirty(vm);
        return Ok(true);
    }
    Ok(false)
}
/// Text typed on the host's keyboard.
pub fn type_in(vm: &mut Vm, s: &str) {
    let f = vm.ui.focus;
    if f != 0 && text(vm, f).is_some_and(|t| t.edit) { let r = type_text(vm, f, s, 0, 0); done(vm, r); if base_is(vm, f, "AutoCompleteTextView") { let r = list::open_suggestions(vm, f); done(vm, r) } return }
    for c in s.chars() { let k = match c.to_ascii_lowercase() { '0'..='9' => c as i32 - 48 + 7, 'a'..='z' => c.to_ascii_lowercase() as i32 - 97 + 29, ' ' => 62, _ => continue }; key(vm, k, true, 0); key(vm, k, false, 0) }
}
/// Copy (0), cut (1), paste (2) or select all (3).
pub fn edit_command(vm: &mut Vm, what: u8) {
    let f = vm.ui.focus;
    if f == 0 || !text(vm, f).is_some_and(|t| t.edit) { return }
    let r = match what { 3 => { if let Some(t) = text(vm, f) { t.anchor = 0; t.cursor = t.s.len() } dirty(vm); Ok(()) } 2 => { let s = vm.ui.clip.clone().unwrap_or_default(); type_text(vm, f, &s, 0, 0) } _ => { let s = selected(vm, f); if s.is_empty() { return } vm.ui.clip = Some(s); if what == 1 { type_text(vm, f, "", 0, 0) } else { Ok(()) } } };
    done(vm, r)
}
pub fn editor_action(vm: &mut Vm, v: Ref, id: i32) -> Done {
    let ime = text(vm, v).map_or(0, |t| t.ime & 255);
    let id = if id != 0 { id } else if ime > 1 { ime } else if next_focus(vm, v, 130) != 0 { 5 } else { 6 };
    let l = listener(vm, v, "editor");
    if l != 0 && vm.call(l, "onEditorAction(Landroid/widget/TextView;ILandroid/view/KeyEvent;)Z", &[v as u64, id as u64, 0])? != 0 { return Ok(()) }
    match id { 5 => { let n = next_focus(vm, v, 130); if n != 0 { set_focus(vm, n)?; } } 7 => { let n = next_focus(vm, v, 33); if n != 0 { set_focus(vm, n)?; } } _ => {} }
    Ok(())
}

// ---- the focus ---------------------------------------------------------------------------------

/// Everything in a view that can have the focus.
pub fn focusables(vm: &mut Vm, v: Ref) -> Vec<Ref> {
    let mut o = vec![];
    fn go(vm: &mut Vm, v: Ref, o: &mut Vec<Ref>) {
        let w = vw(vm, v);
        if w.vis != 0 || (w.w() == 0 && !w.fresh) { return }
        let old_list = matches!(&w.kind, Kind::List(l) if !l.recycler && l.adapter != 0);
        if (w.focus || w.click || old_list) && w.enabled && !matches!(w.kind, Kind::Scroll { .. }) { o.push(v) }
        if old_list { return }
        // A drawer that is shut hides what is in it.
        let shut = matches!(w.kind, Kind::Drawer { open: false, .. });
        for k in w.kids.clone() { if !(shut && lp(vm, k).g > 0) { go(vm, k, o) } }
    }
    if v != 0 { go(vm, v, &mut o) }
    o
}
pub fn first_focus(vm: &mut Vm, v: Ref) -> Ref { focusables(vm, v).first().copied().unwrap_or(0) }
fn area(vm: &mut Vm, v: Ref) -> R4 { let p = origin(vm, v); let w = vw(vm, v); (p.0, p.1, p.0 + w.w(), p.1 + w.h()) }
/// The nearest view in a direction: 17 left, 33 up, 66 right, 130 down, 1 back, 2 on.
pub fn next_focus(vm: &mut Vm, from: Ref, dir: i32) -> Ref {
    let top = if from != 0 { root(vm, from) } else { vm.ui.windows.last().map_or(0, |w| w.root) };
    let all = focusables(vm, top);
    if from == 0 { return all.first().copied().unwrap_or(0) }
    if dir < 3 { let n = all.len(); if n == 0 { return 0 } let i = all.iter().position(|x| *x == from).unwrap_or(0); return all[if dir == 2 { (i + 1) % n } else { (i + n - 1) % n }] }
    let a = area(vm, from);
    let turn = |b: R4| match dir { 17 => (-b.2, b.1, -b.0, b.3), 33 => (-b.3, b.0, -b.1, b.2), 130 => (b.1, b.0, b.3, b.2), _ => b };
    let a = turn(a);
    let mut best = (i64::MAX, 0);
    for v in all {
        if v == from || inside(vm, from, v) { continue }
        let b = turn(area(vm, v));
        if !(b.0 > a.0 && b.2 > a.2 || b.0 >= a.2) { continue }
        let gap = (b.0 - a.2).max(0) as i64;
        let side = ((b.1 + b.3) - (a.1 + a.3)).abs() as i64 / 2;
        let beam = b.1 < a.3 && b.3 > a.1;
        let s = 13 * gap * gap + side * side + if beam { 0 } else { 1 << 40 };
        if s < best.0 { best = (s, v) }
    }
    best.1
}
fn move_focus(vm: &mut Vm, root_: Ref, dir: i32) -> Done {
    let f = vm.ui.focus;
    if f == 0 || !inside(vm, f, root_) { let v = first_focus(vm, root_); if v != 0 { set_focus(vm, v)?; } return Ok(()) }
    // A list first shows more of itself.
    let mut p = vw(vm, f).parent;
    let mut n = next_focus(vm, f, dir);
    while p != 0 {
        let (h, d) = ways(vm, p);
        let along = (h && matches!(dir, 17 | 66)) || (d && matches!(dir, 33 | 130));
        let way = if matches!(dir, 17 | 33) { -1 } else { 1 };
        if along && (n == 0 || !inside(vm, n, p)) && can(vm, p, way) {
            let w = vw(vm, f);
            let s = (if h { w.w() } else { w.h() } as f32 + 16.0 * vm.ui.density) * way as f32;
            scroll_by(vm, p, if h { s } else { 0.0 }, if d { s } else { 0.0 })?;
            n = next_focus(vm, f, dir);
            if n == 0 || !inside(vm, n, p) { return Ok(()) }
        }
        p = vw(vm, p).parent;
    }
    if n != 0 { set_focus(vm, n)?; }
    Ok(())
}

// ---- classes -----------------------------------------------------------------------------------

struct Track { v: Vec<(i64, f32, f32)>, vx: f32, vy: f32 }
fn track(vm: &mut Vm, t: u64) -> &mut Track { let d = vm.dm(r(t)); if !matches!(d, Data::Any(_)) { *d = Data::Any(Box::new(Track { v: vec![], vx: 0.0, vy: 0.0 })) } match d { Data::Any(a) => a.downcast_mut().unwrap(), _ => unreachable!() } }
fn copy_event(vm: &mut Vm, e: Ref) -> Ref { let n = vm.new("android/view/MotionEvent", Data::None); for f in ["action", "x", "y", "rx", "ry", "time", "down"] { let v = vm.get(e, f); vm.set(n, f, v) } n }

const SINGLE: &str = "(Landroid/view/MotionEvent;)Z";
/// Tell gestures apart and tell the app about them.
fn gesture(vm: &mut Vm, me: Ref, e: Ref) -> R {
    let l = r(vm.get(me, "l"));
    let slop = 8.0 * vm.ui.density;
    let (x, y, t) = (gf(vm.get(e, "x")), gf(vm.get(e, "y")), vm.get(e, "time") as i64);
    let tap = r(vm.get(me, "tap"));
    let ask = |vm: &mut Vm, n: &str| -> Result<bool, Stop> { Ok(vm.call(l, &format!("{n}{SINGLE}"), &[e as u64])? != 0) };
    let mut used = false;
    match vm.get(e, "action") {
        0 => {
            let n = copy_event(vm, e);
            let twice = tap != 0 && t - vm.get(me, "last") as i64 <= 300;
            for (f, v) in [("first", n as u64), ("px", x.to_bits() as u64), ("py", y.to_bits() as u64), ("moved", 0), ("twice", twice as u64), ("trail", 0)] { vm.set(me, f, v) }
            let tr = vm.new("android/view/VelocityTracker", Data::None);
            vm.set(me, "trail", tr as u64);
            track(vm, tr as u64).v.push((t, x, y));
            if twice { used |= ask(vm, "onDoubleTap")? }
            used |= ask(vm, "onDown")?;
            // Holding still for half a second.
            let h = vm.new("azz/Hold", Data::None);
            vm.set(h, "g", me as u64);
            vm.set(h, "e", n as u64);
            app::post(vm, 0, 0, h, 500);
        }
        2 => {
            let f = r(vm.get(me, "first"));
            if f == 0 { return z(false) }
            let tr = vm.get(me, "trail");
            track(vm, tr).v.push((t, x, y));
            let far = (x - gf(vm.get(f, "x"))).hypot(y - gf(vm.get(f, "y"))) > slop;
            if far || vm.get(me, "moved") != 0 { vm.set(me, "moved", 1); let (dx, dy) = (gf(vm.get(me, "px")) - x, gf(vm.get(me, "py")) - y); if dx != 0.0 || dy != 0.0 { used |= vm.call(l, "onScroll(Landroid/view/MotionEvent;Landroid/view/MotionEvent;FF)Z", &[f as u64, e as u64, dx.to_bits() as u64, dy.to_bits() as u64])? != 0 } vm.set(me, "px", x.to_bits() as u64); vm.set(me, "py", y.to_bits() as u64) }
        }
        1 => {
            let f = r(vm.get(me, "first"));
            if f == 0 { return z(false) }
            vm.set(me, "first", 0);
            if vm.get(me, "moved") != 0 {
                let tr = vm.get(me, "trail");
                track(vm, tr).v.push((t, x, y));
                let (vx, vy) = velocity(track(vm, tr), 1000.0);
                if vx.hypot(vy) > 50.0 * vm.ui.density { used |= vm.call(l, "onFling(Landroid/view/MotionEvent;Landroid/view/MotionEvent;FF)Z", &[f as u64, e as u64, vx.to_bits() as u64, vy.to_bits() as u64])? != 0 }
            } else if vm.get(me, "held") == 0 {
                used |= ask(vm, "onSingleTapUp")?;
                if vm.get(me, "twice") == 0 { let c = copy_event(vm, e); let s = vm.new("azz/Tap", Data::None); vm.set(s, "g", me as u64); vm.set(s, "e", c as u64); vm.set(me, "tap", s as u64); vm.set(me, "last", t as u64); app::post(vm, 0, 0, s, 300) } else { vm.set(me, "tap", 0) }
            }
            vm.set(me, "held", 0);
        }
        3 => vm.set(me, "first", 0),
        _ => {}
    }
    z(used)
}
fn velocity(t: &mut Track, unit: f32) -> (f32, f32) { let Some(l) = t.v.last().copied() else { return (0.0, 0.0) }; let Some(f) = t.v.iter().find(|p| l.0 - p.0 <= 100).copied() else { return (0.0, 0.0) }; let dt = (l.0 - f.0) as f32; if dt < 5.0 { return (0.0, 0.0) } (t.vx, t.vy) = ((l.1 - f.1) / dt * unit, (l.2 - f.2) / dt * unit); (t.vx, t.vy) }

pub fn register(g: &mut Registry) {
    let ob = "java/lang/Object";
    let get: fn(&mut Vm, &[u64], &Method) -> R = |vm, a, _| Ok(vm.get(r(a[0]), "action"));
    g.def("android/view/InputEvent", ob, "", "", &[("getDeviceId", |_, _, _| i(0)), ("getSource", |_, _, _| i(0x1002)), ("getDevice", |_, _, _| NOTHING)]);
    g.def("android/view/MotionEvent", "android/view/InputEvent", "", "action x y rx ry time down", &[
        ("getAction", get), ("getActionMasked", get), ("getActionIndex", |_, _, _| i(0)), ("getPointerCount", |_, _, _| i(1)), ("getPointerId", |_, _, _| i(0)), ("findPointerIndex", |_, a, _| i(if a[1] == 0 { 0 } else { -1 })),
        ("getX", |vm, a, _| Ok(vm.get(r(a[0]), "x"))), ("getY", |vm, a, _| Ok(vm.get(r(a[0]), "y"))), ("getRawX", |vm, a, _| Ok(vm.get(r(a[0]), "rx"))), ("getRawY", |vm, a, _| Ok(vm.get(r(a[0]), "ry"))), ("getEventTime", |vm, a, _| Ok(vm.get(r(a[0]), "time"))), ("getDownTime", |vm, a, _| Ok(vm.get(r(a[0]), "down"))), ("getPressure", |_, _, _| fl(1.0)), ("getSize", |_, _, _| fl(0.1)), ("getHistorySize", |_, _, _| i(0)), ("getEdgeFlags", |_, _, _| i(0)), ("getButtonState", |_, _, _| i(0)), ("getToolType", |_, _, _| i(1)),
        ("offsetLocation", |vm, a, _| { let e = r(a[0]); for (f, d) in [("x", a[1]), ("y", a[2])] { let v = gf(vm.get(e, f)) + gf(d); vm.set(e, f, v.to_bits() as u64) } NOTHING }), ("setLocation", |vm, a, _| { vm.set(r(a[0]), "x", a[1]); vm.set(r(a[0]), "y", a[2]); NOTHING }), ("setAction", |vm, a, _| { vm.set(r(a[0]), "action", a[1]); NOTHING }), ("recycle", |_, _, _| NOTHING),
        ("obtain", |vm, a, m| { if m.argc() == 1 { return o(copy_event(vm, r(a[0]))) } let e = vm.new("android/view/MotionEvent", Data::None); let k = if m.p(3) == "F" { 3 } else { 4 }; set_event(vm, e, a[2] as i32, gf(a[k]), gf(a[k + 1]), (gf(a[k]), gf(a[k + 1])), a[1] as i64, a[0] as i64); o(e) }), ("obtainNoHistory", |vm, a, _| o(copy_event(vm, r(a[0])))), ("actionToString", |vm, a, _| { let s = ["ACTION_DOWN", "ACTION_UP", "ACTION_MOVE", "ACTION_CANCEL"].get(a[0] as usize).copied().unwrap_or("ACTION_OTHER"); o(vm.str(s)) }),
    ]);
    g.def("android/view/KeyEvent", "android/view/InputEvent", "", "action code meta time", &[
        ("<init>", |vm, a, m| { let (x, y) = if m.argc() == 2 { (a[1], a[2]) } else { (a[3], a[4]) }; vm.set(r(a[0]), "action", x); vm.set(r(a[0]), "code", y); NOTHING }), ("getAction", get), ("getKeyCode", |vm, a, _| Ok(vm.get(r(a[0]), "code"))), ("getMetaState", |vm, a, _| Ok(vm.get(r(a[0]), "meta"))), ("getRepeatCount", |_, _, _| i(0)), ("getEventTime", |vm, a, _| Ok(vm.get(r(a[0]), "time"))), ("getDownTime", |vm, a, _| Ok(vm.get(r(a[0]), "time"))), ("getFlags", |_, _, _| i(0)), ("getScanCode", |_, _, _| i(0)), ("isShiftPressed", |vm, a, _| z(vm.get(r(a[0]), "meta") & 1 != 0)), ("isCtrlPressed", |vm, a, _| z(vm.get(r(a[0]), "meta") & 0x1000 != 0)), ("isAltPressed", |vm, a, _| z(vm.get(r(a[0]), "meta") & 2 != 0)), ("isLongPress", |_, _, _| z(false)), ("isCanceled", |_, _, _| z(false)), ("isTracking", |_, _, _| z(true)), ("startTracking", |_, _, _| NOTHING),
        ("getUnicodeChar", |vm, a, _| i(match vm.get(r(a[0]), "code") as i32 { c @ 7..=16 => c - 7 + 48, c @ 29..=54 => c - 29 + if vm.get(r(a[0]), "meta") & 1 != 0 { 65 } else { 97 }, 62 => 32, 66 => 10, _ => 0 })), ("keyCodeToString", |vm, a, _| { let s = format!("KEYCODE_{}", a[0] as i32); o(vm.str(&s)) }),
    ]);
    g.iface("android/view/KeyEvent$Callback", "", &[]);
    for n in ["android/view/View$OnClickListener", "android/view/View$OnLongClickListener", "android/view/View$OnTouchListener", "android/view/View$OnKeyListener", "android/view/View$OnFocusChangeListener", "android/view/View$OnLayoutChangeListener", "android/view/View$OnAttachStateChangeListener", "android/view/View$OnScrollChangeListener", "androidx/core/widget/NestedScrollView$OnScrollChangeListener", "android/view/GestureDetector$OnGestureListener", "android/view/GestureDetector$OnDoubleTapListener", "android/view/ScaleGestureDetector$OnScaleGestureListener", "android/widget/TextView$OnEditorActionListener", "android/widget/CompoundButton$OnCheckedChangeListener", "android/widget/RadioGroup$OnCheckedChangeListener", "android/widget/SeekBar$OnSeekBarChangeListener"] { g.iface(n, "", &[]) }
    let no: Native = |_, _, _| z(false);
    g.def("android/view/GestureDetector$SimpleOnGestureListener", ob, "android/view/GestureDetector$OnGestureListener android/view/GestureDetector$OnDoubleTapListener", "", &[("onDown", no), ("onShowPress", no), ("onSingleTapUp", no), ("onScroll", no), ("onLongPress", no), ("onFling", no), ("onSingleTapConfirmed", no), ("onDoubleTap", no), ("onDoubleTapEvent", no)]);
    let ges: &[(&'static str, Native)] = &[("<init>", |vm, a, m| { let k = (1..=m.argc()).find(|k| m.p(k - 1).contains("Listener")).unwrap_or(2); vm.set(r(a[0]), "l", a[k]); NOTHING }), ("onTouchEvent", |vm, a, _| gesture(vm, r(a[0]), r(a[1]))), ("setIsLongpressEnabled", |_, _, _| NOTHING), ("setOnDoubleTapListener", |_, _, _| NOTHING), ("isLongpressEnabled", |_, _, _| z(true))];
    g.def("android/view/GestureDetector", ob, "", "l first px py moved twice trail tap last held", ges);
    g.def("androidx/core/view/GestureDetectorCompat", ob, "", "l first px py moved twice trail tap last held", ges);
    g.def("azz/Tap", ob, "java/lang/Runnable", "g e", &[("run", |vm, a, _| { let g = r(vm.get(r(a[0]), "g")); if vm.get(g, "tap") != a[0] || vm.get(g, "first") != 0 { return NOTHING } vm.set(g, "tap", 0); let (l, e) = (r(vm.get(g, "l")), vm.get(r(a[0]), "e")); if vm.is(l, "android/view/GestureDetector$OnDoubleTapListener") { vm.call(l, "onSingleTapConfirmed(Landroid/view/MotionEvent;)Z", &[e])?; } NOTHING })]);
    g.def("azz/Hold", ob, "java/lang/Runnable", "g e", &[("run", |vm, a, _| { let g = r(vm.get(r(a[0]), "g")); let e = vm.get(r(a[0]), "e"); if vm.get(g, "first") != e || vm.get(g, "moved") != 0 { return NOTHING } vm.set(g, "held", 1); let l = r(vm.get(g, "l")); vm.call(l, "onLongPress(Landroid/view/MotionEvent;)V", &[e])?; NOTHING })]);
    g.def("android/view/ScaleGestureDetector", ob, "", "", &[("onTouchEvent", |_, _, _| z(true)), ("isInProgress", no), ("getScaleFactor", |_, _, _| fl(1.0))]);
    g.def("android/view/ScaleGestureDetector$SimpleOnScaleGestureListener", ob, "android/view/ScaleGestureDetector$OnScaleGestureListener", "", &[("onScale", no), ("onScaleBegin", |_, _, _| z(true)), ("onScaleEnd", |_, _, _| NOTHING)]);
    g.def("android/view/VelocityTracker", ob, "", "", &[
        ("obtain", |vm, _, _| o(vm.new("android/view/VelocityTracker", Data::None))), ("addMovement", |vm, a, _| { let e = r(a[1]); let p = (vm.get(e, "time") as i64, gf(vm.get(e, "x")), gf(vm.get(e, "y"))); let t = track(vm, a[0]); t.v.push(p); if t.v.len() > 40 { t.v.remove(0); } NOTHING }), ("computeCurrentVelocity", |vm, a, m| { let t = track(vm, a[0]); velocity(t, a[1] as i32 as f32); if m.argc() > 1 { let k = gf(a[2]); t.vx = t.vx.clamp(-k, k); t.vy = t.vy.clamp(-k, k) } NOTHING }), ("getXVelocity", |vm, a, _| fl(track(vm, a[0]).vx)), ("getYVelocity", |vm, a, _| fl(track(vm, a[0]).vy)), ("clear", |vm, a, _| { track(vm, a[0]).v.clear(); NOTHING }), ("recycle", |_, _, _| NOTHING),
    ]);
    let dp: fn(&Vm, f32) -> R = |vm, v| i(vm.ui.px(v));
    let _ = dp;
    g.def("android/view/ViewConfiguration", ob, "", "", &[("get", |vm, _, _| o(single(vm, "android/view/ViewConfiguration"))), ("getScaledTouchSlop", |vm, _, _| i(vm.ui.px(8.0))), ("getScaledPagingTouchSlop", |vm, _, _| i(vm.ui.px(16.0))), ("getScaledDoubleTapSlop", |vm, _, _| i(vm.ui.px(100.0))), ("getScaledMinimumFlingVelocity", |vm, _, _| i(vm.ui.px(50.0))), ("getScaledMaximumFlingVelocity", |vm, _, _| i(vm.ui.px(8000.0))), ("getScaledScrollBarSize", |vm, _, _| i(vm.ui.px(4.0))), ("getScaledOverscrollDistance", |_, _, _| i(0)), ("getScaledOverflingDistance", |_, _, _| i(0)), ("getScaledEdgeSlop", |vm, _, _| i(vm.ui.px(12.0))), ("hasPermanentMenuKey", no), ("getLongPressTimeout", |_, _, _| i(500)), ("getTapTimeout", |_, _, _| i(100)), ("getDoubleTapTimeout", |_, _, _| i(300)), ("getPressedStateDuration", |_, _, _| i(64)), ("getScrollFriction", |_, _, _| fl(0.015)), ("getTouchSlop", |_, _, _| i(8))]);
}
