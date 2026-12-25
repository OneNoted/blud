#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
bin=${GAUGE_BIN:-$root/dist/gauge-sym}
room=$(mktemp -d)
trap 'rm -rf "$room"' EXIT
env -u WAYLAND_DISPLAY -u DISPLAY timeout 60 perf record -q -e cycles:u --all-user --user-callchains -g -F 1999 -o "$room/data" "$bin" "$1" 2> /dev/null
perf report -i "$room/data" --children --stdio -g none 2> /dev/null | grep '%' | head -n "${2:-40}" | cut -c1-140
