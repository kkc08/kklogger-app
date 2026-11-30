# Notepad for Android

Native Kotlin + Jetpack Compose app with application ID `com.zui.notes`. Open the repository root in Android Studio; `server set up details/` is not an Android module and is not required to build the APK.

## Modes and initial server integration

- **Offline:** no account or network synchronization. Notes, calendar, library and study records stay on this device. There is no accessible backup feature in this mode; uninstalling the app or losing the device can lose the data.
- **Online:** sign up or sign in at the fixed HTTPS server `https://kk.tail86341f.ts.net`. Registration requires administrator approval. Each account has a separate local database and server data; existing offline data is not automatically imported.
- In online mode, note text, tags, drawing data and calendar entries sync automatically while the app is in the foreground; **Sync now** is also available in Settings. The app pauses automatic sync during note/calendar editing and for conflicts. Concurrent edits are left unchanged until you review both copies and choose which to keep. Drawings are not previewed during conflict review. Photos, videos, library and study history do not sync, and there is no background sync.
- Online Settings can manage named OpenRouter/NVIDIA NIM keys and Telegram bots. The server stores their secrets encrypted. One explicitly enabled Android phone sends plain summaries of its local online calendar for the previous day at midnight Asia/Kolkata; the associated AI key is **not used**. Admins can approve or reject registrations and users can change passwords.
- The current implementation is an initial integration. Android commit `92308eb` passed unit tests and built a debug APK in [GitHub Actions](https://github.com/kkc08/kklogger-app/actions/runs/46410545083); device tests are still needed. Actual Funnel deployment and Telegram delivery also need verification. Review security and follow [instructions for Hermes](server%20set%20up%20details/instructions%20for%20hermes.md) before exposing the server.

The server package, source and working plan are in `server set up details/`. The restaurant cash application is independent and is not part of this project. Older documentation and changelog entries describe previous app behavior; the mode and server integration above supersede them.

## Build APK

Requirements: JDK 17, Android SDK platform 35 and build tools 35. Open the repository root in Android Studio or run:

```sh
./gradlew assembleDebug
```

On Windows use `gradlew.bat assembleDebug`. Output: `app/build/outputs/apk/debug/app-debug.apk`. It is debug-signed, not suitable as a release APK. The GitHub Actions workflow builds a debug APK when configured on GitHub.

## Privacy and known limitations

The server stores notes/calendar and chat IDs in its SQLite database without application-level encryption. Provider keys and bot tokens are encrypted at rest with a separately stored server key. HTTPS and credentials are required for online operations. An online session is held in memory, survives screen rotation, and must be re-entered after process death; Settings sign-out revokes the current session. Exiting to the mode selector only discards the local session, which expires server-side after seven days. No new sync work is scheduled in offline mode, although an already in-flight network request may finish after switching modes.

Unsaved note text and active study sessions survive activity recreation in memory but can still be lost if Android kills the process; an open, unsaved sketch can also be lost on rotation. This work does not yet include a completed security review, per-device session management, media sync, Android device/instrumentation tests, or tested public deployment. See the setup guide and plan for full details.

### Phone-sent daily Telegram reports

Deploy the updated server package first: **older servers continue sending their own 21:00 reports until upgraded or stopped**. Then build/install the updated APK, sign in, sync the online calendar on the intended sending phone, and open Settings. For existing bots, use **Set phone token** to re-enter each bot's token (the server does not reveal stored tokens); new bots also save a local copy. Tokens and delivery receipts are encrypted using Android Keystore-backed storage and excluded from Android backup. Enable reports on **only one phone per account**. Allow exact alarms in Android settings and refresh phone status.

At Kerala midnight the phone queues a direct Telegram message for the day that just ended, using that phone's local online calendar, not a fresh background server sync. Sync any other devices' changes to the sender before midnight. With no exact-alarm permission, the alarm is inexact; even with permission, Android, battery restrictions, connectivity or Telegram can delay delivery. Offline failures retry through WorkManager; force-stop, the phone being off at the scheduled time, app removal, or revoked alarms can cause missed reports. Reopen Settings to reschedule after permission changes; there is no catch-up for an alarm missed while the phone was off. Reports are truncated if long. Status is best-effort and visible in Settings; Telegram may accept a message before a timeout, so retries can duplicate it. Receipt tracking is local, not coordinated between phones. Configuration changes/removals on another phone are not known until Settings is refreshed on the sending phone. Account revocation on the server does not remotely stop an already configured phone. Choosing offline mode, sign-out, or exiting to mode selection disables scheduled phone reports and cancels queued work; an already in-flight request can finish. Re-enable in Settings when needed. Actual delivery and background behavior have not been verified on a device.

### AI Chat

The **AI Chat** tab is available in online mode. Select one of your saved OpenRouter or NVIDIA NIM keys, check or edit the provider model ID, and send a question. The server accesses that account's encrypted key and calls the selected provider; the app never receives the stored key. Conversation history stays in memory for the current app screen session only, is not synchronized, and may be lost on rotation, exit or process death. It does not automatically read notes or calendar.

**Search web** is on by default. It uses a free, self-hosted SearXNG service that Hermes must install privately on the server (see the [setup guide](server%20set%20up%20details/instructions%20for%20hermes.md)). Search shares the first 1,000 characters of your latest question with external search engines. The chat and up to five search result snippets go to the AI provider. Provider/model usage may be billed, including retries; SearXNG hosting and third-party search availability are not guaranteed. Turn search off to chat without SearXNG; some AI models may have their own search capabilities. Search results listed with the answer were supplied to the model, not independently verified or necessarily cited; untrusted content may mislead it. If search fails, no answer is generated and you can retry or switch search off. Updating the APK alone is not enough: update the server too. Android unit tests and the debug APK build passed for commit `8f260a6` in [GitHub Actions](https://github.com/kkc08/kklogger-app/actions/runs/46414328084); real provider, SearXNG and device tests are still needed.
