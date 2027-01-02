#!/bin/sh
set -eu
eye=$(realpath "$1")
cd "$(git rev-parse --show-toplevel)"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
export BLUD_FONTS="$PWD/assets/fonts" EYE="$work/none"
page() { SIZE=$2 OUT="$work/$1.png" timeout 60 "$eye" "world; wait 600; $3; level" > "$work/$1" 2>&1 || { cat "$work/$1" >&2; exit 1; }; }
desk() { page "desk-$1" 1100x800 "login; wait 900; $2"; }
phone() { POCKET=0.75 page "phone-$1" 548x1280 "$2"; }
desk talk "wait 1" & desk model "click 'Opus 5.6'; wait 900" & desk settings "click 'Settings'; wait 1500" & desk usage "click 'Usage'; wait 1500" &
desk pulls "click 'Pull requests'; wait 1500" & desk tasks "click 'Scheduled tasks'; wait 1500" & desk agents "crew 9; wait 1500" & desk files "click 'Files'; wait 1500" &
wait
phone list "click 'Back'; wait 1200" & phone talk "login; wait 1200" & phone find "click 'Back'; wait 1200; click 'Search'; wait 1000" & phone settings "click 'Back'; wait 1200; click 'Settings'; wait 1500" &
wait
seen=0
for p in "$work"/desk-* "$work"/phone-*
do
    n=$(grep -c '^level ' "$p" || true)
    [ "$n" -gt 3 ] || { echo "$(basename "$p") shows only $n icons beside text:" >&2; cat "$p" >&2; exit 1; }
    seen=$((seen + n))
    awk -v page="$(basename "$p")" '/^level / && ($2 > 0.42 || $2 < -0.42) { print page ": " $0 }' "$p"
done > "$work/off"
if [ -s "$work/off" ]
then
    sort -u "$work/off" >&2
    echo 'These icons are not level with the text beside them (points, the code of the sign, the text, where).' >&2
    exit 1
fi
echo "icons beside text are level"
