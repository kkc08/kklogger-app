# Notepad — feature mapping and roadmap

## First Android build

| Reference web capability | Current native implementation | Notes |
|---|---|---|
| Notes, search, tags, create/edit/delete | Implemented with Room SQLite | Fully on-device; no account required. Gallery/photo attachments and on-device OCR are implemented; book hierarchy and drawing remain future work. |
| 24-slot daily calendar, previous/next day, inline edits | Implemented with Room persistence keyed by ISO calendar date | Entries survive app restarts; database migration added.
| Study recorder/session setup | Basic local focus-session timer implemented | No video/audio recording or upload. The UI explicitly says so. |
| Settings / server URL | Implemented, optional | Does not initiate sync in this phase. |
| Server API key, bot ID, connectors | Implemented with encrypted settings storage | Empty by default; values are not sent anywhere by this local-only build. |
| Authentication and admin approval | Not implemented | Account flows require a carefully scoped remote protocol and secure auth UX. |
| Gallery/photo attachment and image OCR | Implemented | Select a photo or capture a still photo; ML Kit OCR appends recognized text to the editable note. Photo permissions are delegated to the Android photo picker/camera app. Drawing and full image bank remain unimplemented. |
| Study video capture, breaks, background recording, split uploads, Telegram | Not implemented | Requires foreground-service lifecycle and extensive device testing; do not interpret the timer as full recording parity. |
| Hermes proxy / WebView | Not implemented | Requires server URL and authentication contract. |
| Import/export, background sync, conflict handling | Not implemented | Local data should remain independent until a versioned backup/sync format is defined. |

## Next phase (planned, intentionally not high priority)

1. **Optional server-request API key design**: define a server-side, revocable, least-privilege key format and authorization scope. Use HTTPS, key rotation/revocation, expiry, and audit metadata; do not embed a shared server key in the APK. A client-supplied key is a bearer secret and cannot be made safe from extraction merely by obfuscation. The app's Settings field currently stores the user's optional key locally, but the app does not yet send it.
2. Add a server health/test-connection action and explicit opt-in sync after an API contract is agreed. Never transmit notes unless the user enables a destination and confirms what will be uploaded.
3. Add note drawing and backup/export-import with a versioned local file format.
4. Add meaningful local session history, break controls, and optional video capture only after foreground-service lifecycle and device testing.
5. Build and device-test full recording/background capture, break handling, and retryable uploads before claiming parity.
6. Add auth/admin/Hermes flows only after backend endpoints and security requirements are verified.

## Build

GitHub Actions produces `Notepad-debug-apk` for branch pushes, pull requests, and manual workflow dispatch. It is an unsigned debug APK, not a Play Store release.
