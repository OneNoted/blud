#!/bin/bash
set -euo pipefail

part=$1
state=$HOME/.cache/blud
export PATH="$HOME/.blood/bin:$PATH" BLOOD_CC="$PWD/vendor/wgpu/bin/clang"

until [[ -s ~/tools.code ]]; do sleep 0.2; done
if [[ $(< ~/tools.code) != 0 ]]; then
    cat ~/tools.log
    exit 1
fi
fresh=
[[ -f $state/package.lock ]] || fresh=yes
if ! cmp -s package.lock "$state/package.lock"; then
    blood pkg fetch
    cp package.lock "$state/package.lock"
fi
case $part in
    program)
        sh tools/check-feel.sh
        ls "$ANDROID_HOME"/platforms/*/android.jar > /dev/null
        TMPDIR=$state sh phone/check.sh
        blood check
        ;;
    rest)
        sudo sysctl -q kernel.apparmor_restrict_unprivileged_userns=0
        bwrap --ro-bind / / true
        cat /opt/google/chrome/chrome > /dev/null &
        command -v google-chrome
        ffmpeg -version > /dev/null
        ffprobe -version > /dev/null
        pdftoppm -v
        tools/test.sh rest
        ;;
    *) tools/test.sh "$part" ;;
esac
if [[ $part != long-[2-9] && ( -n $fresh || $SECONDS -gt 90 ) ]]; then echo "renew=true" >> "$GITHUB_OUTPUT"; fi
mkdir -p ~/.cache/blud-passed
date > ~/.cache/blud-passed/when
