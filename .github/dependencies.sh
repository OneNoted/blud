#!/bin/sh
set -eu

export DEBIAN_FRONTEND=noninteractive
task=${1:-build}
archives=${2:-}
if [ "$task" = media ]; then
  set -- bubblewrap ffmpeg poppler-utils
else
  set -- patchelf
fi
if [ -n "$archives" ] && [ -f "$archives/ready" ]; then
  apt-get install -qq -y --no-install-recommends "$archives"/*.deb >/dev/null
else
  if [ -n "$archives" ] && [ -f /etc/apt/sources.list.d/ubuntu.sources ]; then
    apt-get -o Dir::Etc::sourcelist=sources.list.d/ubuntu.sources -o Dir::Etc::sourceparts=- update -qq
  else
    apt-get update -qq
  fi
  set -- install -qq -y --no-install-recommends \
    ca-certificates clang-19 curl fonts-dejavu-core git lld-19 mesa-vulkan-drivers unzip \
    libfontconfig-dev libfreetype-dev libharfbuzz-dev \
    libwayland-dev libxcb1-dev libxcb-randr0-dev libxkbcommon-dev "$@"
  if [ -n "$archives" ]; then
    mkdir -p "$archives"
    apt-get -o Dir::Cache::archives="$archives" --download-only "$@"
    apt-get install -qq -y --no-install-recommends "$archives"/*.deb >/dev/null
    touch "$archives/ready"
  else
    apt-get "$@" >/dev/null
  fi
fi
ln -sf clang-19 /usr/bin/clang

[ "$task" = build ] || exit 0
pack=$(mktemp -d)
curl -fsSL --retry 3 https://github.com/goreleaser/nfpm/releases/download/v2.49.2/nfpm_2.49.2_Linux_x86_64.tar.gz -o "$pack/nfpm.tar.gz"
echo "494554fc9105c0bcea5c5e8e6cb9b4ac155ff5b22f27501c9e9e8d8803ca1c15  $pack/nfpm.tar.gz" | sha256sum -c --quiet
tar -xzf "$pack/nfpm.tar.gz" -C /usr/local/bin nfpm
rm -rf "$pack"
