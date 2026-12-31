#!/bin/sh
set -eu

export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -qq -y --no-install-recommends \
  ca-certificates clang-19 curl fonts-dejavu-core git lld-19 mesa-vulkan-drivers patchelf unzip \
  libcurl4-openssl-dev libdbus-1-dev libfontconfig-dev libfreetype-dev libharfbuzz-dev \
  libwayland-dev libxcb1-dev libxkbcommon-dev >/dev/null
ln -sf clang-19 /usr/bin/clang

pack=$(mktemp -d)
curl -fsSL --retry 3 https://github.com/goreleaser/nfpm/releases/download/v2.49.2/nfpm_2.49.2_Linux_x86_64.tar.gz -o "$pack/nfpm.tar.gz"
echo "494554fc9105c0bcea5c5e8e6cb9b4ac155ff5b22f27501c9e9e8d8803ca1c15  $pack/nfpm.tar.gz" | sha256sum -c --quiet
tar -xzf "$pack/nfpm.tar.gz" -C /usr/local/bin nfpm
rm -rf "$pack"
