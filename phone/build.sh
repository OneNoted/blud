#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
tools=$sdk/build-tools/36.0.0 jar=$sdk/platforms/android-37.0/android.jar
if [ ! -d "$tools" ] || [ ! -f "$jar" ]; then
    case ${1:-} in --ready|--stamp) echo "a release needs build-tools 36.0.0 and platform android-37.0 in $sdk" >&2; exit 1 ;; esac
    tools=$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)
    jar=$(printf '%s\n' "$sdk"/platforms/*/android.jar | sort -V | tail -n 1)
fi
release=io.github.onenoted.blud
sign() {
    : "${BLUD_KEYSTORE:?permanent signing key required}" "${BLUD_KEYSTORE_PASS:?signing password required}"
    "$tools/apksigner" sign --ks "$BLUD_KEYSTORE" --ks-pass env:BLUD_KEYSTORE_PASS --out "$2" "$1"
    "$tools/apksigner" verify "$2"
    rm -f "$2.idsig"
}
link() {
    "$tools/aapt2" link res.zip -o "$1" -I "$jar" --manifest AndroidManifest.xml -0 ttf --min-sdk-version 28 --target-sdk-version 37 --version-name "$2" --version-code "$3" ${4:+--java "$4"} ${5:+-A "$5"}
}
stamp() {
    test "$3" -gt 209
    work=$(mktemp -d)
    trap 'rm -rf "$work"' EXIT
    tar -xf "$1" -C "$work"
    cd "$work"
    link linked.apk "$2" "$3"
    mkdir linked
    unzip -q linked.apk AndroidManifest.xml resources.arsc -d linked
    unzip -p phone.apk resources.arsc | cmp - linked/resources.arsc
    (cd linked && zip -qX ../phone.apk AndroidManifest.xml)
    "$tools/zipalign" -f -P 16 4 phone.apk aligned.apk
    "$tools/aapt2" dump badging aligned.apk | head -n 1 | grep -qF "package: name='$release' versionCode='$3' versionName='$2' "
    sign aligned.apk "$4"
}
ready=
case ${1:-} in
    --stamp) stamp "$(readlink -f "$2")" "$3" "$4" "$(readlink -f "$5")"; exit ;;
    --ready) ready=$(readlink -f "$2"); shift 2 ;;
esac
id=${BLUD_ID:-$release.next}
if [ -n "$ready" ]; then id=$release BLUD_VERSION=0.0.0 BLUD_BUILD=1; fi
case "$id" in
    "$release") : "${BLUD_BUILD:?version code required}" "${BLUD_VERSION:?version name required}"
        test -n "$ready" || test "$BLUD_BUILD" -gt 209
        label=blud ;;
    "$release.next") label="blud next" ;;
    *) exit 2 ;;
esac
out=${TMPDIR:?}/blud-phone
mkdir -p "$out"
exec 8< "$out"
flock 8
blood --frozen check phone
unset BLOOD_DB
cache=${BLOOD_CACHE_DIR:-${BLOOD_CACHE:-${XDG_CACHE_HOME:-$HOME/.cache}/blood}}
packages=${BLOOD_PKG_CACHE:-$cache/v1/pkgs}
locked() {
    hash=$(awk -v name="\"$1\"" '$1 == "name:" { keep = $2 == name } keep && $1 == "hash:" { split($2, a, /[:"]/); print a[3]; exit }' package.lock)
    test "${#hash}" = 64
    printf '%s/%s' "$packages" "$hash"
}
ui=$(locked ui)
host=$(locked ui.android)
work=$cache/blud-android/$id
(umask 077; mkdir -p "$work")
test ! -L "$cache/blud-android"
test ! -L "$work"
exec 7< "$work"
flock 7
find "$work" -mindepth 1 -delete
trap 'wait; find "$work" -mindepth 1 -delete' EXIT
mkdir -p "$work/pkg" "$work/phone/mac" "$work/phone/android" "$work/assets/fonts" "$work/classes" "$work/apk/lib/arm64-v8a"
cp -R front hand line t3 package.lock "$work/"
cp -R pkg/qr pkg/leaf pkg/page pkg/picture pkg/marks pkg/vim "$work/pkg/"
cp phone/*.blood "$work/phone/"
native_id=$(printf '%s' "$id" | tr . /)
sed -i "s|io/github/onenoted/blud|$native_id|g;s|Java_io_github_onenoted_blud_|Java_$(printf %s "$id" | tr . _)_|g" "$work"/phone/*.blood
cp phone/host.c "$work/phone/"
if [ "$id" = "$release.next" ] && [ "${BLUD_EMULATOR:-0}" = 1 ]; then cat phone/checks/emulator.c >> "$work/phone/host.c"; fi
sed "s/io\.github\.onenoted\.blud/$id/g" phone/AndroidManifest.xml > "$work/AndroidManifest.xml"
cp "$ui"/ui_*.h "$work/phone/"
cp "$ui/mac/ui_types.h" "$work/phone/mac/"
cp -R "$host/AndroidApp.h" "$host/host" "$work/phone/android/"
cat > "$work/workspace.blood" <<'BLOOD'
Workspace {
    members: ["phone", "front", "hand", "line", "t3", "pkg/qr", "pkg/leaf", "pkg/page", "pkg/picture", "pkg/marks", "pkg/vim"]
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
    for check in HostCheck VaultCheck; do sed "s/io\.github\.onenoted\.blud/$id/g" "phone/checks/$check.java" > "$work/gen/$check.java"; done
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
env -u BLOOD_CC ANDROID_HOME="$sdk" blood --slot phone build "$@" phone --emit cdylib --target android-arm64 -o apk/lib/arm64-v8a/libpocket.so &
native=$!
"$tools/aapt2" compile --dir res -o res.zip
link base.apk "${BLUD_VERSION:-0.1}" "${BLUD_BUILD:-1}" gen assets
find gen "$host/java" -name '*.java' ! -path "$host/java/*/BloodEditor.java" > java.inputs
javac -source 17 -target 17 -nowarn -classpath "$jar:$reader" -d classes @java.inputs
find classes -name '*.class' > dex.inputs
"$tools/d8" --release --min-api 28 --lib "$jar" --output apk @dex.inputs "$reader"
wait "$native"
(cd apk && zip -q -0 ../base.apk lib/arm64-v8a/libpocket.so && zip -q ../base.apk classes.dex)
"$tools/zipalign" -f -P 16 4 base.apk aligned.apk
if [ -n "$ready" ]; then
    mv aligned.apk phone.apk
    tar -cf "$ready" phone.apk res.zip AndroidManifest.xml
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
