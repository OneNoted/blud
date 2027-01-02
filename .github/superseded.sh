#!/bin/bash
set -euo pipefail

caches=repos/$GITHUB_REPOSITORY/actions/caches
for kind in tools "${@/#/state-}"; do
    gh api --paginate "$caches?ref=$GITHUB_REF&key=$kind-&per_page=100" --jq '.actions_caches[] | "\(.created_at) \(.id) \(.key)"' |
        sort -r | tail -n +2 | while read -r _ id key; do
            gh api -X DELETE "$caches/$id" > /dev/null
            echo "deleted $key"
        done
done
