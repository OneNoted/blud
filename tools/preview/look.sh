#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
out=${2:-$root/dist/look-out}
mkdir -p "$out" "$root/dist"
cp "$1" "$out/script"
out=$(cd "$out" && pwd)
cd "$root"
if [ -z "${LOOK_KEEP:-}" ]; then
    BLOOD_CC="${BLOOD_CC:-$root/vendor/wgpu/bin/clang}" blood --slot preview build --dev preview.main -o dist/look
fi
room=$(mktemp -d)
trap 'rm -rf "$room"' EXIT
env -u WAYLAND_DISPLAY -u DISPLAY XDG_RUNTIME_DIR="$room" LOOK_DIR="$out" LOOK_SCRIPT=script LOOK_FONTS="$root/assets/fonts" LOOK_SIZE="${LOOK_SIZE:-360 840}" dist/look
