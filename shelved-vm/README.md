# Shelved virtual-app manager

The VM/virtual-app manager is intentionally excluded from the Notepad application build because it is not currently working. Its source files are retained for future repair; nothing in this directory is compiled into or launched by the app.

## Retained source

- `app/src/main/java/com/nextvm/` — VM app, application startup hooks, FCM receivers, and stub components formerly under the app source set.
- `app/src/androidTest/java/com/zui/notes/VmLaunchSmokeTest.kt` — VM launch smoke test, retained outside Android's active test source set.
- `../core/` and `../feature/` — VM library and UI modules, including their individual Gradle files.
- `../vm-smoke-guest/` — VM test guest APK project.
- `../licenses/` and `../ShitJumpingVM-main.zip` — retained VM project license and upstream archive.

The Notepad `settings.gradle.kts` now includes only `:app`; VM modules and the guest fixture are not configured or built. VM-only app dependencies, manifest declarations and permissions, app-startup class, UI entry, and smoke-test wiring have been removed. Reintegrate only after repairing and explicitly reviewing the VM project.
