#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
export LC_ALL=C
parts="long-1 long-2 long-3 long-4 long-5 long-6 front-1 front-2 phone explore rest"
usage() { echo "usage: tools/test.sh [list] [PART...]   parts: $parts" >&2; exit 2; }

long() { printf 'front/long/%s_tests.blood\n' "$@"; }
list() {
    case $1 in
        long-1) long carry_rough_1 marks ;;
        long-2) long carry_rough_2 box ;;
        long-3) long carry_rough_3 rights ;;
        long-4) long carry_rough_4 rough_1 ;;
        long-5) long carry_rough_5 rough_2 ;;
        long-6) long vim_rough ;;
        front-1) printf '%s\n' front/[a-m]*_tests.blood ;;
        front-2) printf '%s\n' front/[n-z]*_tests.blood ;;
        phone) printf '%s\n' hand phone ;;
        explore) echo tools/look/explore ;;
        rest) printf '%s\n' t3 wire line next works; find pkg -name '*_tests.blood' | cut -d/ -f1,2 | sort -u ;;
        *) usage ;;
    esac
}
tested() { while read -r place; do find "$place" -name '*.blood' -exec grep -lE '^[[:space:]]*test "' {} + || true; done; }

only=
if [ "${1:-}" = list ]; then only=yes; shift; fi
[ "$#" -gt 0 ] || set -- $parts

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
for part in $parts; do list "$part"; done | tested | sort > "$work/held"
find . \( -name vendor -o -name .blood -o -name dist \) -prune -o -name '*.blood' -exec grep -lE '^[[:space:]]*test "' {} + | sed 's|^\./||' | sort > "$work/all"
cmp -s "$work/all" "$work/held" || { echo "every test file belongs in exactly one part:" >&2; diff "$work/all" "$work/held" >&2; exit 1; }
[ "$(cat front/long/*.blood | grep -c '^[[:space:]]*test "')" -le 128 ] || { echo "front/long shares one program only up to 128 tests" >&2; exit 1; }
for part in "$@"; do list "$part"; done > "$work/wanted"
if [ -n "$only" ]; then cat "$work/wanted"; exit; fi

export BLOOD_TEST_COHORT=1 BLOOD_CC="${BLOOD_CC:-$PWD/vendor/wgpu/bin/clang}"
code=0
xargs blood test --self-profile --timeout=120 < "$work/wanted" > "$work/said" 2>&1 || code=$?
sed '/^profile: /,/^peak rss: /d' "$work/said"
echo "seconds:" $(awk '/^stage  /,/^query/' "$work/said" | awk '$2 ~ /^[0-9.]+$/ && $2 >= 500 { printf "%s %.0f, ", $1, $2 / 1000 }')
[ "$code" = 0 ] || exit "$code"
count=$(tested < "$work/wanted" | xargs cat | grep -cE '^[[:space:]]*test "')
grep -qE "^ok .* passed=$count failed=0 skipped=0 refused=0" "$work/said" || { echo "$count tests were expected" >&2; exit 1; }
