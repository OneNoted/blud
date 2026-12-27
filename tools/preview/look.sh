#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
out=${2:-$root/dist/look-out}
mkdir -p "$out" "$root/dist"
cd "$root"
stamp=dist/.look-built
changed() {
    [ -x dist/look ] && [ -e "$stamp" ] || return 0
    [ -n "$(find app android line pkg assets tools/preview workspace.blood package.lock -newer "$stamp" -print -quit)" ]
}
if [ -z "${LOOK_KEEP:-}" ] && changed; then
    : > "$stamp.new"
    BLOOD_CC="${BLOOD_CC:-$root/vendor/wgpu/bin/clang}" blood --slot preview build --dev preview.main -o dist/look
    mv "$stamp.new" "$stamp"
fi
cp "$1" "$out/script"
room=$(mktemp -d)
trap 'rm -rf "$room"' EXIT
env -u WAYLAND_DISPLAY -u DISPLAY XDG_RUNTIME_DIR="$room" LOOK_DIR="$out" LOOK_SCRIPT=script LOOK_FONTS="$root/assets/fonts" LOOK_SIZE="${LOOK_SIZE:-360 840}" dist/look
