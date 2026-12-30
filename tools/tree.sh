#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd -P)
usage() { echo "usage: tools/tree.sh add NAME | drop NAME" >&2; exit 2; }
[ "$#" = 2 ] && [ -n "$2" ] || usage
there=$(dirname "$root")/$2
case $1 in
    add)
        git -C "$root" worktree add -b "work/$2" "$there"
        mkdir -p "$there/vendor"
        if [ -d "$root/vendor/wgpu" ]; then
            ln -s "$(readlink -f "$root/vendor/wgpu")" "$there/vendor/wgpu"
        else
            echo "run tools/setup.sh in $there before building"
        fi
        ;;
    drop) git -C "$root" worktree remove "$there" ;;
    *) usage ;;
esac
