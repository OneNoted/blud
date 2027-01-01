#!/bin/sh
set -eu
reader=${BLUD_ZXING:-${TMPDIR:?}/blud-phone/reader.jar}
sum=71de5d89341b5fcf5dd89da7f44e84d825d0e084cdf3ec77c9abe26b0f0ceb13
if [ ! -f "$reader" ] && [ -z "${BLUD_ZXING:-}" ]; then
    mkdir -p "$(dirname "$reader")"
    part=$(mktemp "$reader.XXXXXX")
    trap 'rm -f "$part"' EXIT
    curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.4/core-3.5.4.jar -o "$part"
    echo "$sum  $part" | sha256sum --status -c -
    mv "$part" "$reader"
fi
echo "$sum  $reader" | sha256sum --status -c - || { echo "Missing or incorrect ZXing reader at $reader" >&2; exit 1; }
realpath "$reader"
