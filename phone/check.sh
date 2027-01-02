#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d "${TMPDIR:-${RUNNER_TEMP:-.}}/blud-check.XXXXXX")
out=$(realpath "$out")
trap 'wait; rm -rf "$out"' EXIT
reader=$(TMPDIR="${TMPDIR:-$out}" sh reader.sh)
run() { java -cp "$1:$reader${jar:+:$jar}" "io.github.onenoted.blud.$2Check" "$3"; }
jar=
(
    mkdir "$out/plain"
    javac -J-XX:TieredStopAtLevel=1 --release 17 -cp "$reader" -d "$out/plain" DeskWrites.java checks/DeskWritesCheck.java Lines.java Shares.java Reading.java \
        checks/LinesCheck.java checks/SharesCheck.java checks/ReadingCheck.java
    for check in DeskWrites Lines Shares; do run "$out/plain" "$check" "$out"; done
    run "$out/plain" Reading checks/codes
) &
plain=$!
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
if [ -d "$sdk/platforms" ]; then
    jar=$(printf '%s\n' "$sdk"/platforms/*/android.jar | sort -V | tail -n 1)
    [ -f "$jar" ] || jar=
fi
if [ -z "$jar" ]; then
    wait "$plain"
    echo 'Android checks require platform jars. Set ANDROID_HOME to an Android SDK with a platform installed.' >&2
    exit 1
fi
host=$(awk -F'"' '/name: "ui.android"/ { found=1 } found && /hash:/ { print substr($2,8); exit }' ../package.lock)
cache=${BLOOD_CACHE_DIR:-${BLOOD_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/blood}}
ui=${BLOOD_PKG_CACHE:-$cache/v1/pkgs}/$host/java
tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
mkdir "$out/app"
cp -R res "$out/res"
printf '<resources><string name="label">blud</string></resources>\n' > "$out/res/values/label.xml"
"$tools/aapt2" compile --dir "$out/res" -o "$out/res.zip"
"$tools/aapt2" link "$out/res.zip" --java "$out/app" -o "$out/app.apk" -I "$jar" --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 37
"$tools/aapt2" dump xmltree --file AndroidManifest.xml "$out/app.apk" | grep -Eq ':launchMode\([^)]*\)=(0x0*)?2$'
printf 'package io.github.onenoted.blud; final class Measure { static final boolean ENABLED=false, PUBLISHED=false; }\n' > "$out/app/Measure.java"
find "$ui" "$out/app" -name '*.java' ! -name BloodEditor.java > "$out/app.list"
javac -J-XX:TieredStopAtLevel=1 --release 17 -nowarn -cp "$jar:$reader" -d "$out/app" ./*.java checks/HostCheck.java checks/VaultCheck.java @"$out/app.list" &
app=$!
find checks/pipe -name '*.java' > "$out/stubs.list"
javac -J-XX:TieredStopAtLevel=1 --release 17 -nowarn -cp "$jar" -d "$out" Pipe.java ToolFile.java Wire.java checks/ToolFileCheck.java checks/PipeCheck.java @"$out/stubs.list"
keytool -genkeypair -keystore "$out/key" -storetype PKCS12 -storepass changeit -alias a -keyalg EC -groupname secp256r1 -dname CN=localhost -ext san=dns:localhost -validity 2
run "$out" ToolFile "$out"
run "$out" Pipe "$out/key"
wait "$app"
sh check-api.sh "$out/app"
wait "$plain"
