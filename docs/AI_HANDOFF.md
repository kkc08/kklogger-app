# AI Developer Handoff — Notepad Android app

**Purpose:** This is the project handoff for another AI/developer continuing the Android work. It records repository state, architecture, file responsibilities, implementation status, build/test facts, known gaps, and recommended next steps. It summarizes engineering decisions and rationale; it is not a private reasoning transcript.

## Current repository / GitHub state

- Repository: `kkc08/kklogger-app`
- Active branch: `arena/bd17a1f2-kklogger-app`
- Pull request: [PR #1](https://github.com/kkc08/kklogger-app/pull/1)
- Handoff baseline commit: `d96c7bc` (`Add study video capture and local backup tools`)
- Latest verified GitHub Actions check for this baseline: **pass**; run [46288685197](https://github.com/kkc08/kklogger-app/actions/runs/46288685197). It assembled and uploaded a debug APK. This is a compile/build check, not runtime/device testing.
- Continue on the existing Arena branch. Do not create or switch branches for this session.

## Product identity and build setup

- Android application ID/package: `com.zui.notes`
- Display name: `Notepad`
- Launcher source artwork: repository `zuinnotes.webp`, copied to `app/src/main/res/drawable-nodpi/app_icon.webp`.
- Native Kotlin + Jetpack Compose; min SDK 24, target/compile SDK 35.
- JDK 17; Android SDK Platform 35 and Build Tools 35.0.0.
- AGP 8.7.3, Kotlin 2.0.21, Kotlin Compose compiler plugin, KSP, Gradle 8.9 wrapper.
- The wrapper uses the direct URL `https://downloads.gradle.org/distributions/gradle-8.9-bin.zip`. If Android Studio times out downloading Gradle, check proxy/firewall/VPN/network access to that distribution host. Open the project root (contains `settings.gradle.kts`, `gradlew`) in Android Studio and use Gradle JDK 17.
- Commands: macOS/Linux `./gradlew assembleDebug`; Windows `gradlew.bat assembleDebug`.
- APK output: `app/build/outputs/apk/debug/app-debug.apk`.
- CI workflow: `.github/workflows/android-apk.yml`. It builds `assembleDebug`, uploads `Notepad-debug-apk` (14-day artifact retention), and stores Gradle diagnostics on failures. This is an unsigned debug APK, not a Play Store release.

## Repository files

### Build and delivery

- `settings.gradle.kts` — Gradle plugin/dependency repositories and `:app` module inclusion.
- `build.gradle.kts` — root plugin versions (Android, Kotlin, Compose compiler plugin, KSP).
- `gradle.properties` — AndroidX and Gradle JVM defaults.
- `gradlew`, `gradlew.bat`, `gradle/wrapper/*` — Gradle wrapper. Wrapper distribution is pinned at 8.9.
- `app/build.gradle.kts` — Android configuration and dependencies (Compose/Material3, Room/KSP, AndroidX Security, Coil, ML Kit Latin text recognition, core library desugaring for `java.time`).
- `.github/workflows/android-apk.yml` — CI APK build, failure diagnostics, artifact upload.

### Android app

- `app/src/main/AndroidManifest.xml` — app identity, Internet permission for opt-in server features, main activity, and non-exported FileProvider. No camera/microphone runtime permissions are currently declared because video capture delegates to the installed camera application.
- `app/src/main/java/com/zui/notes/MainActivity.kt` — current main implementation (large single file):
  - Room entities, DAOs, database, schema migrations.
  - Compose app navigation and screens for Notes, Calendar, Study, Books, Account, Admin, Hermes, Data, Settings.
  - Local photo picker and still-photo capture in notes, on-device ML Kit OCR, sketch canvas.
  - Local focus session, break timer, session history, external-camera video capture.
  - Optional HTTPS account/admin/Hermes requests using `HttpURLConnection` and JSON.
- `app/src/main/java/com/zui/notes/DataTools.kt` — local JSON export/import for note text/tags/drawing data, calendar entries, library entries, and study sessions.
- `app/src/main/res/drawable-nodpi/app_icon.webp` — launcher icon based on root `zuinnotes.webp`.
- `app/src/main/res/xml/file_paths.xml` — FileProvider path limited to app-private `files/recordings/` for delegated study-video capture.

### Planning / context

- `CHANGELOG.md` — feature map against the web app and explicit remaining gaps.
- `docs/DECISIONS_AND_ACTION_LOG.md` — action log and implementation rationale.
- `docs/AI_HANDOFF.md` — this file.
- `batch (1).zip` — supplied feature reference; contains web frontend/backend and a mobile implementation prompt. Do not copy operational credentials/certificates/database/private state from this ZIP into the APK or source. The frontend's API behavior and endpoint paths are the relevant reference.

## Architecture and persistence details

### Room database

`NotesDb` currently has schema version **6**. Entities:

- `Note`: id, title, body, tags, update timestamp, one image URI, normalized freehand drawing data.
- `CalendarEntry`: ISO local date, hour, text; composite date/hour primary key.
- `LibraryItem`: id, name, type (`BOOK`, `CHAPTER`, `SUBTOPIC`), nullable parent ID.
- `StudySession`: id, title, started/ended timestamps, accumulated break seconds, optional local video URI.

Migrations are explicit and chained:

1. `MIGRATION_1_2` creates calendar table.
2. `MIGRATION_2_3` adds `notes.imageUri`.
3. `MIGRATION_3_4` adds `notes.drawingData`.
4. `MIGRATION_4_5` creates library/session tables.
5. `MIGRATION_5_6` adds `study_sessions.videoUri`.

**Do not remove or bypass migrations.** Add the next migration for schema changes. Test migration paths (especially v1→current) with Room migration tests; they have not yet been added.

### Local notes and media

- CRUD/search/tag display is local; Room is the source of truth.
- The note editor permits one image reference (gallery or still capture). OCR is on-device and appends recognized text to note body.
- Freehand sketch data is stored as normalized coordinate strokes in `Note.drawingData`.
- The export file stores media URI references only, **not image/video bytes**. A restored backup on another phone may have broken media URIs. The UI currently warns users to copy media separately.
- `LibraryItem` hierarchy is local. It currently has creation UI for book/chapter/topic but does not yet attach notes to a hierarchy or expose edit/delete controls.

### Calendar and study

- Calendar entries are keyed with `LocalDate` ISO strings and persisted in Room.
- Study tab includes Economy/Standard/Sharp selector, local timer, 5/10/15/30-minute breaks, local session history, and video association.
- The current session timer/break state is in Compose state until session completion. Killing the process mid-session loses the active timer state.
- Video capture launches Android's external `CaptureVideo` contract and saves to app-private storage using FileProvider. It is **not** a native CameraX/MediaRecorder background recorder. No foreground service, wake lock, screen-off continuity, camera overlay/compositor, file splitting, upload queue, retries, or Telegram delivery are implemented.

## Optional server/API integrations

### Account

- Account page calls reference endpoints `POST /api/auth/login`, `POST /api/auth/register`, and `GET /api/auth/me`.
- Registration may be pending admin approval, matching the reference service.
- JWT is kept in AndroidX `EncryptedSharedPreferences`, backed by Android Keystore master key.
- `serverJson()` requires an HTTPS base URL and sets bearer Authorization for authenticated calls. It has request timeouts (12-second connect, 130-second read).
- Configure Server URL as the service base origin/path (for the supplied deployment pattern, include `/kkslogger` if required by routing). Requests append `/api/...`. Validate server routing on a real deployment; no integration test/live credentials are available here.

### Admin

- Account `is_admin` comes from `GET /api/auth/me`.
- Admin page calls `/api/admin/pending-users`, `/api/admin/all-users`, approve/reject endpoints, and `DELETE /api/admin/user/{id}`.
- Delete has a confirmation dialog. Server role checks remain authoritative.

### Hermes

- Hermes tab calls `POST /api/hermes/chat` with `{"message":"..."}` and displays the returned `response`.
- This is API chat, **not** the original Hermes WebView/proxy UI. Camera/microphone/WebView permissions and route rewriting are not implemented.

### API key / connectors

- Settings fields for server URL, API key, bot/chat ID, and connector names are encrypted at rest and blank by default.
- Current auth endpoints use bearer JWT. The app does **not** transmit the configured API key or connector fields: the supplied backend routes do not establish a corresponding client API-key contract. Do not invent/enable a static shared APK key. The original plan for a server-request API key remains low priority; any next implementation should use revocable, least-privilege, short-lived keys or user tokens and explicit opt-in.
- A connector name in settings is currently just a stored value, not an active connector.

## Build/test facts and known risks

- CI successfully compiled the APK at the baseline listed above; use CI as the canonical build check because the sandbox lacks Android SDK/JDK.
- No unit tests, Room migration tests, UI tests, emulator tests, or physical-device runtime tests exist yet.
- The external photo picker, external camera video flow, ML Kit OCR, delegated video URI grants, and restore behavior need device testing.
- `EncryptedSharedPreferences` dependency is AndroidX Security alpha and may require future migration to a maintained secure-storage approach.
- `HttpURLConnection` is deliberately simple, HTTPS-only, and synchronous only on `Dispatchers.IO`; consider replacing it with a tested Retrofit/OkHttp client with structured error handling and cancellation.
- Full native video capture/background behavior and upload should not be added without Android version-specific permission/service handling and hardware test coverage.
- API base path can differ between the direct backend and the `/kkslogger` reverse-proxy deployment. Verify the URL contract rather than blindly rewriting paths.
- `app/src/main/java/com/zui/notes/MainActivity.kt` has grown large; split into data, repository/network, and per-feature UI files before substantial follow-on work.

## Suggested continuation plan

1. **Stabilize/test existing features:** add Room migration unit tests for 1→6; add JSON backup round-trip tests and validation/size limits; test app start, photo picker, OCR, sketch persistence, calendar persistence, Camera intent + playback on API 24 and current API.
2. **Make library useful:** add edit/delete, assign notes to book/chapter/subtopic, filtered views, and migration-safe associations.
3. **Harden server account:** validate URL/path contract against a local/staging copy of the backend; add request cancellation, token expiry/logout flow, clear errors and tests. Never commit credentials or trust client-side admin state; server remains authoritative.
4. **Implement explicit sync only after defining contract:** local-first Room repository, per-record IDs/updatedAt/dirty state, conflict policy and manual opt-in; then WorkManager with retries/backoff. API key is not a substitute for user authorization.
5. **Recording parity:** replace external-camera-only capture with CameraX/MediaRecorder or Media3 in-app capture; define whether background recording is actually required; implement foreground service with current Android camera/mic service requirements, breaks/BRB overlay, size/duration split, storage checks and durable session recovery. Then add WorkManager multipart upload and server job status; separately device-test Telegram delivery.
6. **Hermes parity:** implement the reference WebView proxy only after confirming the service path, token/cookie mechanism, redirect rewriting, allowed origins, and WebView camera/mic permissions. Keep API-chat as fallback.
7. **Finish release readiness:** accessibility, dark/system theme, storage cleanup, DB backup/media packaging, security review, tests, signed release configuration held in CI secrets (never repo), and Play/targetSdk review.

## Avoid these mistakes

- Do not say the app has full web parity or background recording; distinguish what is implemented from the roadmap.
- Do not package passwords, tokens, bot tokens, keystores, private DB contents, or TLS private keys from the reference ZIP.
- Do not use a shared API key embedded in APK as authorization.
- Do not silently enable network sync. Local features must remain usable without a server; remote calls should be explicit and HTTPS-only.
- Do not update Room schema without a forward migration and tests.
