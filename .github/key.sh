#!/bin/bash
set -euo pipefail

part=$1
aside='^(docs|licenses|nix)/|\.md$|^(LICENSE|flake\.(nix|lock)|get\.sh|\.git(ignore|attributes|-blame-ignore-revs))$|^\.github/workflows/ready\.yml$'
aside+='|^tools/(release|package|nfpm|reports|tree|program)\.sh$|^tools/(reports/.*|nfpm\.yaml|Containerfile|.*\.py)$'
case $part in
    android) aside+='|^(front|t3|line|wire|works|next|pkg|assets|tools)/|\.blood$' ;;
    front-*) aside+='|^(next|works|wire)/|^tools/.*\.blood$|^phone/.*\.(java|blood)$|^phone/res/' ;;
    phone) aside+='|^phone/.*\.java$|^phone/res/' ;;
    *) aside+='|^phone/.*\.(java|blood)$|^phone/res/' ;;
esac
digest() { sha256sum | cut -c1-16; }
inputs() { git ls-tree -r HEAD | while IFS=$'\t' read -r blob path; do [[ $path =~ $aside ]] || echo "$blob $path"; done; }
if [[ -z ${GITHUB_OUTPUT:-} ]]; then inputs; exit; fi
tools=tools-$(git ls-tree HEAD package.lock tools/setup.sh tools/clang .github/tools.sh .github/dependencies.sh .github/blood.sh | digest)-
{
    echo "tools=$tools$ImageVersion"
    echo "tools-any=$tools"
    echo "state=state-$part-$(inputs | digest)"
} >> "$GITHUB_OUTPUT"
