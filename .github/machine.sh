#!/bin/bash
set -euo pipefail

sudo mount -t tmpfs -o size=4g,mode=1777 tmpfs /tmp
mkdir -p ~/.cache/blud
sudo mount -t tmpfs -o "size=8g,mode=700,uid=$(id -u),gid=$(id -g)" tmpfs ~/.cache/blud

# https://github.com/actions/runner-images/tree/main/images/ubuntu/scripts/build
sudo mkdir -p /opt/aside
for unused in /usr/local/include /usr/local/lib/libsourcekitdInProc.so; do
    if [[ -e $unused ]]; then sudo mv "$unused" /opt/aside/; fi
done

cold=(/usr/lib/x86_64-linux-gnu/libLLVM.so.19.1)
case $1 in
    program) cold+=("$ANDROID_HOME"/platforms/*/android.jar "$JAVA_HOME/lib/modules") ;;
    rest) cold+=("$(dirname "$(readlink -f "$(command -v chromium)")")"/*) ;;
esac
cat "${cold[@]}" > /dev/null 2>&1 &
