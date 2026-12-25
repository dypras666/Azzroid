#!/bin/sh
# Compile the parts of the Java library that are written in Java into assets/library.dex.
# Only needed after changing them. Needs the Android SDK build tools and javac.
#   src/java, src/javax ...  replace what the JDK has under the same name, so they are compiled as part of java.base
#   src/android ...          are compiled against the android.jar of the SDK
#   src/sun/misc             comes after java.base, because the JDK has it in another module
#   stubs/                   say what the machine itself provides (src/net and others); they are not part of the library
set -eu
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
TOOLS=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | head -1)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# android.system belongs to the first step because java.net and java.io stand on it.
find src stubs -name '*.java' | grep -v '^src/android/\|^src/sun/' > "$tmp/sources"
find src/android/system -name '*.java' >> "$tmp/sources"
find src/android -name '*.java' | grep -v '^src/android/system/' > "$tmp/sources2" || true
FLAGS="-nowarn -Xlint:none -g:none -XDignore.symbol.file -source 11 -target 11"
javac $FLAGS --patch-module java.base=src:stubs -d "$tmp/classes" @"$tmp/sources"
# The JDK has sun.misc in another module, which must not be in the way.
javac $FLAGS --limit-modules java.base --add-exports java.base/azz=ALL-UNNAMED --patch-module java.base="$tmp/classes" -d "$tmp/classes" src/sun/misc/*.java
if [ -s "$tmp/sources2" ]; then
    # Only the classes of azz and android.system: everything else has the same names in android.jar.
    mkdir -p "$tmp/ours"
    (cd "$tmp/classes" && for d in azz android; do cp -R "$d" ../ours/; done)
    javac $FLAGS --patch-module java.base="$tmp/classes" -cp "$tmp/ours:$JAR" -sourcepath src/android-only -d "$tmp/classes2" @"$tmp/sources2"
fi
for s in $(cd stubs && find . -name '*.java'); do rm -f "$tmp/classes/${s%.java}".class "$tmp/classes/${s%.java}"\$*.class; done
find "$tmp"/classes "$tmp"/classes2 -name '*.class' > "$tmp/list" 2> /dev/null || true
# For a new Android, or d8 replaces calls like List.of() by other ways to do the same: this library is what does it.
"$TOOLS/d8" --release --min-api 33 --lib "$JAR" --output "$tmp" @"$tmp/list" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
cp "$tmp/classes.dex" ../assets/library.dex
ls -l ../assets/library.dex
