#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
root=$(dirname "$here")
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
jar=$(find "$sdk/platforms" -path "*/android-*/android.jar" | sort -V | tail -n 1)
out=$root/dist/android
mkdir -p "$out"
exec 9< "$out"
flock 9
sign() {
    key=${BLUD_KEYSTORE:-$out/debug.keystore}
    if [ -z "${BLUD_KEYSTORE:-}" ] && [ ! -f "$key" ]; then
        keytool -genkeypair -keystore "$key" -storepass android -alias blud -keyalg RSA -keysize 2048 -validity 10000 -dname CN=blud 2>/dev/null
    fi
    BLUD_KEYSTORE_PASS=${BLUD_KEYSTORE_PASS:-android} "$tools/apksigner" sign --ks "$key" --ks-pass env:BLUD_KEYSTORE_PASS --out "$2" "$1"
    rm -f "$2.idsig"
    ls -l "$2"
}

unsigned=
case ${1:-} in
    --sign) sign "$2" "$3"; exit ;;
    --unsigned) unsigned=$(readlink -f "$2"); shift 2 ;;
esac
id=${BLUD_ID:-io.github.onenoted.blud}
debug="" fast=s
for want in "$@"; do
    case $want in
        --debug) debug=--debug-mode ;;
        --fast) fast=dev ;;
        *) echo "usage: android/build.sh [--fast] [--debug]" >&2; exit 2 ;;
    esac
done

zxing=3.5.4
zxing_sum=71de5d89341b5fcf5dd89da7f44e84d825d0e084cdf3ec77c9abe26b0f0ceb13
reader=${BLUD_ZXING:-$out/zxing-core-$zxing.jar}

work=$(mktemp -d "$out/work.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
if [ ! -f "$reader" ] || ! echo "$zxing_sum  $reader" | sha256sum --status -c -; then
    [ -z "${BLUD_ZXING:-}" ] || { echo "invalid ZXing jar: $reader" >&2; exit 1; }
    curl -fsSL "https://repo1.maven.org/maven2/com/google/zxing/core/$zxing/core-$zxing.jar" -o "$work/reader"
    echo "$zxing_sum  $work/reader" | sha256sum -c - >/dev/null
    mv "$work/reader" "$reader"
fi
reader=$(readlink -f "$reader")
mkdir -p "$work/apk/lib/arm64-v8a" "$work/assets/fonts" "$work/gen" "$work/classes"

cd "$root"
if [ "$fast" = dev ]; then set -- --dev; else set -- --opt s; fi
env -u BLOOD_CC ANDROID_HOME="$sdk" BLOOD_JOBS="${BLOOD_JOBS:-12}" BLOOD_JOBSERVER_SLOTS="${BLOOD_JOBSERVER_SLOTS:-12}" blood --slot droid build "$@" droid --emit cdylib --target android-arm64 -o "$work/apk/lib/arm64-v8a/libblud.so"
cp assets/fonts/*.ttf "$work/assets/fonts/"
mkdir -p "$work/assets/plates"
cp assets/plates/plates.js "$work/assets/plates/"
install -Dm644 -t "$work/assets/licenses" LICENSE licenses/*.txt assets/plates/*-LICENSE.txt

cd "$work"
cp -R "$here/res" res
mkdir -p res/raw
cp "$root"/assets/sounds/*.wav res/raw/
[ -z "${BLUD_NEWER:-}" ] || sed -i "s#https://github.com/OneNoted/blud/releases/latest/download/#$BLUD_NEWER#" res/values/values.xml
"$tools/aapt2" compile --dir res -o res.zip
sed "s/io\.github\.onenoted\.blud\.attic/$id.attic/" "$here/AndroidManifest.xml" > AndroidManifest.xml
"$tools/aapt2" link $debug -o base.apk -I "$jar" --manifest AndroidManifest.xml --rename-manifest-package "$id" --java gen -A assets -0 ttf \
    --min-sdk-version 28 --target-sdk-version 36 --version-code "${BLUD_BUILD:-1}" --version-name "${BLUD_VERSION:-0.1.0}" res.zip
find gen "$here/java" "$root/pkg/ui/android/java" -name '*.java' -print0 > sources

compile_dex() {
    xargs -0 javac -nowarn -XDsuppressNotes -Xlint:-options -source 17 -target 17 -classpath "$jar:$reader" -d classes < sources
    unzip -q "$reader" 'com/google/zxing/*' -d zxing
    for part in aztec datamatrix maxicode multi oned pdf417 qrcode/encoder qrcode/QRCodeWriter.class MultiFormatReader.class MultiFormatWriter.class; do rm -rf "zxing/com/google/zxing/$part"; done
    find classes zxing -name '*.class' > found
    "$tools/d8" --release --min-api 28 --lib "$jar" --output apk @found
}

if [ "$fast" = dev ] && [ -f "$tools/lib/d8.jar" ]; then
    {
        javac -version > versions 2>&1
        java -version >> versions 2>&1
        sha256sum versions
        sha256sum "$here/build.sh" "$jar" "$reader" "$tools/d8" "$tools/lib/d8.jar"
        xargs -0 sha256sum < sources
    } > dex.inputs
    if [ -f "$out/classes.dex" ]; then
        cp dex.inputs current
        sha256sum "$out/classes.dex" >> current
    fi
    if cmp -s current "$out/dex.inputs"; then
        cp "$out/classes.dex" apk/
    else
        compile_dex
        cp apk/classes.dex "$out/classes.dex"
        sha256sum "$out/classes.dex" >> dex.inputs
        mv dex.inputs "$out/dex.inputs"
    fi
else
    compile_dex
fi

cp base.apk full.apk
(cd apk && zip -q -0 ../full.apk lib/arm64-v8a/libblud.so && zip -q ../full.apk classes.dex)
"$tools/zipalign" -f -P 16 4 full.apk aligned.apk
if [ -n "$unsigned" ]; then
    mv aligned.apk "$unsigned"
else
    sign aligned.apk "$out/blud.apk"
fi
