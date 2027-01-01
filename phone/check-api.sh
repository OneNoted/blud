#!/bin/sh
set -eu
cd "$(dirname "$0")"
app=$1
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
old=${ANDROID_JAR_28:-$sdk/platforms/android-28/android.jar}
new=${ANDROID_JAR_37:-$sdk/platforms/android-37.0/android.jar}
work=$(mktemp -d "${TMPDIR:-${RUNNER_TEMP:-.}}/blud-api.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
if [ ! -f "$old" ] && [ -z "${ANDROID_JAR_28:-}" ]; then
    old=${TMPDIR:-$work}/blud-phone/android-28.jar
    if [ ! -f "$old" ]; then
        curl -fsSL --retry 3 https://dl.google.com/android/repository/platform-28_r06.zip -o "$work/sdk.zip"
        echo "8452dbbf9668a428abb243c4f02a943b7aa83af3cca627629a15c4c09f28e7bd  $work/sdk.zip" | sha256sum --status -c -
        mkdir -p "$(dirname "$old")"
        unzip -p "$work/sdk.zip" '*/android.jar' > "$work/android.jar"
        mv "$work/android.jar" "$old"
    fi
fi
check() {
    javap -J-XX:TieredStopAtLevel=1 -p -s "$1" | awk -v name="$2" -v sig="$3" -v shared="$4" '
        !/descriptor:/ && /\(/ { found = index($0, " " name "(") && (($0 ~ / static /) == (shared == "true")) }
        /descriptor:/ && found && $2 == sig { good = 1 }
        END { exit !good }
    ' || { echo "Missing $2 $3 in $1" >&2; exit 1; }
}
awk -F'"' '/Java.bind\(\./ {
    if (NF != 7 || $7 !~ /^, (true|false)\)/) exit 1
    print $2, $4, $6, ($7 ~ /true/ ? "true" : "false")
}' android.blood > "$work/methods"
test -s "$work/methods"
while read -r owner name sig shared; do
    case "$owner" in
        io/github/onenoted/blud/*) check "$app/$owner.class" "$name" "$sig" "$shared" ;;
        *) for jar in "$old" "$new"; do check "jar:file:$(realpath "$jar")!/$owner.class" "$name" "$sig" "$shared"; done ;;
    esac
done < "$work/methods"
