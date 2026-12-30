#!/bin/sh
set -eu

home=https://github.com/OneNoted/blud
files=${BLUD_FILES:-$home/releases/latest/download}
here=$(cd "$(dirname "$0")" 2>/dev/null && pwd || echo .)
case $here in */lib/blud) prefix=${here%/lib/blud} ;; *) prefix=${PREFIX:-$HOME/.local} ;; esac
app=$prefix/lib/blud
work=

if [ -t 1 ] && [ -z "${NO_COLOR:-}" ]; then red=$(printf '\033[31m') bold=$(printf '\033[1m') plain=$(printf '\033[0m'); else red= bold= plain=; fi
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

packages() {
    for lib; do
        case $lib:$family in
            wl-paste:*) echo wl-clipboard ;;
            libvulkan.so.1:debian) echo libvulkan1 mesa-vulkan-drivers ;;
            libvulkan.so.1:fedora) echo vulkan-loader mesa-vulkan-drivers ;;
            libvulkan.so.1:suse) echo libvulkan1 libvulkan_radeon libvulkan_intel libvulkan_lvp ;;
            libwayland-client.so.0:debian|libwayland-client.so.0:suse) echo libwayland-client0 ;;
            libwayland-client.so.0:fedora) echo libwayland-client ;;
            libxkbcommon.so.0:debian|libxkbcommon.so.0:suse) echo libxkbcommon0 ;;
            libxkbcommon.so.0:fedora) echo libxkbcommon ;;
            libxcb.so.1:debian|libxcb.so.1:suse) echo libxcb1 ;;
            libxcb.so.1:fedora) echo libxcb ;;
            libharfbuzz.so.0:debian) echo libharfbuzz0b ;;
            libharfbuzz.so.0:fedora) echo harfbuzz ;;
            libharfbuzz.so.0:suse) echo libharfbuzz0 ;;
            libfontconfig.so.1:debian|libfontconfig.so.1:suse) echo libfontconfig1 ;;
            libfontconfig.so.1:fedora) echo fontconfig ;;
            libfreetype.so.6:debian|libfreetype.so.6:suse) echo libfreetype6 ;;
            libfreetype.so.6:fedora) echo freetype ;;
            libssl.so.3:debian) echo libssl3 ;;
            libssl.so.3:fedora) echo openssl-libs ;;
            libssl.so.3:suse) echo libopenssl3 ;;
        esac
    done | tr '\n' ' ' | sed 's/ *$//'
}

missing() {
    out=$(ldd "$1/blud" 2>&1 || true)
    say "$out" | sed -n 's/^[[:space:]]*\([^ ]*\) => not found.*/\1/p'
    known=$(ldconfig -p 2>/dev/null || /sbin/ldconfig -p 2>/dev/null || echo libvulkan.so.1 libssl.so.3)
    case $known in *libvulkan.so.1*) ;; *) echo libvulkan.so.1 ;; esac
    case $known in *libssl.so.[34]*) ;; *) echo libssl.so.3 ;; esac
    [ -z "${WAYLAND_DISPLAY:-}" ] || has wl-paste || echo wl-paste
}

place() {
    install -d "$prefix/lib" "$prefix/bin" "$prefix/share/applications" "$prefix/share/icons/hicolor/scalable/apps"
    exec 9< "$prefix/lib"
    flock -n 9 || stop "another installation is in progress"
    rm -rf "$app.old"
    trap 'rm -rf "$app.old" "$work"' EXIT
    cp -R "$1" "$app.old"
    libraries "$app.old"
    lacks=$(missing "$app.old" | sed '/^wl-paste$/d')
    [ -z "$lacks" ] || stop "still missing: $lacks"
    found=$("$app.old/blud" --version) || stop "the new program could not start"
    version=${2:-${found#blud }}
    [ -n "$version" ] && [ "$found" = "blud $version" ] || stop "unexpected version: $found"
    [ -s "$app.old/blud.desktop" ] && [ -s "$app.old/icon.svg" ] || stop "incomplete installation"
    if [ -e "$app" ]; then
        python3 - "$app" "$app.old" <<'PYTHON'
import ctypes, os, sys
libc = ctypes.CDLL(None, use_errno=True)
if libc.renameat2(-100, os.fsencode(sys.argv[1]), -100, os.fsencode(sys.argv[2]), 2):
    sys.exit("could not exchange installations: " + os.strerror(ctypes.get_errno()))
PYTHON
    else
        mv "$app.old" "$app"
    fi
    ln -sfnT "$app/blud" "$prefix/bin/blud"
    cp "$app/icon.svg" "$prefix/share/icons/hicolor/scalable/apps/blud.svg"
    sed "s#^Exec=.*#Exec=\"$app/blud\"#" "$app/blud.desktop" > "$prefix/share/applications/blud.desktop"
    if has update-desktop-database; then update-desktop-database -q "$prefix/share/applications" 2>/dev/null || true; fi
    if has gtk-update-icon-cache; then gtk-update-icon-cache -qtf "$prefix/share/icons/hicolor" 2>/dev/null || true; fi
}

remove() {
    [ -e "$app/blud" ] || stop "it is not installed in $prefix"
    rm -rf "$app" "$app.new" "$app.old"
    rm -f "$prefix/bin/blud" "$prefix/share/applications/blud.desktop" "$prefix/share/icons/hicolor/scalable/apps/blud.svg"
    say "blud is gone. Your settings stay in ${XDG_STATE_HOME:-$HOME/.local/state}/blud"
}

arch() {
    for helper in yay paru; do
        if has $helper && [ -t 1 ]; then exec $helper -S blud-bin; fi
    done
}

libraries() {
    lacks=$(missing "$1" | sort -u)
    [ -n "$lacks" ] || return 0
    need=$(packages $lacks)
    case $family in
        debian) how="apt-get install -y $need" ;;
        fedora) how="dnf install -y $need" ;;
        suse) how="zypper install -y $need" ;;
        *) how= ;;
    esac
    if [ -z "$need" ] || [ -z "$how" ]; then
        say "blud needs these libraries, which are not installed: $(echo $lacks)"
    else
        [ "$(id -u)" = 0 ] || how="sudo $how"
        say "blud needs a few libraries: $need"
        answer=n
        if [ -z "$quiet" ] && [ -r /dev/tty ] && [ -t 1 ]; then
            printf '%s' "install them with ${bold}$how${plain}? [Y/n] "
            read -r answer < /dev/tty || answer=n
        elif [ "$(id -u)" = 0 ]; then answer=y; fi
        case $answer in
            n*|N*) say "install them with: $how" ;;
            *) [ "$family" != debian ] || ${how%%apt-get*}apt-get update -qq || true; $how ;;
        esac
    fi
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
        --remove) remove; return ;;
        --quiet) quiet=1 ;;
        "") ;;
        *) say "usage: get.sh [--quiet | --remove]"; return ;;
    esac
    [ "$(uname -s)" = Linux ] || stop "it runs on Linux. The Android app is at $home/releases/latest"
    [ "$(uname -m)" = x86_64 ] || stop "there is no build for $(uname -m) yet, only for x86_64"
    has curl || has wget || stop "curl or wget is needed to fetch it"
    family=$(distro)
    case $family in
        alpine) stop "it needs glibc, which Alpine does not have" ;;
        nixos) stop "NixOS keeps libraries elsewhere. Run this inside steam-run: steam-run sh get.sh" ;;
        arch) [ -n "$quiet" ] || [ -n "${PREFIX:-}" ] || arch ;;
    esac

    has python3 || stop "python3 is needed to install blud"
    work=$(mktemp -d)
    trap 'rm -rf "$work"' EXIT
    trap 'exit 1' INT TERM
    if [ -z "$quiet" ] && [ "$here" != "$app" ] && [ -x "$here/blud" ] && [ -e "$here/blud.desktop" ]; then
        place "$here"
        welcome "$version" ""
        return
    fi

    get "$files/latest.json" "$work/latest.json" || stop "github could not be reached"
    release=$(python3 - "$work/latest.json" <<'PYTHON'
import json, re, sys
with open(sys.argv[1]) as f:
    data = json.load(f)
version, linux = data["version"], data["linux"]
if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version) or linux["file"] != f"blud-{version}-linux-x86_64.tar.gz" or not re.fullmatch("[0-9a-f]{64}", linux["sha256"]):
    sys.exit("invalid Linux release")
print(version, linux["sha256"])
PYTHON
    ) || stop "could not read the Linux release"
    version=${release% *}
    total=${release#* }
    name=blud-$version-linux-x86_64.tar.gz
    had=$("$app/blud" --version 2>/dev/null | sed 's/^blud //' || true)
    if [ "$had" = "$version" ] && [ -z "${BLUD_AGAIN:-}" ]; then say "blud $version is already the newest"; return; fi
    [ -n "$quiet" ] || say "fetching blud $version"
    get "$files/$name" "$work/$name" || stop "the download broke off, try again"
    [ "$(sha256sum "$work/$name" | cut -d' ' -f1)" = "$total" ] || stop "the download is damaged, nothing was changed"
    mkdir "$work/new"
    tar -xzf "$work/$name" -C "$work/new" --strip-components=1

    place "$work/new" "$version"
    welcome "$version" "$had"
}

main "$@"
