#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
out=${2:-$root/dist/look-out}
mkdir -p "$out"
cd "$root"
[ -n "${LOOK_KEEP:-}" ] || BLOOD_CC="$root/vendor/wgpu/bin/clang" blood --slot preview build --dev preview.main -o dist/look
cp "$1" "$out/script"
room=$(mktemp -d)
trap 'rm -rf "$room"' EXIT
env -u WAYLAND_DISPLAY -u DISPLAY XDG_RUNTIME_DIR="$room" LOOK_DIR="$out" LOOK_SCRIPT=script LOOK_FONTS="$root/assets/fonts" LOOK_SIZE="${LOOK_SIZE:-360 840}" dist/look
