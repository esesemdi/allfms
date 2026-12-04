#!/bin/bash
# CI only: installs the built APK on an emulator, presses a few keys and saves screenshots into ./shots.
set -u
PKG=io.github.esesemdi.allfms
OUT=shots
mkdir -p "$OUT"
N=0
shot() { N=$((N + 1)); sleep 2; adb exec-out screencap -p > "$OUT/$(printf '%02d' $N)-$1.png"; echo "shot $N $1"; }

adb install -r allfms.apk || { echo "install failed" | tee "$OUT/problems.txt"; exit 1; }
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 6
shot start
# The app accepts a hardware keyboard: F12 = ON/OFF, F5 = 5L, letters, Enter.
adb shell input keyevent 142
shot selftest
sleep 5
shot init
adb shell input keyevent 135
shot fpl
adb shell input text YBR
adb shell input keyevent 66
shot waypoint
adb shell input keyevent 66
adb shell input text CYBR
adb shell input keyevent 66
adb shell input keyevent 66
shot fpl2
# one real touch: the LESSONS button at the top right
SIZE=$(adb shell wm size | tail -1 | sed 's/.*: //')
W=${SIZE%x*}
adb shell input tap $((W - 150)) 190
shot lessons
adb shell input keyevent 4
# press and hold somewhere on the keyboard: a help card must open
H=${SIZE#*x}
adb shell input swipe $((W / 2)) $((H * 8 / 10)) $((W / 2)) $((H * 8 / 10)) 900
shot helpcard
adb shell input tap $((W / 2)) $((H / 2))
adb shell settings put system user_rotation 1
adb shell settings put system accelerometer_rotation 0
sleep 3
shot landscape
adb shell settings put system user_rotation 0
adb logcat -d -s AndroidRuntime:E > "$OUT/crash.txt" 2>&1
if grep -q "FATAL EXCEPTION" "$OUT/crash.txt"; then echo "the app crashed" | tee -a "$OUT/problems.txt"; fi
if ! adb shell pidof $PKG > /dev/null; then echo "the app is not running at the end" | tee -a "$OUT/problems.txt"; fi
[ ! -f "$OUT/problems.txt" ]
