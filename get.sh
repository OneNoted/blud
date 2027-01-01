#!/bin/sh
set -eu

home=https://github.com/OneNoted/blud
files=${BLUD_FILES:-$home/releases/latest/download}
recipe=https://raw.githubusercontent.com/OneNoted/aur/main/packages/blud-bin/PKGBUILD
here=$(cd "$(dirname "$0")" 2>/dev/null && pwd || echo .)
case $here in */lib/blud) prefix=${here%/lib/blud} ;; *) prefix=${PREFIX:-$HOME/.local} ;; esac
app=$prefix/lib/blud
work=

if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then red=$(printf '\033[31m') bold=$(printf '\033[1m') plain=$(printf '\033[0m'); else red="" bold="" plain=""; fi
say() { printf '%s\n' "$*"; }
stop() { printf '%s\n' "${red}blud:${plain} $*" >&2; exit 1; }
has() { command -v "$1" >/dev/null 2>&1; }
get() { if has curl; then curl -fsSL --retry 3 "$1" -o "$2"; else wget -q "$1" -O "$2"; fi; }

distro() {
    [ -r /etc/os-release ] || { echo other; return; }
    (. /etc/os-release
    for id in ${ID:-} ${ID_LIKE:-}; do
        case $id in
            debian|ubuntu) echo debian; return ;;
            fedora|rhel) echo fedora; return ;;
            suse|opensuse*) echo suse; return ;;
            arch) echo arch; return ;;
            alpine|nixos|void) echo "$id"; return ;;
        esac
    done
    echo other)
}

dependencies() {
    cat <<'LIBS'
libwayland-client.so.0 libwayland-client0 libwayland-client libwayland-client0
libxkbcommon.so.0 libxkbcommon0 libxkbcommon libxkbcommon0
libxcb.so.1 libxcb1 libxcb libxcb1
libxcb-randr.so.0 libxcb-randr0 libxcb libxcb-randr0
libharfbuzz.so.0 libharfbuzz0b harfbuzz libharfbuzz0
libfontconfig.so.1 libfontconfig1 fontconfig libfontconfig1
libfreetype.so.6 libfreetype6 freetype libfreetype6
libvulkan.so.1 libvulkan1 vulkan-loader libvulkan1
libssl.so.3|libssl.so.4 libssl3|libssl4 openssl-libs libopenssl3
LIBS
}

packages() {
    dependencies | awk -v family="$family" -v lacks="$lacks" '
        BEGIN { split(lacks, names); for (i in names) missing[names[i]] = 1 }
        { split($1, lib, /[|]/); split($2, deb, /[|]/) }
        lib[1] in missing { one = family == "debian" ? deb[1] : family == "suse" ? $4 : $3; if (!(one in said)) print one; said[one] = 1 }
        END {
            if ("wl-paste" in missing) print "wl-clipboard"
            if ("libvulkan.so.1" in missing) print family == "suse" ? "libvulkan_radeon libvulkan_intel libvulkan_lvp" : "mesa-vulkan-drivers"
        }' | paste -sd ' ' -
}

missing() {
    out=$(ldd "$1/blud" 2>&1 || true)
    say "$out" | sed -n 's/^[[:space:]]*\([^ ]*\) => not found.*/\1/p'
    known=$(ldconfig -p 2>/dev/null || /sbin/ldconfig -p 2>/dev/null || echo libvulkan.so.1 libssl.so.3)
    case $known in *libvulkan.so.1*) ;; *) echo libvulkan.so.1 ;; esac
    case $known in *libssl.so.[34]*) ;; *) echo libssl.so.3 ;; esac
    [ -z "${WAYLAND_DISPLAY:-}" ] || has wl-paste || echo wl-paste
}

restore() {
    if [ ! -e "$app" ] && [ -d "$app.old" ]; then mv "$app.old" "$app"; fi
}

place() {
    install -d "$prefix/lib" "$prefix/bin" "$prefix/share/applications" "$prefix/share/icons/hicolor/scalable/apps"
    exec 9< "$prefix/lib"
    flock -n 9 || stop "another installation is in progress"
    restore
    trap 'restore; rm -rf "$app.new" "$work"' EXIT
    rm -rf "$app.new" "$app.old"
    cp -R "$1" "$app.new"
    libraries "$app.new"
    lacks=$(missing "$app.new" | sed '/^wl-paste$/d')
    [ -z "$lacks" ] || stop "still missing: $lacks"
    found=$("$app.new/blud" --version) || stop "the new program could not start"
    version=${2:-${found#blud }}
    [ -n "$version" ] && [ "$found" = "blud $version" ] || stop "unexpected version: $found"
    [ -s "$app.new/blud.desktop" ] && [ -s "$app.new/icon.svg" ] || stop "incomplete installation"
    if [ ! -e "$app" ]; then
        mv "$app.new" "$app"
    elif mv --help | grep -q -- --exchange; then
        mv --exchange -T "$app.new" "$app"
        mv "$app.new" "$app.old"
    else
        mv "$app" "$app.old"
        mv "$app.new" "$app"
    fi
    rm -rf "$app.old"
    ln -sfnT "$app/blud" "$prefix/bin/blud"
    cp "$app/icon.svg" "$prefix/share/icons/hicolor/scalable/apps/blud.svg"
    sed "s#^Exec=blud#Exec=\"$app/blud\"#" "$app/blud.desktop" > "$app/.desktop"
    mv "$app/.desktop" "$prefix/share/applications/blud.desktop"
    if has update-desktop-database; then update-desktop-database -q "$prefix/share/applications" 2>/dev/null || true; fi
    if has gtk-update-icon-cache; then gtk-update-icon-cache -qtf "$prefix/share/icons/hicolor" 2>/dev/null || true; fi
}

remove() {
    [ "$prefix" != /usr ] || stop "remove it the way it was installed, on Arch with: sudo pacman -R blud-bin"
    [ -e "$app/blud" ] || stop "it is not installed in $prefix"
    rm -rf "$app" "$app.new" "$app.old"
    rm -f "$prefix/bin/blud" "$prefix/share/applications/blud.desktop" "$prefix/share/icons/hicolor/scalable/apps/blud.svg"
    say "blud is gone. Your settings stay in ${XDG_STATE_HOME:-$HOME/.local/state}/blud"
}

arch() {
    get "$recipe" "$work/recipe" || stop "github could not be reached"
    { printf 'pkgver=%s\npkgrel=1\nsha256sums=(%s)\n' "$version" "$total"; cat "$work/recipe"; } > "$work/PKGBUILD"
    cd "$work"
    BUILDDIR=$work SRCDEST=$work PKGDEST=$work PKGEXT=.pkg.tar makepkg -si ${had:+--noconfirm} || stop "the package could not be installed"
}

libraries() {
    lacks=$(missing "$1" | sort -u)
    [ -n "$lacks" ] || return 0
    need=$(packages)
    sudo=
    [ "$(id -u)" = 0 ] || sudo=sudo
    case $family in
        debian) how="apt-get install -y $need" ;;
        fedora) how="dnf install -y $need" ;;
        suse) how="zypper install -y $need" ;;
        *) how= ;;
    esac
    if [ -z "$need" ] || [ -z "$how" ]; then
        say "blud needs these libraries, which are not installed: $lacks"
    else
        [ -z "$sudo" ] || how="sudo $how"
        say "blud needs a few libraries: $need"
        answer=n
        if [ -z "$quiet" ] && [ -r /dev/tty ] && [ -t 1 ]; then
            printf '%s' "install them with ${bold}$how${plain}? [Y/n] "
            read -r answer < /dev/tty || answer=n
        elif [ "$(id -u)" = 0 ]; then answer=y; fi
        case $answer in
            n*|N*) say "install them with: $how" ;;
            *) [ "$family" != debian ] || $sudo apt-get update -qq || true; $how ;;
        esac
    fi
}

latest() {
    has curl || has wget || stop "curl or wget is needed to look for a new version"
    work=$(mktemp -d)
    trap 'rm -rf "$work"' EXIT
    get "$files/latest.json" "$work/latest.json" || stop "github could not be reached"
    cat "$work/latest.json"
}

welcome() {
    version=$1 had=$2
    if [ -n "$had" ]; then say "blud $version is here, it was $had"; else say "${bold}blud $version is installed${plain} in $app"; fi
    [ -z "$quiet" ] || return 0
    case :$PATH: in *":$prefix/bin:"*) run=blud ;; *) run=$prefix/bin/blud ;; esac
    if [ -z "$had" ]; then
        say
        say "connect it to T3 Code once:  $run pair"
        say "then open it:                $run"
        say "just looking?                BLUD_DEMO=1 $run"
    fi
}

main() {
    quiet=
    case ${1:-} in
        --dependencies) dependencies; return ;;
        --latest) latest; return ;;
        --remove) remove; return ;;
        --quiet) quiet=1 ;;
        "") ;;
        *) say "usage: get.sh [--quiet | --latest | --remove]"; return ;;
    esac
    [ "$(uname -s)" = Linux ] || stop "it runs on Linux. The Android app is at $home/releases/latest"
    [ "$(uname -m)" = x86_64 ] || stop "there is no build for $(uname -m) yet, only for x86_64"
    has curl || has wget || stop "curl or wget is needed to fetch it"
    family=$(distro)
    case $family in
        alpine) stop "it needs glibc, which Alpine does not have" ;;
        nixos) stop "NixOS keeps libraries elsewhere. Run this inside steam-run: steam-run sh get.sh" ;;
        arch) if [ -z "$quiet" ] && [ -z "${PREFIX:-}" ] && [ -t 1 ] && [ "$(id -u)" != 0 ] && has makepkg; then prefix=/usr app=/usr/lib/blud; fi ;;
    esac
    [ "$prefix" != /usr ] || [ "$family" = arch ] || stop "update it the way it was installed"

    work=$(mktemp -d)
    trap 'rm -rf "$work"' EXIT
    trap 'exit 1' INT TERM
    if [ -z "$quiet" ] && [ "$prefix" != /usr ] && [ "$here" != "$app" ] && [ -x "$here/blud" ] && [ -e "$here/blud.desktop" ]; then
        place "$here"
        welcome "$version" ""
        return
    fi

    get "$files/latest.json" "$work/latest.json" || stop "github could not be reached"
    release=$(tr -d '\r\n\t' < "$work/latest.json" | sed 's/\\./_/g')
    version=$(say "$release" | sed -nE 's/.*"version" *: *"([0-9]+\.[0-9]+\.[0-9]+)".*/\1/p')
    linux=$(say "$release" | sed -nE 's/.*"linux" *: *\{([^{}]*)\}.*/\1/p')
    name=$(say "$linux" | sed -nE 's/.*"file" *: *"([^"]+)".*/\1/p')
    total=$(say "$linux" | sed -nE 's/.*"sha256" *: *"([0-9a-f]{64})".*/\1/p')
    [ -n "$version" ] && [ "$name" = "blud-$version-linux-x86_64.tar.gz" ] && [ -n "$total" ] || stop "could not read the Linux release"
    had=$("$app/blud" --version 2>/dev/null | sed 's/^blud //' || true)
    if [ "$had" = "$version" ] && [ -z "${BLUD_AGAIN:-}" ]; then say "blud $version is already the newest"; return; fi
    [ -n "$quiet" ] || say "fetching blud $version"
    get "$files/$name" "$work/$name" || stop "the download broke off, try again"
    [ "$(sha256sum "$work/$name" | cut -d' ' -f1)" = "$total" ] || stop "the download is damaged, nothing was changed"
    if [ "$prefix" = /usr ]; then arch; return; fi
    mkdir "$work/new"
    tar -xzf "$work/$name" -C "$work/new" --strip-components=1

    place "$work/new" "$version"
    welcome "$version" "$had"
}

main "$@"
