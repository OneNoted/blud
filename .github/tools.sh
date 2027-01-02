#!/bin/bash
set -euo pipefail

lay() { sudo tar -x -C / --keep-directory-symlink; }
here=$HOME/.cache/blud-tools
kept=$here/system.tar
if [[ ! -f $kept ]]; then
    PATH=/usr/bin:/bin tools/setup.sh &
    graphics=$!
    .github/blood.sh &
    blood=$!
    read -ra names < <(.github/dependencies.sh names)
    mkdir -p "$here"
    .github/unpack.sh "${names[@]}" > "$kept.part"
    wait "$graphics"
    wait "$blood"
    PATH="$HOME/.blood/bin:$PATH" BLOOD_PKG_CACHE=$here/pkgs blood pkg fetch
    for jar in reader api; do TMPDIR=$here sh phone/$jar.sh; done
    XDG_CACHE_HOME=$here sh tools/explore/bombadil.sh
    mv "$kept.part" "$kept"
fi
lay < "$kept"
if (($#)); then .github/unpack.sh "$@" | lay; fi
sudo ln -sf clang-19 /usr/bin/clang
sudo ln -sf blas/libblas.so.3 lapack/liblapack.so.3 /usr/lib/x86_64-linux-gnu/
