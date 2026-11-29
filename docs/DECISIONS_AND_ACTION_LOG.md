# Implementation decisions and action log

This file records observable project decisions and their rationale; it is not a private reasoning transcript.

## Decisions

| Decision | Reason |
|---|---|
| Build a native Android app with Kotlin and Jetpack Compose | The supplied mobile spec prefers Kotlin/Compose and Android APIs; this is a maintainable baseline rather than wrapping a server-dependent web view. |
| Use application ID `com.zui.notes`, display name `Notepad`, min API 24 | Explicit user requirements and the reference project's Android API target. |
| Use Room for notes and encrypted preferences for integration credentials | Structured note data remains on-device; credentials receive platform Keystore-backed encryption rather than plain preferences. |
| Keep server configuration optional and default empty | User requested local operation. No account, API, sync, or network calls are required to create and browse notes. |
| Do not bake in supplied reference credentials | The ZIP contains operational/demo credential information; packaging it would be unsafe. No server secret or bot ID is prefilled. |
| Use the repository WebP as launcher art | Directly follows the requested icon source. |
| Provide a GitHub Actions APK artifact workflow | This checkout has no Android SDK/Gradle executable; CI installs Android tooling and publishes the debug APK artifact without signing secrets. |
| Limit this first delivery to honest native local functionality | Several web features depend on backend APIs, device camera/media pipelines, or admin authentication. Displaying fake capability as implemented would be misleading; those are clearly identified as follow-up work. |

## Action log

- Inspected the repository and the supplied `batch (1).zip`; extracted its mobile feature specification and checked the SPA navigation/features.
- Created the Android Gradle project, manifest, Compose app shell, Room note storage, offline notes/search/tags, 24-hour calendar UI, focus-session timer, and Settings fields for optional server URL, API key, bot ID, and connectors.
- Configured the API key, bot ID, and connector values for encrypted local storage; added visibility toggle for the API key and left all values blank by default.
- Added the supplied `zuinnotes.webp` as launcher icon and configured application identity.
- Added GitHub Actions workflow to build and upload the debug APK artifact.
- Added this decision/action record and a feature mapping/roadmap in `CHANGELOG.md`.
- Expanded app capabilities in response to follow-ups: persisted calendar entries using Room and schema migrations; added photo picker/still capture, on-device ML Kit OCR, freehand sketches, local book hierarchy, study history/breaks, external camera video capture, local JSON export/restore, and opt-in HTTPS login/registration/admin/Hermes API operations. Updated feature documentation to distinguish remaining background media/sync and non-API proxy work.

## Validation notes

A local build was not run: this sandbox has no `java`, `gradle`, or Android SDK installed. The CI workflow is the intended reproducible build path. The APK is an unsigned debug artifact suitable for installation/testing; it is not a signed release package.
