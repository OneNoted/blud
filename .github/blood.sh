#!/bin/sh
set -eu

installer=$(mktemp)
curl -fsSL --retry 5 --retry-all-errors https://raw.githubusercontent.com/anomalyco/blood/HEAD/tools/install/install.sh -o "$installer"
sh "$installer"
rm "$installer"
