fn main() {
    println!("cargo:rerun-if-changed=build.rs");
    // Windows on macOS belong to the main thread, and deeply nested apps need more stack than it usually gets: as much as host::STACK.
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("macos") { println!("cargo:rustc-link-arg-bins=-Wl,-stack_size,0x4000000") }
}
