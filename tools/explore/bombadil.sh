#!/bin/sh
set -eu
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
echo "$BOMBADIL"
