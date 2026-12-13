#!/usr/bin/env bash
# Runs inside the booted emulator (see screenshots.yml): installs the debug app + test APK, runs the screenshot
# test and pulls the images to dist/screenshots.
set -uo pipefail
OUT=dist/screenshots
mkdir -p "$OUT"
APP=app/build/outputs/apk/debug/app-debug.apk
TEST=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

adb wait-for-device
adb shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 1; done'
adb shell rm -rf /data/local/tmp/shots
adb install -r -g "$APP"
adb install -r -g "$TEST"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb logcat -c
# The emulator has a hardware keyboard; show the on-screen one anyway for the keyboard screenshot.
adb shell settings put secure show_ime_with_hard_keyboard 1

# A freshly booted emulator is busy for a while (Play services updates); starting too early can ANR the app.
sleep 90
for attempt in 1 2 3; do
  adb shell am instrument -w -e class app.sshnell.screens.StoreScreenshots \
    com.gauravk.sshnell.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/instrument.txt"
  grep -q "OK (1 test)" "$OUT/instrument.txt" && break
  echo "Attempt $attempt did not finish cleanly; retrying"
  adb shell pm clear com.gauravk.sshnell.debug; sleep 20
done

adb pull /data/local/tmp/shots/. "$OUT/" || true

# Screen recording for the Play Console foreground service declaration (see FgsDemoVideo).
adb shell rm -f /data/local/tmp/fgs-demo.mp4
adb shell screenrecord --bit-rate 6000000 --time-limit 170 /data/local/tmp/fgs-demo.mp4 &
REC=$!
sleep 2
adb shell am instrument -w -e class app.sshnell.screens.FgsDemoVideo \
  com.gauravk.sshnell.debug.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/instrument-fgs.txt"
sleep 2
adb shell pkill -INT screenrecord || true
wait $REC || true
sleep 3
adb pull /data/local/tmp/fgs-demo.mp4 "$OUT/fgs-demo.mp4" || true
adb logcat -d -b crash > "$OUT/crash.txt" || true
adb logcat -d > "$OUT/logcat.txt" || true
ls -la "$OUT"
