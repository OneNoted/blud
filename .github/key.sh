#!/bin/bash
set -euo pipefail

part=$1
aside='^(docs|licenses|nix)/|\.md$|^(LICENSE|flake\.(nix|lock)|get\.sh|\.git(ignore|attributes|-blame-ignore-revs))$|^\.github/(workflows/ready\.yml|superseded\.sh)$'
aside+='|^tools/(release|package|nfpm|reports|tree|program)\.sh$|^tools/(reports/.*|nfpm\.yaml|Containerfile|.*\.py)$'
case $part in
    android) aside+='|^(front|t3|line|wire|works|next|pkg|assets|tools)/|\.blood$' ;;
    front-*) aside+='|^(next|works|wire)/|^tools/.*\.blood$|^phone/.*\.(java|blood)$|^phone/res/' ;;
    phone) aside+='|^phone/.*\.java$|^phone/res/' ;;
    *) aside+='|^phone/.*\.(java|blood)$|^phone/res/' ;;
esac
inputs() { git ls-tree -r HEAD | while IFS=$'\t' read -r blob path; do [[ $path =~ $aside ]] || echo "$blob $path"; done; }
if [[ -z ${GITHUB_OUTPUT:-} ]]; then inputs; exit; fi
name() { sha256sum | cut -c1-16; }
{
    echo "tools=tools-$(git ls-tree HEAD package.lock tools/setup.sh tools/clang .github/{tools,unpack,dependencies,blood}.sh | name)"
    echo "passed=passed-$part-$(inputs | name)"
} >> "$GITHUB_OUTPUT"
