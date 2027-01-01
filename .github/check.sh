#!/bin/bash
set -euo pipefail

part=$1
until [[ -s ~/tools.code ]]; do sleep 0.2; done
if [[ $(< ~/tools.code) != 0 ]]; then
    cat ~/tools.log
    exit 1
fi
export PATH="$HOME/.blood/bin:$PATH" BLOOD_CC="$PWD/vendor/wgpu/bin/clang"
case $part in
    android)
        blood pkg fetch
        ls "$ANDROID_HOME"/platforms/*/android.jar > /dev/null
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
