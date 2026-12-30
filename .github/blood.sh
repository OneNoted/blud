#!/bin/sh
set -eu

version=$(sed -n 's|.*refs/tags/v\([0-9.]*\)".*|\1|p' package.lock | sort -u)
installer=$(mktemp)
curl -fsSL --retry 5 --retry-all-errors "https://raw.githubusercontent.com/anomalyco/blood/v$version/tools/install/install.sh" -o "$installer"
sh "$installer" --version "$version"
rm "$installer"
