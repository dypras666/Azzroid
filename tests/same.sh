#!/bin/sh
# Run the same Java code on the JDK of this computer and on Azzroid, and show where the results differ.
#   tests/same.sh            everything in tests/same/src
#   tests/same.sh Streams    only this class
# Each class there has a method `static void run(Out o) throws Exception` that prints what it finds.
set -eu
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
TOOLS=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | head -1)
AZZROID=${AZZROID:-../target/fast/azzroid}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
names=${*:-$(cd same/src && ls | grep -Ev '^(Out|Pems|RandomXml)[.]java$' | sed 's/\.java$//')}
mkdir -p "$tmp/src" "$tmp/jvm" "$tmp/app" "$tmp/dex" "$tmp/data/id.azzura.test.same/data/files"
{
    echo 'package same; public class Main { public static void run(java.io.File out) throws Exception { try (java.io.FileOutputStream f = new java.io.FileOutputStream(out)) {'
    for n in $names; do echo "f.write(Out.of(\"$n\", $n::run).getBytes(\"UTF-8\"));"; done
    echo '} } public static void main(String[] a) throws Exception { System.setProperty("user.language", "en"); run(new java.io.File(a[0])); } }'
} > "$tmp/src/Main.java"
files=$(ls same/src/*.java) # all, because some use others
javac -nowarn -Xlint:none -d "$tmp/jvm" $files "$tmp/src/Main.java"
java -Duser.language=en -Duser.country=US -Duser.timezone=UTC -Dfile.encoding=UTF-8 -cp "$tmp/jvm" same.Main "$tmp/jdk.txt"
javac -nowarn -Xlint:none --release 17 -cp "$JAR" -d "$tmp/app" $files "$tmp/src/Main.java" same/app/MainActivity.java
"$TOOLS/aapt2" link -I "$JAR" --manifest same/app/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 -o "$tmp/same.apk"
find "$tmp/app" -name '*.class' > "$tmp/list"
# For a new Android, or d8 puts its own code in place of calls that older ones lack, and that would be tested instead.
"$TOOLS/d8" --min-api 34 --lib "$JAR" --output "$tmp/dex" @"$tmp/list" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
(cd "$tmp/dex" && zip -q ../same.apk classes*.dex)
if [ -n "${KEEP:-}" ]; then cp "$tmp/same.apk" "$KEEP"; fi
TZ=UTC "$AZZROID" --data "$tmp/data" --lang en --verbose --do "until ${LIMIT:-60000} DONE" "$tmp/same.apk" || exit 1
if diff -a -u -L jdk -L azzroid "$tmp/jdk.txt" "$tmp/data/id.azzura.test.same/data/files/out.txt"; then echo "the same: $(grep -vc '^==' "$tmp/jdk.txt") lines"; else exit 1; fi
