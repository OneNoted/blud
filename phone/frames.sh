#!/bin/sh
set -eu
adb=${ADB:-${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb}
id=${BLUD_ID:-io.github.onenoted.blud.next}
case ${1:-read} in
    start) "$adb" shell dumpsys SurfaceFlinger --timestats -enable ;;
    read|stop) ;;
    *) exit 2 ;;
esac
date -u +%FT%TZ
"$adb" shell dumpsys SurfaceFlinger --timestats -dump | awk -v package="$id/" '
    /^layerName = / { found = index($0, "SurfaceView[" package) && index($0, "(BLAST)") }
    found && /^(layerName|totalFrames|droppedFrames|lateAcquireFrames|frameRate |averageFPS )/ {print}
    found && /^present2present histogram/ {print; getline; print}
'
"$adb" shell dumpsys meminfo "$id" | grep 'TOTAL PSS:' || :
"$adb" logcat -d -s ActivityTaskManager:I | grep -F "Displayed $id/" | tail -n 3
"$adb" logcat -d -s BludMeter:I BludFrame:I | tail -n 80
if [ "${1:-}" = stop ]; then "$adb" shell dumpsys SurfaceFlinger --timestats -disable; fi
