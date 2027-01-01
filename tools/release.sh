#!/bin/sh
set -eu
began=$(date +%s)
says() { echo "$(($(date +%s) - began)) s  $*"; }
stop() { echo "$*" >&2; exit 1; }
mode=release
case ${1:-} in
    --prepare|--dry-run) mode=$1; shift ;;
esac
case $mode:$# in
    --prepare:1|--dry-run:2|--dry-run:3|release:2|release:3) ;;
    *) stop "usage: tools/release.sh --prepare VERSION | [--dry-run] VERSION NEWS [NOTES]" ;;
esac
version=$1
case $version in *[!0-9.]*) stop "invalid version" ;; esac
echo "$version" | grep -qxE '[0-9]+\.[0-9]+\.[0-9]+' || stop "invalid version"
if [ "$mode" = release ]; then
    : "${BLUD_KEYSTORE:?the key that signs the phone app}" "${BLUD_KEYSTORE_PASS:?its password}"
else
    unset BLUD_KEYSTORE BLUD_KEYSTORE_PASS
fi
news=${2:+$(readlink -f "$2")} notes=${3:+$(readlink -f "$3")}
repo=OneNoted/blud
cd "$(dirname "$0")/.."
. tools/program.sh
here=$(mktemp -d)
trap 'rm -rf "$here"' EXIT
head=$(git rev-parse HEAD)
git diff --quiet HEAD || stop "commit changes before preparing or releasing"
git fetch -q origin main --tags
git merge-base --is-ancestor origin/main "$head" || stop "main has moved on, rebase first"
tag=$(git rev-parse -q --verify "refs/tags/v$version" || true)
[ -z "$tag" ] || [ "$tag" = "$head" ] || stop "v$version belongs to another commit"
latest=$(gh release view -R "$repo" --json tagName -q .tagName)
curl -fsSL "https://github.com/$repo/releases/download/$latest/latest.json" -o "$here/before.json"
build=$(python3 - "$here/before.json" "$version" "${BLUD_BUILD:-0}" <<'PY'
import json, sys
last = json.load(open(sys.argv[1]))
if list(map(int, sys.argv[2].split("."))) <= list(map(int, last["version"].split("."))):
    sys.exit("version must be newer than the latest release")
print(max(last["code"] + 1, int(sys.argv[3])))
PY
)
ready=$PWD/dist/release/$version
tarball=blud-$version-linux-x86_64.tar.gz
apk=blud-$version.apk
set -- "$tarball" "$tarball.sha256" "blud_${version}_amd64.deb" "blud-$version-1.x86_64.rpm"
source=$head
if [ "$mode" != --prepare ] && [ -f "$ready/source" ]; then
    read -r source _ < "$ready/source"
    if [ "$source" != "$head" ]; then
        [ "$source" = "$(git rev-parse HEAD^)" ] || stop "prepared a different commit"
        git diff --quiet "$source" HEAD -- . ":!$version_file" || stop "prepared a different commit"
    fi
fi
git show "$source:$version_file" > "$here/original"
sed "s/^pub const VERSION: str = \".*\"$/pub const VERSION: str = \"$version\"/" "$here/original" > "$here/version.blood"
if [ "$source" != "$head" ] || [ -n "$tag" ]; then cmp "$here/version.blood" "$version_file" || stop "version commit differs"; fi
echo "$source $version $build" > "$here/source"

desktop() {
    podman build -q --layers --iidfile "$here/image" -f "$here/src/tools/Containerfile" "$here/src"
    podman run --rm -v "$here/src:/src:ro" -v "$here/out:/out" \
        -v "$HOME/.blood/toolchains/v$BLOOD_TOOLCHAIN:/blood:ro" -v blud-ship:/home/runner/.cache/blood \
        "$(cat "$here/image")" sh -ec '
            cp -a /src/. .
            .github/packages.sh
            . tools/program.sh
            blood build --opt s "$entry" -o dist/blud
            tools/package.sh --check
            cp dist/*.tar.gz dist/*.sha256 dist/*.deb dist/*.rpm /out/
        '
    says "desktop built and checked"
}

if [ "$mode" = --prepare ]; then
    BLOOD_TOOLCHAIN=$(sed -n 's|.*refs/tags/v\([0-9.]*\)".*|\1|p' package.lock | sort -u)
    export BLOOD_TOOLCHAIN BLOOD_CACHE_MAX_GB=40
    unset BLUD_ID BLUD_NEWER
    mkdir "$here/src" "$here/out"
    git archive "$head" -o "$here/src.tar"
    tar -xf "$here/src.tar" -C "$here/src"
    cp "$here/version.blood" "$here/src/$version_file"
    cp -a "$here/src" "$here/phone"
    desktop &
    linux=$!
    (
        cd "$here/phone"
        blood pkg fetch
        TMPDIR=$here BLUD_VERSION=$version BLUD_BUILD=$build sh phone/build.sh --unsigned "$here/out/unsigned.apk"
        says "phone built, version $version, number $build"
    ) &
    phone=$!
    failed=
    wait "$linux" || failed=desktop
    wait "$phone" || failed="$failed phone"
    [ -z "$failed" ] || stop "build failed: $failed"
    mkdir -p "$ready"
    mv "$here/source" "$here/out/"
    (cd "$here/out" && sha256sum source unsigned.apk "$@" > sums)
    mv "$here/out/"* "$ready/"
    says "prepared $head for $version"
    exit
fi

[ -r "$news" ] && [ -r "${notes:-$news}" ] || stop "missing release notes"
[ -n "$notes" ] || { notes=$here/notes.md; sed 's/^/- /' "$news" > "$notes"; }
cmp -s "$here/source" "$ready/source" || stop "run tools/release.sh --prepare $version first"
cp "$ready/unsigned.apk" "$here/"
for file do cp "$ready/$file" "$here/"; done
(
    cd "$here"
    sha256sum source unsigned.apk "$@" > sums
    cmp sums "$ready/sums"
    sha256sum --quiet -c "$tarball.sha256"
)
says "checked $head and packages"
if [ "$mode" = --dry-run ]; then
    export BLUD_KEYSTORE="$here/debug.keystore" BLUD_KEYSTORE_PASS=android
    keytool -genkeypair -keystore "$BLUD_KEYSTORE" -storepass:env BLUD_KEYSTORE_PASS -alias blud -keyalg RSA -keysize 2048 -validity 365 -dname CN=blud
fi
sh phone/build.sh --sign "$here/unsigned.apk" "$here/$apk"
python3 - "$here" "$version" "$build" "$news" "$tarball" <<'PY'
import hashlib, json, sys
here, version, build, news, tarball = sys.argv[1:]
data = open(f"{here}/blud-{version}.apk", "rb").read()
said = {
    "version": version,
    "code": int(build),
    "notes": [line.strip() for line in open(news) if line.strip()],
    "android": {"file": f"blud-{version}.apk", "sha256": hashlib.sha256(data).hexdigest(), "size": len(data)},
    "linux": {"file": tarball, "sha256": open(f"{here}/{tarball}.sha256").read().split()[0]},
}
json.dump(said, open(f"{here}/latest.json", "w"), ensure_ascii=False, indent=2)
PY
says "signed $apk and wrote latest.json"
if [ "$mode" = --dry-run ]; then
    dry=$(mktemp -d "$PWD/dist/dry-run.XXXXXX")
    (cd "$here" && mv "$apk" "$@" latest.json "$dry/")
    says "debug files in $dry"
    says "would commit the version, tag v$version, push main and the tag, publish $apk $* latest.json and update AUR"
    exit
fi

[ "$(git rev-parse HEAD)" = "$head" ] || stop "commit changed"
git diff --quiet HEAD || stop "checkout changed"
cp "$here/version.blood" "$version_file"
git diff --quiet HEAD || git commit -q -m "${BLUD_TITLE:-blud $version}" -- "$version_file"
[ -n "$tag" ] || git tag "v$version"
git push -q --atomic origin HEAD:main "v$version"
says "pushed"
cd "$here"
if [ -n "$tag" ] && [ "$(gh release view "v$version" -R "$repo" --json isDraft -q .isDraft)" = true ]; then
    gh release upload "v$version" -R "$repo" --clobber "$apk" "$@" latest.json
    gh release edit "v$version" -R "$repo" --title "blud $version" --notes-file "$notes" --draft=false
else
    gh release create "v$version" -R "$repo" --verify-tag --title "blud $version" --notes-file "$notes" "$apk" "$@" latest.json >/dev/null
fi
says "phones and desktops can update"
gh workflow run packages.yml -R OneNoted/aur >/dev/null && says "the aur repository is updating"
