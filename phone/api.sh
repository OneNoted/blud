#!/bin/sh
set -eu
jar=${ANDROID_JAR_28:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}/platforms/android-28/android.jar}
if [ ! -f "$jar" ] && [ -z "${ANDROID_JAR_28:-}" ]; then
    jar=${TMPDIR:?}/blud-phone/android-28.jar
    if [ ! -f "$jar" ]; then
        mkdir -p "$(dirname "$jar")"
        part=$(mktemp -d "$jar.XXXXXX")
        trap 'rm -rf "$part"' EXIT
        curl -fsSL --retry 3 https://dl.google.com/android/repository/platform-28_r06.zip -o "$part/sdk.zip"
        echo "8452dbbf9668a428abb243c4f02a943b7aa83af3cca627629a15c4c09f28e7bd  $part/sdk.zip" | sha256sum --status -c -
        unzip -p "$part/sdk.zip" '*/android.jar' > "$part/android.jar"
        mv "$part/android.jar" "$jar"
    fi
fi
realpath "$jar"
