# Notepad for Android

Native Kotlin + Jetpack Compose app with application ID `com.zui.notes`. Open the repository root in Android Studio; `server set up details/` is not an Android module and is not required to build the APK.

## Modes and initial server integration

- **Offline:** no account or network synchronization. Notes, calendar, library and study records stay on this device. There is no accessible backup feature in this mode; uninstalling the app or losing the device can lose the data.
- **Online:** sign up or sign in at the fixed HTTPS server `https://kk.tail86341f.ts.net`. Registration requires administrator approval. Each account has a separate local database and server data; existing offline data is not automatically imported.
- In online Settings, **Sync now** manually syncs note text, tags, drawing data and calendar entries. Concurrent edits are left unchanged until you review both copies and choose which one to keep. Drawings are not previewed during conflict review; choosing one copy replaces the other. Photos, videos, library and study history do not sync. Background/automatic synchronization is not implemented.
- Online Settings can manage named OpenRouter/NVIDIA NIM keys and Telegram bots. The server stores their secrets encrypted; scheduled bot messages are plain calendar summaries and **do not use the associated AI key**. Admins can approve or reject registrations and users can change passwords.
- The current implementation is an initial integration. The previously pushed Android revision built successfully in GitHub Actions, but the latest local changes, device behavior, actual Funnel deployment and Telegram delivery still need verification. Review security and follow [instructions for Hermes](server%20set%20up%20details/instructions%20for%20hermes.md) before exposing the server.

The server package, source and working plan are in `server set up details/`. The restaurant cash application is independent and is not part of this project. Older documentation and changelog entries describe previous app behavior; the mode and server integration above supersede them.

## Build APK

Requirements: JDK 17, Android SDK platform 35 and build tools 35. Open the repository root in Android Studio or run:

```sh
./gradlew assembleDebug
```

On Windows use `gradlew.bat assembleDebug`. Output: `app/build/outputs/apk/debug/app-debug.apk`. It is debug-signed, not suitable as a release APK. The GitHub Actions workflow builds a debug APK when configured on GitHub.

## Privacy and known limitations

The server stores notes/calendar and chat IDs in its SQLite database without application-level encryption. Provider keys and bot tokens are encrypted at rest with a separately stored server key. HTTPS and credentials are required for online operations. An online session is held in memory, survives screen rotation, and must be re-entered after process death; Settings sign-out revokes the current session. Exiting to the mode selector only discards the local session, which expires server-side after seven days.

Unsaved note text and active study sessions survive activity recreation in memory but can still be lost if Android kills the process; an open, unsaved sketch can also be lost on rotation. This work does not yet include a completed security review, per-device session management, media sync, Android device/instrumentation tests, or tested public deployment. See the setup guide and plan for full details.
