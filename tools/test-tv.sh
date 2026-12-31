#!/usr/bin/env bash
set -euo pipefail
adb shell wm size 1920x1080
adb shell wm density 320
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb shell settings put secure show_ime_with_hard_keyboard 0
adb shell settings put global policy_control immersive.full=dev.bot3.player
adb install -t app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
mkdir -p screens
adb shell am instrument -w dev.bot3.player.test/androidx.test.runner.AndroidJUnitRunner | tee result.txt
adb exec-out screencap -p > screens/end.png
adb logcat -d -s AndroidRuntime:E TestRunner:E | tail -100
for name in failure 01-login 02-live 03-movies 04-series 05-episodes; do
  if adb shell run-as dev.bot3.player test -s "files/screens/$name.png"; then
    adb exec-out run-as dev.bot3.player cat "files/screens/$name.png" > "screens/$name.png"
    file "screens/$name.png"
  fi
done
grep -q 'OK (1 test)' result.txt

# On publishing builds also smoke-test the exact non-debug, signed APK.
if [[ -f 3bot-player-v0.1.4.apk ]]; then
  adb uninstall dev.bot3.player.test
  adb uninstall dev.bot3.player
  adb install 3bot-player-v0.1.4.apk
  adb shell am start -W -n dev.bot3.player/.MainActivity | tee release-start.txt
  grep -q 'Status: ok' release-start.txt
  adb shell pidof dev.bot3.player
  adb exec-out screencap -p > screens/06-signed-release.png
fi
