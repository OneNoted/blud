#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
export LC_ALL=C
parts="front-1 front-2 front-3 phone rest"
usage() { echo "usage: tools/test.sh [list] [PART...]   parts: $parts" >&2; exit 2; }

heavy_1='carry_rough'
heavy_2='carry_rough_more|rights'
heavy_3='box|carry|marks|rough|vim|vim_rough'
front() {
    grep -lE '^test "' front/*_tests.blood | grep -E "^front/($1)_tests.blood$"
    grep -lE '^test "' front/*_tests.blood | grep -vE "^front/($heavy_1|$heavy_2|$heavy_3)_tests.blood$" | awk -v want="$2" 'NR % 3 == want'
}
list() {
    case $1 in
        front-1) front "$heavy_1" 1 ;;
        front-2) front "$heavy_2" 2 ;;
        front-3) front "$heavy_3" 0 ;;
        phone) echo phone ;;
        rest) printf '%s\n' t3 wire line next works; find pkg -name '*_tests.blood' | cut -d/ -f1,2 | sort -u ;;
        *) usage ;;
    esac
}

only=
if [ "${1:-}" = list ]; then only=yes; shift; fi
[ "$#" -gt 0 ] || set -- $parts

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
for part in $parts; do list "$part"; done > "$work/targets"
while read -r target; do
    if [ -d "$target" ]; then find "$target" -name '*.blood' -exec grep -lE '^test "' {} + || true; else echo "$target"; fi
done < "$work/targets" | sort > "$work/held"
find . \( -name vendor -o -name .blood -o -name dist \) -prune -o -name '*.blood' -exec grep -lE '^test "' {} + | sed 's|^\./||' | sort > "$work/all"
cmp -s "$work/all" "$work/held" || { echo "every test file belongs in exactly one part:" >&2; diff "$work/all" "$work/held" >&2; exit 1; }
for part in "$@"; do list "$part"; done > "$work/wanted"
if [ -n "$only" ]; then cat "$work/wanted"; exit; fi

wrap=$PWD/vendor/wgpu/bin/test-clang
cmp -s tools/test-clang "$wrap" || cp tools/test-clang "$wrap"
export BLOOD_CC="$wrap" BLOOD_TEST_CC=libllvm
export LIBRARY_PATH="$PWD/vendor/wgpu/lib${LIBRARY_PATH:+:$LIBRARY_PATH}"
xargs blood test --timeout=120 < "$work/wanted"
