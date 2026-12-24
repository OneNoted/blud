#!/bin/sh
set -eu

here=$(cd "$(dirname "$0")" && pwd)
[ -x "$here/blud" ] || { echo "install: run this from an unpacked blud release" >&2; exit 1; }
prefix="${PREFIX:-$HOME/.local}"
app="$prefix/lib/blud"

install -Dm755 "$here/blud" "$app/blud"
install -Dm755 "$here/lib/libwgpu_native.so" "$app/lib/libwgpu_native.so"
install -Dm644 -t "$app/fonts" "$here"/fonts/*.ttf
install -Dm644 -t "$app/plates" "$here/plates/plates.js"
install -d "$prefix/bin"
ln -sfn "$app/blud" "$prefix/bin/blud"
install -Dm644 "$here/icon.svg" "$prefix/share/icons/hicolor/scalable/apps/blud.svg"
install -d "$prefix/share/applications"
sed "s#^Exec=.*#Exec=$app/blud#" "$here/blud.desktop" > "$prefix/share/applications/blud.desktop"
echo "Installed blud in $prefix"
