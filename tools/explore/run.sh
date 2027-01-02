#!/bin/sh
set -eu
usage() { echo "usage: tools/explore/run.sh [desktop|phone|phone-open] [MINUTES], or prove [LAYOUT SEED [good|RULE] [--reproduce TRACE]]" >&2; exit 2; }
here=$(cd "$(dirname "$0")" && pwd -P)
root=$(cd "$here/../.." && pwd -P)
what=${1:-desktop}
minutes=${2:-5}
case $what in desktop|phone|phone-open|prove) ;; *) usage ;; esac
if [ "$what" != prove ]; then
    case $minutes in ''|*[!0-9.]*) usage ;; esac
fi

BOMBADIL=$(sh "$here/bombadil.sh")
export BOMBADIL

if [ "$what" = prove ]; then shift; exec python3 "$here/prove.py" "$@"; fi

cd "$root"
if [ -z "${BLUD_EXPLORE:-}" ]; then
    BLUD_EXPLORE=$root/dist/blud-explore
    "$here/build"
fi
out=${EXPLORE_OUT:-$root/dist/explore}
exec python3 "$here/hunt.py" "$BLUD_EXPLORE" "$what" "$minutes" --out "$out" --seed "${EXPLORE_SEED:-1}"
