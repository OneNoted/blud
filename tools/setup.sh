#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
version=v29.0.1.1
sum=95a4d90c071005a98d03eab348beaa6b07e16eb00d1dcdb9f8348f75eb97ec5a
dest="$root/vendor/wgpu"
if [ -f "$dest/lib/libwgpu_native.so" ] && [ "$(cat "$dest/version" 2>/dev/null)" = "$version" ]; then
    echo "wgpu-native $version is ready"
    exit 0
fi
mkdir -p "$root/vendor"
tmp=$(mktemp -d "$root/vendor/.wgpu.XXXXXX")
trap 'rm -rf "$tmp"' EXIT
curl -fsSL "https://github.com/gfx-rs/wgpu-native/releases/download/$version/wgpu-linux-x86_64-release.zip" -o "$tmp/wgpu.zip"
echo "$sum  $tmp/wgpu.zip" | sha256sum -c - >/dev/null
mkdir "$tmp/out"
unzip -q "$tmp/wgpu.zip" -d "$tmp/out"
mkdir "$tmp/out/bin"
cp "$root/tools/clang" "$tmp/out/bin/clang"
chmod +x "$tmp/out/bin/clang"
rm "$tmp/out/lib/libwgpu_native.a"
echo "$version" > "$tmp/out/version"
if [ -e "$dest" ]; then mv "$dest" "$tmp/old"; fi
mv "$tmp/out" "$dest"
echo "wgpu-native $version installed in vendor/wgpu"
