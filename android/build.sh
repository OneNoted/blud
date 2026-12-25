#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(dirname "$here")
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
jar=$(ls -d "$sdk"/platforms/android-*/android.jar | sort -V | tail -1)
out=$root/dist/android
key=${BLUD_KEYSTORE:-$out/debug.keystore}
pass=${BLUD_KEYSTORE_PASS:-android}
debug=
[ "${1:-}" = --debug ] && debug=--debug-mode

mkdir -p "$out"
rm -rf "$out/work"
mkdir -p "$out/work/apk/lib/arm64-v8a" "$out/work/assets/fonts" "$out/work/gen" "$out/work/classes"

cd "$root"
blood build droid --emit cdylib --target android-arm64 -o "$out/work/apk/lib/arm64-v8a/libblud.so"
cp assets/fonts/*.ttf "$out/work/assets/fonts/"
mkdir -p "$out/work/assets/plates"
cp assets/plates/plates.js "$out/work/assets/plates/"

cd "$out/work"
"$tools/aapt2" compile --dir "$here/res" -o res.zip
"$tools/aapt2" link $debug -o base.apk -I "$jar" --manifest "$here/AndroidManifest.xml" --java gen -A assets -0 ttf \
    --min-sdk-version 28 --target-sdk-version 36 --version-code "${BLUD_BUILD:-1}" --version-name "${BLUD_VERSION:-0.1.0}" res.zip
find gen "$here/java" "$root/pkg/ui/android/java" -name '*.java' > sources
javac -nowarn -XDsuppressNotes -Xlint:-options -source 17 -target 17 -classpath "$jar" -d classes @sources
find classes -name '*.class' > found
"$tools/d8" --release --min-api 28 --lib "$jar" --output apk @found
cp base.apk full.apk
(cd apk && zip -q -0 ../full.apk lib/arm64-v8a/libblud.so && zip -q ../full.apk classes.dex)
"$tools/zipalign" -f -P 16 4 full.apk aligned.apk
[ -f "$key" ] || keytool -genkeypair -keystore "$key" -storepass "$pass" -alias blud -keyalg RSA -keysize 2048 -validity 10000 -dname CN=blud 2>/dev/null
"$tools/apksigner" sign --ks "$key" --ks-pass "pass:$pass" --out "$out/blud.apk" aligned.apk
rm -rf "$out/work" "$out/blud.apk.idsig"
ls -l "$out/blud.apk"
