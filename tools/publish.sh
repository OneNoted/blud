#!/bin/sh
set -eu
[ $# = 4 ] || { echo "usage: tools/publish.sh VERSION BUILD APK NOTES" >&2; exit 2; }
version=$1 build=$2 apk=$3 notes=$4
here=$(mktemp -d)
trap 'rm -rf "$here"' EXIT

cp "$apk" "$here/blud-$version.apk"
cd "$here"
gh release download "v$version" -R OneNoted/blud -p '*.sha256'
linux=$(cat ./*.sha256)
python3 - "$version" "$build" "$linux" "$notes" <<'PY'
import hashlib, json, sys
version, build, linux, notes = sys.argv[1:]
name = f"blud-{version}.apk"
data = open(name, "rb").read()
total, file = linux.split()
said = {
    "version": version,
    "code": int(build),
    "notes": [line.strip() for line in open(notes) if line.strip()],
    "android": {"file": name, "sha256": hashlib.sha256(data).hexdigest(), "size": len(data)},
    "linux": {"file": file, "sha256": total},
}
json.dump(said, open("latest.json", "w"), ensure_ascii=False, indent=2)
PY
gh release upload "v$version" -R OneNoted/blud "blud-$version.apk" latest.json --clobber
cat latest.json
