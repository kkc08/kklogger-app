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
# Exercise the automatic tag hierarchy independently of the persistence stages.
adb shell am force-stop com.zui.notes
run_test tag-book-view -e class com.zui.notes.TagBookSmokeTest || status=1
# VM checks run independently of the Notepad outcome so a flaky UI check does
# not hide split regressions. Preserve every failure in the final exit status.
vm_status=0
adb install -r vm-smoke-guest/build/outputs/apk/debug/vm-smoke-guest-debug.apk || vm_status=$?
if [ "$vm_status" -eq 0 ]; then
  adb shell am force-stop com.zui.notes
  run_test vm-installed-clone -e class com.zui.notes.VmLaunchSmokeTest -e cloneInstalled true || status=1
fi
if [ "$vm_status" -ne 0 ]; then status=1; fi
split_status=0
adb uninstall com.zui.vmguest || split_status=$?
if [ "$split_status" -eq 0 ]; then
  # Ephemeral test-only signing key; never used to sign the Notepad app.
  keytool -genkeypair -keystore vm-test.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 30 -dname "CN=VM smoke fixture" -noprompt || split_status=$?
fi
if [ "$split_status" -eq 0 ]; then
  java -jar bundletool.jar build-apks --bundle=vm-smoke-guest/build/outputs/bundle/debug/vm-smoke-guest-debug.aab --output=vm-split.apks --connected-device --overwrite --ks=vm-test.keystore --ks-pass=pass:android --ks-key-alias=androiddebugkey --key-pass=pass:android || split_status=$?
fi
if [ "$split_status" -eq 0 ]; then
  java -jar bundletool.jar install-apks --apks=vm-split.apks || split_status=$?
fi
if [ "$split_status" -eq 0 ]; then
  adb shell am force-stop com.zui.notes
  run_test vm-split-clone -e class com.zui.notes.VmLaunchSmokeTest -e cloneInstalled true -e requireSplit true || split_status=$?
fi
if [ "$split_status" -ne 0 ]; then status=1; fi
adb logcat -d -t 50000 > vm-logcat.log || true
exit "$status"
