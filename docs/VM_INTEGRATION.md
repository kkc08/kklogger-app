# Experimental local VM integration

The VM tab integrates the ShitJumpingVM source from the supplied archive (upstream snapshot `bae92725f54e6df7c3ba7b99096885a84294739a`). It is Android app virtualization, not a hardware VM. The upstream launcher, APK/device-app import, guest launch and management, settings and file browser are included. Select **VM**, then **Install** or **Apps** to import an APK or an installed app. Guest compatibility is experimental; many apps and individual features may not work. Identity spoofing is not implemented in the upstream boot path.

The engine needs Android 8 (API 26) or newer; the VM tab is unavailable on Android 7, while Notepad retains its API 24 minimum. Upstream library minimums are overridden for the host and engine startup is guarded, but Android 7 behavior has not been device-tested. The engine installs hooks early in each app process, including the Notepad process, and these can affect normal Notepad behavior or crash on some devices.

The upstream engine stores guest APKs and data under the app's local `files/virtual` directory. Notepad's existing sync handles its own database and explicitly bound media, not that directory; there is no VM sync endpoint in this integration. Android backup is disabled for the app. VM storage is shared across Notepad modes/accounts and will be removed on uninstall or clearing app data. A guest or a user can still send data over the network or explicitly attach files to a note: this is not a network isolation guarantee. Guests run under Notepad's UID and can potentially access Notepad data and permissions. Use only apps you trust.

The integration adds the upstream manifest permissions and stub components and replaces upstream hard-coded host identity with `com.zui.notes` where needed. The stub provider authorities use the Notepad application ID so they do not collide with a separately installed upstream app. Upstream code is under Apache 2.0; see `licenses/ShitJumpingVM-LICENSE`.

## Build and verification

Builds now also require NDK 27.1.12297006 and CMake 3.22.1 in addition to JDK 17, Android SDK 35 and build tools 35. Run `./gradlew testDebugUnitTest assembleDebug`. This integration has not yet been built or tested on an Android device. Verify Notepad startup, PIN/modes/sync, import, launch, app removal and persistence on a test device before relying on it. Do not assume all upstream functionality works after the host package change; investigate failures with upstream diagnostics.
