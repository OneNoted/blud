#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd -P)
name=${2:-}
usage() { echo "usage: tools/tree.sh add NAME | drop NAME" >&2; exit 2; }
[ -n "$name" ] || usage
there=$(dirname "$root")/$name
stores=${BLOOD_CACHE_DIR:-${XDG_CACHE_HOME:-$HOME/.cache}/blood}/v1/ws

case ${1:-} in
    add)
        git -C "$root" worktree add -b "work/$name" "$there"
        mkdir -p "$there/vendor"
        [ -e "$there/vendor/wgpu" ] || ln -s "$(readlink -f "$root/vendor/wgpu")" "$there/vendor/wgpu"
        ;;
    drop)
        there=$(cd "$there" && pwd -P)
        git -C "$root" worktree remove "$there"
        for store in "$stores"/*/; do
            if grep -qF "\"physical_path\":\"$there\"" "$store/origin" 2>/dev/null; then rm -rf "$store"; fi
        done
        ;;
    *) usage ;;
esac
