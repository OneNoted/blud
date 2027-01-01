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
    --prepare:0|--dry-run:2|--dry-run:3|release:2|release:3) ;;
    *) stop "usage: tools/release.sh --prepare | [--dry-run] VERSION NEWS [NOTES]" ;;
esac
repo=OneNoted/blud
cd "$(dirname "$0")/.."
top=$PWD
here=$(mktemp -d)
trap 'rm -rf "$here"' EXIT
git diff --quiet HEAD || stop "commit changes before preparing or releasing"
head=$(git rev-parse HEAD)
ready=$top/dist/ready/$head

keep() {
    (cd "$1" && sha256sum desktop.tar.gz phone.tar > sums)
    mkdir -p "$top/dist/ready"
    rm -rf "$ready"
    mv -T "$1" "$ready"
}

desktop() {
    podman build -q --layers --iidfile "$here/image" -f "$here/src/tools/Containerfile" "$here/src" >/dev/null
    podman run --rm -v "$here/src:/src:ro" -v "$here/built:/out" \
        -v "$HOME/.blood/toolchains/v$BLOOD_TOOLCHAIN:/blood:ro" -v blud-ship:/home/runner/.cache/blood \
        "$(cat "$here/image")" sh -ec '
            cp -a /src/. .
            .github/packages.sh
            . tools/program.sh
            blood build --opt s "$entry" -o dist/blud
            tools/package.sh --check
            cp dist/blud-0.0.0-linux-x86_64.tar.gz /out/desktop.tar.gz
        '
    says "desktop built and checked"
}

phone() {
    cd "$here/phone"
    blood pkg fetch
    TMPDIR=$here sh phone/build.sh --ready "$here/built/phone.tar"
    says "phone built"
}

build() {
    BLOOD_TOOLCHAIN=$(sed -n 's|.*refs/tags/v\([0-9.]*\)".*|\1|p' package.lock | sort -u)
    export BLOOD_TOOLCHAIN BLOOD_CACHE_MAX_GB=40
    unset BLUD_ID BLUD_KEYSTORE BLUD_KEYSTORE_PASS
    mkdir "$here/src" "$here/built"
    git archive "$head" -o "$here/src.tar"
    tar -xf "$here/src.tar" -C "$here/src"
    cp -a "$here/src" "$here/phone"
    desktop & linux=$!
    (phone) & android=$!
    failed=
    wait "$linux" || failed=desktop
    wait "$android" || failed="$failed phone"
    [ -z "$failed" ] || stop "build failed: $failed"
    keep "$here/built"
}

proven() {
    gh run download "$1" -R "$repo" -n "$2" -D "$here/got" &&
        gh attestation verify "$here/got/$3" -R "$repo" --source-digest "$head" --source-ref refs/heads/main --deny-self-hosted-runners \
            --cert-identity "https://github.com/$repo/.github/workflows/ready.yml@refs/heads/main" >/dev/null
}

fetch() {
    run=$(gh run list -R "$repo" -w ready.yml -b main -e push -c "$head" -L 1 --json databaseId,status,conclusion -q '.[] | "\(.databaseId) \(.status) \(.conclusion)"') || return 1
    case $run in *" completed success") ;; *) return 1 ;; esac
    run=${run%% *}
    mkdir "$here/got"
    proven "$run" desktop desktop.tar.gz & linux=$!
    proven "$run" phone phone.tar & android=$!
    wait "$linux" && wait "$android" || stop "nothing proves that GitHub built these packages from $head. tools/release.sh --prepare builds them here"
    keep "$here/got"
}

if [ "$mode" = --prepare ]; then
    build
    says "ready to release $head"
    exit
fi

version=$1 tag=v$1
echo "$version" | grep -qxE '[0-9]{1,5}\.[0-9]{1,5}\.[0-9]{1,5}' || stop "invalid version"
news=$(readlink -f "$2") notes=$(readlink -f "${3:-$2}")
[ -r "$news" ] && [ -r "$notes" ] || stop "missing release notes"
[ -n "${3:-}" ] || { sed 's/^/- /' "$news" > "$here/notes.md"; notes=$here/notes.md; }
if [ "$mode" = release ]; then : "${BLUD_KEYSTORE:?the key that signs the phone app}" "${BLUD_KEYSTORE_PASS:?its password}"; fi

checked() {
    tree=$(git rev-parse "$head^{tree}")
    gh api "repos/$repo/actions/workflows/ci.yml/runs?status=success&per_page=100" -q '.workflow_runs[].head_commit.tree_id' | grep -qx "$tree"
}
checked & checking=$!
curl -fsSL "https://github.com/$repo/releases/latest/download/latest.json" -o "$here/before.json" & asking=$!
git fetch -q origin main --tags || git fetch -q origin main --tags
wait "$asking" || stop "the latest release could not be read"
said=$(python3 - "$here/before.json" "$version" "${BLUD_BUILD:-0}" <<'PY'
import json, sys
last = json.load(open(sys.argv[1]))
old, new = ([int(n) for n in v.split(".")] for v in (last["version"], sys.argv[2]))
print(last["version"], max(last["code"] + 1, int(sys.argv[3])), last["linux"]["sha256"] if new == old else "newer" if new > old else "older")
PY
)
last=${said%% *} state=${said##* } build=${said#* } build=${build%% *}
tagged=$(git rev-parse -q --verify "refs/tags/$tag^{commit}" || true)
[ -z "$tagged" ] || [ "$tagged" = "$head" ] || stop "$tag belongs to another commit"

aur() { gh workflow run packages.yml -R OneNoted/aur -f package=blud-bin -f version="$version" -f sha256="$1" >/dev/null 2>&1; }
case $state in
    older) stop "$version is older than $last, which is out" ;;
    newer) ;;
    *)
        [ "$mode" = release ] || stop "$version is out already"
        aur "$state" || gh workflow run packages.yml -R OneNoted/aur >/dev/null
        says "$version is out already, the aur repository looks at it again"
        exit ;;
esac
git merge-base --is-ancestor "v$last" "$head" || stop "$head does not contain $last"
if [ "$mode" = release ]; then
    git merge-base --is-ancestor "$head" origin/main || stop "$head is not on main"
    wait "$checking" || [ "${BLUD_CHECKED:-}" = "$head" ] || stop "GitHub has not checked $head. If you have, set BLUD_CHECKED=$head"
else
    wait "$checking" || says "GitHub has not checked $head, a real release would stop here"
fi

whole() { (cd "$ready" 2>/dev/null && sha256sum --status -c sums); }
if whole; then
    says "packages of $head are here"
elif fetch; then
    says "packages of $head came from GitHub, with proof"
else
    says "GitHub has no finished packages of $head, building them here"
    (build)
fi
whole || stop "the packages of $head are damaged, remove $ready"

out=$here/out
mkdir "$out"
SOURCE_DATE_EPOCH=$(git show -s --format=%ct "$head")
export SOURCE_DATE_EPOCH
if [ "$mode" = --dry-run ]; then
    export BLUD_KEYSTORE="$here/debug.keystore" BLUD_KEYSTORE_PASS=android
    keytool -genkeypair -keystore "$BLUD_KEYSTORE" -storepass:env BLUD_KEYSTORE_PASS -alias blud -keyalg RSA -keysize 2048 -validity 365 -dname CN=blud 2>/dev/null
fi
tools/package.sh --stamp "$ready/desktop.tar.gz" "$version" "$out" >/dev/null & linux=$!
sh phone/build.sh --stamp "$ready/phone.tar" "$version" "$build" "$out/blud-$version.apk" & android=$!
wait "$linux" && wait "$android" || stop "the packages could not be made"
python3 - "$out" "$version" "$build" "$news" <<'PY'
import hashlib, json, sys
out, version, build, news = sys.argv[1:]
def sha(name): return hashlib.sha256(open(f"{out}/{name}", "rb").read()).hexdigest()
app, tarball = f"blud-{version}.apk", f"blud-{version}-linux-x86_64.tar.gz"
said = {
    "version": version,
    "code": int(build),
    "notes": [line.strip() for line in open(news) if line.strip()],
    "android": {"file": app, "sha256": sha(app), "size": len(open(f"{out}/{app}", "rb").read())},
    "linux": {"file": tarball, "sha256": sha(tarball)},
}
json.dump(said, open(f"{out}/latest.json", "w"), ensure_ascii=False, indent=2)
PY
cd "$out"
sha256sum -- * | sort -k 2 > "$here/sums"
says "signed and packed $version, number $build"
if [ "$mode" = --dry-run ]; then
    dry=$(mktemp -d "$top/dist/dry-run.XXXXXX")
    mv "$out"/* "$dry/"
    says "debug files in $dry"
    exit
fi

there() { gh release view "$tag" -R "$repo" --json assets -q '.assets[] | select(.state == "uploaded") | "\(.digest | ltrimstr("sha256:"))  \(.name)"' | sort -k 2; }
if gh release view "$tag" -R "$repo" >/dev/null 2>&1; then
    gh release edit "$tag" -R "$repo" --target "$head" --title "blud $version" --notes-file "$notes" >/dev/null
else
    gh release create "$tag" -R "$repo" --draft --target "$head" --title "blud $version" --notes-file "$notes" >/dev/null
fi
asked=
sum=$(sed -n "s/  blud-$version-linux-x86_64.tar.gz$//p" "$here/sums")
if aur "$sum"; then asked=1; fi
there > "$here/there"
set --
for file in *; do
    [ "$file" = latest.json ] || grep -qxF "$(grep "  $file$" "$here/sums")" "$here/there" || set -- "$@" "$file"
done
[ $# = 0 ] || gh release upload "$tag" -R "$repo" --clobber "$@" >/dev/null
gh release upload "$tag" -R "$repo" --clobber latest.json >/dev/null
there | cmp - "$here/sums" || stop "GitHub holds other files than these. Run it again"
says "uploaded"
[ -n "$tagged" ] || git -C "$top" tag "$tag" "$head"
git -C "$top" push -q origin "refs/tags/$tag"
gh release edit "$tag" -R "$repo" --draft=false --latest >/dev/null
says "phones and desktops can update"
nix() {
    git fetch -q origin main || return 1
    base=$(git rev-parse origin/main) || return 1
    git show "$base:nix/release.json" > "$here/was.json" || return 1
    python3 - "$version" "$out/blud-$version-linux-x86_64.tar.gz" > "$here/release.json" <<'RELEASE' || return 1
import base64, hashlib, json, sys
with open(sys.argv[2], "rb") as archive:
    digest = hashlib.sha256(archive.read()).digest()
print(json.dumps({"version": sys.argv[1], "hash": "sha256-" + base64.b64encode(digest).decode()}, indent=2))
RELEASE
    if cmp -s "$here/was.json" "$here/release.json"; then
        says "the Nix package already has $version"
        return 0
    fi
    export GIT_INDEX_FILE="$here/index"
    git read-tree "$base" || return 1
    blob=$(git hash-object -w "$here/release.json") || return 1
    git update-index --cacheinfo "100644,$blob,nix/release.json" || return 1
    tree=$(git write-tree) || return 1
    commit=$(git commit-tree "$tree" -p "$base" -m "Nix: blud $version") || return 1
    git push -q origin "$commit:refs/heads/main" || return 1
    says "the Nix package follows"
}
(cd "$top" && nix) || stop "the release is published but the Nix package could not be updated"
[ -n "$asked" ] || gh workflow run packages.yml -R OneNoted/aur >/dev/null
says "the aur repository is updating"
