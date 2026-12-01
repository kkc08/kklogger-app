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
