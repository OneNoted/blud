#!/bin/bash
set -euo pipefail

export PATH="$HOME/.blood/bin:$PATH"
export BLOOD_CC="$PWD/vendor/wgpu/bin/clang"
case "$1" in
    android|types) ;;
    *)
        mkdir -p "$HOME/.cache/blud-debs"
        .github/quiet.sh
        sudo .github/dependencies.sh "$TOOLS" "$HOME/.cache/blud-debs" &
        deps=$!
        tools/setup.sh &
        graphics=$!
        ;;
esac
.github/blood.sh
.github/packages.sh
if [[ -n ${deps:-} ]]; then
    wait "$deps"
    wait "$graphics"
fi
if [[ $1 == desktop || $1 == browser ]]; then
    command -v google-chrome
fi
case "$1" in
    types)
        sh tools/check-feel.sh
        blood check
        python3 .github/tests.py expected
        echo "tree=$(git rev-parse 'HEAD^{tree}')" >> "$GITHUB_OUTPUT"
        ;;
    android)
        test -n "$(find "$ANDROID_HOME/platforms" -name android.jar -print -quit)"
        sh phone/check.sh
        echo "android=ok" >> "$GITHUB_OUTPUT"
        ;;
    *) python3 .github/tests.py "$1" ;;
esac
