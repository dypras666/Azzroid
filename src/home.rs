//! The Android apps in the person's folders. This is what Azzroid shows when it is started without an app.
use crate::azzros::{In, NAMED};
use crate::host::{obstacle, Options};
use crate::ui::{drawable, graphics, paint::*, Ui};
use crate::{vm::Vm, words::tr, zip::Zip};
use std::path::{Path, PathBuf};
use std::{cell::RefCell, rc::Rc};
use tiny_skia::{Pixmap, Transform};

/// Heights and sizes in dp.
const HEAD: f32 = 64.0;
const ROW: f32 = 64.0;
const ICON: f32 = 40.0;
/// The folders are searched this deep, and no further than this many files.
const DEEP: usize = 6;
const MANY: usize = 20_000;

pub struct Home { pub o: Options, pub size: (i32, i32), pub dirty: bool, root: PathBuf, apps: Vec<App>, /** How many of the apps have been read. */ known: usize, /** How far the list is scrolled. */ top: f32, at: Option<usize>, held: Option<usize> }
struct App { file: String, /** The file as the person knows it: its folder and name. */ place: String, name: String, version: String, icon: Option<Pixmap>, /** Why it cannot run here, in a few words. */ trouble: Option<&'static str> }

impl Home {
    pub fn new(root: PathBuf, o: Options, size: (i32, i32)) -> Home { let mut h = Home { o, size, dirty: true, root, apps: vec![], known: 0, top: 0.0, at: None, held: None }; h.search(); h }
    fn search(&mut self) {
        let mut found = vec![];
        find(&self.root, DEEP, &mut MANY.clone(), &mut found);
        // By name, and not by what is read later: a row must not move away from under the mouse.
        found.sort_by_key(|p| (p.file_name().unwrap_or_default().to_string_lossy().to_lowercase(), p.clone()));
        self.apps = found.iter().filter_map(|p| p.to_str().map(|f| App { file: f.into(), place: p.strip_prefix(&self.root).unwrap_or(p).display().to_string(), name: p.file_stem().unwrap_or_default().to_string_lossy().into(), version: String::new(), icon: None, trouble: None })).collect();
        (self.known, self.at, self.held, self.top, self.dirty) = (0, None, None, 0.0, true);
    }
    /// Read the name and the picture of one more app. False when there is none left.
    pub fn read_one(&mut self) -> bool {
        let Some(a) = self.apps.get_mut(self.known) else { return false };
        self.known += 1;
        // The files are untrusted, and one that is damaged in some new way must not hide the others.
        match std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| read(&a.file, &self.o))) { Ok(Some((name, version, icon, runs))) => (a.name, a.version, a.icon, a.trouble) = (name, version, icon, (!runs).then_some("Cannot run yet")), _ => a.trouble = Some("Damaged file") }
        self.dirty = true;
        true
    }
    fn d(&self) -> f32 { self.o.density }
    fn high(&self) -> f32 { self.size.1 as f32 / self.d() }
    fn scroll(&mut self, to: f32) { let t = to.clamp(0.0, (HEAD + ROW * self.apps.len() as f32 + 12.0 - self.high()).max(0.0)); if t != self.top { self.top = t; self.dirty = true } }
    fn row(&self, y: i32) -> Option<usize> { let y = y as f32 / self.d() + self.top - HEAD; (y >= 0.0 && y < ROW * self.apps.len() as f32).then(|| (y / ROW) as usize) }
    fn point(&mut self, at: Option<usize>) { if self.at != at { self.at = at; self.dirty = true } }
    /// Something the person did. The answer is the file of the app to start.
    pub fn event(&mut self, m: &In) -> Option<String> {
        match m {
            In::Resize(w, h) => { (self.size, self.dirty) = ((*w, *h), true); self.scroll(self.top) }
            In::Look { dark, accent, lang, .. } => {
                // The apps have a name in each language.
                if self.o.lang != *lang { self.known = 0 }
                (self.o.dark, self.o.accent, self.o.lang) = (*dark, *accent, lang.clone()); self.dirty = true;
            }
            In::Move(_, y, _) => self.point(self.row(*y)),
            In::Down(_, y) => { self.held = self.row(*y); self.point(self.held) }
            In::Up(_, y) => {
                if self.apps.is_empty() { self.search(); return None }
                let (r, h) = (self.row(*y), self.held.take());
                if r.is_some() && r == h { return self.apps.get(r?).map(|a| a.file.clone()) }
            }
            In::Wheel(_, y, n) => { self.scroll(self.top - *n as f32 * 48.0); self.point(self.row(*y)) }
            In::Key(k, _) if *k >= NAMED && !self.apps.is_empty() => {
                let (last, page) = (self.apps.len() - 1, ((self.high() - HEAD) / ROW).max(1.0) as usize);
                let at = match (k - NAMED, self.at) {
                    (1, Some(i)) => return Some(self.apps[i].file.clone()),
                    (7..=12, None) => 0,
                    (7, Some(i)) => i.saturating_sub(1), (8, Some(i)) => (i + 1).min(last), (9, _) => 0, (10, _) => last,
                    (11, Some(i)) => i.saturating_sub(page), (12, Some(i)) => (i + page).min(last),
                    _ => return None,
                };
                self.point(Some(at));
                let y = HEAD + at as f32 * ROW;
                self.scroll(if at == 0 { 0.0 } else { self.top.clamp((y + ROW + 12.0 - self.high()).max(0.0), y) });
            }
            _ => {}
        }
        None
    }
    pub fn draw(&mut self) -> Pixmap {
        self.dirty = false;
        let (bg, text, dim, hover) = if self.o.dark { (0xff1e1f22, 0xffececee, 0xffa0a2a8, 0x18ffffff) } else { (0xffffffff, 0xff1c1d20, 0xff686a71, 0x10000000) };
        let pix = Rc::new(RefCell::new(Pixmap::new(self.size.0.max(1) as u32, self.size.1.max(1) as u32).unwrap()));
        pix.borrow_mut().fill(color(bg));
        let mut k = Draw::new(pix.clone());
        let d = self.d();
        k.concat(Transform::from_scale(d, d));
        let (w, h) = (self.size.0 as f32 / d, self.high());
        let words = |size: f32, bold: bool, color: u32| { let mut p = Paint { size, color, ..Default::default() }; p.face.bold = bold; p };
        if self.apps.is_empty() {
            let mut y = h * 0.4;
            for (s, p) in [("No Android apps yet", words(17.0, true, text)), ("Put an .apk file in your Downloads or Documents folder.", words(13.0, false, dim)), ("Click to look again", words(13.0, false, self.o.accent))] {
                let mut line = String::new();
                for s in tr(&self.o.lang, s).split(' ').map(Some).chain([None]) {
                    let more = match s { Some(s) if line.is_empty() => s.to_string(), Some(s) => format!("{line} {s}"), None => String::new() };
                    if s.is_none() || text_width(&p, &more) > w - 48.0 && !line.is_empty() { k.text(&line, (w - text_width(&p, &line)) / 2.0, y, &p); y += p.size * 1.45; line = s.unwrap_or_default().into() } else { line = more }
                }
                y += 10.0;
            }
        } else {
            k.translate(0.0, -self.top);
            k.text(tr(&self.o.lang, "Android apps"), 20.0, 41.0, &words(20.0, true, text));
            let (first, last) = (((self.top - HEAD) / ROW).max(0.0) as usize, ((self.top + h - HEAD) / ROW).max(0.0) as usize + 1);
            for (i, a) in self.apps.iter().enumerate().take(last).skip(first) {
                let y = HEAD + i as f32 * ROW;
                let round = |r: f32, (l, t, w, h): (f32, f32, f32, f32)| { let mut s = Shape::default(); s.rrect(l, t, l + w, t + h, [r; 4]); s };
                if self.at == Some(i) { k.shape(&round(10.0, (8.0, y, w - 16.0, ROW)), &Paint::fill(hover)) }
                let (x, top) = (20.0, y + (ROW - ICON) / 2.0);
                let seen = if a.trouble.is_none() { 1.0 } else { 0.45 };
                match &a.icon {
                    Some(p) => k.image(p, (0.0, 0.0, p.width() as f32, p.height() as f32), (x, top, x + ICON, top + ICON), &Paint::fill(with_alpha(0xff000000, seen))),
                    // An app without a picture gets its first letter; one that has not been read yet, an empty place.
                    None => {
                        k.shape(&round(9.0, (x, top, ICON, ICON)), &Paint::fill(if i < self.known { with_alpha(self.o.accent, seen) } else { hover }));
                        if i < self.known { let s: String = a.name.chars().next().into_iter().flat_map(char::to_uppercase).collect(); let p = words(20.0, true, 0xffffffff); k.text(&s, x + (ICON - text_width(&p, &s)) / 2.0, top + 27.0, &p); }
                    }
                }
                let (x, room) = (x + ICON + 14.0, w - ICON - 58.0);
                let p = words(15.0, false, if a.trouble.is_none() { text } else { dim });
                k.text(&fit(&a.name, &p, room, false), x, y + 28.0, &p);
                let p = words(12.0, false, dim);
                let before = if let Some(t) = a.trouble { format!("{} · ", tr(&self.o.lang, t)) } else if a.version.is_empty() { String::new() } else { format!("{} · ", fit(&a.version, &p, room / 2.0, false)) };
                let wide = text_width(&p, &before);
                k.text(&format!("{before}{}", fit(&a.place, &p, room - wide, true)), x, y + 46.0, &p);
            }
        }
        drop(k);
        Rc::try_unwrap(pix).map(RefCell::into_inner).unwrap_or_else(|p| p.borrow().clone())
    }
}

/// The start of a text, or its end, that fits into `w`.
fn fit(s: &str, p: &Paint, w: f32, end: bool) -> String {
    if text_width(p, s) <= w { return s.into() }
    let mut v: std::collections::VecDeque<char> = s.chars().collect();
    loop {
        if (if end { v.pop_front() } else { v.pop_back() }).is_none() { return String::new() }
        let t: String = v.iter().collect();
        let t = if end { format!("…{t}") } else { format!("{}…", t.trim_end()) };
        if text_width(p, &t) <= w { return t }
    }
}
fn find(dir: &Path, deep: usize, left: &mut usize, out: &mut Vec<PathBuf>) {
    for e in std::fs::read_dir(dir).into_iter().flatten().flatten() {
        if *left == 0 { return }
        *left -= 1;
        // Hidden folders hold the trash and the files of programs.
        if e.file_name().as_encoded_bytes().starts_with(b".") { continue }
        let (p, Ok(t)) = (e.path(), e.file_type()) else { continue };
        if t.is_dir() { if deep > 1 { find(&p, deep - 1, left, out) } } else if p.extension().is_some_and(|x| x.eq_ignore_ascii_case("apk")) && (t.is_file() || p.is_file()) { out.push(p) }
    }
}
/// The name, version and picture of an app, and whether it can run here.
fn read(file: &str, o: &Options) -> Option<(String, String, Option<Pixmap>, bool)> {
    let z = Zip::open(file).ok()?;
    let runs = obstacle(&z, &o.lang).is_none();
    let u = Ui::open(z, PathBuf::new(), &o.lang, o.density * 2.0, o.dark).ok()?;
    let version = u.manifest.attr("versionName").and_then(|a| u.attr_text(a)).unwrap_or_default();
    let name = u.activities().into_iter().find(|a| a.launcher || a.tv).and_then(|a| a.label).filter(|s| !s.is_empty()).unwrap_or_else(|| u.label());
    let icon = icon(&mut Vm::start(u), (ICON * o.density) as u32);
    Some((name, version, icon, runs))
}
/// The picture of an app, `px` pixels wide.
fn icon(vm: &mut Vm, px: u32) -> Option<Pixmap> {
    /// It is drawn this many times larger and then made smaller, because it can be made for a much finer screen.
    const TIMES: u32 = 3;
    let v = vm.ui.application()?.attr("icon")?.val;
    vm.native_depth += 1;
    let d = vm.drawable(v);
    if d == 0 { return None }
    let n = px * TIMES;
    let big = Rc::new(RefCell::new(Pixmap::new(n, n)?));
    let b = graphics::bitmap(vm, big.clone());
    let c = graphics::canvas_on(vm, b);
    drawable::draw(vm, d, c, (0, 0, n as i32, n as i32)).ok()?;
    let (big, mut out) = (big.borrow(), Pixmap::new(px, px)?);
    for (i, q) in out.data_mut().iter_mut().enumerate() {
        let (x, y, c) = (i as u32 / 4 % px * TIMES, i as u32 / 4 / px * TIMES, i % 4);
        let sum: u32 = (0..TIMES * TIMES).map(|k| big.data()[((y + k / TIMES) * n + x + k % TIMES) as usize * 4 + c] as u32).sum();
        *q = ((sum + TIMES * TIMES / 2) / (TIMES * TIMES)) as u8;
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    fn save(p: &Pixmap, name: &str) { if let Some(d) = std::env::var_os("SHOTS") { p.save_png(Path::new(&d).join(name)).unwrap() } }
    /// Folders with the test apps, as a person could have them.
    fn folders(name: &str) -> PathBuf {
        let root = std::env::temp_dir().join(format!("azzroid-home-{name}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&root);
        for d in ["Unduhan", "Dokumen/lama", ".Trash"] { std::fs::create_dir_all(root.join(d)).unwrap() }
        root
    }
    #[test] fn finds_the_apps_and_starts_one() {
        let out = Path::new(env!("CARGO_MANIFEST_DIR")).join("tests/apps/out");
        if !out.join("snake.apk").exists() { return }
        let root = folders("list");
        for (a, to) in [("counter", "Unduhan/counter.apk"), ("modern", "Dokumen/lama/Modern.APK"), ("snake", "snake.apk"), ("snake", ".Trash/old.apk")] { std::fs::copy(out.join(format!("{a}.apk")), root.join(to)).unwrap(); }
        std::fs::write(root.join("Unduhan/half.apk"), b"PK\x03\x04 only a part").unwrap();
        std::fs::write(root.join("Unduhan/notes.txt"), b"no app").unwrap();
        for (dark, lang) in [(false, "id"), (true, "de")] {
            let mut h = Home::new(root.clone(), Options { dark, lang: lang.into(), ..Default::default() }, (360, 640));
            assert_eq!(h.apps.iter().map(|a| a.place.as_str()).collect::<Vec<_>>(), ["Unduhan/counter.apk", "Unduhan/half.apk", "Dokumen/lama/Modern.APK", "snake.apk"]);
            save(&h.draw(), &format!("home-{lang}-0.png"));
            while h.read_one() {}
            assert_eq!(h.apps.iter().map(|a| a.trouble).collect::<Vec<_>>(), [None, Some("Damaged file"), None, None]);
            assert_eq!(h.apps[2].name, "Modern");
            // The icon that has layers gets round corners, and the heart on it is white.
            let p = h.apps[0].icon.as_ref().unwrap();
            assert!(p.pixel(0, 0).unwrap().alpha() == 0 && p.pixel(20, 2).unwrap().alpha() == 255 && p.pixel(20, 20).unwrap().red() == 255 && h.apps[3].icon.is_some());
            h.event(&In::Move(100, 100, false));
            save(&h.draw(), &format!("home-{lang}-1.png"));
        }
        let mut h = Home::new(root.clone(), Options { density: 2.0, ..Default::default() }, (600, 420));
        while h.read_one() {}
        // The keys: down, end, enter. The list follows them.
        for k in [8, 8, 10] { assert_eq!(h.event(&In::Key(NAMED + k, 0)), None) }
        assert!(h.at == Some(3) && h.top > 0.0);
        save(&h.draw(), "home-2x.png");
        assert_eq!(h.event(&In::Key(NAMED + 1, 0)), root.join("snake.apk").to_str().map(String::from));
        // The mouse: pressed and let go on the same row. The first one is at the top again after the wheel.
        h.event(&In::Wheel(10, 10, 9));
        assert!(h.top == 0.0 && h.event(&In::Down(50, 150)).is_none());
        assert_eq!(h.event(&In::Up(60, 300)), None);
        h.event(&In::Down(50, 150));
        assert_eq!(h.event(&In::Up(60, 160)), root.join("Unduhan/counter.apk").to_str().map(String::from));
        std::fs::remove_dir_all(root).unwrap();
    }
    #[test] fn says_that_there_are_none_and_looks_again() {
        let root = folders("none");
        for lang in ["id", "fr"] { save(&Home::new(root.clone(), Options { lang: lang.into(), ..Default::default() }, (360, 640)).draw(), &format!("home-none-{lang}.png")) }
        let mut h = Home::new(root.clone(), Options::default(), (360, 640));
        assert!(!h.read_one() && h.apps.is_empty());
        std::fs::write(root.join("new.apk"), b"").unwrap();
        for m in [In::Down(9, 9), In::Up(9, 9)] { assert_eq!(h.event(&m), None) }
        assert_eq!(h.apps.len(), 1);
        std::fs::remove_dir_all(root).unwrap();
    }
}
