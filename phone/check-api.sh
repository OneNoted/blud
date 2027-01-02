#!/bin/sh
set -eu
cd "$(dirname "$0")"
app=$1
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
new=${ANDROID_JAR_37:-$sdk/platforms/android-37.0/android.jar}
work=$(mktemp -d "${TMPDIR:-${RUNNER_TEMP:-.}}/blud-api.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
old=$(TMPDIR="${TMPDIR:-$work}" sh api.sh)
check() {
    javap -J-XX:TieredStopAtLevel=1 -p -s "$1" | awk -v name="$2" -v sig="$3" -v shared="$4" '
        !/descriptor:/ && /\(/ { found = index($0, " " name "(") && (($0 ~ / static /) == (shared == "true")) }
        /descriptor:/ && found && $2 == sig { good = 1 }
        END { exit !good }
    ' || { echo "Missing $2 $3 in $1" >&2; exit 1; }
}
awk -F'"' '/Java.bind\(\./ {
    if (NF != 7 || $7 !~ /^, (true|false)\)/) exit 1
    gsub(/[$][$]/, "$", $2)
    gsub(/[$][$]/, "$", $6)
    print $2, $4, $6, ($7 ~ /true/ ? "true" : "false")
}' android.blood > "$work/methods"
test -s "$work/methods"
while read -r owner name sig shared; do
    if [ "$name" = "<init>" ]; then name=$(printf "%s" "$owner" | tr / .); fi
    case "$owner" in
        io/github/onenoted/blud/*) check "$app/$owner.class" "$name" "$sig" "$shared" ;;
        *) for jar in "$old" "$new"; do check "jar:file:$(realpath "$jar")!/$owner.class" "$name" "$sig" "$shared"; done ;;
    esac
done < "$work/methods"
