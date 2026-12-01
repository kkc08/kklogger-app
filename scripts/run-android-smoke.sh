#!/usr/bin/env bash
# Runs on a disposable emulator. Never use this script on a real device: it clears Notepad data.
set -u
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit $?
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit $?
adb shell pm clear com.zui.notes || exit $?
: > vm-smoke.log
run_test() {
  local name="$1"
  shift
  local status=0
  timeout 180s adb shell am instrument -w -r "$@" com.zui.notes.test/androidx.test.runner.AndroidJUnitRunner > "$name.log" 2>&1 || status=$?
  cat "$name.log" | tee -a vm-smoke.log
  if [ "$status" -ne 0 ]; then return "$status"; fi
  grep -q 'OK (1 test)' "$name.log"
}
status=0
run_test notepad-create -e class com.zui.notes.NotepadSmokeTest -e stage create || status=$?
if [ "$status" -eq 0 ]; then
  adb shell am force-stop com.zui.notes
  run_test notepad-verify -e class com.zui.notes.NotepadSmokeTest -e stage verify || status=$?
fi
if [ "$status" -eq 0 ]; then
  adb install -r vm-smoke-guest/build/outputs/apk/debug/vm-smoke-guest-debug.apk || status=$?
fi
if [ "$status" -eq 0 ]; then
  adb shell am force-stop com.zui.notes
  run_test vm-installed-clone -e class com.zui.notes.VmLaunchSmokeTest -e cloneInstalled true || status=$?
fi
if [ "$status" -eq 0 ]; then
  # Replace the standalone fixture with a real bundletool-generated APK set.
  adb uninstall com.zui.vmguest || status=$?
fi
if [ "$status" -eq 0 ]; then
  java -jar bundletool.jar build-apks --bundle=vm-smoke-guest/build/outputs/bundle/debug/vm-smoke-guest-debug.aab --output=vm-split.apks --connected-device --overwrite || status=$?
fi
if [ "$status" -eq 0 ]; then
  java -jar bundletool.jar install-apks --apks=vm-split.apks || status=$?
fi
if [ "$status" -eq 0 ]; then
  adb shell am force-stop com.zui.notes
  run_test vm-split-clone -e class com.zui.notes.VmLaunchSmokeTest -e cloneInstalled true -e requireSplit true || status=$?
fi
adb logcat -d -t 10000 > vm-logcat.log || true
exit "$status"
