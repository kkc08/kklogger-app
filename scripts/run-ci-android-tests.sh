#!/usr/bin/env bash
# Only for disposable CI emulators: both suites clear Notepad's app data.
set -u
status=0
bash scripts/run-android-smoke.sh || status=1
pwsh -NoProfile -File scripts/test-disposable-emulator.ps1 -Serial "$(adb get-serialno)" -DisposableEmulator -BundletoolJar "$PWD/bundletool.jar" > local-emulator.log 2>&1 || status=1
cat local-emulator.log
exit "$status"
