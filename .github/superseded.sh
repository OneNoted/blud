#!/bin/bash
set -euo pipefail

caches=repos/$GITHUB_REPOSITORY/actions/caches
for part in "$@"; do
    out=$(mktemp)
    GITHUB_OUTPUT=$out .github/key.sh "$part"
    for now in $(cut -d= -f2 "$out"); do
        gh api --paginate "$caches?ref=$GITHUB_REF&key=${now%-*}-&per_page=100" --jq '.actions_caches[] | "\(.id) \(.key)"' > "$out.all"
        grep -q " $now\$" "$out.all" || continue
        grep -v " $now\$" "$out.all" | while read -r id key; do
            gh api -X DELETE "$caches/$id" > /dev/null
            echo "deleted $key"
        done || true
    done
done
