#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/.." && pwd -P)
stores=${BLOOD_CACHE_DIR:-${XDG_CACHE_HOME:-$HOME/.cache}/blood}/v1/ws
usage() { echo "usage: tools/tree.sh add NAME | warm [FROM] | drop NAME" >&2; exit 2; }

store() {
    grep -lF "\"slot\":$1,\"physical_path\":\"$2\"" "$stores"/*/origin 2>/dev/null | head -1 | sed 's|/origin$||'
}

busy() {
    for pid in $(pgrep -x blood); do
        [ "$(readlink "/proc/$pid/cwd" 2>/dev/null)" != "$1" ] || return 0
    done
    return 1
}

current() {
    made=$(ls -td "$1"/f*/k2 2>/dev/null | head -1)
    [ -z "$(find "$2" -name '*.blood' -newer "${made:-$(ls -td "$1"/f*/* | head -1)}" -print -quit)" ]
}

same() {
    git -C "$to" worktree list --porcelain | sed -n 's/^worktree //p' | while read -r tree; do
        [ "$tree" != "$to" ] && [ "$tree" = "${1:-$tree}" ] || continue
        old=$(store null "$tree")
        [ -n "$old" ] && ! busy "$tree" || continue
        git -C "$tree" diff --quiet "$(git -C "$to" rev-parse HEAD)" -- '*.blood' package.lock || continue
        if current "$old" "$tree"; then echo "$tree"; break; fi
    done
}

copy() {
    key="\"$1\"" name=$1
    [ "$1" != null ] || { key=null name=; }
    old=$(store "$key" "$from")
    [ -n "$old" ] && [ -z "$(store "$key" "$to")" ] && current "$old" "$from" || return 0
    (cd "$to" && blood ${name:+--slot "$name"} map app/clock.blood >/dev/null)
    new=$(store "$key" "$to")
    [ -n "$new" ] || return 0
    rm -rf "$new"/f*
    if cp -a --reflink=always "$old"/f* "$new"/ 2>/dev/null; then
        echo "warm: ${name:-check, test and app}, from $from"
    else
        rm -rf "$new"
        echo "this disk cannot share copies, so ${name:-the first check} starts cold"
    fi
}

warm() {
    to=$1
    from=$(same "${2:-}")
    if [ ! -e "$to/vendor/wgpu" ]; then
        mkdir -p "$to/vendor"
        ln -s "$(readlink -f "$(git -C "$to" worktree list --porcelain | sed -n 's/^worktree //p' | head -1)/vendor/wgpu")" "$to/vendor/wgpu"
    fi
    if [ -z "$from" ]; then
        echo "no idle checkout has the same code and a finished check, so the first build here starts cold"
        return
    fi
    for slot in null preview droid near; do copy "$slot" & done
    wait
}

case ${1:-} in
    add)
        [ -n "${2:-}" ] || usage
        there=$(dirname "$root")/$2
        git -C "$root" worktree add -b "work/$2" "$there"
        warm "$(cd "$there" && pwd -P)"
        ;;
    warm)
        warm "$root" "${2:+$(cd "$2" && pwd -P)}"
        ;;
    drop)
        [ -n "${2:-}" ] || usage
        there=$(cd "$(dirname "$root")/$2" && pwd -P)
        git -C "$root" worktree remove "$there"
        for origin in "$stores"/*/origin; do
            if grep -qF "\"physical_path\":\"$there\"" "$origin" 2>/dev/null; then rm -rf "$(dirname "$origin")"; fi
        done
        ;;
    *) usage ;;
esac
