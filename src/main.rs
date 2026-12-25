//! Azzroid, the Azzura Android Emulator: runs APK files without Android. Part of SigerOS.
mod azzros;
mod dex;
mod fiber;
mod hash;
mod heap;
mod home;
mod host;
mod interp;
mod locale;
mod net;
mod res;
mod rt;
mod threads;
mod ui;
mod vm;
mod words;
mod zip;

use host::{Host, Options};

const HELP: &str = "Azzroid, the Azzura Android Emulator

  azzroid                         list the apps in your folders, to choose one
  azzroid APP.apk                 run an app in a window
  azzroid --info APP.apk          say what is in it, and whether it can run
  azzroid --missing APP.apk       list what its code names that Azzroid does not have
  azzroid --do STEPS APP.apk      run it without a window and do these steps

Options:
  --data DIR       where apps keep their files (~/.local/share/azzroid)
  --lang CODE      language of the phone, such as id or en
  --density N      pixels for one dp (1 to 4)
  --size WxH       size of the screen in dp
  --dark           use the dark theme
  --activity NAME  start with this activity, such as .SettingsActivity
  --offline        let the app reach nothing but this computer
  --verbose        say what the app uses that Azzroid does not have

Steps are separated by semicolons:
  tap X Y   hold X Y   drag X Y X2 Y2   text WORDS   wait MS
  until MS WORDS   (wait for words on the screen, at most so long)
  key back|enter|up|down|left|right|menu|del|NUMBER
  shot FILE.png   tree   size W H";

fn main() {
    let mut o = Options::default();
    let (mut file, mut info, mut steps) = (None, false, None);
    let mut missing = false;
    let mut args = std::env::args().skip(1);
    let bad = |s: &str| -> ! { eprintln!("azzroid: {s}\n\n{HELP}"); std::process::exit(2) };
    while let Some(a) = args.next() {
        let mut val = || args.next().unwrap_or_else(|| bad(&format!("{a} needs a value")));
        match a.as_str() {
            "-h" | "--help" => { println!("{HELP}"); return }
            "-V" | "--version" => { println!("azzroid {}", env!("CARGO_PKG_VERSION")); return }
            "--info" => info = true,
            "--missing" => missing = true,
            "--do" => steps = Some(val()),
            "--data" => o.data = val().into(),
            "--lang" => o.lang = locale::code(&val()),
            "--density" => o.density = val().parse().ok().filter(|d| (0.5..=4.0).contains(d)).unwrap_or_else(|| bad("--density is a number from 1 to 4")),
            "--size" => o.size = val().split_once('x').and_then(|(w, h)| Some((w.parse().ok()?, h.parse().ok()?))).or_else(|| bad("--size looks like 360x640")),
            "--dark" => o.dark = true,
            "--offline" => o.offline = true,
            "--verbose" | "-v" => o.verbose = true,
            "--activity" => o.activity = Some(val()),
            s if s.starts_with('-') && s.len() > 1 => bad(&format!("unknown option {s}")),
            _ => file = Some(a),
        }
    }
    if file.is_none() && (info || missing || steps.is_some()) { bad("which app?") }
    // So that `azzroid --missing APP.apk | head` ends quietly.
    if info || missing { unsafe { libc::signal(libc::SIGPIPE, libc::SIG_DFL); } }
    // Apps may nest calls deeply, and each one uses this program's stack.
    let run = move || -> i32 {
        match (file.as_deref(), steps, azzros::Window::from_env()) {
            (Some(f), ..) if info => host::info(f, &o),
            (Some(f), ..) if missing => host::missing(f, &o),
            (Some(f), Some(s), _) => match Host::open(f, &o) { Ok(mut h) => h.script(&s), Err(e) => { eprintln!("azzroid: {e}"); 1 } },
            (f, _, Some(w)) => host::desktop(w, f, o),
            // Without an app there is a list to choose from, but only where there can be a window.
            (None, ..) if cfg!(not(feature = "window")) => bad("which app?"),
            (f, ..) => host::window(f, o),
        }
    };
    // macOS opens windows from the main thread only, so there the app's stack is the one it was given.
    let code = if cfg!(target_os = "macos") && cfg!(feature = "window") { host::with_big_stack(run) } else { std::thread::Builder::new().stack_size(host::STACK).spawn(run).expect("a thread").join().unwrap_or(101) };
    std::process::exit(code)
}
