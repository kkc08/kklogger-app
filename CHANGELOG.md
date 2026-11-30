# Notepad — feature mapping and roadmap

- **App-opening PIN:** added a fixed, masked four-digit PIN screen before the mode chooser or automatic sign-in. It locks on a new process start, not when returning to an already-running app, and does not encrypt data or stop scheduled phone reports. The PIN is recoverable from the APK; use a device lock for stronger protection. Android unit tests and debug APK build passed for `3adb95c` (Actions run 46515303201); device testing remains outstanding.

- **Mode chooser and AI Chat refresh:** added a clearer online/offline choice and matching sign-in design, plus a conversational chat layout with model and API-key selection, editable model IDs, web-search controls and privacy information. Provider model examples are not a live catalog. Android unit tests and debug APK build passed for `6740481` (Actions run 46513811218). Android device, keyboard and provider tests are still needed.

- **Settings visual refresh:** redesigned online and offline Settings with bordered sections, nested cards, clearer statuses, and new primary, secondary and destructive button styles. Existing actions and account restrictions remain. Android unit tests and debug APK build passed for `a35376c` (Actions run 46511560988); physical-device, TalkBack and large-text layout checks are still needed.

- **Book view correction (work in progress):** removed the separate Books tab and added an All notes / Book view switch within Notes. Notes can be created in and moved between book, chapter and topic sections; existing notes remain visible. Placement sync requires a matching updated server and includes protections against older clients. Twelve server tests passed; Android unit tests and debug APK build passed for `07e2fcc` (Actions run 46500356947). Real-device Room migration and end-to-end testing remain outstanding.

- **Work in progress, not deployment-ready:** added experimental automatic Android session restoration with a Keystore-protected token (no saved password), restart-durability precautions and simulated server process-crash tests for rollback-journal and WAL databases, alongside experimental media and secret restoration. Eleven server tests pass; a physical power cut has not been tested. Android unit tests and debug APK build passed for automatic-sign-in commit `431572e` (GitHub Actions run 46453414238); real-device behavior needs testing. End-to-end recovery, storage lifecycle and the full review cycles remain outstanding.

- Moved AI provider requests and search orchestration to Android. SearXNG now runs separately in Termux on the same phone; removed the server chat endpoint and server search setup. New AI secrets stay encrypted on the phone; existing keys require re-entry, and older server copies remain. Commit `dee80f7` passed Android unit tests and debug APK build (GitHub Actions run 46416630258); Termux setup and actual AI/search/device integration remain unverified.

- Added an online-only AI Chat tab with account-owned OpenRouter/NVIDIA keys, editable model IDs, in-memory conversation, optional SearXNG web search and source links. Originally required a separate server-side SearXNG installation (superseded by phone-only change above); provider charges, search outages and privacy implications apply. Android unit tests and debug APK build passed for commit `8f260a6` (GitHub Actions run 46414328084); live provider, SearXNG and device testing remain outstanding.

- Added opt-in Android phone-sent Telegram calendar reports at midnight Asia/Kolkata for the previous day. Existing bots require token re-entry, encrypted on the sender; only one phone should be enabled. Removed the server scheduler; existing installations must be upgraded/stopped separately. Commit `92308eb` passed Android unit tests and debug APK build in GitHub Actions; device scheduling and real Telegram delivery are not yet verified.

## Foreground online sync (Android build/device test pending)

- Added automatic foreground notes/calendar sync with retry backoff, sync status, edit/deletion guards, and manual conflict review. No sync runs in the background; a request already in flight can finish after exiting online mode.
- Two review passes added checks for server history rollback, deletion of notes with device-only attachments, malformed or oversized responses, concurrent edits, and calendar entries crossing midnight. Manage Bots shows associated API key and chat IDs, with removal confirmation.
- No server protocol changes. Media, book/study data and process-death/background sync are not implemented.

## Android sync and reliability follow-up

- Added explicit conflict review and a choice between the device and server copy, with checks for changes since review. Drawings are not previewed in this dialog, and media remains local.
- The online session, note drafts and active study-session state now survive activity recreation in memory, but not process death. Note deletion asks for confirmation. OCR now appends real line breaks and closes its recognizer; video capture only stores successful recordings; study breaks count elapsed time and session data is saved before reset. Calendar/library saves capture their values before launching coroutines.
- Added sync-decision and study-break unit tests and CI execution of debug unit tests.

## Initial offline/online integration

- Added mode selection, account signup/login, administrator approval, per-account local databases and manual version-aware notes/calendar sync. Conflicts remain untouched and require a future resolution UI; media, books and study history are not synced. Existing offline data remains separate.
- Added server-side encrypted provider keys and Telegram bot tokens, plain daily calendar messages and administrator password reset tooling. The AI key is not used for summaries. Tests cover basic server authentication, isolation and conflicts; Android build, device, Funnel and Telegram integration still require verification.
- The historical entries below describe the previous version and are superseded by the README and `server set up details/` for current behavior.

## First Android build

| Reference web capability | Current native implementation | Notes |
|---|---|---|
| Notes, search, tags, create/edit/delete | Implemented with Room SQLite | Fully on-device; gallery/photo attachments, camera still capture, on-device OCR, and persisted freehand sketches are supported. Book hierarchy is a separate local library section. |
| 24-slot daily calendar, previous/next day, inline edits | Implemented with Room persistence keyed by ISO calendar date | Entries survive app restarts; database migration added.
| Study recorder/session setup | Local focus session, presets, quick break timer, Room-backed history, and still-external-camera video capture saved into a study session | Video recording is delegated to Android's installed camera app; no in-app camera compositor, continuous background service, auto-splitting, or upload queue yet. |
| Settings / server URL | Implemented, optional | Does not initiate sync in this phase. |
| Server API key, bot ID, connectors | Implemented with encrypted settings storage | Empty by default; values are not sent anywhere by this local-only build. |
| Remote authentication and admin approval/user management | Implemented as optional HTTPS flows | Sign-in/registration and admin approval/rejection/deletion use the reference API; JWT is stored in encrypted preferences. Requires configured server and appropriate account role. |
| Gallery/photo, camera still capture, OCR, sketch | Implemented locally | Photo picker/camera capture, ML Kit OCR appending to note content, and normalized touch drawing saved with each note. |
| Study video capture, breaks, background recording, split uploads, Telegram | External camera capture and local break tracking implemented; background/queue integrations remain unimplemented | The app launches the device camera to save a video with a local study record. Reliable background capture, automatic split, resumable upload, and Telegram delivery still need native service/WorkManager implementation and device tests. |
| Hermes assistant chat | Implemented as optional remote API call | Calls `/api/hermes/chat` over HTTPS with the signed-in bearer token. Full Hermes web UI/proxy WebView is not included. |
| Import/export, background sync, conflict handling | Not implemented | Local data should remain independent until a versioned backup/sync format is defined. |

## Next phase (planned, intentionally not high priority)

1. **Optional server-request API key design**: define a server-side, revocable, least-privilege key format and authorization scope. Use HTTPS, key rotation/revocation, expiry, and audit metadata; do not embed a shared server key in the APK. A client-supplied key is a bearer secret and cannot be made safe from extraction merely by obfuscation. The app's Settings field currently stores the user's optional key locally, but the app does not yet send it.
2. Add a server health/test-connection action and explicit opt-in sync after an API contract is agreed. Never transmit notes unless the user enables a destination and confirms what will be uploaded.
3. Add versioned full-database backup/restore and migrate local books to note assignment.
4. Add real camera/microphone study recording with foreground-service capture, break overlays, file splitting, and WorkManager uploads; test on physical devices before release.
5. Build and device-test full recording/background capture, break handling, and retryable uploads before claiming parity.
6. Add auth/admin/Hermes flows only after backend endpoints and security requirements are verified.

## Build

GitHub Actions produces `Notepad-debug-apk` for branch pushes, pull requests, and manual workflow dispatch. It is an unsigned debug APK, not a Play Store release.
