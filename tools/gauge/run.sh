#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
bin=${GAUGE_BIN:-$root/dist/gauge}
if [ "$#" -eq 0 ]; then set -- home sheet enter read listen keys swipe leave pages crew marks; fi
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
printf '%s\n' "$@" | env -u WAYLAND_DISPLAY -u DISPLAY xargs -P "${GAUGE_JOBS:-4}" -I{} sh -c 'timeout 60 "$1" "$2" 2> "$3/$2" || echo "$2 did not finish" >> "$3/$2"' sh "$bin" {} "$out"
grep -h '^ms unless named' "$out/$1" || true
for scene in "$@"; do grep -hv '^ms unless named\| rows$' "$out/$scene" || true; done
