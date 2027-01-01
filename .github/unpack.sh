#!/bin/bash
set -euo pipefail

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{lists,archives}/partial "$work/root"
apt=(
    apt-get -qq -o Debug::NoLocking=1 -o Dir::State::Lists="$work/lists"
    -o Dir::Cache::archives="$work/archives" -o Dir::Cache::pkgcache= -o Dir::Cache::srcpkgcache=
    -o Dir::Etc::sourcelist=sources.list.d/ubuntu.sources -o Dir::Etc::sourceparts=-
)
{
    "${apt[@]}" update
    "${apt[@]}" install -y --no-install-recommends --download-only "$@"
} >&2
printf '%s\0' "$work"/archives/*.deb | xargs -0 -P 4 -I{} dpkg-deb -x {} "$work/root"
tar -c --owner=0 --group=0 --exclude=./usr/share/{doc,man,locale} -C "$work/root" .
