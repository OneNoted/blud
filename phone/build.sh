#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
root=$PWD
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
jar=$(find "$sdk/platforms" -name android.jar | sort -V | tail -n 1)
release=io.github.onenoted.blud
sign() {
    : "${BLUD_KEYSTORE:?permanent signing key required}" "${BLUD_KEYSTORE_PASS:?signing password required}"
    "$tools/apksigner" sign --ks "$BLUD_KEYSTORE" --ks-pass env:BLUD_KEYSTORE_PASS --out "$2" "$1"
    "$tools/apksigner" verify "$2"
    rm -f "$2.idsig"
}
unsigned=
case ${1:-} in
    --sign) sign "$2" "$3"; exit ;;
    --unsigned) unsigned=$(readlink -f "$2"); shift 2 ;;
esac
id=${BLUD_ID:-$release.next}
if [ -n "$unsigned" ]; then id=$release; fi
case "$id" in
    "$release") : "${BLUD_BUILD:?version code required}" "${BLUD_VERSION:?version name required}"
        test "$BLUD_BUILD" -gt 209
        label=blud ;;
    "$release.next") label="blud next" ;;
    *) exit 2 ;;
esac
out=${TMPDIR:?}/blud-phone
mkdir -p "$out"
exec 9< "$out"
flock 9
blood --frozen check phone
locked() {
    hash=$(awk -v name="\"$1\"" '$1 == "name:" { keep = $2 == name } keep && $1 == "hash:" { split($2, a, /[:"]/); print a[3]; exit }' package.lock)
    test "${#hash}" = 64
    printf '%s/v1/pkgs/%s' "${BLOOD_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/blood}" "$hash"
}
ui=$(locked ui)
host=$(locked ui.android)
work=$(mktemp -d "$out/build.XXXXXXXX")
mkdir -p "$work/pkg" "$work/phone/mac" "$work/phone/android" "$work/assets/fonts" "$work/classes" "$work/apk/lib/arm64-v8a"
cp -R front line t3 package.lock "$work/"
cp -R pkg/qr pkg/leaf pkg/page pkg/picture pkg/marks pkg/vim "$work/pkg/"
cp phone/*.blood "$work/phone/"
native_id=$(printf '%s' "$id" | tr . /)
sed "s|io/github/onenoted/blud|$native_id|g" phone/host.c > "$work/phone/host.c"
sed "s/io\.github\.onenoted\.blud/$id/g" phone/AndroidManifest.xml > "$work/AndroidManifest.xml"
cp "$ui"/ui_*.h "$work/phone/"
cp "$ui/mac/ui_types.h" "$work/phone/mac/"
cp -R "$host/AndroidApp.h" "$host/host" "$work/phone/android/"
cat > "$work/workspace.blood" <<'BLOOD'
Workspace {
    members: ["phone", "front", "line", "t3", "pkg/qr", "pkg/leaf", "pkg/page", "pkg/picture", "pkg/marks", "pkg/vim"]
    grants: [
        Grant { via: ["ui.terminal", "pty"], source: .Blood, allow_ffi: true }
        Grant { via: ["ui.terminal", "http"], source: .Blood, caps: [.Clock, .Fs, .Net, .Process, .Random, .Scheduler] }
        Grant { via: ["ui.terminal", "http", "schedule"], source: .Blood, caps: [.Clock] }
        Grant { via: ["ui.terminal", "tls"], source: .Blood, caps: [.Fs] }
        Grant { via: ["ui.terminal", "http", "tls.io"], source: .Blood, caps: [.Fs, .Net] }
    ]
}
BLOOD
cat > "$work/native" <<'BLOOD'
        common: Link {
            c_sources: ["host.c",
                "android/host/native_activity.c", "android/host/vulkan_android.c",
                "android/host/vulkan_text_android.c", "android/host/text_android.c",
                "android/host/text_atlas_android.c"
            ]
            include_dirs: ["android"]
            c_flags: ["-std=c23", "-DBLOOD_ANDROID_VIEW"]
            libs: ["android", "log", "m", "dl"]
        }
BLOOD
sed -e "/common: Link/d" -e "/symbols:/r $work/native" phone/package.blood > "$work/phone/package.blood"
cp assets/fonts/lucide.txt assets/fonts/Maths.ttf assets/fonts/Inter-*.ttf assets/fonts/JetBrainsMono-*.ttf assets/fonts/Atkinson*.ttf assets/fonts/Geist*.ttf assets/fonts/OpenMonoKinky-*.ttf assets/fonts/Shell*.ttf assets/fonts/Signs.ttf assets/fonts/LucideFull.ttf "$work/assets/fonts/"
install -Dm644 -t "$work/assets/licenses" LICENSE licenses/*.txt assets/fonts/LucideFull-LICENSE.txt assets/fonts/OFL.txt
reader=$(sh phone/reader.sh)
mkdir -p "$work/gen"
cp -R phone/res "$work/"
mkdir -p "$work/res/raw"
cp assets/sounds/*.wav "$work/res/raw/"
printf '<resources><string name="label">%s</string></resources>\n' "$label" > "$work/res/values/label.xml"
for source in phone/*.java; do
    sed "s/io\.github\.onenoted\.blud/$id/g" "$source" > "$work/gen/${source##*/}"
done
if [ "$id" = "$release.next" ] && [ "${BLUD_PHONE_CHECKS:-0}" = 1 ]; then
    sed "s/io\.github\.onenoted\.blud/$id/g" phone/checks/HostCheck.java > "$work/gen/HostCheck.java"
    sed -i "s|</manifest>|<instrumentation android:name=\".HostCheck\" android:targetPackage=\"$id\" /></manifest>|" "$work/AndroidManifest.xml"
fi
measure=false
if [ "${BLUD_FRAME_LOG:-0}" = 1 ]; then measure=true; fi
published=false
if [ "$id" = "$release" ]; then published=true; fi
printf 'package %s; final class Measure { static final boolean ENABLED = %s, PUBLISHED = %s; }\n' "$id" "$measure" "$published" > "$work/gen/Measure.java"
cd "$work"
blood pkg lock
if [ "${1:-}" = --fast ]; then set -- --dev; else set -- --opt s; fi
env -u BLOOD_CC ANDROID_HOME="$sdk" blood --slot phone build "$@" phone --emit cdylib --target android-arm64 -o apk/lib/arm64-v8a/libpocket.so
"$tools/aapt2" compile --dir res -o res.zip
"$tools/aapt2" link res.zip --java gen -o base.apk -I "$jar" --manifest AndroidManifest.xml -A assets -0 ttf --min-sdk-version 28 --target-sdk-version 37 --version-code "${BLUD_BUILD:-1}" --version-name "${BLUD_VERSION:-0.1}"
find gen "$host/java" -name '*.java' > java.inputs
javac -source 17 -target 17 -nowarn -classpath "$jar:$reader" -d classes @java.inputs
find classes -name '*.class' > dex.inputs
"$tools/d8" --release --min-api 28 --lib "$jar" --output apk @dex.inputs "$reader"
(cd apk && zip -q -0 ../base.apk lib/arm64-v8a/libpocket.so && zip -q ../base.apk classes.dex)
"$tools/zipalign" -f -P 16 4 base.apk aligned.apk
if [ -n "$unsigned" ]; then
    mv aligned.apk "$unsigned"
    exit
fi
if [ "$id" = "$release" ]; then
    sign aligned.apk "$out/blud.apk"
    exit
fi
key=${BLUD_PHONE_KEY:-$out/debug.keystore}
if [ ! -f "$key" ]; then
    keytool -genkeypair -keystore "$key" -storepass android -alias pocket -keyalg RSA -keysize 2048 -validity 365 -dname CN=Blud
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$out/probe.apk" aligned.apk
"$tools/aapt2" dump badging "$out/probe.apk" | head -n 1
ls -l "$out/probe.apk"
