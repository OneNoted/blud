#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
bin=${GAUGE_BIN:-$root/dist/gauge}
if [ "$#" -eq 0 ]; then set -- home sheet enter read listen keys swipe leave pages crew marks; fi
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
printf '%s\0' "$@" | env -u WAYLAND_DISPLAY -u DISPLAY xargs -0 -P "${GAUGE_JOBS:-4}" -n1 sh -ec '
    case $3 in ""|*[!a-z]*) echo "invalid scene: $3" >&2; exit 2 ;; esac
    log=$2/$3
    timeout 60 "$1" "$3" 2> "$log" || { cat "$log" >&2; echo "$3 did not finish" >&2; exit 1; }
    grep -qE "[0-9]+[.][0-9]+[[:space:]]+-?[0-9]+[.][0-9]+" "$log" || { cat "$log" >&2; echo "no measurements for $3" >&2; exit 1; }
' sh "$bin" "$out"
for scene do cat "$out/$scene"; done | awk '/^ms unless named/ && header++ || / rows$/ { next } { print }'
