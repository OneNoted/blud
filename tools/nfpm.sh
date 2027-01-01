#!/bin/sh
set -eu
pack=${XDG_CACHE_HOME:-$HOME/.cache}/blud-release/nfpm-2.49.2.tar.gz
sum=494554fc9105c0bcea5c5e8e6cb9b4ac155ff5b22f27501c9e9e8d8803ca1c15
if [ ! -f "$pack" ]; then
    mkdir -p "${pack%/*}"
    part=$(mktemp "$pack.XXXXXX")
    trap 'rm -f "$part"' EXIT
    curl -fsSL --retry 3 https://github.com/goreleaser/nfpm/releases/download/v2.49.2/nfpm_2.49.2_Linux_x86_64.tar.gz -o "$part"
    echo "$sum  $part" | sha256sum --status -c -
    mv "$part" "$pack"
fi
echo "$sum  $pack" | sha256sum --status -c - || { echo "remove $pack, it is damaged" >&2; exit 1; }
tar -xzf "$pack" -C "$1" nfpm
