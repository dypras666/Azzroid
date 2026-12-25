<p align="center"><img src="package/azzroid.png" width="128" alt="A phone with a golden siger, the crown of Lampung, on its screen"></p>

<h1 align="center">Azzroid</h1>

<p align="center">Azzura Android Emulator: runs Android apps (<code>.apk</code>) on ARM64 Linux without Android.<br>
One program, written in Rust, and part of the <a href="https://github.com/dypras666/SigerOS">SigerOS</a> family.</p>

<p align="center"><a href="#what-runs">What runs</a> · <a href="#building">Building</a> · <a href="SECURITY.md">Security</a> · <a href="LICENSE">MIT licence</a></p>

> [!WARNING]
> **Azzroid is alpha software and is not ready for production.** Do not trust it with data you have no copy of.
>
> - It has been tested on SigerOS in QEMU and on macOS, not yet on a real ARM board or on another Linux desktop.
> - Nobody independent has reviewed its security, and it does not check who signed an APK: only open apps that you trust.
> - There are no releases yet. Anything can still change, including how the files of apps are stored.

![SigerOS with three windows of Azzroid: the list of apps, an app with Material views, and a game](docs/sigeros.png)

SigerOS opens `.apk` files with it. It also runs by itself on Linux desktops and on macOS.

There is no Android inside, and no virtual machine. Azzroid reads the app's own code and carries it out, and answers
each call to Java or Android with an implementation of its own: more than 1,700 classes, from `java.lang.String` to the Material 3
text field. That makes it small and quick to start, and it means that an app works only as far as Azzroid knows what it
asks for.

On SigerOS the program is 9 MB. A small game takes 12 MB of memory, and an app with the Material library 36 MB. An app that waits uses no processor time.

## What runs

Apps written in Java or Kotlin with ordinary views:

- activities, fragments, dialogs, menus, services, broadcasts, notices, saved preferences, files and assets;
- layouts from XML or code: linear, relative, frame, table, grid, constraint, coordinator; lists, grids and pagers with
  their adapters; tabs, bottom and side navigation;
- the look of the app: its themes and styles, AppCompat, Material 2 and 3, dark mode, vector pictures, nine-patches,
  shapes, state lists, animations;
- drawing on a `Canvas`, so simple games as well;
- the network: HTTP and HTTPS, sockets, datagrams and WebSockets, with OkHttp, Retrofit, Gson, Glide or by hand, and
  servers inside an app, such as NanoHTTPD;
- JSON and XML, threads, handlers, executors, `AsyncTask`, Kotlin coroutines, regular expressions, dates, streams;
- apps for television (Leanback), used with the arrow keys.

![Four apps from the tests, running in Azzroid](docs/apps.png)

## What does not

| | |
| --- | --- |
| Databases | No SQLite yet, so no Room either. |
| Parts of the network | HTTP/3, finding devices nearby (`NsdManager`), Bluetooth, VPN, client certificates of the system. |
| Parts of Java | Object serialization, `javax.crypto.Cipher`, XPath, XSLT, and much of `java.time`. |
| Native code (`.so`) | Apps made with Flutter, React Native, Unity, Godot or the NDK. |
| Jetpack Compose | Only apps with views. |
| Google Play services | No sign-in, maps, push messages or purchases. |
| Sound, video, camera, sensors, OpenGL | Not there. |
| Web pages | A `WebView` shows the text of simple HTML. |
| Fonts | Texts are always in Inter or JetBrains Mono. |
| Languages | An app speaks the language of the desktop, or of `--lang`; one that it chooses by itself has no effect on its texts yet. Layouts are not mirrored for languages written from right to left. |
| Signatures of APKs | Not checked: an app that takes the package name of another gets that app's files. |
| AndroidX renamed by R8 | Azzroid replaces these libraries by name; a renamed copy runs only as far as Azzroid has what is beneath it. |

`azzroid --info APP.apk` says what an app is made with and whether it can run. `azzroid --missing APP.apk` lists
everything its code names that Azzroid does not have.

## Using it

```
azzroid                            lists the apps in your folders, to choose one
azzroid APP.apk                    in a window
azzroid --dark --lang id APP.apk   with another look and language
azzroid --verbose APP.apk          says what the app asks for in vain
azzroid --help                     all options
```

The mouse is the finger, and the wheel scrolls. `Esc` is the Back key, and `F1` opens the app's menu.
Apps keep their files in `~/.local/share/azzroid`, each in a folder of its own; what an app puts on "shared storage"
stays in there too. An app sees no other files of yours.

An app reaches the network only if its manifest asks for `android.permission.INTERNET`, as on Android. Connections are
encrypted and checked the way Android does it: the certificate has to come from an authority that Mozilla trusts, or
from one that the app itself brings along, and unencrypted HTTP is refused where the app says so. `--offline` lets an
app reach nothing but this computer, and lets nobody else reach the app.

Without a window, for tests and pictures:

```
azzroid --do "tap 180 612; text Budi; key enter; wait 500; shot form.png; tree" APP.apk
```

## Building

You need [rustup](https://rustup.rs).

```
git clone https://github.com/dypras666/Azzroid.git
cd Azzroid
cargo build --release                                              # for this computer, with a window
cargo build --release --no-default-features \
    --target aarch64-unknown-linux-musl                            # for SigerOS: one static file
cargo run --profile fast -- APP.apk                                # for trying things: builds much faster
```

On Linux the window needs the development files of X11 or Wayland. In SigerOS the desktop gives the program its window,
so the build for SigerOS has none of that.

`package/build.sh` makes the package for SigerOS, `package/out/azzroid_0.1.0_arm64.deb`. To install it, open that file in
SigerOS, or put it into the virtual machine from the SigerOS repository with `./run.sh --install FILE.deb`. For others, send
it to the App Store with `app-store submit FILE.deb`. From then on, `.apk` files open with a double click,
and the Azzroid icon lists the apps in your folders.

## How it works

| | |
| --- | --- |
| `src/zip.rs`, `res.rs`, `dex.rs` | Read the APK: the archive, compiled XML and resources, and the code. |
| `src/interp.rs`, `vm.rs`, `heap.rs` | Carry out the code: instructions, classes and threads, objects and their collection. |
| `src/rt/` | The Java library in Rust: text, numbers, collections, time, files, reflection, regular expressions, compression. |
| `src/net/` | The network in Rust: sockets, names, TLS (by `rustls`), certificates, and what the app's network security configuration says. |
| `library/` | The parts of the library that are written in Java: HTTP, `java.net`, `java.nio`, streams, concurrency, XML and more. Compiled into `assets/library.dex`. |
| `src/ui/` | The Android framework in Rust: views and layouts, drawing, resources and themes, activities, AndroidX, Material. |
| `src/home.rs` | The list of apps that Azzroid shows when it is started without one. |
| `src/host.rs`, `azzros.rs` | The window: by itself, or given by the SigerOS desktop. |
| `src/words.rs` | What Azzroid itself says, in the six languages of SigerOS. |
| `src/locale.rs` | How each language writes numbers and money, and which form of a word goes with a number. |

- Threads of an app take turns inside one thread of Azzroid. A call that has to wait is tried again until it can go on.
- Everything in an APK is untrusted. Each offset is checked, and an app reaches only its own folder.
- What is in Azzroid comes before what is in the app: the app's own copy of AppCompat or Material is not used.
- A call that Azzroid does not know is named with `--verbose`. It returns nothing, or stops the app where Java would
  notice.

## Tests

```
cargo test
tests/apps/build.sh                # builds the test apps language, counter and snake (Android SDK build tools, javac)
tests/apps/build.sh modern         # AppCompat, Material 2 and 3; takes the libraries from Gradle's cache
azzroid --do "until 9000 CHECKS PASS; tree" tests/apps/out/language.apk   # most of these apps check something themselves
tests/same.sh                      # runs Java code on the JDK and on Azzroid, and shows where the results differ
tests/net.py http tls              # HTTP and TLS against servers of this computer, with every kind of trouble
azzroid --do "until 30000 CHECKS" tests/apps/out/pages.apk        # what a page in a WebView may not do
tests/web.py                       # OkHttp and Retrofit with HTTP/2 and WebSockets (needs node and openssl)
tests/vm.py DIR                    # installs the package on SigerOS in QEMU and uses apps there; pictures go to DIR
```

## Licence

Azzroid is under the [MIT licence](LICENSE). The fonts, the certificates and the other data that come from elsewhere have
their own, which [THIRD-PARTY.md](THIRD-PARTY.md) lists. No code or picture from Android is included, only names, numbers
and types from its public interface, which every APK refers to. Android is a trademark of Google LLC; Azzroid has nothing
to do with Google.
