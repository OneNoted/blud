#!/bin/bash
set -euo pipefail

export PATH="$HOME/.blood/bin:$PATH"
export BLOOD_CC="$PWD/vendor/wgpu/bin/clang"
case "$1" in
    android|types) ;;
    *)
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
    timeout 30 google-chrome --log-level=3 --headless --disable-gpu --no-first-run --disable-background-networking \
        --user-data-dir="$RUNNER_TEMP/chrome" --dump-dom about:blank >/dev/null
fi
case "$1" in
    types)
        blood check
        python3 .github/tests.py expected
        echo "tree=$(git rev-parse 'HEAD^{tree}')" >> "$GITHUB_OUTPUT"
        ;;
    android)
        test -n "$(find "$ANDROID_HOME/platforms" -name android.jar -print -quit)"
        sh phone/check.sh
        echo "android=ok" >> "$GITHUB_OUTPUT"
        ;;
    build)
        export BLOOD_DB="$HOME/.cache/blud-store"
        . tools/program.sh
        blood build --opt s "$entry" -o dist/blud
        command -v nfpm
        tools/package.sh --check
        echo "build=ok" >> "$GITHUB_OUTPUT"
        ;;
    *) python3 .github/tests.py "$1" ;;
esac
