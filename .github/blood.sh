#!/bin/sh
set -eu

version=0.0.22
installer=$(mktemp)
curl -fsSL "https://raw.githubusercontent.com/anomalyco/blood/v$version/tools/install/install.sh" -o "$installer"
sh "$installer" --version "$version"
rm "$installer"
