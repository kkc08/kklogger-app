# Notepad for Android

Native Kotlin + Jetpack Compose app with application ID `com.zui.notes` and display name **Notepad**. The launcher artwork comes from `zuinnotes.webp` in this repository.

## Current scope

The core app works locally without sign-in: notes, calendar, library, drawings, and study focus history use Room. Optional HTTPS Account, Admin, and Hermes features use the reference service API when a server is configured. Settings store the server URL and secrets in Android Keystore-backed encrypted preferences; no service request is made until the user explicitly signs in or sends a Hermes message. See [CHANGELOG.md](CHANGELOG.md) for feature mapping.

The supplied `batch (1).zip` was used as a feature reference. The app implements local notes with gallery/camera-still attachments, on-device ML Kit OCR, freehand sketches, a Room-persisted 24-hour calendar, a local book/chapter/subtopic library, focus sessions/breaks/history, video capture via the installed Android camera app, and JSON backup/restore for local records. Optional HTTPS account registration/login, admin user management, and Hermes chat use the reference server API. Full parity still needs native in-app/background video recording, resumable upload/Telegram delivery, a full Hermes WebView proxy, image/video bytes in backups, and background conflict-aware sync. See `CHANGELOG.md` for exact mappings.

## Build APK

GitHub Actions workflow `.github/workflows/android-apk.yml` runs `assembleDebug` and publishes the `Notepad-debug-apk` artifact. Trigger it by pushing a branch, opening a pull request, or selecting **Build Android APK → Run workflow** in GitHub Actions.

Local build requirements: JDK 17 and Android SDK platform 35/build tools 35. The checked-in Gradle wrapper downloads the pinned Gradle 8.9 distribution automatically.

```sh
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. The debug APK is unsigned for release distribution. For a Play Store release, configure signing secrets in CI and use a separately reviewed release workflow; never commit keystores or credentials.

## Security and local-first behavior

- There are no embedded server credentials, bot IDs, API keys, or operational credentials from the reference ZIP.
- API key/bot ID/connector preferences are encrypted at rest using Android Keystore-backed AndroidX Security storage.
- Saving a server URL or key currently does not enable network access, sync, or uploads. The next-phase proposal for a server API key is deliberately low priority and is in `CHANGELOG.md`.
- Any future remote integration must use HTTPS, least privilege, explicit opt-in, revocation/rotation, and should not rely on an API key embedded in the APK (extractable by users).

## Project notes

The [AI developer handoff](docs/AI_HANDOFF.md) documents architecture, files, migrations, API routes, build verification, limitations, and suggested continuation tasks. The rationale/action log is in [docs/DECISIONS_AND_ACTION_LOG.md](docs/DECISIONS_AND_ACTION_LOG.md).
