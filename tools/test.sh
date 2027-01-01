#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
export LC_ALL=C
parts="front-1 front-2 front-3 front-4 phone rest"
usage() { echo "usage: tools/test.sh [list] [PART...]   parts: $parts" >&2; exit 2; }

others() { grep -lE '^test "' front/*_tests.blood | grep -vE '^front/(carry_rough|carry_rough_more|vim_rough|rough)_tests.blood$'; }
list() {
    case $1 in
        front-1) echo front/carry_rough_tests.blood ;;
        front-2) echo front/carry_rough_more_tests.blood ;;
        front-3) printf 'front/%s_tests.blood\n' vim_rough rough; others | grep '^front/[s-z]' ;;
        front-4) others | grep '^front/[^s-z]' ;;
        phone) echo phone ;;
        rest) printf '%s\n' t3 wire line next works; find pkg -name '*_tests.blood' | cut -d/ -f1,2 | sort -u ;;
        *) usage ;;
    esac
}
tested() { while read -r place; do find "$place" -name '*.blood' -exec grep -lE '^test "' {} + || true; done; }

only=
if [ "${1:-}" = list ]; then only=yes; shift; fi
[ "$#" -gt 0 ] || set -- $parts

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
for part in $parts; do list "$part"; done | tested | sort > "$work/held"
find . \( -name vendor -o -name .blood -o -name dist \) -prune -o -name '*.blood' -exec grep -lE '^test "' {} + | sed 's|^\./||' | sort > "$work/all"
cmp -s "$work/all" "$work/held" || { echo "every test file belongs in exactly one part:" >&2; diff "$work/all" "$work/held" >&2; exit 1; }
for part in "$@"; do list "$part"; done > "$work/wanted"
if [ -n "$only" ]; then cat "$work/wanted"; exit; fi

export BLOOD_CC="${BLOOD_CC:-$PWD/vendor/wgpu/bin/clang}"
code=0
xargs blood test --self-profile --timeout=120 < "$work/wanted" > "$work/said" 2>&1 || code=$?
sed '/^profile: /,/^peak rss: /d' "$work/said"
echo "seconds:" $(awk '/^stage  /,/^query/' "$work/said" | awk '$2 ~ /^[0-9.]+$/ && $2 >= 500 { printf "%s %.0f, ", $1, $2 / 1000 }')
[ "$code" = 0 ] || exit "$code"
count=$(tested < "$work/wanted" | xargs cat | grep -cE '^test "')
grep -qE "^ok .* passed=$count failed=0 skipped=0 refused=0" "$work/said" || { echo "$count tests were expected" >&2; exit 1; }
