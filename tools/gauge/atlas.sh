#!/bin/sh
set -eu
root=$(cd "$(dirname "$0")/../.." && pwd)
jni=$(dirname "$(find "${ANDROID_NDK_HOME:?}" -name jni.h | head -1)")
room=$(mktemp -d)
trap 'rm -rf "$room"' EXIT
mkdir "$room/jni"
cp "$jni/jni.h" "$room/jni/"
clang -std=c23 -O2 -g -fsanitize=address,undefined -D__ANDROID__ -I"$root/pkg/ui/android/host" -I"$room/jni" "$root/tools/gauge/atlas.c" "$root/pkg/ui/android/host/text_atlas_android.c" -lm -o "$room/atlas"
"$room/atlas"
