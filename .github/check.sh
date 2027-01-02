#!/bin/bash
set -euo pipefail

part=$1
export PATH="$HOME/.blood/bin:$PATH" BLOOD_CC="$PWD/vendor/wgpu/bin/clang"

until [[ -s ~/tools.code ]]; do sleep 0.2; done
if [[ $(< ~/tools.code) != 0 ]]; then
    cat ~/tools.log
    exit 1
fi
case $part in
    program)
        sh tools/check-feel.sh
        ls "$ANDROID_HOME"/platforms/*/android.jar > /dev/null
        TMPDIR=$HOME/.cache/blud-tools sh phone/check.sh
        blood check
        ;;
    rest)
        sudo sysctl -q kernel.apparmor_restrict_unprivileged_userns=0
        bwrap --ro-bind / / true
        command -v chromium
        ffmpeg -version > /dev/null
        ffprobe -version > /dev/null
        pdftoppm -v
        tools/test.sh rest
        ;;
    level)
        blood build --dev look.main -o dist/eye
        sh tools/check-level.sh dist/eye
        ;;
    prove) XDG_CACHE_HOME=$HOME/.cache/blud-tools tools/explore/run.sh prove ;;
    *) tools/test.sh "$part" ;;
esac
mkdir -p ~/.cache/blud-passed
date > ~/.cache/blud-passed/when
