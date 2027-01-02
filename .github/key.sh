#!/bin/bash
set -euo pipefail

part=$1
aside='^(docs|licenses|nix)/|\.md$|^(LICENSE|flake\.(nix|lock)|get\.sh|\.git(ignore|attributes|-blame-ignore-revs))$|^\.github/(workflows/ready\.yml|superseded\.sh)$'
aside+='|^tools/(release|package|nfpm|reports|tree|program)\.sh$|^tools/(reports/.*|explore/.*|nfpm\.yaml|Containerfile|.*\.py)$'
only=.
case $part in
    prove) only='^tools/(explore|look)/|^\.github/' aside='^$' ;;
    program) ;;
    long-* | front-*) aside+='|^(hand|next|works|wire)/|^tools/.*\.blood$|^phone/.*\.(java|blood)$|^phone/res/' ;;
    phone | explore) aside+='|^phone/.*\.java$|^phone/res/' ;;
    *) aside+='|^phone/.*\.(java|blood)$|^phone/res/' ;;
esac
inputs() { git ls-tree -r HEAD | while IFS=$'\t' read -r blob path; do [[ ! $path =~ $only || $path =~ $aside ]] || echo "$blob $path"; done; }
if [[ -z ${GITHUB_OUTPUT:-} ]]; then inputs; exit; fi
name() { sha256sum | cut -c1-16; }
{
    echo "tools=tools-$({ git ls-tree HEAD package.lock tools/setup.sh tools/clang .github/{tools,unpack,dependencies,blood}.sh phone/{reader,api}.sh tools/explore/bombadil.sh; echo "${ImageOS:-} ${ImageVersion:-}"; } | name)"
    echo "state=${part/#long-*/long}"
    [[ $part == long-[2-9] || $part == prove ]] || echo "keeps=true"
    echo "passed=passed-$part-$(inputs | name)"
} >> "$GITHUB_OUTPUT"
