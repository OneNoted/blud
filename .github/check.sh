#!/bin/bash
set -euo pipefail

part=$1
export PATH="$HOME/.blood/bin:$PATH" BLOOD_CC="$PWD/vendor/wgpu/bin/clang"
case $part in
    android)
        blood pkg fetch
        test -n "$(find "$ANDROID_HOME/platforms" -name android.jar -print -quit)"
        sh phone/check.sh
        ;;
    phone)
        sh tools/check-feel.sh
        blood check
        tools/test.sh phone
        ;;
    rest)
        sudo sysctl -q kernel.apparmor_restrict_unprivileged_userns=0
        bwrap --ro-bind / / true
        google-chrome --version
        ffmpeg -version > /dev/null
        ffprobe -version > /dev/null
        pdftoppm -v
        tools/test.sh rest
        ;;
    *) tools/test.sh "$part" ;;
esac
