#!/bin/sh
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
. "$root/tools/program.sh"
stop() { echo "package: $*" >&2; exit 1; }
blank=0.0.0 version=$blank ready='' check='' out=$root/dist
case ${1:-}:$# in
    :0) ;;
    --check:1) check=1 ;;
    --stamp:4) ready=$(readlink -f "$2") version=$3 out=$(readlink -f "$4") ;;
    *) stop "usage: tools/package.sh [--check] | --stamp PACKAGE VERSION FOLDER" ;;
esac
echo "$version" | grep -qxE '[0-9]{1,5}\.[0-9]{1,5}\.[0-9]{1,5}' || stop "odd version $version"

name="blud-$version-linux-$(uname -m)"
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT

if [ -n "$ready" ]; then
    mkdir "$stage/$name"
    tar -xzf "$ready" -C "$stage/$name" --strip-components=1
    place=$(LC_ALL=C grep -aboF "blud version:$blank" "$stage/$name/blud" | cut -d: -f1)
    case $place in ""|*[!0-9]*) stop "the program has no single place for its version" ;; esac
    printf '%s\0' "$version" | dd of="$stage/$name/blud" bs=1 seek=$((place + 13)) conv=notrunc status=none
else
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
fi
[ "$("$stage/$name/blud" --version)" = "blud $version" ] || stop "the program does not say version $version"

if grep -aqF -e "$root" -e "$HOME/" "$stage/$name/blud" "$stage/$name/lib/libwgpu_native.so"; then
    stop "the program names a folder it was built in"
fi

sh "$stage/$name/install.sh" --dependencies > "$stage/known"
readelf -d "$stage/$name/blud" "$stage/$name/lib/libwgpu_native.so" | sed -n 's/.*(NEEDED).*\[\(.*\)\].*/\1/p' | sort -u > "$stage/needed"
awk -v known="$stage/known" '
    BEGIN { while ((getline line < known) > 0) { split(line, part, " "); n = split(part[1], libs, "|"); for (i = 1; i <= n; i++) have[libs[i]] = 1 } }
    !($1 in have) && $1 !~ /^(libc|libm|libdl|libpthread|librt|libgcc_s|libwgpu_native|ld-linux-x86-64)\.so/ { print; bad = 1 }
    END { exit bad }
' "$stage/needed" > "$stage/strange" || stop "get.sh, .github/dependencies.sh, README.md and the AUR recipe do not know these libraries: $(tr '\n' ' ' < "$stage/strange")"
awk -v needed="$stage/needed" '
    BEGIN { while ((getline lib < needed) > 0) have[lib] = 1; have["libvulkan.so.1"] = have["libssl.so.3"] = 1 }
    { split($1, libs, "|"); if (libs[1] in have) print }
' "$stage/known" > "$stage/libs"

mkdir -p "$out"
export SOURCE_DATE_EPOCH="${SOURCE_DATE_EPOCH:-$(date +%s)}"
find "$stage/$name" -exec touch -h -d "@$SOURCE_DATE_EPOCH" {} +

tarball() {
    tar --owner=0 --group=0 --sort=name -czf "$out/$name.tar.gz" -C "$stage" "$name"
    cd "$out"
    sha256sum "$name.tar.gz" > "$name.tar.gz.sha256"
}

system() {
    export BLUD_VERSION="$version"
    cd "$stage/$name"
    deb=$(awk '!seen[$2]++ { print $2 }' "$stage/libs" | paste -sd, - | sed 's/|/ | /g')
    rpm=$(awk '{
        lib = $1 "()(64bit)"
        if (sub(/[|]/, "()(64bit) or ", lib)) lib = "(" lib ")"
        print "\"" lib "\""
    }' "$stage/libs" | paste -sd, -)
    sed "s/BLUD_DEB_LIBS/$deb/; s/BLUD_RPM_LIBS/$rpm/" "$root/tools/nfpm.yaml" > "$stage/nfpm.yaml"
    nfpm package -f "$stage/nfpm.yaml" -p deb -t "$out/blud_${version}_amd64.deb" >/dev/null &
    nfpm package -f "$stage/nfpm.yaml" -p rpm -t "$out/blud-$version-1.x86_64.rpm" >/dev/null
    wait $!
}

made="$name.tar.gz"
if [ -n "$ready" ] && ! command -v nfpm >/dev/null 2>&1; then
    mkdir "$stage/bin"
    "$root/tools/nfpm.sh" "$stage/bin"
    PATH=$stage/bin:$PATH
fi
tarball & packing=$!
if command -v nfpm >/dev/null 2>&1; then
    (system)
    made="$made blud_${version}_amd64.deb blud-$version-1.x86_64.rpm"
fi
wait "$packing"
echo "$out: $made"

if [ -n "$check" ]; then
    here=$stage/try
    mkdir "$here"
    tar -xzf "$out/$name.tar.gz" -C "$here" --strip-components=1
    cd /
    test "$("$here/blud" --version)" = "blud $version"
    XDG_RUNTIME_DIR="$stage" BLUD_DEMO=1 BLUD_PICTURE="$here/look.png" "$here/blud"
    test "$(stat -c %s "$here/look.png")" -gt 20000
    readelf -V "$here/blud" "$here/lib/libwgpu_native.so" > "$here/versions"
    if grep -E 'GLIBC_(2\.(3[6-9]|[4-9][0-9])|ABI_DT_RELR)' "$here/versions"; then
        stop "package needs a newer glibc than 2.35"
    fi
fi
