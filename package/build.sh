#!/bin/bash
# Make package/out/azzroid_VERSION_arm64.deb, for SigerOS and its App Store.
set -euo pipefail
cd "$(dirname "$0")/.."
target=aarch64-unknown-linux-musl
# A Homebrew cargo does not have the targets that rustup installs, so take rustup's.
rustup target list --installed | grep -qx "$target" || rustup target add "$target"
PATH="$(dirname "$(rustup which cargo --toolchain stable)"):$PATH"
export PATH CARGO_TARGET_AARCH64_UNKNOWN_LINUX_MUSL_LINKER=rust-lld
version=$(sed -n 's/^version = "\(.*\)"/\1/p' Cargo.toml | head -1)
cargo build --release --no-default-features --target "$target"
mkdir -p package/out
sed "s/@VERSION@/$version/" package/control.in > package/out/control
cargo run -q --manifest-path vendor/mkdeb/Cargo.toml --target-dir target/tools -- package/out/control "package/out/azzroid_${version}_arm64.deb" \
  "usr/bin/azzroid=target/$target/release/azzroid:755" \
  usr/share/applications/azzroid.desktop=package/azzroid.desktop \
  usr/share/icons/hicolor/256x256/apps/azzroid.png=package/azzroid.png \
  usr/share/doc/azzroid/copyright=package/copyright \
  usr/share/doc/azzroid/THIRD-PARTY.md=THIRD-PARTY.md \
  usr/share/doc/azzroid/Inter-LICENSE.txt=assets/Inter-LICENSE.txt \
  usr/share/doc/azzroid/JetBrainsMono-OFL.txt=assets/JetBrainsMono-OFL.txt
rm package/out/control
