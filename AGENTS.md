# Azzroid: rules for coding agents

- Azzroid (Azzura Android Emulator) is part of the SigerOS family. [SigerOS](https://github.com/dypras666/SigerOS), called AzzrOS before, starts the `azzroid` binary for `.apk` files. Its checkout is expected in `../amrbianos` (or `SIGEROS`).
- Do not create a version tag or a GitHub release, drafts included, unless the owner explicitly orders it.
- Write everything in English: README files, docs, code structure, file and identifier names, comments, commit messages, and log or error messages.
- The interpreter and the framework are written in Rust. Part of the Java library is written in Java (`library/`) and embedded as `assets/library.dex`: run `library/build.sh` after changing it. `AZZROID_LIBRARY=assets/library.dex azzroid …` tries it without building the program again. No JVM and no Android code is included or needed at run time.
- A class is either in Rust (a table in `src/rt`, `src/net` or `src/ui`) or in Java (`library/src`), not in both: the one in Rust would win. Java reaches the machine through the classes of the package `azz`, which are written in Rust and only declared in `library/stubs`. Apps cannot name them.
- Methods that are easier in Java, of a class that is in Rust, are static methods in `library/src/azz/more/` followed by the class's name. After changing classes in Rust run `library/facts.sh`, so that reflection knows them.
- APK files and what comes from the network are untrusted input. Check every offset, never index past what a file claims, and keep app files inside the app's own directory.
- An unsupported Android call must be reported (`--verbose`), not hidden.
- A native that has to wait returns `Stop::Block` after `vm.until`, `vm.sleep` or `vm.until_ready`, and is called again. Never block the program's own thread.
- `tests/same.sh` runs Java code on the JDK and on Azzroid and compares the results.
