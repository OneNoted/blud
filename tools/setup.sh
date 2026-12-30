#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd)
version=v29.0.1.1
sum=95a4d90c071005a98d03eab348beaa6b07e16eb00d1dcdb9f8348f75eb97ec5a
source_sum=6008651e1d10022d4ded15b69405b4ba88577be5d623938ba98ad241b2cbf818
small="$version small"
dest="$root/vendor/wgpu"
have=$(cat "$dest/version" 2>/dev/null || true)
cargo=$(command -v cargo || true)
if [ -f "$dest/lib/libwgpu_native.so" ] && [ -x "$dest/bin/clang" ] &&
    cmp -s "$root/tools/clang" "$dest/bin/clang" &&
    (cd "$dest" && sha256sum --quiet -c headers 2>/dev/null) &&
    { [ "$have" = "$small" ] || { [ "$have" = "$version" ] && [ -z "$cargo" ]; }; }; then
    echo "wgpu-native $have is ready"
    exit 0
fi

mkdir -p "$root/vendor"
tmp=$(mktemp -d "$root/vendor/.wgpu.XXXXXX")
trap 'rm -rf "$tmp"' EXIT

fetch() {
    curl -fsSL "$1" -o "$2"
    echo "$3  $2" | sha256sum -c - >/dev/null
}

build_small() {
    fetch "https://github.com/gfx-rs/wgpu-native/archive/refs/tags/$version.tar.gz" "$tmp/source.tar.gz" "$source_sum" || return 1
    mkdir "$tmp/source" || return 1
    tar -xzf "$tmp/source.tar.gz" -C "$tmp/source" --strip-components=1 || return 1
    cp "$tmp/out/include/webgpu/webgpu.h" "$tmp/source/ffi/webgpu-headers/" || return 1
    rm "$tmp/source/rust-toolchain.toml" || return 1
    sed -i 's/memory_hints: Default::default(),/memory_hints: wgt::MemoryHints::Manual { suballocated_device_memory_block_size: 4 << 20..8 << 20 },/' "$tmp/source/src/conv.rs" || return 1
    grep -q 'MemoryHints::Manual' "$tmp/source/src/conv.rs" || return 1
    (cd "$tmp/source" && CARGO_TARGET_DIR="$tmp/target" CARGO_PROFILE_RELEASE_STRIP=symbols CARGO_PROFILE_RELEASE_OPT_LEVEL=s CARGO_PROFILE_RELEASE_LTO=fat CARGO_PROFILE_RELEASE_CODEGEN_UNITS=1 CARGO_PROFILE_RELEASE_PANIC=abort RUSTFLAGS="--remap-path-prefix=$HOME=/build --remap-path-prefix=$tmp=/build" \
        "$cargo" rustc --quiet --release --locked --lib --crate-type cdylib --no-default-features --features wgsl,vulkan -- -Awarnings) || return 1
    cp "$tmp/target/release/libwgpu_native.so" "$tmp/out/lib/libwgpu_native.so"
}

fetch "https://github.com/gfx-rs/wgpu-native/releases/download/$version/wgpu-linux-x86_64-release.zip" "$tmp/wgpu.zip" "$sum"
mkdir "$tmp/out"
unzip -q "$tmp/wgpu.zip" -d "$tmp/out"
mkdir "$tmp/out/bin"
cp "$root/tools/clang" "$tmp/out/bin/clang"
chmod +x "$tmp/out/bin/clang"
rm "$tmp/out/lib/libwgpu_native.a"
got="$version"
if [ -z "$cargo" ]; then
    echo "cargo is not installed, so blud uses the ready-made wgpu-native, which takes about 180 MB more GPU memory"
elif build_small; then
    got="$small"
else
    echo "wgpu-native did not build from source, so blud uses the ready-made one, which takes about 180 MB more GPU memory" >&2
fi
(cd "$tmp/out" && sha256sum include/webgpu/webgpu.h include/webgpu/wgpu.h > headers)
echo "$got" > "$tmp/out/version"
if [ -e "$dest" ]; then mv "$dest" "$tmp/old"; fi
mv "$tmp/out" "$dest"
echo "wgpu-native $got installed in vendor/wgpu"
