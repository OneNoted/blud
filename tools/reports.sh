#!/bin/sh
set -eu
: "${BLUD_REPORTS_URL:?set BLUD_REPORTS_URL}" "${BLUD_REPORTS_TOKEN:?set BLUD_REPORTS_TOKEN}"
usage() { echo "usage: tools/reports.sh list | read CODE | delete CODE" >&2; exit 2; }
method=GET
code=
case ${1:-} in
    list) [ "$#" = 1 ] || usage ;;
    read|delete)
        [ "$#" = 2 ] || usage
        code=$(printf %s "$2" | tr '[:lower:]' '[:upper:]')
        case $code in [2-9A-HJ-NP-Z][2-9A-HJ-NP-Z][2-9A-HJ-NP-Z]-[2-9A-HJ-NP-Z][2-9A-HJ-NP-Z][2-9A-HJ-NP-Z]) ;; *) usage ;; esac
        if [ "$1" = delete ]; then method=DELETE; fi ;;
    *) usage ;;
esac
printf 'Authorization: Bearer %s\n' "$BLUD_REPORTS_TOKEN" |
    curl -q --fail-with-body --silent --show-error -H @- -X "$method" "${BLUD_REPORTS_URL%/}/$code"
