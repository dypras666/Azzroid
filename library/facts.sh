#!/bin/sh
# Make assets/facts.gz: what members the classes have that Azzroid provides in Rust, for java.lang.reflect.
# To be run again when classes or methods have been added there. Needs the Android SDK and a JDK.
set -eu
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
TOOLS=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | head -1)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
java Facts.java "$JAR" ../src "$tmp/classes"
find "$tmp/classes" -name '*.class' > "$tmp/list"
"$TOOLS/d8" --release --min-api 26 --lib "$JAR" --output "$tmp" @"$tmp/list" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
gzip -9 -n < "$tmp/classes.dex" > ../assets/facts.gz
ls -l ../assets/facts.gz
