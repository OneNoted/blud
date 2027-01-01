#!/bin/sh
set -eu
usage() { echo "usage: tools/explore/run.sh [desktop|phone|phone-open] [MINUTES], or prove" >&2; exit 2; }
here=$(cd "$(dirname "$0")" && pwd -P)
root=$(cd "$here/../.." && pwd -P)
what=${1:-desktop}
minutes=${2:-5}
case $what in desktop|phone|phone-open|prove) ;; *) usage ;; esac
case $minutes in ''|*[!0-9.]*) usage ;; esac

if [ -z "${BOMBADIL:-}" ]; then
    case $(uname -sm) in
        "Linux x86_64") name=bombadil-x86_64-linux sum=8c5d4a2963a2856931f3251630c5627b8b5e84cd1c5f02f0198f6db23c00b7a4 ;;
        *) echo "Set BOMBADIL to a bombadil 0.9.0 for this computer." >&2; exit 2 ;;
    esac
    BOMBADIL=${XDG_CACHE_HOME:-$HOME/.cache}/blud-explore/bombadil-0.9.0
    if ! echo "$sum  $BOMBADIL" | sha256sum -c --status 2>/dev/null; then
        mkdir -p "$(dirname "$BOMBADIL")"
        part=$(mktemp "$BOMBADIL.XXXXXX")
        trap 'rm -f "$part"' EXIT
        curl -fsSL --retry 3 -o "$part" "https://github.com/antithesishq/bombadil/releases/download/v0.9.0/$name"
        echo "$sum  $part" | sha256sum -c --status || { echo "The downloaded bombadil is not the expected one." >&2; exit 1; }
        chmod +x "$part"
        mv "$part" "$BOMBADIL"
        trap - EXIT
    fi
fi
export BOMBADIL

if [ "$what" = prove ]; then exec python3 "$here/prove.py"; fi

cd "$root"
if [ -z "${BLUD_EXPLORE:-}" ]; then
    BLUD_EXPLORE=$root/dist/blud-explore
    "$here/build"
fi
out=${EXPLORE_OUT:-$root/dist/explore}
exec python3 "$here/hunt.py" "$BLUD_EXPLORE" "$what" "$minutes" --out "$out" --seed "${EXPLORE_SEED:-1}"
