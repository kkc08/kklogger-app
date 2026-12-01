# VM project memory

## Context
- Notepad (`com.zui.notes`) embeds the experimental ShitJumpingVM source from the repository archive. VM guests run locally in host processes, not on the Notepad server; the engine is not a hardware VM.
- Original upstream Android host namespace was `com.nextvm.app`; Notepad's application ID is different. Stub classes retain the upstream namespace. VM code, stubs, native hook and Hilt initialization must agree on these identities.
- User reports that cloning an installed app succeeds, but launch reports success and no guest appears. Device model, Android version, guest app, and logs are not yet known. Do not claim compatibility with this specific app until verified.
- A previous emulator smoke test using a tiny standalone guest passed in one run and crashed during window attachment in another; these do not establish reliable real-app or clone support. Notepad offline note/calendar smoke checks passed on Android 15 x86_64 emulator. Existing user data and sync have not been device-tested after the integration.
- CI builds require SDK 35, JDK 17, NDK 27.1.12297006 and CMake 3.22.1. Guest and Notepad smoke tests are in `app/src/androidTest`; CI emulator scripts clear app data and must only be run on disposable devices.

## Investigation / next steps
- Trace installed-app import, copied splits, launch intent, stub routing, startup initialization and guest window failure. Replace misleading launch-success messaging.
- Add coverage that clones an already-installed guest and confirms its actual UI, not only `startActivity` returning.
- Review and document any device/version-specific limitations and unresolved failures here as work proceeds.

## Findings and changes in current investigation
- `VirtualEngine.launchApp` returned success after Android accepted the stub start, not after a guest window appeared. The UI now says launch was requested; it does not claim success. The guest may still crash asynchronously.
- The old smoke test imported a fixture APK, rather than cloning an installed app. CI now installs the fixture normally first and clones its installed source; it still uses a simple guest and does not prove split-app or production-app compatibility.
- Installed-app list now captures `splitSourceDirs` before virtualization can shadow package manager responses and passes the explicit list to the engine. A failed split copy now reports installation failure rather than silently depending on a potentially inaccessible original path.
- `VirtualContext.getApplicationInfo()` and the ActivityThreadHook's shallow `LoadedApk` clone previously modified host-shared `ApplicationInfo` in place. They now copy it before editing guest paths/identity; this is a plausible integration bug but not yet proven to be the cause of the user's specific failure. Launcher intents now carry MAIN/LAUNCHER action/category.
- An earlier failed emulator log showed a guest process crashing while attaching its window; root cause and device-specific behavior still require verification.

## Verification, 2026-11-30
- Commit `eff3dee`: Android build, unit tests, Notepad persistence checks and clone/launch of an already-installed single-APK smoke guest passed on Android 15 x86_64 in CI runs [46546160012](https://github.com/kkc08/kklogger-app/actions/runs/46546160012) and [46547393920](https://github.com/kkc08/kklogger-app/actions/runs/46547393920). The test calls the same install engine with installed APK paths and checks displayed guest text; it does not operate the Device Apps UI or test actual split APKs.
- A third run [46547398213](https://github.com/kkc08/kklogger-app/actions/runs/46547398213) failed in the Notepad UI test before the guest test. Cause not established. VM startup previously failed intermittently in a different run. Do not say all runs passed or that all cloned apps will work.
- Original user app / phone details and logcat are needed to diagnose their specific failure. Current fixes have not been tried on that phone. Installed clones made before the split-copy fix should be removed from VM and re-cloned; this erases that virtual app's data.

## Comparison and build review, 2026-11-30
- Byte comparison of supplied upstream `core/` and `feature/` against the integrated copies found no missing upstream files, 15 changed upstream files, and one added test. Manifest comparison found all 160 upstream stub components and no missing upstream permissions; attributes matched after host-authority normalization. This is not a full semantic review of every source file.
- Installed split APK source paths and split names must stay in matching order. Commit `5d74a2d` captures both from Android's package manager and stores the names for `LoadedApk`; real split apps and migration of previously cloned apps still need testing. Fallback behavior for old records remains best effort.
- The Android Studio project uses Gradle wrapper 8.9, AGP 8.7.3, JDK 17, Android SDK 35, NDK 27.1.12297006 and CMake 3.22.1. CI was changed to assemble `:app:assembleDebug` explicitly rather than assembling every module, alongside unit and Android test APKs. Run [46556809467](https://github.com/kkc08/kklogger-app/actions/runs/46556809467) passed debug build, unit tests, Notepad smoke tests and the single-APK installed-guest emulator test for the split-name change. Release builds, Android Studio on a user's machine, sync/upgrade, physical devices, and true split-APK execution remain unverified.
- Hooks are installed in host processes, so a VM integration failure can impact Notepad too. Older Android versions and host compatibility are not established by the API 35 emulator smoke test.
- Repeated the same checks on commit `bd6a78c` in manually triggered run [46558631628](https://github.com/kkc08/kklogger-app/actions/runs/46558631628): debug build, unit tests, Notepad emulator checks and visible launch of the installed single-APK smoke guest passed. Real split APKs and the user's app/device remain untested.

## Split APK tests
- Bundletool creates a real installed base APK plus English language configuration split. The test verifies Android reports the split, verifies copied split paths/names, uninstalls the original app, launches the virtual clone and requires text found only in the language split. It uses the engine directly, not the Device Apps UI.
- [46563607638](https://github.com/kkc08/kklogger-app/actions/runs/46563607638) passed the build, Notepad, single-APK and split tests while the original remained installed. The stronger run [46564484983](https://github.com/kkc08/kklogger-app/actions/runs/46564484983) failed launching the split clone after uninstall; a theme/resource crash occurred, and its cause is not proven.
- ActivityThreadHook was missing split paths when constructing guest activity resources; commit `371487a` passes them. In [46565580131](https://github.com/kkc08/kklogger-app/actions/runs/46565580131) the stronger split test passed after uninstalling the original, while the separate single-APK guest test failed intermittently when its window did not appear. Thus the overall run failed, and a causal fix of the earlier theme crash is not established. Native ABI splits, dynamic features, target/version variations and real apps/devices remain untested.
- Repeat [46566802223](https://github.com/kkc08/kklogger-app/actions/runs/46566802223) also passed the split test after uninstalling the original. Its overall run failed: the Notepad test could not find the new-note button and the separate single-APK VM guest did not appear. Neither failure's root cause is proven; do not describe the full suite as passing.

## Investigation of intermittent failures
- Prior failed launch logs show Android 15 `ViewRootImpl.dispatchDetachedFromWindow` NPE during failed window attachment; cleanup masks the original setup error. The failure is intermittent, and no root cause has been demonstrated. Do not claim it is fixed.
- Added test UI hierarchy capture on Notepad assertion failures, larger logcat retention, and focused diagnostic workflow output. Six complete runs with an experimental fixture-only pass-through window-session logger passed, but that instrumentation changes timing and does not establish production reliability. The fixture logger was removed for subsequent uninstrumented checks.
- Previous [46575994451](https://github.com/kkc08/kklogger-app/actions/runs/46575994451) failed during Gradle dependency/plugin resolution rather than an emulator test; other runs compiled correctly.
