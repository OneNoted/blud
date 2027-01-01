#!/bin/sh
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
. "$root/tools/program.sh"
version=$(sed -n 's/^pub const VERSION: str = "\(.*\)"$/\1/p' "$root/$version_file")
[ -n "$version" ] || { echo "package: no version in $version_file" >&2; exit 1; }

name="blud-$version-linux-$(uname -m)"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT

install -Dm755 "$root/dist/blud" "$stage/$name/blud"
install -Dm755 "$root/vendor/wgpu/lib/libwgpu_native.so" "$stage/$name/lib/libwgpu_native.so"
strip --strip-unneeded "$stage/$name/blud" "$stage/$name/lib/libwgpu_native.so"
patchelf --set-rpath "\$ORIGIN/lib" "$stage/$name/blud"
patchelf --remove-rpath "$stage/$name/lib/libwgpu_native.so"
install -Dm644 -t "$stage/$name/fonts" "$root"/assets/fonts/*.ttf "$root/assets/fonts/lucide.txt"
install -Dm644 -t "$stage/$name/sounds" "$root"/assets/sounds/*.wav
install -Dm644 -t "$stage/$name" "$root/assets/blud.desktop" "$root/assets/icon.svg" "$root/LICENSE"
if [ "$entry" = next.main ]; then
    sed -i 's/^Exec=blud$/Exec=blud %u/' "$stage/$name/blud.desktop"
    echo 'MimeType=x-scheme-handler/blud;' >> "$stage/$name/blud.desktop"
fi
install -Dm755 "$root/get.sh" "$stage/$name/install.sh"
install -Dm644 -t "$stage/$name/licenses" "$root"/licenses/*.txt "$root"/assets/fonts/*-LICENSE.txt "$root/assets/fonts/OFL.txt"

if grep -aqF -e "$root" -e "$HOME/" "$stage/$name/blud" "$stage/$name/lib/libwgpu_native.so"; then
    echo "package: the program names a folder it was built in" >&2
    exit 1
fi

sh "$stage/$name/install.sh" --dependencies > "$stage/known"
readelf -d "$stage/$name/blud" "$stage/$name/lib/libwgpu_native.so" | sed -n 's/.*(NEEDED).*\[\(.*\)\].*/\1/p' | sort -u > "$stage/needed"
awk -v known="$stage/known" '
    BEGIN { while ((getline line < known) > 0) { split(line, part, " "); n = split(part[1], libs, "|"); for (i = 1; i <= n; i++) have[libs[i]] = 1 } }
    !($1 in have) && $1 !~ /^(libc|libm|libdl|libpthread|librt|libgcc_s|libwgpu_native|ld-linux-x86-64)\.so/ { print; bad = 1 }
    END { exit bad }
' "$stage/needed" > "$stage/strange" || { echo "package: get.sh, .github/dependencies.sh, README.md and the AUR recipe do not know these libraries: $(tr '\n' ' ' < "$stage/strange")" >&2; exit 1; }
awk -v needed="$stage/needed" '
    BEGIN { while ((getline lib < needed) > 0) have[lib] = 1; have["libvulkan.so.1"] = have["libssl.so.3"] = 1 }
    { split($1, libs, "|"); if (libs[1] in have) print }
' "$stage/known" > "$stage/libs"

mkdir -p "$root/dist"
cd "$root/dist"
tar --owner=0 --group=0 --sort=name -czf "$name.tar.gz" -C "$stage" "$name"
sha256sum "$name.tar.gz" > "$name.tar.gz.sha256"
echo "dist/$name.tar.gz"

if command -v nfpm >/dev/null 2>&1; then
    export BLUD_VERSION="$version"
    cd "$stage/$name"
    deb=$(awk '!seen[$2]++ { print $2 }' "$stage/libs" | paste -sd, - | sed 's/|/ | /g')
    rpm=$(awk '{
        lib = $1 "()(64bit)"
        if (sub(/[|]/, "()(64bit) or ", lib)) lib = "(" lib ")"
        print "\"" lib "\""
    }' "$stage/libs" | paste -sd, -)
    sed "s/BLUD_DEB_LIBS/$deb/; s/BLUD_RPM_LIBS/$rpm/" "$root/tools/nfpm.yaml" > "$stage/nfpm.yaml"
    nfpm package -f "$stage/nfpm.yaml" -p deb -t "$root/dist/blud_${version}_amd64.deb" >/dev/null
    nfpm package -f "$stage/nfpm.yaml" -p rpm -t "$root/dist/blud-$version-1.x86_64.rpm" >/dev/null
    echo "dist/blud_${version}_amd64.deb dist/blud-$version-1.x86_64.rpm"
fi

if [ "${1:-}" = --check ]; then
    here=$stage/try
    mkdir "$here"
    tar -xzf "$root/dist/$name.tar.gz" -C "$here" --strip-components=1
    cd /
    test "$("$here/blud" --version)" = "blud $version"
    XDG_RUNTIME_DIR="$stage" BLUD_DEMO=1 BLUD_PICTURE="$here/look.png" "$here/blud"
    test "$(stat -c %s "$here/look.png")" -gt 20000
    readelf -V "$here/blud" "$here/lib/libwgpu_native.so" > "$here/versions"
    if grep -E 'GLIBC_(2\.(3[6-9]|[4-9][0-9])|ABI_DT_RELR)' "$here/versions"; then
        echo "package needs a newer glibc than 2.35" >&2
        exit 1
    fi
fi
