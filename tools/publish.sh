#!/bin/sh
set -eu
[ $# = 1 ] || { echo "usage: tools/publish.sh VERSION" >&2; exit 2; }
version=$1
tag=v$version
cd "$(dirname "$0")/../dist"
gh release view "$tag" >/dev/null 2>&1 || gh release create "$tag" --verify-tag --title "blud $version" --generate-notes
gh release upload "$tag" ./*.tar.gz ./*.sha256 ./*.deb ./*.rpm --clobber
rm -f latest.json
gh release download "$tag" -p latest.json || echo "{\"version\":\"$version\",\"code\":0,\"notes\":[]}" > latest.json
python3 - ./*.sha256 <<'PY'
import json, sys
total, file = open(sys.argv[1]).read().split()
said = json.load(open("latest.json"))
said["linux"] = {"file": file, "sha256": total}
json.dump(said, open("latest.json", "w"), ensure_ascii=False, indent=2)
PY
gh release upload "$tag" latest.json --clobber
