#!/bin/bash
set -euo pipefail

lay() { sudo tar -x -C / --keep-directory-symlink; }
kept=$HOME/.cache/blud-tools/system.tar
if [[ ! -f $kept ]]; then
    PATH=/usr/bin:/bin tools/setup.sh &
    graphics=$!
    .github/blood.sh &
    blood=$!
    read -ra names < <(.github/dependencies.sh names)
    mkdir -p "${kept%/*}"
    .github/unpack.sh "${names[@]}" > "$kept.part"
    wait "$graphics"
    wait "$blood"
    mv "$kept.part" "$kept"
fi
lay < "$kept"
if (($#)); then .github/unpack.sh "$@" | lay; fi
sudo ln -sf clang-19 /usr/bin/clang
sudo ln -sf blas/libblas.so.3 lapack/liblapack.so.3 /usr/lib/x86_64-linux-gnu/
