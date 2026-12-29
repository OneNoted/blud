#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
cd "$root"
out=${LOOK_DIR:-$root/dist/desk}
base=${LOOK_BASE:-$out}
mkdir -p "$out" dist
export BLOOD_CC=${BLOOD_CC:-$root/vendor/wgpu/bin/clang}
inputs() {
    {
        blood --version
        printf '%s\n' "$BLOOD_CC" "${BLOOD_CPU:-}"
        sha256sum "$(command -v "$BLOOD_CC")" package.lock workspace.blood
        find app android line pkg tools/preview -type f \( -name '*.blood' -o -name '*.h' -o -name '*.inc' -o -name '*.c' \) -print0 | LC_ALL=C sort -z | xargs -0 sha256sum
    } | sha256sum
}
run=$(mktemp -d)
trap 'rm -rf "$run"' EXIT
inputs > "$run/id"
if [[ ! -x dist/desk-bin ]] || ! cmp -s "$run/id" dist/.desk-built; then
    blood --slot proof build --dev preview.desk.main -o "$run/desk-bin" >&2
    inputs | cmp "$run/id" -
    mv "$run/desk-bin" dist/desk-bin
    mv "$run/id" dist/.desk-built
fi
status=0
env -u WAYLAND_DISPLAY -u DISPLAY -u DBUS_SESSION_BUS_ADDRESS XDG_RUNTIME_DIR="$run" LOOK_DIR="$run" dist/desk-bin "$@" || status=$?
shopt -s nullglob
pics=("$run"/*.png)
for pic in "${pics[@]}"; do
    [[ -s $pic ]] || exit 1
    name=${pic##*/}
    if ! cmp -s "$pic" "$base/$name"; then echo "$out/$name"; fi
    mv "$pic" "$out/$name"
done
if (( status == 0 && ${#pics[@]} == 0 )); then echo 'no pictures written' >&2; exit 1; fi
exit "$status"
