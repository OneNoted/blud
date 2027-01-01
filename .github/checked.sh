#!/bin/bash
set -euo pipefail

api() {
    curl -fsS --max-time 8 -H "Authorization: Bearer $GH_TOKEN" "$GITHUB_API_URL/repos/$GITHUB_REPOSITORY/$1"
}

tree=$(git rev-parse 'HEAD^{tree}')
head=$(api "commits/$GITHUB_SHA/pulls" | jq -er '
    .[] | select(.merged_at and .merge_commit_sha == env.GITHUB_SHA and .base.ref == "main"
                 and .head.repo.full_name == env.GITHUB_REPOSITORY) | .head.sha')
[[ $head =~ ^[0-9a-f]{40}$ ]]
run=$(api "actions/workflows/ci.yml/runs?event=pull_request&status=success&head_sha=$head" | jq -er '
    first(.workflow_runs[] | select(.head_repository.full_name == env.GITHUB_REPOSITORY) | .id)')
[[ $run =~ ^[0-9]+$ ]]
api "actions/runs/$run/jobs" | jq -e --arg marker "Checked $tree" '
    any(.jobs[]; .name == "Check, test and build" and .conclusion == "success"
        and any(.steps[]; .name == $marker and .conclusion == "success"))' >/dev/null
echo "Tree $tree passed in $GITHUB_SERVER_URL/$GITHUB_REPOSITORY/actions/runs/$run"
