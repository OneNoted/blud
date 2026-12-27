#!/bin/sh
set -eu
[ $# -ge 2 ] || { echo "usage: tools/release.sh VERSION NEWS [NOTES]" >&2; exit 2; }
version=$1 news=$(readlink -f "$2") notes=${3:+$(readlink -f "$3")}
repo=OneNoted/blud
root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
: "${BLUD_KEYSTORE:?the key that signs the phone app}" "${BLUD_KEYSTORE_PASS:?its password}"
here=$(mktemp -d)
trap 'rm -rf "$here"' EXIT
began=$(date +%s)
says() { echo "$(($(date +%s) - began)) s  $*"; }

echo "$version" | grep -qE '^[0-9]+\.[0-9]+\.[0-9]+$' || { echo "$version is not a version" >&2; exit 2; }
git fetch -q origin main --tags
[ "$(git merge-base HEAD origin/main)" = "$(git rev-parse origin/main)" ] || { echo "main has moved on, rebase first" >&2; exit 1; }
! git rev-parse -q --verify "refs/tags/v$version" >/dev/null || { echo "v$version exists" >&2; exit 1; }
[ -n "$notes" ] || { notes=$here/notes.md; sed 's/^/- /' "$news" > "$notes"; }

curl -fsSL "https://github.com/$repo/releases/latest/download/latest.json" -o "$here/before.json"
build=$(($(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["code"])' "$here/before.json") + 1))
sed -i "s/^pub const VERSION: str = \".*\"$/pub const VERSION: str = \"$version\"/" app/version.blood
git add -A
git diff --cached --quiet || git commit -q -m "${BLUD_TITLE:-blud $version}"

BLUD_VERSION=$version BLUD_BUILD=$build sh android/build.sh > "$here/apk.log" 2>&1 || { tail -5 "$here/apk.log" >&2; exit 1; }
says "the phone app is built, version $version, number $build"

git tag "v$version"
git push -q --atomic origin HEAD:main "v$version"
says "pushed"

cp dist/android/blud.apk "$here/blud-$version.apk"
python3 - "$here" "$version" "$build" "$news" <<'PY'
import hashlib, json, sys
here, version, build, news = sys.argv[1:]
data = open(f"{here}/blud-{version}.apk", "rb").read()
said = {
    "version": version,
    "code": int(build),
    "notes": [line.strip() for line in open(news) if line.strip()],
    "android": {"file": f"blud-{version}.apk", "sha256": hashlib.sha256(data).hexdigest(), "size": len(data)},
}
json.dump(said, open(f"{here}/latest.json", "w"), ensure_ascii=False, indent=2)
PY
gh release create "v$version" -R "$repo" --verify-tag --title "blud $version" --notes-file "$notes" "$here/blud-$version.apk" "$here/latest.json" >/dev/null
says "phones can update"

run=
for _ in 1 2 3 4 5 6; do
    run=$(gh run list -R "$repo" -w release.yml -b "v$version" -L 1 --json databaseId -q '.[0].databaseId')
    [ -z "$run" ] || break
    sleep 5
done
[ -n "$run" ] || { echo "github did not start the desktop build" >&2; exit 1; }
gh run watch "$run" -R "$repo" --exit-status -i 10 >/dev/null || { echo "the desktop build failed: gh run view $run -R $repo --log-failed" >&2; exit 1; }
says "the desktop package is out"
gh workflow run packages.yml -R OneNoted/aur >/dev/null && says "the aur repository is updating"
