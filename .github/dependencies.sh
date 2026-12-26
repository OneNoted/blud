#!/bin/sh
set -eu

export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -qq -y --no-install-recommends \
  ca-certificates clang-19 curl fonts-dejavu-core git lld-19 mesa-vulkan-drivers patchelf unzip \
  libdbus-1-dev libfontconfig-dev libfreetype-dev libharfbuzz-dev \
  libwayland-dev libxcb-randr0-dev libxcb1-dev libxkbcommon-dev >/dev/null
ln -sf /usr/bin/clang-19 /usr/local/bin/clang
