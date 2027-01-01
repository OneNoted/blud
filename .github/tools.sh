#!/bin/bash
set -euo pipefail

kept=$HOME/.cache/blud-tools/system.tar
if [[ ! -f $kept ]]; then
    work=$(mktemp -d)
    PATH=/usr/bin:/bin tools/setup.sh &
    graphics=$!
    .github/blood.sh &
    blood=$!
    mkdir -p "$work"/{lists,archives}/partial "$work"/root/{usr/bin,etc/ld.so.conf.d} "${kept%/*}"
    apt=(
        apt-get -qq -o Debug::NoLocking=1 -o Dir::State::Lists="$work/lists"
        -o Dir::Cache::archives="$work/archives" -o Dir::Cache::pkgcache= -o Dir::Cache::srcpkgcache=
        -o Dir::Etc::sourcelist=sources.list.d/ubuntu.sources -o Dir::Etc::sourceparts=-
    )
    "${apt[@]}" update
    read -ra names < <(.github/dependencies.sh names)
    "${apt[@]}" install -y --no-install-recommends --download-only "${names[@]}"
    printf '%s\0' "$work"/archives/*.deb | xargs -0 -P 4 -I{} dpkg-deb -x {} "$work/root"
    ln -s clang-19 "$work/root/usr/bin/clang"
    printf '/usr/lib/x86_64-linux-gnu/%s\n' blas lapack > "$work/root/etc/ld.so.conf.d/tools.conf"
    rm -rf "$work"/root/usr/share/{doc,man,locale}
    tar -cf "$kept" --owner=0 --group=0 -C "$work/root" .
    wait "$graphics"
    wait "$blood"
fi
sudo tar -xf "$kept" -C / --keep-directory-symlink
sudo ldconfig
