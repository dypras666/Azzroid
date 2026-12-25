//! What stands between an app and the outside: the window it is shown in, the keyboard, and scripts for tests.
use crate::azzros::{self, In};
use crate::home::Home;
use crate::ui::{self, app, touch, Ui};
use crate::vm::Vm;
use crate::words::{tr, tr_with};
use crate::zip::Zip;
use std::cell::RefCell;
use std::path::PathBuf;
use std::rc::Rc;
use std::time::{Duration, Instant};
use tiny_skia::Pixmap;

/// Enough for the deepest calls the interpreter allows, and little enough for a computer with 512 MB of memory: Linux
/// refuses a stack that is larger than what is there. `build.rs` gives the main thread on macOS the same.
pub const STACK: usize = 64 << 20;

#[derive(Clone)]
pub struct Options { pub data: PathBuf, pub lang: String, pub density: f32, pub size: Option<(i32, i32)>, pub dark: bool, /** The colour that the desktop marks things with. */ pub accent: u32, pub verbose: bool, /** Apps may only reach this computer. */ pub offline: bool, /** Start with this activity instead of the app's own first one. */ pub activity: Option<String> }
impl Default for Options {
    fn default() -> Self {
        let home = PathBuf::from(std::env::var_os("HOME").unwrap_or_else(|| "/tmp".into()));
        let data = std::env::var_os("XDG_DATA_HOME").map(PathBuf::from).filter(|p| p.is_absolute()).unwrap_or(home.join(".local/share")).join("azzroid");
        let lang = crate::locale::code(&std::env::var("LANG").unwrap_or_default());
        Options { data, lang, density: 1.0, size: None, dark: false, accent: 0xff2f6fed, verbose: false, offline: false, activity: None }
    }
}
/// Why an app cannot run here, if it is one that cannot.
pub fn obstacle(z: &Zip, lang: &str) -> Option<String> {
    let has = |s: &str| z.names().any(|n| n.ends_with(s));
    let why = |s: &str| Some(tr(lang, s).to_string());
    if !z.has("AndroidManifest.xml") { return why(if has(".apk") { "This is a bundle of several APKs. Azzroid needs a single, complete .apk file." } else { "This file is not an Android app." }) }
    for (with, libs) in [("Flutter", &["/libflutter.so"][..]), ("Unity", &["/libunity.so"]), ("React Native", &["/libreactnativejni.so", "/libreactnative.so", "/libhermes.so"]), ("Godot", &["/libgodot_android.so"])] {
        if libs.iter().any(|l| has(l)) { return Some(tr_with(lang, "This app was made with {}, which is machine code for Android. Azzroid cannot run it yet.", with)) }
    }
    if !z.has("classes.dex") { return why("This app contains no code that can be run.") }
    None
}
pub fn info(file: &str, o: &Options) -> i32 {
    let z = match Zip::open(file) { Ok(z) => z, Err(e) => { eprintln!("azzroid: {e}"); return 1 } };
    let why = obstacle(&z, "en");
    let mut libs: Vec<String> = z.names().filter(|n| n.starts_with("lib/") && n.ends_with(".so")).filter_map(|n| n.rsplit('/').next()).map(String::from).collect();
    if let Ok(u) = Ui::open(z, o.data.clone(), &o.lang, 1.0, false) {
        let at = |n: &str| u.manifest.attr(n).and_then(|a| u.attr_text(a)).unwrap_or_default();
        println!("name        {}\npackage     {}\nversion     {} ({})\nscreen      {}", u.label(), u.package, at("versionName"), at("versionCode"), if u.tv { "TV" } else { "phone" });
        for a in u.activities() { println!("activity    {}{}", a.name, if a.launcher || a.tv { "  (starts the app)" } else { "" }) }
        for p in u.manifest.find("uses-permission") { if let Some(n) = p.attr("name").and_then(|a| u.attr_text(a)) { println!("permission  {n}") } }
    }
    libs.sort();
    libs.dedup();
    if !libs.is_empty() { println!("machine code (not run): {}", libs.join(", ")) }
    match why { Some(w) => { println!("cannot run: {w}"); 1 } None => { println!("can be tried"); 0 } }
}

pub fn missing(file: &str, o: &Options) -> i32 {
    match Host::load(file, o) { Ok(mut vm) => { let n = vm.dexes.len(); for m in vm.missing(1..n) { println!("{m}") } 0 } Err(e) => { eprintln!("azzroid: {e}"); 1 } }
}

/// The machine does not move: threads that wait in the middle of a native call know where it is.
pub struct Host { pub vm: Box<Vm>, pix: ui::paint::Pix, lang: String, stopped: bool }

impl Host {
    /// Read an app and start it. The error is a sentence for the person using it.
    pub fn open(file: &str, o: &Options) -> Result<Host, String> {
        let mut vm = Host::load(file, o)?;
        app::start(&mut vm)?;
        let pix = Rc::new(RefCell::new(Pixmap::new(vm.ui.w.max(1) as u32, vm.ui.h.max(1) as u32).ok_or("the screen is too large")?));
        Ok(Host { vm, pix, lang: o.lang.clone(), stopped: false })
    }
    pub fn load(file: &str, o: &Options) -> Result<Box<Vm>, String> {
        let z = Zip::open(file)?;
        if let Some(w) = obstacle(&z, &o.lang) { return Err(w) }
        let mut u = Ui::open(z, o.data.clone(), &o.lang, o.density, o.dark)?;
        u.offline = o.offline;
        let (w, h) = o.size.unwrap_or(if u.tv { (960, 540) } else { (360, 640) });
        (u.w, u.h) = (((w as f32) * o.density) as i32, ((h as f32) * o.density) as i32);
        u.lying = w > h;
        if u.tv { u.keys = true }
        u.offline = o.offline;
        for d in ["data", "shared", "data/cache"] { std::fs::create_dir_all(u.home.join(d)).map_err(|e| format!("{}: {e}", u.home.display()))? }
        let zip = u.zip.clone();
        let mut vm = Box::new(Vm::start(u));
        vm.verbose = o.verbose;
        vm.ui.first = o.activity.clone();
        // For trying a change of the library without building everything.
        let other = std::env::var_os("AZZROID_LIBRARY").and_then(|p| std::fs::read(p).ok());
        vm.load_dex(other.unwrap_or_else(|| include_bytes!("../assets/library.dex").to_vec()))?;
        vm.load_dex(zip.read("classes.dex").ok_or("This app contains no code that can be run.")?)?;
        for n in 2.. { let Some(d) = zip.read(&format!("classes{n}.dex")) else { break }; vm.load_dex(d)? }
        Ok(vm)
    }
    pub fn over(&self) -> bool { self.vm.ui.quit && self.vm.ui.crash.is_none() }
    /// Let the app do what is due and draw it. Says whether the picture is new, and how many milliseconds nothing will happen.
    pub fn step(&mut self) -> (bool, i64) {
        let wait = if self.vm.ui.crash.is_none() { app::step(&mut self.vm) } else { 1000 };
        let size = (self.vm.ui.w.max(1) as u32, self.vm.ui.h.max(1) as u32);
        let other = { let p = self.pix.borrow(); (p.width(), p.height()) != size };
        if other { if let Some(p) = Pixmap::new(size.0, size.1) { self.pix = Rc::new(RefCell::new(p)) } self.vm.ui.dirty = true; self.stopped = false }
        if self.vm.ui.crash.is_some() { if self.stopped { return (false, wait) } self.stopped = true; self.crash_screen(); return (true, wait) }
        if !self.vm.ui.dirty { return (false, wait) }
        app::draw_all(&mut self.vm, &self.pix.clone());
        // Drawing may have found that something is wrong or that something moves, and may have told a thread to go on.
        let more = self.vm.ui.crash.is_some() || self.vm.ui.relayout || self.vm.ts.called || self.vm.idle() == 0;
        (true, if more { 0 } else if self.vm.ui.moving || self.vm.ui.dirty { wait.min(16) } else { wait })
    }
    /// What is shown when the app has stopped with an error.
    fn crash_screen(&mut self) {
        let e = self.vm.ui.crash.clone().unwrap_or_default();
        let (w, h) = (self.vm.ui.w, self.vm.ui.h);
        message(&self.pix, w, h, self.vm.ui.density, &tr_with(&self.lang, "{} has stopped", &self.vm.ui.label()), &e, tr(&self.lang, "Click to close"));
    }
    /// The picture as 0xAARRGGBB words.
    pub fn pixels(&self, out: &mut Vec<u32>) -> (i32, i32) { let p = self.pix.borrow(); pack(&p, out); (p.width() as i32, p.height() as i32) }
    fn run_for(&mut self, ms: u64) { let end = Instant::now() + Duration::from_millis(ms); loop { let (_, wait) = self.step(); if self.over() || self.stopped { return } let left = end.saturating_duration_since(Instant::now()); if left.is_zero() { return } self.vm.rest((left.as_millis() as i64 + 1).min(wait)) } }
    /// Do the steps of a test. The answer is the exit code: 1 when the app stopped with an error.
    pub fn script(&mut self, steps: &str) -> i32 {
        self.run_for(400);
        for s in steps.split(';').map(str::trim).filter(|s| !s.is_empty()) {
            let (cmd, rest) = s.split_once(' ').unwrap_or((s, ""));
            let n: Vec<f32> = rest.split_whitespace().filter_map(|x| x.parse().ok()).collect();
            let vm = &mut self.vm;
            match (cmd, n.len()) {
                ("tap", 2) => { touch::pointer(vm, 0, n[0], n[1]); self.run_for(40); touch::pointer(&mut self.vm, 1, n[0], n[1]); self.run_for(250) }
                ("hold", 2) => { touch::pointer(vm, 0, n[0], n[1]); self.run_for(700); touch::pointer(&mut self.vm, 1, n[0], n[1]); self.run_for(250) }
                ("drag", 4) => { touch::pointer(vm, 0, n[0], n[1]); for k in 1..=10 { let t = k as f32 / 10.0; self.run_for(16); touch::pointer(&mut self.vm, 2, n[0] + (n[2] - n[0]) * t, n[1] + (n[3] - n[1]) * t) } touch::pointer(&mut self.vm, 1, n[2], n[3]); self.run_for(500) }
                ("text", _) => { touch::type_in(vm, rest); self.run_for(100) }
                ("wait", 1) => self.run_for(n[0] as u64),
                ("until", 1..) => {
                    let (end, words) = (Instant::now() + Duration::from_millis(n[0] as u64), rest.split_once(' ').map_or("", |x| x.1));
                    while !self.screen().contains(words) {
                        if self.over() || Instant::now() > end { eprint!("azzroid: this did not appear: {words}\n{}", self.screen()); if let Some(e) = &self.vm.ui.crash { eprintln!("azzroid: the app stopped: {e}") } return 1 }
                        self.run_for(50);
                    }
                }
                ("key", _) => { let k = match rest { "back" => 4, "enter" => 66, "up" => 19, "down" => 20, "left" => 21, "right" => 22, "menu" => 82, "del" => 67, _ => n.first().map_or(0, |x| *x as i32) }; touch::key(vm, k, true, 0); touch::key(vm, k, false, 0); self.run_for(200) }
                ("size", 2) => { app::resized(vm, n[0] as i32, n[1] as i32); self.run_for(50) }
                ("shot", _) => { if let Err(e) = self.shot(rest) { eprintln!("azzroid: {rest}: {e}"); return 2 } }
                ("tree", _) => print!("{}", self.screen()),
                _ => { eprintln!("azzroid: unknown step: {s}"); return 2 }
            }
        }
        if let Some(e) = &self.vm.ui.crash { eprintln!("azzroid: the app stopped: {e}"); return 1 }
        0
    }
    /// Everything that is shown, as text.
    fn screen(&mut self) -> String { let mut s = String::new(); for i in 0..self.vm.ui.windows.len() { let r = self.vm.ui.windows[i].root; if r != 0 { s += &tree(&mut self.vm, r, 0) } } s }
    fn shot(&self, file: &str) -> Result<(), String> { let p = self.pix.borrow(); let b: Vec<u8> = p.pixels().iter().flat_map(|p| [p.red(), p.green(), p.blue()]).collect(); image::save_buffer(file, &b, p.width(), p.height(), image::ExtendedColorType::Rgb8).map_err(|e| e.to_string()) }
}
fn pack(p: &Pixmap, out: &mut Vec<u32>) { out.clear(); out.extend(p.data().chunks_exact(4).map(|c| 0xff000000 | (c[0] as u32) << 16 | (c[1] as u32) << 8 | c[2] as u32)) }
/// The views of a window as text: class, place, id, words.
fn tree(vm: &mut Vm, v: crate::heap::Ref, deep: usize) -> String {
    let n = vm.class_name(v);
    let t = if ui::view::text(vm, v).is_some() { let t = ui::widget::get_text(vm, v); format!(" {:?}", vm.to_s(t).unwrap_or_default()) } else { String::new() };
    let (x, y) = ui::view::origin(vm, v);
    let w = ui::view::vw(vm, v);
    let more = if std::env::var_os("AZZROID_DEBUG").is_some() { if let ui::view::Kind::Text(t) = &w.kind { format!(" size {} max {}x{} lines {}/{} ems {} pad {:?} m {}x{}", t.size, t.max_w, t.max_h, t.lines, t.max_lines, t.ems, w.pad, w.mw, w.mh) } else { String::new() } } else { String::new() };
    let mut s = format!("{}{} {x},{y} {}x{}{}{}{t}{more}\n", "  ".repeat(deep), n.rsplit('.').next().unwrap_or(&n), w.w(), w.h(), match w.vis { 0 => "", 4 => " invisible", _ => " gone" }, if w.focused { " focused" } else { "" });
    let (gone, kids) = (w.vis == 8, w.kids.clone());
    if !gone { for k in kids { s.push_str(&tree(vm, k, deep + 1)) } }
    s
}
/// A title, a text and a hint in the middle of an empty window.
fn message(pix: &ui::paint::Pix, w: i32, h: i32, d: f32, title: &str, body: &str, hint: &str) {
    use ui::{paint::*, view::Text};
    pix.borrow_mut().fill(tiny_skia::Color::from_rgba8(0xfa, 0xfa, 0xfa, 255));
    let mut k = Draw::new(pix.clone());
    let mut y = h as f32 * 0.2;
    for (s, size, color, bold) in [(title, 20.0, 0xff202124, true), (body, 13.0, 0xff5f6368, false), (hint, 13.0, 0xff1a73e8, false)] {
        let mut t = Text::new(size * d, color);
        t.face.bold = bold;
        t.s = Rc::new(s.chars().take(900).collect());
        let l = t.layout((w as f32 - 48.0 * d) as i32);
        let p = Paint { color, ..t.paint() };
        for v in l.v.iter().take(18) { let s: String = t.s[v.0..v.1].iter().collect(); k.text(&s, 24.0 * d, y + l.base, &p); y += l.lh }
        y += 14.0 * d;
    }
}

// ---- the SigerOS desktop ------------------------------------------------------------------------

/// Show an app in the window that the desktop gave. Without a file: the list of apps, and after an app the list again.
pub fn desktop(mut win: azzros::Window, file: Option<&str>, mut o: Options) -> i32 {
    let (mut size, mut looked) = (None, false);
    while size.is_none() || !looked { match win.next(-1) { Ok(Some(In::Resize(w, h))) => size = Some((w, h)), Ok(Some(m @ In::Look { .. })) => { look(&mut o, m); looked = true } Ok(_) => {} Err(_) => return 1 } }
    let mut size = size.unwrap();
    loop {
        let path = match file { Some(f) => f.to_string(), None => match choose(&mut win, &mut o, &mut size) { Ok(Some(f)) => f, Ok(None) => { let _ = win.close(); return 0 } Err(_) => return 1 } };
        let (closed, code) = match Host::open(&path, &o) {
            Ok(mut host) => { let r = show(&mut win, &mut host, &mut o, &mut size); if r.is_err() { app::close(&mut host.vm) } (r, 0) }
            Err(e) => (sorry(&mut win, &e, &o, &mut size), 1),
        };
        match closed { Ok(false) if file.is_none() => {} Ok(_) => { let _ = win.close(); return code } Err(_) => return code }
    }
}
fn look(o: &mut Options, m: In) { if let In::Look { dark, accent, hours, lang } = m { crate::rt::zones::set_hours(hours); (o.dark, o.accent, o.lang) = (dark, accent, lang) } }
fn folders() -> PathBuf { std::env::var_os("HOME").map(PathBuf::from).unwrap_or_default() }
/// Let the person choose an app. `None` when they closed the window.
fn choose(win: &mut azzros::Window, o: &mut Options, size: &mut (i32, i32)) -> std::io::Result<Option<String>> {
    let mut home = Home::new(folders(), o.clone(), *size);
    let (mut shown, mut px) = (true, vec![]);
    win.title("Azzroid")?;
    loop {
        // One app at a time, so that the window answers while a long list is read.
        let more = home.read_one();
        if home.dirty && shown { let p = home.draw(); pack(&p, &mut px); win.show(&px, p.width() as i32, p.height() as i32)?; shown = false }
        let mut ms = if more { 0 } else { -1 };
        while let Some(m) = win.next(ms)? {
            ms = 0;
            match m { In::Shown => shown = true, In::Close => return Ok(None), In::Resize(..) => shown = true, _ => {} }
            if let Some(f) = home.event(&m) { (*o, *size) = (home.o, home.size); return Ok(Some(f)) }
        }
    }
}
/// Say why an app cannot be opened. True when the person closed the window.
fn sorry(win: &mut azzros::Window, e: &str, o: &Options, size: &mut (i32, i32)) -> std::io::Result<bool> {
    win.title("Azzroid")?;
    loop {
        let (w, h) = (size.0.max(1), size.1.max(1));
        let p = Rc::new(RefCell::new(Pixmap::new(w as u32, h as u32).unwrap()));
        message(&p, w, h, 1.0, tr(&o.lang, "This app cannot be opened"), tr(&o.lang, e), tr(&o.lang, "Click to close"));
        let mut b = vec![];
        pack(&p.borrow(), &mut b);
        win.show(&b, w, h)?;
        loop { match win.next(-1)? { Some(In::Resize(w, h)) => { *size = (w, h); break } Some(In::Up(..)) => return Ok(false), Some(In::Close) => return Ok(true), _ => {} } }
    }
}
/// Run an app until it is over. True when the person closed the window.
fn show(win: &mut azzros::Window, host: &mut Host, o: &mut Options, size: &mut (i32, i32)) -> std::io::Result<bool> {
    let (mut shown, mut stale, mut title, mut have, mut clip, mut held, mut px) = (true, true, String::new(), *size, None, false, vec![]);
    let mut asked = have;
    loop {
        let (new, wait) = host.step();
        if host.over() { return Ok(false) }
        stale |= new;
        let want = (host.vm.ui.w, host.vm.ui.h);
        if want != have && want != asked { asked = want; win.size(want.0, want.1)? }
        if host.vm.ui.title != title { title = host.vm.ui.title.clone(); win.title(&title)? }
        if host.vm.ui.clip != clip { clip = host.vm.ui.clip.clone(); if let Some(c) = &clip { win.clipboard(c)? } }
        if stale && shown && want == have { let (w, h) = host.pixels(&mut px); if (w, h) == have { win.show(&px, w, h)?; shown = false; stale = false } }
        // Without a visible window nothing is drawn, so there is no reason to hurry.
        let mut ms = if shown { wait.clamp(0, 1000) } else { wait.clamp(4, 1000) } as i32;
        while let Some(m) = win.next_or(ms, &if ms > 0 { host.vm.sockets() } else { vec![] })? {
            ms = 0;
            let vm = &mut host.vm;
            match m {
                In::Resize(w, h) => { have = (w, h); (asked, *size) = (have, have); app::resized(vm, w, h); shown = true; stale = true }
                In::Up(..) if vm.ui.crash.is_some() => return Ok(false),
                In::Close if vm.ui.crash.is_some() => return Ok(true),
                In::Down(x, y) => { held = true; touch::pointer(vm, 0, x as f32, y as f32) }
                In::Up(x, y) => if std::mem::take(&mut held) { touch::pointer(vm, 1, x as f32, y as f32) },
                In::Move(x, y, h) => if held && h { touch::pointer(vm, 2, x as f32, y as f32) },
                In::Wheel(x, y, n) => touch::wheel(vm, x as f32, y as f32, 0.0, -n as f32 * 48.0),
                In::Key(k, mods) => desktop_key(vm, k, mods),
                In::Clipboard(s) => { clip = Some(s.clone()); vm.ui.clip = Some(s) }
                In::Shown => shown = true,
                In::Close => { app::close(vm); return Ok(true) }
                m @ In::Look { .. } => look(o, m),
            }
        }
    }
}
fn press(vm: &mut Vm, code: i32, meta: i32) { touch::key(vm, code, true, meta); touch::key(vm, code, false, meta) }
fn desktop_key(vm: &mut Vm, k: u32, mods: u8) {
    if mods & 6 != 0 { if let Some(w) = char::from_u32(k).and_then(|c| "cxva".find(c.to_ascii_lowercase())) { touch::edit_command(vm, w as u8) } return }
    if k < azzros::NAMED { if let Some(c) = char::from_u32(k) { touch::type_in(vm, c.encode_utf8(&mut [0; 4])) } return }
    // Enter, backspace, tab, escape, arrows, home, end, page up, page down, delete.
    let code = match k - azzros::NAMED { 1 => if vm.ui.tv { 23 } else { 66 }, 2 => 67, 3 => 61, 4 => touch::BACK, 5 => 21, 6 => 22, 7 => 19, 8 => 20, 9 => 122, 10 => 123, 11 => 92, 12 => 93, 13 => 112, 0x101 => 82, _ => return };
    press(vm, code, mods as i32 & 1)
}

// ---- a window on another desktop ---------------------------------------------------------------

#[cfg(not(feature = "window"))]
pub fn window(_file: Option<&str>, _o: Options) -> i32 { eprintln!("azzroid: this copy shows apps on the SigerOS desktop only; open the APK file there, or use --do"); 1 }
#[cfg(feature = "window")]
pub fn window(file: Option<&str>, o: Options) -> i32 {
    if let Some(f) = file { return run_in_window(f, o) }
    while let Some(f) = pick(&o) { run_in_window(&f, o.clone()); }
    0
}
#[cfg(feature = "window")]
fn pick(o: &Options) -> Option<String> {
    use minifb::{Key, KeyRepeat, MouseButton, MouseMode, Window};
    let size = ((360.0 * o.density) as i32, (640.0 * o.density) as i32);
    let mut home = Home::new(folders(), o.clone(), size);
    let mut win = Window::new("Azzroid", size.0 as usize, size.1 as usize, Default::default()).map_err(|e| eprintln!("azzroid: no window: {e}")).ok()?;
    let (mut held, mut last, mut px) = (false, (-1, -1), vec![]);
    while win.is_open() {
        if home.dirty { let p = home.draw(); pack(&p, &mut px); let _ = win.update_with_buffer(&px, size.0 as usize, size.1 as usize); } else { win.update() }
        let mut said = vec![];
        if let Some((x, y)) = win.get_mouse_pos(MouseMode::Clamp).map(|p| (p.0 as i32, p.1 as i32)) {
            let down = win.get_mouse_down(MouseButton::Left);
            if (x, y) != last { last = (x, y); said.push(In::Move(x, y, down)) }
            if down != held { held = down; said.push(if down { In::Down(x, y) } else { In::Up(x, y) }) }
            if let Some((_, n)) = win.get_scroll_wheel() { said.push(In::Wheel(x, y, n.signum() as i32)) }
        }
        for k in win.get_keys_pressed(KeyRepeat::Yes) { if let Some((_, n)) = [(Key::Enter, 1), (Key::NumPadEnter, 1), (Key::Up, 7), (Key::Down, 8), (Key::Home, 9), (Key::End, 10), (Key::PageUp, 11), (Key::PageDown, 12)].iter().find(|x| x.0 == k) { said.push(In::Key(azzros::NAMED + n, 0)) } }
        if let Some(f) = said.iter().find_map(|m| home.event(m)) { return Some(f) }
        if !home.read_one() { std::thread::sleep(Duration::from_millis(12)) }
    }
    None
}
#[cfg(feature = "window")]
fn run_in_window(file: &str, o: Options) -> i32 {
    use minifb::{Key, KeyRepeat, MouseButton, MouseMode, Scale, ScaleMode, Window, WindowOptions};
    struct Typed(Rc<RefCell<String>>);
    impl minifb::InputCallback for Typed { fn add_char(&mut self, c: u32) { if let Some(c) = char::from_u32(c).filter(|c| !c.is_control() && !('\u{f700}'..='\u{f8ff}').contains(c)) { self.0.borrow_mut().push(c) } } }
    let mut host = match Host::open(file, &o) { Ok(h) => h, Err(e) => { eprintln!("azzroid: {e}"); return 1 } };
    let open = |w: i32, h: i32, t: &str| Window::new(t, w as usize, h as usize, WindowOptions { resize: false, scale: Scale::X1, scale_mode: ScaleMode::AspectRatioStretch, ..Default::default() });
    let typed = Rc::new(RefCell::new(String::new()));
    let mut size = (host.vm.ui.w, host.vm.ui.h);
    let mut title = host.vm.ui.title.clone();
    let mut win = match open(size.0, size.1, &title) { Ok(w) => w, Err(e) => { eprintln!("azzroid: no window: {e}"); return 1 } };
    win.set_input_callback(Box::new(Typed(typed.clone())));
    let (mut held, mut last, mut px) = (false, (0.0, 0.0), vec![]);
    while win.is_open() {
        let (new, wait) = host.step();
        if host.over() { return 0 }
        if (host.vm.ui.w, host.vm.ui.h) != size { size = (host.vm.ui.w, host.vm.ui.h); win = match open(size.0, size.1, &title) { Ok(w) => w, Err(_) => return 1 }; win.set_input_callback(Box::new(Typed(typed.clone()))) }
        if host.vm.ui.title != title { title = host.vm.ui.title.clone(); win.set_title(&title) }
        if new { let (w, h) = host.pixels(&mut px); let _ = win.update_with_buffer(&px, w as usize, h as usize); } else { win.update() }
        let vm = &mut host.vm;
        let down = win.get_mouse_down(MouseButton::Left);
        if let Some(p) = win.get_mouse_pos(if held { MouseMode::Clamp } else { MouseMode::Discard }) {
            if down && !held { if vm.ui.crash.is_some() { return 1 } held = true; touch::pointer(vm, 0, p.0, p.1) } else if held && p != last { touch::pointer(vm, 2, p.0, p.1) }
            last = p;
            if let Some((dx, dy)) = win.get_scroll_wheel() { touch::wheel(vm, p.0, p.1, -dx * 8.0, -dy * 8.0) }
        }
        if held && !down { held = false; touch::pointer(vm, 1, last.0, last.1) }
        let cmd = [Key::LeftSuper, Key::RightSuper, Key::LeftCtrl, Key::RightCtrl].iter().any(|k| win.is_key_down(*k));
        let shift = win.is_key_down(Key::LeftShift) || win.is_key_down(Key::RightShift);
        for k in win.get_keys_pressed(KeyRepeat::Yes) {
            if cmd { if let Some(w) = [Key::C, Key::X, Key::V, Key::A].iter().position(|x| *x == k) { touch::edit_command(vm, w as u8) } continue }
            let code = match k { Key::Enter | Key::NumPadEnter => if vm.ui.tv { 23 } else { 66 }, Key::Backspace => 67, Key::Tab => 61, Key::Escape => touch::BACK, Key::Left => 21, Key::Right => 22, Key::Up => 19, Key::Down => 20, Key::Home => 122, Key::End => 123, Key::PageUp => 92, Key::PageDown => 93, Key::Delete => 112, Key::F1 => 82, _ => continue };
            press(vm, code, shift as i32)
        }
        let s = std::mem::take(&mut *typed.borrow_mut());
        if !s.is_empty() && !cmd { touch::type_in(vm, &s) }
        // The window has to be asked for news again and again.
        host.vm.rest(wait.clamp(1, 12));
    }
    app::close(&mut host.vm);
    0
}
/// Run something on the main thread, but with a stack large enough for an app.
pub fn with_big_stack(f: impl FnOnce() -> i32) -> i32 { f() }

#[cfg(test)]
mod tests {
    use super::*;
    /// The Java part of the library may only use what the Rust part has.
    #[test] fn the_library_is_complete() {
        let apk = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/apps/out/language.apk");
        if !std::path::Path::new(apk).exists() { return }
        assert_eq!(Host::load(apk, &Options::default()).unwrap().missing(0..1), Vec::<String>::new());
    }
}
