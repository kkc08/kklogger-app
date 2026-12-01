# Notepad for Android

Native Kotlin + Jetpack Compose app with application ID `com.zui.notes`. Open the repository root in Android Studio; `server set up details/` is not an Android module and is not required to build the APK.

## Modes and initial server integration

- A fixed app PIN is requested before the mode chooser or automatic online sign-in when a new app process starts. It survives rotation while unlocked, but returning to an already-running app does not re-lock it. This is a convenience screen, not encryption or strong security: the fixed PIN can be recovered from the APK. It does not replace the device lock or online account authentication, and scheduled phone reports can still run while the app is locked.
- **Offline:** no account or network synchronization. Notes, calendar, library and study records stay on this device. There is no accessible backup feature in this mode; uninstalling the app or losing the device can lose the data.
- **Online:** sign up or sign in at the fixed HTTPS server `https://kk.tail86341f.ts.net`. Registration requires administrator approval. Each account has a separate local database and server data; existing offline data is not automatically imported.
- Inside **Notes**, choose **All notes** or **Book view**. Book view automatically groups notes by tags: use commas for separate tags and `/` for levels, for example `Biology / Cells / Membranes, Revision`. A note appears under each of its tag paths; untagged notes have their own section. Add a note inside a tag to prefill that path. Existing manually filed books remain available under **Manual books**; tags and manual filing are independent.
- In online mode, foreground sync and **Sync now** cover notes, calendar, library and study history. Book placement requires the matching updated server; the app stops sync against an older server rather than risking lost placements. Experimental photo/video transfer is not yet verified across devices. Concurrent edits require review; attachments and drawings are not previewed there. There is no background sync. Do not rely on this unfinished revision as a backup.
- Online Settings can manage named OpenRouter/NVIDIA NIM keys and Telegram bots. API keys and bot tokens are encrypted on the server and restored to encrypted phone storage. One explicitly enabled Android phone sends plain summaries of its local online calendar for the previous day at midnight Asia/Kolkata; the associated AI key is **not used**. Admins can approve or reject registrations and users can change passwords.
- The current implementation is an initial integration. Android commit `92308eb` passed unit tests and built a debug APK in [GitHub Actions](https://github.com/kkc08/kklogger-app/actions/runs/46410545083); device tests are still needed. Actual Funnel deployment and Telegram delivery also need verification. Review security and follow [instructions for Hermes](server%20set%20up%20details/instructions%20for%20hermes.md) before exposing the server.

The server package, source and working plan are in `server set up details/`. The restaurant cash application is independent and is not part of this project. Older documentation and changelog entries describe previous app behavior; the mode and server integration above supersede them.

## Experimental VM tab

The VM tab integrates the supplied ShitJumpingVM Android app-virtualization engine for Android 8 and later. A debug build, unit tests and a simple guest-launch smoke test passed on an Android 15 x86_64 emulator; another run failed when launching the same guest, so VM launch remains unreliable; physical devices and other guest apps remain untested. Guest data is stored locally and is not part of Notepad sync, but guests can use network access and run with Notepad’s UID. See [VM integration status](docs/VM_INTEGRATION.md) before use.

## Build APK

Requirements: JDK 17 (used in Linux CI) or JDK 21, Android SDK platform 35, build tools 35, NDK 27.1.12297006 and CMake 3.22.1. The Gradle 8.9 wrapper cannot run on Java 8 or Java 25. In Android Studio, select JDK 17 or 21 under **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**; this selection can differ from the IDE's own runtime. For terminal builds, set `JAVA_HOME` to that JDK and check `java -version` and `./gradlew --version`. If Gradle was already running with another JDK, run `./gradlew --stop` before rebuilding. Do not commit a machine-specific JDK path. Open the repository root in Android Studio or run:

```sh
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The native CMake configuration removes `-no-canonical-prefixes` on Windows to work around NDK C++ runtime resolution with paths containing spaces. Output: `app/build/outputs/apk/debug/app-debug.apk`. It is debug-signed, not suitable as a release APK. The GitHub Actions workflow builds a debug APK when configured on GitHub.

## Verify locally in Android Studio or a terminal

The build does not require GitHub. Choose Gradle JDK 17 or 21, then run the **verifyLocalBuild** Gradle task from Android Studio's Gradle panel, or in a terminal:

```powershell
.\gradlew.bat verifyLocalBuild
```

This builds the debug APK, Android test APK and test app bundle, and runs the existing Notepad and VM JVM tests. It does **not** run on a device or prove that guest apps launch. Your debug APK is still `app/build/outputs/apk/debug/app-debug.apk`. On macOS/Linux use `./gradlew verifyLocalBuild`.

### Optional emulator tests (Windows)

**Use only a disposable Android Studio emulator.** The test script clears all Notepad data and replaces/uninstalls the `com.zui.vmguest` fixture on the selected emulator. Never run it on an emulator containing notes, virtual apps or other valuable data. Start an English-language Android 15 (API 35) emulator, ensure `adb` is on PATH, check `adb devices`, then explicitly supply its serial:

```powershell
.\scripts\test-disposable-emulator.ps1 -Serial emulator-5554 -DisposableEmulator
```

To also test a real language-split APK, download the official bundletool JAR separately and pass `-BundletoolJar "C:\path\to\bundletool.jar"`; without it the split test is skipped and the script says so. The script builds locally; it tests PIN/offline note persistence, tag Book view and a minimal installed guest's visible launch. The split fixture test uninstalls the original fixture before launching its virtual clone. These checks are limited and may expose intermittent failures; they do not verify your particular apps, online sync, upgrades or physical devices. The script does not automatically collect or upload logcat. If you choose to collect logs for troubleshooting, review them for personal data before sharing.

## Privacy and known limitations

The server stores notes/calendar, media and chat IDs in its SQLite database without application-level encryption. Provider keys and bot tokens are encrypted at rest with a separately stored server key. An authenticated account can retrieve its own secrets for restoration to a signed-in phone; server/account compromise could expose them. HTTPS and credentials are required for online operations. Experimental automatic sign-in stores the session token (not the password) in Android Keystore-backed encrypted preferences, validates it with the server when the app restarts, and resumes foreground sync when online. An outage offers retry or separate offline mode; expiry or revocation requires signing in again. Settings sign-out revokes the current server session. Exiting to the mode selector clears the phone's saved session but does not revoke the server session, which expires after seven days. No new sync work is scheduled in offline mode, although an already in-flight network request may finish after switching modes. Automatic sign-in has not yet been tested on a device.

Unsaved note text and active study sessions survive activity recreation in memory but can still be lost if Android kills the process; an open, unsaved sketch can also be lost on rotation. This work does not yet include a completed security review, per-device session management, verified media recovery, Android device/instrumentation tests, or tested public deployment. See the setup guide and plan for full details.

### Phone-sent daily Telegram reports

Deploy the updated server package first: **older servers continue sending their own 21:00 reports until upgraded or stopped**. Then build/install the updated APK, sign in, sync the online calendar on the intended sending phone, and open Settings. The work-in-progress version restores stored bot tokens to the phone automatically; enable reporting on only one phone. Tokens and delivery receipts are encrypted using Android Keystore-backed storage and excluded from Android backup. Enable reports on **only one phone per account**. Allow exact alarms in Android settings and refresh phone status.

At Kerala midnight the phone queues a direct Telegram message for the day that just ended, using that phone's local online calendar, not a fresh background server sync. Sync any other devices' changes to the sender before midnight. With no exact-alarm permission, the alarm is inexact; even with permission, Android, battery restrictions, connectivity or Telegram can delay delivery. Offline failures retry through WorkManager; force-stop, the phone being off at the scheduled time, app removal, or revoked alarms can cause missed reports. Reopen Settings to reschedule after permission changes; there is no catch-up for an alarm missed while the phone was off. Reports are truncated if long. Status is best-effort and visible in Settings; Telegram may accept a message before a timeout, so retries can duplicate it. Receipt tracking is local, not coordinated between phones. Configuration changes/removals on another phone are not known until Settings is refreshed on the sending phone. Account revocation on the server does not remotely stop an already configured phone. Choosing offline mode, sign-out, or exiting to mode selection disables scheduled phone reports and cancels queued work; an already in-flight request can finish. Re-enable in Settings when needed. Actual delivery and background behavior have not been verified on a device.

### AI Chat

**Work in progress:** automatic secret restoration, library/study sync and photo/video transfer need further review and end-to-end testing. Do not deploy this revision as the final requested upgrade. Android unit tests and the debug APK build passed for commit `18dde89` in [GitHub Actions](https://github.com/kkc08/kklogger-app/actions/runs/46437637338); no Android-device or multi-device restoration test has been performed. Provisional media limits are 512 MiB per file and 2 GiB per account. Media is stored unencrypted in the server database, and completed-media cleanup is not implemented.


AI Chat is online-only. In AI Chat select a named OpenRouter or NVIDIA key and a model. **AI API calls are made directly by the phone**, not the Notepad server. The work-in-progress version saves keys encrypted on the server and restores them to a signed-in phone using Android Keystore-backed storage. A server or account compromise could expose saved keys. Empty legacy entries cannot be restored. Chat history stays in memory only and is not synced.

Search runs through SearXNG on the **same Android phone**, not on the Notepad server. This requires a separate, manually installed Termux/SearXNG process; it is not bundled or automatically started by the APK. Follow the experimental [phone setup guide](server%20set%20up%20details/phone-search-setup.md). This setup is not yet tested on a real phone, and native dependencies may fail to install. The engine still contacts external search services; chat and snippets go directly to the AI provider, which may charge. Search can fail or be blocked, and untrusted search results can mislead the model. You can switch search off. The loopback search endpoint can be accessed or impersonated by other apps on the phone; do not use sensitive queries on an untrusted device.

The updated server is needed for account secret restoration and still handles approved accounts and sync; it does not run chat or search. Update it using the Hermes guide, preserving the database and encryption key. Android mode exit may not stop an already in-flight request. Android unit tests and the debug APK build passed for commit `dee80f7` in [GitHub Actions](https://github.com/kkc08/kklogger-app/actions/runs/46416630258). Real provider, Termux, Android device and deployed server integration tests remain required.
