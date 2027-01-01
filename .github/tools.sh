#!/bin/bash
set -euo pipefail

cat /usr/lib/x86_64-linux-gnu/libLLVM.so.19.1 > /dev/null 2>&1 &
sudo mkdir -p /opt/aside
# https://github.com/actions/runner-images/tree/main/images/ubuntu/scripts/build
for unused in /usr/local/include /usr/local/lib/libsourcekitdInProc.so; do
    if [[ -e $unused ]]; then sudo mv "$unused" /opt/aside/; fi
done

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
printf '/usr/lib/x86_64-linux-gnu/%s\n' blas lapack | sudo tee /etc/ld.so.conf.d/tools.conf > /dev/null
sudo ldconfig
