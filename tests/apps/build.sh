#!/bin/sh
# Build the small test apps into tests/apps/out/*.apk. Needs the Android SDK build tools and javac.
# What an app's libs.txt names, and the Kotlin compiler for those with Kotlin code, is taken from Gradle's cache.
set -eu
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
TOOLS=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
JAR=$(ls -d "$SDK"/platforms/android-*/android.jar | sort -V | head -1)
CACHE=${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1
# The newest one there is.
jar() { find "$CACHE/$1/$2" -name "$2-[0-9]*.jar" ! -name '*-sources.jar' 2> /dev/null | sort -V | tail -1; }
mkdir -p out
for app in ${*:-language counter snake}; do
    tmp=out/$app.build
    rm -rf "$tmp"
    mkdir -p "$tmp/classes" "$tmp/dex" "$tmp/gen" "$tmp/lib"
    : > "$tmp/jars"
    extra=
    set --
    if [ -f "$app/libs.txt" ]; then
        while IFS=: read -r group name version; do
            f=$(find "$CACHE/$group/$name/$version" -name "$name-$version.?ar" | head -1)
            if [ -z "$f" ]; then echo "$group:$name:$version is not in $CACHE" >&2; exit 1; fi
            case $f in
            *.jar) echo "$f" >> "$tmp/jars" ;;
            *)
                d=$tmp/lib/$name
                mkdir -p "$d"
                unzip -q "$f" -d "$d"
                echo "$PWD/$d/classes.jar" >> "$tmp/jars"
                pkg=$(sed -n 's/.*package="\([^"]*\)".*/\1/p' "$d/AndroidManifest.xml" | head -1)
                if [ -s "$d/R.txt" ]; then extra="$extra:$pkg"; fi
                if [ -d "$d/res" ] && [ -n "$(ls "$d/res")" ]; then "$TOOLS/aapt2" compile --dir "$d/res" -o "$d/res.zip"; set -- "$@" -R "$d/res.zip"; fi
                ;;
            esac
        done < "$app/libs.txt"
        if [ -n "$extra" ]; then set -- "$@" --extra-packages "${extra#:}"; fi
    fi
    if [ -d "$app/res" ]; then "$TOOLS/aapt2" compile --dir "$app/res" -o "$tmp/res.zip"; set -- "$@" -R "$tmp/res.zip"; fi
    if [ -d "$app/assets" ]; then set -- "$@" -A "$app/assets"; fi
    "$TOOLS/aapt2" link --auto-add-overlay -I "$JAR" --manifest "$app/AndroidManifest.xml" --java "$tmp/gen" --min-sdk-version 24 --target-sdk-version 34 -o "$tmp/app.apk" "$@"
    find "$app/src" "$tmp/gen" -name '*.java' > "$tmp/sources"
    # Files from elsewhere below tests/ that an app uses too.
    if [ -f "$app/sources.txt" ]; then sed "s|^|$PWD/../|" "$app/sources.txt" >> "$tmp/sources"; fi
    cp=$(tr '\n' ':' < "$tmp/jars")
    if [ -n "$(find "$app/src" -name '*.kt')" ]; then
        k=
        for lib in org.jetbrains.kotlin/kotlin-compiler-embeddable org.jetbrains.kotlin/kotlin-stdlib org.jetbrains.kotlin/kotlin-script-runtime org.jetbrains.kotlin/kotlin-reflect org.jetbrains.kotlin/kotlin-daemon-embeddable org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm org.jetbrains/annotations org.jetbrains.intellij.deps/trove4j; do k=$k:$(jar "${lib%/*}" "${lib#*/}"); done
        java -Xmx700m -cp "${k#:}" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 11 -cp "$JAR:$cp" -d "$tmp/classes" "$app/src" "$tmp/gen" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
    fi
    javac -nowarn -Xlint:none --release 11 -cp "$JAR:$cp:$tmp/classes" -d "$tmp/classes" @"$tmp/sources" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
    find "$tmp/classes" -name '*.class' > "$tmp/list"
    cat "$tmp/jars" >> "$tmp/list"
    "$TOOLS/d8" --min-api 24 --lib "$JAR" --output "$tmp/dex" @"$tmp/list" 2> "$tmp/log" || { cat "$tmp/log" >&2; exit 1; }
    (cd "$tmp/dex" && zip -q ../app.apk classes*.dex)
    mv "$tmp/app.apk" "out/$app.apk"
    rm -rf "$tmp"
    echo "out/$app.apk"
done
